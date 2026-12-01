package com.gathin.tvhome;

/**
 * click_sound: one tick per arrow press. onTileFocused also runs again for the same tile (the glass refitted after a
 * scroll, a late layout), which used to tick a second time for one press.
 */
final class ClickTick {

    private ClickTick() {}

    /** Ticks for an arrow press made in the last 300 ms that has not ticked yet. */
    static boolean shouldTick(long now, long lastArrowAt, long tickedArrowAt) {
        return now - lastArrowAt < 300 && lastArrowAt != tickedArrowAt;
    }
}
