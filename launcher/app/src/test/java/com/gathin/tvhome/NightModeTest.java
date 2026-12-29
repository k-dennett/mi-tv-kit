package com.gathin.tvhome;

import org.junit.Test;

import java.time.ZonedDateTime;

import static org.junit.Assert.*;

public class NightModeTest {
    private static final ZonedDateTime DAY = ZonedDateTime.parse("2026-12-19T12:00:00-03:00");

    @Test public void untrustedClockSkipsOnlyAutoAndStartsNoSchedule() {
        for (int hour = 0; hour < 24; hour++) {
            ZonedDateTime boot = DAY.withYear(1970).withHour(hour);
            assertFalse(NightMode.active(0, boot));
            assertTrue(NightMode.active(1, boot));
            assertFalse(NightMode.active(2, boot));
            assertEquals(0, NightMode.nextBoundary(boot));
        }
        assertTrue(NightMode.active(0, DAY.withHour(19)));
        assertFalse(NightMode.active(0, DAY.withHour(7)));
    }

    @Test public void scheduleChangesAtLocalSevenAndNineteen() {
        java.time.ZonedDateTime t = java.time.ZonedDateTime.parse("2026-12-19T06:59:59.900-03:00");
        assertEquals(100, NightMode.nextBoundary(t));
        assertEquals(12 * 3600000L, NightMode.nextBoundary(t.plusNanos(100_000_000)));
        assertEquals(100, NightMode.nextBoundary(t.plusHours(12)));
        assertEquals(8 * 3600000L, NightMode.nextBoundary(t.withHour(23).withMinute(0).withSecond(0).withNano(0)));
    }

    @Test public void scheduleHandlesClockChanges() {
        java.time.ZonedDateTime t = java.time.ZonedDateTime.parse("2026-03-28T19:00:00+01:00[Europe/Madrid]");
        assertEquals(11 * 3600000L, NightMode.nextBoundary(t));
    }

    @Test public void automaticHoursAndStoredModesStillMatch() {
        for (int hour = 0; hour < 24; hour++) {
            assertEquals(hour < 7 || hour >= 19, NightMode.active(0, DAY.withHour(hour)));
            assertTrue(NightMode.active(1, DAY.withHour(hour)));
            assertFalse(NightMode.active(2, DAY.withHour(hour)));
        }
    }

    @Test public void screenSaverAlwaysSuppressesTheHomeShade() {
        for (int mode = 0; mode < 3; mode++) {
            for (int hour = 0; hour < 24; hour++) {
                boolean on = NightMode.active(mode, DAY.withHour(hour));
                for (int level : new int[]{26, 45, 60}) {
                    assertEquals(0, NightMode.alpha(on, true, level));
                    assertEquals(on, NightMode.alpha(on, false, level) > 0);
                }
            }
        }
    }

    @Test public void levelsIncludeOriginalAndDoNotBlackOutHome() {
        assertEquals(66, NightMode.alpha(true, false, 26));
        assertEquals(115, NightMode.alpha(true, false, 45));
        assertEquals(153, NightMode.alpha(true, false, 60));
        for (int invalid : new int[]{-1, 0, 99, 100, Integer.MAX_VALUE}) {
            assertEquals(45, NightMode.selectedStrength(1, invalid));
        }
    }

    @Test public void zeroDisablesShadingEvenWithAnOldStrengthSaved() {
        for (int level : new int[]{0, 26, 45, 60, 99}) {
            assertEquals(0, NightMode.selectedStrength(2, level));
        }
        for (int mode = 0; mode < 3; mode++) {
            assertEquals(2, NightMode.modeForStrength(mode, 0));
            assertEquals(0, NightMode.alpha(true, false, 0));
            assertEquals(0, NightMode.alpha(true, true, 0));
        }
    }

    @Test public void allFourLevelsAreReachableWithOneButton() {
        assertEquals(26, NightMode.nextStrength(0));
        assertEquals(45, NightMode.nextStrength(26));
        assertEquals(60, NightMode.nextStrength(45));
        assertEquals(0, NightMode.nextStrength(60));
    }

    @Test public void selectingANonzeroLevelPreservesAutomaticModeOrTurnsOnCinema() {
        for (int level : new int[]{26, 45, 60}) {
            assertEquals(0, NightMode.modeForStrength(0, level));
            assertEquals(1, NightMode.modeForStrength(1, level));
            assertEquals(1, NightMode.modeForStrength(2, level));
        }
    }
}
