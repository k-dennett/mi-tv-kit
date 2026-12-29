package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** A user-initiated connection and selection of an already bonded A2DP sink. */
@SuppressLint({"MissingPermission", "DiscouragedPrivateApi", "SoonBlockedPrivateApi"})
final class GoAudio implements BluetoothProfile.ServiceListener {
    private static final UUID AUDIO_SINK = UUID.fromString("0000110b-0000-1000-8000-00805f9b34fb");
    private static final String ACTIVE_CHANGED = "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED";
    private static final int TIMEOUT_MS = 12_000;
    private static final int ROUTE_TIMEOUT_MS = 2_000;
    private enum Phase { OPENING, CONNECTING, ROUTING }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context app;
    private final BluetoothDevice device;
    private final BluetoothDevice approvedPrevious;
    private final Consumer<BluetoothDevice> confirmation;
    private final Runnable timeout = this::timedOut;
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @SuppressWarnings("deprecation")
        @Override public void onReceive(Context context, Intent intent) {
            if (ACTIVE_CHANGED.equals(intent.getAction())) {
                if (phase == Phase.ROUTING) verifyRoute();
            } else if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(intent.getAction())) {
                BluetoothDevice changed = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
                if (phase == Phase.CONNECTING && device.equals(changed)) {
                    if (state == BluetoothProfile.STATE_CONNECTED) selectRoute();
                    else if (state == BluetoothProfile.STATE_DISCONNECTED) fail();
                }
            }
        }
    };
    private BluetoothAdapter adapter;
    private BluetoothProfile profile;
    private Method getActive, setActive;
    private IntConsumer result;
    private Phase phase = Phase.OPENING;
    private boolean listening, finished;

    GoAudio(Context app, BluetoothDevice device, BluetoothDevice approvedPrevious,
            Consumer<BluetoothDevice> confirmation, IntConsumer result) {
        this.app = app;
        this.device = device;
        this.approvedPrevious = approvedPrevious;
        this.confirmation = confirmation;
        this.result = result;
    }

    static boolean supported() {
        return Build.VERSION.SDK_INT == Build.VERSION_CODES.P
                && "MiTV-AESP0".equals(Build.MODEL) && "PI.2055 release-keys".equals(Build.DISPLAY);
    }

    static boolean isSink(BluetoothDevice device) {
        ParcelUuid[] services = device.getUuids();
        if (services == null) return false;
        for (ParcelUuid service : services) {
            if (service != null && AUDIO_SINK.equals(service.getUuid())) return true;
        }
        return false;
    }

    void start() {
        try {
            BluetoothManager manager = app.getSystemService(BluetoothManager.class);
            adapter = manager == null ? null : manager.getAdapter();
            if (supported() && adapter != null && adapter.isEnabled()
                    && device.getBondState() == BluetoothDevice.BOND_BONDED && isSink(device)
                    && adapter.getProfileProxy(app, this, BluetoothProfile.A2DP)) {
                waitFor(Phase.OPENING, TIMEOUT_MS);
                return;
            }
        } catch (RuntimeException unavailable) { }
        fail();
    }

    @Override public void onServiceConnected(int type, BluetoothProfile proxy) {
        if (type != BluetoothProfile.A2DP || finished) {
            closeProxy(type, proxy);
            return;
        }
        profile = proxy;
        try {
            // The firmware can keep several A2DP sinks connected with one active output.
            getActive = BluetoothA2dp.class.getMethod("getActiveDevice");
            setActive = BluetoothA2dp.class.getMethod("setActiveDevice", BluetoothDevice.class);
            BluetoothDevice active = activeDevice();
            if (device.equals(active) && connected()) {
                finish(R.string.go_audio_already_connected);
                return;
            }
            if (active != null && !device.equals(active)) {
                if (approvedPrevious == null) {
                    release();
                    confirmation.accept(active);
                    return;
                }
                if (!active.equals(approvedPrevious)) {
                    finish(R.string.go_audio_changed);
                    return;
                }
            }
            IntentFilter filter = new IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
            filter.addAction(ACTIVE_CHANGED);
            app.registerReceiver(changes, filter);
            listening = true;
            int state = profile.getConnectionState(device);
            if (state == BluetoothProfile.STATE_CONNECTED) {
                selectRoute();
                return;
            }
            waitFor(Phase.CONNECTING, TIMEOUT_MS);
            if (state == BluetoothProfile.STATE_CONNECTING) return;
            if (state == BluetoothProfile.STATE_DISCONNECTED
                    && device.getBondState() == BluetoothDevice.BOND_BONDED
                    && Boolean.TRUE.equals(BluetoothA2dp.class.getMethod("connect", BluetoothDevice.class)
                            .invoke(proxy, device))) return;
        } catch (ReflectiveOperationException | RuntimeException unavailable) { }
        fail();
    }

    @Override public void onServiceDisconnected(int type) {
        if (type == BluetoothProfile.A2DP && !finished) finish(R.string.go_audio_unavailable);
    }

    private BluetoothDevice activeDevice() throws ReflectiveOperationException {
        return (BluetoothDevice) getActive.invoke(profile);
    }

    private boolean connected() {
        return profile.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED;
    }

    private void selectRoute() {
        try {
            if (connected()) {
                BluetoothDevice active = activeDevice();
                if (device.equals(active)) {
                    finish(R.string.go_audio_connected);
                    return;
                }
                if (active != null && !active.equals(approvedPrevious)) {
                    finish(R.string.go_audio_changed);
                    return;
                }
                waitFor(Phase.ROUTING, ROUTE_TIMEOUT_MS);
                if (Boolean.TRUE.equals(setActive.invoke(profile, device))) {
                    verifyRoute();
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) { }
        fail();
    }

    private boolean verifyRoute() {
        try {
            if (!finished && profile != null && connected() && device.equals(activeDevice())) {
                finish(R.string.go_audio_connected);
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) { }
        return false;
    }

    private void timedOut() {
        if (phase == Phase.CONNECTING && profile != null) {
            selectRoute();
        } else if (!verifyRoute()) {
            fail();
        }
    }

    private void fail() {
        if (phase != Phase.CONNECTING) {
            finish(phase == Phase.ROUTING ? R.string.go_audio_route_failed : R.string.go_audio_unavailable);
            return;
        }
        String name = null;
        int type = -1;
        try {
            name = device.getName();
            BluetoothClass info = device.getBluetoothClass();
            if (info != null) type = info.getDeviceClass();
        } catch (RuntimeException ignored) { /* Bluetooth may have just turned off. */ }
        finish(connectionFailure(type, name));
    }

    static int connectionFailure(int type, String name) {
        // Recognize the FreeClip 2 even if Android reports only a generic audio class.
        if (type == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
                || type == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
                || "HUAWEI FreeClip 2".equalsIgnoreCase(name) || "FreeClip 2".equalsIgnoreCase(name))
            return R.string.go_audio_headphones_failed;
        return R.string.go_audio_failed;
    }

    private void waitFor(Phase next, int delay) {
        phase = next;
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, delay);
    }

    private void finish(int message) {
        IntConsumer callback = result;
        release();
        if (callback != null) callback.accept(message);
    }

    void detach() {
        // An action the user already initiated can finish even if they close the panel.
        if (phase == Phase.OPENING) release();
        else result = null;
    }

    private void release() {
        finished = true;
        result = null;
        main.removeCallbacks(timeout);
        if (listening) {
            app.unregisterReceiver(changes);
            listening = false;
        }
        BluetoothProfile proxy = profile;
        profile = null;
        if (proxy != null) closeProxy(BluetoothProfile.A2DP, proxy);
    }

    private void closeProxy(int type, BluetoothProfile proxy) {
        try { adapter.closeProfileProxy(type, proxy); }
        catch (RuntimeException unavailable) { }
    }
}
