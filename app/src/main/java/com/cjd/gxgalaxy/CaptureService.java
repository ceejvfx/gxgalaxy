package com.cjd.gxgalaxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.WindowManager;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Screen capture behind the system's own per-session consent:
 * Android shows its "start recording or casting" screen before
 * this service gets a projection, every time. Nothing is
 * captured without it.
 *
 * Jobs: video recording (screen + microphone sound) with an
 * optional face-camera bubble, one-frame screenshots, the
 * magnifier's frames, and the text reader's frame. Files land
 * in Movies/GxGalaxy and Pictures/GxGalaxy.
 */
public class CaptureService extends Service {

    public static final String ACTION_START =
            "com.cjd.gxgalaxy.capture.START";
    public static final String ACTION_STOP_ALL =
            "com.cjd.gxgalaxy.capture.STOP_ALL";
    public static final String ACTION_RECORD =
            "com.cjd.gxgalaxy.capture.RECORD";
    public static final String ACTION_STOP_RECORD =
            "com.cjd.gxgalaxy.capture.STOP_RECORD";
    public static final String ACTION_SHOT =
            "com.cjd.gxgalaxy.capture.SHOT";
    public static final String ACTION_OCR =
            "com.cjd.gxgalaxy.capture.OCR";
    public static final String ACTION_MAGNIFIER =
            "com.cjd.gxgalaxy.capture.MAGNIFIER";
    /** One frame, please (Wave 4): the next captured frame
     *  is published through {@link #frameResult()} and a
     *  "frame" result is broadcast. Used by the AI Trigger's
     *  template capture (a full frame to crop from) and its
     *  session watch (frames to match against). */
    public static final String ACTION_FRAME =
            "com.cjd.gxgalaxy.capture.FRAME";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_DATA = "data";
    public static final String EXTRA_FACECAM = "facecam";
    public static final String EXTRA_ON = "on";
    /** The game the recording belongs to (v0.7): its profile
     *  carries the recorder's resolution / frame-rate /
     *  bitrate picks. */
    public static final String EXTRA_PKG = "pkg";

    /** Results for the UI: "com.cjd.gxgalaxy.capture.RESULT". */
    public static final String RESULT_ACTION =
            "com.cjd.gxgalaxy.capture.RESULT";
    public static final String EXTRA_KIND = "kind"; // record/shot/ocr
    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_TEXT = "text";
    public static final String EXTRA_ERROR = "error";

    private static final String CHANNEL = "gx_capture";
    private static final int NOTIF_ID = 42;

    private static volatile CaptureService instance;
    private static volatile Bitmap magnifierFrame;
    private static volatile Bitmap frameResult;
    private static volatile boolean recording;

    public static boolean isRecording() {
        return recording;
    }

    public static Bitmap magnifierFrame() {
        return magnifierFrame;
    }

    /** The last frame an ACTION_FRAME request produced
     *  (full display size; the caller owns reading it
     *  promptly — the next request replaces it). */
    public static Bitmap frameResult() {
        return frameResult;
    }

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler handler;
    private MediaRecorder recorder;
    private File recordFile;
    private boolean wantShot;
    private boolean wantOcr;
    private boolean wantFrame;
    private boolean magnifierOn;
    private long lastMagFrameMs;
    private int width, height, density;

    // Face camera
    private android.hardware.camera2.CameraDevice camera;
    private android.hardware.camera2.CameraCaptureSession camSession;
    private SurfaceView faceView;
    private WindowManager.LayoutParams faceParams;
    private WindowManager wm;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        width = dm.widthPixels;
        height = dm.heightPixels;
        density = dm.densityDpi;
        thread = new HandlerThread("gx-capture");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_START.equals(action)) {
            startForegroundWithNotif();
            int code = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            if (data != null) setupProjection(code, data);
        } else if (ACTION_RECORD.equals(action)) {
            startRecording(intent.getBooleanExtra(EXTRA_FACECAM, false),
                    intent.getStringExtra(EXTRA_PKG));
        } else if (ACTION_STOP_RECORD.equals(action)) {
            stopRecording(true);
        } else if (ACTION_SHOT.equals(action)) {
            wantShot = true;
            ensureDisplay();
        } else if (ACTION_OCR.equals(action)) {
            wantOcr = true;
            ensureDisplay();
        } else if (ACTION_FRAME.equals(action)) {
            wantFrame = true;
            ensureDisplay();
        } else if (ACTION_MAGNIFIER.equals(action)) {
            magnifierOn = intent.getBooleanExtra(EXTRA_ON, false);
            if (magnifierOn) ensureDisplay();
            else if (!recording) releaseDisplay();
        } else if (ACTION_STOP_ALL.equals(action)) {
            stopRecording(false);
            teardown();
            stopSelf();
        }
        return START_STICKY;
    }

    private void startForegroundWithNotif() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm != null) {
                nm.createNotificationChannel(new NotificationChannel(
                        CHANNEL, "Screen capture", NotificationManager.IMPORTANCE_LOW));
            }
            Notification n = new Notification.Builder(this, CHANNEL)
                    .setContentTitle("Gx Galaxy capture is ready")
                    .setContentText("Recording and screenshots run only when you tap them.")
                    .setSmallIcon(R.drawable.ic_record)
                    .build();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable refused) {
            // A refused foreground start must not kill the
            // process (v0.5 audit): record it and stop quietly —
            // capture features simply stay off this session.
            CrashLog.recordCaught(this, "capture startForeground",
                    refused);
            stopSelf();
        }
    }

    private void setupProjection(int code, Intent data) {
        teardownProjectionOnly();
        MediaProjectionManager mpm = (MediaProjectionManager)
                getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(code, data);
        if (projection == null) {
            sendResult("shot", null, null, "The system did not grant capture.");
            return;
        }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                stopRecording(false);
                releaseDisplay();
                projection = null;
            }
        }, handler);
    }

    private void ensureDisplay() {
        if (projection == null) {
            sendResult(wantFrame ? "frame" : wantOcr ? "ocr" : "shot",
                    null, null,
                    "Capture is not ready. Open Gx Galaxy and allow screen capture first.");
            wantShot = false;
            wantOcr = false;
            wantFrame = false;
            return;
        }
        if (display != null) return;
        reader = ImageReader.newInstance(width, height,
                PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(r -> onFrame(), handler);
        display = projection.createVirtualDisplay("gx-capture",
                width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.getSurface(), null, handler);
    }

    private void onFrame() {
        Image image;
        try {
            image = reader.acquireLatestImage();
        } catch (Exception e) {
            return;
        }
        if (image == null) return;
        try {
            Bitmap bmp = imageToBitmap(image);
            if (bmp == null) return;
            long now = System.currentTimeMillis();
            if (magnifierOn && now - lastMagFrameMs > 180) {
                lastMagFrameMs = now;
                Bitmap small = Bitmap.createScaledBitmap(bmp,
                        width / 2, height / 2, true);
                Bitmap old = magnifierFrame;
                magnifierFrame = small;
                if (old != null && old != small) old.recycle();
            }
            if (wantShot) {
                wantShot = false;
                saveShot(bmp);
            } else if (wantOcr) {
                wantOcr = false;
                runOcr(bmp);
            } else if (wantFrame) {
                wantFrame = false;
                Bitmap old = frameResult;
                frameResult = bmp;
                if (old != null && old != bmp) old.recycle();
                sendResult("frame", null, null, null);
            } else {
                bmp.recycle();
            }
        } finally {
            image.close();
        }
        if (!magnifierOn && !recording && !wantShot && !wantOcr
                && !wantFrame) {
            releaseDisplay();
        }
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * width;
        Bitmap bmp = Bitmap.createBitmap(
                width + rowPadding / pixelStride, height,
                Bitmap.Config.ARGB_8888);
        bmp.copyPixelsFromBuffer(buffer);
        if (rowPadding > 0) {
            Bitmap cropped = Bitmap.createBitmap(bmp, 0, 0, width, height);
            bmp.recycle();
            return cropped;
        }
        return bmp;
    }

    // Recording ---------------------------------------------------

    /**
     * The recording size for a profile's resolution pick
     * (v0.7): native, or the native size fitted inside a
     * 1920x1080 (pick 1) / 1280x720 (pick 2) box with the
     * aspect kept and both dimensions even (the encoder
     * wants even numbers). Returns {width, height}.
     */
    static int[] recordSize(int nativeW, int nativeH, int recRes) {
        int boxW = recRes == 1 ? 1920 : recRes == 2 ? 1280 : 0;
        int boxH = recRes == 1 ? 1080 : recRes == 2 ? 720 : 0;
        if (boxW == 0 || (nativeW <= boxW && nativeH <= boxH)) {
            return new int[]{nativeW, nativeH};
        }
        double scale = Math.min((double) boxW / nativeW,
                (double) boxH / nativeH);
        int w = (int) (nativeW * scale) & ~1;
        int h = (int) (nativeH * scale) & ~1;
        return new int[]{Math.max(2, w), Math.max(2, h)};
    }

    private void startRecording(boolean facecam, String gamePkg) {
        if (projection == null) {
            sendResult("record", null, null,
                    "Capture is not ready. Open Gx Galaxy and allow screen capture first.");
            return;
        }
        if (recording) return;
        try {
            // Recorder pro settings (v0.7): the game's profile
            // picks the capture size, frame rate and bitrate.
            // The defaults (native / 30 fps / 8 Mbps) are
            // exactly what recordings always used before.
            GameStore.Profile profile = gamePkg == null
                    ? new GameStore.Profile()
                    : GameStore.loadProfile(GxStore.of(this), gamePkg);
            int[] size = recordSize(width, height, profile.recRes);
            int recW = size[0];
            int recH = size[1];
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_MOVIES), "GxGalaxy");
            if (!dir.exists()) dir.mkdirs();
            String name = "GX_" + new SimpleDateFormat(
                    "yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
            recordFile = new File(dir, name);
            recorder = new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            try {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            } catch (Exception ignored) {
                // No mic permission: record video only.
                recorder.reset();
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            }
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            try {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            } catch (Exception ignored) {
            }
            recorder.setVideoSize(recW, recH);
            recorder.setVideoFrameRate(profile.recFps);
            recorder.setVideoEncodingBitRate(
                    profile.recBitrateMbps * 1_000_000);
            recorder.setOutputFile(recordFile.getAbsolutePath());
            recorder.prepare();
            releaseDisplay();
            display = projection.createVirtualDisplay("gx-record",
                    recW, recH, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    recorder.getSurface(), null, handler);
            recorder.start();
            recording = true;
            if (facecam) startFacecam();
            sendResult("record", recordFile.getAbsolutePath(), null, null);
        } catch (Exception e) {
            recording = false;
            stopRecording(false);
            sendResult("record", null, null,
                    "Recording could not start on this phone.");
        }
    }

    private void stopRecording(boolean announce) {
        if (recorder != null) {
            try {
                recorder.stop();
            } catch (Exception ignored) {
            }
            try {
                recorder.release();
            } catch (Exception ignored) {
            }
            recorder = null;
        }
        stopFacecam();
        if (recording && announce && recordFile != null) {
            sendResult("recordstop", recordFile.getAbsolutePath(), null, null);
        }
        recording = false;
        releaseDisplay();
    }

    // Face camera ---------------------------------------------------

    private void startFacecam() {
        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        try {
            faceView = new SurfaceView(this);
            int size = (int) (110 * getResources().getDisplayMetrics().density);
            faceParams = new WindowManager.LayoutParams(
                    size, size,
                    Build.VERSION.SDK_INT >= 26
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            faceParams.gravity = Gravity.TOP | Gravity.END;
            faceParams.x = 16;
            faceParams.y = 120;
            wm.addView(faceView, faceParams);
            faceView.getHolder().addCallback(
                    new android.view.SurfaceHolder.Callback() {
                        @Override
                        public void surfaceCreated(android.view.SurfaceHolder h) {
                            openCamera(h.getSurface());
                        }

                        @Override
                        public void surfaceChanged(android.view.SurfaceHolder h,
                                                   int f, int w, int hh) {
                        }

                        @Override
                        public void surfaceDestroyed(android.view.SurfaceHolder h) {
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    private void openCamera(android.view.Surface surface) {
        try {
            android.hardware.camera2.CameraManager cm =
                    (android.hardware.camera2.CameraManager)
                            getSystemService(CAMERA_SERVICE);
            String front = null;
            for (String id : cm.getCameraIdList()) {
                Integer facing = cm.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics
                                .LENS_FACING);
                if (facing != null && facing == android.hardware.camera2
                        .CameraCharacteristics.LENS_FACING_FRONT) {
                    front = id;
                    break;
                }
            }
            if (front == null) return;
            cm.openCamera(front, new android.hardware.camera2
                    .CameraDevice.StateCallback() {
                @Override
                public void onOpened(android.hardware.camera2.CameraDevice c) {
                    camera = c;
                    try {
                        android.hardware.camera2.CaptureRequest.Builder b =
                                c.createCaptureRequest(
                                        android.hardware.camera2.CameraDevice
                                                .TEMPLATE_PREVIEW);
                        b.addTarget(surface);
                        c.createCaptureSession(
                                java.util.Collections.singletonList(surface),
                                new android.hardware.camera2
                                        .CameraCaptureSession.StateCallback() {
                                    @Override
                                    public void onConfigured(android.hardware.camera2
                                                                     .CameraCaptureSession s) {
                                        camSession = s;
                                        try {
                                            s.setRepeatingRequest(b.build(), null, handler);
                                        } catch (Exception ignored) {
                                        }
                                    }

                                    @Override
                                    public void onConfigureFailed(android.hardware
                                            .camera2.CameraCaptureSession s) {
                                    }
                                }, handler);
                    } catch (Exception ignored) {
                    }
                }

                @Override
                public void onDisconnected(android.hardware.camera2.CameraDevice c) {
                    c.close();
                }

                @Override
                public void onError(android.hardware.camera2.CameraDevice c, int e) {
                    c.close();
                }
            }, handler);
        } catch (Exception ignored) {
        }
    }

    private void stopFacecam() {
        try {
            if (camSession != null) camSession.close();
            if (camera != null) camera.close();
        } catch (Exception ignored) {
        }
        camSession = null;
        camera = null;
        if (faceView != null) {
            try {
                wm.removeView(faceView);
            } catch (Exception ignored) {
            }
            faceView = null;
        }
    }

    // Screenshot + OCR ----------------------------------------------

    /** True when every sampled pixel is (near-)black — the
     *  signature of a FLAG_SECURE screen refusing capture. */
    private static boolean looksBlack(Bitmap bmp) {
        try {
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w < 4 || h < 4) return false;
            for (int i = 1; i < 16; i++) {
                for (int j = 1; j < 16; j++) {
                    int p = bmp.getPixel(w * i / 16, h * j / 16);
                    if ((p & 0xFF) > 8
                            || ((p >> 8) & 0xFF) > 8
                            || ((p >> 16) & 0xFF) > 8) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    private void saveShot(Bitmap bmp) {
        new Thread(() -> {
            try {
                // FLAG_SECURE fallback (v0.5): a fully black
                // frame means the screen blocked the normal
                // capture. With the shell helper live, retake
                // the shot with the shell's own screencap —
                // which sees those screens — into the same
                // Pictures/GxGalaxy folder. If that fails too,
                // the black frame is saved as-is (honest).
                if (looksBlack(bmp)
                        && PrivCaps.shellLive(PrivAccess.liveTier(this))) {
                    File dir = new File(Environment
                            .getExternalStoragePublicDirectory(
                                    Environment.DIRECTORY_PICTURES),
                            "GxGalaxy");
                    if (!dir.exists()) dir.mkdirs();
                    String name = "GX_" + new SimpleDateFormat(
                            "yyyyMMdd_HHmmss", Locale.US)
                            .format(new Date()) + ".png";
                    File out = new File(dir, name);
                    ShellProtocol.Result r = PrivAccess.execOrNull(
                            this, PrivCommands.screencap(
                                    out.getAbsolutePath()));
                    if (r != null && r.exitCode == 0
                            && out.isFile() && out.length() > 0) {
                        sendResult("shot", out.getAbsolutePath(),
                                null, null);
                        return;
                    }
                }
                // Capture watermark (v0.4, Settings toggle,
                // default off): a small wordmark drawn into
                // the picture itself, bottom-right.
                Bitmap target = bmp;
                if (GxStore.of(this).watermark()) {
                    if (!bmp.isMutable()) {
                        target = bmp.copy(Bitmap.Config.ARGB_8888, true);
                    }
                    drawWatermark(target);
                }
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES), "GxGalaxy");
                if (!dir.exists()) dir.mkdirs();
                String name = "GX_" + new SimpleDateFormat(
                        "yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
                File out = new File(dir, name);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    target.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
                sendResult("shot", out.getAbsolutePath(), null, null);
            } catch (Exception e) {
                sendResult("shot", null, null, "The screenshot could not be saved.");
            } finally {
                bmp.recycle();
            }
        }, "gx-shot").start();
    }

    /** The Gx Galaxy wordmark, drawn small and quiet in the
     *  bottom-right corner of a capture. */
    private void drawWatermark(Bitmap bmp) {
        try {
            android.graphics.Canvas canvas =
                    new android.graphics.Canvas(bmp);
            android.graphics.Paint paint =
                    new android.graphics.Paint(
                            android.graphics.Paint.ANTI_ALIAS_FLAG);
            float size = Math.max(24f, bmp.getHeight() * 0.030f);
            paint.setTextSize(size);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextAlign(android.graphics.Paint.Align.RIGHT);
            paint.setColor(0xB3FFFFFF);
            paint.setShadowLayer(size * 0.12f, 0, size * 0.04f, 0x99000000);
            float pad = size * 0.8f;
            canvas.drawText("Gx Galaxy",
                    bmp.getWidth() - pad, bmp.getHeight() - pad, paint);
        } catch (Exception ignored) {
        }
    }

    private void runOcr(Bitmap bmp) {
        if (!OcrHolder.available()) {
            sendResult("ocr", null, null,
                    "Text reading is not included in this build — see Settings for why.");
            bmp.recycle();
            return;
        }
        OcrHolder.recognize(this, bmp, new OcrHolder.Callback() {
            @Override
            public void onText(String text) {
                if (text == null || text.trim().isEmpty()) {
                    sendResult("ocr", null, null,
                            "No text was found on the screen.");
                } else {
                    sendResult("ocr", null, text, null);
                }
            }

            @Override
            public void onError(String message) {
                sendResult("ocr", null, null, message);
            }
        });
    }

    // Plumbing --------------------------------------------------------

    private void releaseDisplay() {
        if (display != null) {
            try {
                display.release();
            } catch (Exception ignored) {
            }
            display = null;
        }
        if (reader != null) {
            try {
                reader.close();
            } catch (Exception ignored) {
            }
            reader = null;
        }
    }

    private void teardownProjectionOnly() {
        releaseDisplay();
        if (projection != null) {
            try {
                projection.stop();
            } catch (Exception ignored) {
            }
            projection = null;
        }
    }

    private void teardown() {
        stopFacecam();
        teardownProjectionOnly();
        Bitmap f = magnifierFrame;
        magnifierFrame = null;
        if (f != null) f.recycle();
        Bitmap fr = frameResult;
        frameResult = null;
        if (fr != null) fr.recycle();
    }

    private void sendResult(String kind, String path, String text, String error) {
        Intent i = new Intent(RESULT_ACTION);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_KIND, kind);
        if (path != null) i.putExtra(EXTRA_PATH, path);
        if (text != null) i.putExtra(EXTRA_TEXT, text);
        if (error != null) i.putExtra(EXTRA_ERROR, error);
        sendBroadcast(i);
    }

    @Override
    public void onDestroy() {
        teardown();
        if (thread != null) thread.quitSafely();
        instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /** True while a projection session is alive. */
    public static boolean ready() {
        return instance != null && instance.projection != null;
    }
}
