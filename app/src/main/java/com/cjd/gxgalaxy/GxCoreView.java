package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * The Gx Core (v0.11): the Lobby console's centrepiece — the
 * reactor ring with a faceted crystal floating in its heart.
 * The ring is the family's own {@link ReactorRingView}; this
 * view adds the crystal on top: a slow-turning gem drawn as
 * shaded triangular facets in the accent pair, with a soft
 * inner glow. Ours from the first polygon — a game-space
 * core is a classic shape, and this drawing is Gx Galaxy's
 * own take on it.
 *
 * The crystal's turn is read off the wall clock, so it
 * rides the ring's own redraw loop and costs nothing extra:
 * when the ring stops (page left, window hidden), the
 * crystal stops with it.
 */
public class GxCoreView extends ReactorRingView {

    private final Paint facet = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public GxCoreView(Context ctx) {
        super(ctx);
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

        // Slow turn, one revolution in about half a minute.
        float turn = (System.currentTimeMillis() % 30_000L)
                / 30_000f * 360f;

        // Inner glow behind the crystal.
        facet.setStyle(Paint.Style.FILL);
        facet.setColor(Color.argb(30, 139, 92, 246));
        canvas.drawCircle(cx, cy, r * 0.52f, facet);
        facet.setColor(Color.argb(20, 34, 211, 238));
        canvas.drawCircle(cx, cy, r * 0.40f, facet);

        // The crystal: an elongated hexagonal gem — a top
        // crown, a wide girdle and a pointed base — drawn as
        // facets whose shade follows the turn, so the gem
        // feels lit from a fixed lamp while it rotates.
        float gw = r * 0.34f;          // girdle half-width
        float top = cy - r * 0.46f;    // crown tip
        float girdle = cy - r * 0.10f; // widest line
        float base = cy + r * 0.50f;   // bottom point
        // The horizontal squeeze fakes the rotation: the
        // gem narrows and widens as it "turns".
        double rad = Math.toRadians(turn);
        float squeeze = 0.72f + 0.28f
                * (float) Math.abs(Math.cos(rad));
        float wob = (float) Math.sin(rad) * gw * 0.18f;

        float[][] crown = {
                {cx + wob, top},
                {cx + gw * squeeze, girdle},
                {cx - gw * squeeze, girdle},
        };
        float[][] leftFacet = {
                {cx + wob, top},
                {cx - gw * squeeze, girdle},
                {cx, base},
        };
        float[][] rightFacet = {
                {cx + wob, top},
                {cx, base},
                {cx + gw * squeeze, girdle},
        };
        float[][] baseLeft = {
                {cx - gw * squeeze, girdle},
                {cx + gw * squeeze, girdle},
                {cx, base},
        };

        // Shades breathe with the turn: left and right trade
        // brightness as the gem rotates.
        float light = 0.5f + 0.5f * (float) Math.sin(rad);
        drawFacet(canvas, baseLeft, shade(0xFF241547, 0.55f));
        drawFacet(canvas, leftFacet,
                shade(0xFF6D3BD1, 0.45f + 0.45f * (1f - light)));
        drawFacet(canvas, rightFacet,
                shade(0xFF1E9DB8, 0.45f + 0.45f * light));
        drawFacet(canvas, crown, shade(0xFFB79CFF, 0.75f));

        // Edge light: the gem's outline in pale cyan.
        facet.setStyle(Paint.Style.STROKE);
        facet.setStrokeWidth(1.4f * density);
        facet.setColor(Color.argb(170, 165, 243, 252));
        path.reset();
        path.moveTo(cx + wob, top);
        path.lineTo(cx + gw * squeeze, girdle);
        path.lineTo(cx, base);
        path.lineTo(cx - gw * squeeze, girdle);
        path.close();
        canvas.drawPath(path, facet);
        // The girdle line.
        canvas.drawLine(cx - gw * squeeze, girdle,
                cx + gw * squeeze, girdle, facet);
    }

    private void drawFacet(Canvas canvas, float[][] pts, int color) {
        facet.setStyle(Paint.Style.FILL);
        facet.setColor(color);
        path.reset();
        path.moveTo(pts[0][0], pts[0][1]);
        for (int i = 1; i < pts.length; i++) {
            path.lineTo(pts[i][0], pts[i][1]);
        }
        path.close();
        canvas.drawPath(path, facet);
    }

    /** Scales a colour's RGB by a brightness factor. */
    private static int shade(int argb, float f) {
        int r = Math.min(255, (int) (Color.red(argb) * f + 18));
        int g = Math.min(255, (int) (Color.green(argb) * f + 18));
        int b = Math.min(255, (int) (Color.blue(argb) * f + 22));
        return Color.argb(255, r, g, b);
    }
}
