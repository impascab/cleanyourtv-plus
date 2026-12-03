package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Appearance's Screensaver page: the TV's timeout in minutes, and which screensaver comes first on Home. */
public class TvScreensaverTest {

    @Test
    public void timeoutsMapToTheNearestChoice() {
        assertEquals(2, TvScreensaver.nearestIndex(300000));    // 5 min
        assertEquals(0, TvScreensaver.nearestIndex(30000));     // half a minute: the shortest choice
        assertEquals(3, TvScreensaver.nearestIndex(600000));    // 10 min
        assertEquals(6, TvScreensaver.nearestIndex(7200000));   // 2 h: the longest choice
        assertEquals(4, TvScreensaver.nearestIndex(14 * 60000));
    }

    @Test
    public void neverAndUnknownHaveNoChoice() {
        assertEquals(-1, TvScreensaver.nearestIndex(TvScreensaver.NEVER_MS));
        assertEquals(-1, TvScreensaver.nearestIndex(-1));
        assertEquals(-1, TvScreensaver.nearestIndex(0));
    }

    @Test
    public void minutesBecomeMilliseconds() {
        assertEquals(300000, TvScreensaver.toMs(5));
        assertEquals(3600000, TvScreensaver.toMs(60));
        for (int m : TvScreensaver.MINUTES) assertEquals(m, TvScreensaver.MINUTES[TvScreensaver.nearestIndex(TvScreensaver.toMs(m))]);
    }

    @Test
    public void theDefaultIsOneOfTheChoices() {
        assertTrue(java.util.Arrays.binarySearch(TvScreensaver.MINUTES, TvScreensaver.DEFAULT_MINUTES) >= 0);
    }

    @Test
    public void aScreensaversSettingsScreenIsReadInEveryForm() {
        assertArrayEquals(new String[]{"com.a", "com.a.Settings"}, TvScreensaver.settingsComponent("com.a", "com.a/.Settings"));
        assertArrayEquals(new String[]{"com.a", "com.a.ui.Settings"}, TvScreensaver.settingsComponent("com.a", "com.a/com.a.ui.Settings"));
        assertArrayEquals(new String[]{"com.a", "com.a.Settings"}, TvScreensaver.settingsComponent("com.a", "com.a.Settings"));
        assertNull(TvScreensaver.settingsComponent("com.a", null));
        assertNull(TvScreensaver.settingsComponent("com.a", " "));
        assertNull(TvScreensaver.settingsComponent("com.a", "com.a/"));
    }

    @Test
    public void sayWhichScreensaverStartsFirstOnHome() {
        assertEquals("On Home it starts first, 3 min before Photos", TvScreensaver.whichFirst(2, 5, "Photos"));
        assertEquals("Photos starts first (after 5 min), so this never shows", TvScreensaver.whichFirst(10, 5, "Photos"));
        assertEquals("Starts with Photos: set one earlier", TvScreensaver.whichFirst(5, 5, "Photos"));
        assertNull(TvScreensaver.whichFirst(0, 5, "Photos"));     // the clock is off
        assertNull(TvScreensaver.whichFirst(5, -1, "Photos"));    // the TV's is set to never
        assertNull(TvScreensaver.whichFirst(5, 5, null));         // the TV's is off
    }
}
