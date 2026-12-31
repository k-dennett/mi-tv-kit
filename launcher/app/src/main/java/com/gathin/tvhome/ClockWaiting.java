package com.gathin.tvhome;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.TextView;

/** A hint only while the screensaver is visible and Android has no usable time. */
final class ClockWaiting {
    private final TextView view;
    private final Runnable sizeChanged;
    private final ConnectivityManager cm;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refresh;
    private ConnectivityManager.NetworkCallback listener;
    private int shown;

    ClockWaiting(TextView view, Runnable sizeChanged) {
        this.view = view;
        this.sizeChanged = sizeChanged;
        cm = view.getContext().getApplicationContext().getSystemService(ConnectivityManager.class);
    }

    static int message(int automatic, boolean noNetworks, boolean validated) {
        if (automatic == 0) return R.string.kit_clock_manual;
        if (automatic != 1) return R.string.kit_clock_waiting;
        if (noNetworks) return R.string.kit_clock_offline;
        return validated ? R.string.kit_clock_syncing : R.string.kit_clock_waiting;
    }

    void start() {
        if (listener == null && cm != null) {
            listener = new ConnectivityManager.NetworkCallback() {
                private void changed() {
                    if (listener != this) return;
                    main.removeCallbacks(update);
                    main.post(update);
                }
                @Override public void onAvailable(Network network) { changed(); }
                @Override public void onLost(Network network) { changed(); }
                @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    changed();
                }
            };
            try {
                // Include networks awaiting portal sign-in, even without a default route.
                NetworkRequest request = new NetworkRequest.Builder()
                        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                        .build();
                cm.registerNetworkCallback(request, listener, main);
            } catch (RuntimeException unavailable) { listener = null; }
        }
        refresh();
    }

    @SuppressWarnings("deprecation")
    private void refresh() {
        int automatic = -1;
        boolean noNetworks = false, validated = false;
        try {
            automatic = Settings.Global.getInt(view.getContext().getContentResolver(), Settings.Global.AUTO_TIME, -1);
            if (automatic == 1 && cm != null) {
                Network active = cm.getActiveNetwork();
                if (active == null) noNetworks = cm.getAllNetworks().length == 0;
                else {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                    validated = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                }
            }
        } catch (RuntimeException unavailable) { /* Leave uncertain states neutral. */ }
        int text = message(automatic, noNetworks, validated);
        if (text == shown) return;
        shown = text;
        view.setText(view.getResources().getString(R.string.kit_clock_waiting_hint, view.getResources().getString(text)));
        sizeChanged.run();
    }

    void stop() {
        main.removeCallbacks(update);
        if (listener == null) return;
        try { cm.unregisterNetworkCallback(listener); }
        catch (RuntimeException unavailable) { /* The service may have stopped. */ }
        listener = null;
    }
}
