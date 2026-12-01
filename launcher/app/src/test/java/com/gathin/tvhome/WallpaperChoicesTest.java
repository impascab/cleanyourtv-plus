package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WallpaperChoicesTest {

    @Test
    public void anOfferedChoiceWinsOverTheTheme() {
        assertEquals(15, Config.chosenOneOf(15, Config.ROTATION_CHOICES, 0));
        assertEquals(0, Config.chosenOneOf(0, Config.ROTATION_CHOICES, 30));     // Off is a real choice
        assertEquals(40, Config.chosenOneOf(40, Config.DIM_CHOICES, 10));
        assertEquals(75, Config.chosenOneOf(75, Config.VIGNETTE_CHOICES, 0));
    }

    @Test
    public void unsetOrUnknownValuesKeepTheTheme() {
        assertEquals(30, Config.chosenOneOf(-1, Config.ROTATION_CHOICES, 30));   // nothing saved
        assertEquals(10, Config.chosenOneOf(33, Config.DIM_CHOICES, 10));        // not offered
        assertEquals(20, Config.chosenOneOf(90, Config.VIGNETTE_CHOICES, 20));
    }

    @Test
    public void oneOfMatchesOnlyOfferedValues() {
        assertTrue(Config.oneOf(60, Config.ROTATION_CHOICES));
        assertFalse(Config.oneOf(-1, Config.ROTATION_CHOICES));
        assertFalse(Config.oneOf(45, Config.ROTATION_CHOICES));
    }
}
