package com.gathin.photodream;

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
 * Lends pictures, read only, to the app that asked the picker for them (the launcher's "Your pictures"). Not
 * exported: another app can only open a URI this app granted it in the picker's result, and only for reading. Only
 * picture files are served; nothing can be written, listed or deleted through it.
 */
public class ShareProvider extends ContentProvider {

    static final String AUTHORITY = "com.gathin.photodream.share";

    static Uri uriFor(File file) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).encodedPath("/")
                .appendEncodedPath("f").appendPath(file.getAbsolutePath()).build();
    }

    private static File fileFor(Uri uri) throws FileNotFoundException {
        java.util.List<String> segments = uri.getPathSegments();
        if (segments.size() != 2 || !"f".equals(segments.get(0))) throw new FileNotFoundException("not a shared picture");
        File f = new File(segments.get(1));
        String path = f.getPath();
        if (!path.startsWith("/") || path.contains("/../") || path.endsWith("/..")
                || !f.isFile() || !Media.image(f.getName())) {
            throw new FileNotFoundException("not a shared picture");
        }
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !mode.equals("r")) throw new SecurityException("read only");
        return ParcelFileDescriptor.open(fileFor(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        try {
            String name = fileFor(uri).getName().toLowerCase(java.util.Locale.ROOT);
            if (name.endsWith(".png")) return "image/png";
            if (name.endsWith(".webp")) return "image/webp";
            if (name.endsWith(".heic") || name.endsWith(".heif")) return "image/heif";
            return "image/jpeg";
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
        try {
            File f = fileFor(uri);
            MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[]{f.getName(), f.length()});
            return c;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new SecurityException("read only"); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new SecurityException("read only"); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new SecurityException("read only"); }
}
