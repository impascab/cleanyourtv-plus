package com.gathin.tvhome;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The header clock's look, for a screensaver that offers "Same as Home's clock" (the Photos add-on does). Read
 * only, and only the clock's look: no app, account or file is reachable through it.
 *
 *   content call --uri content://com.gathin.tvhome.clock_look --method get
 *
 * The answer is a Bundle of strings: clock_type (digital, analog), clock_analog_style, clock_seconds (on, off),
 * clock_format (system, 12, 24), clock_font ("default" for the launcher's own light sans-serif), clock_weight,
 * clock_color, clock_accent, clock_face ("style" or #RRGGBB), clock_bg and clock_glow (off, soft, accent), plus
 * version 1. The colours are #RRGGBB with the launcher's own fallbacks already applied.
 */
public class ClockLookProvider extends ContentProvider {

    static final int VERSION = 1;

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!"get".equals(method) || getContext() == null) return null;
        Config cfg = Config.load(getContext());
        Effects fx = cfg.effects.gated(cfg.animations, cfg.reducedMotion);
        int glowFallback = HeaderStyle.accentFallback(cfg.focusColor, fx.breathe, Festival.parseColor(fx.glowColor));
        Bundle b = new Bundle();
        b.putInt("version", VERSION);
        for (Map.Entry<String, String> e : values(cfg.header, cfg.clockFormat, glowFallback).entrySet()) {
            b.putString(e.getKey(), e.getValue());
        }
        return b;
    }

    /** The look as a screensaver's clock options would name it. */
    static Map<String, String> values(HeaderStyle hs, String clockFormat, int glowFallback) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("clock_type", hs.analog ? "analog" : "digital");
        v.put("clock_analog_style", HeaderStyle.ANALOG_STYLES[clamp(hs.analogStyle, HeaderStyle.ANALOG_STYLES.length)]);
        v.put("clock_seconds", hs.seconds ? "on" : "off");
        String f = clockFormat == null ? "" : clockFormat.trim();
        v.put("clock_format", "12".equals(f) || "24".equals(f) ? f : "system");
        v.put("clock_font", hs.clockFont >= 0 && hs.clockFont < HeaderStyle.FONTS.length ? HeaderStyle.FONTS[hs.clockFont] : "default");
        v.put("clock_weight", HeaderStyle.WEIGHTS[clamp(hs.clockWeight, HeaderStyle.WEIGHTS.length)]);
        v.put("clock_color", hex(hs.handColor()));
        v.put("clock_accent", hex(hs.accent(glowFallback)));
        v.put("clock_face", hs.faceColor != 0 ? hex(hs.faceColor) : "style");
        v.put("clock_bg", HeaderStyle.BACKGROUNDS[clamp(hs.background, HeaderStyle.BACKGROUNDS.length)]);
        v.put("clock_glow", HeaderStyle.GLOWS[clamp(hs.glow, HeaderStyle.GLOWS.length)]);
        return v;
    }

    static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    private static int clamp(int i, int n) {
        return Math.max(0, Math.min(n - 1, i));
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { return 0; }
}
