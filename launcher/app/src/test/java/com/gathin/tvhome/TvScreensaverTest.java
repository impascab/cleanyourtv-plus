package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Appearance's Screensaver page: the TV's timeout in minutes and a screensaver's settings screen. */
public class TvScreensaverTest {

    @Test
    public void timeoutsMapToTheNearestChoice() {
        assertEquals(0, TvScreensaver.nearestIndex(300000));    // 5 min
        assertEquals(0, TvScreensaver.nearestIndex(30000));     // half a minute: the shortest choice
        assertEquals(1, TvScreensaver.nearestIndex(14 * 60000));
        assertEquals(3, TvScreensaver.nearestIndex(3600000));   // 1 h
        assertEquals(4, TvScreensaver.nearestIndex(7200000));   // 2 h
        assertEquals(4, TvScreensaver.nearestIndex(10800000));  // 3 h: the longest choice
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
    public void minutesThatArentAPresetStayAsTheyAre() {
        assertEquals(10, TvScreensaver.exactMinutes(10 * 60000));
        assertEquals(1, TvScreensaver.exactMinutes(30000));            // half a minute: at least 1
        assertEquals(-1, TvScreensaver.exactMinutes(TvScreensaver.NEVER_MS));
        assertArrayEquals(new int[]{5, 10, 15, 30, 60, 120}, TvScreensaver.choices(10));
        assertArrayEquals(new int[]{5, 15, 30, 60, 120, 240}, TvScreensaver.choices(240));
        assertArrayEquals(new int[]{1, 5, 15, 30, 60, 120}, TvScreensaver.choices(1));
        assertArrayEquals(TvScreensaver.MINUTES, TvScreensaver.choices(15));
        assertArrayEquals(TvScreensaver.MINUTES, TvScreensaver.choices(-1));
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

}
