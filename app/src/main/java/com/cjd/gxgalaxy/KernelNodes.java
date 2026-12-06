package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;

/**
 * Kernel depth (Wave 3, Root tier): the small set of
 * /sys and /proc/sys nodes Gx Galaxy may read — and, for a
 * few of them, write with the found value saved for
 * restore.
 *
 * The discipline is the charging control's, widened: only
 * the exact paths tabled here are ever touched, each write
 * value is validated against the kind of thing that node
 * holds, and a node that does not answer on a given phone
 * is reported as unavailable — never worked around, never
 * faked. Vendor kernels name their GPU nodes differently,
 * so the GPU rows are candidate lists: the first one that
 * answers is the phone's.
 *
 * Pure: the tables and the parsers are desktop-tested, and
 * {@link PrivCommands} builds its read/write lines only
 * from what this class approves.
 */
public final class KernelNodes {

    /** What a writable node holds — decides how a candidate
     *  write value is validated. */
    public enum Kind { GOVERNOR, SCHEDULER, TCP, GPU_GOVERNOR }

    // GPU (Qualcomm kgsl is the table we can stand behind;
    // other vendors' GPU nodes are not standardised enough
    // to name honestly, so they simply read as unavailable).
    public static final String[] GPU_GOVERNOR_PATHS = {
            "/sys/class/kgsl/kgsl-3d0/devfreq/governor"};
    public static final String[] GPU_FREQ_PATHS = {
            "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
            "/sys/class/kgsl/kgsl-3d0/gpuclk"};

    // Block devices whose I/O scheduler a game cares about.
    public static final String[] IO_DEVICES = {"sda", "mmcblk0", "sdb"};

    public static String ioSchedulerPath(String device) {
        if (device == null) return null;
        for (String d : IO_DEVICES) {
            if (d.equals(device)) {
                return "/sys/block/" + d + "/queue/scheduler";
            }
        }
        return null;
    }

    // TCP congestion control: the current algorithm and the
    // list the kernel offers.
    public static final String TCP_CURRENT_PATH =
            "/proc/sys/net/ipv4/tcp_congestion_control";
    public static final String TCP_AVAILABLE_PATH =
            "/proc/sys/net/ipv4/tcp_available_congestion_control";

    private KernelNodes() {
    }

    /** The writable kind a path holds, or null when the
     *  path is not one of ours at all. */
    public static Kind kindOf(String path) {
        if (path == null) return null;
        for (int cpu = 0; cpu <= 15; cpu++) {
            if (path.equals("/sys/devices/system/cpu/cpu" + cpu
                    + "/cpufreq/scaling_governor")) {
                return Kind.GOVERNOR;
            }
        }
        for (String p : GPU_GOVERNOR_PATHS) {
            if (p.equals(path)) return Kind.GPU_GOVERNOR;
        }
        for (String d : IO_DEVICES) {
            if (ioSchedulerPath(d).equals(path)) return Kind.SCHEDULER;
        }
        if (TCP_CURRENT_PATH.equals(path)) return Kind.TCP;
        return null;
    }

    /** True for every path Gx Galaxy may READ through the
     *  helper: the writables, plus the read-only readouts. */
    public static boolean isReadable(String path) {
        if (path == null) return false;
        if (kindOf(path) != null) return true;
        for (String p : GPU_FREQ_PATHS) {
            if (p.equals(path)) return true;
        }
        return TCP_AVAILABLE_PATH.equals(path);
    }

    /** True when a value may be written to a node of the
     *  given kind. Governor and congestion names are plain
     *  lowercase words; scheduler names may carry a hyphen
     *  ("mq-deadline"). Nothing with spaces or punctuation
     *  ever reaches a kernel node. */
    public static boolean isValidValue(Kind kind, String value) {
        if (kind == null || value == null) return false;
        if (value.isEmpty() || value.length() > 32) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '_'
                    || (c == '-' && kind == Kind.SCHEDULER);
            if (!ok) return false;
        }
        return true;
    }

    /**
     * The active I/O scheduler in a scheduler file's
     * content: the kernel prints every choice and brackets
     * the live one — "none [mq-deadline] kyber bfq". Null
     * when no bracketed name is present.
     */
    public static String schedulerActive(String content) {
        if (content == null) return null;
        int open = content.indexOf('[');
        int close = open < 0 ? -1 : content.indexOf(']', open + 1);
        if (open < 0 || close < 0 || close == open + 1) return null;
        String name = content.substring(open + 1, close).trim();
        return isValidValue(Kind.SCHEDULER, name) ? name : null;
    }

    /** Every scheduler a scheduler file offers, in order. */
    public static List<String> schedulerChoices(String content) {
        List<String> out = new ArrayList<>();
        if (content == null) return out;
        for (String tok : content.trim().split("\\s+")) {
            String name = tok.replace("[", "").replace("]", "");
            if (isValidValue(Kind.SCHEDULER, name)
                    && !out.contains(name)) {
                out.add(name);
            }
        }
        return out;
    }

    /** The first whitespace-separated word of a node's
     *  content — the shape single-value nodes (governor,
     *  TCP current) print. Null for empty content. */
    public static String firstWord(String content) {
        if (content == null) return null;
        String t = content.trim();
        if (t.isEmpty()) return null;
        int sp = t.indexOf(' ');
        String w = sp < 0 ? t : t.substring(0, sp);
        int nl = w.indexOf('\n');
        if (nl >= 0) w = w.substring(0, nl);
        return w.isEmpty() ? null : w;
    }

    /** A space-separated list of names (the TCP available
     *  file's shape), cleaned and de-duplicated. */
    public static List<String> wordList(String content, Kind kind) {
        List<String> out = new ArrayList<>();
        if (content == null) return out;
        for (String tok : content.trim().split("\\s+")) {
            if (isValidValue(kind, tok) && !out.contains(tok)) {
                out.add(tok);
            }
        }
        return out;
    }

    /** A frequency node's raw figure, in Hz, or -1 when the
     *  content is not a plain number. */
    public static long freqHz(String content) {
        String w = firstWord(content);
        if (w == null) return -1;
        try {
            long v = Long.parseLong(w);
            return v > 0 ? v : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
