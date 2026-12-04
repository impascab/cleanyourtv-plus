package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Appearance & effects: every look-and-motion option in one screen, grouped into cards in two columns. Each line
 * has an iOS-style toggle and, where the effect scales, its own Subtle / Medium / Strong control; lines that depend
 * on another grey out while it is off. Theme keys are written as on-TV overrides (Appearance); the few options that
 * Launcher settings already stores as its own choices (columns, rows, dim...) are written there, so both screens
 * always agree.
 */
public final class AppearanceActivity extends Activity {

    private static final String[] STRENGTH_LABELS = {"Subtle", "Medium", "Strong"};

    private SharedPreferences choices;
    private float dp;
    private Config config;
    private JSONObject theme;
    private final List<Row> rows = new ArrayList<>();

    // ---- what a line is ----------------------------------------------------------------------------------------

    /** One line of a card. */
    private abstract class Row {
        final String label, sub;
        /** A longer explanation for the description line; null uses the label and sub. */
        String help;
        /** A subtitle worked out on each refresh; null, or a null result, keeps sub. */
        java.util.function.Supplier<String> liveSub;
        /** Hides the line while true (checked on each refresh); null keeps it shown. */
        java.util.function.BooleanSupplier hidden;
        Row parent;
        LinearLayout line;
        TextView subView;
        /** The card the line sits in; null on a page without subheadings. */
        Fold fold;
        Row(String label, String sub) { this.label = label; this.sub = sub; }
        /** Whether this line counts as on, for lines that depend on it. */
        boolean on() { return true; }
        /** Its current value for a folded card's summary: "On", "Off", a choice's name, or null for none. */
        String value() { return null; }
        abstract void build(LinearLayout controls);
        abstract void refresh();
        /** More lines this one depends on, besides parent: it is greyed out unless all are on. */
        final List<Row> also = new ArrayList<>();
        /** For a line others depend on: the note they show while it is off (null keeps their own sub). */
        String why;
        Row after(Row p) { parent = p; return this; }
        /** Also depends on r (a condition such as "motion allowed" or "a picture is shown"). */
        Row needs(Row r) { also.add(r); return this; }
    }

    /** A condition that is not a line on screen: lines that depend on it grey out with its note while it is false. */
    private final class Need extends Row {
        final java.util.function.BooleanSupplier test;
        Need(String why, java.util.function.BooleanSupplier test) { super("", ""); this.why = why; this.test = test; }
        @Override boolean on() { return test.getAsBoolean(); }
        @Override void build(LinearLayout c) { }
        @Override void refresh() { }
    }

    /** Whether a line can be used: everything it depends on (parent and the rest, and theirs) is on. */
    private static boolean usable(Row r) {
        if (r.parent != null && !(r.parent.on() && usable(r.parent))) return false;
        for (Row d : r.also) if (!(d.on() && usable(d))) return false;
        return true;
    }

    /** Why a line is greyed out: the first failing condition's note; null when there is none to show. */
    private static String whyOff(Row r) {
        // The line this one sits under comes first: it is the closest reason, and the one to change.
        if (r.parent != null && !r.parent.on() && r.parent.why != null) return r.parent.why;
        for (Row d : r.also) {
            if (!usable(d)) return whyOff(d);
            if (!d.on()) return d.why;
        }
        if (r.parent != null && !usable(r.parent)) return whyOff(r.parent);
        return r.parent != null ? r.parent.why : null;
    }

    /** A boolean theme key, with an optional strength (<key>_strength). */
    private final class Toggle extends Row {
        final String key;
        final boolean fallback, strength;
        ToggleView toggle;
        TextView[] seg;
        Toggle(String label, String sub, String key, boolean fallback, boolean strength) {
            super(label, sub);
            this.key = key;
            this.fallback = fallback;
            this.strength = strength;
        }
        @Override boolean on() { return bool(key, fallback); }
        @Override String value() { return on() ? "On" : "Off"; }
        @Override void build(LinearLayout c) {
            if (strength) {
                seg = segmented(c, STRENGTH_LABELS, i -> {
                    Appearance.put(this_(), key + "_strength", Effects.STRENGTHS[i]);
                    reload();
                });
            }
            toggle = new ToggleView(AppearanceActivity.this);
            toggle.setOnClickListener(v -> {
                Appearance.put(this_(), key, !on());
                reload();
            });
            c.addView(toggle, new LinearLayout.LayoutParams(px(48), px(30)));
        }
        @Override void refresh() {
            toggle.setOn(on());
            if (seg != null) {
                int s = Effects.strengthOf(theme == null ? null : theme.optString(key + "_strength", null),
                        Effects.strengthOf(theme == null ? null : theme.optString(Effects.STRENGTH, null), Effects.STRONG));
                select(seg, s);
                for (TextView t : seg) {
                    t.setEnabled(on());
                    t.setFocusable(on());
                }
                ((View) seg[0].getParent()).setAlpha(on() ? 1f : 0.35f);
            }
        }
    }

    /** A theme key with a short list of values, cycled with OK. */
    private class Cycle extends Row {
        final String key;
        final String[] labels;
        final Object[] values;
        final int fallback;
        boolean firstIsOff;
        TextView value;
        Cycle(String label, String sub, String key, String[] labels, Object[] values, int fallback) {
            super(label, sub);
            this.key = key;
            this.labels = labels;
            this.values = values;
            this.fallback = fallback;
        }
        Cycle offAtFirst() { firstIsOff = true; return this; }
        @Override boolean on() { return !firstIsOff || index() != 0; }
        int index() {
            Object v = theme == null ? null : theme.opt(key);
            return Choices.nearestIndex(values, v, fallback);
        }
        Chooser chooser;
        @Override String value() { return labels[Math.max(0, Math.min(labels.length - 1, index()))]; }
        @Override void build(LinearLayout c) {
            chooser = new Chooser(c, label, labels, i -> {
                Appearance.put(this_(), key, values[i]);
                reload();
            });
        }
        @Override void refresh() { chooser.show(index(), true); }
    }

    /**
     * How a row offers a short list of values: all of them at once, never by pressing OK to step through them.
     * Up to three short labels sit inline as a segmented control; longer lists open a pop-up with every choice.
     */
    private final class Chooser {
        final String title;
        final String[] labels;
        final OnPick onPick;
        TextView pill;
        TextView[] seg;
        int current;

        Chooser(LinearLayout c, String title, String[] labels, OnPick onPick) {
            this.title = title;
            this.labels = labels;
            this.onPick = onPick;
            int chars = 0;
            for (String l : labels) chars += l.length();
            if (labels.length <= 3 && chars <= 24) {
                seg = segmented(c, labels, onPick);
            } else {
                pill = pill(c);
                pill.setOnClickListener(v -> new android.app.AlertDialog.Builder(AppearanceActivity.this)
                        .setTitle(title)
                        .setSingleChoiceItems(labels, current, (d, which) -> {
                            d.dismiss();
                            onPick.pick(which);
                        })
                        .show());
            }
        }

        void show(int index, boolean enabled) {
            current = Math.max(0, Math.min(labels.length - 1, index));
            if (seg != null) {
                select(seg, current);
                for (TextView t : seg) {
                    t.setEnabled(enabled);
                    t.setFocusable(enabled);
                }
                ((View) seg[0].getParent()).setAlpha(enabled ? 1f : 0.35f);
            } else {
                pill.setText(labels[current] + "  ›");
                pill.setEnabled(enabled);
                pill.setFocusable(enabled);
                pill.setAlpha(enabled ? 1f : 0.35f);
            }
        }
    }

    /** Tile style: banners, tinted icon cards (uniform_tiles) or frosted icon cards (frosted_tiles), one choice. */
    private final class TileStyle extends Row {
        Chooser chooser;
        TileStyle() { super("Tile style", "Banners · Tinted icon cards · Frosted icon cards"); }
        final String[] names = {"Banners", "Tinted icon cards", "Frosted icon cards"};
        int index() { return bool(Effects.FROST_TILES, false) ? 2 : bool("uniform_tiles", false) ? 1 : 0; }
        @Override String value() { return names[index()]; }
        @Override void build(LinearLayout c) {
            chooser = new Chooser(c, label, names, i -> {
                Appearance.put(this_(), "uniform_tiles", i == 1);
                Appearance.put(this_(), Effects.FROST_TILES, i == 2);
                reload();
            });
        }
        @Override void refresh() { chooser.show(index(), true); }
    }

    /** Where a ToggleChoice keeps its value: a theme key (Appearance) or one of Launcher settings' own ints. */
    private interface Store {
        Object get();
        void set(Object v);
    }

    private Store themeKey(String key) {
        return new Store() {
            @Override public Object get() { return theme == null ? null : theme.opt(key); }
            @Override public void set(Object v) { Appearance.put(this_(), key, v); }
        };
    }

    private Store themeKeyOr(String key, Object unset) {
        return new Store() {
            @Override public Object get() { Object v = theme == null ? null : theme.opt(key); return v == null ? unset : v; }
            @Override public void set(Object v) { Appearance.put(this_(), key, v); }
        };
    }

    /** A theme key whose unset value is the one Config worked out (theme, then config.xml). */
    private Store configKey(String key, java.util.function.Supplier<Object> effective) {
        return new Store() {
            @Override public Object get() { Object v = theme == null ? null : theme.opt(key); return v == null ? effective.get() : v; }
            @Override public void set(Object v) { Appearance.put(this_(), key, v); }
        };
    }

    private Store prefInt(String pref, java.util.function.IntSupplier current) {
        return new Store() {
            @Override public Object get() { return current.getAsInt(); }
            @Override public void set(Object v) { choices.edit().putInt(pref, (Integer) v).apply(); bump(); }
        };
    }

    /**
     * A feature that can be off: a toggle, and beside it the choice that applies while it is on (greyed out while
     * off). values[0] is the "off" value; turning it back on restores the last choice made.
     */
    private final class ToggleChoice extends Row {
        final String memo;
        final Store store;
        String[] labels;
        Object[] values;
        final int defaultOn;
        Chooser chooser;
        ToggleView toggle;

        /**
         * A number the theme set that isn't one of the choices (a dim of 30) is listed as its own choice, with
         * this suffix, instead of showing the nearest one. Call before the line is built.
         */
        ToggleChoice keepOddValue(String suffix) {
            Object v = store.get();
            if (!(v instanceof Number) || ((Number) v).intValue() <= 0) return this;
            int odd = ((Number) v).intValue();
            int[] nums = new int[values.length - 1];
            for (int i = 1; i < values.length; i++) {
                if (!(values[i] instanceof Number)) return this;
                nums[i - 1] = ((Number) values[i]).intValue();
            }
            int[] grown = withOdd(nums, odd);
            if (grown.length == nums.length) return this;
            Object[] v2 = new Object[grown.length + 1];
            String[] l2 = new String[grown.length + 1];
            v2[0] = values[0];
            l2[0] = labels[0];
            for (int i = 0; i < grown.length; i++) {
                v2[i + 1] = grown[i];
                l2[i + 1] = grown[i] == odd ? odd + suffix : labels[java.util.Arrays.asList(values).indexOf(grown[i])];
            }
            values = v2;
            labels = l2;
            return this;
        }

        ToggleChoice(String label, String sub, String memo, Store store, String[] labels, Object[] values, int defaultOn) {
            super(label, sub);
            this.memo = "appearance_last_" + memo;
            this.store = store;
            this.labels = labels;
            this.values = values;
            this.defaultOn = defaultOn;
        }

        int index() {
            Object v = store.get();
            int i = Choices.nearestIndex(values, v, 0);
            // A number that is on (not the off value) never shows as Off, even if it is nearest to it.
            if (i == 0 && v instanceof Number && ((Number) v).doubleValue() != 0 && !String.valueOf(values[0]).equals(String.valueOf(v))) i = 1;
            return i;
        }

        @Override boolean on() { return index() != 0; }
        @Override String value() { return on() ? labels[index()] : "Off"; }

        @Override void build(LinearLayout c) {
            String[] onLabels = java.util.Arrays.copyOfRange(labels, 1, labels.length);
            chooser = new Chooser(c, label, onLabels, i -> {
                store.set(values[i + 1]);
                reload();
            });
            toggle = new ToggleView(AppearanceActivity.this);
            toggle.setOnClickListener(v -> {
                if (on()) {
                    choices.edit().putInt(memo, index()).apply();
                    store.set(values[0]);
                } else {
                    int last = choices.getInt(memo, defaultOn);
                    store.set(values[Math.max(1, Math.min(values.length - 1, last))]);
                }
                reload();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(48), px(30));
            lp.setMarginStart(px(10));
            c.addView(toggle, lp);
        }

        @Override void refresh() {
            boolean on = on();
            toggle.setOn(on);
            int shown = on ? index() : Math.max(1, Math.min(values.length - 1, choices.getInt(memo, defaultOn)));
            chooser.show(shown - 1, on);
        }
    }

    /** A theme key picked from a list in a dialog (glow shape, glow animation). */
    private final class ListPick extends Row {
        final String key;
        final String[] labels, values;
        TextView value;
        ListPick(String label, String sub, String key, String[] labels, String[] values) {
            super(label, sub);
            this.key = key;
            this.labels = labels;
            this.values = values;
        }
        int index() { return Effects.indexIn(values, theme == null ? null : theme.optString(key, null), 0); }
        @Override String value() { return labels[index()]; }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> new android.app.AlertDialog.Builder(AppearanceActivity.this)
                    .setTitle(label)
                    .setSingleChoiceItems(labels, index(), (d, which) -> {
                        Appearance.put(this_(), key, values[which]);
                        d.dismiss();
                        reload();
                    })
                    .show());
        }
        @Override void refresh() { value.setText(labels[index()] + "  ›"); }
    }

    /**
     * dock_style, top_bar_style or tile_style (DockStyle), picked from a list. The default (today's dock, "Match
     * dock") is stored as well ("band", "match"), so it also beats a theme's own style.
     */
    private final class StylePick extends Row {
        final String key;
        final String[] labels;
        final boolean dock;
        TextView value;
        StylePick(String label, String sub, String key, boolean dock) {
            super(label, sub);
            this.key = key;
            this.dock = dock;
            this.labels = dock ? DockStyle.DOCK_NAMES : DockStyle.PART_NAMES;
        }
        int index() {
            String v = theme == null || !theme.has(key) ? null : theme.optString(key, null);
            return dock ? DockStyle.dockIndex(v) : DockStyle.partRow(DockStyle.partIndex(v));
        }
        @Override boolean on() { return index() != 0; }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> new android.app.AlertDialog.Builder(AppearanceActivity.this)
                    .setTitle(label)
                    .setSingleChoiceItems(labels, index(), (d, which) -> {
                        Appearance.put(this_(), key, dock ? DockStyle.dockValue(which) : DockStyle.partValue(which));
                        d.dismiss();
                        reload();
                    })
                    .show());
        }
        @Override String value() { return labels[Math.max(0, Math.min(labels.length - 1, index()))]; }
        @Override void refresh() { value.setText(value() + "  ›"); }
    }

    /** glow_color, chosen in the colour picker. */
    private final class Colour extends Row {
        TextView value;
        Colour() { super("Glow colour", "Swatches, or any colour, grey or white"); }
        String current() { return theme == null ? "" : theme.optString(Effects.GLOW_COLOR, ""); }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> ColourPicker.show(AppearanceActivity.this, current(), picked -> {
                Appearance.put(this_(), Effects.GLOW_COLOR, picked);
                reload();
            }));
        }
        String shown() {
            String cur = current();
            // the glow falls back to a focus_color colour ("white" there is plain glass: the glow keeps the app's)
            if (cur.isEmpty() && theme != null && Festival.parseColor(theme.optString("focus_color", "")) != 0) cur = theme.optString("focus_color");
            return cur;
        }
        @Override String value() { String cur = shown(); return ColourPicker.label(cur.isEmpty() ? "app" : cur); }
        @Override void refresh() {
            String cur = shown();
            value.setText("●  " + ColourPicker.label(cur.isEmpty() ? "app" : cur) + "  ›");
            int dot = Festival.parseColor(cur);
            value.setTextColor(dot != 0 ? dot : 0xFFFFFFFF);
        }
    }

    /** A #RRGGBB theme key chosen in the colour picker; empty means the default named in fallback. */
    private final class ColourKey extends Row {
        final String key;
        /** The default's name, worked out each time (it can depend on other lines). */
        final java.util.function.Supplier<String> fallback;
        TextView value;
        ColourKey(String label, String sub, String key, String fallback) { this(label, sub, key, () -> fallback); }
        ColourKey(String label, String sub, String key, java.util.function.Supplier<String> fallback) {
            super(label, sub);
            this.key = key;
            this.fallback = fallback;
        }
        String current() { return theme == null ? "" : theme.optString(key, ""); }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> ColourPicker.show(AppearanceActivity.this, label, current(), picked -> {
                // App colour means "the default" here, stored as "" so it also beats a theme's own colour; white and
                // colours are stored as #RRGGBB.
                Appearance.put(this_(), key, "app".equals(picked) ? "" : "white".equals(picked) ? "#FFFFFF" : picked);
                reload();
            }));
        }
        @Override String value() { String cur = current(); return cur.isEmpty() ? fallback.get() : ColourPicker.label(cur); }
        @Override void refresh() {
            String cur = current();
            int col = Festival.parseColor(cur);
            value.setText("●  " + value() + "  ›");
            value.setTextColor(col != 0 ? col : 0xFFFFFFFF);
        }
    }

    /** The colour of the edge around the focused tile: each app's own colour (app_glow), white, or one fixed colour
     *  (focus_color). Both keys are written so exactly one of the three is in effect. */
    private final class FocusRing extends Row {
        TextView value;
        FocusRing() {
            super("Focus ring colour", "The edge around the focused tile");
            help = "Focus ring colour: App colour takes each app's own colour (an orange logo gives an orange ring). "
                    + "White is plain glass. Any other colour is used on every tile.";
        }
        String current() {
            String c = theme == null ? "" : theme.optString("focus_color", "");
            if (!c.isEmpty()) return c;
            return bool("app_glow", false) ? "app" : "white";
        }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> ColourPicker.show(AppearanceActivity.this, "Focus ring colour", current(), picked -> {
                boolean app = "app".equals(picked), white = "white".equals(picked);
                Appearance.put(this_(), "app_glow", app);
                // "" and "white" also beat a theme's own; "white" (plain glass) also whitens tile_style rings
                Appearance.put(this_(), "focus_color", app ? "" : white ? "white" : picked);
                reload();
            }));
        }
        @Override String value() { return ColourPicker.label(current()); }
        @Override void refresh() {
            String cur = current();
            value.setText("●  " + ColourPicker.label(cur) + "  ›");
            int col = "white".equals(cur) ? 0xFFFFFFFF : Festival.parseColor(cur);
            value.setTextColor(col != 0 ? col : 0xFFFFFFFF);
        }
    }

    /** Only a Subtle / Medium / Strong control, for a setting whose on/off lives elsewhere. */
    private final class StrengthOnly extends Row {
        final String key;
        TextView[] seg;
        StrengthOnly(String label, String sub, String key) { super(label, sub); this.key = key; }
        @Override void build(LinearLayout c) {
            seg = segmented(c, STRENGTH_LABELS, i -> {
                Appearance.put(this_(), key, Effects.STRENGTHS[i]);
                reload();
            });
        }
        int index() {
            return Effects.strengthOf(theme == null ? null : theme.optString(key, null),
                    Effects.strengthOf(theme == null ? null : theme.optString(Effects.STRENGTH, null), Effects.STRONG));
        }
        @Override String value() { return STRENGTH_LABELS[Math.max(0, Math.min(STRENGTH_LABELS.length - 1, index()))]; }
        @Override void refresh() { select(seg, index()); }
    }

    /** An int that Launcher settings keeps as its own choice (columns, rows, dock opacity, dim...). */
    private final class PrefCycle extends Row {
        final String pref;
        String[] labels;
        int[] values;
        final java.util.function.IntSupplier current;
        TextView value;
        PrefCycle(String label, String sub, String pref, String[] labels, int[] values, java.util.function.IntSupplier current) {
            super(label, sub);
            this.pref = pref;
            this.labels = labels;
            this.values = values;
            this.current = current;
        }
        int index() {
            return Choices.nearestIndex(values, current.getAsInt(), 0);
        }
        /** The value in use, when it isn't one of the choices (a dock opacity of 80), listed as its own. */
        PrefCycle keepOddValue(String suffix) {
            int odd = current.getAsInt();
            int[] grown = withOdd(values, odd);
            if (grown.length == values.length) return this;
            String[] l2 = new String[grown.length];
            for (int i = 0; i < grown.length; i++) {
                int j = -1;
                for (int k = 0; k < values.length; k++) if (values[k] == grown[i]) j = k;
                l2[i] = j >= 0 ? labels[j] : grown[i] + suffix;
            }
            values = grown;
            labels = l2;
            return this;
        }
        @Override String value() { return labels[Math.max(0, Math.min(labels.length - 1, index()))]; }
        Chooser chooser;
        @Override void build(LinearLayout c) {
            chooser = new Chooser(c, label, labels, i -> {
                choices.edit().putInt(pref, values[i]).apply();
                bump();
                reload();
            });
        }
        @Override void refresh() { chooser.show(index(), true); }
    }

    /** Sets a line's live note (shown under its name while it is usable) and returns the line. */
    private static <R extends Row> R live(R r, java.util.function.Supplier<String> note) {
        r.liveSub = note;
        return r;
    }

    /** Sorted choices plus odd (when above 0 and not one of them already); the same array otherwise. */
    static int[] withOdd(int[] sorted, int odd) {
        if (odd <= 0) return sorted;
        for (int v : sorted) if (v == odd) return sorted;
        int[] out = new int[sorted.length + 1];
        int j = 0;
        boolean placed = false;
        for (int v : sorted) {
            if (!placed && odd < v) {
                out[j++] = odd;
                placed = true;
            }
            out[j++] = v;
        }
        if (!placed) out[j] = odd;
        return out;
    }

    /** A boolean that Launcher settings keeps as its own choice (animations, advanced effects). */
    private final class PrefToggle extends Row {
        final String pref;
        final java.util.function.BooleanSupplier current;
        ToggleView toggle;
        PrefToggle(String label, String sub, String pref, java.util.function.BooleanSupplier current) {
            super(label, sub);
            this.pref = pref;
            this.current = current;
        }
        @Override boolean on() { return current.getAsBoolean(); }
        @Override String value() { return on() ? "On" : "Off"; }
        @Override void build(LinearLayout c) {
            toggle = new ToggleView(AppearanceActivity.this);
            toggle.setOnClickListener(v -> {
                choices.edit().putBoolean(pref, !on()).apply();
                bump();
                reload();
            });
            c.addView(toggle, new LinearLayout.LayoutParams(px(48), px(30)));
        }
        @Override void refresh() { toggle.setOn(on()); }
    }

    /** Slideshow: the wallpaper rotation as a switch (0 or the last interval) plus its own interval line. */
    private final class Slideshow extends Row {
        ToggleView toggle;
        Slideshow() { super("Slideshow", "Rotate the photos"); }
        @Override boolean on() { return config.wallpaperRotationMinutes > 0; }
        @Override String value() { return on() ? "On" : "Off"; }
        @Override void build(LinearLayout c) {
            toggle = new ToggleView(AppearanceActivity.this);
            toggle.setOnClickListener(v -> {
                int last = choices.getInt("appearance_last_rotation", 15);
                if (on()) choices.edit().putInt("appearance_last_rotation", config.wallpaperRotationMinutes)
                        .putInt(Config.WALLPAPER_ROTATION_CHOICE_KEY, 0).apply();
                else choices.edit().putInt(Config.WALLPAPER_ROTATION_CHOICE_KEY, last).apply();
                bump();
                reload();
            });
            c.addView(toggle, new LinearLayout.LayoutParams(px(48), px(30)));
        }
        @Override void refresh() { toggle.setOn(on()); }
    }

    // ---- tagging photos by time of day ---------------------------------------------------------------------

    private static final String[] MOOD_LABELS = {"Any", "Morning", "Afternoon", "Night"};
    private static final String[] MOOD_KEYS = {null, WallpaperMood.MORNING, WallpaperMood.EVENING, WallpaperMood.NIGHT};

    private boolean showingMine() {
        return WallpaperRotation.CHOICE_MINE.equals(choices.getString(Config.WALLPAPER_CHOICE_KEY, null));
    }

    /**
     * The pictures the tags are for: your pictures, or the theme's wallpapers/ collection. Never the theme folder
     * itself: with only wallpaper.jpg that held every image there (screenshot, previews).
     */
    private List<java.io.File> taggable() {
        if (showingMine()) return WallpaperRotation.images(Config.myWallpapers(this));
        java.io.File dir = ThemePacks.activeDir(this);
        return dir == null ? new ArrayList<>() : WallpaperRotation.images(new java.io.File(dir, "wallpapers"));
    }

    /** The current tags: picture name to mood (morning, evening or night). */
    private java.util.Map<String, String> currentTags() {
        JSONObject o = null;
        if (showingMine()) {
            try { o = new JSONObject(choices.getString(Config.MY_MOODS_KEY, "{}")); } catch (org.json.JSONException ignored) { }
        } else if (theme != null) {
            o = theme.optJSONObject("wallpaper_moods");
        }
        java.util.Map<String, String> tags = new java.util.HashMap<>();
        if (o == null) return tags;
        for (String mood : WallpaperMood.ALL) {
            org.json.JSONArray names = o.optJSONArray(mood);
            if (names != null) for (int i = 0; i < names.length(); i++) tags.put(names.optString(i), mood);
        }
        return tags;
    }

    private void saveTags(java.util.Map<String, String> tags) {
        JSONObject o = new JSONObject();
        try {
            for (String mood : WallpaperMood.ALL) {
                org.json.JSONArray names = new org.json.JSONArray();
                for (java.util.Map.Entry<String, String> e : tags.entrySet()) if (mood.equals(e.getValue())) names.put(e.getKey());
                if (names.length() > 0) o.put(mood, names);
            }
        } catch (org.json.JSONException ignored) {
            return;
        }
        if (showingMine()) {
            choices.edit().putString(Config.MY_MOODS_KEY, o.toString()).apply();
            bump();
        } else {
            Appearance.put(this_(), "wallpaper_moods", o);
        }
    }

    private static final java.util.concurrent.ExecutorService THUMBS = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** Every picture with its thumbnail, its name and Any · Morning · Afternoon · Night; saved on each pick. */
    private void showTagPhotos() {
        List<java.io.File> pictures = taggable();
        if (pictures.isEmpty()) {
            android.widget.Toast.makeText(this, "No photos to tag: choose a picture collection first",
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        java.util.Map<String, String> tags = currentTags();
        java.util.Map<String, String> names = WallpaperCaptions.forPictures(pictures, WallpaperCaptions.TEXT_NAME);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(20), px(8), px(20), px(8));
        TextView note = text("Morning: sunrise to noon · Afternoon: noon to dusk · Night: the rest. "
                + "A time of day with no photo uses all of them.", 15, 0xFFB4BCC9, false);
        note.setPadding(0, 0, 0, px(10));
        list.addView(note);
        for (java.io.File f : pictures) {
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, px(6), 0, px(6));
            android.widget.ImageView thumb = new android.widget.ImageView(this);
            thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(round(0xFF22262E, 6, 0, 0));
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(px(112), px(63));
            tlp.setMarginEnd(px(14));
            line.addView(thumb, tlp);
            String name = names.get(f.getName());
            line.addView(text(name != null ? name : f.getName(), 15, 0xFFEEF1F6, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView[][] seg = new TextView[1][];
            seg[0] = segmented(line, MOOD_LABELS, i -> {
                if (MOOD_KEYS[i] == null) tags.remove(f.getName());
                else tags.put(f.getName(), MOOD_KEYS[i]);
                select(seg[0], i);
                saveTags(tags);
            });
            int at = 0;
            for (int i = 1; i < MOOD_KEYS.length; i++) if (MOOD_KEYS[i].equals(tags.get(f.getName()))) at = i;
            select(seg[0], at);
            list.addView(line);
            int size = px(112);
            THUMBS.execute(() -> {
                android.graphics.Bitmap b = thumbnail(f, size);
                if (b != null) thumb.post(() -> thumb.setImageBitmap(b));
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(this)
                .setTitle("Tag photos by time of day")
                .setView(scroll)
                .setPositiveButton("Done", null)
                .setOnDismissListener(x -> reload())
                .show();
        if (d.getWindow() != null) d.getWindow().setLayout(px(820), ViewGroup.LayoutParams.WRAP_CONTENT);
        // Start on the first photo's choice, not on Done.
        View first = firstFocusableEnabled(list);
        if (first != null) first.requestFocus();
    }

    /** A small copy of the picture, about {@code width} px wide; null when it can't be read. */
    private static android.graphics.Bitmap thumbnail(java.io.File f, int width) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= width) sample *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
            return android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }


    // ---- the screen ----------------------------------------------------------------------------------------------

    private Context this_() { return this; }

    // ---- layout B: sections in a sidebar, the section's options in a list with a description under it ----------

    private final List<Page> pages = new ArrayList<>();
    private final List<TextView> sideItems = new ArrayList<>();
    private final List<String> sectionNames = new ArrayList<>();
    private LinearLayout sidebar, sideList, holder;
    private ScrollView listScroll;
    private TextView sectionTitle, desc;
    private int current;
    /** The sub-page on screen, or null while a section's own page is shown. */
    private Page sub;
    /** The line that last had the focus in the list (a card's header as SettingsNav.HEADER + its title); null in
     *  the sidebar. Kept with the section, sub-page and open card when the screen is left (SettingsNav.Place). */
    private String placeRow;

    /** One page of lines: a section of the sidebar, or a sub-page opened from one of its lines. */
    private final class Page {
        final Opener from;
        final LinearLayout list;
        final List<Row> rows = new ArrayList<>();
        final List<Fold> folds = new ArrayList<>();
        /** The card that is open (folds), -1 for none: the first one to start with. */
        int open = 0;
        Page(Opener from) {
            this.from = from;
            list = new LinearLayout(AppearanceActivity.this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(0, 0, 0, px(12));
        }
        List<String> foldTitles() {
            List<String> t = new ArrayList<>();
            for (Fold f : folds) t.add(f.title);
            return t;
        }
    }

    /** A subheading and its card. Folded, only the subheading's line shows, with a summary of the card's values. */
    private static final class Fold {
        final String title;
        LinearLayout header, card;
        TextView arrow, summary;
        final List<Row> rows = new ArrayList<>();
        Fold(String title) { this.title = title; }
    }

    /** A line that opens a small page with the fine-tuning of the lines above it; Back comes back to this line. */
    private final class Opener extends Row {
        final Object[] items;
        Page page;
        /** The sub-page's title after the section's name; null uses the label. */
        String title;
        Opener(String label, String sub, Object... items) { super(label, sub); this.items = items; }
        @Override void build(LinearLayout c) {
            TextView b = pill(c);
            b.setText("Open  ›");
            b.setOnClickListener(v -> openSub(this));
        }
        @Override void refresh() { }
        /** The first of its lines that can be used; null when none can. */
        Row firstUsable() {
            for (Row r : page.rows) if (usable(r)) return r;
            return null;
        }
    }

    /** A line that opens something: a dialog or a screen. */
    private final class Action extends Row {
        final String button;
        final Runnable run;
        Action(String label, String sub, String button, Runnable run) { super(label, sub); this.button = button; this.run = run; }
        @Override void build(LinearLayout c) {
            TextView b = pill(c);
            b.setText(button + "  ›");
            b.setOnClickListener(v -> run.run());
        }
        @Override void refresh() {}
    }

    /** A string Launcher settings keeps as its own choice (the clock format). */
    private final class PrefStringCycle extends Row {
        final String pref;
        final String[] labels, values;
        final java.util.function.Supplier<String> current;
        TextView value;
        PrefStringCycle(String label, String sub, String pref, String[] labels, String[] values, java.util.function.Supplier<String> current) {
            super(label, sub);
            this.pref = pref; this.labels = labels; this.values = values; this.current = current;
        }
        int index() { for (int i = 0; i < values.length; i++) if (values[i].equals(current.get())) return i; return 0; }
        @Override String value() { return labels[index()]; }
        Chooser chooser;
        @Override void build(LinearLayout c) {
            chooser = new Chooser(c, label, labels, i -> {
                choices.edit().putString(pref, values[i]).apply();
                bump();
                reload();
            });
        }
        @Override void refresh() { chooser.show(index(), true); }
    }

    /** The TV's own screensaver (TvScreensaver): one of those installed, or Off. A TV setting, not a theme key. */
    private final class TvDreamPick extends Row {
        List<TvScreensaver.Dream> dreams = new ArrayList<>();
        String[] labels = {"Off"};
        Chooser chooser;
        TvDreamPick() { super("Screensaver", "What the TV shows when it sits idle"); }
        int index() {
            if (!TvScreensaver.enabled(AppearanceActivity.this)) return dreams.size();
            android.content.ComponentName now = TvScreensaver.current(AppearanceActivity.this);
            for (int i = 0; i < dreams.size(); i++) if (dreams.get(i).component.equals(now)) return i;
            return 0;   // a screensaver this list doesn't know: show the first
        }
        /** The label of the screensaver in use; null with Off. */
        String currentLabel() {
            int i = index();
            return i < dreams.size() ? dreams.get(i).label : null;
        }
        @Override boolean on() { return TvScreensaver.enabled(AppearanceActivity.this); }
        @Override String value() { return labels[index()]; }
        @Override void build(LinearLayout c) {
            dreams = TvScreensaver.installed(AppearanceActivity.this);
            // This launcher's own clock screensaver is left out: the screensaver's clock is one of its options now.
            // Still listed while it is the one in use, so the line tells the truth.
            android.content.ComponentName inUse = TvScreensaver.current(AppearanceActivity.this);
            dreams.removeIf(d -> d.component.getPackageName().equals(getPackageName()) && !d.component.equals(inUse));
            labels = new String[dreams.size() + 1];
            for (int i = 0; i < dreams.size(); i++) labels[i] = dreams.get(i).label;
            labels[dreams.size()] = "Off";
            chooser = new Chooser(c, label, labels, i -> {
                Context ctx = AppearanceActivity.this;
                boolean saved;
                if (i >= dreams.size()) {
                    int m = TvScreensaver.minutes(ctx);
                    if (m > 0) choices.edit().putInt(TvScreensaver.MINUTES_BEFORE_OFF, m).apply();
                    saved = TvScreensaver.off(ctx);
                } else {
                    saved = TvScreensaver.choose(ctx, dreams.get(i).component,
                            choices.getInt(TvScreensaver.MINUTES_BEFORE_OFF, TvScreensaver.DEFAULT_MINUTES));
                }
                if (!saved) notSaved();
                reload();
                fetchLook();
            });
        }
        @Override void refresh() { chooser.show(index(), true); }
    }

    /** When the TV's screensaver starts: screen_off_timeout, in minutes (TvScreensaver). */
    private final class TvMinutes extends Row {
        /** The presets, plus the TV's own minutes when they are none of them (10 set by sync.sh stays 10). */
        final int[] minutes;
        final String[] labels;
        Chooser chooser;
        TvMinutes() {
            super("Starts after", "Minutes without a key press, in any app");
            // While the screensaver is Off (never), the minutes it comes back with (TvDreamPick) are listed.
            int now = TvScreensaver.minutes(AppearanceActivity.this);
            minutes = TvScreensaver.choices(now > 0 ? now
                    : choices.getInt(TvScreensaver.MINUTES_BEFORE_OFF, TvScreensaver.DEFAULT_MINUTES));
            labels = new String[minutes.length];
            for (int i = 0; i < labels.length; i++) labels[i] = minutes[i] + " min";
        }
        int index() {
            int now = TvScreensaver.minutes(AppearanceActivity.this);
            for (int i = 0; i < minutes.length; i++) if (minutes[i] == now) return i;
            int i = TvScreensaver.nearestIndex(TvScreensaver.toMs(now));
            if (i < 0) i = java.util.Arrays.binarySearch(TvScreensaver.MINUTES, TvScreensaver.DEFAULT_MINUTES);
            for (int j = 0; j < minutes.length; j++) if (minutes[j] == TvScreensaver.MINUTES[i]) return j;
            return 0;
        }
        @Override String value() { return labels[index()]; }
        @Override void build(LinearLayout c) {
            chooser = new Chooser(c, label, labels, i -> {
                if (!TvScreensaver.setMinutes(AppearanceActivity.this, minutes[i])) notSaved();
                reload();
            });
        }
        @Override void refresh() { chooser.show(index(), true); }
    }

    private void openComponent(android.content.ComponentName c) {
        try {
            startActivity(new android.content.Intent().setComponent(c).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            android.widget.Toast.makeText(this, R.string.not_available, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    // ---- the chosen screensaver's own options (ScreensaverLook) ---------------------------------------------------

    private TvDreamPick tvDream;
    private Opener lookOpener;
    private Action lookFallback;
    /** What the chosen screensaver answered; null when it offers no options of its own. */
    private ScreensaverLook.Answer lookAnswer;
    private String lookPkg;
    /** Its standard settings screen, for one that doesn't offer its options. */
    private android.content.ComponentName lookSettings;
    private final java.util.concurrent.ExecutorService lookReader = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int lookAsk;

    /** Asks the chosen screensaver for its options off the main thread (its app may have to start first). */
    private void fetchLook() {
        if (tvDream == null) return;
        android.content.ComponentName dream = TvScreensaver.enabled(this) ? TvScreensaver.current(this) : null;
        int ask = ++lookAsk;
        lookReader.execute(() -> {
            String pkg = dream == null ? null : dream.getPackageName();
            ScreensaverLook.Answer answer = pkg == null ? null : ScreensaverLook.rows(this, pkg);
            android.content.ComponentName settings = answer == null ? TvScreensaver.settingsActivity(this, dream) : null;
            runOnUiThread(() -> {
                if (ask != lookAsk || isFinishing() || isDestroyed()) return;
                applyLook(pkg, answer, settings);
            });
        });
    }

    /** Rebuilds the options sub-page from an answer, keeping the focus on the same option when it was open. */
    private void applyLook(String pkg, ScreensaverLook.Answer answer, android.content.ComponentName settings) {
        String focusedKey = null;
        View f = getCurrentFocus();
        if (f != null && sub == lookOpener.page) {
            for (Row r : lookOpener.page.rows) {
                if (r instanceof LookRow && isInside(f, r.line)) focusedKey = ((LookRow) r).item.key;
            }
        }
        lookPkg = pkg;
        lookAnswer = answer;
        lookSettings = settings;
        lookOpener.title = answer != null && !answer.title.isEmpty() ? answer.title : null;
        refill(lookOpener.page, lookItems(answer));
        reload();
        if (sub == lookOpener.page) {
            if (answer == null) {
                closeSub();
                return;
            }
            sectionTitle.setText(sectionNames.get(current) + "  ›  " + (lookOpener.title != null ? lookOpener.title : lookOpener.label));
            View target = null;
            for (Row r : lookOpener.page.rows) {
                if (r instanceof LookRow && ((LookRow) r).item.key.equals(focusedKey)) target = firstFocusableEnabled(r.line);
            }
            if (target == null) target = firstFocusableEnabled(lookOpener.page.list);
            if (target != null) target.requestFocus();
        }
    }

    /** The sub-page's cards and lines: a card per section, in the screensaver's order. */
    private Object[] lookItems(ScreensaverLook.Answer answer) {
        List<Object> out = new ArrayList<>();
        if (answer == null) return out.toArray();
        java.util.Map<String, LookRow> byKey = new java.util.HashMap<>();
        String section = null;
        for (ScreensaverLook.Item it : answer.items) {
            if (!it.section.equals(section)) {
                section = it.section;
                if (!section.isEmpty()) out.add(section);
            }
            LookRow r = new LookRow(it, answer.items);
            byKey.put(it.key, r);
            out.add(r);
        }
        // First the plain "needs" (that row on), so a row that needs one of another row's values can take over that
        // row's own conditions: Placement needs Movement Still or Small shift, and Movement itself needs the clock on.
        for (Object o : out) {
            if (!(o instanceof LookRow)) continue;
            LookRow r = (LookRow) o;
            LookRow need = r.item.needs == null ? null : byKey.get(r.item.needs);
            if (need != null && r.item.needsIn == null) {
                r.after(need);
                need.why = need.item.why != null ? need.item.why : "Needs " + need.label + " on";
            }
        }
        // Then the "needs_in" rows, each after the row it needs, whatever the list order: Frame width needs Frame,
        // which needs Three prints off, which needs Show not Clock only.
        java.util.Set<LookRow> wired = new java.util.HashSet<>();
        for (Object o : out) if (o instanceof LookRow) wireNeedsIn((LookRow) o, byKey, wired);
        return out.toArray();
    }

    private void wireNeedsIn(LookRow r, java.util.Map<String, LookRow> byKey, java.util.Set<LookRow> wired) {
        if (!wired.add(r)) return;
        LookRow need = r.item.needs == null ? null : byKey.get(r.item.needs);
        if (need == null || r.item.needsIn == null) return;
        wireNeedsIn(need, byKey, wired);
        if (need.parent != null) r.after(need.parent);
        r.also.addAll(need.also);
        ScreensaverLook.Item it = r.item;
        r.needs(new Need(it.needsWhy != null ? it.needsWhy : "Needs " + need.label,
                () -> ScreensaverLook.needsMet(need.all, it)));
    }

    /** Empties a page and fills it again (a sub-page whose lines come from outside, like ScreensaverLook's). */
    private void refill(Page page, Object... items) {
        // The card that was open stays open (a rebuild after the folder picker must not fold it away).
        String open = page.open >= 0 && page.open < page.folds.size() ? page.folds.get(page.open).title : null;
        rows.removeAll(page.rows);
        page.rows.clear();
        page.folds.clear();
        page.list.removeAllViews();
        page.open = 0;
        fill(page, items);
        if (open != null) {
            page.open = SettingsNav.indexOf(page.foldTitles(), open, 0);
            applyFolds(page);
        }
    }

    /** One of the screensaver's options: a list (pill or segments), a switch, or a button that opens its screen. */
    private final class LookRow extends Row {
        final ScreensaverLook.Item item;
        final List<ScreensaverLook.Item> all;
        Chooser chooser;
        ToggleView toggle;
        LookRow(ScreensaverLook.Item item, List<ScreensaverLook.Item> all) {
            super(item.label, item.sub == null ? "" : item.sub);
            this.item = item;
            this.all = all;
        }
        boolean isSwitch() { return ScreensaverLook.SWITCH.equals(item.kind) || item.asSwitch; }
        @Override boolean on() { return item.isOn(); }
        @Override String value() { return item.value(); }
        @Override void build(LinearLayout c) {
            if (ScreensaverLook.OPEN.equals(item.kind)) {
                TextView b = pill(c);
                b.setText(item.button + "  ›");
                b.setOnClickListener(v -> {
                    android.content.Intent i = ScreensaverLook.intent(lookPkg, item);
                    if (i == null) {
                        android.widget.Toast.makeText(AppearanceActivity.this, R.string.not_available, android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        startActivity(i);
                    } catch (android.content.ActivityNotFoundException | SecurityException e) {
                        android.widget.Toast.makeText(AppearanceActivity.this, R.string.not_available, android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            } else if (isSwitch()) {
                toggle = new ToggleView(AppearanceActivity.this);
                toggle.setOnClickListener(v -> {
                    boolean now = !item.isOn();
                    String value = item.asSwitch ? item.values[now ? 1 : 0] : String.valueOf(now);
                    save(value, () -> {
                        if (item.asSwitch) item.index = now ? 1 : 0;
                        else item.on = now;
                    });
                });
                c.addView(toggle, new LinearLayout.LayoutParams(px(48), px(30)));
            } else {
                chooser = new Chooser(c, label, item.labels, i -> save(item.values[i], () -> item.index = i));
            }
        }
        /** Sends the value to the screensaver; the line changes once it said yes. */
        private void save(String value, Runnable applied) {
            String pkg = lookPkg;
            lookReader.execute(() -> {
                boolean ok = pkg != null && ScreensaverLook.set(AppearanceActivity.this, pkg, item.key, value);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (ok) applied.run();
                    else notSaved();
                    reload();
                    // Ask again: a note can follow a value (Movement says what it does), and the screensaver has the
                    // last word on what it saved. applyLook keeps the focus on this option.
                    if (ok) fetchLook();
                });
            });
        }
        @Override void refresh() {
            if (toggle != null) toggle.setOn(item.isOn());
            if (chooser != null) chooser.show(item.index, true);
        }
    }

    private void notSaved() {
        android.widget.Toast.makeText(this, "Not saved: the TV refused the change", android.widget.Toast.LENGTH_LONG).show();
    }

    /** clock_font or date_font: a list of the fonts, each name written in its own font. */
    private final class FontPick extends Row {
        final String key, sample;
        TextView value;
        FontPick(String label, String sub, String key, String sample) { super(label, sub); this.key = key; this.sample = sample; }
        int index() { return HeaderStyle.indexOf(HeaderStyle.FONTS, theme == null ? null : theme.optString(key, null), -1); }
        @Override String value() { int i = index(); return i < 0 ? "Default" : HeaderStyle.FONT_NAMES[i]; }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> {
                String[] names = new String[HeaderStyle.FONTS.length + 1];
                names[0] = "Launcher default";
                for (int i = 0; i < HeaderStyle.FONTS.length; i++) names[i + 1] = HeaderStyle.FONT_NAMES[i] + "   " + sample;
                android.widget.ArrayAdapter<String> fonts = new android.widget.ArrayAdapter<String>(AppearanceActivity.this,
                        android.R.layout.simple_list_item_single_choice, names) {
                    @Override public View getView(int pos, View convert, ViewGroup parent) {
                        TextView t = (TextView) super.getView(pos, convert, parent);
                        android.graphics.Typeface f = pos == 0 ? null : HeaderStyle.typeface(AppearanceActivity.this, pos - 1, 400);
                        t.setTypeface(f != null ? f : android.graphics.Typeface.DEFAULT);
                        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
                        return t;
                    }
                };
                new android.app.AlertDialog.Builder(AppearanceActivity.this).setTitle(label)
                        .setSingleChoiceItems(fonts, index() + 1, (d, which) -> {
                            // "default" (no font of FONTS: the launcher's own) is stored too, to beat a theme's font
                            Appearance.put(this_(), key, which == 0 ? "default" : HeaderStyle.FONTS[which - 1]);
                            d.dismiss();
                            reload();
                        }).show();
            });
        }
        @Override void refresh() {
            int i = index();
            value.setText((i < 0 ? "Default" : HeaderStyle.FONT_NAMES[i]) + "  ›");
            android.graphics.Typeface f = i < 0 ? null : HeaderStyle.typeface(AppearanceActivity.this, i, 400);
            value.setTypeface(f != null ? f : android.graphics.Typeface.DEFAULT);
        }
    }

    /** A text a theme key holds (the custom greetings), typed on the TV's keyboard. */
    private final class TextEdit extends Row {
        final String key, hint;
        TextView value;
        TextEdit(String label, String hint, String key) { super(label, ""); this.key = key; this.hint = hint; }
        String current() { return theme == null ? "" : theme.optString(key, ""); }
        @Override void build(LinearLayout c) {
            value = pill(c);
            value.setOnClickListener(v -> {
                android.widget.EditText edit = new android.widget.EditText(AppearanceActivity.this);
                edit.setSingleLine(true);
                edit.setText(current());
                edit.setHint(hint);
                edit.setSelection(edit.getText().length());
                new android.app.AlertDialog.Builder(AppearanceActivity.this).setTitle(label).setView(edit)
                        .setPositiveButton(android.R.string.ok, (d, w) -> {
                            String t = edit.getText().toString().trim();
                            // "" (the launcher's own greeting) is stored too, so it also beats a theme's text
                            Appearance.put(this_(), key, t);
                            reload();
                        })
                        .setNegativeButton(android.R.string.cancel, null).show();
            });
        }
        @Override void refresh() {
            String t = current();
            value.setText((t.isEmpty() ? hint : (t.length() > 22 ? t.substring(0, 21) + "…" : t)) + "  ›");
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dp = getResources().getDisplayMetrics().density;
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        config = Config.load(this);
        theme = Appearance.lastTheme;

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.HORIZONTAL);
        screen.setBackgroundColor(0xFF14171D);

        sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setBackgroundColor(0xFF171A21);
        sidebar.setPadding(px(18), px(24), px(18), px(12));
        TextView title = text("Settings", 27, 0xFFFFFFFF, true);
        title.setPadding(px(14), 0, 0, px(10));
        sidebar.addView(title);
        // The sections fit a 1080p screen; on a smaller one they scroll rather than run off it.
        ScrollView sideScroll = new ScrollView(this);
        sideScroll.setVerticalScrollBarEnabled(false);
        sideList = new LinearLayout(this);
        sideList.setOrientation(LinearLayout.VERTICAL);
        sideScroll.addView(sideList);
        sidebar.addView(sideScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        screen.addView(sidebar, new LinearLayout.LayoutParams(px(300), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(px(44), px(24), px(56), px(18));
        sectionTitle = text("", 26, 0xFFFFFFFF, true);
        right.addView(sectionTitle);
        listScroll = new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(false);
        holder = new FrameLayoutHolder(this);
        listScroll.addView(holder);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = px(14);
        right.addView(listScroll, slp);
        View rule = new View(this);
        rule.setBackgroundColor(0xFF262B35);
        right.addView(rule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        desc = text("", 16, 0xFFC4CBD6, false);
        desc.setPadding(px(2), px(12), 0, 0);
        desc.setMinLines(2);
        right.addView(desc);
        screen.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        buildSections();
        setContentView(screen);
        // Android calls this before the new view's own focus listener: a sidebar item's listener still sees which
        // line of the list had the focus, and clears it itself.
        screen.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (now != null && isInside(now, listScroll)) lastListFocus = now;
        });
        showSection(0);
        reload();
        restorePlace();
        fetchLook();
        justCreated = true;
    }

    /** Set by onCreate, whose reload() is fresh: the onResume right after it skips its own (one Config.load less). */
    private boolean justCreated;

    /** True while a D-pad move is handled: a sidebar item that gets the focus then was chosen with the remote. */
    private boolean navKey;
    /** True while the code itself sends the focus to the sidebar on purpose (Back with nothing usable to return to). */
    private boolean toSidebar;
    /** The view in the list that had the focus last; null once the focus is in the sidebar. */
    private View lastListFocus;

    /** The nearest usable line to {@code from} on the page shown: the same line, then the next ones, then the ones
     *  above; the page's first usable line when that view is not on it. */
    private View recoverTarget(View from) {
        // isShown: Android would also focus a line of a hidden page
        if (!shownPage().list.isShown()) return null;
        List<View> s = stops(shownPage());
        int at = -1;
        for (int i = 0; i < s.size(); i++) if (s.get(i) == from || isInside(from, s.get(i))) at = i;
        if (at >= 0) {
            for (int d = 0; d < s.size(); d++) {
                for (int i : new int[]{at + d, at - d}) {
                    if (i < 0 || i >= s.size() || !s.get(i).isShown()) continue;
                    View f = firstFocusableEnabled(s.get(i));
                    if (f != null) return f;
                }
            }
        }
        return firstFocusableEnabled(shownPage().list);
    }

    /** The sidebar item of section {@code index} has the focus: show that section's page. */
    private void enterSection(int index) {
        placeRow = null;
        // Also back to the section's own page when a sub-page of it was open (Left from the sub-page).
        if (current != index || sub != null) showSection(index);
    }

    /** The list area: a vertical stack that holds one page's list at a time. */
    private static final class FrameLayoutHolder extends LinearLayout {
        FrameLayoutHolder(android.content.Context c) { super(c); setOrientation(VERTICAL); }
    }

    private Page shownPage() { return sub != null ? sub : pages.get(current); }

    private void showSection(int i) {
        if (sub != null) {
            sub.list.setVisibility(View.GONE);
            sub = null;
        }
        current = i;
        for (int k = 0; k < pages.size(); k++) {
            pages.get(k).list.setVisibility(k == i ? View.VISIBLE : View.GONE);
            TextView item = sideItems.get(k);
            item.setTextColor(k == i ? 0xFFFFFFFF : 0xFFAEB5C2);
            item.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(k == i ? 0xFFFFFFFF : 0xFFAEB5C2));
            item.setActivated(k == i);
        }
        sectionTitle.setText(sectionNames.get(i));
        listScroll.scrollTo(0, 0);
        desc.setText("");
    }

    /** Shows a line's sub-page in place of its section's page, on its first usable line. */
    // The page that has the focus is hidden only after the focus has moved to the page that replaces it: hiding it
    // first sends the focus to the first item of the sidebar ("Home grid"), whose focus listener then shows that
    // section, so a sub-page of any other section opened under "Home grid" with both pages on screen.
    private void openSub(Opener o) {
        Page from = pages.get(current);
        o.page.list.setVisibility(View.VISIBLE);
        View first = firstFocusableEnabled(o.page.list);
        if (first == null) {   // nothing on it can be used (its line is greyed out then)
            o.page.list.setVisibility(View.GONE);
            return;
        }
        sub = o.page;
        first.requestFocus();
        from.list.setVisibility(View.GONE);
        sectionTitle.setText(sectionNames.get(current) + "  ›  " + (o.title != null ? o.title : o.label));
        listScroll.scrollTo(0, 0);
        desc.setText("");
    }

    /** Back from a sub-page: its section's page again, on the line that opened it. */
    private void closeSub() {
        Opener o = sub.from;
        Page closing = sub;
        sub = null;
        pages.get(current).list.setVisibility(View.VISIBLE);
        View back = firstFocusableEnabled(o.line);
        if (back == null && o.fold != null) back = o.fold.header;
        if (back == null) back = sideItems.get(current);
        toSidebar = true;
        try {
            back.requestFocus();
        } finally {
            toSidebar = false;
        }
        closing.list.setVisibility(View.GONE);
        sectionTitle.setText(sectionNames.get(current));
    }

    /** One section: its sidebar item and its page of lines. */
    private void section(String name, int icon, Object... items) {
        final int index = sectionNames.size();
        sectionNames.add(name);
        TextView item = text(name, 18, 0xFFAEB5C2, false);
        item.setCompoundDrawables(new SectionIcon(icon, px(22)), null, null, null);
        item.setCompoundDrawablePadding(px(16));
        item.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(0xFFAEB5C2));
        // 13 items (Screensaver made it 13) fit a 1080p TV's 540 dp with this spacing, no scrolling.
        item.setPadding(px(16), px(4), px(16), px(4));
        item.setFocusable(true);
        item.setBackground(sideItem());
        item.setOnFocusChangeListener((v, f) -> {
            if (!f) return;
            // Not moved here by the remote but dropped here by Android, because the line that had the focus was
            // hidden or greyed out: stay on the page shown, on its nearest usable line, rather than switch sections.
            View from = lastListFocus;
            lastListFocus = null;
            if (!navKey && !toSidebar && from != null) {
                // Decided once the change that dropped the focus has finished (it may move the focus on itself).
                v.post(() -> {
                    if (!v.isFocused()) return;
                    View back = recoverTarget(from);
                    if (back != null) back.requestFocus();
                    else enterSection(index);
                });
                return;
            }
            enterSection(index);
        });
        item.setOnClickListener(v -> focusList());
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.bottomMargin = px(1);
        sideList.addView(item, ilp);
        sideItems.add(item);

        Page page = new Page(null);
        fill(page, items);
        pages.add(page);
        holder.addView(page.list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * A page's lines: each String is a subheading that starts a card of its own, folded under a header line; the
     * Rows after it are that card's lines. An Opener also gets its sub-page, built the same way.
     */
    private void fill(Page page, Object... items) {
        LinearLayout list = page.list;
        LinearLayout card = null;
        Fold fold = null;
        for (Object entry : items) {
            if (entry instanceof String) {
                fold = header(page, (String) entry);
                card = null;
                continue;
            }
            Row r = (Row) entry;
            if (card == null) {
                // Each subheading's rows sit together in one rounded card.
                card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(round(0xFF1C2028, 14, 0, 0));
                card.setPadding(px(6), px(6), px(6), px(6));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (fold != null) {
                    clp.topMargin = px(4);
                    fold.card = card;
                }
                list.addView(card, clp);
            } else {
                View rule = new View(this);
                rule.setBackgroundColor(0xFF272C36);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                rlp.leftMargin = px(12);
                rlp.rightMargin = px(12);
                card.addView(rule, rlp);
            }
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setMinimumHeight(px(64));
            line.setPadding(px(14), px(7), px(10), px(7));
            LinearLayout nm = new LinearLayout(this);
            nm.setOrientation(LinearLayout.VERTICAL);
            nm.addView(text(r.label, 18, 0xFFF4F6FA, false));
            if (!r.sub.isEmpty() || !r.also.isEmpty() || r.parent != null) {
                r.subView = text(r.sub, 15, 0xFFB4BCC9, false);
                r.subView.setVisibility(r.sub.isEmpty() ? View.GONE : View.VISIBLE);
                if (r instanceof Opener) {
                    // It shows a summary of its page's values: one line, cut short.
                    r.subView.setSingleLine(true);
                    r.subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                }
                nm.addView(r.subView);
            }
            line.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout controls = new LinearLayout(this);
            controls.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            line.addView(controls);
            r.line = line;
            r.build(controls);
            watchFocus(line, r);
            card.addView(line);
            r.fold = fold;
            if (fold != null) fold.rows.add(r);
            page.rows.add(r);
            rows.add(r);
            if (r instanceof Opener) {
                Opener o = (Opener) r;
                o.page = new Page(o);
                fill(o.page, o.items);
                o.page.list.setVisibility(View.GONE);
                holder.addView(o.page.list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        applyFolds(page);
    }

    /** A card's subheading as a line of its own: OK opens its card (folding the page's others) or folds it. */
    private Fold header(Page page, String title) {
        Fold fold = new Fold(title);
        final int index = page.folds.size();
        page.folds.add(fold);
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(px(8), px(5), px(12), px(5));
        h.setFocusable(true);
        h.setClickable(true);
        h.setBackground(sideItem());
        h.addView(text(title, 15, 0xFFDDE2EA, true));
        fold.arrow = text("›", 18, 0xFFDDE2EA, true);
        fold.arrow.setPadding(px(8), 0, px(8), 0);
        h.addView(fold.arrow);
        fold.summary = text("", 14, 0xFFB4BCC9, false);
        fold.summary.setSingleLine(true);
        fold.summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMarginStart(px(8));
        h.addView(fold.summary, slp);
        h.setOnClickListener(v -> {
            page.open = SettingsNav.toggle(page.open, index);
            applyFolds(page);
        });
        h.setOnFocusChangeListener((v, f) -> {
            if (!f) return;
            placeRow = SettingsNav.HEADER + title;
            StringBuilder b = new StringBuilder();
            for (Row r : fold.rows) {
                if (r.line != null && r.line.getVisibility() == View.GONE) continue;   // a hidden line
                b.append(b.length() == 0 ? "" : ", ").append(r.label);
            }
            desc.setText(title + ": " + b + ". OK shows or hides them.");
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(index == 0 ? 0 : 2);
        page.list.addView(h, lp);
        fold.header = h;
        return fold;
    }

    /** Shows the open card of a page and folds the rest; folded lines are gone, so the D-pad skips them. */
    private void applyFolds(Page page) {
        for (int i = 0; i < page.folds.size(); i++) {
            Fold f = page.folds.get(i);
            boolean open = i == page.open;
            if (f.card != null) f.card.setVisibility(open ? View.VISIBLE : View.GONE);
            f.arrow.setRotation(open ? 90 : 0);
            f.summary.setVisibility(open ? View.INVISIBLE : View.VISIBLE);
        }
    }

    /** A card's current values in one line, for its folded header (lines greyed out are left out). */
    private static String summary(String title, List<Row> rows) {
        List<String[]> pairs = new ArrayList<>();
        int greyed = 0;
        for (Row r : rows) {
            if (r instanceof Opener) continue;
            if (r.line != null && r.line.getVisibility() == View.GONE) continue;   // a hidden line
            if (usable(r)) pairs.add(new String[]{r.label, r.value()});
            else greyed++;
        }
        return SettingsNav.summary(title, pairs, greyed);
    }

    /** Whether a line is on screen with its card open and can take the focus. */
    private static boolean reachable(Row r) {
        return (r.fold == null || r.fold.card.getVisibility() == View.VISIBLE) && firstFocusableEnabled(r.line) != null;
    }

    /** Back where the person was last time: section, sub-page, open card and line; the sidebar when that's gone. */
    private void restorePlace() {
        SettingsNav.Place place = SettingsNav.Place.decode(choices.getString(SettingsNav.PLACE_KEY, null));
        int s = SettingsNav.indexOf(sectionNames, place.section, 0);
        Page page = pages.get(s);
        if (!page.folds.isEmpty()) {
            page.open = SettingsNav.indexOf(page.foldTitles(), place.card, 0);
            applyFolds(page);
        }
        showSection(s);
        Page shown = page;
        if (place.sub != null) {
            for (Row r : page.rows) {
                if (r instanceof Opener && r.label.equals(place.sub) && reachable(r)) {
                    openSub((Opener) r);
                    if (sub != null) shown = sub;
                    break;
                }
            }
        }
        View target = null;
        if (place.row != null && place.row.startsWith(SettingsNav.HEADER)) {
            for (Fold f : shown.folds) if (place.row.equals(SettingsNav.HEADER + f.title)) target = f.header;
        } else if (place.row != null) {
            for (Row r : shown.rows) if (r.label.equals(place.row) && reachable(r)) target = firstFocusableEnabled(r.line);
        }
        if (target == null && shown != page) target = firstFocusableEnabled(shown.list);
        if (target == null && place.row != null && page.open >= 0 && page.open < page.folds.size()) {
            target = page.folds.get(page.open).header;   // the line is greyed out now: its card's header
        }
        if (target == null) target = sideItems.get(s);
        target.requestFocus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (pages.isEmpty()) return;
        Page page = pages.get(current);
        String card = page.open >= 0 && page.open < page.folds.size() ? page.folds.get(page.open).title : null;
        choices.edit().putString(SettingsNav.PLACE_KEY, new SettingsNav.Place(sectionNames.get(current),
                sub != null ? sub.from.label : null, card, placeRow).encode()).apply();
    }

    /** The description under the list follows the line that has the focus. */
    private void watchFocus(View v, Row r) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) watchFocus(g.getChildAt(i), r);
        } else if (v.isFocusable()) {
            View.OnFocusChangeListener old = v.getOnFocusChangeListener();
            v.setOnFocusChangeListener((view, f) -> {
                if (old != null) old.onFocusChange(view, f);
                // The whole line lights up while one of its controls has the focus.
                r.line.setBackground(f ? round(0xFF2B313D, 10, 0, 0) : null);
                if (f) {
                    placeRow = r.label;
                    desc.setText(r.help != null ? r.help : r.label + (r.sub.isEmpty() ? "" : ": " + r.sub));
                }
            });
        }
    }

    private void focusList() {
        View first = firstFocusableEnabled(shownPage().list);
        if (first != null) first.requestFocus();
    }

    /** Left from the list goes back to the current section (not whichever section is beside the line); Right from
     *  the sidebar enters the list at its first line; Back on a sub-page returns to the line that opened it. */
    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        int k = e.getKeyCode();
        boolean move = k == android.view.KeyEvent.KEYCODE_DPAD_UP || k == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                || k == android.view.KeyEvent.KEYCODE_DPAD_LEFT || k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean was = navKey;
        if (move) navKey = true;
        try {
            return handleKey(e);
        } finally {
            navKey = was;
        }
    }

    private boolean handleKey(android.view.KeyEvent e) {
        if (sub != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == android.view.KeyEvent.ACTION_UP && !e.isCanceled()) closeSub();
            return true;
        }
        if (e.getAction() == android.view.KeyEvent.ACTION_DOWN) {
            View f = getCurrentFocus();
            if (f != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && isInside(f, listScroll)) {
                // Right moves within the line only: Android's nearest focusable to the right can be another line's
                // control (Right on "Shuffle" went up to the "5 min" pill above it).
                View line = lineOf(f), next = f.focusSearch(View.FOCUS_RIGHT);
                if (next == null || line == null || !isInside(next, line)) return true;
            }
            if (f != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_LEFT && isInside(f, listScroll)) {
                View next = f.focusSearch(View.FOCUS_LEFT), line = lineOf(f);
                // Leaving the line to the left goes to the section, never to another line's control.
                if (next == null || isInside(next, sidebar) || line == null || !isInside(next, line)) {
                    sideItems.get(current).requestFocus();
                    return true;
                }
            }
            // Up/Down in the list move line by line over the card headers and the usable lines of the open card,
            // and wrap at the ends. Android's own focus search is not used here: with greyed lines in between, it
            // can pick a sidebar item as "closer" and the remote seemed stuck.
            if (f != null && isInside(f, listScroll) && (e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                    || e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_UP)) {
                if (moveInList(f, e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN)) return true;
            }
            if (f != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && isInside(f, sidebar)) {
                focusList();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    /** The line or card header of the page shown that holds this view; null when it is in none. */
    private View lineOf(View f) {
        for (View s : stops(shownPage())) if (s == f || isInside(f, s)) return s;
        return null;
    }

    /** The lines the D-pad stops on, top to bottom: each card's header, then its lines while it is open. */
    private static List<View> stops(Page page) {
        List<View> out = new ArrayList<>();
        for (Row r : page.rows) if (r.fold == null) out.add(r.line);
        for (Fold f : page.folds) {
            out.add(f.header);
            if (f.card != null && f.card.getVisibility() == View.VISIBLE) for (Row r : f.rows) out.add(r.line);
        }
        return out;
    }

    /** Moves the focus to the next or previous stop (card header or usable line) of the page shown, wrapping at the
     *  ends, onto the control nearest the current one's horizontal position. False when the focus is not on one. */
    private boolean moveInList(View f, boolean down) {
        View list = shownPage().list;
        java.util.List<View> usable = new java.util.ArrayList<>();
        int at = -1;
        for (View s : stops(shownPage())) {
            if (s.getVisibility() != View.VISIBLE || firstFocusableEnabled(s) == null) continue;
            if (s == f || isInside(f, s)) at = usable.size();
            usable.add(s);
        }
        if (at < 0 || usable.isEmpty()) return false;
        int n = usable.size();
        int to = down ? (at + 1) % n : (at - 1 + n) % n;
        if (to == at) return true;
        java.util.List<View> controls = new java.util.ArrayList<>();
        collectFocusable(usable.get(to), controls);
        int[] loc = new int[2];
        f.getLocationOnScreen(loc);
        float cx = loc[0] + f.getWidth() / 2f;
        View best = null;
        float bestD = Float.MAX_VALUE;
        for (View c : controls) {
            c.getLocationOnScreen(loc);
            float d = Math.abs(loc[0] + c.getWidth() / 2f - cx);
            if (d < bestD) { bestD = d; best = c; }
        }
        if (best == null) return true;
        boolean wrapped = down ? to < at : to > at;
        if (to == 0) listScroll.scrollTo(0, 0);
        else if (wrapped) listScroll.scrollTo(0, Math.max(0, list.getHeight() - listScroll.getHeight()));
        best.requestFocus();
        return true;
    }

    private static void collectFocusable(View v, java.util.List<View> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof ViewGroup && v.isFocusable() && v.isEnabled()) {
            out.add(v);   // a card's header line: the whole line is the control
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectFocusable(g.getChildAt(i), out);
        } else if (v.isFocusable() && v.isEnabled()) {
            out.add(v);
        }
    }

    private static boolean isInside(View v, View parent) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == parent) return true;
        return false;
    }

    private static View firstFocusableEnabled(View v) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof ViewGroup && v.isFocusable() && v.isEnabled()) return v;   // a card's header line
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = firstFocusableEnabled(g.getChildAt(i));
                if (f != null) return f;
            }
            return null;
        }
        return v.isFocusable() && v.isEnabled() ? v : null;
    }

    private static View lastFocusableEnabled(View v) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof ViewGroup && v.isFocusable() && v.isEnabled()) return v;   // a card's header line
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View f = lastFocusableEnabled(g.getChildAt(i));
                if (f != null) return f;
            }
            return null;
        }
        return v.isFocusable() && v.isEnabled() ? v : null;
    }

    private android.graphics.drawable.Drawable sideItem() {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(0xFF2B313D, 12, 0xFFFFFFFF, 2));
        s.addState(new int[]{android.R.attr.state_activated}, round(0xFF262B35, 12, 0, 0));
        s.addState(new int[]{}, round(0x00000000, 12, 0, 0));
        return s;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (justCreated) {
            justCreated = false;
            return;
        }
        if (!rows.isEmpty()) reload();   // back from a theme, wallpaper or open-on-start dialog
        fetchLook();   // back from a screensaver's own screen (its folder picker, a permission question)
    }

    @Override
    protected void onDestroy() {
        lookReader.shutdownNow();
        super.onDestroy();
    }

    private void openAction(String action) {
        startActivity(new android.content.Intent(this, LauncherSettingsActivity.class)
                .putExtra(LauncherSettingsActivity.EXTRA_ACTION, action));
    }

    /** Reset to theme asks first: one stray OK used to undo every choice made on this TV. */
    private void confirmReset() {
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(this)
                .setTitle("Reset to theme?")
                .setMessage("Every setting made on this TV goes back to the theme's. Your pictures are kept; their time-of-day tags are cleared.")
                .setPositiveButton("Reset", (dlg, w) -> resetToTheme())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        // Cancel starts selected, so pressing OK twice by accident never resets.
        android.widget.Button cancel = d.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
        if (cancel != null) cancel.requestFocus();
    }

    private void resetToTheme() {
        SharedPreferences.Editor e = choices.edit();
        Appearance.forget(e);
        e.remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations").remove("advanced_effects")
                .remove(Config.DOCK_OPACITY_KEY).remove(Config.CLOCK_FORMAT_KEY)
                .remove(Config.WALLPAPER_ROTATION_CHOICE_KEY).remove(Config.WALLPAPER_DIM_CHOICE_KEY)
                .remove(Config.WALLPAPER_VIGNETTE_KEY).remove(Config.MY_MOODS_KEY).remove(OpenOnStart.KEY);
        // Your pictures stay chosen (as Config.syncThemeChoices keeps them); any other picture choice goes.
        if (!showingMine()) e.remove(Config.WALLPAPER_CHOICE_KEY);
        // The remembered "last choice" of every on/off line, so turning one back on starts from its default.
        for (String k : choices.getAll().keySet()) if (k.startsWith("appearance_last_")) e.remove(k);
        e.apply();
        bump();
        reload();
        android.widget.Toast.makeText(this, "Back to the theme's settings", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void buildSections() {
        // Animations is the master switch for every motion effect: those lines grey out while it is off.
        PrefToggle animations = new PrefToggle("Animations", "All motion", "animations", () -> config.animations);
        animations.why = "Needs Animations on (Motion)";
        // Conditions several lines share (Effects.gated, the wallpaper, the one-gear header, the glow colour).
        Need motion = new Need("Needs Animations on and Reduced motion off (Motion)",
                () -> config.animations && !config.reducedMotion);
        Need picture = new Need("Needs a picture (Wallpaper → Picture)",
                () -> config.wallpaperEnabled && !config.wallpapers.isEmpty());
        Need noGear = new Need("Not shown with One gear menu", () -> !bool("top_menu", false));
        Need noTimeColour = new Need("Not used with Glow follows time of day", () -> !bool(Effects.GLOW_TIME, false));
        PrefToggle advanced = new PrefToggle("Advanced effects", "Lift, icon zoom, app opening", "advanced_effects",
                () -> config.advancedEffects);
        advanced.after(animations);
        advanced.why = "Needs Advanced effects on (Motion)";
        Toggle singleRow = new Toggle("Single row", "Dock apps and grid in one row", "single_row", false, false);
        Toggle alwaysNames = new Toggle("Always show names", "Names under every tile", "always_show_names", false, false);
        // Single row needs the dock row (Config: single_row && dock_row): a theme without it has no single row.
        singleRow.needs(new Need("Not used without a dock row (theme)", () -> config.dockRow));
        Need notSingle = new Need("Not used with Single row (Home grid)", () -> !(singleRow.on() && config.dockRow));
        // Focus style Classic glass (Effects.FOCUS_STYLE, else tvos_focus), for lines declared before the Focus page.
        java.util.function.BooleanSupplier classicFocus = () -> {
            Object v = theme == null ? null : theme.opt(Effects.FOCUS_STYLE);
            if ("classic".equals(v)) return true;
            if ("tvos".equals(v) || "tvos_rim".equals(v) || "floating".equals(v)) return false;
            return !bool(Effects.TVOS, false);
        };
        // A top bar style draws its own backdrop and date colour (MainActivity.applyTopBarStyle).
        java.util.function.BooleanSupplier standardTopBar = () -> DockStyle.read(theme).topBar() == DockStyle.STANDARD;
        Toggle cinematic = new Toggle("App colour backdrop", "The app you're on tints the top of the screen", "cinematic_home", false, false);
        cinematic.help = "App colour backdrop: the colour of the app you're on washes over the top of the wallpaper. "
                + "With Dock title on (Dock) it also shows the app's big name and when you last opened it.";
        cinematic.why = "Needs App colour backdrop on (Backdrop)";
        Need notCinematic = new Need("Not used with App colour backdrop (Backdrop)", () -> !cinematic.on());
        Toggle dockTitle = new Toggle("Dock title", "Big name above the dock", "dock_title", true, false);
        dockTitle.why = "Needs Dock title on (Dock)";
        Need titleShown = new Need("Needs Dock title on (Dock)", dockTitle::on);
        // The look styles (DockStyle): the dock band's own options only draw with the standard dock, and a top bar
        // style draws its own backdrop behind the clock.
        Toggle band = new Toggle("Dock band", "Panel behind the top row", "dock_band", true, false);
        band.why = "Needs Dock band on (Dock)";
        // the pill bar is drawn in the dock band's place: with the band off there is no bar, and the dots show
        Need notPillBar = new Need("Not used with Dock style: Pill bar (Dock)",
                () -> DockStyle.read(theme).dock != DockStyle.PILL || !band.on());
        // 1. Home grid
        section("Home grid", SectionIcon.GRID,
                "Layout",
                new PrefCycle("Apps per row", "Columns in the grid", "columns", new String[]{"4", "5", "6", "7"}, new int[]{4, 5, 6, 7},
                        () -> config.columns),
                new PrefCycle("Rows below dock", "Full rows shown under the dock", Config.ROWS_BELOW_DOCK_KEY, new String[]{"0", "1", "2", "3"},
                        new int[]{0, 1, 2, 3}, () -> config.rowsBelowDock)
                        .needs(notSingle),
                singleRow,
                new Action("Reorder apps", "Move apps on Home", "Start", () -> {
                    setResult(RESULT_OK, new android.content.Intent().putExtra(LauncherSettingsActivity.EXTRA_REORDER, true));
                    finish();
                }),
                "Tiles",
                new TileStyle(),
                alwaysNames,
                new Cycle("App name size", "Names under the tiles", "name_size", new String[]{"Small", "Standard", "Large", "Extra large"}, HeaderStyle.TEXT_SIZES, 1)
                        .needs(new Need("Needs Always show names on (Home grid)", () -> alwaysNames.on() || !(singleRow.on() && config.dockRow))),
                new Cycle("Text font", "All of Home's text: names, clock, date, buttons, Control Center", Effects.TYPOGRAPHY, new String[]{"Classic", "Inter"},
                        new Object[]{"classic", "inter"}, 0),
                "Organise",
                new Toggle("Steady scrolling", "The row you're on stays put; apps slide under it", Effects.ANCHOR, false, false).needs(motion).needs(notSingle),
                new Action("Open on start", "An app when the TV starts", "Choose", () -> openAction("open_on_start")));

        // 2. Backdrop (the cinematic shelf)
        ToggleChoice heroArt = new ToggleChoice("Colour strength", "How strong the app's colour is", "hero_art", configKey("cinematic_art", () -> config.cinematicArt),
                new String[]{"Off", "25%", "35%", "50%", "75%"}, new Object[]{0, 25, 35, 50, 75}, 3);
        heroArt.after(cinematic);
        heroArt.why = "Needs Colour strength on";
        section("Backdrop", SectionIcon.SHELF,
                "App backdrop",
                cinematic,
                heroArt,
                new Toggle("Backdrop parallax", "The colour shifts with the focus", Effects.HERO, false, true).after(heroArt).needs(motion),
                new ToggleChoice("Shade strength", "Darkens behind the text and apps", "shade", configKey("cinematic_scrim", () -> config.cinematicScrim),
                        new String[]{"Off", "30%", "60%", "100%"}, new Object[]{0, 30, 60, 100}, 2).after(cinematic),
                "With Dock title",
                new Toggle("Recent apps strip", "Your last opened apps under the app's name", "shelf_recents", false, false).after(cinematic).needs(titleShown),
                new Toggle("Idle slideshow", "Cycles through the top-row apps when idle", "shelf_slideshow", false, false).after(cinematic)
                        .needs(new Need("Needs Dock title on (Dock) or Colour strength on", () -> dockTitle.on() || heroArt.on())),
                new Toggle("Position dots", "Dots showing which top-row app you're on", "cinematic_dots", true, false).after(cinematic).needs(titleShown)
                        .needs(notPillBar),
                new Toggle("White ring on the top row", "Instead of the app's colour", "cinematic_white_focus", false, false).after(cinematic)
                        .needs(new Need("Only with Focus ring colour: White (Focus)", () -> !bool("app_glow", false)
                                && (theme == null || Festival.parseColor(theme.optString("focus_color", "")) == 0)))
                        // it tints the glass ring, which shows only with Classic glass on standard tiles
                        .needs(new Need("Only with Focus style: Classic glass (Focus)", classicFocus))
                        .needs(new Need("Only with Tile look: Standard (Dock)",
                                () -> DockStyle.read(theme).tiles() == DockStyle.STANDARD)));

        // 3. Header (the buttons at the top)
        section("Header", SectionIcon.HEADER,
                "Buttons",
                new Toggle("Control Center", "Settings opens a side panel", Effects.CONTROL, false, false),
                new Toggle("One gear menu", "Inputs, Wi-Fi, Settings in one", "top_menu", false, false),
                new Toggle("Icon-only buttons", "Round Wi-Fi and Settings", "icon_only_buttons", false, false).needs(noGear),
                new Toggle("Icon-only inputs", "Round Inputs button, no label", "icon_only_inputs", false, false).needs(noGear),
                new Toggle("Wi-Fi status colour", "Green while online", "wifi_status_color", false, false).needs(noGear),
                "Behaviour",
                new Toggle("Auto-hide header", "Hides the clock and buttons below the first row", "header_autohide", false, false).needs(notSingle),
                new Toggle("System stats", "Free memory and storage", "show_stats", false, false));

        // 4. Clock
        // Analog only shows from Android 12 (HeaderStyle.showAnalog): below it the digital clock stays, whatever is set.
        boolean analogOk = HeaderStyle.analogSupported(android.os.Build.VERSION.SDK_INT);
        Cycle type = new Cycle("Clock type", "Digital · Analog", "clock_type", new String[]{"Digital", "Analog"},
                new Object[]{"digital", "analog"}, 0) {
            @Override boolean on() { return super.on() && analogOk; }
        }.offAtFirst();
        type.needs(new Need("Needs Android 12", () -> analogOk));
        type.why = analogOk ? "Needs Clock type: Analog" : "Needs Android 12";
        Cycle digitalOnly = new Cycle("", "", "clock_type", new String[]{"Digital", "Analog"}, new Object[]{"digital", "analog"}, 0) {
            @Override boolean on() { return index() == 0 || !analogOk; }
        };
        digitalOnly.why = "Only with Clock type: Digital";
        ToggleChoice date = new ToggleChoice("Date", "Full · Short · Numeric", "date", themeKeyOr("date_format", "full"),
                new String[]{"Hidden", "Full", "Short", "Numeric"}, new Object[]{"hidden", "full", "short", "numeric"}, 1);
        date.why = "Needs Date on";
        Toggle greetingOn = new Toggle("Greeting", "Above the clock", "show_greeting", true, false);
        greetingOn.why = "Needs Greeting on";
        Toggle custom = new Toggle("Custom greeting", "Your own text for each time of day", "greeting_custom", false, false);
        custom.why = "Needs Custom greeting on";
        ToggleChoice screensaver = new ToggleChoice("Screensaver clock", "A drifting clock when Home sits idle",
                "screensaver", configKey("home_idle_clock_minutes", () -> config.homeIdleClockMinutes),
                new String[]{"Off", "After 2 min", "After 5 min", "After 10 min", "After 30 min"}, new Object[]{0, 2, 5, 10, 30}, 2);
        screensaver.why = "Needs Screensaver clock on";
        ListPick analogStyle = new ListPick("Analog style", "Minimal · Material · Classic · Glass · Neon · Dots", "analog_style",
                HeaderStyle.ANALOG_NAMES, HeaderStyle.ANALOG_STYLES);
        analogStyle.after(type);
        Toggle seconds = new Toggle("Seconds", "Second hand, or :ss on the digital clock", "clock_seconds", false, false);
        ToggleChoice clockGlow = new ToggleChoice("Clock glow", "A soft halo around the clock", "clock_glow", themeKeyOr("clock_glow_style", "off"),
                new String[]{"Off", "Clock colour", "Accent colour"}, new Object[]{"off", "soft", "accent"}, 1);
        java.util.function.BooleanSupplier neon = () -> type.on() && "neon".equals(HeaderStyle.ANALOG_STYLES[analogStyle.index()]);
        Toggle showWallpaper = new Toggle("Show wallpaper behind it", "Instead of black", "clock_wallpaper", false, false);
        section("Clock", SectionIcon.CLOCK,
                "Clock",
                type,
                analogStyle,
                new Cycle("Clock size", "Digital and analog", "clock_size", new String[]{"Small", "Medium", "Large", "Extra large"},
                        HeaderStyle.SIZES, 1),
                new Cycle("Clock position", "Where the clock sits in the header", "clock_position", new String[]{"Left", "Centre"},
                        new Object[]{"left", "center"}, 0),
                seconds,
                new PrefStringCycle("Clock format", "12 or 24 hours", Config.CLOCK_FORMAT_KEY, new String[]{"System", "12-hour", "24-hour"},
                        new String[]{"system", "12", "24"}, () -> config.clockFormat),
                new Opener("Clock look", "Font, colours, background and glow",
                        new FontPick("Clock font", "Digital clock · 12 fonts", "clock_font", "8:41").after(digitalOnly),
                        new Cycle("Clock weight", "Digital clock", "clock_weight", new String[]{"Thin", "Regular", "Bold"},
                                new Object[]{"thin", "regular", "bold"}, 0).after(digitalOnly)
                                .needs(new Need("Needs Android 9", () -> android.os.Build.VERSION.SDK_INT >= 28)),
                        new ColourKey("Clock colour", "Digits or hands", "clock_color", "White")
                                .needs(new Need("Not used with Analog style: Neon (unless Clock glow: Clock colour)",
                                        () -> !neon.getAsBoolean() || clockGlow.index() == 1)),
                        // unset: HeaderStyle.accentFallback, the theme's focus_color, else the glow colour while Glow
                        // is on, else amber
                        new ColourKey("Accent colour", "Second hand and glow", "clock_accent", () -> {
                            if (theme != null && Festival.parseColor(theme.optString("focus_color", "")) != 0) return "Focus colour";
                            boolean glowOn = bool(Effects.BREATHE, false) && config.animations && !config.reducedMotion;
                            return glowOn && theme != null && Festival.parseColor(theme.optString(Effects.GLOW_COLOR, "")) != 0
                                    ? "Glow colour" : "Amber";
                        })
                                .needs(new Need("Needs Clock glow: Accent colour, or analog with Seconds or Neon",
                                        () -> clockGlow.index() == 2 || neon.getAsBoolean() || type.on() && seconds.on())),
                        new ColourKey("Face colour", "Analog dial", "clock_face_color", "Style's own").after(type)
                                .needs(new Need("Not used with Analog style: Glass or Neon", () -> {
                                    String st = HeaderStyle.ANALOG_STYLES[analogStyle.index()];
                                    return !"glass".equals(st) && !"neon".equals(st);
                                })),
                        live(new ToggleChoice("Clock background", "Behind the clock and date", "clock_bg", themeKeyOr("clock_bg", "none"),
                                new String[]{"None", "Soft shadow", "Frosted pill", "Disc (analog)"}, new Object[]{"none", "shadow", "pill", "disc"}, 1)
                                // A top bar style puts its own backdrop where the shadow or pill goes; the analog disc and
                                // a date moved under the clock still show.
                                .needs(new Need("Not used with a Top bar style (Dock)",
                                        () -> standardTopBar.getAsBoolean() || type.on()
                                                || bool("date_below_clock", false))),
                                // an analog clock keeps the line for its Disc, the one background a top bar leaves
                                () -> !standardTopBar.getAsBoolean() && type.on() && !bool("date_below_clock", false)
                                        ? "Under a Top bar style only Disc shows (Dock)" : null),
                        live(clockGlow, () -> neon.getAsBoolean()
                                ? "Neon always glows: Off and Accent colour look the same" : null)));

        // 5. Date & greeting
        section("Date & greeting", SectionIcon.DATE,
                "Date",
                date,
                new Toggle("Date below clock", "Instead of beside it", "date_below_clock", false, false).after(date),
                new Cycle("Date size", "", "date_size", new String[]{"Small", "Standard", "Large", "Extra large"}, HeaderStyle.TEXT_SIZES, 1).after(date),
                new FontPick("Date font", "12 fonts", "date_font", "Friday 29 May").after(date),
                new Toggle("White header", "Date in full white", "header_white", false, false).after(date)
                        .needs(new Need("Not used with a Top bar style (Dock)", standardTopBar)),
                "Greeting",
                greetingOn,
                new Cycle("Greeting size", "", "greeting_size", new String[]{"Small", "Standard", "Large", "Extra large"}, HeaderStyle.TEXT_SIZES, 1).after(greetingOn),
                custom.after(greetingOn),
                new Opener("Your greetings", "Morning, afternoon and evening",
                        new TextEdit("Morning greeting", "Good morning", "greeting_morning").after(custom),
                        new TextEdit("Afternoon greeting", "Good afternoon", "greeting_afternoon").after(custom),
                        new TextEdit("Evening greeting", "Good evening", "greeting_evening").after(custom)));

        // 6. Dock
        // Dock style also sets the top bar and tile looks (Match dock), so it stays usable with the band off.
        StylePick dockStyle = new StylePick("Dock style", "Band · Wooden shelf · Hover platform · Paper · Pill bar", "dock_style", true);
        Need standardDock = new Need("Only with Dock style: Standard", () -> !dockStyle.on());
        section("Dock", SectionIcon.DOCK,
                "Style",
                dockStyle,
                new StylePick("Top bar style", "Behind the clock and the buttons", "top_bar_style", false),
                new StylePick("Tile look", "How the dock's apps are drawn", "tile_style", false),
                "Dock band",
                band,
                new Toggle("Glass panel", "A light frosted panel", "dock_glass", false, false).after(band).needs(standardDock),
                new Toggle("Blurred wallpaper", "The picture blurred behind the dock (costly on this TV)", Effects.FROST_DOCK, false, true).after(band)
                        .needs(standardDock).needs(picture),
                new PrefCycle("Opacity", "How solid the dock band is", Config.DOCK_OPACITY_KEY, new String[]{"30%", "50%", "70%", "100%"},
                        new int[]{30, 50, 70, 100}, () -> config.dockOpacity).keepOddValue("%").after(band).needs(standardDock).needs(notCinematic),
                new Toggle("Even padding", "Same space around every dock app", "dock_even_padding", false, false).after(band).needs(standardDock),
                "Label",
                dockTitle,
                new Cycle("Dock title size", "", "dock_title_size", new String[]{"Small", "Standard", "Large", "Extra large"}, HeaderStyle.TEXT_SIZES, 1).after(dockTitle));

        // 7. Theme
        section("Theme", SectionIcon.THEME,
                new Action("Theme", "The look installed on this TV", "Choose", () -> openAction("theme")),
                new Action("Reset to theme", "Undo every change made on this TV", "Reset", this::confirmReset));

        // 8. Wallpaper
        Slideshow slideshow = new Slideshow();
        slideshow.why = "Needs Slideshow on";
        Toggle moods = new Toggle("Photos follow time of day", "Morning, afternoon and night photos", "wallpaper_moods_on", true, false);
        moods.why = "Needs Photos follow time of day on";
        ToggleChoice captions = new ToggleChoice("Captions", "Off · Caption file · Picture name", "captions", new Store() {
            @Override public Object get() {
                return !bool("wallpaper_captions", false) ? "off"
                        : WallpaperCaptions.TEXT_NAME.equals(theme == null ? null : theme.optString("wallpaper_caption_text"))
                        ? WallpaperCaptions.TEXT_NAME : WallpaperCaptions.TEXT_CAPTION;
            }
            @Override public void set(Object v) {
                Appearance.put(this_(), "wallpaper_captions", !"off".equals(v));
                if (!"off".equals(v)) Appearance.put(this_(), "wallpaper_caption_text", v);
            }
        }, new String[]{"Off", "Caption file", "Picture name"},
                new Object[]{"off", WallpaperCaptions.TEXT_CAPTION, WallpaperCaptions.TEXT_NAME}, 2);
        captions.why = "Needs Captions on";
        captions.help = "Caption file: the theme's captions.txt (falls back to the name). "
                + "Picture name: the photo's own name, also for your pictures.";
        java.util.function.BooleanSupplier mine = () -> WallpaperRotation.CHOICE_MINE.equals(choices.getString(Config.WALLPAPER_CHOICE_KEY, null));
        // A slideshow needs two photos or more: the theme's wallpapers/ collection or your pictures (a lone
        // wallpaper.jpg, or one photo picked, never changes).
        Need manyPhotos = new Need("Needs two or more photos (Picture: Theme or Your pictures)", () -> {
            String c = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
            if (WallpaperRotation.CHOICE_NONE.equals(c)) return true;
            if (c == null || WallpaperRotation.CHOICE_MINE.equals(c)) return taggable().size() >= 2;
            return config.wallpapers.size() > 1;
        });
        section("Wallpaper", SectionIcon.WALLPAPER,
                "Picture",
                new Action("Picture", "Theme · Your pictures · One photo · None", "Choose", () -> openAction("wallpaper")),
                new ToggleChoice("Dim", "Darken the picture", "dim", prefInt(Config.WALLPAPER_DIM_CHOICE_KEY, () -> config.wallpaperDim),
                        new String[]{"Off", "20%", "40%"}, new Object[]{0, 20, 40}, 1).keepOddValue("%").needs(picture),
                new ToggleChoice("Vignette", "Darker edges", "vignette", prefInt(Config.WALLPAPER_VIGNETTE_KEY, () -> config.wallpaperVignette),
                        new String[]{"Off", "Light", "Medium", "Strong"}, new Object[]{0, 35, 55, 75}, 2),
                new Toggle("True colour", "Smoother dark gradients (2 GB TVs)", "wallpaper_true_color", false, false).needs(picture),
                "Captions",
                captions.needs(picture),
                new Cycle("Caption position", "Where the text sits", "wallpaper_caption_pos",
                        new String[]{"Top right", "Bottom right", "Bottom left", "Bottom centre"},
                        Config.CAPTION_POSITIONS, 0).after(captions),
                "Slideshow",
                slideshow.needs(picture).needs(manyPhotos),
                new Opener("Slideshow options", "Change every, order, time of day",
                        new PrefCycle("Change every", "How long each photo stays", Config.WALLPAPER_ROTATION_CHOICE_KEY,
                                new String[]{"5 min", "15 min", "30 min", "60 min"}, new int[]{5, 15, 30, 60},
                                () -> config.wallpaperRotationMinutes).keepOddValue(" min").after(slideshow),
                        new Cycle("Order", "Photo order", "wallpaper_order", new String[]{"In order", "Shuffle"},
                                new Object[]{WallpaperRotation.ORDER_SEQUENTIAL, WallpaperRotation.ORDER_SHUFFLE}, 1).after(slideshow),
                        moods.needs(picture).needs(new Need("Needs Slideshow on, or Picture: Your pictures",
                                () -> slideshow.on() && usable(slideshow) || mine.getAsBoolean())),
                        new Action("Tag photos", "Pick which photos show morning, afternoon, night", "Tag",
                                this::showTagPhotos).after(moods)),
                "Motion",
                new Toggle("Living wallpaper", "Slow zoom and pan, crossfade", Effects.LIVING, false, true).needs(picture).needs(motion),
                new Toggle("Depth on scroll", "The picture moves against the grid", Effects.WALL_DEPTH, false, true).needs(picture).needs(motion).needs(notSingle));

        // 9. Focus
        Toggle tilt = new Toggle("Tilt", "Leans the way you move", Effects.TILT, false, true);
        tilt.needs(motion);
        tilt.why = "Needs Tilt on";
        Cycle style = new Cycle("Focus style", "Classic · tvOS card · tvOS + rim · Floating. With wood, paper, hover or pill tiles, the tile's own outline shows instead", Effects.FOCUS_STYLE,
                new String[]{"Classic glass", "tvOS card", "tvOS + rim", "Floating"},
                new Object[]{"classic", "tvos", "tvos_rim", "floating"}, 0) {
            @Override int index() {
                Object v = theme == null ? null : theme.opt(Effects.FOCUS_STYLE);
                for (int i = 0; i < values.length; i++) if (values[i].equals(v)) return i;
                return bool(Effects.TVOS, false) ? 1 : 0;
            }
        }.offAtFirst();
        style.why = "Only with Focus style: tvOS card, tvOS + rim or Floating";
        section("Focus", SectionIcon.FOCUS,
                "Focus style",
                style,
                new StrengthOnly("Lift & shadow", "The card's shadow (and Floating's lift)", Effects.TVOS + "_strength").after(style).needs(motion).needs(advanced),
                // the glass ring (Classic), and the outline of wood, hover, paper or pill tiles (Tile look, Dock)
                new FocusRing()
                        .needs(new Need("Only with Focus style: Classic glass, or a Tile look other than Standard (Dock)",
                                () -> style.index() == 0 || DockStyle.read(theme).tiles() != DockStyle.STANDARD)),
                "Focus motion",
                tilt,
                new Toggle("Layered parallax", "Art slides against the tilt", Effects.PARALLAX, false, true).after(tilt),
                new Toggle("Light sweep", "A streak crosses the tile", Effects.SWEEP, false, true).needs(motion),
                new Toggle("Step back", "Other tiles step back", Effects.DEPTH, false, true).needs(motion),
                new Toggle("Bounce", "Overshoot when focus arrives", "focus_overshoot", true, false).needs(motion),
                "Sound",
                new Toggle("Click sound", "Soft tick on each move", Effects.CLICK, false, true));

        // 10. Glow
        Toggle breathe = new Toggle("Glow", "Light around the focused tile", Effects.BREATHE, false, true);
        breathe.needs(motion);
        breathe.why = "Needs Glow on";
        Toggle ambient = new Toggle("Ambient light", "Glow behind the dock", "ambient_glow", true, false);
        ambient.why = "Needs Ambient light on";
        section("Glow", SectionIcon.GLOW,
                "Focus glow",
                breathe,
                new Opener("Glow look", "Shape, animation and colour",
                        new ListPick("Glow shape", "Where the light falls", Effects.GLOW_SHAPE,
                                new String[]{"Halo", "Underglow", "Backlight", "Rim light", "Neon", "Spill", "Stage light",
                                        "Softbox", "Volumetric"}, Effects.GLOW_SHAPES).after(breathe),
                        new ListPick("Glow animation", "How it moves", Effects.GLOW_ANIM,
                                new String[]{"Breathe", "Heartbeat", "Candle", "Colour drift", "Ripple", "Shimmer", "Static"},
                                Effects.GLOW_ANIMS).after(breathe),
                        new Colour().after(breathe).needs(noTimeColour),
                        new Toggle("Glow follows time of day", "Warm morning, amber evening, ice night", Effects.GLOW_TIME, false, false).after(breathe)),
                "Ambient light",
                ambient,
                new Cycle("Ambient shape", "Light from the middle or along the bottom", "glow_style", new String[]{"Radial", "Horizon"},
                        new Object[]{"radial", "horizon"}, "horizon".equals(config.glowStyle) ? 1 : 0).after(ambient).needs(notCinematic),
                new Toggle("Instant colour change", "No fade between apps", "glow_snap", false, false).after(ambient).needs(motion));

        // 11. Motion
        section("Motion", SectionIcon.MOTION,
                animations,
                advanced,
                new Toggle("Reduced motion", "Calmer motion for slow TVs", "reduced_motion", false, false).after(animations),
                new Toggle("Jiggle when reordering", "Tiles wiggle while you move them", Effects.JIGGLE, false, false).needs(motion));

        // 12. Screensaver: the TV's own (TvScreensaver, any app) and Home's clock, which only runs on Home.
        Need canWrite = new Need("Needs a permission granted from a computer (build-and-install)",
                () -> TvScreensaver.canWrite(this));
        TvDreamPick tvDream = new TvDreamPick();
        tvDream.why = "Needs Screensaver: not Off";
        tvDream.needs(canWrite);
        this.tvDream = tvDream;
        // The chosen screensaver's own options: drawn here when it offers them (ScreensaverLook), else its own
        // settings screen, as a stock Android TV opens it.
        lookOpener = new Opener("Screensaver options", "Its own options, in these settings");
        lookOpener.after(tvDream);
        lookOpener.hidden = () -> lookAnswer == null && lookSettings != null;
        lookOpener.liveSub = () -> lookAnswer == null ? "This screensaver has no options of its own" : null;
        lookFallback = new Action("Screensaver settings", "Its own settings screen", "Open", () -> {
            if (lookSettings != null) openComponent(lookSettings);
        });
        // Opening a screensaver's own screen needs no permission: only a screensaver in use.
        lookFallback.needs(new Need("Needs Screensaver: not Off", () -> TvScreensaver.enabled(this)
                && TvScreensaver.current(this) != null));
        lookFallback.hidden = () -> lookAnswer != null || lookSettings == null;
        section("Screensaver", SectionIcon.SCREENSAVER,
                "TV screensaver",
                tvDream,
                new TvMinutes().after(tvDream).needs(canWrite),
                lookOpener,
                lookFallback);

        // 13. System
        section("System", SectionIcon.SYSTEM,
                new Action("Default home", "Make this launcher Home", "Open",
                        () -> startActivity(new android.content.Intent(this, HomeSettingsActivity.class))),
                new Action("TV settings", "The TV's own settings", "Open",
                        () -> startActivity(SystemSettings.intent(this, android.provider.Settings.ACTION_SETTINGS))),
                new Action("Restore", "Undo the debloat", "Show", () -> openAction("restore")));
    }

    /** Re-reads the effective values (theme + overrides + choices) and redraws every line. */
    private void reload() {
        config = Config.load(this);
        theme = Appearance.lastTheme;
        setResult(RESULT_OK);
        for (Row r : rows) {
            boolean enabled = usable(r);
            String note = enabled ? null : whyOff(r);
            if (r.hidden != null) r.line.setVisibility(r.hidden.getAsBoolean() ? View.GONE : View.VISIBLE);
            String live = r.liveSub != null ? r.liveSub.get() : null;
            String shown = live != null ? live : r.sub;
            if (enabled && r instanceof Opener) {
                // A sub-page's line greys out when none of its lines can be used, with the first one's reason;
                // otherwise it shows their current values.
                Opener o = (Opener) r;
                if (o.firstUsable() == null) {
                    enabled = false;
                    note = o.page.rows.isEmpty() ? null : whyOff(o.page.rows.get(0));
                } else {
                    String values = summary(null, o.page.rows);
                    if (!values.isEmpty()) shown = values;
                }
            }
            r.line.setAlpha(enabled ? 1f : 0.38f);
            if (r.subView != null) {
                String sub = note != null ? note : shown;
                r.subView.setText(sub);
                r.subView.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
            }
            if (enabled) setFocusableTree(r.line, true);
            r.refresh();   // after: a line's own refresh may disable more (an effect's strength while it is off)
            // and after it again for a greyed-out line: a refresh re-enables its own controls (Chooser.show), which
            // let the remote stop on a line that is greyed out.
            if (!enabled) setFocusableTree(r.line, false);
        }
        for (Page p : pages) for (Fold f : p.folds) f.summary.setText(summary(f.title, f.rows));
        // and a sub-page's own cards (the screensaver's options come in several)
        for (Row r : rows) {
            if (r instanceof Opener && ((Opener) r).page != null) {
                for (Fold f : ((Opener) r).page.folds) f.summary.setText(summary(f.title, f.rows));
            }
        }
    }

    private void bump() {
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private boolean bool(String key, boolean fallback) {
        Object v = theme == null ? null : theme.opt(key);
        if (v instanceof Boolean) return (Boolean) v;
        int id = getResources().getIdentifier(key, "bool", getPackageName());
        return id != 0 ? getResources().getBoolean(id) : fallback;
    }

    // ---- building blocks -----------------------------------------------------------------------------------------

    private interface OnPick { void pick(int index); }

    private TextView[] segmented(LinearLayout parent, String[] labels, OnPick onPick) {
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(px(3), px(3), px(3), px(3));
        seg.setBackground(round(0xFF12151B, 10, 0, 0));
        TextView[] items = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            TextView t = text(labels[i], 15, 0xFFDDE2EA, false);
            t.setPadding(px(12), px(5), px(12), px(5));
            t.setFocusable(true);
            t.setOnClickListener(v -> onPick.pick(k));
            items[i] = t;
            seg.addView(t);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(px(10));
        parent.addView(seg, lp);
        return items;
    }

    private void select(TextView[] items, int selected) {
        for (int i = 0; i < items.length; i++) {
            items[i].setBackground(chip(i == selected ? 0xFF4A5162 : 0x00000000));
            items[i].setTextColor(i == selected ? 0xFFFFFFFF : 0xFFDDE2EA);
        }
    }

    private TextView pill(LinearLayout parent) {
        TextView t = text("", 15, 0xFFFFFFFF, false);
        t.setPadding(px(13), px(7), px(13), px(7));
        t.setFocusable(true);
        t.setBackground(chip(0xFF2A303B));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(px(4));
        parent.addView(t, lp);
        return t;
    }

    /** A rounded fill that gains a white ring while focused. */
    private Drawable chip(int fill) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(fill, 9, 0xFFFFFFFF, 2));
        s.addState(new int[]{}, round(fill, 9, 0, 0));
        return s;
    }

    private GradientDrawable round(int fill, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusDp * dp);
        if (strokeDp > 0) g.setStroke(px(strokeDp), stroke);
        return g;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int px(float d) { return Math.round(d * dp); }

    private static void setFocusableTree(View v, boolean focusable) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) setFocusableTree(g.getChildAt(i), focusable);
        } else if (v instanceof ToggleView || v.isClickable()) {
            v.setFocusable(focusable);
            v.setEnabled(focusable);
        }
    }

    private static View firstFocusable(View v) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = firstFocusable(g.getChildAt(i));
                if (f != null) return f;
            }
            return null;
        }
        return v.isFocusable() ? v : null;
    }

    /** An iOS-style switch: green track with the knob on the right while on, a white ring while focused. */
    static final class ToggleView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private boolean on;

        ToggleView(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
        }

        void setOn(boolean value) {
            if (on == value) return;
            on = value;
            invalidate();
        }

        @Override protected void onFocusChanged(boolean gain, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gain, direction, previous);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight(), pad = 2 * d;
            r.set(pad, pad, w - pad, h - pad);
            float rad = r.height() / 2f;
            if (isFocused()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * d);
                paint.setColor(0xFFFFFFFF);
                c.drawRoundRect(1 * d, 1 * d, w - d, h - d, h / 2f, h / 2f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(on ? 0xFF34C759 : 0xFF3A404C);
            c.drawRoundRect(r, rad, rad, paint);
            float knob = rad - 3 * d;
            float cx = on ? r.right - rad : r.left + rad;
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(cx, r.centerY(), knob, paint);
        }
    }
}
