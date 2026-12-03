package com.gathin.tvhome;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.service.dreams.DreamService;
import java.util.ArrayList;
import java.util.List;

/**
 * The TV's own screensaver (Android's "Daydream"), for Appearance's Screensaver page: which one runs and after how
 * long. These are TV settings, not theme keys: screensaver_components and screensaver_enabled (secure) and
 * screen_off_timeout (system), the same values cleanyourtv's Photos add-on sets with sync.sh IDLE_MINUTES.
 * Writing them needs WRITE_SECURE_SETTINGS, which build-and-install grants with the remote helpers; without it
 * the page only shows them. With the screensaver off, the same timeout would put the screen to sleep, so Off also
 * sets it to never and remembers the minutes for when a screensaver is chosen again.
 */
final class TvScreensaver {
    static final int[] MINUTES = {1, 2, 5, 10, 15, 30, 60};
    /** What Android TV's own settings store for "never". */
    static final int NEVER_MS = Integer.MAX_VALUE;
    static final int DEFAULT_MINUTES = 5;
    static final String PHOTOS_PACKAGE = "com.gathin.photodream";
    private static final String ENABLED = "screensaver_enabled";
    private static final String COMPONENTS = "screensaver_components";
    /** In the launcher's settings: the minutes in use before Off set the timeout to never. */
    static final String MINUTES_BEFORE_OFF = "tv_screensaver_minutes_before_off";

    private TvScreensaver() {
    }

    /** A screensaver installed on the TV. */
    static final class Dream {
        final ComponentName component;
        final String label;
        Dream(ComponentName component, String label) { this.component = component; this.label = label; }
    }

    /** The Photos add-on's own settings, which Google TV's screensaver menu doesn't offer. */
    static ComponentName photosSettings() {
        return new ComponentName(PHOTOS_PACKAGE, PHOTOS_PACKAGE + ".SettingsActivity");
    }

    /** Its slideshow, the same one the screensaver shows (its card on Home). */
    static ComponentName photosSlideshow() {
        return new ComponentName(PHOTOS_PACKAGE, PHOTOS_PACKAGE + ".SlideshowActivity");
    }

    static boolean canWrite(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    /** The index in MINUTES closest to a timeout, or -1 for never or unknown. */
    static int nearestIndex(long ms) {
        if (ms <= 0 || ms >= NEVER_MS) return -1;
        double minutes = ms / 60000.0;
        int best = 0;
        for (int i = 1; i < MINUTES.length; i++) {
            if (Math.abs(MINUTES[i] - minutes) < Math.abs(MINUTES[best] - minutes)) best = i;
        }
        return best;
    }

    static int toMs(int minutes) {
        return minutes * 60000;
    }

    /** The first component of a screensaver_components value ("pkg/.Cls,pkg2/.Cls2"), or null. */
    static ComponentName firstComponent(String value) {
        if (value == null || value.isEmpty()) return null;
        int comma = value.indexOf(',');
        return ComponentName.unflattenFromString(comma < 0 ? value : value.substring(0, comma));
    }

    /** "On Home, the clock starts first, 3 min before Photos", or null when only one of them runs. */
    static String whichFirst(int clockMinutes, int tvMinutes, String tvLabel) {
        if (clockMinutes <= 0 || tvMinutes <= 0 || tvLabel == null) return null;
        if (clockMinutes < tvMinutes) {
            return "On Home it starts first, " + (tvMinutes - clockMinutes) + " min before " + tvLabel;
        }
        if (clockMinutes == tvMinutes) return "Starts with " + tvLabel + ": set one earlier";
        return tvLabel + " starts first (after " + tvMinutes + " min), so this never shows";
    }

    static int timeoutMs(Context ctx) {
        try {
            return Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, -1);
        } catch (SecurityException e) {
            return -1;
        }
    }

    /** Minutes before the screensaver starts; -1 when it is set to never or unknown. */
    static int minutes(Context ctx) {
        int i = nearestIndex(timeoutMs(ctx));
        return i < 0 ? -1 : MINUTES[i];
    }

    static boolean setMinutes(Context ctx, int minutes) {
        return put(() -> Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, toMs(minutes)));
    }

    /** Whether a screensaver is on (screensaver_enabled, 1 unless set). */
    static boolean enabled(Context ctx) {
        try {
            return Settings.Secure.getInt(ctx.getContentResolver(), ENABLED, 1) != 0;
        } catch (SecurityException e) {
            return true;
        }
    }

    static ComponentName current(Context ctx) {
        try {
            return firstComponent(Settings.Secure.getString(ctx.getContentResolver(), COMPONENTS));
        } catch (SecurityException e) {
            return null;
        }
    }

    /** The screensavers installed, by label. */
    static List<Dream> installed(Context ctx) {
        List<Dream> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        for (ResolveInfo ri : pm.queryIntentServices(new Intent(DreamService.SERVICE_INTERFACE), 0)) {
            if (ri.serviceInfo == null) continue;
            out.add(new Dream(new ComponentName(ri.serviceInfo.packageName, ri.serviceInfo.name),
                    String.valueOf(ri.loadLabel(pm))));
        }
        out.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    static boolean photosInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getActivityInfo(photosSettings(), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Turns the screensaver on with this one; a timeout of never (set by Off) goes back to the minutes before. */
    static boolean choose(Context ctx, ComponentName dream, int minutesBeforeOff) {
        ContentResolver cr = ctx.getContentResolver();
        boolean ok = put(() -> Settings.Secure.putString(cr, COMPONENTS, dream.flattenToShortString()))
                && put(() -> Settings.Secure.putInt(cr, ENABLED, 1));
        if (ok && minutes(ctx) < 0) ok = setMinutes(ctx, minutesBeforeOff > 0 ? minutesBeforeOff : DEFAULT_MINUTES);
        return ok;
    }

    /** No screensaver: and the timeout to never, as the same timeout would otherwise put the screen to sleep. */
    static boolean off(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        return put(() -> Settings.Secure.putInt(cr, ENABLED, 0))
                && put(() -> Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, NEVER_MS));
    }

    private interface Write { boolean run(); }

    private static boolean put(Write w) {
        try {
            return w.run();
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }
}
