package com.gathin.tvhome;

import java.util.List;

/**
 * The Settings screen's navigation, without Android: which card is open on a page, the one-line summary a folded
 * card shows, and the place (page, sub-page, card and line) remembered between visits.
 */
final class SettingsNav {

    private SettingsNav() { }

    /** The choices key the place is kept under. Not "appearance_last_": Reset to theme keeps it. */
    static final String PLACE_KEY = "appearance_place";
    /** A row key for a card's header line rather than one of its lines. */
    static final String HEADER = "h:";

    private static final char SEP = '\u001F';

    /** Where the person was: section name, sub-page (its opener line's name) or null, open card, focused line. */
    static final class Place {
        final String section, sub, card, row;

        Place(String section, String sub, String card, String row) {
            this.section = section;
            this.sub = sub;
            this.card = card;
            this.row = row;
        }

        String encode() {
            return part(section) + SEP + part(sub) + SEP + part(card) + SEP + part(row);
        }

        private static String part(String s) {
            return s == null ? "" : s.replace(SEP, ' ');
        }

        /** The stored place; every part null when there is none or it can't be read. */
        static Place decode(String s) {
            String[] p = s == null ? new String[0] : s.split(String.valueOf(SEP), -1);
            return new Place(at(p, 0), at(p, 1), at(p, 2), at(p, 3));
        }

        private static String at(String[] p, int i) {
            return i < p.length && !p[i].isEmpty() ? p[i] : null;
        }
    }

    /** The card open after OK on card {@code clicked}: it opens (closing the others), or closes if it was open. */
    static int toggle(int open, int clicked) {
        return open == clicked ? -1 : clicked;
    }

    /** The index of {@code name} in {@code names}; {@code fallback} when it is null or no longer there. */
    static int indexOf(List<String> names, String name, int fallback) {
        if (name == null) return fallback;
        int i = names.indexOf(name);
        return i >= 0 ? i : fallback;
    }

    /**
     * A folded card's one line: each pair is {label, value}. "On" shows the label alone, "Off" is left out, any
     * other value shows as "label: value". "All off" when every line with a value is off; "" when none has one.
     */
    static String summary(List<String[]> pairs) {
        return summary(null, pairs, 0);
    }

    /**
     * As above, for a card titled {@code title}: a line named like its card shows its value itself ("On", not the
     * name again), and greyed-out lines are counted at the end ("2 greyed out").
     */
    static String summary(String title, List<String[]> pairs, int greyed) {
        List<String[]> named = new java.util.ArrayList<>();
        for (String[] p : pairs) {
            boolean self = title != null && title.equalsIgnoreCase(p[0]) && ("On".equals(p[1]) || "Off".equals(p[1]));
            named.add(self ? new String[]{p[1], "On"} : p);
        }
        String s = plain(named);
        if (greyed > 0) s = (s.isEmpty() ? "" : s + " · ") + greyed + " greyed out";
        return s;
    }

    private static String plain(List<String[]> pairs) {
        StringBuilder b = new StringBuilder();
        boolean any = false;
        for (String[] p : pairs) {
            if (p[1] == null) continue;
            any = true;
            if ("Off".equals(p[1])) continue;
            if (b.length() > 0) b.append(" · ");
            b.append("On".equals(p[1]) ? p[0] : p[0] + ": " + p[1]);
        }
        return b.length() > 0 ? b.toString() : any ? "All off" : "";
    }
}
