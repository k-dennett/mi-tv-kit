package com.gathin.tvhome;

import android.bluetooth.BluetoothDevice;

import org.junit.Test;

import static android.bluetooth.BluetoothProfile.STATE_CONNECTED;
import static android.bluetooth.BluetoothProfile.STATE_CONNECTING;
import static android.bluetooth.BluetoothProfile.STATE_DISCONNECTED;
import static android.bluetooth.BluetoothProfile.STATE_DISCONNECTING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class BluetoothNoticeTest {
    private static final String HEADSET = "FreeClip 2";
    private final NoticeBatch batch = new NoticeBatch();

    private void audio(int previous, int state) {
        Boolean up = KitAlerts.audioLink(batch, 1, previous, state);
        if (up != null) batch.link(1, HEADSET, up);
    }

    private void remote(String action) {
        Boolean up = KitAlerts.accessoryLink(action, false);
        if (up != null) batch.link(2, "Mando", up);
    }

    @Test public void failedAutomaticConnectionAtBootDoesNotHideTheRemote() {
        audio(STATE_DISCONNECTED, STATE_CONNECTING);
        remote(BluetoothDevice.ACTION_ACL_CONNECTED);
        audio(STATE_CONNECTING, STATE_DISCONNECTED);
        assertEquals("Mando conectado", batch.drain(true));
        remote(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        assertEquals("Mando desconectado", batch.drain(true));
    }

    @Test public void firstOfflineReportIsSilentEvenIfRepeated() {
        audio(-1, STATE_DISCONNECTED);
        audio(-1, STATE_DISCONNECTED);
        remote(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        assertNull(batch.drain(true));
        audio(STATE_CONNECTING, STATE_CONNECTED);
        assertEquals("FreeClip 2 conectado", batch.drain(true));
        audio(-1, STATE_DISCONNECTED);
        assertEquals("FreeClip 2 desconectado", batch.drain(true));
    }

    @Test public void standbyDropsPendingAndStaleLinksButKeepsNewConnections() {
        batch.seed(1, true);
        remote(BluetoothDevice.ACTION_ACL_CONNECTED);
        batch.resetLinks();
        audio(-1, STATE_DISCONNECTED);
        assertNull(batch.drain(true));
        remote(BluetoothDevice.ACTION_ACL_CONNECTED);
        assertEquals("Mando conectado", batch.drain(true));
    }

    @Test public void aFailedRetryDoesNotCountAsLossEvenWithStaleState() {
        batch.seed(1, true);
        audio(STATE_CONNECTING, STATE_DISCONNECTED);
        assertNull(batch.drain(true));
        audio(STATE_CONNECTING, STATE_CONNECTED);
        assertEquals("FreeClip 2 conectado", batch.drain(true));
    }

    @Test public void aHeadsetThatStayedConnectedThroughStandbyCanStillReportLoss() {
        batch.resetLinks();
        audio(STATE_CONNECTED, STATE_DISCONNECTING);
        assertNull(batch.drain(true));
        audio(STATE_DISCONNECTING, STATE_DISCONNECTED);
        assertEquals("FreeClip 2 desconectado", batch.drain(true));
        batch.resetLinks();
        audio(STATE_CONNECTED, STATE_DISCONNECTED);
        audio(STATE_CONNECTED, STATE_DISCONNECTED);
        assertEquals("FreeClip 2 desconectado", batch.drain(true));
        audio(STATE_CONNECTED, STATE_DISCONNECTED);
        assertNull(batch.drain(true));
    }

    @Test public void aFailedRetryPreservesTheRealLossAndTheUsersChoice() {
        batch.seed(1, true);
        audio(STATE_CONNECTED, STATE_DISCONNECTED);
        audio(STATE_CONNECTING, STATE_DISCONNECTED);
        assertEquals("FreeClip 2 desconectado", batch.drain(true));
        batch.seed(1, true);
        audio(STATE_CONNECTED, STATE_DISCONNECTED);
        assertNull(batch.drain(false));
    }

    @Test public void audioNoticesIgnoreTemporaryLinksForBatteryData() {
        audio(STATE_CONNECTING, STATE_CONNECTED);
        assertEquals("FreeClip 2 conectado", batch.drain(true));
        assertNull(KitAlerts.accessoryLink(BluetoothDevice.ACTION_ACL_CONNECTED, true));
        assertNull(KitAlerts.accessoryLink(BluetoothDevice.ACTION_ACL_DISCONNECTED, true));
        audio(STATE_CONNECTED, STATE_DISCONNECTED);
        assertEquals("FreeClip 2 desconectado", batch.drain(true));
    }
}
