package com.cjd.gxgalaxy;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

/**
 * The quick after-screenshot screen: drag on the picture to
 * pick a crop rectangle, then Crop & share or Share full. Kept
 * deliberately simple — one rectangle, drawn over the image.
 */
public class CropActivity extends Activity {

    public static final String EXTRA_PATH = "path";

    private Bitmap full;
    private File file;
    private final Rect crop = new Rect();
    private boolean hasCrop;
    private ImageView imageView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(EXTRA_PATH);
        if (path == null) {
            finish();
            return;
        }
        file = new File(path);
        full = BitmapFactory.decodeFile(path);
        if (full == null) {
            finish();
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF05060F);
        root.setPadding((int) (14 * d), (int) (14 * d),
                (int) (14 * d), (int) (14 * d));

        TextView hint = new TextView(this);
        hint.setText("Drag on the picture to choose a crop, or just share it whole.");
        hint.setTextColor(0xFF9BA3B8);
        hint.setTextSize(13);
        root.addView(hint);

        imageView = new ImageView(this) {
            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                if (hasCrop) {
                    android.graphics.Paint p = new android.graphics.Paint();
                    p.setColor(0xFF22D3EE);
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(3);
                    canvas.drawRect(displayRect(), p);
                }
            }
        };
        imageView.setImageBitmap(full);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setAdjustViewBounds(true);
        root.addView(imageView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        final float[] start = new float[2];
        imageView.setOnTouchListener((v, e) -> {
            float[] pt = toBitmapCoords(e.getX(), e.getY());
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = pt[0];
                    start[1] = pt[1];
                    crop.set((int) pt[0], (int) pt[1], (int) pt[0], (int) pt[1]);
                    hasCrop = true;
                    imageView.invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    crop.set(Math.min((int) start[0], (int) pt[0]),
                            Math.min((int) start[1], (int) pt[1]),
                            Math.max((int) start[0], (int) pt[0]),
                            Math.max((int) start[1], (int) pt[1]));
                    imageView.invalidate();
                    return true;
                default:
                    return false;
            }
        });

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button cropShare = new Button(this);
        cropShare.setText("Crop & share");
        cropShare.setOnClickListener(v -> {
            if (!hasCrop || crop.width() < 8 || crop.height() < 8) {
                Toast.makeText(this, "Drag on the picture first to pick a crop.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                Bitmap c = Bitmap.createBitmap(full, crop.left, crop.top,
                        crop.width(), crop.height());
                File out = new File(getCacheDir(),
                        "gx-crop-" + System.currentTimeMillis() + ".png");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    c.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
                share(out);
            } catch (Exception ex) {
                Toast.makeText(this, "That crop could not be made.",
                        Toast.LENGTH_SHORT).show();
            }
        });
        Button fullShare = new Button(this);
        fullShare.setText("Share full");
        fullShare.setOnClickListener(v -> share(file));
        Button done = new Button(this);
        done.setText("Done");
        done.setOnClickListener(v -> finish());
        row.addView(cropShare, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(fullShare, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(done, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        root.addView(row);
        setContentView(root);
    }

    /** View coords -> bitmap coords for the FIT_CENTER image. */
    private float[] toBitmapCoords(float x, float y) {
        android.graphics.Matrix m = imageView.getImageMatrix();
        float[] pts = {x, y};
        android.graphics.Matrix inv = new android.graphics.Matrix();
        m.invert(inv);
        inv.mapPoints(pts);
        pts[0] = Math.max(0, Math.min(full.getWidth() - 1, pts[0]));
        pts[1] = Math.max(0, Math.min(full.getHeight() - 1, pts[1]));
        return pts;
    }

    private Rect displayRect() {
        android.graphics.Matrix m = imageView.getImageMatrix();
        float[] pts = {crop.left, crop.top, crop.right, crop.bottom};
        m.mapPoints(pts);
        return new Rect((int) pts[0], (int) pts[1], (int) pts[2], (int) pts[3]);
    }

    private void share(File f) {
        try {
            Uri uri = ShareProvider.uriFor(this, f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("image/png");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Share screenshot"));
        } catch (Exception e) {
            Toast.makeText(this, "Sharing is not available for this file.",
                    Toast.LENGTH_SHORT).show();
        }
    }
}
