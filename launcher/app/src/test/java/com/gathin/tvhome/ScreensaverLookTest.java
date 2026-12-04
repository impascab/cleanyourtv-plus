package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** The screensaver settings contract, launcher side: which rows are drawn, their dependencies and what may open. */
public class ScreensaverLookTest {

    private static ScreensaverLook.Item choice(String key, int index, String... labels) {
        ScreensaverLook.Item it = new ScreensaverLook.Item();
        it.key = key;
        it.label = key;
        it.kind = ScreensaverLook.CHOICE;
        it.labels = labels;
        it.values = labels;
        it.index = index;
        return it;
    }

    private static ScreensaverLook.Item toggle(String key, boolean on) {
        ScreensaverLook.Item it = new ScreensaverLook.Item();
        it.key = key;
        it.label = key;
        it.kind = ScreensaverLook.SWITCH;
        it.on = on;
        return it;
    }

    @Test
    public void onlyCompleteRowsOfAKnownKindAreDrawn() {
        assertTrue(ScreensaverLook.usable(choice("order", 0, "In order", "Shuffle")));
        assertFalse(ScreensaverLook.usable(choice("order", 2, "In order", "Shuffle")));   // index out of range
        ScreensaverLook.Item odd = choice("x", 0, "a");
        odd.values = new String[]{"a", "b"};
        assertFalse(ScreensaverLook.usable(odd));                                            // labels and values differ
        ScreensaverLook.Item future = toggle("x", true);
        future.kind = "slider";
        assertFalse(ScreensaverLook.usable(future));                                         // a kind from a newer contract
        ScreensaverLook.Item open = new ScreensaverLook.Item();
        open.key = "pictures";
        open.label = "Pictures";
        open.kind = ScreensaverLook.OPEN;
        assertFalse(ScreensaverLook.usable(open));                                           // no intent or button
        open.intent = "intent:#Intent;end";
        open.button = "Choose";
        assertTrue(ScreensaverLook.usable(open));
    }

    @Test
    public void aRowWaitsForTheOneItNeeds() {
        ScreensaverLook.Item prints = toggle("prints", false);
        ScreensaverLook.Item sky = toggle("sky", false);
        sky.needs = "prints";
        ScreensaverLook.Item night = choice("night", 0, "Off", "On");
        ScreensaverLook.Item from = choice("night_from", 0, "22:00");
        from.needs = "night";
        List<ScreensaverLook.Item> all = Arrays.asList(prints, sky, night, from);
        assertFalse(ScreensaverLook.needsMet(all, sky));
        prints.on = true;
        assertTrue(ScreensaverLook.needsMet(all, sky));
        assertFalse(ScreensaverLook.needsMet(all, from));
        night.index = 1;
        assertTrue(ScreensaverLook.needsMet(all, from));
        ScreensaverLook.Item orphan = toggle("x", true);
        orphan.needs = "missing";
        assertFalse(ScreensaverLook.needsMet(all, orphan));
        assertTrue(ScreensaverLook.needsMet(all, prints));
    }

    @Test
    public void aRowCanWaitForSomeValuesOfAnother() {
        ScreensaverLook.Item move = choice("clock_move", 2, "still", "shift", "drift", "hop", "float");
        ScreensaverLook.Item place = choice("clock_place", 0, "bottom_left", "center");
        place.needs = "clock_move";
        place.needsIn = new String[]{"still", "shift"};
        ScreensaverLook.Item sky = toggle("sky", false);
        ScreensaverLook.Item cloud = toggle("cloud", false);
        cloud.needs = "sky";
        cloud.needsIn = new String[]{"true"};   // a switch's value is "true" or "false"
        List<ScreensaverLook.Item> all = Arrays.asList(move, place, sky, cloud);
        assertFalse(ScreensaverLook.needsMet(all, place));   // Drift
        move.index = 0;                                       // Still: index 0 is not "on", but it is listed
        assertTrue(ScreensaverLook.needsMet(all, place));
        move.index = 1;
        assertTrue(ScreensaverLook.needsMet(all, place));
        assertFalse(ScreensaverLook.needsMet(all, cloud));
        sky.on = true;
        assertTrue(ScreensaverLook.needsMet(all, cloud));
    }

    @Test
    public void onlyTheScreensaversOwnScreensMayOpen() {
        String pkg = "com.example.dream";
        assertTrue(ScreensaverLook.allowed(pkg, pkg, null, null));
        assertFalse(ScreensaverLook.allowed(pkg, "com.evil", null, null));
        assertTrue(ScreensaverLook.allowed(pkg, null, "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", pkg));
        assertFalse(ScreensaverLook.allowed(pkg, null, "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", "com.evil"));
        assertFalse(ScreensaverLook.allowed(pkg, null, "android.intent.action.VIEW", null));
    }

    @Test
    public void theSummaryShowsTheFirstValues() {
        ScreensaverLook.Item preview = new ScreensaverLook.Item();
        preview.kind = ScreensaverLook.OPEN;
        ScreensaverLook.Item night = choice("night", 0, "Off", "On");
        night.asSwitch = true;
        List<ScreensaverLook.Item> all = Arrays.asList(preview, choice("size", 1, "Fit", "Fill screen"),
                choice("seconds", 0, "5 min"), toggle("animation", true), night, choice("vignette", 0, "Off"));
        assertEquals("Fill screen · 5 min · On · Off", ScreensaverLook.summary(all, 4));
        assertEquals("", ScreensaverLook.summary(Arrays.asList(preview), 4));
        assertNull(preview.value());
    }

    @Test
    public void theContractNamesItsProviderAfterThePackage() {
        assertEquals("com.example.dream.screensaver_options", ScreensaverLook.authority("com.example.dream"));
    }
}
