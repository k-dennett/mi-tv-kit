package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;

/** Share the shortcuts service's lifetime. Otherwise listen only while Home or its clock is visible.
 * No permission for overlays, network requests, scans, alarms or persistent identifiers. */
@SuppressWarnings("deprecation")
@SuppressLint("MissingPermission")
final class KitAlerts extends BroadcastReceiver {
    private static final String LEVEL = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
    private static final String EXTRA = "android.bluetooth.device.extra.BATTERY_LEVEL";
    private static KitAlerts instance;
    private static Object foreground, service;
    private static WeakReference<ClockNotice> clock = new WeakReference<>(null);
    private final Context app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PowerManager power;
    private final ConnectivityManager cm;
    private final Set<Network> networks = new HashSet<>();
    private final Set<BluetoothDevice> audioDevices = new HashSet<>();
    private final NoticeBatch batch = new NoticeBatch();
    private long quietUntil;
    private boolean wifiRegistered, receiverRegistered;
    private Toast current;
    private final Runnable flush = this::showNotice;

    private void showNotice() {
        if (instance != this) return;
        String message = batch.drain(KitOptions.on(app, KitOptions.LOSS));
        if (message == null || silent()) return;
        cancelNotice();
        // Android TV 9 places system toasts behind the opaque dream window.
        ClockNotice target = clock.get();
        if (target != null && target.show(message)) return;
        current = NightMode.toast(app, message, Toast.LENGTH_SHORT);
        current.show();
    }

    private void cancelNotice() {
        if (current != null) current.cancel();
        current = null;
        ClockNotice target = clock.get();
        if (target != null) target.hide();
    }

    static void attach(Context owner) {
        if (owner instanceof Activity) foreground = owner;
        else service = owner;
        ensureStarted(owner);
    }

    static void attachClock(Context owner, ClockNotice target) {
        // The dream is a service too. Keep the shortcuts service as a separate owner.
        if (instance != null) instance.cancelNotice();
        clock = new WeakReference<>(target);
        ensureStarted(owner);
    }

    private static void ensureStarted(Context owner) {
        if (instance == null) {
            instance = new KitAlerts(owner.getApplicationContext());
            instance.start();
        }
    }

    static void detach(Context owner) {
        if (foreground == owner) foreground = null;
        if (service == owner) service = null;
        stopIfIdle();
    }

    static void detachClock(ClockNotice target) {
        target.hide();
        if (clock.get() == target) clock.clear();
        stopIfIdle();
    }

    private static void stopIfIdle() {
        if (foreground == null && service == null && clock.get() == null && instance != null) {
            instance.stop();
            instance = null;
        }
    }

    static void optionsChanged() {
        if (instance != null) {
            Context ctx = instance.app;
            instance.stop();
            instance = new KitAlerts(ctx);
            instance.start();
        }
    }

    private KitAlerts(Context context) {
        app = context;
        cm = app.getSystemService(ConnectivityManager.class);
        power = app.getSystemService(PowerManager.class);
    }

    private final ConnectivityManager.NetworkCallback wifi = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) {
            if (instance == KitAlerts.this && networks.add(n) && networks.size() == 1)
                link("wifi", "Wi-Fi", true);
        }
        @Override public void onLost(Network n) {
            if (instance == KitAlerts.this && networks.remove(n) && networks.isEmpty())
                link("wifi", "Wi-Fi", false);
        }
    };

    private void start() {
        quietUntil = SystemClock.elapsedRealtime() + 1200;
        boolean watchBt = Build.VERSION.SDK_INT < 31 &&
                (KitOptions.on(app,KitOptions.BT) || KitOptions.on(app,KitOptions.BATTERY));
        boolean watchWifi = KitOptions.on(app,KitOptions.WIFI);
        if (!watchBt && !watchWifi) return;
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        if (watchBt) {
            f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            f.addAction(LEVEL);
            if (GoAudio.supported()) f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(this, f, Context.RECEIVER_NOT_EXPORTED);
            else app.registerReceiver(this, f);
            receiverRegistered = true;
        } catch (RuntimeException ignored) { }
        if (watchWifi && cm != null) {
            try {
                for (Network n : cm.getAllNetworks()) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                    if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                            && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) networks.add(n);
                }
                batch.seed("wifi", !networks.isEmpty());
                cm.registerNetworkCallback(new NetworkRequest.Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifi, handler);
                wifiRegistered = true;
            } catch (RuntimeException ignored) { }
        }
    }

    private void stop() {
        handler.removeCallbacksAndMessages(null);
        if (receiverRegistered) {
            try { app.unregisterReceiver(this); } catch (RuntimeException ignored) { }
        }
        if (wifiRegistered) {
            try { cm.unregisterNetworkCallback(wifi); } catch (RuntimeException ignored) { }
        }
        cancelNotice();
    }

    private boolean silent() {
        return SystemClock.elapsedRealtime() < quietUntil || power == null || !power.isInteractive();
    }

    private void link(Object key, String label, boolean connected) {
        if (silent()) batch.seed(key, connected);
        else {
            batch.link(key, label, connected);
            schedule();
        }
    }

    private void schedule() {
        if (batch.hasChanges()) {
            handler.removeCallbacks(flush);
            handler.postDelayed(flush, 950);
        }
    }

    static void battery(String label, int value) {
        KitAlerts s = instance;
        if (s == null || !KitOptions.on(s.app, KitOptions.BATTERY) || s.silent()) return;
        s.batch.level(label, value);
        s.schedule();
    }

    static Boolean audioLink(NoticeBatch batch, Object key, int previous, int state) {
        if (state == BluetoothProfile.STATE_CONNECTED) return true;
        if (state != BluetoothProfile.STATE_DISCONNECTING && state != BluetoothProfile.STATE_DISCONNECTED)
            return null;
        // A headset may have stayed connected through standby. Android can confirm
        // the old state even when we missed the connection, directly or via DISCONNECTING.
        if (previous == BluetoothProfile.STATE_CONNECTED) batch.confirmPreviousConnection(key);
        if (state == BluetoothProfile.STATE_DISCONNECTING) return null;
        if (previous == BluetoothProfile.STATE_CONNECTING || previous == BluetoothProfile.STATE_DISCONNECTED) {
            // The automatic connection attempt never established an audio link.
            batch.seed(key, false);
            return null;
        }
        return false;
    }

    static Boolean accessoryLink(String action, boolean audioSink) {
        // Audio sinks can have a separate connection for battery data. An ACL
        // event on that link says nothing about the audio profile.
        if (audioSink) return null;
        if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) return false;
        if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)
                || BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) return true;
        return null;
    }

    @Override public void onReceive(Context ctx, Intent event) {
        if (instance != this) return;
        String action = event.getAction();
        if (Intent.ACTION_SCREEN_OFF.equals(action) || Intent.ACTION_SCREEN_ON.equals(action)) {
            handler.removeCallbacks(flush);
            cancelNotice();
            batch.resetLinks();
            batch.seed("wifi", !networks.isEmpty());
            quietUntil = SystemClock.elapsedRealtime() + 2500;
            return;
        }
        try {
            BluetoothDevice device = event.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (device == null) return;
            if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                int bond = event.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
                if (bond == BluetoothDevice.BOND_NONE) {
                    audioDevices.remove(device);
                    batch.forget(device);
                }
                if (bond != BluetoothDevice.BOND_BONDED || !GoBluetooth.connected(device)) return;
            }
            if (device.getBondState() != BluetoothDevice.BOND_BONDED) return;
            String name = GoBluetooth.label(device.getName());
            if (name.isEmpty()) name = "Accesorio";
            if (LEVEL.equals(action)) {
                battery(name, event.getIntExtra(EXTRA,-1));
                return;
            }
            boolean audioEvent = BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action);
            if (audioEvent) audioDevices.add(device);
            boolean audioSink = GoAudio.supported() && (audioDevices.contains(device) || GoAudio.isSink(device));
            Boolean up = audioEvent
                    ? audioLink(batch, device, event.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1),
                            event.getIntExtra(BluetoothProfile.EXTRA_STATE, -1))
                    : accessoryLink(action, audioSink);
            if (up == null) return;
            if (KitOptions.on(app,KitOptions.BT)) link(device, name, up);
            if (up && KitOptions.on(app,KitOptions.BATTERY)) battery(name, GoBluetooth.cachedLevel(device));
        } catch (RuntimeException ignored) { /* E.g. the adapter has just switched off. */ }
    }
}
