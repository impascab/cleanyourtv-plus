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
    static final int[] MINUTES = {5, 15, 30, 60, 120};
    /** What Android TV's own settings store for "never". */
    static final int NEVER_MS = Integer.MAX_VALUE;
    static final int DEFAULT_MINUTES = 5;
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

    /** A timeout in whole minutes (at least 1), or -1 for never or unknown. */
    static int exactMinutes(long ms) {
        if (ms <= 0 || ms >= NEVER_MS) return -1;
        return (int) Math.max(1, Math.round(ms / 60000.0));
    }

    /**
     * "Starts after"'s choices: MINUTES, plus the minutes in use when they aren't one of them (sync.sh's
     * IDLE_MINUTES takes 1 to 1440), so the row shows what the TV really does.
     */
    static int[] choices(int current) {
        if (current < 1 || current > 1440) return MINUTES.clone();
        for (int m : MINUTES) if (m == current) return MINUTES.clone();
        int[] out = new int[MINUTES.length + 1];
        int j = 0;
        boolean placed = false;
        for (int m : MINUTES) {
            if (!placed && current < m) {
                out[j++] = current;
                placed = true;
            }
            out[j++] = m;
        }
        if (!placed) out[j] = current;
        return out;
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

    static int timeoutMs(Context ctx) {
        try {
            return Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, -1);
        } catch (SecurityException e) {
            return -1;
        }
    }

    /** Minutes before the screensaver starts, exactly as set; -1 when it is set to never or unknown. */
    static int minutes(Context ctx) {
        return exactMinutes(timeoutMs(ctx));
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

    /**
     * The screen a screensaver names for its settings (android:settingsActivity in its android.service.dream
     * metadata), the one a stock Android TV's screensaver menu opens; null when it names none.
     */
    static ComponentName settingsActivity(Context ctx, ComponentName dream) {
        if (dream == null) return null;
        PackageManager pm = ctx.getPackageManager();
        try {
            android.content.pm.ServiceInfo si = pm.getServiceInfo(dream, PackageManager.GET_META_DATA);
            try (android.content.res.XmlResourceParser x = si.loadXmlMetaData(pm, "android.service.dream")) {
                if (x == null) return null;
                for (int t = x.next(); t != org.xmlpull.v1.XmlPullParser.END_DOCUMENT; t = x.next()) {
                    if (t != org.xmlpull.v1.XmlPullParser.START_TAG) continue;
                    String[] c = settingsComponent(dream.getPackageName(),
                            x.getAttributeValue("http://schemas.android.com/apk/res/android", "settingsActivity"));
                    return c == null ? null : new ComponentName(c[0], c[1]);
                }
            }
        } catch (PackageManager.NameNotFoundException | org.xmlpull.v1.XmlPullParserException | java.io.IOException
                 | RuntimeException e) {
            return null;
        }
        return null;
    }

    /** {package, class} for a settingsActivity value: "pkg/.Cls", "pkg/pkg.Cls" or a bare class name. */
    static String[] settingsComponent(String pkg, String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String v = value.trim();
        int slash = v.indexOf('/');
        String p = slash < 0 ? pkg : v.substring(0, slash);
        String cls = slash < 0 ? v : v.substring(slash + 1);
        if (p.isEmpty() || cls.isEmpty()) return null;
        if (cls.startsWith(".")) cls = p + cls;
        return new String[]{p, cls};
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
