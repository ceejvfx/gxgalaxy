package com.cjd.gxgalaxy;

/** What's new (v0.18): one short list per release, shown
 *  once after an update (never on a fresh install — the
 *  setup wizard is that first run) and readable any time
 *  from Settings -> About. Pure logic: desktop-tested. */
public final class WhatsNew {
    public static final int CURRENT = 18;
    public static final String TITLE = "What's new in Gx Galaxy 0.18";
    public static final String[] ITEMS = {
        "The Back button now walks back inside the app: sub-pages return to their parent, the wizard steps back, a Games search clears, and Games/Settings return to the Lobby. At the Lobby, Back twice exits.",
        "In a game, Back closes the game bar, wings, mini windows and full-screen covers instead of reaching the game underneath.",
        "In development \u2014 early build, free to try.",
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
