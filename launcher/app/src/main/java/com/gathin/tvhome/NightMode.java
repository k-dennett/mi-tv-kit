package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;

import java.util.WeakHashMap;
import java.time.ZonedDateTime;

/** Bind one content root per Kit window. Never bind a clock or a transparent activity host. */
final class NightMode {
    private NightMode() {}
    private static final int AUTO = 0, ON = 1, OFF = 2;
    private static final int SOFT = 26, NORMAL = 45, DEEP = 60;
    private static int visibleClocks;
    private static final WeakHashMap<View, Shade> surfaces = new WeakHashMap<>();

    // Source-atop preserves destination alpha, including transparent pixels around rounded
    // panels. No window overlay, screen brightness change, bitmap or hardware layer.
    private static final class Shade extends ColorDrawable {
        @Override public void draw(Canvas canvas) {
            int state = canvas.save();
            canvas.clipRect(getBounds());
            canvas.drawColor(getColor(), PorterDuff.Mode.SRC_ATOP);
            canvas.restoreToCount(state);
        }
    }

    // Keep the saved mode and its last nonzero intensity on upgrade.
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("go_cinema", Context.MODE_PRIVATE);
    }
    private static int mode(Context c) { return prefs(c).getInt("shade", AUTO); }

    static boolean active(int mode, ZonedDateTime now) {
        return mode == ON || (mode == AUTO && ClockRefresh.valid(now.toInstant().toEpochMilli())
                && (now.getHour() >= 19 || now.getHour() < 7));
    }
    static boolean activeNow(Context c) {
        return active(mode(c), ZonedDateTime.now());
    }
    static String status(Context c) {
        switch (mode(c)) {
            case ON: return "Activado";
            case OFF: return "Desactivado";
            default: return ClockRefresh.valid(System.currentTimeMillis()) ? "Auto · 19–7 h" : "Auto · Sin hora";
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
    // Delay only until the next local transition. No repeating timer or wake-up alarm.
    private static final class Schedule {
        static final Handler handler = new Handler(Looper.getMainLooper());
        static final Runnable boundary = NightMode::refresh;
    }
    static long nextBoundary(ZonedDateTime now) {
        if (!ClockRefresh.valid(now.toInstant().toEpochMilli())) return 0;
        int hour = now.getHour();
        java.time.LocalDate day = now.toLocalDate();
        if (hour >= 19) day = day.plusDays(1);
        return Math.max(1, java.time.Duration.between(now,
                day.atTime(hour >= 7 && hour < 19 ? 19 : 7, 0).atZone(now.getZone())).toMillis());
    }

    static void refresh() {
        Schedule.handler.removeCallbacks(Schedule.boundary);
        if (surfaces.isEmpty()) return;
        int shade = 0;
        boolean first = true;
        for (java.util.Map.Entry<View, Shade> entry : surfaces.entrySet()) {
            View view = entry.getKey();
            if (first) {
                first = false;
                Context c = view.getContext();
                ZonedDateTime now = ZonedDateTime.now();
                int mode = mode(c);
                shade = alpha(active(mode, now), visibleClocks > 0, strength(c)) << 24;
                if (visibleClocks == 0 && mode == AUTO) {
                    long delay = nextBoundary(now);
                    if (delay > 0) Schedule.handler.postDelayed(Schedule.boundary, delay);
                }
            }
            Shade layer = entry.getValue();
            if (layer.getColor() == shade) continue;
            if (shade == 0) view.getOverlay().remove(layer);
            boolean add = layer.getColor() == 0;
            layer.setColor(shade);
            if (add) view.getOverlay().add(layer);
        }
    }

    private static final View.OnAttachStateChangeListener lifetime = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {
            surfaces.put(view, new Shade());
            refresh();
        }
        @Override public void onViewDetachedFromWindow(View view) {
            Shade layer = surfaces.remove(view);
            if (layer != null && layer.getColor() != 0) view.getOverlay().remove(layer);
            if (surfaces.isEmpty()) Schedule.handler.removeCallbacks(Schedule.boundary);
        }
    };

    static void bind(View view) {
        if (view == null) return;
        view.addOnAttachStateChangeListener(lifetime);
        view.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            Shade layer = surfaces.get(v);
            if (layer != null) layer.setBounds(0, 0, r - l, b - t);
        });
        if (view.isAttachedToWindow()) {
            lifetime.onViewAttachedToWindow(view);
            surfaces.get(view).setBounds(0, 0, view.getWidth(), view.getHeight());
        }
    }

    static void show(Dialog dialog) {
        dialog.show();
        bind(dialog.findViewById(android.R.id.content));
    }

    static Toast toast(Context c, int text, int duration) {
        return toast(c, c.getText(text), duration);
    }

    @SuppressWarnings("deprecation")
    static Toast toast(Context c, CharSequence text, int duration) {
        Toast toast = Toast.makeText(c, text, duration);
        // Android TV 9 provides a local view. Leave system-rendered notices alone.
        bind(toast.getView());
        return toast;
    }
}
