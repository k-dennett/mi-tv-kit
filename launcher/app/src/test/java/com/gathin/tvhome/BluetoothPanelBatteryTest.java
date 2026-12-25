package com.gathin.tvhome;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class BluetoothPanelBatteryTest {
    private static final String UNAVAILABLE = "Batería no disponible";

    @Test public void showsOnlyTheNameUntilTheReadFinishes() {
        List<String> names = List.of("Bose");
        assertEquals(names, QuickSettingsPanel.describeBatteryRows(names, Map.of(), null));
        assertEquals(List.of("Bose · Batería no disponible"),
                QuickSettingsPanel.describeBatteryRows(names, Map.of(), UNAVAILABLE));
    }

    @Test public void showsValidReadingsWithoutRepeatedUnavailableLabels() {
        List<String> names = List.of("Bose", "FreeClip · 70 %", "Mando · 15 %", "Teclado");
        assertEquals(List.of("Bose", "FreeClip · 70 %", "Mando · 15 % · Batería baja", "Teclado"),
                QuickSettingsPanel.describeBatteryRows(names, Map.of(1, 70, 2, 15), UNAVAILABLE));
    }
}
