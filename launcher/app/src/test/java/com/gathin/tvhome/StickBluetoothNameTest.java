package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class StickBluetoothNameTest {
    @Test public void restoresOnlyTheKnownFactoryResetAndKeepsCustomAdapters() {
        assertTrue(StickBluetoothName.shouldRestore("MiTVStick", "TV Salón"));
        for (String name : new String[]{null, "", "Mi TV Stick", "mitvstick", "TV Salón", "Mi audio"})
            assertFalse(StickBluetoothName.shouldRestore(name, "TV Salón"));
    }

    @Test public void ignoresMissingNamesControlCharactersAndRedundantWrites() {
        for (String name : new String[]{null, "", "  ", "null", "Sala\nTV", "TV\u0000", "MiTVStick"})
            assertFalse(StickBluetoothName.shouldRestore("MiTVStick", name));
    }

    @Test public void checksTheBluetoothLimitInUtf8Bytes() {
        assertTrue(StickBluetoothName.shouldRestore("MiTVStick", "á".repeat(124)));
        assertFalse(StickBluetoothName.shouldRestore("MiTVStick", "á".repeat(124) + "a"));
    }
}
