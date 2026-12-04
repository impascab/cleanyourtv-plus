package com.gathin.photodream;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/** The switches in SettingsActivity. All off by default: then it is the plain full-screen slideshow. The clock's
 *  options are ClockOptions. */
final class Options {
    /** The old "Time & date" switches, read once by ClockOptions.migrate. */
    static final String CLOCK = "clock";
    static final String CLOCK_FADES = "clock_fades";
    static final String DATES = "photo_dates";
    static final String SKY = "sky";
    static final String PRINTS = "prints";
    static final String WEATHER = "weather";
    static final String ANIMATION = "animation";
    static final String SECONDS_PER_PICTURE = "seconds_per_picture";
    static final String IDLE_MINUTES = "idle_minutes";
    /** How a picture fills the screen: one of SCALES. Up/Down in the slideshow and a row in the settings cycle it. */
    static final String SCALE = "scale";
    static final String[] SCALES = {"fit", "fill", "zoom125", "zoom150", "stretch"};
    static final String DEFAULT_SCALE = "fill";
    /** Which pictures: FOLDER_ALL, FOLDER_APP, or the name of one subfolder of the TV's Pictures folder. */
    static final String FOLDER = "folder";
    static final String FOLDER_ALL = "all";
    static final String FOLDER_APP = "app";

    static final int DEFAULT_IDLE_MINUTES = 10;

    final boolean dates;
    final boolean sky;
    final boolean prints;
    final boolean weather;
    final boolean animation;
    final int secondsPerPicture;
    final int idleMinutes;
    final String scale;
    /** Which pictures: folders, folders with their subfolders, and single pictures, anywhere on the TV or a USB drive. */
    final java.util.List<Entry> selection;

    /** One chosen item: kind FOLDER ('F'), TREE ('R': the folder and everything below it) or PICTURE ('P'). */
    static final class Entry {
        static final char FOLDER_KIND = 'F', TREE = 'R', PICTURE = 'P';
        final char kind;
        final String path;
        Entry(char kind, String path) { this.kind = kind; this.path = path; }
        String encode() { return kind + "|" + path; }
        @Override public boolean equals(Object o) {
            return o instanceof Entry && ((Entry) o).kind == kind && ((Entry) o).path.equals(path);
        }
        @Override public int hashCode() { return kind * 31 + path.hashCode(); }
    }

    static final String SELECTION = "selection";
    static final String INTERNAL = "/storage/emulated/0";
    static final String DEFAULT_SELECTION = "R|" + INTERNAL + "/Pictures";

    Options(SharedPreferences p, File dir) {
        dates = p.getBoolean(DATES, false);
        sky = p.getBoolean(SKY, false);
        prints = p.getBoolean(PRINTS, false);
        weather = p.getBoolean(WEATHER, false);
        animation = p.getBoolean(ANIMATION, true);
        secondsPerPicture = p.getInt(SECONDS_PER_PICTURE,
                Media.seconds(Photos.read(dir == null ? null : new File(dir, Media.SECONDS))));
        idleMinutes = p.getInt(IDLE_MINUTES, DEFAULT_IDLE_MINUTES);
        scale = validScale(p.getString(SCALE, DEFAULT_SCALE));
        selection = decode(p.getString(SELECTION, migrate(p.getString(FOLDER, null), dir)));
    }

    /** The old single "folder" choice as a selection, so an earlier pick carries over. */
    private static String migrate(String folder, File dir) {
        if (folder == null || FOLDER_ALL.equals(folder) || folder.contains("/") || folder.startsWith(".")) {
            return DEFAULT_SELECTION;
        }
        if (FOLDER_APP.equals(folder)) {
            return dir == null ? DEFAULT_SELECTION : "F|" + new File(dir, Media.PICTURES).getPath();
        }
        return "F|" + INTERNAL + "/Pictures/" + folder;
    }

    static java.util.List<Entry> decode(String text) {
        java.util.List<Entry> result = new java.util.ArrayList<>();
        if (text == null) return result;
        for (String line : text.split("\n")) {
            if (line.length() < 3 || line.charAt(1) != '|') continue;
            char kind = line.charAt(0);
            String path = line.substring(2);
            if ((kind == Entry.FOLDER_KIND || kind == Entry.TREE || kind == Entry.PICTURE) && path.startsWith("/")) {
                Entry e = new Entry(kind, path);
                if (!result.contains(e)) result.add(e);
            }
        }
        return result;
    }

    static void saveSelection(Context context, java.util.List<Entry> entries) {
        StringBuilder text = new StringBuilder();
        for (Entry e : entries) {
            if (text.length() > 0) text.append('\n');
            text.append(e.encode());
        }
        preferences(context).edit().putString(SELECTION, text.toString()).apply();
    }

    /** A short description for the settings row: "Pictures (+ subfolders)", "Classical + 2 more", "3 pictures". */
    static String summary(Context context, java.util.List<Entry> entries) {
        if (entries.isEmpty()) return context.getString(R.string.selection_none);
        int pictures = 0;
        Entry firstFolder = null;
        for (Entry e : entries) {
            if (e.kind == Entry.PICTURE) pictures++;
            else if (firstFolder == null) firstFolder = e;
        }
        if (firstFolder == null) {
            return context.getResources().getQuantityString(R.plurals.selection_pictures, pictures, pictures);
        }
        String name = new File(firstFolder.path).getName();
        if (firstFolder.kind == Entry.TREE) name += " " + context.getString(R.string.selection_with_subfolders);
        int more = entries.size() - 1;
        return more == 0 ? name : name + " " + context.getString(R.string.selection_more, more);
    }

    static String validScale(String mode) {
        for (String s : SCALES) if (s.equals(mode)) return s;
        return DEFAULT_SCALE;
    }

    /** Moves the saved picture size one step forward (+1) or back (-1), wrapping, and returns the new one. */
    static String cycleScale(Context context, int direction) {
        SharedPreferences p = preferences(context);
        String current = validScale(p.getString(SCALE, DEFAULT_SCALE));
        int i = 0;
        while (!SCALES[i].equals(current)) i++;
        String next = SCALES[((i + direction) % SCALES.length + SCALES.length) % SCALES.length];
        p.edit().putString(SCALE, next).apply();
        return next;
    }

    /** The extra zoom on top of Fill for the zoom modes, 1 for the others. */
    static float zoom(String mode) {
        if ("zoom125".equals(mode)) return 1.25f;
        if ("zoom150".equals(mode)) return 1.5f;
        return 1f;
    }

    static int label(String mode) {
        switch (mode) {
            case "fit": return R.string.scale_fit;
            case "zoom125": return R.string.scale_zoom125;
            case "zoom150": return R.string.scale_zoom150;
            case "stretch": return R.string.scale_stretch;
            default: return R.string.scale_fill;
        }
    }

    static SharedPreferences preferences(Context context) {
        SharedPreferences p = context.getSharedPreferences("options", Context.MODE_PRIVATE);
        ClockOptions.migrate(p);
        return p;
    }

    static Options load(Context context) {
        return new Options(preferences(context), context.getExternalFilesDir(null));
    }
}
