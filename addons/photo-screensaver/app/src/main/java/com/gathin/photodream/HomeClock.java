package com.gathin.photodream;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Same as Home's clock": the clock's look read from a launcher that shares it (cleanyourtv-plus answers on
 * content://<its package>.clock_look, method "get"). Only the look keys are taken; what shows, how it moves, its
 * size and the date stay this app's own. No such launcher, or no answer: this app's own look, as before.
 */
final class HomeClock {

    private HomeClock() {}

    /** The keys a launcher may set; anything else in its answer is ignored. */
    static final String[] LOOK_KEYS = {"clock_type", "clock_analog_style", "clock_seconds", "clock_format", "clock_font",
            "clock_weight", "clock_color", "clock_accent", "clock_face", "clock_bg", "clock_glow"};

    /** The authority of an installed launcher that shares its clock's look, or null. */
    static String authority(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> homes;
        try {
            homes = pm.queryIntentActivities(home, 0);
        } catch (RuntimeException e) {
            return null;
        }
        for (ResolveInfo r : homes) {
            if (r.activityInfo == null) continue;
            String pkg = r.activityInfo.packageName;
            String authority = pkg + ".clock_look";
            ProviderInfo p = pm.resolveContentProvider(authority, 0);
            if (p != null && pkg.equals(p.packageName)) return authority;
        }
        return null;
    }

    static boolean available(Context c) {
        return authority(c) != null;
    }

    /** The launcher's look, keyed as this app's options, or an empty map. */
    static Map<String, String> look(Context c) {
        String authority = authority(c);
        if (authority == null) return new HashMap<>();
        try {
            Bundle b = c.getContentResolver().call(Uri.parse("content://" + authority), "get", null, null);
            return fromBundle(b);
        } catch (RuntimeException e) {
            return new HashMap<>();
        }
    }

    static Map<String, String> fromBundle(Bundle b) {
        Map<String, String> out = new HashMap<>();
        if (b == null) return out;
        for (String k : LOOK_KEYS) {
            String v = b.getString(k);
            if (v != null) out.put(k, v);
        }
        return out;
    }

    /** The preferences the clock is drawn from: with "Same as Home's clock" on, the launcher's look laid over. */
    static SharedPreferences forClock(Context c, SharedPreferences p) {
        if (!ClockOptions.on(p, ClockOptions.SAME_HOME)) return p;
        Map<String, String> look = look(c);
        return look.isEmpty() ? p : new Overlay(p, look);
    }

    /** Read-only preferences: these strings over the real ones. */
    static final class Overlay implements SharedPreferences {
        private final SharedPreferences base;
        private final Map<String, String> over;

        Overlay(SharedPreferences base, Map<String, String> over) {
            this.base = base;
            this.over = over;
        }

        @Override public Map<String, ?> getAll() {
            Map<String, Object> all = new HashMap<>(base.getAll());
            all.putAll(over);
            return all;
        }
        @Override public String getString(String key, String defValue) {
            return over.containsKey(key) ? over.get(key) : base.getString(key, defValue);
        }
        @Override public Set<String> getStringSet(String key, Set<String> defValues) { return base.getStringSet(key, defValues); }
        @Override public int getInt(String key, int defValue) { return base.getInt(key, defValue); }
        @Override public long getLong(String key, long defValue) { return base.getLong(key, defValue); }
        @Override public float getFloat(String key, float defValue) { return base.getFloat(key, defValue); }
        @Override public boolean getBoolean(String key, boolean defValue) { return base.getBoolean(key, defValue); }
        @Override public boolean contains(String key) { return over.containsKey(key) || base.contains(key); }
        @Override public Editor edit() { return base.edit(); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
    }
}
