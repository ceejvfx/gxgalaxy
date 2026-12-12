#!/bin/sh
# Manual APK build for Gx Galaxy, for this sandbox VM where
# Gradle cannot run (its daemon talks over a loopback socket the
# VM intercepts). This drives the same official tools AGP uses:
# aapt2 compile + link -> javac -> d8 -> zipalign -> apksigner
# with the app's own key (signing/). The Gradle project is
# standard and builds normally on a regular machine.
#
# v0.2 adds the ML Kit dependencies (on-device text reading +
# translation). Their resolved graph — the same artifacts a
# Gradle build of com.google.mlkit:text-recognition:16.0.1 +
# com.google.mlkit:translate:17.0.3 pulls, walked from the
# POMs on Google Maven plus four Maven-Central-only jars —
# lives in mlkit-deps/ as .aar/.jar files. This script plays
# the part of AGP's AAR handling by hand:
#   - every AAR's classes.jar joins the compile classpath and
#     the dex inputs;
#   - every AAR's res/ is aapt2-compiled and linked with the
#     app's, and an R class is generated for its package
#     (--extra-packages), because library bytecode reads its
#     own R;
#   - every AAR's assets/ merge into the APK's assets (the
#     OCR models live there);
#   - native libraries ship for arm64-v8a + armeabi-v7a, the
#     ABIs physical phones use (the x86/x86_64 emulator slices
#     of the ML Kit pipelines are left out on purpose);
#   - the manifest in this folder carries the libraries'
#     components merged by hand (init provider, discovery
#     service + registrars, datatransport) — see the comment
#     above that block in the manifest.
#
# Usage: sh build/manual/build.sh
set -e
cd "$(dirname "$0")/../.."

JDK="$HOME/workspace/toolchain/jdk17/bin"
export PATH="$JDK:$PATH"
BT="$HOME/workspace/toolchain/android-sdk/build-tools/34.0.0"
AJAR="$HOME/workspace/toolchain/android-sdk/platforms/android-34/android.jar"
M=build/manual
DEPS=mlkit-deps
X="$M/deps-x"

rm -rf "$M/gen" "$M/classes" "$M/dex" "$M/res.zip" "$M/base.apk" \
    "$M/classes.jar" "$M/unaligned.apk" "$M/aligned.apk" "$X"
mkdir -p "$M/gen" "$M/classes" "$M/dex" \
    "$X/jars" "$X/res" "$X/assets" "$X/lib" "$X/aar"

echo "## extract ML Kit dependencies"
for aar in "$DEPS"/*.aar; do
    name=$(basename "$aar" .aar)
    mkdir -p "$X/aar/$name"
    unzip -o -q "$aar" -d "$X/aar/$name"
    if [ -f "$X/aar/$name/classes.jar" ]; then
        cp "$X/aar/$name/classes.jar" "$X/jars/$name.jar"
    fi
    if [ -d "$X/aar/$name/assets" ]; then
        cp -r "$X/aar/$name/assets/." "$X/assets/"
    fi
    for abi in arm64-v8a armeabi-v7a; do
        if [ -d "$X/aar/$name/jni/$abi" ]; then
            mkdir -p "$X/lib/$abi"
            cp "$X/aar/$name/jni/$abi/"*.so "$X/lib/$abi/"
        fi
    done
done
for jar in "$DEPS"/*.jar; do
    cp "$jar" "$X/jars/"
done

echo "## merge the app's own assets (v0.8 character art)"
# AGP merges app/src/main/assets automatically; by hand, the
# app's assets join the same folder the AAR assets went into.
if [ -d app/src/main/assets ]; then
    cp -r app/src/main/assets/. "$X/assets/"
fi

echo "## add Shizuku dependency jars (v0.5 shell helper)"
# dev.rikka.shizuku api/provider/aidl/shared 13.1.5, resolved
# from Google Maven exactly as the Gradle build takes them;
# plain jars here — classpath + dex inputs, no res/assets.
# The same jars the sibling apps ship (copied from K-Task
# ZJ's resolved set; identical artifacts).
for jar in shizuku-deps/*.jar; do
    cp "$jar" "$X/jars/"
done

echo "## aidl"
"$BT/aidl" -Iapp/src/main/aidl -o"$M/gen" \
    app/src/main/aidl/com/cjd/gxgalaxy/IShellPipe.aidl

echo "## aapt2 compile + link"
"$BT/aapt2" compile --dir app/src/main/res -o "$M/res.zip"
LIB_RES=""
EXTRA_PKGS=""
for d in "$X/aar"/*/; do
    name=$(basename "$d")
    if [ -d "$d/res" ] && [ -n "$(find "$d/res" -type f | head -1)" ]; then
        "$BT/aapt2" compile --dir "$d/res" -o "$X/res/$name.zip"
        LIB_RES="$LIB_RES $X/res/$name.zip"
        pkg=$(grep -o 'package="[^"]*"' "$d/AndroidManifest.xml" | head -1 \
            | sed 's/package="//; s/"//')
        EXTRA_PKGS="$EXTRA_PKGS $pkg"
    fi
done
EXTRA_ARG=$(echo $EXTRA_PKGS | tr ' ' ':')
"$BT/aapt2" link -o "$M/base.apk" -I "$AJAR" \
    --manifest "$M/AndroidManifest.xml" \
    --min-sdk-version 26 --target-sdk-version 34 \
    --version-code 20 --version-name 0.20 \
    --java "$M/gen" --extra-packages "$EXTRA_ARG" \
    -A "$X/assets" \
    "$M/res.zip" $LIB_RES

echo "## javac"
find app/src/main/java "$M/gen" -name '*.java' > "$M/sources.txt"
CP="$AJAR"
for j in "$X/jars"/*.jar; do CP="$CP:$j"; done
"$JDK/javac" -encoding UTF-8 -cp "$CP" -d "$M/classes" \
    @"$M/sources.txt"

echo "## d8"
"$JDK/jar" --create --file "$M/classes.jar" -C "$M/classes" .
"$BT/d8" --min-api 26 --lib "$AJAR" --output "$M/dex" \
    "$M/classes.jar" "$X/jars"/*.jar

echo "## package + align + sign"
cp "$M/base.apk" "$M/unaligned.apk"
(cd "$M/dex" && zip -q "../unaligned.apk" classes*.dex)
# Native libraries are added compressed: the manifest does
# not set extractNativeLibs=false, so the installer extracts
# them at install time (the AGP default) and the APK does not
# carry them raw.
(cd "$X" && zip -q -r "../unaligned.apk" lib)
"$BT/zipalign" -f -p 4 "$M/unaligned.apk" "$M/aligned.apk"
PW="$(grep 'Store password:' signing/keystore-info.txt | awk '{print $NF}')"
mkdir -p app/build/outputs/apk/debug
"$BT/apksigner" sign \
    --ks signing/gxgalaxy.keystore --ks-pass "pass:$PW" \
    --key-pass "pass:$PW" --ks-key-alias gxgalaxy \
    --out app/build/outputs/apk/debug/app-debug.apk "$M/aligned.apk"

echo "## verify"
"$BT/apksigner" verify --print-certs app/build/outputs/apk/debug/app-debug.apk
"$BT/aapt2" dump badging app/build/outputs/apk/debug/app-debug.apk | head -3
ls -l app/build/outputs/apk/debug/app-debug.apk
