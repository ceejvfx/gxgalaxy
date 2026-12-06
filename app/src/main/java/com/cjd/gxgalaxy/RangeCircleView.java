package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * One ability range circle (v0.4): a thin drawn ring the
 * player positions around their character to judge skill
 * range, in the spirit of RedMagic's auxiliary lines.
 *
 * The view is square and the ring fills it, so the window's
 * size IS the circle's diameter (radius in dp comes from the
 * profile). A soft fill at very low alpha helps the ring
 * read over busy scenes without hiding the game. In edit
 * mode a centre dot and a dashed rim show that the circle
 * can be dragged; locked, it is a plain ring.
 */
public class RangeCircleView extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean editing;

    public RangeCircleView(Context ctx) {
        super(ctx);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2.5f);
        fill.setStyle(Paint.Style.FILL);
        dot.setStyle(Paint.Style.FILL);
        setColor(0xFF22D3EE);
    }

    public void setColor(int argb) {
        ring.setColor(argb);
        fill.setColor((argb & 0x00FFFFFF) | (18 << 24));
        dot.setColor(argb);
        invalidate();
    }

    public void setEditing(boolean editing) {
        this.editing = editing;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f - 3f;
        if (r <= 0) return;
        canvas.drawCircle(cx, cy, r, fill);
        canvas.drawCircle(cx, cy, r, ring);
        if (editing) {
            canvas.drawCircle(cx, cy, 5f, dot);
            // Four small ticks on the rim say "drag me".
            float t = 10f;
            canvas.drawLine(cx - t, cy - r, cx + t, cy - r, ring);
            canvas.drawLine(cx - t, cy + r, cx + t, cy + r, ring);
            canvas.drawLine(cx - r, cy - t, cx - r, cy + t, ring);
            canvas.drawLine(cx + r, cy - t, cx + r, cy + t, ring);
        }
    }
}
