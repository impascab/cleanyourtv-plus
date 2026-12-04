package com.gathin.photodream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/** The clock's movements: where Placement puts it, the DVD bounce, Hop's next spot and Float's path. */
public class ClockMotionTest {

    private static final float E = 0.001f;

    @Test public void placementsSitInsideTheMarginsAndTheFrame() {
        int[] none = new int[4];
        // 1000 x 500 area, a 100 x 50 clock, 20 / 10 margins.
        assertArrayEquals(new float[]{20, 440}, ClockMotion.placement("bottom_left", 1000, 500, 100, 50, none, 20, 10), E);
        assertArrayEquals(new float[]{450, 440}, ClockMotion.placement("bottom_center", 1000, 500, 100, 50, none, 20, 10), E);
        assertArrayEquals(new float[]{450, 225}, ClockMotion.placement("center", 1000, 500, 100, 50, none, 20, 10), E);
        assertArrayEquals(new float[]{20, 10}, ClockMotion.placement("top_left", 1000, 500, 100, 50, none, 20, 10), E);
        assertArrayEquals(new float[]{880, 10}, ClockMotion.placement("top_right", 1000, 500, 100, 50, none, 20, 10), E);
        // A frame of 30 all round moves it inside the opening.
        int[] frame = {30, 30, 30, 30};
        assertArrayEquals(new float[]{50, 410}, ClockMotion.placement("bottom_left", 1000, 500, 100, 50, frame, 20, 10), E);
        assertArrayEquals(new float[]{450, 225}, ClockMotion.placement("center", 1000, 500, 100, 50, frame, 20, 10), E);
    }

    @Test public void driftBouncesOffEachEdgeLikeTheDvdLogo() {
        // Inside: just moves.
        assertArrayEquals(new float[]{60, 100}, ClockMotion.bounce(50, 100, 0.1f, 0, 200), E);
        // Past the far edge: reflected back by the overshoot, heading the other way.
        assertArrayEquals(new float[]{190, -100}, ClockMotion.bounce(195, 100, 0.15f, 0, 200), E);
        // Past the near edge: the same, heading forward again.
        assertArrayEquals(new float[]{5, 100}, ClockMotion.bounce(5, -100, 0.1f, 0, 200), E);
        // No room at all: pinned at the start, never NaN or outside.
        assertArrayEquals(new float[]{0, 100}, ClockMotion.bounce(0, 100, 1f, 0, 0), E);
    }

    @Test public void driftNeverLeavesItsBoxOverAnHour() {
        float x = 0, v = 24;
        for (int i = 0; i < 60 * 60 * 60; i++) {   // an hour of 60 fps frames
            float[] n = ClockMotion.bounce(x, v, 1 / 60f, 0, 777);
            x = n[0];
            v = n[1];
            assertTrue(x >= 0 && x <= 777);
            assertEquals(24, Math.abs(v), E);   // a steady speed
        }
    }

    @Test public void hopLandsWellAwayFromTheLastSpot() {
        Random r = new Random(7);
        float fx = 0.5f, fy = 0.5f;
        for (int i = 0; i < 1000; i++) {
            float[] next = ClockMotion.hopTarget(r, fx, fy);
            assertTrue(next[0] >= 0 && next[0] <= 1 && next[1] >= 0 && next[1] <= 1);
            assertTrue(Math.hypot(next[0] - fx, next[1] - fy) >= ClockMotion.HOP_MIN_JUMP * Math.sqrt(2) - 1e-6);
            fx = next[0];
            fy = next[1];
        }
    }

    @Test public void floatStaysOnScreenAndKeepsMoving() {
        float[] last = ClockMotion.floatAt(0, 1f);
        float moved = 0;
        for (int s = 1; s < 3600; s++) {
            float[] f = ClockMotion.floatAt(s, 1f);
            assertTrue(f[0] >= 0 && f[0] <= 1 && f[1] >= 0 && f[1] <= 1);
            moved += Math.hypot(f[0] - last[0], f[1] - last[1]);
            last = f;
        }
        assertTrue(moved > 10);   // it travels, it doesn't sit
        // Lively is the same path, twice as fast.
        assertArrayEquals(ClockMotion.floatAt(20, 1f), ClockMotion.floatAt(10, 2f), E);
    }

    @Test public void onlyStillAndSmallShiftKeepThePlacement() {
        assertTrue(ClockOptions.stays("still"));
        assertTrue(ClockOptions.stays("shift"));
        for (String m : new String[]{"drift", "hop", "float"}) assertTrue(!ClockOptions.stays(m));
    }
}
