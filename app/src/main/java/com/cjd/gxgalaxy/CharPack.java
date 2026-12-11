package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gx Galaxy's own character pack format (v0.8) — our schema,
 * designed from the lesson the decompile study recorded:
 * validate the manifest FIRST, and let nothing into the app
 * until every file the manifest names is proven to exist.
 *
 * A pack is a .zip holding one manifest, {@code gxpack.json},
 * at its root:
 *
 *   {
 *     "format":  "gx-character",
 *     "version": 1,
 *     "id":      "gx.mascot",
 *     "name":    "Gx Mascot",
 *     "author":  "ZiiJhay",
 *     "forms":   { "main": "main.webp", "mini": "mini.webp" },
 *     "anchors": { "main": { "head": [0.50, 0.07], ... },
 *                  "mini": { "head": [0.50, 0.16], ... } },
 *     "lines":   { "session_start": ["..."], "boost_done": [...] }
 *   }
 *
 * Rules (all checked by {@link #validate} before a single
 * file is extracted):
 *
 *   - the manifest must parse, name this format, and carry
 *     a supported version;
 *   - id and name must be present; the id is a plain dotted
 *     token (letters, digits, '.', '_', '-'), so it is safe
 *     as a folder name;
 *   - both forms (main + mini) must be named, as plain
 *     relative paths — no "..", no leading '/', no '\';
 *   - every file the manifest references must exist in the
 *     zip, and the zip may hold NOTHING ELSE besides the
 *     manifest and the referenced files (extras rejected —
 *     a pack is exactly what its manifest says it is);
 *   - anchors are optional: per form, named points with
 *     normalised [x, y] coordinates, clamped to 0..1 when
 *     read, so future outfits/actions anchor equipment by
 *     data, not by new code;
 *   - lines are optional: per event, a list of the
 *     character's own speech lines. Unknown event keys are
 *     ignored (a newer pack on an older app still imports).
 *
 * Pure logic — the Android side only reads the zip's entry
 * list and the manifest text, and hands both here.
 */
public final class CharPack {

    public static final String MANIFEST = "gxpack.json";
    public static final String FORMAT = "gx-character";
    public static final int SUPPORTED_VERSION = 1;

    /** The two forms every pack must carry. */
    public static final String FORM_MAIN = "main";
    public static final String FORM_MINI = "mini";

    /** Line events a pack may speak for (mirrors
     *  {@link CompanionLines}). */
    public static final String[] LINE_EVENTS = {
            "session_start", "boost_done", "low_battery", "ping_bad",
            "reminder"};

    private CharPack() {
    }

    /** One named anchor point on a form, coordinates
     *  normalised to 0..1 of the art's box. */
    public static final class Anchor {
        public final String name;
        public final float x;
        public final float y;

        public Anchor(String name, float x, float y) {
            this.name = name;
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Anchor)) return false;
            Anchor a = (Anchor) o;
            return name.equals(a.name)
                    && Float.compare(x, a.x) == 0
                    && Float.compare(y, a.y) == 0;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(name, x, y);
        }
    }

    /** A validated pack, as data. */
    public static final class Pack {
        public String id = "";
        public String name = "";
        public String author = "";
        public String mainFile = "";
        public String miniFile = "";
        /** form -> anchors, in manifest order. */
        public final Map<String, List<Anchor>> anchors =
                new LinkedHashMap<>();
        /** event -> the pack's own lines for it. */
        public final Map<String, List<String>> lines =
                new LinkedHashMap<>();

        /** The pack's own line for an event, or null when the
         *  pack does not speak for it (the caller falls back
         *  to the built-in pools). Rotation picks by counter,
         *  like the built-in picker. */
        public String lineFor(String event, int rotation) {
            List<String> pool = lines.get(event);
            if (pool == null || pool.isEmpty()) return null;
            int i = rotation % pool.size();
            if (i < 0) i += pool.size();
            return pool.get(i);
        }

        public List<Anchor> anchorsFor(String form) {
            List<Anchor> a = anchors.get(form);
            return a == null ? new ArrayList<>() : a;
        }
    }

    /** The pack bundled in the APK: our mascot, drawn for Gx
     *  Galaxy, in her two forms. The art ships as assets
     *  (character/main.webp + character/mini.webp); this is
     *  its manifest, in code. */
    public static Pack builtin() {
        Pack p = new Pack();
        p.id = "gx.mascot";
        p.name = "Gx Mascot";
        p.author = "ZiiJhay";
        p.mainFile = "main.webp";
        p.miniFile = "mini.webp";
        List<Anchor> main = new ArrayList<>();
        main.add(new Anchor("head", 0.50f, 0.07f));
        main.add(new Anchor("back", 0.50f, 0.42f));
        main.add(new Anchor("hand", 0.78f, 0.52f));
        main.add(new Anchor("aura", 0.50f, 0.55f));
        p.anchors.put(FORM_MAIN, main);
        List<Anchor> mini = new ArrayList<>();
        mini.add(new Anchor("head", 0.50f, 0.16f));
        mini.add(new Anchor("hand", 0.84f, 0.52f));
        mini.add(new Anchor("aura", 0.50f, 0.58f));
        p.anchors.put(FORM_MINI, mini);
        return p;
    }

    /** Is this a usable pack id (also a safe folder name)? */
    public static boolean isValidId(String id) {
        if (id == null || id.isEmpty() || id.length() > 48) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-';
            if (!ok) return false;
        }
        return !id.startsWith(".") && !id.contains("..");
    }

    /** A plain relative path inside the pack: no leading
     *  slash, no backslashes, no ".." step. */
    public static boolean isPlainPath(String path) {
        if (path == null || path.isEmpty() || path.length() > 120) {
            return false;
        }
        if (path.startsWith("/") || path.contains("\\")) return false;
        for (String step : path.split("/")) {
            if (step.equals("..") || step.isEmpty()) return false;
        }
        return true;
    }

    /**
     * Manifest-first validation. {@code entries} is the set
     * of file names inside the zip (directory entries
     * excluded by the caller). Returns the list of problems,
     * in plain words, in the order a user fixing the pack
     * would meet them; an empty list means the pack may be
     * imported.
     */
    public static List<String> validate(String manifestJson,
                                        Set<String> entries) {
        List<String> errors = new ArrayList<>();
        if (entries == null || !entries.contains(MANIFEST)) {
            errors.add("The pack has no " + MANIFEST + " at its root.");
            return errors;
        }
        Object root;
        try {
            root = MiniJson.parse(manifestJson);
        } catch (Throwable bad) {
            errors.add("The manifest is not readable JSON.");
            return errors;
        }
        Map<String, Object> m = asObject(root);
        if (m == null) {
            errors.add("The manifest is not a JSON object.");
            return errors;
        }
        if (!FORMAT.equals(asString(m.get("format")))) {
            errors.add("This is not a " + FORMAT + " pack.");
        }
        long version = asLong(m.get("version"), -1);
        if (version != SUPPORTED_VERSION) {
            errors.add("Pack version " + version + " is not supported "
                    + "(this app reads version " + SUPPORTED_VERSION + ").");
        }
        String id = asString(m.get("id"));
        if (!isValidId(id)) {
            errors.add("The pack id is missing or not a plain token.");
        }
        if (asString(m.get("name")).isEmpty()) {
            errors.add("The pack has no name.");
        }
        // Forms: both required, plain paths, present in the zip.
        Map<String, Object> forms = asObject(m.get("forms"));
        List<String> referenced = new ArrayList<>();
        referenced.add(MANIFEST);
        for (String form : new String[]{FORM_MAIN, FORM_MINI}) {
            String file = forms == null ? null : asString(forms.get(form));
            if (file == null || file.isEmpty()) {
                errors.add("The manifest names no \"" + form + "\" art.");
            } else if (!isPlainPath(file)) {
                errors.add("The \"" + form + "\" art path is not a "
                        + "plain relative path: " + file);
            } else {
                referenced.add(file);
                if (!entries.contains(file)) {
                    errors.add("The manifest names \"" + file
                            + "\" but the pack does not contain it.");
                }
            }
        }
        // Anchors: optional, but when present every point
        // must be a [x, y] pair of numbers.
        Map<String, Object> anchors = asObject(m.get("anchors"));
        if (anchors != null) {
            for (Map.Entry<String, Object> e : anchors.entrySet()) {
                Map<String, Object> perForm = asObject(e.getValue());
                if (perForm == null) {
                    errors.add("Anchors for \"" + e.getKey()
                            + "\" are not an object.");
                    continue;
                }
                for (Map.Entry<String, Object> a : perForm.entrySet()) {
                    if (!isPair(a.getValue())) {
                        errors.add("Anchor \"" + a.getKey() + "\" on \""
                                + e.getKey() + "\" is not an [x, y] pair.");
                    }
                }
            }
        }
        // Lines: optional; when present, lists of strings.
        Map<String, Object> lines = asObject(m.get("lines"));
        if (lines != null) {
            for (Map.Entry<String, Object> e : lines.entrySet()) {
                Object v = e.getValue();
                if (!(v instanceof List)) {
                    errors.add("Lines for \"" + e.getKey()
                            + "\" are not a list.");
                    continue;
                }
                for (Object o : (List<?>) v) {
                    if (!(o instanceof String)) {
                        errors.add("A line for \"" + e.getKey()
                                + "\" is not text.");
                        break;
                    }
                }
            }
        }
        // Nothing else may ride along: the pack is exactly
        // what its manifest references.
        for (String entry : entries) {
            if (!referenced.contains(entry)) {
                errors.add("The pack holds a file its manifest "
                        + "does not name: " + entry);
            }
        }
        return errors;
    }

    /** Reads a manifest already known to validate. A
     *  best-effort read — bad pieces fall back to empty. */
    public static Pack parse(String manifestJson) {
        Pack p = new Pack();
        Map<String, Object> m = asObject(safeParse(manifestJson));
        if (m == null) return p;
        p.id = asString(m.get("id"));
        p.name = asString(m.get("name"));
        p.author = asString(m.get("author"));
        Map<String, Object> forms = asObject(m.get("forms"));
        if (forms != null) {
            p.mainFile = asString(forms.get(FORM_MAIN));
            p.miniFile = asString(forms.get(FORM_MINI));
        }
        Map<String, Object> anchors = asObject(m.get("anchors"));
        if (anchors != null) {
            for (Map.Entry<String, Object> e : anchors.entrySet()) {
                Map<String, Object> perForm = asObject(e.getValue());
                if (perForm == null) continue;
                List<Anchor> list = new ArrayList<>();
                for (Map.Entry<String, Object> a : perForm.entrySet()) {
                    if (!isPair(a.getValue())) continue;
                    List<?> pair = (List<?>) a.getValue();
                    list.add(new Anchor(a.getKey(),
                            clamp01(asFloat(pair.get(0))),
                            clamp01(asFloat(pair.get(1)))));
                }
                if (!list.isEmpty()) p.anchors.put(e.getKey(), list);
            }
        }
        Map<String, Object> lines = asObject(m.get("lines"));
        if (lines != null) {
            for (String event : LINE_EVENTS) {
                Object v = lines.get(event);
                if (!(v instanceof List)) continue;
                List<String> pool = new ArrayList<>();
                for (Object o : (List<?>) v) {
                    if (o instanceof String && !((String) o).isEmpty()) {
                        pool.add((String) o);
                    }
                }
                if (!pool.isEmpty()) p.lines.put(event, pool);
            }
        }
        return p;
    }

    /** The manifest text for a pack — used to write the
     *  built-in pack's record and by pack authors as a
     *  starting shape. */
    public static String manifestOf(Pack p) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"format\": ").append(MiniJson.quote(FORMAT)).append(",\n");
        sb.append("  \"version\": ").append(SUPPORTED_VERSION).append(",\n");
        sb.append("  \"id\": ").append(MiniJson.quote(p.id)).append(",\n");
        sb.append("  \"name\": ").append(MiniJson.quote(p.name)).append(",\n");
        sb.append("  \"author\": ").append(MiniJson.quote(p.author)).append(",\n");
        sb.append("  \"forms\": { \"main\": ").append(MiniJson.quote(p.mainFile))
                .append(", \"mini\": ").append(MiniJson.quote(p.miniFile))
                .append(" },\n");
        sb.append("  \"anchors\": {");
        boolean firstForm = true;
        for (Map.Entry<String, List<Anchor>> e : p.anchors.entrySet()) {
            if (!firstForm) sb.append(',');
            firstForm = false;
            sb.append("\n    ").append(MiniJson.quote(e.getKey())).append(": {");
            boolean first = true;
            for (Anchor a : e.getValue()) {
                if (!first) sb.append(", ");
                first = false;
                sb.append(MiniJson.quote(a.name)).append(": [")
                        .append(trimFloat(a.x)).append(", ")
                        .append(trimFloat(a.y)).append(']');
            }
            sb.append(" }");
        }
        sb.append("\n  }\n}");
        return sb.toString();
    }

    private static String trimFloat(float f) {
        String s = String.format(java.util.Locale.US, "%.3f", f);
        while (s.contains(".") && s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s.endsWith(".") ? s + "0" : s;
    }

    private static float clamp01(float f) {
        if (Float.isNaN(f) || f < 0) return 0f;
        return Math.min(1f, f);
    }

    private static boolean isPair(Object v) {
        if (!(v instanceof List)) return false;
        List<?> l = (List<?>) v;
        return l.size() == 2 && l.get(0) instanceof Number
                && l.get(1) instanceof Number;
    }

    private static Object safeParse(String json) {
        if (json == null) return null;
        try {
            return MiniJson.parse(json);
        } catch (Throwable bad) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    private static String asString(Object v) {
        return v instanceof String ? (String) v : "";
    }

    private static long asLong(Object v, long fallback) {
        return v instanceof Number ? ((Number) v).longValue() : fallback;
    }

    private static float asFloat(Object v) {
        return v instanceof Number ? ((Number) v).floatValue() : 0f;
    }
}
