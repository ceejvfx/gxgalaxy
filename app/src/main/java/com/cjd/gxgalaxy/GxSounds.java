package com.cjd.gxgalaxy;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;

/**
 * The game bar's small voice (v0.8): short synthesized blips
 * for opening the bar and tapping tiles — generated tones,
 * no audio assets, a few milliseconds each. Off by default
 * (Settings → UI sounds); a game space stays silent until
 * asked otherwise.
 *
 * One ToneGenerator is kept for the process and reused;
 * every call is guarded, because a tone is never worth a
 * crash, and the volume is kept low on purpose.
 */
public final class GxSounds {

    private static ToneGenerator tones;

    private GxSounds() {
    }

    private static ToneGenerator gen() {
        if (tones == null) {
            try {
                tones = new ToneGenerator(
                        AudioManager.STREAM_MUSIC, 35);
            } catch (Throwable bad) {
                tones = null;
            }
        }
        return tones;
    }

    /** Two rising tones: the bar is opening. */
    public static void barOpen(Context ctx) {
        if (!GxStore.of(ctx).uiSounds()) return;
        ToneGenerator g = gen();
        if (g == null) return;
        try {
            g.startTone(ToneGenerator.TONE_PROP_BEEP, 70);
        } catch (Throwable ignored) {
        }
    }

    /** One short tick: a tile answered the finger. */
    public static void tileTap(Context ctx) {
        if (!GxStore.of(ctx).uiSounds()) return;
        ToneGenerator g = gen();
        if (g == null) return;
        try {
            g.startTone(ToneGenerator.TONE_PROP_BEEP2, 45);
        } catch (Throwable ignored) {
        }
    }
}
