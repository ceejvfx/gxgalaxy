package com.cjd.gxgalaxy;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The sysctl page's data (Wave 4): a short table of
 * well-known kernel values a rooted player might want to
 * LOOK at, each with its /proc/sys path and a plain
 * one-line description.
 *
 * Read-only by design. The page reads the values through
 * the shell helper and can render them as a commented
 * recipe script (the AOSP recipe's sibling: generated
 * text, never executed by the app). DECIDE item 7 asked
 * for read + recipe, not for a new write surface — kernel
 * writes beyond the governor and the Kernel depth picks
 * stay unshipped, and the page says so.
 *
 * Pure: the table, the value cleanup and the script
 * rendering are desktop-tested.
 */
public final class SysctlData {

    public static final class Key {
        public final String name;   // "vm.swappiness"
        public final String path;   // "/proc/sys/vm/swappiness"
        public final String about;  // plain words

        Key(String name, String about) {
            this.name = name;
            this.path = "/proc/sys/" + name.replace('.', '/');
            this.about = about;
        }
    }

    public static final Key[] KEYS = {
            new Key("vm.swappiness",
                    "How eagerly the kernel swaps app memory to storage. Lower keeps apps in RAM longer."),
            new Key("vm.vfs_cache_pressure",
                    "How eagerly the kernel reclaims file-cache memory. Lower favours keeping file data cached."),
            new Key("vm.dirty_ratio",
                    "Percent of RAM that can hold unsaved file writes before writers are throttled."),
            new Key("vm.dirty_background_ratio",
                    "Percent of RAM of unsaved writes at which background flushing starts."),
            new Key("vm.overcommit_memory",
                    "The kernel's memory overcommit policy (0 heuristic, 1 always, 2 strict)."),
            new Key("net.core.rmem_max",
                    "The largest receive buffer a network socket may request, in bytes."),
            new Key("net.core.wmem_max",
                    "The largest send buffer a network socket may request, in bytes."),
            new Key("net.ipv4.tcp_congestion_control",
                    "The TCP congestion algorithm name (also on the Kernel depth card)."),
            new Key("kernel.sched_autogroup_enabled",
                    "Whether the scheduler groups tasks by session automatically (0/1)."),
            new Key("fs.file-max",
                    "The system-wide ceiling on open files."),
    };

    private SysctlData() {
    }

    /** The Key for an exact sysctl name, or null — the
     *  only names a read command is ever built for. */
    public static Key keyFor(String name) {
        if (name == null) return null;
        for (Key k : KEYS) {
            if (k.name.equals(name)) return k;
        }
        return null;
    }

    /** True when a path is one of the table's read paths. */
    public static boolean isSysctlPath(String path) {
        if (path == null) return false;
        for (Key k : KEYS) {
            if (k.path.equals(path)) return true;
        }
        return false;
    }

    /**
     * A raw sysctl read, cleaned for display: trimmed,
     * inner runs of whitespace folded to single spaces
     * (tcp_rmem-style values arrive tab-separated), capped
     * in length. An empty or unreadable read cleans to ""
     * — the page shows "unavailable", never a guess.
     */
    public static String cleanValue(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceAll("\\s+", " ");
        if (s.length() > 96) s = s.substring(0, 96);
        return s;
    }

    /**
     * The recipe script: the current values as comments
     * plus the read commands, with the write lines present
     * but COMMENTED OUT — the script as generated can be
     * run end to end and changes nothing; a user who wants
     * a write uncomments it by hand, on their own device,
     * knowing the value they read first. Values the helper
     * could not read are noted as unread.
     */
    public static String recipe(Map<String, String> valuesByName) {
        Map<String, String> values = valuesByName == null
                ? new LinkedHashMap<>() : valuesByName;
        StringBuilder sb = new StringBuilder();
        sb.append("# Gx Galaxy — sysctl values on this phone\n");
        sb.append("#\n");
        sb.append("# Read-only as generated: every write line below\n");
        sb.append("# is commented out. Gx Galaxy does not run this\n");
        sb.append("# script. If you uncomment a write, you are\n");
        sb.append("# changing kernel behaviour on your own device —\n");
        sb.append("# the value shown above it is what the phone had\n");
        sb.append("# when this was generated, so you can put it back.\n");
        for (Key k : KEYS) {
            String v = values.get(k.name);
            sb.append("\n# ").append(k.name).append(" — ")
                    .append(k.about).append('\n');
            if (v == null || v.isEmpty()) {
                sb.append("# (not read — no helper, or the phone\n");
                sb.append("#  does not expose this value)\n");
                sb.append("# sysctl -n ").append(k.name).append('\n');
            } else {
                sb.append("# current value: ").append(v).append('\n');
                sb.append("sysctl -n ").append(k.name).append('\n');
                sb.append("# sysctl -w ").append(k.name)
                        .append("=").append(v.replace(' ', '_'))
                        .append("   # <- writing the CURRENT value "
                                + "back changes nothing\n");
            }
        }
        sb.append("\n# End of the sysctl recipe.\n");
        return sb.toString();
    }
}
