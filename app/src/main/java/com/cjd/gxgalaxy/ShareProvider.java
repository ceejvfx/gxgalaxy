package com.cjd.gxgalaxy;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves screenshot files to the share sheet. The one small
 * job a library FileProvider usually does; written directly to
 * keep the app free of libraries. It only ever serves files
 * from Pictures/GxGalaxy and this app's own cache folder, and
 * it is not exported — the receiving app gets a read grant for
 * one share at a time.
 */
public class ShareProvider extends ContentProvider {

    static final String AUTHORITY_SUFFIX = ".shareprovider";

    public static Uri uriFor(android.content.Context ctx, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(ctx.getPackageName() + AUTHORITY_SUFFIX)
                .appendPath(file.getName())
                .build();
    }

    private File resolve(String name) {
        if (name == null || name.contains("/") || name.contains("..")) {
            return null;
        }
        File pics = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES), "GxGalaxy");
        File f = new File(pics, name);
        if (f.isFile()) return f;
        if (getContext() != null) {
            File c = new File(getContext().getCacheDir(), name);
            if (c.isFile()) return c;
        }
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = resolve(uri.getLastPathSegment());
        if (f == null) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name != null && name.toLowerCase(java.util.Locale.US)
                .endsWith(".gif")) {
            return "image/gif";
        }
        return "image/png";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        return 0;
    }
}
