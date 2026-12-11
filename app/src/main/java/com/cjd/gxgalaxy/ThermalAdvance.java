package com.cjd.gxgalaxy;

/**
 * Thermal Advance (Wave 3): staged responses to battery
 * temperature during a session, fed by the watcher's
 * existing temperature sampling.
 *
 * Three thresholds, three answers:
 *
 *   WARN     (42 °C) — tell the player the phone is
 *              getting warm.
 *   SUGGEST  (45 °C) — say plainly that dropping a mode
 *              would help.
 *   CRITICAL (48 °C) — when Thermal Advance is on for the
 *              game (or the session runs Max+, where the
 *              cut-off is mandatory), the performance mode
 *              drops to Balance by itself. This is the one
 *              automatic action, and the session record
 *              says it happened.
 *
 * The machine is deliberately dull: a stage only ever
 * rises on an upward crossing, each stage fires once, and
 * everything re-arms only after the phone cools well below
 * the warn line — a temperature wobbling around a
 * threshold must not spam events or flap the mode. Pure,
 * so the whole behaviour is desktop-tested with fed
 * temperature series.
 */
public final class ThermalAdvance {

    public static final float WARN_C = 42f;
    public static final float SUGGEST_C = 45f;
    public static final float CRITICAL_C = 48f;
    /** Re-arm only once the phone is clearly cool again. */
    public static final float REARM_C = 39f;

    public enum Event { NONE, WARN, SUGGEST, CRITICAL }

    private int stage; // 0 none, 1 warned, 2 suggested, 3 critical

    public ThermalAdvance() {
        stage = 0;
    }

    /** The highest stage reached since the last re-arm. */
    public int stage() {
        return stage;
    }

    /**
     * Feeds one temperature reading (°C; a negative reading
     * means "no reading" and changes nothing) and returns
     * the event that crossing produced, or NONE.
     */
    public Event feed(float tempC) {
        if (tempC < 0) return Event.NONE;
        if (tempC < REARM_C) {
            stage = 0;
            return Event.NONE;
        }
        if (tempC >= CRITICAL_C && stage < 3) {
            stage = 3;
            return Event.CRITICAL;
        }
        if (tempC >= SUGGEST_C && stage < 2) {
            stage = 2;
            return Event.SUGGEST;
        }
        if (tempC >= WARN_C && stage < 1) {
            stage = 1;
            return Event.WARN;
        }
        return Event.NONE;
    }

    /** The plain line for one event at one temperature —
     *  the same words the watcher logs and the overlay
     *  shows, so the record and the moment cannot drift. */
    public static String lineFor(Event event, float tempC) {
        int t = Math.round(tempC);
        switch (event) {
            case WARN:
                return "Thermal Advance: the phone is getting "
                        + "warm (" + t + " °C).";
            case SUGGEST:
                return "Thermal Advance: " + t + " °C — dropping "
                        + "a performance mode would help it cool.";
            case CRITICAL:
                return "Thermal Advance: " + t + " °C — dropped "
                        + "to Balance to protect the phone.";
            default:
                return "";
        }
    }
}
