package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.InputDevice;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** A fresh, local list of connected accessories. No discovery, pairing or persistence. */
final class GoBluetooth {
    private GoBluetooth() {}

    private static final Pattern ADDRESS = Pattern.compile(
            "(?i)(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}|[0-9a-f]{12}");

    static void read(Context ctx, Consumer<List<String>> done) {
        readWithLevels(ctx, (names, missing) -> done.accept(names));
    }

    static void readWithLevels(Context ctx, BiConsumer<List<String>, Map<Integer, BluetoothDevice>> done) {
        readForPanel(ctx, (names, missing, reported, offline) -> done.accept(names, missing));
    }

    interface Report {
        void accept(List<String> names, Map<Integer, BluetoothDevice> missing, Map<Integer, Integer> reported, List<String> offline);
    }

    static void readForPanel(Context ctx, Report done) {
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            Map<Integer, BluetoothDevice> missing = new LinkedHashMap<>();
            Map<Integer, Integer> reported = new LinkedHashMap<>();
            List<String> offline = new ArrayList<>();
            List<String> names = snapshot(app, missing, reported, offline);
            new Handler(Looper.getMainLooper()).post(() -> done.accept(names, missing, reported, offline));
        }, "TVHome-accessories").start();
    }

    static List<String> snapshot(Context app) {
        return snapshot(app, new LinkedHashMap<>(), new LinkedHashMap<>(), new ArrayList<>());
    }

    private static List<String> snapshot(Context app, Map<Integer, BluetoothDevice> missing,
                                         Map<Integer, Integer> reported, List<String> offline) {
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) {
            List<String> active = activeLinks(app, missing, reported, offline);
            if (active != null) {
                Log.d("TVHome-BT", "links " + active.size());
                return active;
            }
            missing.clear();
            reported.clear();
            offline.clear();
        }
        // Older firmware may not expose the per-device link query. Do not substitute
        // the full list of remembered devices. Only use live input, audio and GATT data.
        List<String> names = new ArrayList<>();
        inputs(app, names);
        audio(app, names);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            gatt(app, BluetoothProfile.GATT, names);
            gatt(app, BluetoothProfile.GATT_SERVER, names);
        }
        Log.d("TVHome-BT", "profiles " + names.size());
        return names;
    }

    private static final class Link {
        final BluetoothDevice device;
        final String name;
        Link(BluetoothDevice device, String name) {
            this.device = device;
            this.name = name.isEmpty() ? "Accesorio Bluetooth" : name;
        }
    }

    // Pie's cached level can be missing for HID over BLE. A failed query must never
    // remove the row, stand in for a dead battery or affect another accessory.
    @SuppressLint({"DiscouragedPrivateApi", "SoonBlockedPrivateApi"})
    static int cachedLevel(BluetoothDevice device) {
        try {
            Object value = BluetoothDevice.class.getMethod("getBatteryLevel").invoke(device);
            if (value instanceof Integer && valid((Integer) value)) return (Integer) value;
        } catch (ReflectiveOperationException | RuntimeException ignored) { }
        return -1;
    }

    static boolean connected(BluetoothDevice device) {
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.P) return false;
        try { return Boolean.TRUE.equals(BluetoothDevice.class.getMethod("isConnected").invoke(device)); }
        catch (ReflectiveOperationException | RuntimeException ignored) { return false; }
    }

    static boolean valid(int level) { return level >= 0 && level <= 100; }

    static boolean low(int level) { return valid(level) && level <= 20; }

    static String withLevel(String name, int level) {
        return valid(level) ? name + " · " + level + " %" : name;
    }

    @SuppressLint({"MissingPermission", "DiscouragedPrivateApi", "SoonBlockedPrivateApi"})
    private static List<String> activeLinks(Context app, Map<Integer, BluetoothDevice> missing,
                                            Map<Integer, Integer> reported, List<String> offline) {
        try {
            BluetoothManager manager = app.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) return null;
            List<String> names = new ArrayList<>();
            if (!adapter.isEnabled()) return names;
            // Android 9 system API, only where accessible with ordinary BLUETOOTH.
            // No overrides of platform restrictions. On other builds use the fallback above.
            Method connected = BluetoothDevice.class.getMethod("isConnected");
            Set<BluetoothDevice> paired = adapter.getBondedDevices();
            if (paired == null) return null;
            List<Link> links = new ArrayList<>();
            for (BluetoothDevice device : paired) {
                if (device == null) continue;
                Link link = new Link(device, label(device.getName()));
                if (Boolean.TRUE.equals(connected.invoke(device))) links.add(link);
                else offline.add(link.name);
            }
            offline.sort(String.CASE_INSENSITIVE_ORDER);
            links.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
            String last = null;
            int sequence = 0;
            for (Link link : links) {
                sequence = link.name.equalsIgnoreCase(last) ? sequence + 1 : 1;
                last = link.name;
                String title = sequence == 1 ? last : last + " (" + sequence + ")";
                int level = cachedLevel(link.device);
                if (level < 0) missing.put(names.size(), link.device);
                else reported.put(names.size(), level);
                names.add(withLevel(title, level));
            }
            return names;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    static String label(CharSequence value) {
        if (value == null || ADDRESS.matcher(value).find()) return "";
        String name = Cards.cleanLabel(value.toString(), "");
        return ADDRESS.matcher(name).find() ? "" : name;
    }

    private static void add(List<String> names, String name) {
        if (name.isEmpty()) return;
        for (String previous : names) if (previous.equalsIgnoreCase(name)) return;
        names.add(name);
    }

    // On Pie a keyboard can be HID-only, absent from both GATT lists. Use active input devices.
    // InputDevice doesn't distinguish Bluetooth from USB on this release. Check generic names
    // against paired devices below, in addition to ignoring virtual and disabled inputs.
    static void addInput(List<String> names, int vendor, int product, int sources, int keyboard,
                         boolean virtual, boolean enabled, boolean external, String rawName) {
        if (virtual || !enabled || !external) return;
        boolean remote = vendor == 0x2717 && product == 0x32b9
                && (sources & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
        boolean text = keyboard == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && (sources & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD;
        boolean controller = (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
        boolean mouse = (sources & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE;
        if (!remote && !text && !controller && !mouse) return;
        String name = label(rawName);
        if (name.isEmpty()) name = remote ? "Mando Xiaomi" : text ? "Teclado físico"
                : controller ? "Control de juego" : "Ratón";
        add(names, name);
    }

    @SuppressLint("MissingPermission")
    private static List<String> pairedNames(Context app) {
        List<String> paired = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return paired;
        try {
            BluetoothManager manager = app.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) return paired;
            for (BluetoothDevice device : adapter.getBondedDevices()) {
                if (device != null) add(paired, label(device.getName()));
            }
        } catch (RuntimeException unavailable) { /* Only use inputs verified on the Stick. */ }
        return paired;
    }

    private static void inputs(Context app, List<String> names) {
        List<String> paired = pairedNames(app);
        try {
            for (int id : InputDevice.getDeviceIds()) {
                try {
                    InputDevice d = InputDevice.getDevice(id);
                    if (d == null) continue;
                    int vendor = d.getVendorId(), product = d.getProductId();
                    // The two verified HID models can use different Bluetooth and input names.
                    // Never infer Bluetooth from a mouse source alone (the internal 0x2303 input).
                    boolean known = (vendor == 0x2717 && product == 0x32b9)
                            || (vendor == 0x04e8 && product == 0x7021);
                    String name = label(d.getName());
                    if (!known && paired.stream().noneMatch(name::equalsIgnoreCase)) continue;
                    boolean external = Build.VERSION.SDK_INT < 29 || d.isExternal();
                    addInput(names, vendor, product, d.getSources(), d.getKeyboardType(), d.isVirtual(),
                            Build.VERSION.SDK_INT < 27 || d.isEnabled(), external, name);
                } catch (RuntimeException removed) {
                    // A disconnected keyboard must not hide the remote or other inputs.
                }
            }
        } catch (RuntimeException unavailable) {
            // Audio and GATT are independent of the input service.
        }
    }

    private static void audio(Context app, List<String> names) {
        try {
            AudioManager manager = app.getSystemService(AudioManager.class);
            if (manager == null) return;
            boolean found = false, named = false;
            for (AudioDeviceInfo d : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (d.getType() != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        && d.getType() != AudioDeviceInfo.TYPE_BLUETOOTH_SCO) continue;
                found = true;
                String name = label(d.getProductName());
                // Android 9 substitutes the Stick's model for an unnamed audio port.
                if (name.isEmpty() || name.equalsIgnoreCase(Build.MODEL)) continue;
                add(names, name);
                named = true;
            }
            if (found && !named) add(names, "Audio Bluetooth");
        } catch (RuntimeException unavailable) {
            // A disappearing audio route need not hide the other devices.
        }
    }

    @SuppressLint("MissingPermission") // Android 9 uses the basic BLUETOOTH permission. Never called on S+.
    private static void gatt(Context app, int profile, List<String> names) {
        try {
            BluetoothManager manager = app.getSystemService(BluetoothManager.class);
            if (manager == null) return;
            for (BluetoothDevice device : manager.getConnectedDevices(profile)) {
                if (device != null && device.getBondState() == BluetoothDevice.BOND_BONDED) {
                    add(names, label(device.getName()));
                }
            }
        } catch (RuntimeException unavailable) {
            // Bluetooth off, permission denied or provider unavailable. Keep verified entries.
        }
    }
}
