package com.gathin.tvhome;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

/** Keep the current network label in the view only. No scan, persistence or network requests. */
final class GoWifi {
    private GoWifi() {}

    static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    static String name(Context context, WifiInfo info) {
        if (info == null || !permitted(context)) return "";
        return clean(info.getSSID());
    }

    static String clean(String value) {
        if (value == null || value.equalsIgnoreCase(WifiManager.UNKNOWN_SSID)
                || value.equals("0x")) return "";
        int len = value.length();
        if (len >= 2 && value.charAt(0) == '"' && value.charAt(len-1) == '"') {
            value = value.substring(1, len-1);
        }
        return Cards.cleanLabel(value, "");
    }
}
