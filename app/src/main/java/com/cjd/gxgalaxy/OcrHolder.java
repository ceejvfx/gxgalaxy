package com.cjd.gxgalaxy;

import android.content.Context;
import android.graphics.Bitmap;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

/**
 * The screen text reader — real since v0.2, on-device ML Kit.
 *
 * v0.1 shipped this seam empty on purpose: the bundled OCR
 * set measured about 20 MB against a 193 KB app. Carl lifted
 * the size limit for this app ("a booster is for everyone,
 * let it reach MB"), so the reader and the translator are in:
 *
 * - Reading: ML Kit's bundled Latin text recognizer. The
 *   models ride inside the APK (assets) and the pipeline is
 *   a native library; a frame never leaves the phone.
 * - Translating: ML Kit Translate, also on-device. A language
 *   pack (a few tens of MB per language) downloads once,
 *   through Google's own model service, the first time a
 *   language pair is used; the state of that download is
 *   reported to the caller exactly as it happens — checking,
 *   downloading, ready, or failed. The text being translated
 *   itself is processed on the phone and is never sent
 *   anywhere by this app.
 *
 * The measured size of all of this is in SIZE_NOTE, shown in
 * Settings so the trade-off stays on the record.
 */
public final class OcrHolder {

    public interface Callback {
        void onText(String text);

        default void onError(String message) {
        }
    }

    public interface TranslateCallback {
        /** One of STATE_CHECKING / STATE_DOWNLOADING / STATE_READY. */
        void onState(int state);

        void onTranslated(String text);

        void onError(String message);
    }

    public static final int STATE_CHECKING = 0;
    public static final int STATE_DOWNLOADING = 1;
    public static final int STATE_READY = 2;

    /** The languages the translator window offers, in order.
     *  GxStore stores indexes into these two arrays. */
    public static final String[] LANG_NAMES = {
            "English", "Tagalog", "Spanish", "Japanese", "Korean", "Chinese",
    };
    public static final String[] LANG_CODES = {
            TranslateLanguage.ENGLISH,
            TranslateLanguage.TAGALOG,
            TranslateLanguage.SPANISH,
            TranslateLanguage.JAPANESE,
            TranslateLanguage.KOREAN,
            TranslateLanguage.CHINESE,
    };

    private OcrHolder() {
    }

    public static boolean available() {
        return true;
    }

    /**
     * Reads the text in a captured frame. The bitmap is
     * recycled here once the recognizer is done with it.
     * Callbacks arrive on the main thread (ML Kit's default).
     */
    public static void recognize(Context ctx, Bitmap bmp, Callback cb) {
        TextRecognizer recognizer;
        try {
            recognizer = TextRecognition.getClient(
                    TextRecognizerOptions.DEFAULT_OPTIONS);
        } catch (Exception e) {
            bmp.recycle();
            cb.onError("The text reader could not start on this phone.");
            return;
        }
        InputImage image = InputImage.fromBitmap(bmp, 0);
        recognizer.process(image)
                .addOnSuccessListener(result -> {
                    recognizer.close();
                    String text = result.getText();
                    bmp.recycle();
                    cb.onText(text);
                })
                .addOnFailureListener(e -> {
                    recognizer.close();
                    bmp.recycle();
                    cb.onError("Text reading failed on this phone.");
                });
    }

    /**
     * Translates on-device. Reports the language-pack state
     * before translating: if either side's pack is missing it
     * is downloaded first (once), and a failure to download is
     * reported as an error, never hidden.
     */
    public static void translate(Context ctx, String text,
                                 String fromCode, String toCode,
                                 TranslateCallback cb) {
        if (fromCode.equals(toCode)) {
            cb.onState(STATE_READY);
            cb.onTranslated(text);
            return;
        }
        Translator translator;
        try {
            translator = Translation.getClient(new TranslatorOptions.Builder()
                    .setSourceLanguage(fromCode)
                    .setTargetLanguage(toCode)
                    .build());
        } catch (Exception e) {
            cb.onError("The translator could not start on this phone.");
            return;
        }
        cb.onState(STATE_CHECKING);
        RemoteModelManager models = RemoteModelManager.getInstance();
        TranslateRemoteModel fromModel =
                new TranslateRemoteModel.Builder(fromCode).build();
        TranslateRemoteModel toModel =
                new TranslateRemoteModel.Builder(toCode).build();
        models.isModelDownloaded(fromModel)
                .addOnSuccessListener(haveFrom ->
                        models.isModelDownloaded(toModel)
                                .addOnSuccessListener(haveTo -> {
                                    if (Boolean.TRUE.equals(haveFrom)
                                            && Boolean.TRUE.equals(haveTo)) {
                                        cb.onState(STATE_READY);
                                        runTranslate(translator, text, cb);
                                    } else {
                                        downloadThenTranslate(
                                                translator, text, cb);
                                    }
                                })
                                .addOnFailureListener(e ->
                                        downloadThenTranslate(translator, text, cb)))
                .addOnFailureListener(e ->
                        downloadThenTranslate(translator, text, cb));
    }

    private static void downloadThenTranslate(Translator translator,
                                              String text,
                                              TranslateCallback cb) {
        cb.onState(STATE_DOWNLOADING);
        translator.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .addOnSuccessListener(v -> {
                    cb.onState(STATE_READY);
                    runTranslate(translator, text, cb);
                })
                .addOnFailureListener(e -> {
                    translator.close();
                    cb.onError("download");
                });
    }

    private static void runTranslate(Translator translator, String text,
                                     TranslateCallback cb) {
        translator.translate(text)
                .addOnSuccessListener(translated -> {
                    translator.close();
                    cb.onTranslated(translated);
                })
                .addOnFailureListener(e -> {
                    translator.close();
                    cb.onError("translate");
                });
    }

    /** The measured size of the reader + translator inside
     *  this build, shown in Settings. Updated with the real
     *  numbers of the shipped APK. */
    public static final String SIZE_NOTE =
            "Text reading and translation run on the phone itself "
                    + "(Google ML Kit, bundled): the reader's models, the "
                    + "translation engine and the libraries they need are "
                    + "about 25.6 MB of this app's 25.9 MB — the rest of "
                    + "Gx Galaxy is still well under 1 MB. Translation "
                    + "language packs download once per language, through "
                    + "Google's model service; the words on your screen "
                    + "never leave the phone.";
}
