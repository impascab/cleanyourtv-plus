package com.gathin.tvhome;

import org.json.JSONObject;

/**
 * The look styles: what is drawn behind the dock (dock_style), behind the clock and the top bar's buttons
 * (top_bar_style) and how the dock's app tiles are drawn (tile_style). The top bar and the tiles follow the dock
 * ("match", the default) unless set on their own, so picking a dock style restyles all three; with today's dock
 * ("band": the band, or the glass panel when dock_glass is on) "match" keeps today's top bar and tiles. Nothing
 * changes until one of the keys is set. The top bar and tile looks also work with the dock band switched off.
 */
final class DockStyle {

    static final int STANDARD = 0, WOOD = 1, HOVER = 2, PAPER = 3, PILL = 4;
    /** top_bar_style / tile_style follow dock_style. */
    static final int MATCH = -1;

    /** dock_style values, by style index; "band" is today's dock (band or glass panel). */
    static final String[] DOCK_VALUES = {"band", "wood", "hover", "paper", "pill"};
    static final String[] DOCK_NAMES = {"Standard (band or glass)", "Wooden shelf", "Hover platform", "Paper / stickers", "Pill bar"};
    /** top_bar_style / tile_style values, in the settings' order: match, standard, then each style. */
    static final String[] PART_VALUES = {"match", "standard", "wood", "hover", "paper", "pill"};
    static final String[] PART_NAMES = {"Match dock", "Standard", "Wood", "Hover", "Paper", "Pill"};

    /** The chosen dock style (STANDARD..PILL). */
    final int dock;
    /** The top bar's and the tiles' own choice: MATCH, or a style (STANDARD for today's look). */
    final int topChoice, tileChoice;

    DockStyle(int dock, int topChoice, int tileChoice) {
        this.dock = dock;
        this.topChoice = topChoice;
        this.tileChoice = tileChoice;
    }

    static final DockStyle DEFAULT = new DockStyle(STANDARD, MATCH, MATCH);

    /** Reads dock_style, top_bar_style and tile_style from the theme json (with the TV's overrides laid over it). */
    static DockStyle read(JSONObject t) {
        if (t == null) return DEFAULT;
        return of(t.optString("dock_style", null), t.optString("top_bar_style", null), t.optString("tile_style", null));
    }

    static DockStyle of(String dock, String top, String tile) {
        return new DockStyle(dockIndex(dock), partIndex(top), partIndex(tile));
    }

    /** A dock_style value's index; STANDARD for none, "band", "glass", "standard" or an unknown name. */
    static int dockIndex(String v) {
        int i = HeaderStyle.indexOf(DOCK_VALUES, v, STANDARD);
        return Math.max(STANDARD, i);
    }

    /** A top_bar_style / tile_style value: MATCH (also for none or an unknown name), STANDARD, or a style. */
    static int partIndex(String v) {
        if (v == null) return MATCH;
        String s = v.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.equals("standard") || s.equals("band") || s.equals("glass")) return STANDARD;
        int i = HeaderStyle.indexOf(DOCK_VALUES, s, -1);
        return i > STANDARD ? i : MATCH;
    }

    /** What a part draws: its own choice, or with MATCH the dock's style. */
    static int resolve(int choice, int dock) {
        return choice == MATCH ? dock : choice;
    }

    int topBar() { return resolve(topChoice, dock); }

    int tiles() { return resolve(tileChoice, dock); }

    /** The PART_VALUES row of a part's choice, for the settings list. */
    static int partRow(int choice) { return choice == MATCH ? 0 : choice + 1; }

    /**
     * The value a PART_VALUES row stores: "match" for "Match dock" too, stored rather than the key removed, so it
     * also beats a theme's own tile_style or top_bar_style.
     */
    static String partValue(int row) {
        return PART_VALUES[Math.max(0, Math.min(PART_VALUES.length - 1, row))];
    }

    /** The value a DOCK_VALUES row stores: "band" for today's dock too, so it also beats a theme's own dock_style. */
    static String dockValue(int row) {
        return DOCK_VALUES[Math.max(0, Math.min(DOCK_VALUES.length - 1, row))];
    }

    /** Whether anything differs from today's look. */
    boolean any() { return dock != STANDARD || topBar() != STANDARD || tiles() != STANDARD; }

    /**
     * How often the dock's own animation redraws, in ms; 0 when nothing moves. Only the hover platform moves (its
     * bob, strip pulse and thrusters), at 20 frames a second, and only while the dock is drawn and motion is allowed.
     */
    long tickMs(boolean dockShown, boolean motionAllowed) {
        return dockShown && motionAllowed && dock == HOVER ? 50 : 0;
    }
}
