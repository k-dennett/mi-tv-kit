package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** On-demand battery reads for connected, bonded accessories on Android 9. */
@SuppressLint("MissingPermission")
@SuppressWarnings("deprecation")
final class GoBattery extends BluetoothGattCallback {
    private static final UUID SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private static final int TIMEOUT_MS = 4_000;
    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<BluetoothDevice> pending = new ArrayDeque<>();
    private final Set<BluetoothDevice> attempted = new HashSet<>();
    private final ArrayDeque<BluetoothGattCharacteristic> characteristics = new ArrayDeque<>();
    private final BiConsumer<BluetoothDevice, Reading> result; // null reading means the attempt finished without a level
    private final Runnable timeout = this::tryNextTransport;
    private final Runnable serialTimeout = () -> finishSerial(-1);
    private BluetoothDevice device;
    private BluetoothGatt current;
    private BluetoothSocket serial;
    private int transport;
    private int count;
    private int lowest;

    static final class Reading {
        final int percent;
        final boolean multiple;

        Reading(int percent, boolean multiple) {
            this.percent = percent;
            this.multiple = multiple;
        }
    }

    GoBattery(Context context, BiConsumer<BluetoothDevice, Reading> result) {
        app = context.getApplicationContext();
        this.result = result;
    }

    static int firstTransport(int type) {
        if (type == BluetoothDevice.DEVICE_TYPE_LE || type == BluetoothDevice.DEVICE_TYPE_DUAL)
            return BluetoothDevice.TRANSPORT_LE;
        if (type == BluetoothDevice.DEVICE_TYPE_CLASSIC) return BluetoothDevice.TRANSPORT_BREDR;
        return BluetoothDevice.TRANSPORT_AUTO;
    }

    static int nextTransport(int type, int previous) {
        return type == BluetoothDevice.DEVICE_TYPE_DUAL && previous == BluetoothDevice.TRANSPORT_LE
                ? BluetoothDevice.TRANSPORT_BREDR : BluetoothDevice.TRANSPORT_AUTO;
    }

    static int decodeLevel(byte[] value) {
        if (value == null || value.length != 1) return -1;
        int percent = Byte.toUnsignedInt(value[0]);
        return GoBluetooth.valid(percent) ? percent : -1;
    }

    void read(Collection<BluetoothDevice> devices) {
        attempted.retainAll(devices);
        pending.retainAll(devices);
        for (BluetoothDevice candidate : devices) {
            if (attempted.add(candidate) && !candidate.equals(device)) pending.add(candidate);
        }
        if (current == null && serial == null) startNext();
    }

    private static boolean eligible(BluetoothDevice device) {
        try {
            return device.getBondState() == BluetoothDevice.BOND_BONDED && GoBluetooth.connected(device);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private void startNext() {
        while ((device = pending.poll()) != null) {
            try {
                if (eligible(device)) {
                    transport = firstTransport(device.getType());
                    if (transport != BluetoothDevice.TRANSPORT_AUTO
                            && (open() || openAlternative() || openSerial())) return;
                }
            } catch (RuntimeException unavailable) { }
            result.accept(device, null);
        }
    }

    private boolean open() {
        try {
            // A GATT client uses the very same bonded identity. Never infer a
            // second device's identity from its name or call a pairing API.
            current = device.connectGatt(app, false, this, transport, BluetoothDevice.PHY_LE_1M_MASK, main);
            if (current == null) return false;
            main.postDelayed(timeout, TIMEOUT_MS);
            return true;
        } catch (RuntimeException unavailable) {
            release();
            return false;
        }
    }

    private void tryNextTransport() {
        release();
        if (!openAlternative() && !openSerial()) complete(null);
    }

    private boolean openAlternative() {
        try {
            transport = nextTransport(device.getType(), transport);
            return transport != BluetoothDevice.TRANSPORT_AUTO && eligible(device) && open();
        } catch (RuntimeException unavailable) { }
        return false;
    }

    private boolean openSerial() {
        try {
            if (!eligible(device)) return false;
            BluetoothSocket channel = GoHuaweiBattery.open(device);
            if (channel == null) return false;
            serial = channel;
            main.postDelayed(serialTimeout, TIMEOUT_MS);
            // RFCOMM I/O blocks. Close the socket on timeout or when the panel closes.
            new Thread(() -> {
                int percent = -1;
                try { percent = GoHuaweiBattery.read(channel); }
                catch (IOException | RuntimeException unavailable) { }
                int value = percent;
                main.post(() -> {
                    if (serial == channel) finishSerial(value);
                });
            }, "TVHome-battery").start();
            return true;
        } catch (IOException | RuntimeException unavailable) {
            closeSerial();
            return false;
        }
    }

    private void finishSerial(int percent) {
        closeSerial();
        complete(GoBluetooth.valid(percent) && eligible(device) ? new Reading(percent, false) : null);
    }

    private void complete(Reading reading) {
        result.accept(device, reading);
        startNext();
    }

    private void closeSerial() {
        main.removeCallbacks(serialTimeout);
        BluetoothSocket channel = serial;
        serial = null;
        if (channel != null) {
            try { channel.close(); } catch (IOException | RuntimeException ignored) { }
        }
    }

    private void release() {
        main.removeCallbacks(timeout);
        characteristics.clear();
        BluetoothGatt client = current;
        current = null;
        // Release only our client, leaving other clients and profiles alone.
        if (client != null) {
            try { client.close(); } catch (RuntimeException ignored) { }
        }
    }

    void cancel() {
        pending.clear();
        attempted.clear();
        release();
        closeSerial();
        device = null;
    }

    @Override public void onConnectionStateChange(BluetoothGatt client, int status, int state) {
        if (client != current) return;
        try {
            if (status == BluetoothGatt.GATT_SUCCESS && state == BluetoothProfile.STATE_CONNECTED
                    && eligible(device) && client.discoverServices()) return;
        } catch (RuntimeException ignored) { }
        tryNextTransport();
    }

    @Override public void onServicesDiscovered(BluetoothGatt client, int status) {
        if (client != current) return;
        try {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                for (BluetoothGattService service : client.getServices()) {
                    if (!SERVICE.equals(service.getUuid())) continue;
                    BluetoothGattCharacteristic level = service.getCharacteristic(LEVEL);
                    if (level == null || (level.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) == 0) {
                        tryNextTransport();
                        return;
                    }
                    characteristics.add(level);
                }
                count = characteristics.size();
                lowest = 100;
                if (count > 0 && client.readCharacteristic(characteristics.peek())) return;
            }
        } catch (RuntimeException ignored) { }
        tryNextTransport();
    }

    @Override public void onCharacteristicRead(BluetoothGatt client, BluetoothGattCharacteristic c, int status) {
        if (client != current || c != characteristics.peek()) return;
        Reading reading = null;
        try {
            int level = status == BluetoothGatt.GATT_SUCCESS ? decodeLevel(c.getValue()) : -1;
            if (level >= 0 && eligible(device)) {
                lowest = Math.min(lowest, level);
                characteristics.remove();
                if (characteristics.isEmpty()) {
                    reading = new Reading(lowest, count > 1);
                } else if (client.readCharacteristic(characteristics.peek())) {
                    return;
                }
            }
        } catch (RuntimeException ignored) { }
        if (reading != null) {
            release();
            complete(reading);
        } else {
            tryNextTransport();
        }
    }
}
