package com.gathin.photodream;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Every option, in order and with its current value: the one list behind both the launcher's Screensaver options
 * (OptionsProvider sends it) and this app's own settings screen (SettingsActivity draws it), so the two always
 * offer the same options.
 */
final class OptionList {

    private OptionList() {}

    /** Show values that use the pictures: everything but Clock only. */
    private static final String[] WITH_PICTURES = {ClockOptions.OFF, ClockOptions.PICTURES, ClockOptions.BRIEFLY};
    private static final String NOT_WITH_CLOCK_ONLY = "Not used with Clock only";

    static boolean analogOk() {
        return Build.VERSION.SDK_INT >= 31;
    }

    /** The list rows' choices, for OptionRows.set's check. */
    static Choices.Choice[] choices(Context c) {
        List<Choices.Choice> all = new ArrayList<>(java.util.Arrays.asList(Choices.ORDER, Choices.TRANSITION,
                Choices.TRANSITION_LENGTH, Choices.frame(c), Choices.FRAME_WIDTH, Choices.MAT, Choices.VIGNETTE,
                Choices.NIGHT, Choices.NIGHT_FROM, Choices.NIGHT_TO, Choices.NIGHT_STRENGTH));
        all.addAll(java.util.Arrays.asList(ClockOptions.all(analogOk())));
        return all.toArray(new Choices.Choice[0]);
    }

    static List<OptionRows.Row> build(Context c) {
        SharedPreferences p = Options.preferences(c);
        Options o = Options.load(c);
        List<OptionRows.Row> rows = new ArrayList<>();

        String slideshow = c.getString(R.string.section_slideshow);
        rows.add(open(slideshow, "preview", c.getString(R.string.preview), null,
                new Intent(c, SlideshowActivity.class), c.getString(R.string.options_show)));
        // Three prints first: most picture options below are for the full-screen show only.
        OptionRows.Row printsRow = pictures(toggle(slideshow, Options.PRINTS, c.getString(R.string.option_prints), p, null));
        printsRow.why = "Needs Three prints on";   // Sky's note
        rows.add(printsRow);
        String[] scaleLabels = new String[Options.SCALES.length];
        for (int i = 0; i < scaleLabels.length; i++) scaleLabels[i] = c.getString(Options.label(Options.SCALES[i]));
        rows.add(fullScreen(choice(slideshow, OptionRows.SCALE, c.getString(R.string.row_picture_size), null, scaleLabels,
                Options.SCALES, java.util.Arrays.asList(Options.SCALES).indexOf(o.scale))));
        int[] secs = OptionRows.secondsChoices(o.secondsPerPicture);
        String[] secLabels = new String[secs.length], secValues = new String[secs.length];
        int secIndex = 0;
        for (int i = 0; i < secs.length; i++) {
            secLabels[i] = Choices.secondsLabel(secs[i]);
            secValues[i] = String.valueOf(secs[i]);
            if (secs[i] == o.secondsPerPicture) secIndex = i;
        }
        rows.add(pictures(choice(slideshow, OptionRows.SECONDS, c.getString(R.string.row_time_per_picture), null,
                secLabels, secValues, secIndex)));
        rows.add(fullScreen(choice(slideshow, Choices.ORDER, c.getString(R.string.row_order), null, p)));
        rows.add(fullScreen(choice(slideshow, Choices.TRANSITION, c.getString(R.string.row_transition), null, p)));
        rows.add(needsIn(choice(slideshow, Choices.TRANSITION_LENGTH, c.getString(R.string.row_transition_length), null, p),
                Choices.TRANSITION.key, "Not used with Cut", "crossfade", "slide"));
        // The zoom and drift needs a picture that fills the screen: Fit and Stretch show it still.
        rows.add(needsIn(toggle(slideshow, Options.ANIMATION, c.getString(R.string.option_animation), p, null),
                OptionRows.SCALE, "Not used with Picture size: Fit or Stretch", "fill", "zoom125", "zoom150"));

        String pics = c.getString(R.string.section_pictures);
        rows.add(pictures(open(pics, "pictures", c.getString(R.string.row_pictures), Options.summary(c, o.selection),
                new Intent(c, FolderBrowserActivity.class), c.getString(R.string.options_choose))));
        if (!Environment.isExternalStorageManager()) {
            rows.add(pictures(open(pics, "all_files", c.getString(R.string.row_all_files), c.getString(R.string.value_off),
                    new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + c.getPackageName())), c.getString(R.string.options_open))));
        }

        String look = c.getString(R.string.section_look);
        Choices.Choice frames = Choices.frame(c);
        rows.add(fullScreen(choice(look, frames, c.getString(R.string.row_frame), null, p)));
        rows.add(needsIn(choice(look, Choices.FRAME_WIDTH, c.getString(R.string.row_frame_width), null, p), frames.key,
                "Needs Frame: not None", java.util.Arrays.copyOfRange(frames.values, 1, frames.values.length)));
        rows.add(fullScreen(choice(look, Choices.MAT, c.getString(R.string.row_mat), null, p)));
        rows.add(fullScreen(choice(look, Choices.VIGNETTE, c.getString(R.string.row_vignette), null, p)));

        String night = c.getString(R.string.section_night);
        rows.add(asSwitch(choice(night, Choices.NIGHT, c.getString(R.string.row_night), null, p)));
        rows.add(needs(choice(night, Choices.NIGHT_FROM, c.getString(R.string.row_night_from), null, p), Choices.NIGHT.key));
        rows.add(needs(choice(night, Choices.NIGHT_TO, c.getString(R.string.row_night_to), null, p), Choices.NIGHT.key));
        rows.add(needs(choice(night, Choices.NIGHT_STRENGTH, c.getString(R.string.row_night_strength), null, p), Choices.NIGHT.key));

        // The clock: what shows, how it moves, where it stands still, then the header clock's own options.
        String clock = "Clock";
        String show = ClockOptions.SHOW.key, move = ClockOptions.MOVE.key, type = ClockOptions.TYPE.key;
        OptionRows.Row showRow = choice(clock, ClockOptions.SHOW, "Show", "Over the pictures, briefly with each, or the clock alone on black", p);
        showRow.why = "Needs Show: not Off";
        rows.add(showRow);
        rows.add(needs(choice(clock, ClockOptions.MOVE, "Movement", movementSub(ClockOptions.MOVE.get(p)), p), show));
        rows.add(needsIn(choice(clock, ClockOptions.SPEED, "Speed", "How fast it moves", p), move,
                "Only with Movement: Drift or Float", ClockOptions.DRIFT, ClockOptions.FLOAT));
        rows.add(needsIn(choice(clock, ClockOptions.HOP_EVERY, "How often", "When it moves to a new spot", p), move,
                "Only with Movement: Hop", ClockOptions.HOP));
        rows.add(needsIn(choice(clock, ClockOptions.PLACE, "Placement", "Where it sits on the screen", p), move,
                "Only with Movement: Still or Small shift", ClockOptions.STAYS));
        // With a launcher that shares its clock's look, the look can simply follow it.
        boolean home = HomeClock.available(c);
        if (home) {
            rows.add(needs(asSwitch(choice(clock, ClockOptions.SAME_HOME, "Same as Home's clock",
                    "Type, font, colours and glow from the clock on Home", p)), show));
        }
        boolean analog = analogOk();
        if (analog) {
            rows.add(look(choice(clock, ClockOptions.TYPE, "Clock type", "Digital · Analog", p), home));
            rows.add(needsIn(choice(clock, ClockOptions.ANALOG_STYLE, "Analog style",
                    "Minimal · Material · Classic · Glass · Neon · Dots", p), type, "Needs Clock type: Analog",
                    ClockOptions.ANALOG));
        }
        rows.add(needs(choice(clock, ClockOptions.SIZE, "Clock size", "Digital and analog", p), show));
        rows.add(look(asSwitch(choice(clock, ClockOptions.SECONDS, "Seconds", "Second hand, or :ss on the digital clock", p)), home));
        rows.add(digital(choice(clock, ClockOptions.FORMAT, "Clock format", "12 or 24 hours · digital clock", p), analog, home));
        rows.add(needs(asSwitch(choice(clock, ClockOptions.DATE, "Date", "Under the clock", p)), show));

        String clockLook = "Clock look";
        rows.add(digital(choice(clockLook, ClockOptions.FONT, "Clock font", "Digital clock · 12 fonts", p), analog, home));
        rows.add(digital(choice(clockLook, ClockOptions.WEIGHT, "Clock weight", "Digital clock", p), analog, home));
        rows.add(look(choice(clockLook, ClockOptions.COLOR, "Clock colour", "Digits or hands", p), home));
        rows.add(look(choice(clockLook, ClockOptions.ACCENT, "Accent colour", "Second hand and glow", p), home));
        if (analog) {
            // Glass has no tinted dial and Neon draws in the accent colour: only the other faces take it.
            rows.add(needsIn(choice(clockLook, ClockOptions.FACE, "Face colour", "Analog dial", p),
                    ClockOptions.ANALOG_STYLE.key, "Not used with Glass or Neon", "minimal", "material", "classic", "dots"));
        }
        rows.add(look(choice(clockLook, ClockOptions.BACKGROUND, "Clock background", "Behind the clock and date", p), home));
        rows.add(look(choice(clockLook, ClockOptions.GLOW, "Clock glow", "A soft halo around the clock", p), home));

        String extras = c.getString(R.string.section_extras);
        rows.add(pictures(toggle(extras, Options.DATES, c.getString(R.string.option_dates), p, null)));
        rows.add(needs(toggle(extras, Options.SKY, c.getString(R.string.option_sky), p, null), Options.PRINTS));
        if (Weather.permitted(c)) {
            rows.add(toggle(extras, Options.WEATHER, c.getString(R.string.option_weather), p,
                    p.getBoolean(Options.WEATHER, false) && !Weather.locationOn(c)
                            ? c.getString(R.string.weather_location_off) : null));
        } else {
            // Only this app can ask Android for its location: a small screen asks once, then turns the weather on.
            rows.add(open(extras, Options.WEATHER, c.getString(R.string.option_weather),
                    c.getString(R.string.options_weather_ask), new Intent(c, AskLocationActivity.class),
                    c.getString(R.string.options_allow)));
        }
        return rows;
    }

    static String movementSub(String move) {
        switch (move) {
            case ClockOptions.STILL: return "Stays exactly where you put it";
            case ClockOptions.SHIFT: return "A few pixels each minute, against burn-in";
            case ClockOptions.HOP: return "Fades out and back in somewhere else";
            case ClockOptions.FLOAT: return "Wanders slowly over the whole screen";
            default: return "Bounces off the edges, like the old DVD logo";
        }
    }

    private static OptionRows.Row base(String section, String key, String label, String sub, String kind) {
        OptionRows.Row r = new OptionRows.Row();
        r.section = section;
        r.key = key;
        r.label = label;
        r.sub = sub;
        r.kind = kind;
        return r;
    }

    private static OptionRows.Row choice(String section, String key, String label, String sub, String[] labels,
                                         String[] values, int index) {
        OptionRows.Row r = base(section, key, label, sub, OptionRows.CHOICE);
        r.labels = labels;
        r.values = values;
        r.index = Math.max(0, index);
        return r;
    }

    private static OptionRows.Row choice(String section, Choices.Choice ch, String label, String sub, SharedPreferences p) {
        return choice(section, ch.key, label, sub, ch.labels, ch.values, ch.index(p));
    }

    private static OptionRows.Row toggle(String section, String key, String label, SharedPreferences p, String sub) {
        OptionRows.Row r = base(section, key, label, sub, OptionRows.SWITCH);
        r.on = p.getBoolean(key, OptionRows.switchDefault(key));
        return r;
    }

    private static OptionRows.Row open(String section, String key, String label, String sub, Intent intent, String button) {
        OptionRows.Row r = base(section, key, label, sub, OptionRows.OPEN);
        r.intent = intent;
        r.button = button;
        return r;
    }

    /** An Off/On choice drawn as a switch. */
    private static OptionRows.Row asSwitch(OptionRows.Row r) {
        r.asSwitch = true;
        return r;
    }

    private static OptionRows.Row needs(OptionRows.Row r, String key) {
        r.needs = key;
        return r;
    }

    private static OptionRows.Row needsIn(OptionRows.Row r, String key, String why, String... values) {
        r.needs = key;
        r.needsIn = values;
        r.needsWhy = why;
        return r;
    }

    /** A row about the pictures: greyed out with Show: Clock only. */
    private static OptionRows.Row pictures(OptionRows.Row r) {
        return needsIn(r, ClockOptions.SHOW.key, NOT_WITH_CLOCK_ONLY, WITH_PICTURES);
    }

    /** A row for the full-screen show only: greyed out with Three prints (and, through it, with Clock only). */
    private static OptionRows.Row fullScreen(OptionRows.Row r) {
        return needsIn(r, Options.PRINTS, "Not used with Three prints", "false");
    }

    /** A digital clock's row: needs Clock type Digital where there is a choice, else like any look row. */
    private static OptionRows.Row digital(OptionRows.Row r, boolean analog, boolean home) {
        return analog ? needsIn(r, ClockOptions.TYPE.key, "Needs Clock type: Digital", ClockOptions.DIGITAL)
                : look(r, home);
    }

    /** A row of the clock's look: greyed out while it follows Home's clock, else it needs the clock on. */
    private static OptionRows.Row look(OptionRows.Row r, boolean home) {
        return home ? needsIn(r, ClockOptions.SAME_HOME.key, "Not used with Same as Home's clock", "off")
                : needs(r, ClockOptions.SHOW.key);
    }
}
