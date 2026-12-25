package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class GoHuaweiBatteryTest {
    @Test public void requestOnlyAsksForBatteryFields() {
        assertArrayEquals(hex("5a0009000108010002000300fbb9"), GoHuaweiBattery.request());
    }

    @Test public void acceptsTheGlobalLevelAndRejectsInvalidFrames() {
        assertEquals(75, GoHuaweiBattery.batteryLevel(hex("5a000600010801014b90a6")));
        assertEquals(-1, GoHuaweiBattery.batteryLevel(hex("5a000600010801014b90a7")));
        assertEquals(-1, GoHuaweiBattery.batteryLevel(hex("5a0006000127010165b6aa")));
        assertEquals(-1, GoHuaweiBattery.batteryLevel(hex("5a000700010801014b024228")));
        assertEquals(-1, GoHuaweiBattery.batteryLevel(hex("5a000900010801014b01015a66ee")));
    }

    private static byte[] hex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; ++i) {
            bytes[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }
}
