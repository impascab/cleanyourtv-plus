package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

/** The Settings screen's folding cards, their summaries and the remembered place. */
public class SettingsNavTest {

    @Test
    public void openingACardClosesTheOthersAndOkAgainFoldsIt() {
        assertEquals(2, SettingsNav.toggle(0, 2));
        assertEquals(-1, SettingsNav.toggle(2, 2));
        assertEquals(0, SettingsNav.toggle(-1, 0));
    }

    @Test
    public void placeRoundTrips() {
        SettingsNav.Place p = SettingsNav.Place.decode(
                new SettingsNav.Place("Clock", "Clock look", "Clock", "Clock colour").encode());
        assertEquals("Clock", p.section);
        assertEquals("Clock look", p.sub);
        assertEquals("Clock", p.card);
        assertEquals("Clock colour", p.row);
    }

    @Test
    public void missingPartsComeBackAsNull() {
        SettingsNav.Place p = SettingsNav.Place.decode(new SettingsNav.Place("Dock", null, null, null).encode());
        assertEquals("Dock", p.section);
        assertNull(p.sub);
        assertNull(p.card);
        assertNull(p.row);
        SettingsNav.Place none = SettingsNav.Place.decode(null);
        assertNull(none.section);
        assertNull(none.row);
        SettingsNav.Place junk = SettingsNav.Place.decode("Old value");
        assertEquals("Old value", junk.section);
        assertNull(junk.card);
    }

    @Test
    public void aHeaderKeyKeepsItsPrefix() {
        String row = SettingsNav.HEADER + "Dock band";
        assertEquals(row, SettingsNav.Place.decode(new SettingsNav.Place("Dock", null, "Dock band", row).encode()).row);
    }

    @Test
    public void aGoneSectionOrCardFallsBack() {
        assertEquals(1, SettingsNav.indexOf(Arrays.asList("Home grid", "Clock"), "Clock", 0));
        assertEquals(0, SettingsNav.indexOf(Arrays.asList("Home grid", "Clock"), "Clocks & fonts", 0));
        assertEquals(0, SettingsNav.indexOf(Arrays.asList("Home grid", "Clock"), null, 0));
    }

    @Test
    public void summaryNamesWhatIsOnAndEachChoice() {
        assertEquals("Dock band · Opacity: 70%", SettingsNav.summary(Arrays.asList(
                new String[]{"Dock band", "On"}, new String[]{"Glass panel", "Off"},
                new String[]{"Opacity", "70%"}, new String[]{"Reorder apps", null})));
        assertEquals("All off", SettingsNav.summary(Arrays.asList(
                new String[]{"Control Center", "Off"}, new String[]{"One gear menu", "Off"})));
        assertEquals("", SettingsNav.summary(Collections.singletonList(new String[]{"Theme", null})));
    }

    @Test
    public void cardNamedLikeItsToggleShowsItsValueAndGreyedCount() {
        java.util.List<String[]> pairs = new java.util.ArrayList<>();
        pairs.add(new String[]{"Dock band", "On"});
        assertEquals("On · 4 greyed out", SettingsNav.summary("Dock band", pairs, 4));
        pairs.add(new String[]{"Opacity", "70%"});
        assertEquals("On · Opacity: 70%", SettingsNav.summary("Dock band", pairs, 0));
    }
}
