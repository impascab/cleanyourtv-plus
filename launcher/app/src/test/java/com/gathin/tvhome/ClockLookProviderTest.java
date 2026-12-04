package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Map;

public class ClockLookProviderTest {

    @Test
    public void theLauncherDefaultsNameTheScreensaverDefaults() {
        Map<String, String> v = ClockLookProvider.values(new HeaderStyle(), "system", 0);
        assertEquals("digital", v.get("clock_type"));
        assertEquals("minimal", v.get("clock_analog_style"));
        assertEquals("off", v.get("clock_seconds"));
        assertEquals("system", v.get("clock_format"));
        assertEquals("default", v.get("clock_font"));
        assertEquals("thin", v.get("clock_weight"));
        assertEquals("#FFFFFF", v.get("clock_color"));
        assertEquals("#FFB23C", v.get("clock_accent"));
        assertEquals("style", v.get("clock_face"));
        assertEquals("none", v.get("clock_bg"));
        assertEquals("off", v.get("clock_glow"));
    }

    @Test
    public void aChosenLookIsPassedOnWithTheThemesAccent() {
        HeaderStyle h = new HeaderStyle();
        h.analog = true;
        h.analogStyle = HeaderStyle.CLASSIC;
        h.seconds = true;
        h.clockFont = 6;
        h.clockWeight = 2;
        h.clockColor = 0xFFBFE6FF;
        h.faceColor = 0xFF0A84FF;
        h.background = 3;
        h.glow = 2;
        Map<String, String> v = ClockLookProvider.values(h, " 24 ", 0xFF30D5C8);
        assertEquals("analog", v.get("clock_type"));
        assertEquals("classic", v.get("clock_analog_style"));
        assertEquals("on", v.get("clock_seconds"));
        assertEquals("24", v.get("clock_format"));
        assertEquals("monoton", v.get("clock_font"));
        assertEquals("bold", v.get("clock_weight"));
        assertEquals("#BFE6FF", v.get("clock_color"));
        assertEquals("#30D5C8", v.get("clock_accent"));
        assertEquals("#0A84FF", v.get("clock_face"));
        assertEquals("disc", v.get("clock_bg"));
        assertEquals("accent", v.get("clock_glow"));
    }

    @Test
    public void anUnknownFormatIsTheSystems() {
        assertEquals("system", ClockLookProvider.values(new HeaderStyle(), "ampm", 0).get("clock_format"));
        assertEquals("system", ClockLookProvider.values(new HeaderStyle(), null, 0).get("clock_format"));
    }
}
