package com.gathin.tvhome;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * "Your pictures": copies the pictures the Photos app's picker handed back (read-only content URIs, granted for this
 * one result) into the launcher's own private folder, scaled to the screen and turned upright, so Home never reads
 * outside its own files and needs no storage permission. The previous set is replaced only once the new one is ready.
 */
final class MyWallpapers {

    private MyWallpapers() {}

    /** Copies the pictures and returns how many made it; 0 leaves the previous set untouched. */
    static int replace(Context context, List<Uri> uris, int screenW, int screenH) {
        File target = Config.myWallpapers(context);
        File staging = new File(context.getFilesDir(), "my_wallpapers.new");
        deleteAll(staging);
        if (!staging.mkdirs() && !staging.isDirectory()) return 0;
        ContentResolver resolver = context.getContentResolver();
        int n = 0;
        StringBuilder names = new StringBuilder();
        for (Uri uri : uris) {
            Bitmap b = decode(resolver, uri, screenW, screenH);
            if (b == null) continue;
            File out = new File(staging, String.format(Locale.ROOT, "mine-%03d.jpg", n + 1));
            try (FileOutputStream stream = new FileOutputStream(out)) {
                if (b.compress(Bitmap.CompressFormat.JPEG, 90, stream)) {
                    String name = displayName(resolver, uri);
                    if (name != null) names.append(out.getName()).append('\t').append(name).append('\n');
                    n++;
                }
            } catch (Exception ignored) {
                // One unreadable picture does not stop the others.
            } finally {
                b.recycle();
            }
        }
        if (n == 0) {
            deleteAll(staging);
            return 0;
        }
        if (names.length() > 0) {
            try (FileOutputStream stream = new FileOutputStream(new File(staging, WallpaperCaptions.NAMES_FILE))) {
                stream.write(names.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                // no names: the pictures still show
            }
        }
        deleteAll(target);
        if (!staging.renameTo(target)) return 0;
        return n;
    }

    /** The picture's own name without its extension ("Lake Louise"), or null. */
    private static String displayName(ContentResolver resolver, Uri uri) {
        String name = null;
        try (android.database.Cursor c = resolver.query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
        } catch (Exception ignored) {
            // a provider without names
        }
        if (name == null) {
            String last = uri.getLastPathSegment();
            if (last != null && last.contains(".")) name = last.substring(last.lastIndexOf('/') + 1);
        }
        if (name == null) return null;
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        name = name.replace('\t', ' ').replace('\n', ' ').replace('_', ' ').trim();
        return name.isEmpty() ? null : name;
    }

    /** Decodes at about screen size (covering it, never larger than needed), upright per EXIF. */
    private static Bitmap decode(ContentResolver resolver, Uri uri, int screenW, int screenH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = resolver.openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int rotation = rotation(resolver, uri);
            boolean sideways = rotation % 180 != 0;
            int w = sideways ? bounds.outHeight : bounds.outWidth, h = sideways ? bounds.outWidth : bounds.outHeight;
            int sample = 1;
            while (w / (sample * 2) >= screenW && h / (sample * 2) >= screenH) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bitmap;
            try (InputStream in = resolver.openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bitmap == null) return null;
            // Down to just covering the screen, and upright.
            float scale = Math.min(1f, Math.max((float) screenW / (sideways ? bitmap.getHeight() : bitmap.getWidth()),
                    (float) screenH / (sideways ? bitmap.getWidth() : bitmap.getHeight())));
            if (scale >= 0.999f && rotation == 0) return bitmap;
            Matrix m = new Matrix();
            m.postScale(scale, scale);
            m.postRotate(rotation);
            Bitmap out = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
            if (out != bitmap) bitmap.recycle();
            return out;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private static int rotation(ContentResolver resolver, Uri uri) {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) return 0;
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (o == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (o == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (o == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (Exception ignored) {
            // PNG / WebP / no EXIF: as it is.
        }
        return 0;
    }

    private static void deleteAll(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) f.delete();
        dir.delete();
    }
}
