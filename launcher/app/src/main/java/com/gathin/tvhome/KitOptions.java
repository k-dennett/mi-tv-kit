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
    private static final String[] KEYS = {SECOND, DEVICE, TOMORROW, SSID, SECONDS, WIFI, BT, LOSS, BATTERY};
    private static final String[] LABELS = {"Segunda fila automática", "Nombre del Stick", "Clima de mañana",
            "Nombre del Wi-Fi", "Segundos del reloj", "Avisos de Wi-Fi", "Avisos de Bluetooth",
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

    static void header(Activity a, Config cfg) {
        TextClock clock = a.findViewById(R.id.clock);
        if (!on(a, SECONDS)) {
            clock.setFormat12Hour("h:mm");
            clock.setFormat24Hour("HH:mm");
            ClockFormat.apply(clock,cfg.clockFormat);
        }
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

    static void show(Activity a) {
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
        boolean[] changed = {false};
        for (int i = 0; i < KEYS.length; ++i) {
            String key = KEYS[i], label = LABELS[i];
            TextView row = new TextView(a, null, 0, R.style.TopButton);
            row.setFocusable(true);
            row.setTextSize(15);
            row.setSingleLine(true);
            row.setEllipsize(TextUtils.TruncateAt.END);
            row.setGravity(Gravity.CENTER);
            Runnable paint = () -> row.setText(label + (on(a,key) ? "   ·   Sí" : "   ·   No"));
            paint.run();
            row.setOnClickListener(v -> {
                p.edit().putBoolean(key, !on(a,key)).apply();
                if (key.equals(WIFI) || key.equals(BT) || key.equals(BATTERY) || key.equals(LOSS))
                    KitAlerts.optionsChanged();
                else changed[0] = true;
                paint.run();
            });
            GoFeedback.bind(row);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.round(37*dp));
            lp.topMargin = Math.round(4*dp);
            list.addView(row, lp);
        }
        d.setOnDismissListener(ignored -> {
            if (!changed[0]) return;
            SharedPreferences s = a.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
            String rev = Config.SETTINGS_REVISION_KEY;
            s.edit().putLong(rev, s.getLong(rev, 0)+1).apply();
            if (a instanceof MainActivity && !a.isFinishing() && !a.isDestroyed()) a.recreate();
        });
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setDimAmount(.55f);
            w.setLayout(Math.round(450 * dp), -2);
        }
        d.show();
        list.getChildAt(0).requestFocus();
    }

    private KitOptions() {}
}
