package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/**
 * The Career page's week chart (v0.11): seven bars for the
 * last seven days of playtime, today picked out in the
 * accent, each bar labelled with its day and its figure.
 * Drawn by hand — no chart library, in the family way. The
 * numbers come from {@link CareerStats#last7Days}; this
 * view only paints them.
 */
public class WeekChartView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long[] days = new long[7];
    private String[] labels = new String[7];
    private int accent = 0xFF8B5CF6;
    private int secondary = 0xFF22D3EE;

    public WeekChartView(Context ctx) {
        super(ctx);
        for (int i = 0; i < 7; i++) labels[i] = "";
    }

    /** @param daysMs 7 buckets, oldest first, today last. */
    public void setData(long[] daysMs, String[] dayLabels,
                        int accentColor, int secondaryColor) {
        if (daysMs != null && daysMs.length == 7) {
            this.days = daysMs.clone();
        }
        if (dayLabels != null && dayLabels.length == 7) {
            this.labels = dayLabels.clone();
        }
        this.accent = accentColor;
        this.secondary = secondaryColor;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float density = getResources().getDisplayMetrics().density;
        float labelH = 18f * density;
        float valueH = 16f * density;
        float chartH = h - labelH - valueH - 6f * density;
        if (chartH <= 0) return;
        long max = 0;
        for (long d : days) if (d > max) max = d;

        float slot = w / 7f;
        float barW = Math.min(slot * 0.52f, 34f * density);
        float base = valueH + chartH;

        // Baseline.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * density);
        paint.setColor(Color.argb(70, 155, 163, 184));
        canvas.drawLine(0, base, w, base, paint);

        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 7; i++) {
            float cx = slot * i + slot / 2f;
            float frac = max > 0 ? days[i] / (float) max : 0f;
            float barH = Math.max(days[i] > 0 ? 3f * density : 0f,
                    frac * (chartH - 4f * density));
            boolean today = i == 6;
            paint.setColor(today ? secondary : accent);
            if (days[i] <= 0) {
                paint.setColor(Color.argb(60, 155, 163, 184));
                barH = 2f * density;
            }
            float left = cx - barW / 2f;
            canvas.drawRoundRect(left, base - barH, cx + barW / 2f,
                    base, 3f * density, 3f * density, paint);
            // Value above the bar.
            paint.setColor(today ? 0xFFF4F4F8 : 0xFF9BA3B8);
            paint.setTextSize(10.5f * density);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(shortFigure(days[i]), cx,
                    Math.max(valueH - 4f * density,
                            base - barH - 5f * density), paint);
            // Day label under the baseline.
            paint.setColor(today ? 0xFFF4F4F8 : 0xFF9BA3B8);
            canvas.drawText(labels[i], cx, h - 4f * density, paint);
        }
    }

    /** Compact playtime for a bar top — the pure figure in
     *  CareerStats, kept there so the desktop suite covers it. */
    static String shortFigure(long ms) {
        return CareerStats.shortFigure(ms);
    }
}
