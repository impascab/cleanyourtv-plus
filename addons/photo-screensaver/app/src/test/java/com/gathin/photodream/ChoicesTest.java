package com.gathin.photodream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChoicesTest {

    @Test public void nightWindowWorksAcrossMidnight() {
        int from = Choices.minutes("22:00"), to = Choices.minutes("07:00");
        assertEquals(22 * 60, from);
        assertEquals(7 * 60, to);
        assertTrue(Choices.inWindow(23 * 60, from, to));
        assertTrue(Choices.inWindow(0, from, to));
        assertTrue(Choices.inWindow(6 * 60 + 59, from, to));
        assertFalse(Choices.inWindow(7 * 60, from, to));
        assertFalse(Choices.inWindow(12 * 60, from, to));
        assertTrue(Choices.inWindow(22 * 60, from, to));
    }

    @Test public void nightWindowWithinOneDayAndEmpty() {
        assertTrue(Choices.inWindow(14 * 60, Choices.minutes("13:00"), Choices.minutes("15:30")));
        assertFalse(Choices.inWindow(16 * 60, Choices.minutes("13:00"), Choices.minutes("15:30")));
        assertFalse(Choices.inWindow(10, 600, 600));   // from == to: never
        assertEquals(0, Choices.minutes("garbage"));
    }

    @Test public void timePerPictureStepsThroughPresetsAndWraps() {
        assertEquals(30, Choices.stepSeconds(20, 1));
        assertEquals(10, Choices.stepSeconds(20, -1));
        assertEquals(300, Choices.stepSeconds(150, 1));     // an odd value snaps to the next preset
        assertEquals(120, Choices.stepSeconds(150, -1));
        assertEquals(10, Choices.stepSeconds(3600, 1));     // wraps
        assertEquals(3600, Choices.stepSeconds(10, -1));
        assertEquals("5 min", Choices.secondsLabel(300));
        assertEquals("45 s", Choices.secondsLabel(45));
        assertEquals("1 h", Choices.secondsLabel(3600));
    }

    @Test public void frameBordersKeepTheirProportions() {
        Frames.Style s = new Frames.Style("x", "X", "x.webp", 200, 100, 200, 100);
        int[] b = Frames.borders(s, 150f);   // average 150 -> scale 1
        assertArrayEquals(new int[]{200, 100, 200, 100}, b);
        int[] half = Frames.borders(s, 75f);
        assertArrayEquals(new int[]{100, 50, 100, 50}, half);
        assertTrue(Frames.thickness("wide") > Frames.thickness("medium"));
        assertTrue(Frames.thickness("medium") > Frames.thickness("thin"));
    }
}
