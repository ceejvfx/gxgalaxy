package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/**
 * The Lobby's drawn space background (v0.4): a vertical
 * gradient, two soft nebula blobs and a starfield, all from
 * the chosen LobbyTheme's colours. No image assets — the
 * stars are placed by a seeded random so the sky is the same
 * on every visit, and the drawing is static (nothing
 * animates behind the lobby, keeping the page light).
 */
public class StarfieldView extends View {

    private static final int STAR_COUNT = 110;

    private final LobbyTheme.Theme theme;
    private float[] starX;
    private float[] starY;
    private float[] starR;
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();

    public StarfieldView(Context ctx, LobbyTheme.Theme theme) {
        super(ctx);
        this.theme = theme;
        starPaint.setStyle(Paint.Style.FILL);
        starPaint.setColor(theme.star);
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        bgPaint.setShader(new LinearGradient(0, 0, 0, h,
                theme.top, theme.bottom, Shader.TileMode.CLAMP));
        Random rnd = new Random(1234567L + theme.name.hashCode());
        starX = new float[STAR_COUNT];
        starY = new float[STAR_COUNT];
        starR = new float[STAR_COUNT];
        for (int i = 0; i < STAR_COUNT; i++) {
            starX[i] = rnd.nextFloat() * w;
            starY[i] = rnd.nextFloat() * h;
            starR[i] = 0.8f + rnd.nextFloat() * 1.9f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.drawRect(0, 0, w, h, bgPaint);
        // Two nebula blobs: one high-left, one low-right.
        drawBlob(canvas, w * 0.22f, h * 0.20f, w * 0.75f);
        drawBlob(canvas, w * 0.85f, h * 0.78f, w * 0.65f);
        if (starX != null) {
            for (int i = 0; i < STAR_COUNT; i++) {
                starPaint.setAlpha(90 + (i * 37) % 150);
                canvas.drawCircle(starX[i], starY[i], starR[i], starPaint);
            }
        }
    }

    private void drawBlob(Canvas canvas, float cx, float cy, float radius) {
        int core = (theme.blob & 0x00FFFFFF) | (52 << 24);
        int edge = theme.blob & 0x00FFFFFF;
        blobPaint.setShader(new RadialGradient(cx, cy, radius,
                core, edge, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, blobPaint);
        blobPaint.setShader(null);
    }
}
