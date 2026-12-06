package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;

/**
 * The coach-mark tour (v0.11): a dim sheet over the Lobby
 * with a clear window punched around the thing being
 * introduced, an arrow, and one line of text. Tap to walk
 * on; "Skip tour" ends it at any point. Shown once after
 * the setup wizard, and re-runnable from Settings.
 *
 * The steps arrive as ready window rectangles (the caller
 * measures its own views), so this view knows nothing about
 * the Lobby's layout — it only paints and counts taps.
 */
public class TourView extends View {

    public static final class Step {
        public final RectF target;
        public final String title;
        public final String text;

        public Step(RectF target, String title, String text) {
            this.target = target;
            this.title = title;
            this.text = text;
        }
    }

    private final Paint dim = new Paint();
    private final Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Step> steps;
    private final Runnable onDone;
    private int index = 0;
    private boolean finished = false;

    public TourView(Context ctx, List<Step> steps, Runnable onDone) {
        super(ctx);
        this.steps = steps;
        this.onDone = onDone;
        dim.setColor(Color.argb(196, 3, 4, 10));
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public int stepCount() {
        return steps.size();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0 || steps.isEmpty()) return;
        float density = getResources().getDisplayMetrics().density;
        Step s = steps.get(Math.min(index, steps.size() - 1));

        // Dim sheet with a rounded window punched around the
        // target.
        int layer = canvas.saveLayer(0, 0, w, h, null);
        canvas.drawRect(0, 0, w, h, dim);
        if (s.target != null) {
            RectF hole = new RectF(s.target);
            hole.inset(-8f * density, -8f * density);
            canvas.drawRoundRect(hole, 14f * density, 14f * density,
                    clear);
        }
        canvas.restoreToCount(layer);

        // A ring around the window so the eye lands on it.
        if (s.target != null) {
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2f * density);
            ink.setColor(0xFF22D3EE);
            RectF ring = new RectF(s.target);
            ring.inset(-8f * density, -8f * density);
            canvas.drawRoundRect(ring, 14f * density, 14f * density, ink);
        }

        // The text card: below the target when there is room,
        // above it otherwise, centred horizontally on it.
        float cardW = Math.min(w - 32f * density, 340f * density);
        float cardH = 118f * density;
        float cx = s.target != null
                ? Math.max(cardW / 2f + 16f * density,
                        Math.min(w - cardW / 2f - 16f * density,
                                s.target.centerX()))
                : w / 2f;
        float cardTop;
        if (s.target == null) {
            cardTop = h / 2f - cardH / 2f;
        } else if (s.target.bottom + 18f * density + cardH < h) {
            cardTop = s.target.bottom + 18f * density;
        } else {
            cardTop = Math.max(12f * density,
                    s.target.top - 18f * density - cardH);
        }
        float cardLeft = cx - cardW / 2f;

        // Arrow from the card toward the target.
        if (s.target != null) {
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2.4f * density);
            ink.setColor(0xFF8B5CF6);
            float ax = s.target.centerX();
            float ay = s.target.centerY();
            float fromY = cardTop > s.target.bottom
                    ? cardTop : cardTop + cardH;
            canvas.drawLine(ax, ay, ax,
                    cardTop > s.target.bottom
                            ? fromY : fromY, ink);
            // Arrowhead.
            float dir = cardTop > s.target.bottom ? 1f : -1f;
            canvas.drawLine(ax, ay, ax - 6f * density,
                    ay + dir * 9f * density, ink);
            canvas.drawLine(ax, ay, ax + 6f * density,
                    ay + dir * 9f * density, ink);
        }

        cardPaint.setStyle(Paint.Style.FILL);
        cardPaint.setColor(0xFF111526);
        canvas.drawRoundRect(cardLeft, cardTop, cardLeft + cardW,
                cardTop + cardH, 16f * density, 16f * density,
                cardPaint);
        cardPaint.setStyle(Paint.Style.STROKE);
        cardPaint.setStrokeWidth(1.4f * density);
        cardPaint.setColor(0xFF8B5CF6);
        canvas.drawRoundRect(cardLeft, cardTop, cardLeft + cardW,
                cardTop + cardH, 16f * density, 16f * density,
                cardPaint);

        ink.setStyle(Paint.Style.FILL);
        float tx = cardLeft + 16f * density;
        ink.setColor(0xFFF4F4F8);
        ink.setTextSize(15f * density);
        ink.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        canvas.drawText(s.title, tx, cardTop + 28f * density, ink);
        ink.setTypeface(android.graphics.Typeface.DEFAULT);
        ink.setColor(0xFFC9CEDD);
        ink.setTextSize(12.5f * density);
        drawWrapped(canvas, s.text, tx, cardTop + 50f * density,
                cardW - 32f * density, 16f * density, ink, 3);
        ink.setColor(0xFF22D3EE);
        ink.setTextSize(11.5f * density);
        canvas.drawText("Step " + (index + 1) + " of " + steps.size()
                        + " · tap anywhere to continue",
                tx, cardTop + cardH - 14f * density, ink);
        // Skip, top-right of the screen.
        ink.setColor(0xFF9BA3B8);
        ink.setTextSize(13f * density);
        String skip = "Skip tour";
        float skipW = ink.measureText(skip);
        canvas.drawText(skip, w - skipW - 18f * density,
                30f * density, ink);
    }

    private void drawWrapped(Canvas canvas, String text, float x,
                             float y, float maxW, float lineH,
                             Paint paint, int maxLines) {
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        int lines = 0;
        for (String word : words) {
            String trial = line.length() == 0 ? word : line + " " + word;
            if (paint.measureText(trial) > maxW && line.length() > 0) {
                canvas.drawText(line.toString(), x, y, paint);
                y += lineH;
                lines++;
                if (lines >= maxLines) return;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(trial);
            }
        }
        if (line.length() > 0 && lines < maxLines) {
            canvas.drawText(line.toString(), x, y, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        float density = getResources().getDisplayMetrics().density;
        // The Skip corner ends the tour at once.
        if (e.getX() > getWidth() - 110f * density
                && e.getY() < 48f * density) {
            finish();
            return true;
        }
        index++;
        if (index >= steps.size()) {
            finish();
        } else {
            invalidate();
        }
        return true;
    }

    private void finish() {
        if (finished) return;
        finished = true;
        if (onDone != null) onDone.run();
    }
}
