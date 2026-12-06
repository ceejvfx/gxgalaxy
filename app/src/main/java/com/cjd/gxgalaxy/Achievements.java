package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The player identity layer's honours (v0.11): a small set
 * of local achievements over the session log, each with
 * three tiers — Bronze, Silver, Gold — shown as frames on
 * the Career page. Everything is computed from the sessions
 * Gx Galaxy already records; nothing leaves the phone and
 * there is no server, no account, no score to compare
 * against anyone else. They exist to make the player's own
 * history visible, the way a console career page does.
 *
 * Pure logic: the stats are folded out of the session list
 * here (with the phone's UTC offset passed in, so "night"
 * and "day" mean the player's local ones), tiers are looked
 * up against fixed thresholds, and the diff between two
 * evaluations is what an unlock celebration fires on.
 */
public final class Achievements {

    public static final int TIER_NONE = 0;
    public static final int TIER_BRONZE = 1;
    public static final int TIER_SILVER = 2;
    public static final int TIER_GOLD = 3;

    public static final String[] TIER_NAMES = {
            "Not yet", "Bronze", "Silver", "Gold"};

    /** Frame colours per tier (ARGB) — the Career page draws
     *  achievement cards edged in these. */
    public static final int[] TIER_COLORS = {
            0xFF3A415E, 0xFFCD7F32, 0xFFC0C6D4, 0xFFFFD34D};

    private static final long HOUR_MS = 3_600_000L;
    private static final long DAY_MS = 86_400_000L;

    /** One achievement: what it counts, and the three
     *  thresholds its tiers stand at (in the metric's own
     *  unit — sessions, games, milliseconds, days). */
    public static final class Def {
        public final String id;
        public final String name;
        public final String unit;
        public final long[] thresholds;

        Def(String id, String name, String unit, long... thresholds) {
            this.id = id;
            this.name = name;
            this.unit = unit;
            this.thresholds = thresholds;
        }
    }

    public static final Def SESSIONS = new Def(
            "sessions", "Seasoned player", "sessions",
            1, 10, 50);
    public static final Def COLLECTOR = new Def(
            "collector", "Game collector", "games in your library played",
            3, 5, 10);
    public static final Def MARATHON = new Def(
            "marathon", "Marathon", "in one session",
            30 * 60_000L, HOUR_MS, 2 * HOUR_MS);
    public static final Def NIGHT_OWL = new Def(
            "nightowl", "Night owl", "late-night sessions",
            1, 5, 15);
    public static final Def PLAYTIME = new Def(
            "playtime", "Time well spent", "of playtime",
            HOUR_MS, 10 * HOUR_MS, 50 * HOUR_MS);
    public static final Def REGULAR = new Def(
            "regular", "Regular", "different days played",
            2, 7, 30);

    public static final Def[] ALL = {
            SESSIONS, COLLECTOR, MARATHON, NIGHT_OWL, PLAYTIME, REGULAR};

    /** The folded figures the tiers read. */
    public static final class Stats {
        public int sessions;
        public int games;
        public long longestMs;
        public int nightSessions;
        public long totalMs;
        public int daysPlayed;
    }

    private Achievements() {
    }

    public static Def byId(String id) {
        for (Def d : ALL) {
            if (d.id.equals(id)) return d;
        }
        return null;
    }

    public static String tierName(int tier) {
        return TIER_NAMES[tier < 0 || tier > 3 ? 0 : tier];
    }

    public static int tierColor(int tier) {
        return TIER_COLORS[tier < 0 || tier > 3 ? 0 : tier];
    }

    /**
     * Folds the session log into stats. A session counts on
     * the local day it STARTED (the same rule the app's
     * playtime figures use), and it is a night session when
     * it starts at or after 22:00 or before 05:00 local.
     * Sessions with no real duration (still open, or a
     * broken record) count as sessions played but add no
     * time anywhere.
     */
    public static Stats statsFrom(List<GameStore.Session> sessions,
                                  long tzOffsetMs) {
        Stats st = new Stats();
        if (sessions == null) return st;
        java.util.Set<String> games = new java.util.HashSet<>();
        java.util.Set<Long> days = new java.util.HashSet<>();
        for (GameStore.Session s : sessions) {
            if (s == null) continue;
            st.sessions++;
            if (s.pkg != null && !s.pkg.isEmpty()) games.add(s.pkg);
            long dur = GameStore.durationMs(s);
            st.totalMs += dur;
            if (dur > st.longestMs) st.longestMs = dur;
            long local = s.startMs + tzOffsetMs;
            days.add(Math.floorDiv(local, DAY_MS));
            long hour = Math.floorMod(local, DAY_MS) / HOUR_MS;
            if (hour >= 22 || hour < 5) st.nightSessions++;
        }
        st.games = games.size();
        st.daysPlayed = days.size();
        return st;
    }

    /** The metric a def reads out of the stats. */
    public static long metric(Def def, Stats st) {
        if (def == SESSIONS) return st.sessions;
        if (def == COLLECTOR) return st.games;
        if (def == MARATHON) return st.longestMs;
        if (def == NIGHT_OWL) return st.nightSessions;
        if (def == PLAYTIME) return st.totalMs;
        if (def == REGULAR) return st.daysPlayed;
        return 0;
    }

    /** The tier a metric has reached: how many thresholds
     *  it meets or passes. */
    public static int tierOf(Def def, long metricValue) {
        int tier = TIER_NONE;
        for (long t : def.thresholds) {
            if (metricValue >= t) tier++;
        }
        return tier;
    }

    /** Every def's current tier, in catalogue order. */
    public static Map<String, Integer> evaluate(Stats st) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Def d : ALL) {
            out.put(d.id, tierOf(d, metric(d, st)));
        }
        return out;
    }

    /** One tier-up: the def and the tier just reached. */
    public static final class Unlock {
        public final Def def;
        public final int tier;

        Unlock(Def def, int tier) {
            this.def = def;
            this.tier = tier;
        }

        /** "Game collector — Gold" for toasts and the
         *  companion's celebration line. */
        public String label() {
            return def.name + " — " + tierName(tier);
        }
    }

    /** The tier-ups between two evaluations: a def appears
     *  once, at its NEW tier, when that tier is higher than
     *  the old one. A first evaluation (empty old map) treats
     *  everything as already known — the caller seeds the
     *  stored map silently on first run instead of firing a
     *  volley of celebrations for history the player lived
     *  before achievements existed; this method simply diffs
     *  what it is given. */
    public static List<Unlock> newlyUnlocked(
            Map<String, Integer> before, Map<String, Integer> after) {
        List<Unlock> out = new ArrayList<>();
        if (after == null) return out;
        for (Def d : ALL) {
            int now = after.getOrDefault(d.id, 0);
            int was = before == null ? 0 : before.getOrDefault(d.id, 0);
            if (now > was) out.add(new Unlock(d, now));
        }
        return out;
    }

    /** Progress toward the next tier, for the Career page:
     *  "12 / 50 sessions" under a Silver frame, or the
     *  finished line at Gold. Durations format as the
     *  family's compact playtime ("2 h 05 m" style is the
     *  caller's job — here the raw figure rides along). */
    public static long nextThreshold(Def def, int tier) {
        if (tier < 0) tier = 0;
        return tier >= 3 ? -1 : def.thresholds[tier];
    }
}
