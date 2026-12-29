package com.gathin.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextClock;

import java.util.function.Consumer;

/**
 * Keeps the TextClocks under a view ticking on their own. Before Android 12 a TextClock without seconds only
 * advances on ACTION_TIME_TICK; some firmware stops sending it for good after a sleep (a TCL Android 9 TV, once
 * the power button has been used), which freezes every clock until a reboot. From Android 12 a TextClock times
 * itself. Otherwise this redraws them at each minute change of the wall clock, and as
 * soon as the display comes back on: the wait to the next minute runs on uptime, which stands still while the set
 * sleeps. A display listener rather than ACTION_SCREEN_ON, as that same TCL firmware leaves the app that was on
 * screen out of that broadcast.
 */
final class ClockRefresh implements Runnable, DisplayManager.DisplayListener {
    // 2025-01-01 UTC. Some Sticks boot with the date of the firmware or the epoch.
    // A valid local clock stays usable if Wi-Fi drops.
    static final long TIME_VALID_AFTER_MS = 1_735_689_600_000L;

    static boolean valid(long now) {
        return now >= TIME_VALID_AFTER_MS;
    }

    /** Past the minute change, so the redraw cannot land just before it and repaint the old minute. */
    private static final long MARGIN_MS = 250L;

    private final View root;
    private final DisplayManager displays;
    private final Consumer<Boolean> onChange;
    private BroadcastReceiver receiver;
    private boolean known;
    private long retryMs;
    /** The display's last state seen by onDisplayChanged; it is on when start() runs. */
    private boolean on = true;

    /** root holds the TextClocks. */
    ClockRefresh(View root, Consumer<Boolean> onChange) {
        this.root = root;
        this.onChange = onChange;
        displays = (DisplayManager) root.getContext().getSystemService(Context.DISPLAY_SERVICE);
    }

    static BroadcastReceiver listen(Context context, Runnable changed) {
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        BroadcastReceiver listener = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) { changed.run(); }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(listener, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(listener, filter);
        }
        return listener;
    }

    void start() {
        if (receiver != null) return;
        receiver = listen(root.getContext(), () -> refresh(true));
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) displays.registerDisplayListener(this, null);
        refresh(true);
    }

    /** Safe to call when never started. */
    void stop() {
        if (receiver == null) return;
        root.getContext().unregisterReceiver(receiver);
        receiver = null;
        root.removeCallbacks(this);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) displays.unregisterDisplayListener(this);
    }

    @Override
    public void run() {
        refresh(false);
    }

    private void refresh(boolean changed) {
        if (receiver == null) return;
        long now = System.currentTimeMillis();
        boolean valid = valid(now);
        if (changed || known != valid) {
            known = valid;
            retryMs = 1_000L;
            onChange.accept(valid);
        }
        root.removeCallbacks(this);
        if (!valid) {
            // Some firmware sets network time silently. Back off during a long offline boot.
            root.postDelayed(this, retryMs);
            retryMs = Math.min(retryMs * 2, 60_000L);
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            redraw(root);
            root.postDelayed(this, 60_000L - now % 60_000L + MARGIN_MS);
        }
    }

    /** Redraws when our display goes from off to on, not on its other changes. */
    @Override
    public void onDisplayChanged(int displayId) {
        Display d = root.getDisplay();
        if (d == null || d.getDisplayId() != displayId) return;
        boolean nowOn = d.getState() == Display.STATE_ON;
        // Uptime-based timers did not advance while sleeping. Recheck even a still-valid clock.
        if (nowOn && !on) refresh(true);
        on = nowOn;
    }

    @Override
    public void onDisplayAdded(int displayId) {
    }

    @Override
    public void onDisplayRemoved(int displayId) {
    }

    /**
     * setFormat12Hour chooses the format again and calls the clock's onTimeChanged (checked in AOSP 8, 9 and 11),
     * so setting the pattern it already has changes nothing but the text.
     */
    private static void redraw(View v) {
        if (v instanceof TextClock) {
            TextClock c = (TextClock) v;
            c.setFormat12Hour(c.getFormat12Hour());
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) redraw(g.getChildAt(i));
        }
    }
}
