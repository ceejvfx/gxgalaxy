#!/bin/sh
# Desktop proof for Gx Galaxy's pure logic. The classes under
# test import no Android classes at all, so no android.jar is
# needed — or wanted: compiling without it is what proves the
# purity. Runs the checks in TestMain and exits non-zero when
# any check fails.
cd "$(dirname "$0")/.."

JDK="$HOME/workspace/toolchain/jdk17/bin"
SRC=app/src/main/java/com/cjd/gxgalaxy
OUT=desktop-test/classes
rm -rf "$OUT"
mkdir -p "$OUT"

set -e
"$JDK/javac" -encoding UTF-8 -d "$OUT" \
    $SRC/GfxInfo.java \
    $SRC/NetSpeed.java \
    $SRC/PingStats.java \
    $SRC/FpsStats.java \
    $SRC/CpuLoad.java \
    $SRC/DualPress.java \
    $SRC/GameStore.java \
    $SRC/WatcherGuard.java \
    $SRC/AccessMatrix.java \
    $SRC/PrivCommands.java \
    $SRC/HuntMode.java \
    $SRC/KernelNodes.java \
    $SRC/ProcessNames.java \
    $SRC/ThermalAdvance.java \
    $SRC/AospRecipe.java \
    $SRC/FgObserver.java \
    $SRC/EventClient.java \
    $SRC/PrivCaps.java \
    $SRC/ShellProtocol.java \
    $SRC/ShellClient.java \
    $SRC/ShellServer.java \
    $SRC/ParadeLogic.java \
    $SRC/ForceStopRun.java \
    $SRC/FpsChip.java \
    $SRC/FloatBounds.java \
    $SRC/PingAlert.java \
    $SRC/EdgeSwipe.java \
    $SRC/FreeformLaunch.java \
    $SRC/ScreenFilters.java \
    $SRC/LobbyTheme.java \
    $SRC/GifEncoder.java \
    $SRC/CharPack.java \
    $SRC/CompanionLines.java \
    $SRC/PanelStyles.java \
    $SRC/Barrage.java \
    $SRC/Playlist.java \
    $SRC/TaskList.java \
    $SRC/BackupData.java \
    $SRC/MiniJson.java \
    $SRC/InputMap.java \
    $SRC/RecapCard.java \
    $SRC/ReminderSchedule.java \
    $SRC/TemplateMatch.java \
    $SRC/AiChat.java \
    $SRC/SysctlData.java \
    $SRC/AngleSettings.java \
    $SRC/LobbyWallpaper.java \
    $SRC/WizardFlow.java \
    $SRC/ScreenModes.java \
    $SRC/LaunchSteps.java \
    $SRC/Achievements.java \
    $SRC/CareerStats.java \
    $SRC/Catalogue.java \
    $SRC/Appearance.java \
    $SRC/WhatsNew.java \
    $SRC/StartGuide.java \
    $SRC/FrameMeter.java \
    $SRC/BackNav.java \
    $SRC/ReportLogic.java \
    desktop-test/TestMain.java \
    desktop-test/CatalogueMain.java

set +e
"$JDK/java" -cp "$OUT" TestMain > desktop-test.log 2>&1
status=$?
"$JDK/java" -cp "$OUT" CatalogueMain >> desktop-test.log 2>&1
if [ $? -ne 0 ]; then status=1; fi
cat desktop-test.log
exit $status
