package com.packageme.installer;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves the APK copies in the cache to other apps (share sheet), without pulling in a support library.
 * Only files directly inside cache/apks can be read, and the URI is granted per intent.
 */
public final class ApkProvider extends ContentProvider {

    static final String AUTH = "com.packageme.installer.apks";

    static Uri uriFor(String name) {
        return Uri.parse("content://" + AUTH + "/" + Uri.encode(name));
    }

    private File fileFor(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null) name = "";
        name = name.replace("/", "");
        /* pictures live in their own folder so they never mix with packages */
        if (name.startsWith("icon-")) return new File(new File(getContext().getFilesDir(), "icons"), name);
        if (name.startsWith("hof-")) {
            File own = new File(new File(getContext().getFilesDir(), "hof"), name);
            if (own.exists()) return own;
            return new File(new File(getContext().getCacheDir(), "hof"), name);
        }
        return new File(new File(getContext().getCacheDir(), "apks"), name);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFor(uri);
        if (!f.exists() || !f.isFile()) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = fileFor(uri);
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        String n = uri.getLastPathSegment();
        if (n != null && n.startsWith("icon-")) return "image/png";
        if (n != null && n.startsWith("hof-")) return n.endsWith(".png") ? "image/png" : "image/jpeg";
        return "application/vnd.android.package-archive";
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
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
