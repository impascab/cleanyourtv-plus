package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Themes kept on the TV to switch between in Launcher settings. Each pack is a theme folder pushed once from a
 * computer into {@code <theme dir>/theme-packs/<id>/} (config.json plus its wallpaper.jpg or wallpapers/). The
 * theme pushed the usual way stays the base ("Your TV theme"): its device keys - remote remaps, the Home redirect,
 * the dock, Live TV - are laid over whichever pack is active, so switching the look never breaks the TV's setup.
 * Read only: nothing here downloads or writes outside the launcher's own preferences.
 */
final class ThemePacks {

    static final String FOLDER = "theme-packs";
    static final String CHOICE_KEY = "theme_pack";

    /** Settings that belong to this TV, not to a look: always taken from the base theme when a pack is active. */
    static final List<String> DEVICE_KEYS = Arrays.asList(
            "dock_apps", "hidden_apps", "live_tv_package", "live_tv_action", "live_tv_input_id",
            "stock_home_redirect", "power_on_home", "power_on_home_always", "restore_key_services", "app_keys",
            "input_key_keycodes", "key_filter", "launcher_settings_button", "boot_to_live_tv",
            "open_on_start_choice", "consume_volume_keys", "volume_pauses_filter", "gamepad_passthrough");

    static final class Pack {
        final String id;
        final String name;
        final File dir;
        Pack(String id, String name, File dir) { this.id = id; this.name = name; this.dir = dir; }
    }

    private ThemePacks() {}

    /** The packs present under base/theme-packs: folders holding a config.json, by name. */
    static List<Pack> list(File base) {
        List<Pack> result = new ArrayList<>();
        File[] entries = base == null ? null : new File(base, FOLDER).listFiles();
        if (entries == null) return result;
        Arrays.sort(entries, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File f : entries) {
            if (!f.isDirectory() || f.getName().startsWith(".")) continue;
            File config = new File(f, Config.FILE_NAME);
            if (config.isFile() && config.length() > 0) result.add(new Pack(f.getName(), displayName(f.getName()), f));
        }
        return result;
    }

    /** "glass-gallery" -> "Glass gallery", "istanbul_v2" -> "Istanbul v2". */
    static String displayName(String id) {
        String s = id.replace('_', ' ').replace('-', ' ').trim();
        if (s.isEmpty()) return id;
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    /** The folder the theme is read from: the chosen pack's, or the base when none is chosen or it is gone. */
    static File activeDir(File base, String chosen) {
        if (base == null || chosen == null || chosen.isEmpty() || chosen.contains("/") || chosen.startsWith(".")) {
            return base;
        }
        File pack = new File(new File(base, FOLDER), chosen);
        File config = new File(pack, Config.FILE_NAME);
        return config.isFile() && config.length() > 0 ? pack : base;
    }

    static String chosen(Context ctx) {
        return choices(ctx).getString(CHOICE_KEY, null);
    }

    static File activeDir(Context ctx) {
        return activeDir(Config.dir(ctx), chosen(ctx));
    }

    static SharedPreferences choices(Context ctx) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
    }

    /** The pack's settings with this TV's device keys laid on top (the base theme's, when it sets them). */
    static JSONObject withDeviceKeys(JSONObject pack, JSONObject base) {
        if (pack == null) return base;
        if (base == null) return pack;
        try {
            for (String key : DEVICE_KEYS) {
                if (base.has(key)) pack.put(key, base.get(key));
                else if ("dock_apps".equals(key) || "hidden_apps".equals(key)) pack.remove(key);   // the TV's own default
            }
        } catch (Exception ignored) {
            // A malformed key: the pack's own value stays.
        }
        return pack;
    }
}
