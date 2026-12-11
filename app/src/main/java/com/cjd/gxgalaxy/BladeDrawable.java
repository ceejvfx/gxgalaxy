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
 * The BOOST &amp; PLAY blade (v0.11): a slanted parallelogram
 * with cut corners, filled with the accent gradient and
 * edged in the secondary colour — the console Lobby's one
 * big button wears a shape, not a rounded rectangle. Drawn
 * from scratch; a blade button is a game-space staple and
 * this geometry is ours.
 */
public class BladeDrawable extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int from;
    private final int to;
    private final int edgeColor;

    public BladeDrawable(int from, int to, int edgeColor) {
        this.from = from;
        this.to = to;
        this.edgeColor = edgeColor;
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(edgeColor);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        float slant = Math.min(bounds.height() * 0.42f,
                bounds.width() * 0.12f);
        float cut = bounds.height() * 0.18f;
        float l = bounds.left, t = bounds.top;
        float r = bounds.right, b = bounds.bottom;
        path.reset();
        path.moveTo(l + slant, t);
        path.lineTo(r - cut, t);
        path.lineTo(r, t + cut);
        path.lineTo(r - slant, b);
        path.lineTo(l + cut, b);
        path.lineTo(l, b - cut);
        path.close();
        fill.setShader(new LinearGradient(l, t, r, b,
                from, to, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        edge.setStrokeWidth(Math.max(2f, bounds.height() * 0.03f));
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
