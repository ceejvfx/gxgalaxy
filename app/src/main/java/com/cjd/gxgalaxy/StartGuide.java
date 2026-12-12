package com.cjd.gxgalaxy;

/** Plain-language guidance (v0.16): the simple guide text and
 *  the empty-state choices. Pure logic, desktop-tested: every
 *  empty screen offers a real next action, never a dead end.
 *  Gx Galaxy is in development (ZGDNEXT); the guide says so. */
public final class StartGuide {
    public static final int ADD_GAME = 0;
    public static final int CLEAR_SEARCH = 1;
    public static final int GO_TO_GAMES = 2;

    private StartGuide() {}

    /** Games list empty state: no games at all -> add one;
     *  a search with no match -> clear it. */
    public static int gamesEmptyAction(boolean libraryEmpty,
                                       boolean searching) {
        if (searching) return CLEAR_SEARCH;
        return libraryEmpty ? ADD_GAME : GO_TO_GAMES;
    }

    public static String gamesEmptyLabel(int action) {
        switch (action) {
            case CLEAR_SEARCH: return "Clear search";
            case GO_TO_GAMES: return "Go to Games";
            default: return "Add a game";
        }
    }

    public static final String HELP_TEXT =
            "Gx Galaxy is your game space: pick a game, boost, "
            + "and play with a helpful bar over the game. It is "
            + "in development \u2014 an early build, free to try.\n\n"
            + "Start here\n"
            + "1  Add a game (Games tab, Add a game) if your game "
            + "is not listed.\n"
            + "2  In the Lobby, pick the game, then tap "
            + "BOOST & PLAY.\n"
            + "3  In the game, open the game bar from the edge "
            + "handle for tools like crosshair, FPS, recording "
            + "and music.\n\n"
            + "Which mode should I pick?\n"
            + "No root \u2014 best for most phones, and the "
            + "default. Everything main works; you only approve "
            + "Android permission screens you choose.\n"
            + "Shizuku \u2014 fast, no root. Needs the free "
            + "Shizuku helper app. Unlocks true FPS and a deeper "
            + "boost.\n"
            + "Root \u2014 only if your phone is already rooted "
            + "(for example Magisk). Deepest tools.\n\n"
            + "Permissions are optional. Each one in Settings, "
            + "Setup says what it unlocks. Skip any you do not "
            + "want \u2014 the rest still works.\n\n"
            + "Works offline \u2014 online just makes it better. "
            + "Only AI Chat, the mini browser, update checks and "
            + "the ping reading use the internet, and they say so.";
}
