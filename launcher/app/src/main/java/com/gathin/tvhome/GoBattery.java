package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Read the standard Battery Service once, only for existing LE links in the open dialog.
 * Serialized on the main handler, no discovery of nearby devices, writes or subscriptions. */
@SuppressLint("MissingPermission") // Pie only, uses the existing basic BLUETOOTH permission.
@SuppressWarnings("deprecation")
final class GoBattery extends BluetoothGattCallback {
    private static final UUID SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Map.Entry<Integer, BluetoothDevice>> queue;
    private final Runnable timeout = () -> finish(-1);
    private BiConsumer<Integer, Integer> result;
    private BluetoothGatt current;
    private int row;

    GoBattery(Context context, Map<Integer, BluetoothDevice> missing, BiConsumer<Integer, Integer> result) {
        app = context.getApplicationContext();
        queue = new ArrayDeque<>(missing.entrySet());
        this.result = result;
    }

    private boolean connectedLe(BluetoothDevice device) throws ReflectiveOperationException {
        int type = device.getType();
        if (type == BluetoothDevice.DEVICE_TYPE_DUAL) {
            // A dual-mode headset may be connected only over classic Bluetooth.
            BluetoothManager manager = app.getSystemService(BluetoothManager.class);
            if (manager == null || manager.getConnectionState(device, BluetoothProfile.GATT)
                    != BluetoothProfile.STATE_CONNECTED) return false;
        } else if (type != BluetoothDevice.DEVICE_TYPE_LE) return false;
        return device.getBondState() == BluetoothDevice.BOND_BONDED
                && Boolean.TRUE.equals(BluetoothDevice.class.getMethod("isConnected").invoke(device));
    }

    void start() {
        while (result != null && current == null && !queue.isEmpty()) {
            Map.Entry<Integer, BluetoothDevice> next = queue.removeFirst();
            BluetoothDevice device = next.getValue();
            try {
                if (!connectedLe(device)) continue;
                row = next.getKey();
                current = device.connectGatt(app, false, this, BluetoothDevice.TRANSPORT_LE,
                        BluetoothDevice.PHY_LE_1M_MASK, main);
                if (current != null) main.postDelayed(timeout, 4000);
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                release();
            }
        }
        if (current == null) result = null;
    }

    private void release() {
        main.removeCallbacks(timeout);
        BluetoothGatt client = current;
        current = null;
        // Release our GATT client only. The system keeps its input connection.
        if (client != null) {
            try { client.close(); } catch (RuntimeException ignored) { }
        }
    }

    void cancel() {
        result = null;
        queue.clear();
        release();
    }

    private void finish(int level) {
        release();
        if (result != null && GoBluetooth.valid(level)) result.accept(row, level);
        start();
    }

    @Override public void onConnectionStateChange(BluetoothGatt client, int status, int state) {
        if (client != current) return;
        try {
            if (status == BluetoothGatt.GATT_SUCCESS && state == BluetoothProfile.STATE_CONNECTED
                    && client.discoverServices()) return;
        } catch (RuntimeException ignored) { }
        finish(-1);
    }

    @Override public void onServicesDiscovered(BluetoothGatt client, int status) {
        if (client != current) return;
        try {
            BluetoothGattService service = status == BluetoothGatt.GATT_SUCCESS ? client.getService(SERVICE) : null;
            BluetoothGattCharacteristic c = service == null ? null : service.getCharacteristic(LEVEL);
            if (c != null && (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) != 0
                    && client.readCharacteristic(c)) return;
        } catch (RuntimeException ignored) { }
        finish(-1);
    }

    @Override public void onCharacteristicRead(BluetoothGatt client, BluetoothGattCharacteristic c, int status) {
        if (client != current) return;
        Integer level = null;
        try {
            if (status == BluetoothGatt.GATT_SUCCESS && LEVEL.equals(c.getUuid())) {
                level = c.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT8, 0);
            }
        } catch (RuntimeException ignored) { }
        finish(level == null ? -1 : level);
    }
}
