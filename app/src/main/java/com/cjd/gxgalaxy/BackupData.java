package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gx Galaxy's backup file (v0.8): every setting, profile,
 * macro, template and the session log, as one JSON document
 * the user can keep and bring back.
 *
 * Shape:
 *   { "app": "com.cjd.gxgalaxy", "kind": "gx-backup",
 *     "version": 1, "exportedAt": <ms>,
 *     "filesNotIncluded": ["Cover picture for X (cover.jpg)", ...],
 *     "entries": { "<prefs key>": {"t": "s", "v": "..."} } }
 *
 * Entry types: s = string, b = boolean ("1"/"0"), i/l/f =
 * numbers as text, ss = a string set (v is a JSON array of
 * strings). The Android side converts SharedPreferences
 * values to and from these; everything here is pure.
 *
 * Honesty rules, enforced in this class:
 *   - Transient state never travels: the pending parade
 *     counts, the watcher crash-guard marker, one-shot
 *     result lines, and this phone's freeform prior values
 *     (ff_prior_*) describe a moment or a device, not the
 *     user's setup — build() drops them by name.
 *   - Files never travel either: cover pictures and
 *     character-pack art are files, not settings. The
 *     caller lists them in filesNotIncluded, by name, and
 *     the import preview shows that list — nothing pretends
 *     a backup holds what it does not.
 *   - A file that is not a gx-backup (or is from a newer
 *     format version) is refused with the reason, never
 *     half-applied.
 */
public final class BackupData {

    public static final String KIND = "gx-backup";
    public static final int VERSION = 1;

    /** Prefs keys describing a moment, not a setup. */
    private static final String[] EXCLUDED_EXACT = {
            "watcher_starting", "watcher_notice",
            "template_close_result", "wifi_lock_state",
            // The user's own AI Chat API key (Wave 4): a
            // secret, not a setting. It never travels in a
            // backup — re-enter it after an import.
            "ai_key",
            // v0.11: where an unfinished wizard stopped, and
            // the not-yet-celebrated achievement queue — both
            // describe a moment, not a setup. The unlocked
            // achievements themselves DO travel: they are
            // the player's history.
            "wizard_step", "ach_pending",
    };
    private static final String[] EXCLUDED_PREFIX = {
            "parade_", "ff_prior",
    };

    private BackupData() {
    }

    public static final class Entry {
        public final String type;
        public final String value;

        public Entry(String type, String value) {
            this.type = type == null ? "s" : type;
            this.value = value == null ? "" : value;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Entry)) return false;
            Entry e = (Entry) o;
            return type.equals(e.type) && value.equals(e.value);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(type, value);
        }
    }

    public static final class Result {
        public boolean ok;
        public String error = "";
        public final Map<String, Entry> entries = new LinkedHashMap<>();
        public final List<String> filesNotIncluded = new ArrayList<>();
        public long exportedAtMs;
    }

    /** Counts for the import preview — what the file holds,
     *  in the words the dialog prints. */
    public static final class Summary {
        public int profiles;
        public int macros;
        public int sessions;
        public boolean hasTemplates;
        public int templateCount;
        public int floatApps;
        public boolean hasPlaylist;
        public int totalKeys;
        public List<String> filesNotIncluded = new ArrayList<>();
    }

    public static boolean isExcluded(String key) {
        if (key == null) return true;
        for (String exact : EXCLUDED_EXACT) {
            if (key.equals(exact)) return true;
        }
        for (String prefix : EXCLUDED_PREFIX) {
            if (key.startsWith(prefix)) return true;
        }
        return false;
    }

    /** Builds the backup document. Excluded keys are dropped
     *  here, so no caller can leak them by accident. */
    public static String build(Map<String, Entry> entries,
                               List<String> filesNotIncluded,
                               long exportedAtMs) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"app\": \"com.cjd.gxgalaxy\",\n");
        sb.append("  \"kind\": ").append(MiniJson.quote(KIND)).append(",\n");
        sb.append("  \"version\": ").append(VERSION).append(",\n");
        sb.append("  \"exportedAt\": ").append(exportedAtMs).append(",\n");
        sb.append("  \"filesNotIncluded\": [");
        if (filesNotIncluded != null) {
            for (int i = 0; i < filesNotIncluded.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(MiniJson.quote(filesNotIncluded.get(i)));
            }
        }
        sb.append("],\n");
        sb.append("  \"entries\": {");
        List<String> keys = new ArrayList<>();
        if (entries != null) {
            for (String k : entries.keySet()) {
                if (!isExcluded(k)) keys.add(k);
            }
        }
        Collections.sort(keys);
        boolean first = true;
        for (String k : keys) {
            Entry e = entries.get(k);
            if (!first) sb.append(',');
            first = false;
            sb.append("\n    ").append(MiniJson.quote(k))
                    .append(": {\"t\": ").append(MiniJson.quote(e.type))
                    .append(", \"v\": ").append(MiniJson.quote(e.value))
                    .append('}');
        }
        sb.append("\n  }\n}");
        return sb.toString();
    }

    /** Parses and validates a backup document. A refusal
     *  carries the plain reason in {@link Result#error}. */
    public static Result parse(String json) {
        Result r = new Result();
        Object root = null;
        if (json != null) {
            try {
                root = MiniJson.parse(json);
            } catch (Throwable bad) {
                root = null;
            }
        }
        if (!(root instanceof Map)) {
            r.error = "That file is not readable JSON.";
            return r;
        }
        Map<?, ?> m = (Map<?, ?>) root;
        if (!KIND.equals(m.get("kind"))) {
            r.error = "That file is not a Gx Galaxy backup.";
            return r;
        }
        Object ver = m.get("version");
        long v = ver instanceof Number ? ((Number) ver).longValue() : -1;
        if (v != VERSION) {
            r.error = "This backup is format version " + v
                    + "; this app reads version " + VERSION + ".";
            return r;
        }
        Object at = m.get("exportedAt");
        r.exportedAtMs = at instanceof Number
                ? ((Number) at).longValue() : 0;
        Object files = m.get("filesNotIncluded");
        if (files instanceof List) {
            for (Object o : (List<?>) files) {
                if (o instanceof String) r.filesNotIncluded.add((String) o);
            }
        }
        Object rawEntries = m.get("entries");
        if (!(rawEntries instanceof Map)) {
            r.error = "The backup holds no settings entries.";
            return r;
        }
        for (Map.Entry<?, ?> e : ((Map<?, ?>) rawEntries).entrySet()) {
            if (!(e.getKey() instanceof String)) continue;
            if (!(e.getValue() instanceof Map)) continue;
            Map<?, ?> ev = (Map<?, ?>) e.getValue();
            Object t = ev.get("t");
            Object val = ev.get("v");
            String type = t instanceof String ? (String) t : "s";
            if (!type.equals("s") && !type.equals("b")
                    && !type.equals("i") && !type.equals("l")
                    && !type.equals("f") && !type.equals("ss")) {
                continue; // an entry type we do not know: skip it
            }
            r.entries.put((String) e.getKey(), new Entry(type,
                    val instanceof String ? (String) val : ""));
        }
        if (r.entries.isEmpty()) {
            r.error = "The backup's entries are empty.";
            return r;
        }
        r.ok = true;
        return r;
    }

    /** Counts what a parsed backup holds, for the preview. */
    public static Summary summarize(Result r) {
        Summary s = new Summary();
        if (r == null || !r.ok) return s;
        s.totalKeys = r.entries.size();
        s.filesNotIncluded = new ArrayList<>(r.filesNotIncluded);
        for (Map.Entry<String, Entry> e : r.entries.entrySet()) {
            String k = e.getKey();
            if (k.startsWith("profile:")) s.profiles++;
            else if (k.startsWith("macro:")) s.macros++;
            else if (k.equals("sessions")) {
                s.sessions = countJsonArray(e.getValue().value);
            } else if (k.equals("templates")) {
                s.hasTemplates = true;
                s.templateCount = countTemplates(e.getValue().value);
            } else if (k.equals("float_apps")) {
                s.floatApps = countJsonArray(e.getValue().value);
            } else if (k.equals("playlist")) {
                s.hasPlaylist = true;
            }
        }
        return s;
    }

    private static int countJsonArray(String json) {
        Object v = safeParse(json);
        return v instanceof List ? ((List<?>) v).size() : 0;
    }

    private static int countTemplates(String json) {
        Object v = safeParse(json);
        if (v instanceof Map) {
            Object t = ((Map<?, ?>) v).get("templates");
            if (t instanceof List) return ((List<?>) t).size();
        }
        return 0;
    }

    private static Object safeParse(String json) {
        if (json == null) return null;
        try {
            return MiniJson.parse(json);
        } catch (Throwable bad) {
            return null;
        }
    }
}
