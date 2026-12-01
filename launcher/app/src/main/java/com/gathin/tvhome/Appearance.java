package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * On-TV overrides for any theme key, set from the Appearance & effects screen. They are stored as one JSON object
 * in the launcher's settings and laid over the theme's config.json when Config loads it, so every key a theme can
 * set can also be changed on the TV without its own plumbing. "Follow theme" and a theme switch clear them.
 */
final class Appearance {

    static final String PREF = "appearance_overrides";

    /** The theme json with the overrides laid over it, as the last Config.load saw it; null before the first load. */
    static volatile JSONObject lastTheme;

    private Appearance() {}

    static JSONObject overrides(Context ctx) {
        return parse(prefs(ctx).getString(PREF, null));
    }

    static JSONObject parse(String text) {
        if (text == null || text.isEmpty()) return new JSONObject();
        try {
            return new JSONObject(text);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /** Sets (or with null removes) one override and tells Home to rebuild. */
    static void put(Context ctx, String key, Object value) {
        JSONObject o = overrides(ctx);
        try {
            if (value == null) o.remove(key);
            else o.put(key, value);
        } catch (JSONException ignored) {
            return;
        }
        SharedPreferences p = prefs(ctx);
        p.edit().putString(PREF, o.toString())
                .putLong(Config.SETTINGS_REVISION_KEY, p.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    /** Lays every override over the theme json; returns the json to use (a new one when the theme had none). */
    static JSONObject mergeInto(JSONObject theme, JSONObject overrides) {
        if (overrides == null || overrides.length() == 0) return theme;
        JSONObject json = theme != null ? theme : new JSONObject();
        Iterator<String> keys = overrides.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            try {
                json.put(k, overrides.opt(k));
            } catch (JSONException ignored) {
                // a key a JSONObject cannot hold: leave the theme's value
            }
        }
        return json;
    }

    static void forget(SharedPreferences.Editor editor) {
        editor.remove(PREF);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
    }
}
