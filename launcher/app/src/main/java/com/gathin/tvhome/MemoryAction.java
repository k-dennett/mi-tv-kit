package com.gathin.tvhome;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityManager.RunningAppProcessInfo;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongConsumer;

/** On-demand only. No polling, process IDs, usage access or force-stop. */
final class MemoryAction {
    private MemoryAction() {}

    // Keep this explicit. Editing the dock must never put system apps or Cast on this list.
    private static final String[] STREAMING = {
            "com.google.android.youtube.tv", "com.disney.disneyplus", "com.wbd.stream",
            "com.netflix.ninja", "com.amazon.amazonvideo.livingroom", "com.google.android.youtube.tvmusic"
    };
    private static WeakReference<Dialog> current = new WeakReference<>(null);

    static void dismiss() {
        Dialog dialog = current.get();
        current.clear();
        if (dialog != null) dialog.dismiss();
    }

    static void show(Activity activity, boolean fromHome, LongConsumer onReturn) {
        dismiss();
        ActivityManager manager = activity.getSystemService(ActivityManager.class);
        Dialog dialog = new Dialog(activity);
        AtomicBoolean canceled = new AtomicBoolean(false);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        float dp = activity.getResources().getDisplayMetrics().density;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.glass_panel);
        int inset = Math.round(24 * dp);
        panel.setPadding(inset, inset, inset, inset);

        label(panel, 16, 0xFFBAC8DD, 0).setText("Memoria RAM");
        TextView amount = label(panel, 23, Color.WHITE, Math.round(4 * dp));
        TextView note = label(panel, 15, 0xFFCDD4DE, Math.round(12 * dp));
        note.setMinLines(2);
        note.setText(fromHome
                ? "Android decidirá qué apps de streaming inactivas puede cerrar. Podrían tardar más en volver a abrir."
                : "Para proteger la app que estás usando, vuelve a Inicio y mantén pulsado Aplicaciones para liberar memoria.");
        TextView release = button(panel, fromHome ? "Liberar memoria" : "Actualizar lectura", dp, 20);
        TextView settings = button(panel, "Ajustes de aplicaciones", dp, 10);

        Reading reading = new Reading(manager, amount, release);
        dialog.setOnDismissListener(d -> {
            canceled.set(true);
            reading.close();
            if (current.get() != d) return; // Panel paused or replaced the dialog.
            current.clear();
            if (!activity.isFinishing() && !activity.isDestroyed()) onReturn.accept(reading.recent());
        });
        if (!fromHome) release.setOnClickListener(reading);
        else release.setOnClickListener(v -> {
            reading.cancel();
            release.setEnabled(false);
            release.setText("Consultando…");
            reading.available = -1;
            // Binder calls can take time on a device under memory pressure.
            new Thread(() -> {
                String result = request(activity, manager, canceled);
                activity.runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    note.setText(result);
                    // One batch per opening. Never attribute a change in available RAM to this request.
                    release.setText("Actualizar lectura");
                    release.setEnabled(true);
                    release.setOnClickListener(reading);
                    release.postDelayed(reading.automatic, 1200);
                });
            }, "TVHome-memory").start();
        });
        settings.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P
                    && new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
                    .setPackage("com.android.tv.settings").resolveActivity(activity.getPackageManager()) != null) {
                SystemSettings.openPage(activity, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
                dialog.dismiss();
            } else if (open(activity, new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
                    || open(activity, new Intent(Settings.ACTION_APPLICATION_SETTINGS))
                    || open(activity, SystemSettings.intent(activity, Settings.ACTION_SETTINGS))) {
                dialog.dismiss();
            } else {
                note.setText("No se pudieron abrir los ajustes del dispositivo.");
            }
        });
        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.54f);
            window.setLayout(Math.round(440 * dp), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        current = new WeakReference<>(dialog);
        NightMode.show(dialog);
        reading.read();
        release.requestFocus();
    }

    static ActivityManager.MemoryInfo memoryInfo(ActivityManager manager) {
        try {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            return MemInfo.validReading(info.totalMem, info.availMem) ? info : null;
        } catch (RuntimeException unavailable) { return null; }
    }

    /** Read only on demand. A new request always takes precedence over the initial reading. */
    private static final class Reading implements View.OnClickListener {
        final ActivityManager manager;
        final TextView amount, button;
        final PanelTasks tasks;
        PanelTasks.Job pending;
        final Runnable automatic = this::readAttached;
        final Runnable reset = this::reset;
        final Runnable done = this::finish;
        boolean busy, valid;
        long available = -1, measured;

        Reading(ActivityManager manager, TextView amount, TextView button) {
            this.manager = manager;
            this.amount = amount;
            this.button = button;
            tasks = new PanelTasks(button::post);
            amount.setText(R.string.go_bt_loading);
        }

        void close() {
            cancel();
            tasks.close();
        }

        void cancel() {
            if (pending != null) pending.cancel();
            button.removeCallbacks(automatic);
            button.removeCallbacks(done);
            button.removeCallbacks(reset);
        }

        private void readAttached() {
            if (button.isAttachedToWindow()) read();
        }

        // Reuse the exact number the user just saw. A longer visit, unavailable
        // reading or pending request requires a fresh value on the panel.
        long recent() {
            return SystemClock.elapsedRealtime() - measured <= 2000 ? available : -1;
        }

        void read() {
            if (pending != null) pending.cancel();
            available = -1;
            pending = tasks.submit(() -> memoryInfo(manager), info -> {
                if (!button.isAttachedToWindow()) return;
                valid = info != null;
                if (valid) {
                    available = info.availMem >> 20;
                    measured = SystemClock.elapsedRealtime();
                }
                String text = valid ? available + " MB disponibles de " + (info.totalMem >> 20) + " MB"
                        : "Lectura no disponible";
                if (!text.contentEquals(amount.getText())) amount.setText(text);
                if (busy) button.postDelayed(done, 260);
            });
        }

        @Override public void onClick(View v) {
            if (busy || !button.isAttachedToWindow()) return;
            cancel();
            busy = true;
            button.setText("Actualizando…");
            amount.setTextColor(0xFF9ECDFF);
            read();
        }

        private void finish() {
            busy = false;
            if (!button.isAttachedToWindow()) return;
            button.setText(valid ? "✓  Lectura actualizada" : "No se pudo actualizar");
            amount.setTextColor(valid ? 0xFF92EBCB : 0xFFFFBE88);
            button.postDelayed(reset, 1300);
        }

        private void reset() {
            if (!button.isAttachedToWindow()) return;
            button.setText("Actualizar lectura");
            amount.setTextColor(Color.WHITE);
        }
    }

    private static String request(Activity activity, ActivityManager manager, AtomicBoolean canceled) {
        if (Build.VERSION.SDK_INT >= 34) return "Esta versión de Android gestiona el cierre de otras apps.";
        try {
            AudioManager audio = activity.getSystemService(AudioManager.class);
            if (audio == null) return "No se pudo comprobar si hay una reproducción activa.";
            if (audio.isMusicActive()) return "Hay audio en reproducción. Se omitió el cierre de apps.";
            List<RunningAppProcessInfo> visible = manager.getRunningAppProcesses();
            int requests = 0;
            for (String pkg : STREAMING) {
                if (canceled.get() || audio.isMusicActive()) return "Se interrumpió la solicitud.";
                if (active(visible, pkg)) continue;
                manager.killBackgroundProcesses(pkg);
                requests++;
            }
            return requests == 0 ? "No hay apps de streaming disponibles para cerrar."
                    : "Solicitud enviada a Android. La memoria disponible puede variar y las apps pueden reiniciarse.";
        } catch (RuntimeException unavailable) {
            return "No se pudo completar la solicitud. Puedes revisar las apps en Ajustes.";
        }
    }

    // Android 9 normally limits visibility to our own UID. Also skip known services on less
    // restrictive firmware. Android itself checks process priority when it handles each call.
    private static boolean active(List<RunningAppProcessInfo> visible, String pkg) {
        if (visible == null) return false;
        for (RunningAppProcessInfo p : visible) {
            if (p.importance >= RunningAppProcessInfo.IMPORTANCE_CACHED || p.pkgList == null) continue;
            for (String name : p.pkgList) if (pkg.equals(name)) return true;
        }
        return false;
    }

    private static boolean open(Activity activity, Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static TextView label(LinearLayout panel, int size, int color, int margin) {
        TextView text = new TextView(panel.getContext());
        text.setTypeface(UiFont.get(panel.getContext(), size >= 20 ? R.string.font_medium : R.string.font_regular));
        text.setTextColor(color);
        text.setTextSize(size);
        text.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = margin;
        panel.addView(text, params);
        return text;
    }

    private static TextView button(LinearLayout panel, String title, float dp, int margin) {
        TextView button = new TextView(panel.getContext(), null, 0, R.style.TopButton);
        button.setText(title);
        button.setFocusable(true);
        GoFeedback.bind(button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Math.round(42 * dp));
        params.topMargin = Math.round(margin * dp);
        panel.addView(button, params);
        return button;
    }
}
