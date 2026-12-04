package com.gathin.photodream;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * The settings that take one value from a short list, for the TV-style settings rows (Left/Right step through the
 * values) and for the slideshow that reads them. Each is stored as a string in the "options" preferences.
 */
final class Choices {

    /** One setting: its key, the stored values in order, what each value is called on screen, and the default. */
    static final class Choice {
        final String key;
        final String[] values;
        final String[] labels;
        final String fallback;

        Choice(String key, String[] values, String[] labels, String fallback) {
            this.key = key;
            this.values = values;
            this.labels = labels;
            this.fallback = fallback;
        }

        String get(SharedPreferences p) {
            String v = p.getString(key, fallback);
            for (String s : values) if (s.equals(v)) return s;
            return fallback;
        }

        int index(SharedPreferences p) {
            String v = get(p);
            for (int i = 0; i < values.length; i++) if (values[i].equals(v)) return i;
            return 0;
        }

        String label(SharedPreferences p) {
            return labels[index(p)];
        }

        /** One step forward (+1) or back (-1), wrapping; saved at once. Returns the new value. */
        String step(SharedPreferences p, int direction) {
            int n = values.length;
            String next = values[((index(p) + direction) % n + n) % n];
            p.edit().putString(key, next).apply();
            return next;
        }
    }

    private Choices() {}

    static final Choice ORDER = new Choice("order",
            new String[]{"in_order", "shuffle"},
            new String[]{"In order", "Shuffle"}, "in_order");

    static final Choice TRANSITION = new Choice("transition",
            new String[]{"crossfade", "slide", "cut"},
            new String[]{"Crossfade", "Slide", "Cut (instant)"}, "crossfade");

    static final Choice TRANSITION_LENGTH = new Choice("transition_length",
            new String[]{"300", "600", "1000", "1500", "2000", "3000"},
            new String[]{"0.3 s", "0.6 s", "1 s", "1.5 s", "2 s", "3 s"}, "1500");

    /** Time per picture presets for Left/Right; stored as the existing int Options.SECONDS_PER_PICTURE. */
    static final int[] SECONDS = {10, 20, 30, 60, 120, 300, 600, 1800, 3600};

    static String secondsLabel(int s) {
        if (s < 60) return s + " s";
        if (s % 3600 == 0) return (s / 3600) + " h";
        return s % 60 == 0 ? (s / 60) + " min" : (s / 60) + " min " + (s % 60) + " s";
    }

    /** The next preset after (or before) the current value, whatever odd value it had. */
    static int stepSeconds(int current, int direction) {
        if (direction > 0) {
            for (int s : SECONDS) if (s > current) return s;
            return SECONDS[0];
        }
        for (int i = SECONDS.length - 1; i >= 0; i--) if (SECONDS[i] < current) return SECONDS[i];
        return SECONDS[SECONDS.length - 1];
    }

    static final Choice FRAME_WIDTH = new Choice("frame_width",
            new String[]{"thin", "medium", "wide"},
            new String[]{"Thin", "Medium", "Wide"}, "medium");

    static final Choice MAT = new Choice("mat",
            new String[]{"none", "ivory", "charcoal"},
            new String[]{"None", "Ivory", "Charcoal"}, "none");

    static final Choice VIGNETTE = new Choice("vignette",
            new String[]{"off", "light", "medium", "strong"},
            new String[]{"Off", "Light", "Medium", "Strong"}, "off");

    static final Choice NIGHT = new Choice("night",
            new String[]{"off", "on"},
            new String[]{"Off", "On"}, "off");

    static final Choice NIGHT_FROM = new Choice("night_from", halfHours(), halfHours(), "22:00");

    static final Choice NIGHT_TO = new Choice("night_to", halfHours(), halfHours(), "07:00");

    static final Choice NIGHT_STRENGTH = new Choice("night_strength",
            new String[]{"20", "30", "40", "50", "60", "70"},
            new String[]{"20%", "30%", "40%", "50%", "60%", "70%"}, "40");

    /** "00:00" ... "23:30". */
    private static String[] halfHours() {
        String[] out = new String[48];
        for (int i = 0; i < 48; i++) out[i] = String.format(java.util.Locale.ROOT, "%02d:%02d", i / 2, (i % 2) * 30);
        return out;
    }

    /** The frame styles: "none" and every frame shipped in assets/frames (frames.json), by name. */
    static Choice frame(Context context) {
        List<String> values = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        values.add("none");
        labels.add("None");
        for (Frames.Style style : Frames.styles(context)) {
            values.add(style.id);
            labels.add(style.name);
        }
        return new Choice("frame", values.toArray(new String[0]), labels.toArray(new String[0]), "none");
    }

    /** Minutes after midnight for "HH:MM". */
    static int minutes(String hhmm) {
        try {
            return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** True when now (minutes after midnight) falls in [from, to), the window may cross midnight. */
    static boolean inWindow(int now, int from, int to) {
        if (from == to) return false;
        return from < to ? now >= from && now < to : now >= from || now < to;
    }
}
