package com.gathin.photodream;

import android.content.SharedPreferences;

/**
 * The clock's settings: what shows (over the pictures, briefly with each, or the clock alone on black), how it moves,
 * where it sits when it stands still, and its look, the same options as the cleanyourtv-plus header clock. Each is a
 * Choices.Choice in the "options" preferences, so the settings screen, the launcher and the slideshow share them.
 */
final class ClockOptions {

    private ClockOptions() {}

    static final String OFF = "off", PICTURES = "pictures", BRIEFLY = "briefly", ONLY = "only";
    static final Choices.Choice SHOW = new Choices.Choice("clock_show",
            new String[]{OFF, PICTURES, BRIEFLY, ONLY},
            new String[]{"Off", "Over pictures", "Briefly with each", "Clock only"}, OFF);

    static final String STILL = "still", SHIFT = "shift", DRIFT = "drift", HOP = "hop", FLOAT = "float";
    static final Choices.Choice MOVE = new Choices.Choice("clock_move",
            new String[]{STILL, SHIFT, DRIFT, HOP, FLOAT},
            new String[]{"Still", "Small shift", "Drift", "Hop", "Float"}, DRIFT);
    /** The movements that keep the clock at its Placement. */
    static final String[] STAYS = {STILL, SHIFT};

    static final Choices.Choice SPEED = new Choices.Choice("clock_speed",
            new String[]{"gentle", "normal", "lively"},
            new String[]{"Gentle", "Normal", "Lively"}, "normal");

    static final Choices.Choice HOP_EVERY = new Choices.Choice("clock_hop",
            new String[]{"1", "5", "15"},
            new String[]{"Every minute", "Every 5 min", "Every 15 min"}, "5");

    static final Choices.Choice PLACE = new Choices.Choice("clock_place",
            new String[]{"bottom_left", "bottom_center", "center", "top_left", "top_right"},
            new String[]{"Bottom left", "Bottom centre", "Centre", "Top left", "Top right"}, "bottom_left");

    static final String DIGITAL = "digital", ANALOG = "analog";
    static final Choices.Choice TYPE = new Choices.Choice("clock_type",
            new String[]{DIGITAL, ANALOG}, new String[]{"Digital", "Analog"}, DIGITAL);
    /** Below Android 12 the analog clock can't take its faces: only the digital one is offered. */
    static final Choices.Choice TYPE_DIGITAL_ONLY = new Choices.Choice("clock_type",
            new String[]{DIGITAL}, new String[]{"Digital"}, DIGITAL);

    static final String[] ANALOG_STYLES = {"minimal", "material", "classic", "glass", "neon", "dots"};
    static final int MINIMAL = 0, MATERIAL = 1, CLASSIC = 2, GLASS = 3, NEON = 4, DOTS = 5;
    static final Choices.Choice ANALOG_STYLE = new Choices.Choice("clock_analog_style", ANALOG_STYLES,
            new String[]{"Minimal", "Material", "Classic", "Glass", "Neon", "Dots"}, "minimal");

    static final Choices.Choice SIZE = new Choices.Choice("clock_size",
            new String[]{"small", "medium", "large", "xlarge"},
            new String[]{"Small", "Medium", "Large", "Extra large"}, "medium");

    static final Choices.Choice SECONDS = onOff("clock_seconds", false);

    static final Choices.Choice FORMAT = new Choices.Choice("clock_format",
            new String[]{"system", "12", "24"}, new String[]{"System", "12-hour", "24-hour"}, "system");

    static final Choices.Choice DATE = onOff("clock_date", true);

    /** "Same as Home's clock": the look comes from the launcher (HomeClock), when it shares it. */
    static final Choices.Choice SAME_HOME = onOff("clock_same_home", false);

    /** The clock fonts, as in the launcher; "default" is the system's light sans-serif. */
    static final String[] FONTS = {"default", "outfit", "inter", "fraunces", "sixtyfour", "caveat", "bebas", "monoton",
            "bungee", "orbitron", "pacifico", "shrikhand", "poiret"};
    static final Choices.Choice FONT = new Choices.Choice("clock_font", FONTS,
            new String[]{"Default", "Outfit", "Inter", "Fraunces", "Sixtyfour", "Caveat", "Bebas Neue", "Monoton",
                    "Bungee", "Orbitron", "Pacifico", "Shrikhand", "Poiret One"}, "default");

    static final Choices.Choice WEIGHT = new Choices.Choice("clock_weight",
            new String[]{"thin", "regular", "bold"}, new String[]{"Thin", "Regular", "Bold"}, "thin");

    /** The launcher's colour swatches (ColourPicker), White first. */
    private static final String[] SWATCH_NAMES = {"White", "Warm white", "Amber", "Ice", "Apple blue", "Teal", "Mint",
            "Lime", "Gold", "Coral", "Rose", "Violet", "Magenta"};
    private static final String[] SWATCHES = {"#FFFFFF", "#FFE9C7", "#FFB23C", "#BFE6FF", "#0A84FF", "#30D5C8",
            "#5EE6A8", "#C6F432", "#FFD43B", "#FF6F61", "#FF4F8B", "#9B6BFF", "#FF3DF2"};

    static final Choices.Choice COLOR = new Choices.Choice("clock_color", SWATCHES, SWATCH_NAMES, "#FFFFFF");
    static final Choices.Choice ACCENT = new Choices.Choice("clock_accent", SWATCHES, SWATCH_NAMES, "#FFB23C");
    /** "style": the face's own colour (light grey for Material, white otherwise). */
    static final Choices.Choice FACE = new Choices.Choice("clock_face", prepend("style", SWATCHES),
            prepend("Style's own", SWATCH_NAMES), "style");

    static final Choices.Choice BACKGROUND = new Choices.Choice("clock_bg",
            new String[]{"none", "shadow", "pill", "disc"},
            new String[]{"None", "Soft shadow", "Frosted pill", "Disc (analog)"}, "shadow");

    static final Choices.Choice GLOW = new Choices.Choice("clock_glow",
            new String[]{"off", "soft", "accent"}, new String[]{"Off", "Clock colour", "Accent colour"}, "off");

    /** Every clock choice, for OptionRows.set's check of what a value may be. */
    static Choices.Choice[] all(boolean analogOk) {
        return new Choices.Choice[]{SHOW, MOVE, SPEED, HOP_EVERY, PLACE, analogOk ? TYPE : TYPE_DIGITAL_ONLY,
                ANALOG_STYLE, SIZE, SECONDS, FORMAT, DATE, SAME_HOME, FONT, WEIGHT, COLOR, ACCENT, FACE, BACKGROUND, GLOW};
    }

    private static Choices.Choice onOff(String key, boolean on) {
        return new Choices.Choice(key, new String[]{"off", "on"}, new String[]{"Off", "On"}, on ? "on" : "off");
    }

    private static String[] prepend(String first, String[] rest) {
        String[] out = new String[rest.length + 1];
        out[0] = first;
        System.arraycopy(rest, 0, out, 1, rest.length);
        return out;
    }

    /**
     * The old "Time & date" switches become Show, once: "briefly with each picture" wins, as it did before. Run when
     * the preferences are opened; nothing happens when Show was already saved.
     */
    static void migrate(SharedPreferences p) {
        if (p.contains(SHOW.key)) return;
        String show = p.getBoolean(Options.CLOCK_FADES, false) ? BRIEFLY : p.getBoolean(Options.CLOCK, false) ? PICTURES : OFF;
        p.edit().putString(SHOW.key, show).remove(Options.CLOCK).remove(Options.CLOCK_FADES).apply();
    }

    static boolean on(SharedPreferences p, Choices.Choice c) {
        return "on".equals(c.get(p));
    }

    /** Whether the movement keeps the clock at its Placement. */
    static boolean stays(String move) {
        for (String s : STAYS) if (s.equals(move)) return true;
        return false;
    }

    /** The digital clock's size in sp, and the analog clock's diameter in dp, for clock_size's index. */
    static float digitalSp(int size) { return new float[]{56f, 80f, 110f, 150f}[clamp(size, 4)]; }
    static float analogDp(int size) { return new float[]{120f, 170f, 230f, 300f}[clamp(size, 4)]; }
    /** The date line (and the weather) under the clock, in sp. */
    static float dateSp(int size) { return new float[]{18f, 22f, 28f, 36f}[clamp(size, 4)]; }

    /** clock_weight as a font weight (100-900): the launcher's thin, regular and bold. */
    static int weight(int index) { return new int[]{250, 400, 750}[clamp(index, 3)]; }

    /** Drift, in dp per second, for clock_speed; Float's pace as a multiple of its normal one. */
    static float driftDpPerSecond(int speed) { return new float[]{12f, 24f, 48f}[clamp(speed, 3)]; }
    static float floatPace(int speed) { return new float[]{0.5f, 1f, 2f}[clamp(speed, 3)]; }

    private static int clamp(int i, int n) {
        return Math.max(0, Math.min(n - 1, i));
    }

    /**
     * A colour choice's value: any "#RRGGBB" as saved (the launcher's own look may use a colour that isn't one of
     * the swatches), else the choice's own check. FACE may also be "style".
     */
    static String hex(SharedPreferences p, Choices.Choice c) {
        String v = p.getString(c.key, null);
        return v != null && v.matches("#[0-9A-Fa-f]{6}") ? v.toUpperCase(java.util.Locale.ROOT) : c.get(p);
    }

    /** "#RRGGBB" as an opaque colour; white when it can't be read. */
    static int color(String hex) {
        try {
            return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
        } catch (RuntimeException e) {
            return 0xFFFFFFFF;
        }
    }
}
