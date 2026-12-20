package com.gathin.tvhome;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Locale;

/** Small per-Stick choices, independent of the installed theme and the recovery copy. */
final class KitOptions {
    static final String SECOND = "second", DEVICE = "device", TOMORROW = "tomorrow", SSID = "ssid",
            SECONDS = "seconds", WIFI = "wifi", BT = "bt", LOSS = "disconnect", BATTERY = "battery";
    static final String DIM_CLOCK = "dim_clock";
    private static final String CINEMA = "cinema_mode", DEPTH = "cinema_depth";
    private static final String[] KEYS = {SECOND, DEVICE, TOMORROW, SSID, SECONDS, CINEMA, DEPTH, DIM_CLOCK,
            WIFI, BT, LOSS, BATTERY};
    private static final String[] LABELS = {"Segunda fila automática", "Nombre del Stick", "Clima de mañana",
            "Nombre del Wi-Fi", "Segundos del reloj", "Modo nocturno", "Atenuación de la interfaz",
            "Salvapantallas tenue", "Avisos de Wi-Fi", "Avisos de Bluetooth",
            "Avisar también al desconectar", "Avisar con batería baja (20 %)"};

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("kit_home", Context.MODE_PRIVATE);
    }
    static boolean on(Context c, String key) { return prefs(c).getBoolean(key, true); }

    static void device(Activity a) {
        TextView v = a.findViewById(R.id.kitDevice);
        if (v == null) return;
        String name = "";
        if (on(a, DEVICE)) {
            try { name = Settings.Global.getString(a.getContentResolver(), "device_name"); }
            catch (RuntimeException ignored) { }
        }
        name = name == null ? "" : Cards.cleanLabel(name, "");
        if (!TextUtils.equals(v.getText(), name)) v.setText(name);
        v.setVisibility(name.isEmpty() ? View.GONE : View.VISIBLE);
    }

    record Header(boolean secondRow, boolean device, boolean tomorrow, boolean ssid, boolean seconds) {
        boolean needsLayout(Header previous) { return secondRow != previous.secondRow; }
    }

    static Header headerOptions(Context c) {
        SharedPreferences p = prefs(c);
        return new Header(p.getBoolean(SECOND, true), p.getBoolean(DEVICE, true),
                p.getBoolean(TOMORROW, true), p.getBoolean(SSID, true), p.getBoolean(SECONDS, true));
    }

    static void seconds(Activity a, String mode, boolean show) {
        TextClock clock = a.findViewById(R.id.clock);
        clock.setFormat12Hour(show ? "h:mm:ss" : "h:mm");
        clock.setFormat24Hour(show ? "HH:mm:ss" : "HH:mm");
        ClockFormat.apply(clock, mode);
    }

    static void header(Activity a, Config cfg) {
        if (!on(a, SECONDS)) seconds(a, cfg.clockFormat, false);
        TextView next = a.findViewById(R.id.kitTomorrow);
        if (next == null || !cfg.dateBelowClock || !KitShelf.enabled(cfg)) return;
        TextClock date = a.findViewById(R.id.date);
        if ("es".equals(Locale.getDefault().getLanguage())) {
            date.setAllCaps(false);
            date.setLetterSpacing(0);
            date.setSingleLine();
            date.setFormat12Hour("EEEE d 'de' MMMM");
            date.setFormat24Hour(date.getFormat12Hour());
            date.setMaxWidth(Math.round(211 * a.getResources().getDisplayMetrics().density));
            date.setEllipsize(TextUtils.TruncateAt.END);
        }
        final int inset = Math.round(12 * a.getResources().getDisplayMetrics().density);
        View weather = a.findViewById(R.id.goWeather);
        View.OnLayoutChangeListener align = (v,l,t,r,b,ol,ot,or,ob) ->
                next.setTranslationX(Math.max(weather.getLeft() + inset, date.getWidth() + inset));
        weather.addOnLayoutChangeListener(align);
        date.addOnLayoutChangeListener(align);
    }

    private static void paint(Activity a, TextView row, int index) {
        String key = KEYS[index], state;
        if (key.equals(CINEMA)) state = NightMode.status(a);
        else if (key.equals(DEPTH)) {
            int level = NightMode.strength(a);
            state = level + " %";
            if (level != 0 && !NightMode.activeNow(a)) state += " de noche";
        } else state = on(a, key) ? "Sí" : "No";
        row.setText(LABELS[index] + "   ·   " + state);
    }

    static void show(Activity a) { show(a, null); }

    static void show(Activity a, Runnable refreshPanel) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.glass_panel);
        int pad = Math.round(17 * dp);
        box.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(a);
        title.setText(R.string.kit_customize);
        title.setGravity(Gravity.CENTER);
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setPadding(0,0,0,pad/2);
        box.addView(title);
        ScrollView scroll = new ScrollView(a);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        box.addView(scroll, -1, -2);
        SharedPreferences p = prefs(a);
        for (int i = 0; i < KEYS.length; ++i) {
            final int index = i;
            String key = KEYS[i];
            TextView row = new TextView(a, null, 0, R.style.TopButton);
            row.setFocusable(true);
            row.setTextSize(15);
            row.setSingleLine(true);
            row.setEllipsize(TextUtils.TruncateAt.END);
            row.setGravity(Gravity.CENTER);
            paint(a, row, index);
            row.setOnClickListener(v -> {
                if (key.equals(CINEMA)) NightMode.cycle(a);
                else if (key.equals(DEPTH)) NightMode.cycleStrength(a);
                else {
                    p.edit().putBoolean(key, !on(a,key)).apply();
                    if (key.equals(WIFI) || key.equals(BT) || key.equals(BATTERY) || key.equals(LOSS))
                        KitAlerts.optionsChanged();
                }
                if (key.equals(CINEMA) || key.equals(DEPTH)) {
                    for (int k = 0; k < KEYS.length; k++) {
                        if (CINEMA.equals(KEYS[k]) || DEPTH.equals(KEYS[k]))
                            paint(a, (TextView) list.getChildAt(k), k);
                    }
                } else paint(a, row, index);
            });
            GoFeedback.bind(row);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.round(33 * dp));
            lp.topMargin = Math.round(2 * dp);
            list.addView(row, lp);
        }
        d.setOnDismissListener(ignored -> {
            if (refreshPanel != null && !a.isFinishing() && !a.isDestroyed()) refreshPanel.run();
            if (a instanceof MainActivity home && !a.isFinishing() && !a.isDestroyed())
                home.applyOptions(false);
        });
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setDimAmount(.55f);
            w.setLayout(Math.round(450 * dp), -2);
        }
        NightMode.show(d);
        list.getChildAt(0).requestFocus();
    }

    private KitOptions() {}
}
