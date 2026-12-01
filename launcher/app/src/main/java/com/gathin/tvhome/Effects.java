package com.gathin.tvhome;

import android.content.SharedPreferences;
import android.content.res.Resources;
import android.view.KeyEvent;

import org.json.JSONObject;

/**
 * Optional motion effects, each off unless config.xml, a theme's config.json or the TV's Launcher settings turns
 * it on (in that order, the last one winning). They only run while animations are on and reduced motion is off.
 *
 * focus_tilt: the focused tile tilts toward the D-pad direction just pressed, then springs flat.
 * focus_sweep: a band of light sweeps once across the focused tile.
 * depth_focus: the focused tile lifts higher while the other tiles shrink and dim.
 * living_wallpaper: the wallpaper zooms and pans slowly (Ken Burns), and a new picture crossfades in.
 * focus_breathe: a halo around the focus slowly brightens and fades.
 * tvos_focus: no glass outline; the focused tile itself lifts with a big soft shadow and a glossy top highlight.
 * effects_strength: subtle, medium or strong (the default), how far each effect goes.
 */
final class Effects {

    static final String TILT = "focus_tilt", SWEEP = "focus_sweep", DEPTH = "depth_focus",
            LIVING = "living_wallpaper", BREATHE = "focus_breathe", TVOS = "tvos_focus";
    /** Phase 4: Apple TV ideas, each a switch (with its own strength where it scales). */
    static final String PARALLAX = "layered_parallax", FROST_DOCK = "frosted_dock", HERO = "hero_parallax",
            JIGGLE = "edit_jiggle", CONTROL = "control_center", ANCHOR = "focus_anchor", CLICK = "click_sound",
            WALL_DEPTH = "wallpaper_depth", FROST_TILES = "frosted_tiles";
    static final String[] KEYS = {TILT, SWEEP, DEPTH, LIVING, BREATHE, TVOS,
            PARALLAX, FROST_DOCK, HERO, JIGGLE, CONTROL, ANCHOR, CLICK, WALL_DEPTH, FROST_TILES};
    static final int I_PARALLAX = 6, I_FROST_DOCK = 7, I_HERO = 8, I_JIGGLE = 9, I_CONTROL = 10, I_ANCHOR = 11,
            I_CLICK = 12, I_WALL_DEPTH = 13, I_FROST_TILES = 14;
    /** Which of the Phase 4 switches are motion (off with animations off or reduced motion). */
    private static final boolean[] MOTION = {true, true, true, true, true, false,
            true, false, true, true, false, true, false, true, false};
    /** typography: classic (Outfit) or inter. */
    static final String TYPOGRAPHY = "typography";
    static final String STRENGTH = "effects_strength";
    static final String[] STRENGTHS = {"subtle", "medium", "strong"};
    static final int SUBTLE = 0, MEDIUM = 1, STRONG = 2;

    static final Effects NONE = new Effects(false, false, false, false, false, false, STRONG);

    /** focus_style: classic glass ring, tvOS card, tvOS card with a light rim, or a floating card. */
    static final String FOCUS_STYLE = "focus_style";
    static final String[] FOCUS_STYLES = {"classic", "tvos", "tvos_rim", "floating"};
    static final int CLASSIC = 0, TVOS_CARD = 1, TVOS_RIM = 2, FLOATING = 3;
    /** One of FOCUS_STYLES' indexes; classic unless a theme or the TV picks another. */
    int focusStyle = CLASSIC;

    /** glow_shape: where the focus glow's light falls. Stage light also lights the tile's face. */
    static final String GLOW_SHAPE = "glow_shape";
    static final String[] GLOW_SHAPES = {"halo", "underglow", "backlight", "rim", "neon", "spill", "stage", "softbox",
            "volumetric"};
    static final int HALO = 0, UNDERGLOW = 1, BACKLIGHT = 2, RIM = 3, NEON = 4, SPILL = 5, STAGE = 6, SOFTBOX = 7,
            VOLUMETRIC = 8;
    /** glow_anim: how the glow moves. */
    static final String GLOW_ANIM = "glow_anim";
    static final String[] GLOW_ANIMS = {"breathe", "heartbeat", "candle", "drift", "ripple", "shimmer", "static"};
    static final int BREATHE_ANIM = 0, HEARTBEAT = 1, CANDLE = 2, DRIFT = 3, RIPPLE = 4, SHIMMER = 5, STATIC = 6;
    /** glow_color: "app" (each app's colour), "white" or #RRGGBB; empty falls back to focus_color, then the app. */
    static final String GLOW_COLOR = "glow_color";
    /** glow_time_of_day: the glow colour follows the hour (warm white, amber, ice blue) instead of glow_color. */
    static final String GLOW_TIME = "glow_time_of_day";

    int glowShape = HALO, glowAnim = BREATHE_ANIM;
    String glowColor = "";
    boolean glowTimeOfDay;

    static int indexIn(String[] names, String value, int fallback) {
        if (value == null) return fallback;
        String v = value.trim().toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < names.length; i++) if (names[i].equals(v)) return i;
        return fallback;
    }

    /**
     * The glow's colour for a focused app: time of day when asked, else glow_color (app, white or a colour), else the
     * theme's fixed focus colour, else the app's own colour, else white. fixed is focus_color (0 when unset).
     */
    int glowColorFor(int appColor, int fixed, int minuteOfDay) {
        if (glowTimeOfDay) {
            String mood = WallpaperMood.timeOfDay(minuteOfDay, WallpaperMood.DEFAULT_SUNRISE, WallpaperMood.DEFAULT_SUNSET);
            return WallpaperMood.MORNING.equals(mood) ? 0xFFFFE9C7 : WallpaperMood.EVENING.equals(mood) ? 0xFFFFB23C : 0xFFBFE6FF;
        }
        String c = glowColor == null ? "" : glowColor.trim();
        if ("white".equalsIgnoreCase(c)) return 0xFFFFFFFF;
        if ("app".equalsIgnoreCase(c)) return appColor != 0 ? appColor | 0xFF000000 : 0xFFFFFFFF;
        int parsed = Festival.parseColor(c);
        if (parsed != 0) return parsed;
        if (fixed != 0) return fixed;
        return appColor != 0 ? appColor | 0xFF000000 : 0xFFFFFFFF;
    }

    final boolean tilt, sweep, depth, living, breathe, tvos;
    /** The Phase 4 switches, indexed like KEYS from 6 (I_PARALLAX...). */
    private final boolean[] more = new boolean[KEYS.length];
    /** typography inter instead of the classic Outfit. */
    boolean inter;
    /** The overall strength (effects_strength), 0 subtle, 1 medium, 2 strong: the default for every effect. */
    final int strength;
    /** Each effect's own strength (<key>_strength), in KEYS order. */
    private final int[] each;

    Effects(boolean tilt, boolean sweep, boolean depth, boolean living, boolean breathe, boolean tvos, int strength) {
        this(tilt, sweep, depth, living, breathe, tvos, strength, null);
    }

    Effects(boolean tilt, boolean sweep, boolean depth, boolean living, boolean breathe, boolean tvos, int strength,
            int[] each) {
        this.tilt = tilt;
        this.sweep = sweep;
        this.depth = depth;
        this.living = living;
        this.breathe = breathe;
        this.tvos = tvos;
        this.strength = clamp(strength);
        this.each = new int[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) this.each[i] = clamp(each == null || i >= each.length ? strength : each[i]);
    }

    private static int clamp(int s) {
        return Math.max(SUBTLE, Math.min(STRONG, s));
    }

    /** A Phase 4 switch, by its index in KEYS (I_PARALLAX...). */
    boolean has(int index) { return more[index]; }

    /** A strength-scaled number for any switch by index: subtle, medium or strong. */
    float level(int index, float subtle, float medium, float strong) { return pick(index, subtle, medium, strong); }

    /** One effect's strength, by its index in KEYS. */
    int strengthOf(int index) {
        return each[index];
    }

    /**
     * All motion effects off when animations are off or motion is reduced; otherwise as configured. The focus style
     * is a look, not a motion, so it stays (a tvOS card is still a card, it just doesn't tilt).
     */
    Effects gated(boolean animations, boolean reducedMotion) {
        if (animations && !reducedMotion) return this;
        Effects still = new Effects(false, false, false, false, false, focusStyle != CLASSIC, strength, each);
        still.focusStyle = focusStyle;
        still.copyGlow(this);
        still.inter = inter;
        for (int i = I_PARALLAX; i < KEYS.length; i++) still.more[i] = more[i] && !MOTION[i];
        return still;
    }

    void copyGlow(Effects from) {
        glowShape = from.glowShape;
        glowAnim = from.glowAnim;
        glowColor = from.glowColor;
        glowTimeOfDay = from.glowTimeOfDay;
    }

    /** A card style (anything but the classic glass): no glass ring, squircle corners, lift, shadow and gloss. */
    boolean card() { return focusStyle != CLASSIC; }

    /** How much the focused tile grows: the card styles' own zoom, else the caller's usual one. */
    float focusScale(float usual) {
        return focusStyle == FLOATING ? 1.08f : focusStyle == CLASSIC ? usual : 1.10f;
    }

    /** Corner radius as a share of the tile's width for the card styles (tvOS's rounder, continuous corners). */
    static final float CARD_RADIUS_SHARE = 0.13f;

    boolean on(int index) {
        if (index >= I_PARALLAX) return more[index];
        switch (index) {
            case 0: return tilt;
            case 1: return sweep;
            case 2: return depth;
            case 3: return living;
            case 4: return breathe;
            default: return tvos;
        }
    }

    // ---- the strength table (subtle, medium, strong) ----------------------------------------------------------

    private float pick(int effect, float subtle, float medium, float strong) {
        int s = each[effect];
        return s == SUBTLE ? subtle : s == MEDIUM ? medium : strong;
    }

    float tiltSide() { return pick(0, 6f, 8f, 10f); }
    float tiltVertical() { return pick(0, 5f, 6f, 8f); }

    /** Peak alpha of the light band, 0-255. */
    int sweepAlpha() { return (int) pick(1, 0x3D, 0x59, 0x80); }
    /** Band width as a share of the tile's width. */
    float sweepBand() { return pick(1, 0.55f, 0.6f, 0.65f); }
    long sweepMs() { return (long) pick(1, 620, 650, 700); }

    float depthScale() { return pick(2, 0.96f, 0.93f, 0.90f); }
    float depthAlpha() { return pick(2, 0.78f, 0.68f, 0.55f); }
    float liftYdp() { return pick(2, 8f, 9f, 10f); }
    float liftZdp() { return pick(2, 16f, 18f, 20f); }

    /** How far a focused grid tile rises, in dp: 4 normally, more with depth_focus or tvos_focus. */
    float tileLiftDp() {
        if (focusStyle == FLOATING) return pick(5, 9f, 11f, 13f);
        return depth ? liftYdp() : tvos ? 6f : 4f;
    }

    /** The focused tile's elevation in dp, which sets its shadow: tvos_focus casts the biggest, softest one. */
    float tileElevationDp() {
        float card = focusStyle == FLOATING ? pick(5, 26f, 32f, 40f) : tvos ? pick(5, 18f, 22f, 28f) : 0f;
        return Math.max(depth ? liftZdp() : 8f, card);
    }

    float breatheMin() { return pick(4, 0.25f, 0.15f, 0f); }
    float breatheMax() { return pick(4, 0.7f, 0.9f, 1f); }
    float breatheReachDp() { return pick(4, 14f, 20f, 26f); }
    float breatheBlurDp() { return pick(4, 10f, 14f, 18f); }
    long breathePeriodMs() { return (long) pick(4, 4800, 4000, 3200); }

    float livingZoomMin() { return pick(3, 1.04f, 1.0f, 1.0f); }
    float livingZoomMax() { return pick(3, 1.08f, 1.10f, 1.15f); }
    /** How far the picture pans, as a share of the screen, before the zoom margin clamps it. */
    float livingPan() { return pick(3, 0.01f, 0.025f, 0.04f); }
    long livingOneWayMs() { return (long) pick(3, 40_000, 25_000, 20_000); }

    /** The most a picture zoomed by scale can be moved, as a share of the screen, before an edge shows. */
    static float panLimit(float scale) {
        return Math.max(0f, (scale - 1f) / 2f);
    }

    static float clampPan(float wanted, float scale) {
        float limit = panLimit(scale);
        return Math.max(-limit, Math.min(limit, wanted));
    }

    // ---- reading -------------------------------------------------------------------------------------------------

    static int strengthOf(String value, int fallback) {
        if (value == null) return fallback;
        String v = value.trim().toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < STRENGTHS.length; i++) if (STRENGTHS[i].equals(v)) return i;
        return fallback;
    }

    static Effects read(Resources res, JSONObject theme, SharedPreferences choices) {
        boolean[] v = new boolean[KEYS.length];
        boolean[] base = {
                res.getBoolean(R.bool.focus_tilt), res.getBoolean(R.bool.focus_sweep),
                res.getBoolean(R.bool.depth_focus), res.getBoolean(R.bool.living_wallpaper),
                res.getBoolean(R.bool.focus_breathe), res.getBoolean(R.bool.tvos_focus)};
        System.arraycopy(base, 0, v, 0, base.length);
        // The theme json already carries the TV's overrides (Appearance); the older per-key choices are not read.
        for (int i = 0; i < KEYS.length; i++) {
            Object t = theme == null ? null : theme.opt(KEYS[i]);
            if (t instanceof Boolean) v[i] = (Boolean) t;
        }
        int strength = strengthOf(res.getString(R.string.effects_strength), STRONG);
        if (theme != null) strength = strengthOf(theme.optString(STRENGTH, null), strength);
        int[] each = new int[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) {
            each[i] = theme == null ? strength : strengthOf(theme.optString(KEYS[i] + "_strength", null), strength);
        }
        int style = v[5] ? TVOS_CARD : CLASSIC;   // tvos_focus, the older switch, still counts
        if (theme != null) {
            String chosen = theme.optString(FOCUS_STYLE, null);
            for (int i = 0; chosen != null && i < FOCUS_STYLES.length; i++) if (FOCUS_STYLES[i].equals(chosen)) style = i;
        }
        Effects e = new Effects(v[0], v[1], v[2], v[3], v[4], style != CLASSIC, strength, each);
        e.focusStyle = style;
        for (int i = I_PARALLAX; i < KEYS.length; i++) e.more[i] = v[i];
        e.inter = theme != null && "inter".equalsIgnoreCase(theme.optString(TYPOGRAPHY, ""));
        if (theme != null) {
            e.glowShape = indexIn(GLOW_SHAPES, theme.optString(GLOW_SHAPE, null), HALO);
            e.glowAnim = indexIn(GLOW_ANIMS, theme.optString(GLOW_ANIM, null), BREATHE_ANIM);
            e.glowColor = theme.optString(GLOW_COLOR, "");
            e.glowTimeOfDay = theme.optBoolean(GLOW_TIME, false);
        }
        return e;
    }

    static void forget(SharedPreferences.Editor editor) {
        for (String k : KEYS) editor.remove(k);
        editor.remove(STRENGTH);
    }

    /**
     * The starting tilt of a tile focused by a D-pad key, in degrees {rotationX, rotationY}: the tile leans the way
     * focus travelled, as if it was pushed there. 0 for any other key. rtl flips Left and Right.
     */
    static float[] tiltFor(int keyCode, boolean rtl, float side, float vertical) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return new float[]{0f, rtl ? side : -side};
            case KeyEvent.KEYCODE_DPAD_RIGHT: return new float[]{0f, rtl ? -side : side};
            case KeyEvent.KEYCODE_DPAD_UP: return new float[]{vertical, 0f};
            case KeyEvent.KEYCODE_DPAD_DOWN: return new float[]{-vertical, 0f};
            default: return new float[]{0f, 0f};
        }
    }
}
