package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DockStyleTest {

    @Test
    public void nothingSetKeepsTodaysLook() {
        DockStyle d = DockStyle.of(null, null, null);
        assertEquals(DockStyle.STANDARD, d.dock);
        assertEquals(DockStyle.MATCH, d.topChoice);
        assertEquals(DockStyle.MATCH, d.tileChoice);
        assertEquals(DockStyle.STANDARD, d.topBar());
        assertEquals(DockStyle.STANDARD, d.tiles());
        assertFalse(d.any());
        assertFalse(DockStyle.DEFAULT.any());
    }

    @Test
    public void dockValuesAreReadIgnoringCaseAndUnknownOnesKeepTheBand() {
        assertEquals(DockStyle.WOOD, DockStyle.dockIndex("wood"));
        assertEquals(DockStyle.HOVER, DockStyle.dockIndex(" Hover "));
        assertEquals(DockStyle.PAPER, DockStyle.dockIndex("PAPER"));
        assertEquals(DockStyle.PILL, DockStyle.dockIndex("pill"));
        assertEquals(DockStyle.STANDARD, DockStyle.dockIndex("band"));
        assertEquals(DockStyle.STANDARD, DockStyle.dockIndex("glass"));
        assertEquals(DockStyle.STANDARD, DockStyle.dockIndex("marble"));
        assertEquals(DockStyle.STANDARD, DockStyle.dockIndex(""));
        assertEquals(DockStyle.STANDARD, DockStyle.dockIndex(null));
    }

    @Test
    public void partValues() {
        assertEquals(DockStyle.MATCH, DockStyle.partIndex(null));
        assertEquals(DockStyle.MATCH, DockStyle.partIndex("match"));
        assertEquals(DockStyle.MATCH, DockStyle.partIndex("chrome"));
        assertEquals(DockStyle.STANDARD, DockStyle.partIndex("standard"));
        assertEquals(DockStyle.STANDARD, DockStyle.partIndex("band"));
        assertEquals(DockStyle.WOOD, DockStyle.partIndex("Wood"));
        assertEquals(DockStyle.PILL, DockStyle.partIndex("pill"));
    }

    @Test
    public void matchDockFollowsTheDockAndAnOwnChoiceWins() {
        DockStyle wood = DockStyle.of("wood", null, null);
        assertEquals(DockStyle.WOOD, wood.topBar());
        assertEquals(DockStyle.WOOD, wood.tiles());
        assertTrue(wood.any());

        DockStyle mixed = DockStyle.of("pill", "wood", "match");
        assertEquals(DockStyle.WOOD, mixed.topBar());
        assertEquals(DockStyle.PILL, mixed.tiles());

        DockStyle standardParts = DockStyle.of("hover", "standard", "standard");
        assertEquals(DockStyle.STANDARD, standardParts.topBar());
        assertEquals(DockStyle.STANDARD, standardParts.tiles());
        assertTrue(standardParts.any());
    }

    @Test
    public void topBarAndTilesWorkWithoutADockStyle() {
        DockStyle d = DockStyle.of(null, "paper", "hover");
        assertEquals(DockStyle.STANDARD, d.dock);
        assertEquals(DockStyle.PAPER, d.topBar());
        assertEquals(DockStyle.HOVER, d.tiles());
        assertTrue(d.any());
        assertEquals(0, d.tickMs(true, true));
    }

    @Test
    public void settingsRowsRoundTrip() {
        assertEquals(DockStyle.PART_VALUES.length, DockStyle.PART_NAMES.length);
        assertEquals(DockStyle.DOCK_VALUES.length, DockStyle.DOCK_NAMES.length);
        // the defaults remove the key, so leaving a style restores exactly what was there before
        assertNull(DockStyle.partValue(0));
        assertNull(DockStyle.dockValue(0));
        for (int row = 1; row < DockStyle.PART_VALUES.length; row++) {
            assertEquals(row, DockStyle.partRow(DockStyle.partIndex(DockStyle.partValue(row))));
        }
        for (int row = 1; row < DockStyle.DOCK_VALUES.length; row++) {
            assertEquals(row, DockStyle.dockIndex(DockStyle.dockValue(row)));
        }
        assertEquals(0, DockStyle.partRow(DockStyle.MATCH));
    }

    @Test
    public void onlyTheHoverPlatformAnimatesAndOnlyWhenAllowed() {
        DockStyle hover = DockStyle.of("hover", null, null);
        assertEquals(50, hover.tickMs(true, true));
        assertEquals(0, hover.tickMs(true, false));
        assertEquals(0, hover.tickMs(false, true));
        assertEquals(0, DockStyle.of("wood", null, null).tickMs(true, true));
    }

    @Test
    public void tileLookPoses() {
        assertEquals(18f, TileLook.restTiltX(DockStyle.WOOD), 0f);
        assertEquals(6f, TileLook.focusTiltX(DockStyle.WOOD), 0f);
        assertEquals(1f, TileLook.focusScale(DockStyle.PILL), 0f);
        assertEquals(0f, TileLook.liftPx(DockStyle.PILL), 0f);
        assertEquals(-4f, TileLook.restTurn(DockStyle.PAPER, 0), 0f);
        assertEquals(4f, TileLook.restTurn(DockStyle.PAPER, 3), 0f);
        assertEquals(0f, TileLook.restTurn(DockStyle.WOOD, 3), 0f);
        assertTrue(TileLook.peels(3));
        assertFalse(TileLook.peels(2));
    }

    @Test
    public void bigClockGetsRoomAndPillBecomesCard() {
        // short (digital) clock: the style's own padding
        assertArrayEquals(new int[]{40, 24, 40, 24}, TopBarStyle.fitPadding(DockStyle.WOOD, 1f, 100));
        // tall analog dial: margins grow with it
        int[] big = TopBarStyle.fitPadding(DockStyle.WOOD, 1f, 320);
        assertEquals(40, big[0]);
        assertEquals(29, big[1]);
        assertEquals(58, TopBarStyle.fitPadding(DockStyle.WOOD, 1f, 480)[0]);
        assertEquals(40f, TopBarStyle.pillRadius(1f, 80f), 0f);
        assertTrue(TopBarStyle.pillRadius(1f, 380f) < 190f);
    }
}
