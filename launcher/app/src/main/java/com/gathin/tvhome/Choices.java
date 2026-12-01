package com.gathin.tvhome;

/** Picking which offered choice a stored value is, for the Settings rows. No Android types: tested on the JVM. */
final class Choices {
    private Choices() { }

    /**
     * The index of v in values: an exact match first; otherwise, for a number, the nearest numeric choice (a theme may
     * hold 60 where the row offers 50 and 75); otherwise fallback.
     */
    static int nearestIndex(Object[] values, Object v, int fallback) {
        if (v == null) return fallback;
        String s = String.valueOf(v);
        for (int i = 0; i < values.length; i++) if (String.valueOf(values[i]).equals(s)) return i;
        Double want = number(v);
        if (want == null) return fallback;
        int best = -1;
        double bestGap = Double.MAX_VALUE;
        for (int i = 0; i < values.length; i++) {
            Double have = number(values[i]);
            if (have == null) continue;
            double gap = Math.abs(have - want);
            if (gap < bestGap) {
                bestGap = gap;
                best = i;
            }
        }
        return best >= 0 ? best : fallback;
    }

    static int nearestIndex(int[] values, int v, int fallback) {
        Object[] boxed = new Object[values.length];
        for (int i = 0; i < values.length; i++) boxed[i] = values[i];
        return nearestIndex(boxed, v, fallback);
    }

    private static Double number(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return o == null ? null : Double.valueOf(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
