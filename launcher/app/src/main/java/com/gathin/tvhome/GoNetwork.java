package com.gathin.tvhome;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.net.Inet4Address;
import java.net.InetAddress;

/** One local snapshot on demand. Android handles portal detection and sign-in.
 * No probes, polling, network identifiers in preferences or network changes. */
final class GoNetwork {
    private static final String TRAVEL = "travel";
    private static final String NONE = "—";
    private static WeakReference<Dialog> current = new WeakReference<>(null);
    private GoNetwork() {}

    private static SharedPreferences options(Context c) {
        return c.getSharedPreferences("go_network", Context.MODE_PRIVATE);
    }

    static boolean travel(Context c) { return options(c).getBoolean(TRAVEL, true); }

    private static boolean wifi(NetworkCapabilities caps) {
        return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
    }

    static boolean isPortal(NetworkCapabilities caps) {
        return wifi(caps) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
                && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    // A captive network may not have been selected as the default route yet.
    @SuppressWarnings("deprecation")
    private static Network findWifi(ConnectivityManager cm) {
        Network active = cm.getActiveNetwork();
        if (active != null && wifi(cm.getNetworkCapabilities(active))) return active;
        for (Network net : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            if (wifi(caps) && (isPortal(caps)
                    || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))) return net;
        }
        return null;
    }

    static boolean captive(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            Network net = cm == null ? null : findWifi(cm);
            return net != null && isPortal(cm.getNetworkCapabilities(net));
        } catch (RuntimeException missing) { return false; }
    }

    static String frequency(int mhz) {
        if (mhz <= 0) return NONE;
        String band = mhz >= 2400 && mhz <= 2500 ? "2,4 GHz"
                : mhz >= 4900 && mhz < 5925 ? "5 GHz"
                : mhz >= 5925 && mhz <= 7125 ? "6 GHz" : "";
        return (band.isEmpty() ? "" : band + " · ") + mhz + " MHz";
    }

    static String signal(int dbm) {
        if (dbm <= -127 || dbm >= 0) return NONE;
        String rating = dbm >= -55 ? "Excelente" : dbm >= -67 ? "Buena"
                : dbm >= -75 ? "Media" : "Débil";
        return rating + " · " + dbm + " dBm";
    }

    private static String address(LinkProperties link) {
        String ipv6 = NONE;
        if (link != null) for (LinkAddress item : link.getLinkAddresses()) {
            InetAddress ip = item.getAddress();
            if (ip.isLoopbackAddress() || ip.isAnyLocalAddress() || ip.isLinkLocalAddress()) continue;
            if (ip instanceof Inet4Address) return ip.getHostAddress();
            ipv6 = ip.getHostAddress();
        }
        return ipv6;
    }

    static void dismiss(Activity owner) {
        Dialog dialog = current.get();
        if (dialog != null && dialog.getOwnerActivity() == owner) {
            current.clear();
            dialog.dismiss();
        }
    }

    static void show(Activity owner) { show(owner, null); }

    static void show(Activity owner, Runnable onChange) {
        show(owner, onChange, null);
    }

    static void showPanel(Activity owner, View tile) {
        show(owner, null, tile);
    }

    static void updateTile(Activity owner, View tile) {
        render(null, owner, tile);
    }

    private static void show(Activity owner, Runnable onChange, View tile) {
        if (owner.isFinishing() || owner.isDestroyed()) return;
        dismiss(owner);
        Dialog d = new Dialog(owner);
        d.setOwnerActivity(owner);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.go_network);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setDimAmount(.55f);
            w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            w.setLayout(Math.round(440 * owner.getResources().getDisplayMetrics().density),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        TextView open = d.findViewById(R.id.goNetworkOpen);
        TextView toggle = d.findViewById(R.id.goNetworkTravel);
        TextView refresh = d.findViewById(R.id.goNetworkRefresh);
        for (View button : new View[]{open, toggle, refresh}) GoFeedback.bind(button);
        open.setOnClickListener(v -> {
            // Pie requires CONNECTIVITY_INTERNAL to invoke startCaptivePortalApp.
            // The TV's Wi-Fi settings can offer sign-in using the system's portal token.
            dismiss(owner);
            SystemSettings.openPage(owner, Settings.ACTION_WIFI_SETTINGS);
        });
        toggle.setOnClickListener(v -> {
            options(owner).edit().putBoolean(TRAVEL, !travel(owner)).apply();
            render(d, owner, tile);
            if (onChange != null) onChange.run();
        });
        Runnable reset = () -> refresh.setText(R.string.go_network_refresh);
        refresh.setOnClickListener(v -> {
            render(d, owner, tile);
            if (onChange != null) onChange.run();
            refresh.removeCallbacks(reset);
            refresh.setText("Actualizado");
            refresh.postDelayed(reset, 1100);
        });
        d.setOnDismissListener(closed -> {
            refresh.removeCallbacks(reset);
            if (current.get() != closed) return; // Owner paused or switched to Settings.
            current.clear();
            if (owner.isFinishing() || owner.isDestroyed()) return;
            if (tile != null && tile.isAttachedToWindow()) updateTile(owner, tile);
            if (onChange != null) onChange.run();
        });
        render(d, owner, tile);
        current = new WeakReference<>(d);
        NightMode.show(d);
        open.requestFocus();
    }

    private static void put(Dialog d, int id, String value) {
        ((TextView) d.findViewById(id)).setText(value);
    }

    private static void paintTile(View tile, boolean connected, boolean portal, boolean online, String name) {
        TextView status = tile.findViewById(R.id.status);
        ImageView icon = tile.findViewById(R.id.icon);
        if (connected && !online) icon.setColorFilter(0xFFE39318);
        else icon.clearColorFilter();
        if (!connected) status.setText(R.string.go_wifi_choose);
        else if (portal) status.setText("Iniciar sesión");
        else if (name.isEmpty()) status.setText(online ? R.string.go_wifi_ok : R.string.go_wifi_limited);
        else status.setText(online ? name : "Sin Internet · " + name);
    }

    // One snapshot feeds both the detail dialog and its tile. Closing the dialog
    // rechecks the link without fetching addresses or requesting focus.
    @SuppressWarnings("deprecation")
    private static void render(Dialog d, Activity owner, View tile) {
        String name = "", ip = NONE;
        WifiInfo info = null;
        NetworkCapabilities caps = null;
        try {
            ConnectivityManager cm = owner.getSystemService(ConnectivityManager.class);
            Network net = cm == null ? null : findWifi(cm);
            if (net != null) caps = cm.getNetworkCapabilities(net);
            if (wifi(caps)) {
                if (d != null) ip = address(cm.getLinkProperties(net));
                WifiManager wm = owner.getApplicationContext().getSystemService(WifiManager.class);
                if (wm != null) info = wm.getConnectionInfo();
                name = GoWifi.name(owner, info);
            }
        } catch (RuntimeException unavailable) { /* Keep any fields the system supplied. */ }
        boolean online = wifi(caps) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        boolean enabled = travel(owner);
        boolean portal = enabled && isPortal(caps);
        if (tile != null) paintTile(tile, wifi(caps), portal, online, name);
        if (d == null) return;
        put(d, R.id.goNetworkName, name.isEmpty() ? "Wi‑Fi" : name);
        TextView state = d.findViewById(R.id.goNetworkState);
        state.setText(!wifi(caps) ? "Sin conexión Wi‑Fi" : online ? "Conectado a Internet"
                : portal ? "Se requiere iniciar sesión" : "Acceso a Internet sin confirmar");
        state.setTextColor(online ? 0xFF94E8C4 : 0xFFFFCD86);
        put(d, R.id.goNetworkSignal, info == null ? NONE : signal(info.getRssi()));
        put(d, R.id.goNetworkBand, info == null ? NONE : frequency(info.getFrequency()));
        put(d, R.id.goNetworkSpeed, info == null || info.getLinkSpeed() <= 0
                ? NONE : info.getLinkSpeed() + " Mbps");
        put(d, R.id.goNetworkIp, ip);
        put(d, R.id.goNetworkHint, portal
                ? "Elige tu red en Ajustes y sigue el aviso de Android para iniciar sesión."
                : enabled ? "El modo viaje te avisa cuando la red pide iniciar sesión."
                : "Activa el modo viaje para ver avisos de inicio de sesión en redes de hoteles.");
        put(d, R.id.goNetworkOpen, portal ? "Iniciar sesión desde Wi‑Fi" : "Ajustes de Wi‑Fi");
        put(d, R.id.goNetworkTravel, enabled ? "Modo viaje · Activo" : "Modo viaje · Inactivo");
    }
}
