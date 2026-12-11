package com.cjd.gxgalaxy;

import android.view.HapticFeedbackConstants;
import android.view.View;

/** Haptics (v0.15): small taps of feedback on buttons, tabs
 *  and switches. One switch in Settings turns them off;
 *  performHapticFeedback itself honours the phone's own
 *  touch-feedback setting, so a phone set to silent stays
 *  silent. Never throws. */
final class GxHaptics {
    private GxHaptics() {}
    static void tap(View v) {
        tick(v, HapticFeedbackConstants.VIRTUAL_KEY);
    }
    static void confirm(View v) {
        // CONFIRM exists from API 30; VIRTUAL_KEY before that.
        tick(v, android.os.Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.VIRTUAL_KEY);
    }
    private static void tick(View v, int constant) {
        if (v == null) return;
        try {
            if (!GxStore.of(v.getContext()).hapticsOn()) return;
            v.performHapticFeedback(constant);
        } catch (Throwable ignored) {
        }
    }
}
