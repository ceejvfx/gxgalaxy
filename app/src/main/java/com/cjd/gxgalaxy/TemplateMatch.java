package com.cjd.gxgalaxy;

/**
 * The AI Trigger's eyes (Wave 4): simple template matching
 * over downscaled frames — nothing more, and the app says
 * so wherever the feature is described. The user crops a
 * small picture from the screen (a button, an icon); while
 * the session runs, each captured frame is shrunk to a
 * fixed working width and the template is slid over it;
 * the best position's colour difference decides.
 *
 * This is plain template matching, not a neural network:
 * it finds the template where it looks (nearly) the same —
 * same size, same colours. A game that restyles the button
 * will fool it, and the settings page says exactly that.
 *
 * Pure pixel math over int[] ARGB arrays, desktop-tested.
 * The {@link Watch} half is the firing discipline: how
 * often frames are checked and how long after a fire the
 * trigger stays quiet, so a match that stays on screen
 * does not machine-gun the action.
 */
public final class TemplateMatch {

    /** Working width every frame is sampled down to before
     *  matching: big enough to recognise a button, small
     *  enough that a full slide stays cheap. */
    public static final int WORK_WIDTH = 192;

    private TemplateMatch() {
    }

    /**
     * Samples a source image (srcW × srcH ARGB pixels) down
     * to the working width, keeping the aspect; returns the
     * sampled pixels and writes {width, height} into outWH.
     * Nearest-neighbour sampling — honest and fast.
     */
    public static int[] downscale(int[] src, int srcW, int srcH,
                                  int[] outWH) {
        if (src == null || srcW <= 0 || srcH <= 0
                || src.length < srcW * srcH) return new int[0];
        int w = Math.min(WORK_WIDTH, srcW);
        int h = Math.max(1, (int) Math.round((double) srcH * w / srcW));
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy = (int) ((long) y * srcH / h);
            for (int x = 0; x < w; x++) {
                int sx = (int) ((long) x * srcW / w);
                out[y * w + x] = src[sy * srcW + sx];
            }
        }
        if (outWH != null && outWH.length >= 2) {
            outWH[0] = w;
            outWH[1] = h;
        }
        return out;
    }

    /** The match result: where the template's top-left
     *  landed in the working frame, and the score — 100 is
     *  a pixel-perfect match, 0 is no resemblance. */
    public static final class Hit {
        public final int x;
        public final int y;
        public final int scorePct;

        public Hit(int x, int y, int scorePct) {
            this.x = x;
            this.y = y;
            this.scorePct = scorePct;
        }
    }

    /**
     * Slides the template over the frame (both already at
     * working size) and returns the best position. The
     * score is 100 minus the mean per-channel absolute
     * difference as a percentage of 255 — computed over a
     * stride sample of the template's pixels so a big
     * template stays cheap. Null when the template cannot
     * fit the frame at all.
     */
    public static Hit bestMatch(int[] frame, int fw, int fh,
                                int[] tpl, int tw, int th) {
        if (frame == null || tpl == null
                || fw <= 0 || fh <= 0 || tw <= 0 || th <= 0
                || tw > fw || th > fh
                || frame.length < fw * fh || tpl.length < tw * th) {
            return null;
        }
        // Sample roughly every nth template pixel so at most
        // ~600 pixels are compared per position.
        int stride = 1;
        while ((tw / stride + 1) * (th / stride + 1) > 600) stride++;
        long bestDiff = Long.MAX_VALUE;
        int bestX = 0;
        int bestY = 0;
        for (int oy = 0; oy + th <= fh; oy++) {
            for (int ox = 0; ox + tw <= fw; ox++) {
                long diff = 0;
                for (int ty = 0; ty < th; ty += stride) {
                    int fRow = (oy + ty) * fw + ox;
                    int tRow = ty * tw;
                    for (int tx = 0; tx < tw; tx += stride) {
                        int a = frame[fRow + tx];
                        int b = tpl[tRow + tx];
                        diff += Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF))
                                + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF))
                                + Math.abs((a & 0xFF) - (b & 0xFF));
                    }
                }
                if (diff < bestDiff) {
                    bestDiff = diff;
                    bestX = ox;
                    bestY = oy;
                }
            }
        }
        int samples = (tw / stride + 1) * (th / stride + 1);
        double meanPerChannel = samples == 0 ? 255
                : (double) bestDiff / (samples * 3.0);
        int score = (int) Math.round(100.0 - meanPerChannel / 255.0 * 100.0);
        if (score < 0) score = 0;
        if (score > 100) score = 100;
        return new Hit(bestX, bestY, score);
    }

    /** A threshold is a percent 60..98; anything stored
     *  outside reads as the 85 default. */
    public static int clampThreshold(int pct) {
        if (pct < 60 || pct > 98) return 85;
        return pct;
    }

    /** True when a hit clears the threshold. */
    public static boolean fires(Hit hit, int thresholdPct) {
        return hit != null && hit.scorePct >= clampThreshold(thresholdPct);
    }

    /**
     * Maps a hit's CENTRE back from working-frame
     * coordinates to full-screen pixels — the point the
     * tap action fires at.
     */
    public static int[] hitCenterFull(Hit hit, int tplW, int tplH,
                                      int workW, int frameW, int frameH) {
        if (hit == null || workW <= 0 || frameW <= 0 || frameH <= 0) {
            return null;
        }
        double scale = (double) frameW / workW;
        int workH = (int) Math.round((double) frameH / scale);
        if (workH <= 0) return null;
        int cx = hit.x + tplW / 2;
        int cy = hit.y + tplH / 2;
        int fx = (int) Math.round(cx * scale);
        int fy = (int) Math.round(cy * ((double) frameH / workH));
        if (fx < 0) fx = 0;
        if (fy < 0) fy = 0;
        if (fx >= frameW) fx = frameW - 1;
        if (fy >= frameH) fy = frameH - 1;
        return new int[]{fx, fy};
    }

    /**
     * The firing discipline: frames are checked at most
     * every CHECK_INTERVAL_MS, and after a fire the trigger
     * stays quiet for COOLDOWN_MS — a button that stays on
     * screen fires once, not forty times.
     */
    public static final class Watch {
        public static final long CHECK_INTERVAL_MS = 2500;
        public static final long COOLDOWN_MS = 4000;

        private long lastCheckMs = 0;
        private long lastFireMs = 0;

        /** True when a frame check is due. Marks it taken. */
        public boolean checkDue(long nowMs) {
            if (nowMs - lastCheckMs < CHECK_INTERVAL_MS) return false;
            lastCheckMs = nowMs;
            return true;
        }

        /** True when a fire is allowed (cooldown over).
         *  Marks the fire when allowed. */
        public boolean fireAllowed(long nowMs) {
            if (nowMs - lastFireMs < COOLDOWN_MS) return false;
            lastFireMs = nowMs;
            return true;
        }
    }
}
