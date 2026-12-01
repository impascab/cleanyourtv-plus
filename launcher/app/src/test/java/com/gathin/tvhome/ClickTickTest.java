package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ClickTickTest {

    @Test
    public void onePressTicksOnce() {
        assertTrue(ClickTick.shouldTick(1100, 1000, 0));
        // the same press, focus handled again (glass refit after the scroll): silent
        assertFalse(ClickTick.shouldTick(1200, 1000, 1000));
        // the next press (or a key repeat) ticks
        assertTrue(ClickTick.shouldTick(1250, 1180, 1000));
    }

    @Test
    public void noTickWithoutARecentPress() {
        assertFalse(ClickTick.shouldTick(2000, 1000, 0));
    }
}
