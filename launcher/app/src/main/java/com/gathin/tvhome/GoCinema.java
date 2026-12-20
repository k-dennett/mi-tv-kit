package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.time.LocalTime;

/** Local to the launcher view. The system clock and idle clock both suspend it. */
final class GoCinema {
    private GoCinema() {}
    private static final int AUTO = 0, ON = 1, OFF = 2;
    private static final int SOFT = 26, NORMAL = 45, DEEP = 60;
    private static WeakReference<FrameLayout> home = new WeakReference<>(null);
    private static int visibleClocks;

    private static final class Shade extends ColorDrawable {
        Shade(int color) { super(color); }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("go_cinema", Context.MODE_PRIVATE);
    }
    private static int mode(Context c) { return prefs(c).getInt("shade", AUTO); }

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
        refresh();
    }

    static int strength(Context c) {
        return selectedStrength(mode(c), prefs(c).getInt("strength", NORMAL));
    }
    // Off and 0% are one setting. Remember the last nonzero level for an explicit reactivation.
    static int selectedStrength(int mode, int saved) {
        if (mode == OFF) return 0;
        return saved == SOFT || saved == DEEP ? saved : NORMAL;
    }
    static int nextStrength(int value) {
        switch (value) {
            case 0: return SOFT;
            case SOFT: return NORMAL;
            case NORMAL: return DEEP;
            default: return 0;
        }
    }
    static int modeForStrength(int current, int level) {
        if (level == 0) return OFF;
        return current == OFF ? ON : current;
    }
    static void cycleStrength(Context c) {
        int next = nextStrength(strength(c));
        SharedPreferences.Editor edit = prefs(c).edit().putInt("shade", modeForStrength(mode(c), next));
        if (next > 0) edit.putInt("strength", next);
        edit.apply();
        refresh();
    }
    static int alpha(boolean active, boolean clockVisible, int strength) {
        if (clockVisible || !active || strength == 0) return 0;
        return (selectedStrength(ON, strength) * 255 + 50) / 100;
    }

    // Main thread. Scene.start / stop balance the calls even on repeated dream detaches.
    static void clockStarted() {
        if (++visibleClocks == 1) refresh();
    }
    static void clockStopped() {
        if (visibleClocks > 0 && --visibleClocks == 0) refresh();
    }
    private static void refresh() {
        FrameLayout root = home.get();
        if (root != null) apply(root);
    }
    static void apply(FrameLayout root) {
        if (root.getId() != R.id.root) return;
        if (home.get() != root) home = new WeakReference<>(root);
        Context context = root.getContext();
        int alpha = alpha(activeNow(context), visibleClocks > 0, strength(context));
        if (alpha == 0) {
            if (root.getForeground() instanceof Shade) root.setForeground(null);
        } else if (root.getForeground() == null) {
            root.setForeground(new Shade(alpha << 24));
        } else if (root.getForeground() instanceof Shade) {
            Shade shade = (Shade) root.getForeground();
            if (shade.getColor() != (alpha << 24)) shade.setColor(alpha << 24);
        }
    }
}
