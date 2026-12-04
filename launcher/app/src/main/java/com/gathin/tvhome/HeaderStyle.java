package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;

import org.json.JSONObject;

/**
 * The header and top shelf options: the clock's and the date's fonts, sizes and formats, the custom greetings,
 * hiding the header while browsing, and the top shelf's style, height, recent-apps strip and idle slideshow. All
 * come from the theme json (which already carries the TV's own overrides, see Appearance); each is off or the
 * launcher's usual look until set.
 */
final class HeaderStyle {

    /** The fonts a clock or a date can use; Outfit is the launcher's own. Each bundled font has its OFL licence. */
    static final String[] FONTS = {"outfit", "inter", "fraunces", "sixtyfour", "caveat", "bebas", "monoton", "bungee",
            "orbitron", "pacifico", "shrikhand", "poiret"};
    static final String[] FONT_NAMES = {"Outfit", "Inter", "Fraunces", "Sixtyfour", "Caveat", "Bebas Neue", "Monoton",
            "Bungee", "Orbitron", "Pacifico", "Shrikhand", "Poiret One"};
    private static final int[] FONT_RES = {R.font.outfit, R.font.inter_regular, R.font.clk_fraunces, R.font.clk_sixtyfour,
            R.font.clk_caveat, R.font.clk_bebas, R.font.clk_monoton, R.font.clk_bungee, R.font.clk_orbitron,
            R.font.clk_pacifico, R.font.clk_shrikhand, R.font.clk_poiret};

    static final String[] SIZES = {"small", "medium", "large", "xlarge"};
    /** date_size, greeting_size, name_size, dock_title_size: a preset scale on the item's own size. */
    static final String[] TEXT_SIZES = {"small", "standard", "large", "xlarge"};
    private static final float[] TEXT_SCALES = {0.85f, 1f, 1.25f, 1.5f};
    static final String[] WEIGHTS = {"thin", "regular", "bold"};
    static final String[] DATE_FORMATS = {"full", "short", "numeric", "hidden"};
    static final String[] SHELF_STYLES = {"art", "blurred", "wallpaper"};
    /** analog_style: the six faces (see CLOCK-NOTICE.txt for where each comes from). */
    static final String[] ANALOG_STYLES = {"minimal", "material", "classic", "glass", "neon", "dots"};
    static final String[] ANALOG_NAMES = {"Minimal", "Material", "Classic", "Glass", "Neon", "Dots"};
    static final int MINIMAL = 0, MATERIAL = 1, CLASSIC = 2, GLASS = 3, NEON = 4, DOTS = 5;
    /** clock_bg: nothing, a soft shadow, a frosted pill behind clock and date, or a dark disc (analog). */
    static final String[] BACKGROUNDS = {"none", "shadow", "pill", "disc"};
    /** clock_glow_style: off, a soft halo in the clock colour, or in the accent colour. */
    static final String[] GLOWS = {"off", "soft", "accent"};

    /** -1: the launcher's own font for the clock or date. */
    int clockFont = -1, dateFont = -1;
    int clockSize = 1, clockWeight = 0, dateFormat = 0, shelfStyle = 0;
    boolean center, seconds, autoHide, recents, slideshow, customGreeting;
    boolean analog;
    int analogStyle = MINIMAL, background = 0, glow = 0;
    /** clock_color, clock_accent, clock_face_color as #RRGGBB, or 0 for the default. */
    int clockColor, accentColor, faceColor;
    String morning = "", afternoon = "", evening = "";
    /** Indexes into TEXT_SIZES; 1 is standard. */
    int dateSize = 1, greetingSize = 1, nameSize = 1, dockTitleSize = 1;

    static final HeaderStyle DEFAULT = new HeaderStyle();

    static HeaderStyle read(JSONObject t) {
        HeaderStyle h = new HeaderStyle();
        if (t == null) return h;
        h.clockFont = indexOf(FONTS, t.optString("clock_font", null), -1);
        h.dateFont = indexOf(FONTS, t.optString("date_font", null), -1);
        h.clockSize = indexOf(SIZES, t.optString("clock_size", null), 1);
        h.clockWeight = indexOf(WEIGHTS, t.optString("clock_weight", null), 0);
        h.dateFormat = indexOf(DATE_FORMATS, t.optString("date_format", null), 0);
        h.shelfStyle = indexOf(SHELF_STYLES, t.optString("shelf_style", null), 0);
        h.center = "center".equalsIgnoreCase(t.optString("clock_position", ""));
        h.seconds = t.optBoolean("clock_seconds", false);
        h.autoHide = t.optBoolean("header_autohide", false);
        h.recents = t.optBoolean("shelf_recents", false);
        h.slideshow = t.optBoolean("shelf_slideshow", false);
        h.customGreeting = t.optBoolean("greeting_custom", false);
        h.morning = t.optString("greeting_morning", "");
        h.afternoon = t.optString("greeting_afternoon", "");
        h.evening = t.optString("greeting_evening", "");
        h.dateSize = indexOf(TEXT_SIZES, t.optString("date_size", null), 1);
        h.greetingSize = indexOf(TEXT_SIZES, t.optString("greeting_size", null), 1);
        h.nameSize = indexOf(TEXT_SIZES, t.optString("name_size", null), 1);
        h.dockTitleSize = indexOf(TEXT_SIZES, t.optString("dock_title_size", null), 1);
        h.analog = "analog".equalsIgnoreCase(t.optString("clock_type", ""));
        h.analogStyle = indexOf(ANALOG_STYLES, t.optString("analog_style", null), MINIMAL);
        h.background = indexOf(BACKGROUNDS, t.optString("clock_bg", null), 0);
        h.glow = indexOf(GLOWS, t.optString("clock_glow_style", null), 0);
        h.clockColor = Festival.parseColor(t.optString("clock_color", ""));
        h.accentColor = Festival.parseColor(t.optString("clock_accent", ""));
        h.faceColor = Festival.parseColor(t.optString("clock_face_color", ""));
        return h;
    }

    static int indexOf(String[] names, String v, int fallback) {
        if (v == null) return fallback;
        String s = v.trim().toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < names.length; i++) if (names[i].equals(s)) return i;
        return fallback;
    }

    /** The font at index i in the given weight (100-900); null when the font can't be loaded. */
    static Typeface typeface(Context ctx, int i, int weight) {
        if (i < 0 || i >= FONT_RES.length) return null;
        try {
            Typeface base = ctx.getResources().getFont(FONT_RES[i]);
            return Build.VERSION.SDK_INT >= 28 ? Typeface.create(base, weight, false) : base;
        } catch (RuntimeException e) {
            return null;
        }
    }

    int clockWeightValue() { return clockWeight == 0 ? 250 : clockWeight == 1 ? 400 : 750; }

    /** The clock's size in sp: the launcher's 52 is "medium". */
    float clockSp() { return clockSize == 0 ? 40f : clockSize == 2 ? 72f : clockSize == 3 ? 96f : 52f; }

    /** The scale for a TEXT_SIZES index. */
    static float scale(int index) { return TEXT_SCALES[Math.max(0, Math.min(TEXT_SCALES.length - 1, index))]; }

    /** The date's pattern, or null for hidden. */
    String datePattern() {
        switch (dateFormat) {
            case 1: return "EEE d MMM";
            case 2: return "dd/MM/yyyy";
            case 3: return null;
            default: return "EEEE d MMMM";
        }
    }

    /** Whether the analog clock can be shown: AnalogClock takes custom faces from Android 12 (API 31). */
    boolean showAnalog(int sdk) { return analog && analogSupported(sdk); }

    /** Whether this Android can draw the analog clock at all (below 12 the digital clock shows instead). */
    static boolean analogSupported(int sdk) { return sdk >= 31; }

    /**
     * shelf_slideshow: the next dock app to show among count. index is the one shown last (-1 before the first),
     * focused the tile focus sits on: the show starts after it, then walks its own way round, every app in turn.
     */
    static int shelfShowNext(int index, int focused, int count) {
        int n = Math.max(1, count);
        return Math.floorMod((index >= 0 ? index : Math.max(-1, focused)) + 1, n);
    }

    /** The analog clock's diameter in dp for clock_size. */
    int analogDp() { return clockSize == 0 ? 72 : clockSize == 2 ? 128 : clockSize == 3 ? 160 : 96; }

    int handColor() { return clockColor != 0 ? clockColor : 0xFFFFFFFF; }

    /** The second hand and accents: clock_accent, else the glow colour given (0: a soft amber). */
    int accent(int glowColor) { return accentColor != 0 ? accentColor : glowColor != 0 ? glowColor : 0xFFFFB23C; }

    /**
     * The colour the clock's accent falls back to when clock_accent is unset: the theme's accent (a festival's, or
     * focus_color), else the glow colour only while the focus Glow is on (a greyed Glow colour changes nothing),
     * else 0, which accent() turns into amber.
     */
    static int accentFallback(int themeAccent, boolean glowOn, int glowColour) {
        if (themeAccent != 0) return themeAccent;
        return glowOn ? glowColour : 0;
    }

    /** The dial's tint: clock_face_color, else the style's own (a light grey for Material, white otherwise). */
    int face() { return faceColor != 0 ? faceColor : analogStyle == MATERIAL ? 0xFFC6CAD6 : 0xFFFFFFFF; }

    /** The glow's colour, or 0 when off. */
    int glowColor(int glowFallback) { return glow == 0 ? 0 : glow == 1 ? handColor() : accent(glowFallback); }

    /** The custom greeting for this hour, or "" to keep the launcher's own. */
    String greetingFor(int hour) {
        if (!customGreeting) return "";
        return hour >= 5 && hour < 12 ? morning : hour >= 12 && hour < 17 ? afternoon : evening;
    }
}
