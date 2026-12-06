package com.cjd.gxgalaxy;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * The Android side of the achievements (v0.11): folds the
 * session log through {@link Achievements}, keeps the
 * unlocked tiers in the store, and queues tier-ups for
 * their celebration — a toast in the app, a line from the
 * companion in the game.
 *
 * The FIRST evaluation on a phone seeds the stored tiers
 * silently: the player's history before v0.11 is real, and
 * its tiers are simply true — they are not "new", and no
 * volley of unlock toasts fires for a past the player
 * already lived. Only tier-ups after the seed queue a
 * celebration.
 */
public final class AchievementCenter {

    private static final String KEY_UNLOCKED = "ach_unlocked";
    private static final String KEY_PENDING = "ach_pending";
    private static final String KEY_SEEDED = "ach_seeded";

    private AchievementCenter() {
    }

    /** The player's current stats, folded from the log. */
    public static Achievements.Stats stats(Context ctx) {
        GxStore store = GxStore.of(ctx);
        List<GameStore.Session> sessions = GameStore.loadSessions(store);
        long tz = TimeZone.getDefault().getOffset(System.currentTimeMillis());
        return Achievements.statsFrom(sessions, tz);
    }

    /** The stored unlocked tiers (id → tier). */
    public static Map<String, Integer> unlocked(Context ctx) {
        GxStore store = GxStore.of(ctx);
        Map<String, Integer> out = new java.util.LinkedHashMap<>();
        String json = store.get(KEY_UNLOCKED);
        if (json != null) {
            Object parsed = MiniJson.parse(json);
            if (parsed instanceof Map) {
                for (Map.Entry<?, ?> e
                        : ((Map<?, ?>) parsed).entrySet()) {
                    if (e.getKey() instanceof String
                            && e.getValue() instanceof Number) {
                        out.put((String) e.getKey(),
                                ((Number) e.getValue()).intValue());
                    }
                }
            }
        }
        return out;
    }

    private static void saveUnlocked(GxStore store,
                                     Map<String, Integer> tiers) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Integer> e : tiers.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(MiniJson.quote(e.getKey())).append(':')
                    .append(e.getValue().intValue());
        }
        sb.append('}');
        store.put(KEY_UNLOCKED, sb.toString());
    }

    /**
     * Re-evaluates the log and stores the result. Returns
     * the tier-ups that are NEW since the last evaluation
     * (and queues them for celebration). On the very first
     * run it seeds silently and returns an empty list.
     * Called when a session is recorded and when the app
     * resumes — cheap, and the log is small.
     */
    public static List<Achievements.Unlock> refresh(Context ctx) {
        GxStore store = GxStore.of(ctx);
        Map<String, Integer> now = Achievements.evaluate(stats(ctx));
        if (!"1".equals(store.get(KEY_SEEDED))) {
            saveUnlocked(store, now);
            store.put(KEY_SEEDED, "1");
            return new ArrayList<>();
        }
        Map<String, Integer> before = unlocked(ctx);
        List<Achievements.Unlock> fresh =
                Achievements.newlyUnlocked(before, now);
        saveUnlocked(store, now);
        if (!fresh.isEmpty()) {
            List<String> pending = pending(ctx);
            for (Achievements.Unlock u : fresh) {
                pending.add(u.def.id + ":" + u.tier);
            }
            savePending(store, pending);
        }
        return fresh;
    }

    /** Queued celebrations as "id:tier" entries. */
    public static List<String> pending(Context ctx) {
        return pendingOf(GxStore.of(ctx));
    }

    private static List<String> pendingOf(GxStore store) {
        List<String> out = new ArrayList<>();
        String json = store.get(KEY_PENDING);
        if (json != null) {
            Object parsed = MiniJson.parse(json);
            if (parsed instanceof List) {
                for (Object o : (List<?>) parsed) {
                    if (o instanceof String) out.add((String) o);
                }
            }
        }
        return out;
    }

    private static void savePending(GxStore store, List<String> pending) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < pending.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(MiniJson.quote(pending.get(i)));
        }
        sb.append(']');
        store.put(KEY_PENDING, sb.toString());
    }

    /** Takes the whole pending queue (the caller celebrates
     *  and clears): returns display labels, oldest first. */
    public static List<String> takePendingLabels(Context ctx) {
        GxStore store = GxStore.of(ctx);
        List<String> raw = pendingOf(store);
        List<String> labels = new ArrayList<>();
        for (String entry : raw) {
            labels.add(labelFor(entry));
        }
        if (!raw.isEmpty()) savePending(store, new ArrayList<>());
        return labels;
    }

    /** Takes just the first pending celebration (the
     *  companion speaks one at a time): its label, or null. */
    public static String takeFirstPendingLabel(Context ctx) {
        GxStore store = GxStore.of(ctx);
        List<String> raw = pendingOf(store);
        if (raw.isEmpty()) return null;
        String first = raw.remove(0);
        savePending(store, raw);
        return labelFor(first);
    }

    private static String labelFor(String entry) {
        int cut = entry == null ? -1 : entry.lastIndexOf(':');
        if (cut <= 0) return "Achievement unlocked";
        Achievements.Def def = Achievements.byId(entry.substring(0, cut));
        int tier = 0;
        try {
            tier = Integer.parseInt(entry.substring(cut + 1).trim());
        } catch (NumberFormatException ignored) {
        }
        if (def == null) return "Achievement unlocked";
        return def.name + " — " + Achievements.tierName(tier);
    }
}
