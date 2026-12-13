package com.cjd.gxgalaxy;

/** What's new (v0.21): one short list per release, shown
 *  once after an update (never on a fresh install — the
 *  setup wizard is that first run) and readable any time
 *  from Settings -> About. Pure logic: desktop-tested. */
public final class WhatsNew {
    public static final int CURRENT = 21;
    public static final String TITLE = "What's new in Gx Galaxy 0.21";
    public static final String[] ITEMS = {
        "Every pop-up is now a modern rounded card with big stacked buttons \u2014 confirmations, pickers, Help and What's new can all be scrolled properly inside the card, the title and buttons always stay on screen, and Back or a tap outside closes it. Closing a card never stops a boost, session or download already running.",
        "Report a problem is here: Settings -> Start here opens a feedback form \u2014 describe the bug or idea, attach a screenshot if it helps, and send it by email or share it. The app/version and phone lines it adds are shown first, the draft saves offline on your phone, and nothing is sent until you press Send in your own app.",
        "In a game, the small help and picker windows over the game scroll the same way, with the close mark always visible at the top.",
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
