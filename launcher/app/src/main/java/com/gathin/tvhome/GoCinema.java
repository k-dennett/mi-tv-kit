package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.time.LocalTime;

/** Home-only cinema shade. Preview on the visible Home while its control panel is open. */
final class GoCinema {
    private GoCinema() {}
    private static final int AUTO = 0, ON = 1, OFF = 2;
    private static final int SHADE = 0x42000000;
    private static WeakReference<FrameLayout> home = new WeakReference<>(null);

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("go_cinema", Context.MODE_PRIVATE);
    }
    private static int mode(Context c) {
        return prefs(c).getInt("shade", AUTO);
    }
    static boolean active(int mode, int hour) {
        return mode == ON || (mode == AUTO && (hour >= 19 || hour < 7));
    }
    static boolean activeNow(Context c) {
        return active(mode(c), LocalTime.now().getHour());
    }
    static String status(Context c) {
        switch (mode(c)) {
            case ON: return "Activado";
            case OFF: return "Desactivado";
            default: return "Auto · 19–7 h";
        }
    }
    static void cycle(Context c) {
        prefs(c).edit().putInt("shade", (mode(c) + 1) % 3).apply();
        FrameLayout root = home.get();
        if (root != null) apply(root);
    }
    static void apply(FrameLayout root) {
        if (home.get() != root) home = new WeakReference<>(root);
        boolean dark = activeNow(root.getContext());
        if (dark && root.getForeground() == null) root.setForeground(new ColorDrawable(SHADE));
        else if (!dark && root.getForeground() instanceof ColorDrawable
                && ((ColorDrawable) root.getForeground()).getColor() == SHADE) root.setForeground(null);
    }
}
