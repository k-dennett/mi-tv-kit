package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.UUID;

/** Battery-only protocol documented for the HUAWEI FreeClip 2 (BTFT0027).
 * https://github.com/silverpoetry/HyperEars/blob/main/docs/huawei-freebuds-protocol.md */
final class GoHuaweiBattery {
    private static final UUID SERIAL_PORT = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private static final int MARKER = 0x5a;
    private static final int BATTERY_REQUEST = 0x0108;
    private static final int BATTERY_REPORT = 0x0127;
    private static final int MAX_BODY_SIZE = 256;

    private GoHuaweiBattery() {}

    @SuppressLint("MissingPermission") // GoBluetooth.connected restricts both socket operations to Android 9.
    static BluetoothSocket open(BluetoothDevice device) throws IOException {
        String name = device.getName();
        if (!"HUAWEI FreeClip 2".equalsIgnoreCase(name) && !"FreeClip 2".equalsIgnoreCase(name)) return null;
        return device.createRfcommSocketToServiceRecord(SERIAL_PORT);
    }

    @SuppressLint("MissingPermission") static int read(BluetoothSocket channel) throws IOException {
        channel.connect();
        channel.getOutputStream().write(request());
        DataInputStream input = new DataInputStream(channel.getInputStream());
        // Other valid messages can arrive first. The caller bounds the socket lifetime.
        for (int i = 0; i < 8; ++i) {
            byte[] frame = readFrame(input);
            if (frame == null) return -1;
            int percent = batteryLevel(frame);
            if (percent >= 0) return percent;
        }
        return -1;
    }

    static byte[] request() {
        byte[] frame = {MARKER, 0, 9, 0, 1, 8, 1, 0, 2, 0, 3, 0, 0, 0};
        int checksum = crc16(frame, frame.length - 2);
        frame[frame.length - 2] = (byte) (checksum >>> 8);
        frame[frame.length - 1] = (byte) checksum;
        return frame;
    }

    private static byte[] readFrame(DataInputStream input) throws IOException {
        if (input.readUnsignedByte() != MARKER) return null;
        int body = input.readUnsignedShort();
        if (body < 3 || body > MAX_BODY_SIZE) return null;
        byte[] frame = new byte[body + 5];
        frame[0] = MARKER;
        frame[1] = (byte) (body >>> 8);
        frame[2] = (byte) body;
        input.readFully(frame, 3, body + 2);
        return frame;
    }

    static int batteryLevel(byte[] frame) {
        if (frame.length < 8 || frame[0] != MARKER || frame[3] != 0) return -1;
        int body = unsigned16(frame, 1);
        int end = frame.length - 2;
        if (body > MAX_BODY_SIZE || body + 5 != frame.length || crc16(frame, end) != unsigned16(frame, end))
            return -1;
        int command = unsigned16(frame, 4);
        if (command != BATTERY_REQUEST && command != BATTERY_REPORT) return -1;
        int percent = -1;
        for (int p = 6; p < end; ) {
            if (p + 2 > end) return -1;
            int field = Byte.toUnsignedInt(frame[p++]);
            int size = Byte.toUnsignedInt(frame[p++]);
            if (p + size > end) return -1;
            if (field == 1) {
                if (size != 1 || percent != -1) return -1;
                percent = Byte.toUnsignedInt(frame[p]);
                if (!GoBluetooth.valid(percent)) return -1;
            }
            p += size;
        }
        return percent;
    }

    private static int unsigned16(byte[] bytes, int offset) {
        return (Byte.toUnsignedInt(bytes[offset]) << 8) | Byte.toUnsignedInt(bytes[offset + 1]);
    }

    private static int crc16(byte[] bytes, int end) {
        int crc = 0;
        for (int i = 0; i < end; ++i) {
            crc ^= Byte.toUnsignedInt(bytes[i]) << 8;
            for (int bit = 0; bit < 8; ++bit) {
                crc = ((crc << 1) ^ ((crc & 0x8000) == 0 ? 0 : 0x1021)) & 0xffff;
            }
        }
        return crc;
    }
}
