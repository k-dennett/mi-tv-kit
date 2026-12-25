package com.gathin.tvhome;

import android.bluetooth.BluetoothDevice;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GoBatteryTest {
    @Test public void dualModeCanTryBothTransportsOnce() {
        assertEquals(BluetoothDevice.TRANSPORT_LE,
                GoBattery.firstTransport(BluetoothDevice.DEVICE_TYPE_DUAL));
        assertEquals(BluetoothDevice.TRANSPORT_BREDR,
                GoBattery.nextTransport(BluetoothDevice.DEVICE_TYPE_DUAL, BluetoothDevice.TRANSPORT_LE));
        assertEquals(BluetoothDevice.TRANSPORT_AUTO,
                GoBattery.nextTransport(BluetoothDevice.DEVICE_TYPE_DUAL, BluetoothDevice.TRANSPORT_BREDR));
    }

    @Test public void singleModeUsesOnlyItsOwnTransport() {
        assertEquals(BluetoothDevice.TRANSPORT_LE,
                GoBattery.firstTransport(BluetoothDevice.DEVICE_TYPE_LE));
        assertEquals(BluetoothDevice.TRANSPORT_BREDR,
                GoBattery.firstTransport(BluetoothDevice.DEVICE_TYPE_CLASSIC));
        assertEquals(BluetoothDevice.TRANSPORT_AUTO,
                GoBattery.nextTransport(BluetoothDevice.DEVICE_TYPE_LE, BluetoothDevice.TRANSPORT_LE));
        assertEquals(BluetoothDevice.TRANSPORT_AUTO,
                GoBattery.firstTransport(BluetoothDevice.DEVICE_TYPE_UNKNOWN));
    }

    @Test public void batteryLevelRequiresExactlyOneValidPercentageByte() {
        assertEquals(0, GoBattery.decodeLevel(new byte[]{0}));
        assertEquals(67, GoBattery.decodeLevel(new byte[]{67}));
        assertEquals(100, GoBattery.decodeLevel(new byte[]{100}));
        assertEquals(-1, GoBattery.decodeLevel(new byte[]{101}));
        assertEquals(-1, GoBattery.decodeLevel(new byte[]{(byte) 0xff}));
        assertEquals(-1, GoBattery.decodeLevel(new byte[]{67, 1}));
        assertEquals(-1, GoBattery.decodeLevel(new byte[0]));
        assertEquals(-1, GoBattery.decodeLevel(null));
    }
}
