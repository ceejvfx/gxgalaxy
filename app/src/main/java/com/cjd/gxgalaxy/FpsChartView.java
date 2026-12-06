package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.List;
import java.util.Locale;

/**
 * The FPS Results chart (v0.7): one session's recorded frame
 * rate drawn as a line over time — drawn by hand on a Canvas,
 * no chart library, in the family's violet/cyan. The Y axis
 * scales to the session's own peak (with a floor of 60 so a
 * quiet session does not draw a mountain out of a molehill),
 * the average rides as a dashed cyan line, and the axis
 * labels say exactly what the numbers are.
 */
final class FpsChartView extends View {

    private static final int LINE = 0xFF8B5CF6;
    private static final int AVG = 0xFF22D3EE;
    private static final int GRID = 0x33FFFFFF;
    private static final int LABEL = 0xFF9A97B8;

    private List<Integer> samples = java.util.Collections.emptyList();
    private int intervalMs = GameStore.FPS_SAMPLE_INTERVAL_MS;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint avgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    FpsChartView(Context ctx) {
        super(ctx);
        linePaint.setColor(LINE);
        linePaint.setStrokeWidth(3f);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        avgPaint.setColor(AVG);
        avgPaint.setStrokeWidth(2f);
        avgPaint.setStyle(Paint.Style.STROKE);
        avgPaint.setPathEffect(
                new android.graphics.DashPathEffect(new float[]{10f, 8f}, 0));
        gridPaint.setColor(GRID);
        gridPaint.setStrokeWidth(1f);
        labelPaint.setColor(LABEL);
        labelPaint.setTextSize(26f);
        fillPaint.setColor(0x2A8B5CF6);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    void setData(List<Integer> fpsSamples, int sampleIntervalMs) {
        samples = fpsSamples == null
                ? java.util.Collections.emptyList() : fpsSamples;
        intervalMs = sampleIntervalMs > 0
                ? sampleIntervalMs : GameStore.FPS_SAMPLE_INTERVAL_MS;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float padL = 64f, padR = 16f, padT = 14f, padB = 34f;
        float plotW = w - padL - padR;
        float plotH = h - padT - padB;
        if (plotW <= 0 || plotH <= 0) return;

        int peak = 60;
        for (int v : samples) if (v > peak) peak = v;
        peak = (int) Math.ceil(peak * 1.15);

        // Grid: peak, half, zero — each with its number.
        for (int i = 0; i <= 2; i++) {
            float frac = i / 2f;
            float y = padT + plotH * (1 - frac);
            canvas.drawLine(padL, y, padL + plotW, y, gridPaint);
            int val = Math.round(peak * frac);
            String s = Integer.toString(val);
            labelPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(s, padL - 10f,
                    y + labelPaint.getTextSize() * 0.35f, labelPaint);
        }
        labelPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("FPS", padL, padT + labelPaint.getTextSize() * 0.4f,
                labelPaint);

        if (samples.size() < 2) {
            labelPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("Not enough samples to draw this session",
                    padL + plotW / 2f, padT + plotH / 2f, labelPaint);
            return;
        }

        // The line, with a soft fill under it.
        Path line = new Path();
        Path fill = new Path();
        int n = samples.size();
        for (int i = 0; i < n; i++) {
            float x = padL + plotW * i / (n - 1);
            float y = padT + plotH * (1 - samples.get(i) / (float) peak);
            if (i == 0) {
                line.moveTo(x, y);
                fill.moveTo(x, padT + plotH);
                fill.lineTo(x, y);
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
        }
        fill.lineTo(padL + plotW, padT + plotH);
        fill.close();
        canvas.drawPath(fill, fillPaint);
        canvas.drawPath(line, linePaint);

        // The average as a dashed cyan line.
        double avg = FpsStats.average(samples);
        if (avg > 0) {
            float y = padT + plotH * (1 - (float) avg / peak);
            canvas.drawLine(padL, y, padL + plotW, y, avgPaint);
            labelPaint.setTextAlign(Paint.Align.RIGHT);
            labelPaint.setColor(AVG);
            canvas.drawText(String.format(Locale.US, "avg %.0f", avg),
                    padL + plotW, Math.max(padT + labelPaint.getTextSize(),
                            y - 8f), labelPaint);
            labelPaint.setColor(LABEL);
        }

        // Time axis: start, end.
        labelPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("0s", padL, h - 8f, labelPaint);
        long secs = (long) (n - 1) * intervalMs / 1000;
        String end = secs >= 60
                ? (secs / 60) + "m " + (secs % 60) + "s"
                : secs + "s";
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(end, padL + plotW, h - 8f, labelPaint);
    }
}
