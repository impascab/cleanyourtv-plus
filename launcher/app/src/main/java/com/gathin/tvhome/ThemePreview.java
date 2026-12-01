package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.Window;

import java.io.File;
import java.io.FileOutputStream;

/**
 * The preview in Launcher settings > Theme for a theme that came without a screenshot.jpg: the first time Home shows
 * it, a small picture of Home itself (this launcher's own window, nothing else on screen) is saved in the theme's
 * folder. Once per theme; a screenshot.jpg shipped with the theme always wins.
 */
final class ThemePreview {

    static final String AUTO_NAME = "preview-auto.jpg";
    private static final int WIDTH = 640, HEIGHT = 360;

    private ThemePreview() {}

    /** True when the theme folder has neither a shipped screenshot nor an earlier capture. */
    static boolean needed(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        for (String name : new String[]{"screenshot.jpg", "screenshot.png", AUTO_NAME}) {
            File f = new File(dir, name);
            if (f.isFile() && f.length() > 0) return false;
        }
        return true;
    }

    /** Captures Home into the active theme's folder when it has no preview yet. Call while Home is on screen. */
    static void captureIfNeeded(Activity home) {
        File dir = ThemePacks.activeDir(home);
        if (!needed(dir) || home.isFinishing() || !home.hasWindowFocus()) return;
        Window window = home.getWindow();
        if (window == null || window.getDecorView().getWidth() == 0) return;
        Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            return;
        }
        try {
            PixelCopy.request(window, bitmap, result -> {
                if (result != PixelCopy.SUCCESS) {
                    bitmap.recycle();
                    return;
                }
                new Thread(() -> save(bitmap, new File(dir, AUTO_NAME)), "theme-preview").start();
            }, new Handler(Looper.getMainLooper()));
        } catch (IllegalArgumentException e) {
            bitmap.recycle();   // the window has no surface yet
        }
    }

    private static void save(Bitmap bitmap, File target) {
        File tmp = new File(target.getParentFile(), AUTO_NAME + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
        } catch (Exception ignored) {
            tmp.delete();
            return;
        } finally {
            bitmap.recycle();
        }
        if (!tmp.renameTo(target)) tmp.delete();
    }
}
