package com.cjd.gxgalaxy;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * The Console Deck's shell (v0.11): an angular console slab
 * with its corners cut diagonally, a deep-space fill and a
 * violet-to-cyan edge — the in-game deck is a piece of
 * hardware, not a card. Drawn from scratch in our palette.
 */
public class DeckDrawable extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public DeckDrawable() {
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(0xFF8B5CF6);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        float cut = Math.min(18f, bounds.height() * 0.16f);
        float l = bounds.left, t = bounds.top;
        float r = bounds.right, b = bounds.bottom;
        path.reset();
        path.moveTo(l + cut, t);
        path.lineTo(r - cut, t);
        path.lineTo(r, t + cut);
        path.lineTo(r, b - cut);
        path.lineTo(r - cut, b);
        path.lineTo(l + cut, b);
        path.lineTo(l, b - cut);
        path.lineTo(l, t + cut);
        path.close();
        fill.setShader(new LinearGradient(l, t, l, b,
                new int[]{0xF2141830, 0xF7080A18},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        edge.setStrokeWidth(Math.max(2f, bounds.height() * 0.012f));
        canvas.drawPath(path, fill);
        canvas.drawPath(path, edge);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        edge.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        fill.setColorFilter(cf);
        edge.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
