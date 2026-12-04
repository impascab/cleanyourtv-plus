package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class HeaderStyleTest {

    @Test
    public void namesAreReadIgnoringCaseAndUnknownOnesKeepTheDefault() {
        assertEquals(6, HeaderStyle.indexOf(HeaderStyle.FONTS, " Monoton ", -1));
        assertEquals(-1, HeaderStyle.indexOf(HeaderStyle.FONTS, "comic sans", -1));
        assertEquals(12, HeaderStyle.FONTS.length);
        assertEquals(HeaderStyle.FONTS.length, HeaderStyle.FONT_NAMES.length);
    }

    @Test
    public void dateFormats() {
        HeaderStyle h = new HeaderStyle();
        assertEquals("EEEE d MMMM", h.datePattern());
        h.dateFormat = 1;
        assertEquals("EEE d MMM", h.datePattern());
        h.dateFormat = 2;
        assertEquals("dd/MM/yyyy", h.datePattern());
        h.dateFormat = 3;
        assertNull(h.datePattern());
    }

    @Test
    public void theGreetingFollowsTheTimeOfDayOnlyWhenCustom() {
        HeaderStyle h = new HeaderStyle();
        h.morning = "Morning!";
        h.afternoon = "Afternoon!";
        h.evening = "Evening!";
        assertEquals("", h.greetingFor(9));
        h.customGreeting = true;
        assertEquals("Morning!", h.greetingFor(9));
        assertEquals("Afternoon!", h.greetingFor(14));
        assertEquals("Evening!", h.greetingFor(20));
        assertEquals("Evening!", h.greetingFor(2));
    }

    @Test
    public void clockSizesAndWeights() {
        HeaderStyle h = new HeaderStyle();
        assertEquals(52f, h.clockSp(), 0f);
        h.clockSize = 2;
        assertEquals(72f, h.clockSp(), 0f);
        assertEquals(250, h.clockWeightValue());
        h.clockWeight = 2;
        assertEquals(750, h.clockWeightValue());
    }

    @Test
    public void analogNeedsAndroid12AndSizesFollowClockSize() {
        HeaderStyle h = new HeaderStyle();
        h.analog = true;
        assertEquals(false, h.showAnalog(30));
        assertEquals(true, h.showAnalog(31));
        assertEquals(96, h.analogDp());
        h.clockSize = 0;
        assertEquals(72, h.analogDp());
        h.clockSize = 2;
        assertEquals(128, h.analogDp());
        h.clockSize = 3;
        assertEquals(160, h.analogDp());
        assertEquals(96f, h.clockSp(), 0f);
        h.analog = false;
        assertEquals(false, h.showAnalog(34));
    }

    @Test
    public void clockColoursFallBackSensibly() {
        HeaderStyle h = new HeaderStyle();
        assertEquals(0xFFFFFFFF, h.handColor());
        assertEquals(0xFF123456, h.accent(0xFF123456));      // no accent set: the glow colour
        assertEquals(0xFFFFB23C, h.accent(0));               // no glow colour either: amber
        h.accentColor = 0xFF00FF00;
        assertEquals(0xFF00FF00, h.accent(0xFF123456));
        assertEquals(0xFFFFFFFF, h.face());
        h.analogStyle = HeaderStyle.MATERIAL;
        assertEquals(0xFFC6CAD6, h.face());                  // Material keeps its light grey dial
        assertEquals(0, h.glowColor(0xFF123456));            // glow off
        h.glow = 1;
        assertEquals(h.handColor(), h.glowColor(0xFF123456));
        h.glow = 2;
        assertEquals(0xFF00FF00, h.glowColor(0xFF123456));
    }

    @Test
    public void styleAndBackgroundNamesAreRead() {
        assertEquals(HeaderStyle.NEON, HeaderStyle.indexOf(HeaderStyle.ANALOG_STYLES, "Neon", 0));
        assertEquals(2, HeaderStyle.indexOf(HeaderStyle.BACKGROUNDS, "pill", 0));
        assertEquals(0, HeaderStyle.indexOf(HeaderStyle.GLOWS, "laser", 0));
        assertEquals(HeaderStyle.ANALOG_STYLES.length, HeaderStyle.ANALOG_NAMES.length);
    }

    @Test
    public void textSizePresets() {
        assertEquals(2, HeaderStyle.indexOf(HeaderStyle.TEXT_SIZES, "large", 1));
        assertEquals(3, HeaderStyle.indexOf(HeaderStyle.TEXT_SIZES, "xlarge", 1));
        assertEquals(1, HeaderStyle.indexOf(HeaderStyle.TEXT_SIZES, "nope", 1));
        assertEquals(1.25f, HeaderStyle.scale(2), 0f);
        assertEquals(1f, HeaderStyle.scale(1), 0f);
        assertEquals(1.5f, HeaderStyle.scale(9), 0f);
    }

    @Test
    public void shelfSlideshowVisitsEveryDockAppInTurn() {
        // starts after the focused tile, then walks round on its own: no app skipped after the wrap
        int i = HeaderStyle.shelfShowNext(-1, 3, 5);
        assertEquals(4, i);
        StringBuilder seen = new StringBuilder();
        for (int k = 0; k < 6; k++) {
            i = HeaderStyle.shelfShowNext(i, 3, 5);
            seen.append(i);
        }
        assertEquals("012340", seen.toString());
        assertEquals(0, HeaderStyle.shelfShowNext(-1, -1, 5));
        assertEquals(0, HeaderStyle.shelfShowNext(-1, 2, 0));
    }

    @Test
    public void analogOnlyFromAndroid12() {
        HeaderStyle h = new HeaderStyle();
        h.analog = true;
        assertEquals(false, h.showAnalog(30));
        assertEquals(true, h.showAnalog(31));
        assertEquals(false, HeaderStyle.analogSupported(26));
        assertEquals(true, HeaderStyle.analogSupported(33));
    }

    @Test
    public void theClockBorrowsTheGlowColourOnlyWhileGlowIsOn() {
        assertEquals(0xFF0A84FF, HeaderStyle.accentFallback(0xFF0A84FF, true, 0xFF30D5C8));   // the theme's accent first
        assertEquals(0xFF30D5C8, HeaderStyle.accentFallback(0, true, 0xFF30D5C8));
        assertEquals(0, HeaderStyle.accentFallback(0, false, 0xFF30D5C8));                    // Glow off: amber
        assertEquals(0xFFFFB23C, new HeaderStyle().accent(HeaderStyle.accentFallback(0, false, 0xFF30D5C8)));
    }
}
