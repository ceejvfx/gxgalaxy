package com.cjd.gxgalaxy;

/**
 * Custom Lobby wallpapers (Wave 4, DECIDE item 10): the
 * user may dress the Lobby with their own looping video or
 * animated GIF instead of a drawn sky. The v0.4 themes were
 * approved as drawn art; a user-picked moving backdrop is
 * the bigger weight/battery step the study held for a
 * decision — Dec 6's blanket approval is that decision.
 *
 * The rules that keep it honest and light:
 *   - Only two kinds: video and GIF. Anything else is
 *     refused at pick time, not half-supported.
 *   - When Android's battery saver is on, the wallpaper
 *     does not animate — a still frame stands in — and the
 *     theme page says so. Motion is the first thing a
 *     battery saver exists to stop.
 *   - A file that has gone away falls back to the drawn
 *     theme, never to a black Lobby.
 *
 * Pure: kind detection and the animate decision are
 * desktop-tested; the players are MainActivity's job.
 */
public final class LobbyWallpaper {

    public static final int KIND_NONE = 0;
    public static final int KIND_VIDEO = 1;
    public static final int KIND_GIF = 2;

    private LobbyWallpaper() {
    }

    /**
     * The kind for a picked file, from its mime type first
     * and its file name second (some pickers report a
     * generic mime for GIFs). KIND_NONE for anything that
     * is neither — the picker refuses those.
     */
    public static int kindFor(String mime, String name) {
        if (mime != null) {
            String m = mime.trim().toLowerCase(java.util.Locale.US);
            if (m.startsWith("video/")) return KIND_VIDEO;
            if (m.equals("image/gif")) return KIND_GIF;
        }
        if (name != null) {
            String n = name.trim().toLowerCase(java.util.Locale.US);
            if (n.endsWith(".gif")) return KIND_GIF;
            if (n.endsWith(".mp4") || n.endsWith(".webm")
                    || n.endsWith(".mkv") || n.endsWith(".3gp")) {
                return KIND_VIDEO;
            }
        }
        return KIND_NONE;
    }

    public static String kindName(int kind) {
        switch (kind) {
            case KIND_VIDEO: return "Video";
            case KIND_GIF: return "GIF";
            default: return "None";
        }
    }

    /**
     * Whether the wallpaper should actually move right
     * now: a custom wallpaper exists, and the phone's
     * battery saver is off. (Playback also pauses whenever
     * the Lobby leaves the screen — that half is the
     * view's own attach handling, not a policy decision.)
     */
    public static boolean shouldAnimate(int kind, boolean batterySaverOn) {
        return kind != KIND_NONE && !batterySaverOn;
    }
}
