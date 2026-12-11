package com.cjd.gxgalaxy;

/** What's new (v0.15): one short list per release, shown
 *  once after an update (never on a fresh install — the
 *  setup wizard is that first run) and readable any time
 *  from Settings -> About. Pure logic: desktop-tested. */
public final class WhatsNew {
    public static final int CURRENT = 15;
    public static final String TITLE = "What's new in Gx Galaxy 0.15";
    public static final String[] ITEMS = {
        "Light, Dark or System appearance (Settings -> Lobby theme). The in-game bar stays dark over games.",
        "Six accent colours, now tinting tabs and links too.",
        "Haptics and an Animations switch in Settings.",
        "Per-game profile: Boost on launch, game bar on launch, and an FPS overlay switch, saved per game.",
        "FPS overlay: true game FPS with Shizuku/Root; without a helper it honestly shows the measured display cadence, labelled as not game FPS.",
        "Quick Settings tile: add the Gx game bar tile to toggle the bar for your picked game.",
        "Crash report can now be copied in one tap.",
        "Works offline \u2014 online just makes it better. Only AI Chat, the mini browser, update checks and the ping reading use the internet, and they say so.",
    };
    private WhatsNew() {}
    /** Show once after an update. lastSeen 0 with the wizard
     *  done means an older build that never recorded a
     *  version: that IS an update, so it shows. A fresh
     *  install (wizard not done) never sees it. */
    public static boolean shouldShow(int lastSeen, int current,
                                     boolean wizardDone) {
        if (!wizardDone) return false;
        return lastSeen < current;
    }
    public static String body() {
        StringBuilder sb = new StringBuilder();
        for (String item : ITEMS) sb.append("\u2022 ").append(item).append("\n\n");
        return sb.toString().trim();
    }
}
