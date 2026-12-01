package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ChoicesTest {
    @Test
    public void exactMatchWins() {
        assertEquals(1, Choices.nearestIndex(new Object[]{"left", "center"}, "center", 0));
        assertEquals(2, Choices.nearestIndex(new Object[]{0, 25, 50}, 50, 0));
    }

    @Test
    public void numbersSnapToTheNearestChoice() {
        assertEquals(3, Choices.nearestIndex(new Object[]{0, 25, 35, 50, 75}, 60, 0));   // hero art 60 → 50%
        assertEquals(3, Choices.nearestIndex(new int[]{30, 50, 70, 100}, 90, 0));          // opacity 90 → 100%
        assertEquals(2, Choices.nearestIndex(new int[]{5, 15, 30, 60}, 30, 0));           // "Your pictures" every 30 min
    }

    @Test
    public void unknownTextFallsBack() {
        assertEquals(1, Choices.nearestIndex(new Object[]{"radial", "horizon"}, "spiral", 1));
        assertEquals(0, Choices.nearestIndex(new Object[]{"a", "b"}, null, 0));
    }
}
