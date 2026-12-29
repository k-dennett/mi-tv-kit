package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Date;

/** One elapsed-time alarm. No service, wake lock, clock polling or reboot listener. */
final class GoSleep {
    private GoSleep() {}

    private static final String ACTION = "com.gathin.tvhome.SLEEP_TIMER";
    private static final String DUE = "due";
    private static final String BOOT = "boot";
    private static final int[] MINUTES = {15, 30, 60, 90};
    private static WeakReference<Dialog> current = new WeakReference<>(null);

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("go_sleep", Context.MODE_PRIVATE);
    }

    // ELAPSED_REALTIME does not wake the Stick. Without this receiver an alarm that
    // expired during standby would run just after the user turned the Stick back on.
    // The main thread owns the receiver and alarm. Never retain an Activity or Service.
    private static BroadcastReceiver screenOff;

    private static boolean watch(Context context) {
        if (screenOff != null) return true;
        Context app = context.getApplicationContext();
        BroadcastReceiver listener = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) {
                if (this == screenOff && Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    cancel(app);
                }
            }
        };
        try {
            app.registerReceiver(listener, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            screenOff = listener;
            PowerManager power = app.getSystemService(PowerManager.class);
            return power != null && power.isInteractive();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static void clear(Context context) {
        BroadcastReceiver old = screenOff;
        screenOff = null;
        if (old != null) {
            try { context.getApplicationContext().unregisterReceiver(old); }
            catch (IllegalArgumentException alreadyRemoved) { /* No registered receiver. */ }
        }
        prefs(context).edit().clear().apply();
    }

    // The application process may have died while the system still held the alarm.
    // Recover only the listener for a future alarm. Never reschedule a missed timer.
    static void restore(Context context) {
        if (screenOff != null) return;
        long when = due(context);
        if (when == 0) return;
        if (SystemClock.elapsedRealtime() >= when ||
                operation(context, 0, PendingIntent.FLAG_NO_CREATE) == null || !watch(context)) {
            cancel(context);
        }
    }

    private static int boot(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (RuntimeException unavailable) { return -1; }
    }

    private static long due(Context context) {
        SharedPreferences p = prefs(context);
        long when = p.getLong(DUE, 0);
        if (when == 0) return 0;
        int savedBoot = p.getInt(BOOT, -1);
        // Android removes alarms when rebooting. Discard the display state lazily.
        long late = SystemClock.elapsedRealtime() - when;
        if (savedBoot < 0 || savedBoot != boot(context) || late > 30_000L
                || (late >= 0 && screenOff == null)) {
            cancel(context);
            return 0;
        }
        return when;
    }

    static long remainingMinutes(long remaining) {
        return Math.max(1L, (remaining + 59_999L) / 60_000L);
    }

    private static String scheduled(Context context, long when, boolean confirm) {
        long now = System.currentTimeMillis();
        long remaining = when - SystemClock.elapsedRealtime();
        if (!ClockRefresh.valid(now)) {
            return context.getString(confirm ? R.string.go_sleep_confirm_in : R.string.go_sleep_in,
                    remainingMinutes(remaining));
        }
        String time = DateFormat.getTimeFormat(context).format(new Date(now + remaining));
        return context.getString(confirm ? R.string.go_sleep_confirm : R.string.go_sleep_at, time);
    }

    static String status(Context context) {
        long when = due(context);
        return when == 0 ? context.getString(R.string.go_sleep_off)
                : scheduled(context, when, false);
    }

    private static PendingIntent operation(Context context, long when, int flags) {
        Intent intent = new Intent(context, Alarm.class).setAction(ACTION).putExtra(DUE, when);
        return PendingIntent.getBroadcast(context, 0, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void cancel(Context context) {
        clear(context);
        PendingIntent old = operation(context, 0, PendingIntent.FLAG_NO_CREATE);
        if (old == null) return;
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (manager != null) manager.cancel(old);
        old.cancel();
    }

    private static long schedule(Context context, int minutes) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        int count = boot(context);
        if (manager == null || count < 0 || Build.VERSION.SDK_INT < 28
                || (Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms())) return 0;
        long when = SystemClock.elapsedRealtime() + minutes * 60_000L;
        cancel(context);
        try {
            if (!watch(context)) {
                clear(context);
                return 0;
            }
            // A sleeping Stick should stay asleep. Do not request any exact-alarm permission.
            manager.setExact(AlarmManager.ELAPSED_REALTIME, when,
                    operation(context, when, PendingIntent.FLAG_CANCEL_CURRENT));
            prefs(context).edit().putInt(BOOT, count).putLong(DUE, when).apply();
            return when;
        } catch (RuntimeException unavailable) {
            cancel(context);
            return 0;
        }
    }

    /** Only a current, on-time, explicit alarm can request sleep. */
    public static final class Alarm extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (!ACTION.equals(intent.getAction())) return;
            long when = intent.getLongExtra(DUE, 0);
            if (when <= 0 || due(context) != when) return;
            long late = SystemClock.elapsedRealtime() - when;
            if (late < 0) return;
            clear(context);
            PowerManager power = context.getSystemService(PowerManager.class);
            // A device may have begun suspending while SCREEN_OFF is still queued.
            if (late > 30_000L || power == null || !power.isInteractive()) return;
            if (!HomeKeyService.sleepNow()) {
                NightMode.toast(context, R.string.go_sleep_missed, Toast.LENGTH_LONG).show();
            }
        }
    }

    static void dismiss() {
        Dialog dialog = current.get();
        if (dialog != null) dialog.dismiss();
        current.clear();
    }

    static void show(Activity activity, Runnable onChanged) {
        dismiss();
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.go_sleep);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.55f);
            window.setLayout(Math.round(390 * activity.getResources().getDisplayMetrics().density),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        TextView info = dialog.findViewById(R.id.goSleepState);
        long existing = due(activity);
        if (existing == 0) info.setVisibility(View.GONE);
        else info.setText(scheduled(activity, existing, true));
        int[] ids = {R.id.goSleep15, R.id.goSleep30, R.id.goSleep60, R.id.goSleep90};
        for (int i = 0; i < ids.length; ++i) {
            int minutes = MINUTES[i];
            TextView option = dialog.findViewById(ids[i]);
            option.setText(activity.getString(R.string.go_sleep_minutes, minutes));
            option.setOnClickListener(v -> {
                long when = schedule(activity, minutes);
                dialog.dismiss();
                onChanged.run();
                String message = when == 0 ? activity.getString(R.string.go_sleep_error)
                        : scheduled(activity, when, true);
                NightMode.toast(activity, message, Toast.LENGTH_SHORT).show();
            });
            GoFeedback.bind(option);
        }
        View stop = dialog.findViewById(R.id.goSleepCancel);
        if (existing != 0) {
            stop.setVisibility(View.VISIBLE);
            stop.setOnClickListener(v -> {
                cancel(activity);
                dialog.dismiss();
                onChanged.run();
                NightMode.toast(activity, R.string.go_sleep_canceled, Toast.LENGTH_SHORT).show();
            });
            GoFeedback.bind(stop);
        }
        current = new WeakReference<>(dialog);
        NightMode.show(dialog);
        dialog.findViewById(existing != 0 ? R.id.goSleepCancel : R.id.goSleep15).requestFocus();
    }
}
