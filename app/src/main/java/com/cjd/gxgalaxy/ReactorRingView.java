package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/**
 * The Lobby's reactor ring: layered glowing circles with
 * segmented arcs that turn slowly in opposite directions —
 * Gx Galaxy's own drawn take on the game-space portal ring.
 * The centre is left empty; the selected game's icon sits
 * there (a sibling view in the Lobby's frame).
 *
 * The turn runs only while the view is attached AND visible:
 * it starts in onAttachedToWindow, stops in
 * onDetachedFromWindow and whenever the window is not
 * visible, so a ring on a page the user has left costs
 * nothing — the family rule that motion never runs unseen.
 */
public class ReactorRingView extends View {

    private static final int VIOLET = 0xFF8B5CF6;
    private static final int CYAN = 0xFF22D3EE;
    private static final int TRACK = 0xFF1B2340;
    private static final int CORE = 0xFF0A0E1E;

    /** Lobby accent (v0.4): the outer arcs draw in the
     *  primary, the inner arcs in the secondary. Defaults are
     *  the family violet/cyan; Settings → Lobby theme can
     *  re-tint them. */
    private int primary = VIOLET;
    private int secondary = CYAN;

    /** Re-tint the ring (lobby themes). */
    public void setAccent(int primary, int secondary) {
        this.primary = primary;
        this.secondary = secondary;
        invalidate();
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBox = new RectF();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private float angleOuter;
    private float angleInner;
    private boolean turning;

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            if (!turning) return;
            angleOuter = (angleOuter + 0.5f) % 360f;
            angleInner = (angleInner - 0.8f) % 360f;
            invalidate();
            ui.postDelayed(this, 40);
        }
    };

    public ReactorRingView(Context ctx) {
        super(ctx);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // for the glow shadows
    }

    private void startTurning() {
        if (turning) return;
        turning = true;
        ui.post(step);
    }

    private void stopTurning() {
        turning = false;
        ui.removeCallbacks(step);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getWindowVisibility() == VISIBLE
                && getVisibility() == VISIBLE) {
            startTurning();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopTurning();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) {
            startTurning();
        } else {
            stopTurning();
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) {
            startTurning();
        } else if (visibility != VISIBLE) {
            stopTurning();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f;
        float density = getResources().getDisplayMetrics().density;

        // Ambient glow behind the ring.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(26, 139, 92, 246));
        canvas.drawCircle(cx, cy, r * 0.99f, paint);
        paint.setColor(Color.argb(16, 34, 211, 238));
        canvas.drawCircle(cx, cy, r * 0.86f, paint);

        // Outer track.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(10f * density);
        paint.setColor(TRACK);
        canvas.drawCircle(cx, cy, r * 0.90f, paint);

        // Outer segmented arcs (violet), turning one way.
        paint.setColor(primary);
        paint.setStrokeWidth(10f * density);
        paint.setShadowLayer(12f * density, 0, 0, Color.argb(160, 139, 92, 246));
        drawSegments(canvas, cx, cy, r * 0.90f, 24, 9f, angleOuter);
        paint.clearShadowLayer();

        // Tick ring: short marks every 30 degrees.
        paint.setColor(Color.argb(120, 155, 163, 184));
        paint.setStrokeWidth(2f * density);
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(i * 30 + angleOuter * 0.5);
            float r1 = r * 0.80f;
            float r2 = r * 0.84f;
            canvas.drawLine(
                    cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                    cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2,
                    paint);
        }

        // Inner segmented arcs (cyan), turning the other way.
        paint.setColor(secondary);
        paint.setStrokeWidth(5f * density);
        paint.setShadowLayer(10f * density, 0, 0, Color.argb(150, 34, 211, 238));
        drawSegments(canvas, cx, cy, r * 0.70f, 12, 16f, angleInner);
        paint.clearShadowLayer();

        // Core disc: where the game's icon sits.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(CORE);
        canvas.drawCircle(cx, cy, r * 0.60f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(Color.argb(110, 34, 211, 238));
        canvas.drawCircle(cx, cy, r * 0.60f, paint);
    }

    /** Draws `count` arc segments of `sweepDeg` degrees each,
     *  evenly spaced around the circle, rotated by `offsetDeg`. */
    private void drawSegments(Canvas canvas, float cx, float cy, float radius,
                              int count, float sweepDeg, float offsetDeg) {
        arcBox.set(cx - radius, cy - radius, cx + radius, cy + radius);
        float stepDeg = 360f / count;
        for (int i = 0; i < count; i++) {
            canvas.drawArc(arcBox, offsetDeg + i * stepDeg, sweepDeg,
                    false, paint);
        }
    }
}
