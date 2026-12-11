package com.cjd.gxgalaxy;

/**
 * The mini companion's voice (v0.8): short lines for the
 * moments a session produces — it starts, a boost finishes,
 * the battery runs low, the ping turns bad. Our own lines,
 * playful but plain English, kept short enough to read at a
 * glance over a game.
 *
 * Picking rotates through a pool by a caller-kept counter,
 * so the same line does not repeat back-to-back. A character
 * pack may carry its own lines for an event; those win over
 * these pools (see {@link CharPack.Pack#lineFor}).
 *
 * Pure logic — the pools and the rotation are testable
 * without a phone.
 */
public final class CompanionLines {

    public static final int SESSION_START = 0;
    public static final int BOOST_DONE = 1;
    public static final int LOW_BATTERY = 2;
    public static final int PING_BAD = 3;
    /** Session time reminders (Wave 4): the companion
     *  speaks the reminder line the overlay composes (it
     *  carries the actual minutes, so the pool below is a
     *  fallback for direct picks only). */
    public static final int REMINDER = 4;
    public static final int EVENT_COUNT = 5;

    /** The pack-format key for an event (see CharPack). */
    public static final String[] EVENT_KEYS = {
            "session_start", "boost_done", "low_battery", "ping_bad",
            "reminder"};

    private static final String[][] POOLS = {
            {   // session start
                    "Let's go — good luck in there!",
                    "Game face on. I'm right here with you.",
                    "New match, new chances. Have fun!",
                    "You play the game — I'll watch the numbers.",
            },
            {   // boost done
                    "All cleaned up — more room to breathe.",
                    "Boost done. Feels smoother already.",
                    "Background apps tucked away. You're set.",
            },
            {   // low battery
                    "Battery is getting low — a charger soon would help.",
                    "Power check: we're under 20%. Just a heads-up!",
                    "Low battery — let's make these games count.",
            },
            {   // ping bad
                    "Careful — the connection is wobbly right now.",
                    "Ping is spiking. Maybe hold off on that team fight.",
                    "That lag is the connection, not you.",
            },
            {   // reminder (fallback pool; the overlay usually
                // speaks the composed "playing for…" line)
                    "Time flies in there — stretch a little?",
                    "Quick breather? Your eyes will thank you.",
                    "Still going strong. Remember to blink!",
            },
    };

    /** Session-start greetings that use the player's name
     *  (v0.11): the wizard's offline profile gives the
     *  companion someone to greet. {name} is replaced by the
     *  stored player name. Our own lines, same spirit as the
     *  pools. */
    private static final String[] GREETINGS = {
            "Let's go, {name} — good luck in there!",
            "Welcome back, {name}. Game face on!",
            "Ready when you are, {name}. Have fun!",
            "{name} is in. I'll watch the numbers.",
    };

    private CompanionLines() {
    }

    /** A session-start greeting carrying the player's name,
     *  rotated like the pools. A blank name falls back to
     *  the plain session-start pool — she never greets a
     *  placeholder. */
    public static String greeting(String playerName, int rotation) {
        if (playerName == null || playerName.trim().isEmpty()) {
            return pick(SESSION_START, rotation);
        }
        int i = rotation % GREETINGS.length;
        if (i < 0) i += GREETINGS.length;
        return GREETINGS[i].replace("{name}", playerName.trim());
    }

    public static int clampEvent(int event) {
        return event < 0 || event >= EVENT_COUNT ? SESSION_START : event;
    }

    public static String keyFor(int event) {
        return EVENT_KEYS[clampEvent(event)];
    }

    public static int poolSize(int event) {
        return POOLS[clampEvent(event)].length;
    }

    /** The line for an event at a rotation counter — the
     *  caller increments the counter each time it asks, so
     *  consecutive lines differ. */
    public static String pick(int event, int rotation) {
        String[] pool = POOLS[clampEvent(event)];
        int i = rotation % pool.length;
        if (i < 0) i += pool.length;
        return pool[i];
    }
}
