package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The Android side of the character system (v0.8): where
 * packs live and how their art is read.
 *
 * The bundled mascot's art ships as assets
 * (assets/character/main.webp + mini.webp) and its manifest
 * is {@link CharPack#builtin()} in code. Imported packs are
 * extracted — only after {@link CharPack#validate} passes —
 * into filesDir/charpacks/<pack id>/, manifest included, so
 * a pack on disk can always be re-read and re-validated.
 *
 * Import reads the zip twice: once to list entries and read
 * the manifest (nothing is written), and — only when the
 * manifest validates whole — once more to extract exactly
 * the referenced files. A bad pack never lands half-copied.
 */
public final class CharacterStore {

    public static final String BUILTIN_ID = "builtin";
    private static final int MAX_ENTRY_BYTES = 4 * 1024 * 1024;
    private static final int MAX_TOTAL_BYTES = 12 * 1024 * 1024;

    private CharacterStore() {
    }

    public static final class ImportResult {
        public boolean ok;
        public CharPack.Pack pack;
        public final List<String> errors = new ArrayList<>();
    }

    public static File packsDir(Context ctx) {
        return new File(ctx.getFilesDir(), "charpacks");
    }

    public static File packDir(Context ctx, String id) {
        return new File(packsDir(ctx), id);
    }

    /** Every usable pack: the bundled mascot first, then the
     *  imported packs whose on-disk manifest still parses
     *  and whose art files still exist. */
    public static List<CharPack.Pack> listPacks(Context ctx) {
        List<CharPack.Pack> out = new ArrayList<>();
        out.add(CharPack.builtin());
        File dir = packsDir(ctx);
        File[] kids = dir.listFiles();
        if (kids == null) return out;
        java.util.Arrays.sort(kids,
                (a, b) -> a.getName().compareTo(b.getName()));
        for (File kid : kids) {
            if (!kid.isDirectory()) continue;
            CharPack.Pack p = readPackDir(kid);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** Reads one extracted pack folder; null when its
     *  manifest is gone/unreadable or its art is missing. */
    public static CharPack.Pack readPackDir(File dir) {
        File manifest = new File(dir, CharPack.MANIFEST);
        if (!manifest.isFile()) return null;
        String text = readText(manifest);
        if (text == null) return null;
        CharPack.Pack p = CharPack.parse(text);
        if (p.id.isEmpty() || p.mainFile.isEmpty()
                || p.miniFile.isEmpty()) return null;
        if (!new File(dir, p.mainFile).isFile()
                || !new File(dir, p.miniFile).isFile()) return null;
        return p;
    }

    /** The active pack: the stored choice, or the bundled
     *  mascot when the choice is missing/gone. */
    public static CharPack.Pack activePack(Context ctx) {
        String id = GxStore.of(ctx).charActive();
        if (!BUILTIN_ID.equals(id)) {
            CharPack.Pack p = readPackDir(packDir(ctx, id));
            if (p != null) return p;
        }
        return CharPack.builtin();
    }

    public static boolean isBuiltin(CharPack.Pack p) {
        return p != null && CharPack.builtin().id.equals(p.id);
    }

    /**
     * Validates and imports a pack zip. The result carries
     * either the imported pack or the full problem list from
     * {@link CharPack#validate} — the Character page prints
     * them verbatim.
     */
    public static ImportResult importPack(Context ctx, Uri uri) {
        ImportResult r = new ImportResult();
        // Pass 1: entry list + manifest, nothing written.
        Set<String> entries = new LinkedHashSet<>();
        String manifestText = null;
        try {
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) {
                r.errors.add("That file could not be opened.");
                return r;
            }
            ZipInputStream zip = new ZipInputStream(in);
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zip.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                entries.add(e.getName());
                if (CharPack.MANIFEST.equals(e.getName())) {
                    manifestText = readEntry(zip, buf,
                            MAX_ENTRY_BYTES);
                    if (manifestText == null) {
                        r.errors.add("The manifest is too large "
                                + "or unreadable.");
                        zip.close();
                        return r;
                    }
                } else {
                    skipEntry(zip, buf);
                }
            }
            zip.close();
        } catch (Throwable bad) {
            r.errors.add("That file is not a readable zip.");
            return r;
        }
        List<String> problems = CharPack.validate(manifestText, entries);
        if (!problems.isEmpty()) {
            r.errors.addAll(problems);
            return r;
        }
        CharPack.Pack pack = CharPack.parse(manifestText);
        // Pass 2: extract exactly the referenced files.
        File dir = packDir(ctx, pack.id);
        try {
            if (dir.exists()) deleteTree(dir);
            if (!dir.mkdirs() && !dir.isDirectory()) {
                r.errors.add("The pack folder could not be made.");
                return r;
            }
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) {
                r.errors.add("That file could not be re-opened.");
                return r;
            }
            ZipInputStream zip = new ZipInputStream(in);
            ZipEntry e;
            byte[] buf = new byte[8192];
            long total = 0;
            Set<String> wanted = new LinkedHashSet<>(entries);
            while ((e = zip.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (!wanted.contains(name)
                        || !CharPack.isPlainPath(name)) {
                    skipEntry(zip, buf);
                    continue;
                }
                File out = new File(dir, name);
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory()) {
                    parent.mkdirs();
                }
                FileOutputStream fos = new FileOutputStream(out);
                int n;
                long entryBytes = 0;
                while ((n = zip.read(buf)) > 0) {
                    entryBytes += n;
                    total += n;
                    if (entryBytes > MAX_ENTRY_BYTES
                            || total > MAX_TOTAL_BYTES) {
                        fos.close();
                        zip.close();
                        deleteTree(dir);
                        r.errors.add("The pack is too large.");
                        return r;
                    }
                    fos.write(buf, 0, n);
                }
                fos.close();
            }
            zip.close();
        } catch (Throwable bad) {
            deleteTree(dir);
            r.errors.add("The pack could not be copied in.");
            return r;
        }
        r.ok = true;
        r.pack = pack;
        return r;
    }

    public static void deletePack(Context ctx, String id) {
        if (id == null || BUILTIN_ID.equals(id)
                || CharPack.builtin().id.equals(id)) return;
        deleteTree(packDir(ctx, id));
        if (id.equals(GxStore.of(ctx).charActive())) {
            GxStore.of(ctx).setCharActive(BUILTIN_ID);
        }
    }

    /**
     * Decodes a form's art, sampled down so its longest side
     * is at most maxPx. Built-in art comes from assets,
     * imported art from the pack folder. Null when unreadable.
     */
    public static Bitmap loadArt(Context ctx, CharPack.Pack pack,
                                 String form, int maxPx) {
        String file = CharPack.FORM_MINI.equals(form)
                ? pack.miniFile : pack.mainFile;
        try {
            if (isBuiltin(pack)) {
                InputStream in = ctx.getAssets()
                        .open("character/" + file);
                Bitmap b = decodeSampled(in, maxPx);
                in.close();
                return b;
            }
            File f = new File(packDir(ctx, pack.id), file);
            if (!f.isFile()) return null;
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            Bitmap b = decodeSampled(in, maxPx);
            in.close();
            return b;
        } catch (Throwable bad) {
            return null;
        }
    }

    private static Bitmap decodeSampled(InputStream in, int maxPx) {
        byte[] bytes = readAll(in);
        if (bytes == null) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        int sample = 1;
        while (longest / sample > maxPx && sample < 32) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    private static byte[] readAll(InputStream in) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (Throwable bad) {
            return null;
        }
    }

    private static String readEntry(ZipInputStream zip, byte[] buf,
                                    int cap) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int n;
            while ((n = zip.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > cap) return null;
            }
            return new String(out.toByteArray(),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable bad) {
            return null;
        }
    }

    private static void skipEntry(ZipInputStream zip, byte[] buf) {
        try {
            while (zip.read(buf) > 0) {
                // discard
            }
        } catch (Throwable ignored) {
        }
    }

    private static String readText(File f) {
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            byte[] bytes = readAll(in);
            in.close();
            return bytes == null ? null : new String(bytes,
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable bad) {
            return null;
        }
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) deleteTree(k);
        }
        f.delete();
    }
}
