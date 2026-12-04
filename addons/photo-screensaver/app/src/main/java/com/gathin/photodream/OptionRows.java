package com.gathin.photodream;

import android.content.SharedPreferences;

import java.util.List;

/**
 * The plain logic behind the option rows (OptionList builds them, OptionsProvider sends them to the launcher,
 * SettingsActivity draws them): which rows can be used now, and how a value is checked and saved. Every write goes
 * to the same "options" preferences the slideshow reads.
 */
final class OptionRows {
    /** The rows' keys that are not a Choices.Choice or a plain switch. */
    static final String SCALE = Options.SCALE;
    static final String SECONDS = Options.SECONDS_PER_PICTURE;
    /** Plain switches: key and default. */
    static final String[] SWITCHES = {Options.ANIMATION, Options.DATES, Options.PRINTS, Options.SKY, Options.WEATHER};

    static final String CHOICE = "choice", SWITCH = "switch", OPEN = "open";

    private OptionRows() {}

    /** One row, as the launcher gets it (OptionsProvider) and Photos' own settings screen draws it. */
    static final class Row {
        String section = "", key = "", label = "", sub, kind = CHOICE;
        /** The key of the row this one depends on; with needsIn, the values of it that count (else: it is on). */
        String needs;
        String[] needsIn;
        /** The note while needsIn isn't met; and, on a row others depend on, their note while it is off. */
        String needsWhy, why;
        String[] labels = new String[0], values = new String[0];
        int index;
        boolean on, asSwitch;
        /** An "open" row's screen and its button. */
        android.content.Intent intent;
        String button;

        /** Its current value as saved: a choice's value, a switch's "true" or "false"; null for an "open" row. */
        String value() {
            if (SWITCH.equals(kind)) return String.valueOf(on);
            if (CHOICE.equals(kind) && index >= 0 && index < values.length) return values[index];
            return null;
        }

        boolean isOn() {
            if (SWITCH.equals(kind)) return on;
            return CHOICE.equals(kind) && index > 0;
        }
    }

    static Row find(List<Row> rows, String key) {
        for (Row r : rows) if (r.key.equals(key)) return r;
        return null;
    }

    /** Whether a row can be used: what it depends on is on (or has one of its values), all the way up. */
    static boolean usable(List<Row> rows, Row r) {
        return whyOff(rows, r) == null;
    }

    /** Why a row can't be used now, the reason closest to the top first; null when it can. */
    static String whyOff(List<Row> rows, Row r) {
        if (r.needs == null) return null;
        Row src = find(rows, r.needs);
        if (src == null) return "";
        String above = whyOff(rows, src);
        if (above != null) return above;
        if (r.needsIn != null) {
            String v = src.value();
            for (String ok : r.needsIn) if (ok.equals(v)) return null;
            return r.needsWhy != null ? r.needsWhy : "";
        }
        if (src.isOn()) return null;
        return src.why != null ? src.why : "Needs " + src.label + " on";
    }

    static boolean switchDefault(String key) {
        return Options.ANIMATION.equals(key);
    }

    static boolean isSwitch(String key) {
        for (String s : SWITCHES) if (s.equals(key)) return true;
        return false;
    }

    /**
     * Time per picture's choices: the presets, plus the value in use when it isn't one (set by sync.sh's
     * seconds.txt or an older version, 5 to 3600), so the row shows what the slideshow really does.
     */
    static int[] secondsChoices(int current) {
        int[] presets = Choices.SECONDS;
        if (current < 5 || current > 3600) return presets.clone();
        for (int s : presets) if (s == current) return presets.clone();
        int[] out = new int[presets.length + 1];
        int j = 0;
        boolean placed = false;
        for (int s : presets) {
            if (!placed && current < s) {
                out[j++] = current;
                placed = true;
            }
            out[j++] = s;
        }
        if (!placed) out[j] = current;
        return out;
    }

    /**
     * Saves a value; false (nothing saved) for an unknown key or a value the row doesn't offer. {@code choices} are
     * the list rows (Choices.Choice: the frame's and the clock's included), as OptionList builds them.
     */
    static boolean set(SharedPreferences p, String key, String value, Choices.Choice... choices) {
        if (key == null || value == null) return false;
        if (SCALE.equals(key)) {
            if (!Options.validScale(value).equals(value)) return false;
            p.edit().putString(SCALE, value).apply();
            return true;
        }
        if (SECONDS.equals(key)) {
            int s;
            try {
                s = Integer.parseInt(value);
            } catch (NumberFormatException e) {
                return false;
            }
            boolean listed = false;
            for (int ok : secondsChoices(p.getInt(SECONDS, -1))) if (ok == s) listed = true;
            if (!listed) return false;
            p.edit().putInt(SECONDS, s).apply();
            return true;
        }
        if (isSwitch(key)) {
            if (!value.equals("true") && !value.equals("false")) return false;
            p.edit().putBoolean(key, Boolean.parseBoolean(value)).apply();
            return true;
        }
        for (Choices.Choice c : choices) {
            if (!c.key.equals(key)) continue;
            for (String v : c.values) {
                if (v.equals(value)) {
                    p.edit().putString(key, value).apply();
                    return true;
                }
            }
            return false;
        }
        return false;
    }
}
