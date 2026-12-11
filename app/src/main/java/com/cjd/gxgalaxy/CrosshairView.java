package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * The crosshair, drawn — never an image. Styles: 0 cross,
 * 1 dot, 2 circle + dot, 3 X. Size is the half-length in dp;
 * the profile's offsets move it away from the exact centre.
 */
public class CrosshairView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int style = 0;
    private int color = 0xFF00E5FF;
    private float sizeDp = 24;

    public CrosshairView(Context ctx) {
        super(ctx);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f * getResources().getDisplayMetrics().density);
    }

    public void setCrosshair(int style, int color, int sizeDp) {
        this.style = style;
        this.color = color;
        this.sizeDp = sizeDp;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(color);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float d = getResources().getDisplayMetrics().density;
        float s = sizeDp * d;
        float gap = 5 * d;
        switch (style) {
            case 1: // dot
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 3 * d, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case 2: // circle + dot
                canvas.drawCircle(cx, cy, s * 0.7f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 2.5f * d, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case 3: // X
                canvas.drawLine(cx - s, cy - s, cx - gap, cy - gap, paint);
                canvas.drawLine(cx + gap, cy + gap, cx + s, cy + s, paint);
                canvas.drawLine(cx + s, cy - s, cx + gap, cy - gap, paint);
                canvas.drawLine(cx - gap, cy + gap, cx - s, cy + s, paint);
                break;
            default: // cross
                canvas.drawLine(cx - s, cy, cx - gap, cy, paint);
                canvas.drawLine(cx + gap, cy, cx + s, cy, paint);
                canvas.drawLine(cx, cy - s, cx, cy - gap, paint);
                canvas.drawLine(cx, cy + gap, cx, cy + s, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 1.8f * d, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
        }
    }
}
