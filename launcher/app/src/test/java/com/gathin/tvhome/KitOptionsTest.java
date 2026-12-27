package com.gathin.tvhome;

import com.gathin.tvhome.KitOptions.Grid;
import com.gathin.tvhome.KitOptions.Option;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class KitOptionsTest {
    private static final Option[][] GROUPS = {Grid.HEADER, Grid.DISPLAY, Grid.ALERTS};

    @Test public void everySettingHasItsOwnHelpAndOnlyFourSwitchesAffectAlerts() {
        Set<String> explanations = new HashSet<>();
        Set<String> alerts = new HashSet<>();
        int switches = 0;
        for (Option[] group : GROUPS) for (Option option : group) {
            assertFalse(option.help().isBlank());
            assertTrue(explanations.add(option.help()));
            if (!option.night()) ++switches;
            if (option.affectsAlerts()) alerts.add(option.key());
        }
        assertEquals(9, switches);
        assertEquals(Set.of("wifi", "bt", "disconnect", "battery"), alerts);
    }

    @Test public void controlPanelHintsMatchTheThreeLongPressActions() {
        assertEquals(R.string.go_hint_updates, QuickSettingsPanel.controlHint(R.id.controlUpdates));
        assertEquals(R.string.go_hint_wifi, QuickSettingsPanel.controlHint(R.id.controlWifi));
        assertEquals(R.string.go_hint_settings, QuickSettingsPanel.controlHint(R.id.controlSettings));
        assertEquals(R.string.go_hint_cinema, QuickSettingsPanel.controlHint(R.id.controlCinema));
        for (int id : new int[]{R.id.controlBluetooth, R.id.controlMemory, R.id.controlStorage,
                R.id.controlApps, R.id.controlSleep})
            assertEquals(R.string.go_hint_normal, QuickSettingsPanel.controlHint(id));
    }

    @Test public void keepEveryPreferenceOnceAndPairNightControls() {
        Set<String> keys = new HashSet<>();
        for (Option[] group : GROUPS) for (Option option : group) {
            assertTrue(keys.add(option.key()));
            assertFalse(option.label().isEmpty());
        }
        assertEquals(Set.of("device", "tomorrow", "ssid", "seconds", "cinema_mode",
                "cinema_depth", "dim_clock", "wifi", "bt", "disconnect", "battery"), keys);
        assertEquals("cinema_mode", Grid.DISPLAY[0].key());
        assertEquals("cinema_depth", Grid.DISPLAY[1].key());
        assertTrue(Grid.DISPLAY[0].night());
        assertTrue(Grid.DISPLAY[1].night());
        for (Option option : Grid.ALERTS) assertTrue(option.affectsAlerts());
    }

    @Test public void tvGroupsUseTwoColumnsAndNoHorizontalWrap() {
        Grid grid = Grid.forScreen(960, 1f);
        assertEquals(2, grid.columns());
        for (Option[] group : GROUPS) {
            assertEquals(-1, grid.leftOf(0));
            assertEquals(0, grid.leftOf(1));
            assertEquals(-1, grid.above(1));
            assertEquals(-1, grid.leftOf(2));
            assertEquals(0, grid.above(2));
            if (group.length == 4) {
                assertEquals(2, grid.leftOf(3));
                assertEquals(1, grid.above(3));
            }
        }
    }

    @Test public void largeTextAndNarrowScreensKeepAllOptionsReachable() {
        assertEquals(2, Grid.forScreen(960, 1.3f).columns());
        for (Grid grid : new Grid[]{Grid.forScreen(640, 1f), Grid.forScreen(960, 1.6f)}) {
            assertEquals(1, grid.columns());
            for (Option[] group : GROUPS) for (int i = 0; i < group.length; ++i) {
                assertEquals(-1, grid.leftOf(i));
                assertEquals(i - 1, grid.above(i));
            }
        }
        for (int width : new int[]{360, 640, 720, 960, 1280}) {
            for (float scale : new float[]{0.85f, 1f, 1.3f, 1.6f}) {
                Grid grid = Grid.forScreen(width, scale);
                assertTrue(grid.widthDp() > 0 && grid.widthDp() <= width - 48);
            }
        }
    }
}
