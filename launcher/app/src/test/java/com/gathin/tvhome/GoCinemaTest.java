package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.*;

public class GoCinemaTest {
    @Test public void automaticHoursAndStoredModesStillMatch() {
        for (int hour = 0; hour < 24; hour++) {
            assertEquals(hour < 7 || hour >= 19, GoCinema.active(0, hour));
            assertTrue(GoCinema.active(1, hour));
            assertFalse(GoCinema.active(2, hour));
        }
    }

    @Test public void screenSaverAlwaysSuppressesTheHomeShade() {
        for (int mode = 0; mode < 3; mode++) {
            for (int hour = 0; hour < 24; hour++) {
                boolean on = GoCinema.active(mode, hour);
                for (int level : new int[]{26, 45, 60}) {
                    assertEquals(0, GoCinema.alpha(on, true, level));
                    assertEquals(on, GoCinema.alpha(on, false, level) > 0);
                }
            }
        }
    }

    @Test public void levelsIncludeOriginalAndDoNotBlackOutHome() {
        assertEquals(66, GoCinema.alpha(true, false, 26));
        assertEquals(115, GoCinema.alpha(true, false, 45));
        assertEquals(153, GoCinema.alpha(true, false, 60));
        for (int invalid : new int[]{-1, 0, 99, 100, Integer.MAX_VALUE}) {
            assertEquals(45, GoCinema.selectedStrength(1, invalid));
        }
    }

    @Test public void zeroDisablesShadingEvenWithAnOldStrengthSaved() {
        for (int level : new int[]{0, 26, 45, 60, 99}) {
            assertEquals(0, GoCinema.selectedStrength(2, level));
        }
        for (int mode = 0; mode < 3; mode++) {
            assertEquals(2, GoCinema.modeForStrength(mode, 0));
            assertEquals(0, GoCinema.alpha(true, false, 0));
            assertEquals(0, GoCinema.alpha(true, true, 0));
        }
    }

    @Test public void allFourLevelsAreReachableWithOneButton() {
        assertEquals(26, GoCinema.nextStrength(0));
        assertEquals(45, GoCinema.nextStrength(26));
        assertEquals(60, GoCinema.nextStrength(45));
        assertEquals(0, GoCinema.nextStrength(60));
    }

    @Test public void selectingANonzeroLevelPreservesAutomaticModeOrTurnsOnCinema() {
        for (int level : new int[]{26, 45, 60}) {
            assertEquals(0, GoCinema.modeForStrength(0, level));
            assertEquals(1, GoCinema.modeForStrength(1, level));
            assertEquals(1, GoCinema.modeForStrength(2, level));
        }
    }
}
