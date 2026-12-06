package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Task Manager's list logic (v0.8), pure: raw rows in
 * (package, memory, last-used, system flag), display rows
 * out — sorted, and each carrying an honest stop verdict.
 *
 * Memory comes from the shell helper's `dumpsys meminfo`
 * (real per-process PSS, parsed here) on Shizuku/root
 * phones. Without a helper there is no honest per-app
 * memory figure on Android, so rows carry -1 and the page
 * sorts and labels by last use instead — never an invented
 * number.
 *
 * Stop verdicts run through the same protection as every
 * other force-stop in the app: the protected set (Safe list
 * + active templates' never-close lists) always wins, then
 * system apps, then Gx Galaxy itself. The verdict is data —
 * the page renders the reason next to a disabled button
 * instead of letting a tap fail mysteriously.
 */
public final class TaskList {

    public static final int STOP_OK = 0;
    public static final int STOP_PROTECTED = 1;
    public static final int STOP_SYSTEM = 2;
    public static final int STOP_SELF = 3;

    private TaskList() {
    }

    /** One raw input row, before verdicts and sorting. */
    public static final class Raw {
        public final String pkg;
        /** Total PSS in KB, or -1 when unknown. */
        public final int pssKb;
        public final long lastUsedMs;
        public final boolean systemApp;

        public Raw(String pkg, int pssKb, long lastUsedMs,
                   boolean systemApp) {
            this.pkg = pkg;
            this.pssKb = pssKb;
            this.lastUsedMs = lastUsedMs;
            this.systemApp = systemApp;
        }
    }

    /** One display row: the raw facts plus the verdict. */
    public static final class Row {
        public final Raw raw;
        public final int verdict;

        Row(Raw raw, int verdict) {
            this.raw = raw;
            this.verdict = verdict;
        }

        public boolean canStop() {
            return verdict == STOP_OK;
        }
    }

    public static int verdictFor(String pkg, boolean systemApp,
                                 Set<String> protectedApps,
                                 String ownPkg) {
        if (pkg != null && pkg.equals(ownPkg)) return STOP_SELF;
        if (protectedApps != null && protectedApps.contains(pkg)) {
            return STOP_PROTECTED;
        }
        if (systemApp) return STOP_SYSTEM;
        return STOP_OK;
    }

    /** The plain reason a row cannot be stopped, for the
     *  page to print; "" for a stoppable row. */
    public static String verdictReason(int verdict) {
        switch (verdict) {
            case STOP_PROTECTED: return "Protected — on a never-close list";
            case STOP_SYSTEM: return "System app";
            case STOP_SELF: return "Gx Galaxy itself";
            default: return "";
        }
    }

    /**
     * Builds the display list: verdicts attached, sorted
     * with memory first (biggest PSS at the top — the point
     * of the page on helper phones), rows without a memory
     * figure after them by most recent use. Rows for
     * packages that are not installed apps any more are the
     * caller's problem — inputs are expected to be apps.
     */
    public static List<Row> build(List<Raw> raws,
                                  Set<String> protectedApps,
                                  String ownPkg) {
        List<Row> out = new ArrayList<>();
        if (raws != null) {
            for (Raw r : raws) {
                if (r == null || r.pkg == null || r.pkg.isEmpty()) {
                    continue;
                }
                out.add(new Row(r, verdictFor(
                        r.pkg, r.systemApp, protectedApps, ownPkg)));
            }
        }
        out.sort(Comparator
                .comparingInt((Row r) -> r.raw.pssKb >= 0 ? 0 : 1)
                .thenComparing(Comparator.comparingInt(
                        (Row r) -> r.raw.pssKb).reversed())
                .thenComparing(Comparator.comparingLong(
                        (Row r) -> r.raw.lastUsedMs).reversed())
                .thenComparing(r -> r.raw.pkg));
        return out;
    }

    /**
     * Parses the "Total PSS by process" section of a
     * `dumpsys meminfo` dump into package -> PSS KB.
     * Lines there look like:
     *   "   123,456K: com.example.app (pid 1234 / activities)"
     * A process line whose name carries a ":remote"-style
     * suffix keeps its full process name as the key only
     * when it is not a plain package; plain package lines
     * are what the page joins against. Malformed lines are
     * skipped, never fatal.
     */
    public static Map<String, Integer> parsePssKb(String dump) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (dump == null) return out;
        String[] lines = dump.split("\n");
        boolean inSection = false;
        for (String line : lines) {
            String t = line.trim();
            if (!inSection) {
                if (t.startsWith("Total PSS by process:")) {
                    inSection = true;
                }
                continue;
            }
            if (t.isEmpty()) break;
            if (t.startsWith("Total PSS by category:")) break;
            int k = t.indexOf("K:");
            if (k <= 0) continue;
            String num = t.substring(0, k).replace(",", "").trim();
            String rest = t.substring(k + 2).trim();
            int space = rest.indexOf(' ');
            String proc = space >= 0 ? rest.substring(0, space) : rest;
            if (!isPlainPackage(proc)) continue;
            try {
                int kb = Integer.parseInt(num);
                Integer prev = out.get(proc);
                if (prev == null || kb > prev) out.put(proc, kb);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /** A plain package name (no process suffix): letters,
     *  digits, '.' and '_', starting with a letter. */
    static boolean isPlainPackage(String s) {
        if (s == null || s.isEmpty() || s.contains(":")) return false;
        char first = s.charAt(0);
        if (!Character.isLetter(first)) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = Character.isLetterOrDigit(c)
                    || c == '.' || c == '_';
            if (!ok) return false;
        }
        return s.contains(".");
    }
}
