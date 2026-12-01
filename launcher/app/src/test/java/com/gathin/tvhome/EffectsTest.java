package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

public class EffectsTest {

    private static Effects all(int strength) {
        return new Effects(true, true, true, true, true, true, strength);
    }

    @Test
    public void aTileLeansTheWayFocusTravelled() {
        assertArrayEquals(new float[]{0f, 10f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_RIGHT, false, 10f, 8f), 0f);
        assertArrayEquals(new float[]{0f, -10f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_LEFT, false, 10f, 8f), 0f);
        assertArrayEquals(new float[]{8f, 0f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_UP, false, 10f, 8f), 0f);
        assertArrayEquals(new float[]{-8f, 0f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_DOWN, false, 10f, 8f), 0f);
        assertArrayEquals(new float[]{0f, 0f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_CENTER, false, 10f, 8f), 0f);
    }

    @Test
    public void rightToLeftGridsFlipOnlyLeftAndRight() {
        assertArrayEquals(new float[]{0f, -10f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_RIGHT, true, 10f, 8f), 0f);
        assertArrayEquals(new float[]{8f, 0f}, Effects.tiltFor(KeyEvent.KEYCODE_DPAD_UP, true, 10f, 8f), 0f);
    }

    @Test
    public void strongerLevelsGoFurther() {
        Effects subtle = all(Effects.SUBTLE), strong = all(Effects.STRONG);
        assertTrue(strong.tiltSide() > subtle.tiltSide());
        assertTrue(strong.sweepAlpha() > subtle.sweepAlpha());
        assertTrue(strong.depthScale() < subtle.depthScale());
        assertTrue(strong.depthAlpha() < subtle.depthAlpha());
        assertTrue(strong.breatheMax() - strong.breatheMin() > subtle.breatheMax() - subtle.breatheMin());
        assertTrue(strong.livingZoomMax() - strong.livingZoomMin() > subtle.livingZoomMax() - subtle.livingZoomMin());
        assertEquals(10f, strong.tiltSide(), 0f);
    }

    @Test
    public void strengthNamesAreReadAndAnythingElseKeepsTheFallback() {
        assertEquals(Effects.SUBTLE, Effects.strengthOf(" Subtle ", Effects.STRONG));
        assertEquals(Effects.MEDIUM, Effects.strengthOf("medium", Effects.STRONG));
        assertEquals(Effects.STRONG, Effects.strengthOf("loud", Effects.STRONG));
        assertEquals(Effects.MEDIUM, Effects.strengthOf(null, Effects.MEDIUM));
    }

    @Test
    public void theWallpaperPanNeverShowsAnEdge() {
        assertEquals(0f, Effects.clampPan(0.04f, 1.0f), 0f);           // no zoom: no room to pan
        assertEquals(0.025f, Effects.clampPan(0.04f, 1.05f), 1e-6f);   // half the spare 5%
        assertEquals(-0.025f, Effects.clampPan(-0.04f, 1.05f), 1e-6f);
        assertEquals(0.04f, Effects.clampPan(0.04f, 1.15f), 1e-6f);    // within 7.5%: as asked
        for (float s = 1f; s <= 1.15f; s += 0.01f) {
            assertTrue(Math.abs(Effects.clampPan(1f, s)) <= (s - 1f) / 2f + 1e-6f);
        }
    }

    @Test
    public void tvosAndDepthLiftTheTileFurther() {
        Effects plain = new Effects(false, false, false, false, false, false, Effects.STRONG);
        assertEquals(4f, plain.tileLiftDp(), 0f);
        assertEquals(8f, plain.tileElevationDp(), 0f);
        assertTrue(all(Effects.STRONG).tileElevationDp() >= 28f);
    }

    @Test
    public void focusStylesZoomAndLiftTheirOwnWay() {
        Effects classic = new Effects(false, false, false, false, false, false, Effects.STRONG);
        assertEquals(1.12f, classic.focusScale(1.12f), 0f);
        assertFalse(classic.card());
        Effects floating = new Effects(false, false, false, false, false, true, Effects.STRONG);
        floating.focusStyle = Effects.FLOATING;
        assertEquals(1.08f, floating.focusScale(1.12f), 0f);
        assertTrue(floating.tileLiftDp() > 10f);
        assertTrue(floating.tileElevationDp() >= 40f);
        Effects tvos = new Effects(false, false, false, false, false, true, Effects.STRONG);
        tvos.focusStyle = Effects.TVOS_CARD;
        assertEquals(1.10f, tvos.focusScale(1.12f), 0f);
        assertTrue(tvos.card());
    }

    @Test
    public void aCardStyleStaysWithoutAnimationsButItsMotionStops() {
        Effects tvos = new Effects(true, true, true, true, true, true, Effects.STRONG);
        tvos.focusStyle = Effects.TVOS_RIM;
        Effects still = tvos.gated(false, false);
        assertEquals(Effects.TVOS_RIM, still.focusStyle);
        assertTrue(still.card());
        assertFalse(still.tilt || still.sweep || still.depth || still.living || still.breathe);
    }

    @Test
    public void eachEffectKeepsItsOwnStrength() {
        Effects mixed = new Effects(true, true, true, true, true, true, Effects.STRONG,
                new int[]{Effects.SUBTLE, Effects.STRONG, Effects.MEDIUM, Effects.SUBTLE, Effects.STRONG, Effects.MEDIUM});
        assertEquals(6f, mixed.tiltSide(), 0f);
        assertEquals(0x80, mixed.sweepAlpha());
        assertEquals(0.93f, mixed.depthScale(), 0f);
        assertEquals(1.08f, mixed.livingZoomMax(), 0f);
    }

    @Test
    public void theGlowColourFollowsTheChoiceThenTheThemeThenTheApp() {
        Effects e = new Effects(false, false, false, false, true, false, Effects.STRONG);
        int app = 0xFF3366CC, amber = 0xFFFFB23C;
        assertEquals(app, e.glowColorFor(app, 0, 600));               // nothing chosen, no theme colour: the app's
        assertEquals(amber, e.glowColorFor(app, amber, 600));         // the theme's focus_color
        e.glowColor = "#5EE6A8";
        assertEquals(0xFF5EE6A8, e.glowColorFor(app, amber, 600));    // the picker wins over the theme
        e.glowColor = "app";
        assertEquals(app, e.glowColorFor(app, amber, 600));
        e.glowColor = "white";
        assertEquals(0xFFFFFFFF, e.glowColorFor(app, amber, 600));
        e.glowTimeOfDay = true;                                         // time of day wins over all of them
        assertEquals(0xFFFFE9C7, e.glowColorFor(app, amber, 9 * 60));
        assertEquals(0xFFFFB23C, e.glowColorFor(app, amber, 17 * 60));
        assertEquals(0xFFBFE6FF, e.glowColorFor(app, amber, 23 * 60));
    }

    @Test
    public void glowShapesAndAnimationsAreReadByName() {
        assertEquals(Effects.STAGE, Effects.indexIn(Effects.GLOW_SHAPES, " Stage ", Effects.HALO));
        assertEquals(Effects.HALO, Effects.indexIn(Effects.GLOW_SHAPES, "laser", Effects.HALO));
        assertEquals(Effects.SHIMMER, Effects.indexIn(Effects.GLOW_ANIMS, "shimmer", Effects.BREATHE_ANIM));
        assertEquals(9, Effects.GLOW_SHAPES.length);
        assertEquals(7, Effects.GLOW_ANIMS.length);
    }

    @Test
    public void lookSwitchesStayWithoutAnimationsButMotionSwitchesStop() {
        assertEquals(15, Effects.KEYS.length);
        assertEquals(Effects.I_FROST_DOCK, java.util.Arrays.asList(Effects.KEYS).indexOf(Effects.FROST_DOCK));
        assertEquals(Effects.I_JIGGLE, java.util.Arrays.asList(Effects.KEYS).indexOf(Effects.JIGGLE));
    }

    @Test
    public void everyEffectIsOffWithoutAnimationsOrWithReducedMotion() {
        Effects strong = all(Effects.STRONG);
        for (Effects off : new Effects[]{strong.gated(false, false), strong.gated(true, true)}) {
            assertFalse(off.tilt || off.sweep || off.depth || off.living || off.breathe);
        }
        assertSame(strong, strong.gated(true, false));
        for (int i = 0; i < Effects.KEYS.length; i++) assertFalse(Effects.NONE.on(i));
    }
}
