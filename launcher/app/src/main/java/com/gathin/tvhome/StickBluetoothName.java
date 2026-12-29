package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.provider.Settings;

import java.nio.charset.StandardCharsets;

/** PI.2055 can restore the local adapter's factory name during Bluetooth startup. */
final class StickBluetoothName extends BroadcastReceiver implements Runnable {
    private static final String FACTORY = "MiTVStick";
    private final Context home;
    private final Handler handler;
    private boolean listening;

    StickBluetoothName(Context home, Handler handler) {
        this.home = home;
        this.handler = handler;
    }

    static boolean shouldRestore(String local, String device) {
        if (!FACTORY.equals(local) || device == null || device.trim().isEmpty()
                || FACTORY.equals(device) || "null".equalsIgnoreCase(device)) return false;
        for (int i = 0; i < device.length(); i++)
            if (Character.isISOControl(device.charAt(i))) return false;
        return device.getBytes(StandardCharsets.UTF_8).length <= 248;
    }

    void start() {
        if (listening || !GoAudio.supported()) return;
        IntentFilter events = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        events.addAction(BluetoothAdapter.ACTION_LOCAL_NAME_CHANGED);
        try {
            home.registerReceiver(this, events);
            listening = true;
            schedule();
        } catch (SecurityException unavailable) { /* Leave the adapter alone. */ }
    }

    void stop() {
        handler.removeCallbacks(this);
        if (listening) home.unregisterReceiver(this);
        listening = false;
    }

    private void schedule() {
        // Let the adapter finish starting, including a late vendor name reset. No polling.
        handler.removeCallbacks(this);
        handler.postDelayed(this, 1_500);
    }

    @Override public void onReceive(Context context, Intent event) {
        if (!listening) return;
        if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(event.getAction())) {
            if (event.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) schedule();
            else handler.removeCallbacks(this);
        } else if (FACTORY.equals(event.getStringExtra(BluetoothAdapter.EXTRA_LOCAL_NAME))) {
            schedule();
        }
    }

    // Restricted to Android TV 9 by GoAudio.supported(), with the existing BLUETOOTH_ADMIN permission.
    @SuppressLint("MissingPermission")
    @Override public void run() {
        if (!listening) return;
        try {
            BluetoothManager manager = home.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled() || !FACTORY.equals(adapter.getName())) return;
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo owner = home.getPackageManager().resolveActivity(intent, 0);
            if (owner == null || owner.activityInfo == null
                    || !home.getPackageName().equals(owner.activityInfo.packageName)) return;
            String device = Settings.Global.getString(home.getContentResolver(), "device_name");
            // Re-read the live adapter instead of trusting the event or overwriting a manual change.
            if (shouldRestore(adapter.getName(), device)) adapter.setName(device);
        } catch (RuntimeException unavailable) { /* Bluetooth can disappear while starting up. */ }
    }
}
