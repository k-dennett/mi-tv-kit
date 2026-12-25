package com.gathin.tvhome;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class BluetoothNoticeTest {
    @Test public void audioNoticesIgnoreTemporaryLinksForBatteryData() {
        assertEquals(Boolean.TRUE, KitAlerts.accessoryLink(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                true, BluetoothProfile.STATE_CONNECTED));
        assertNull(KitAlerts.accessoryLink(BluetoothDevice.ACTION_ACL_CONNECTED, true, -1));
        assertNull(KitAlerts.accessoryLink(BluetoothDevice.ACTION_ACL_DISCONNECTED, true, -1));
        assertEquals(Boolean.FALSE, KitAlerts.accessoryLink(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                true, BluetoothProfile.STATE_DISCONNECTED));
    }

    @Test public void profileTransitionsDoNotTriggerNoticesWhileConnectingOrDisconnecting() {
        assertNull(KitAlerts.accessoryLink(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                true, BluetoothProfile.STATE_CONNECTING));
        assertNull(KitAlerts.accessoryLink(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                true, BluetoothProfile.STATE_DISCONNECTING));
    }

    @Test public void otherAccessoriesStillUseTheirBluetoothLink() {
        assertEquals(Boolean.TRUE, KitAlerts.accessoryLink(BluetoothDevice.ACTION_ACL_CONNECTED, false, -1));
        assertEquals(Boolean.FALSE, KitAlerts.accessoryLink(BluetoothDevice.ACTION_ACL_DISCONNECTED, false, -1));
    }
}
