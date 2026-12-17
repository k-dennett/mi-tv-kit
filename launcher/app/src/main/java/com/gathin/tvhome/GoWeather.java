package com.gathin.tvhome;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.List;
import com.gathin.tvhome.WeatherClient.City;
import com.gathin.tvhome.WeatherClient.Reading;

/** Small, foreground-only weather view for the travel Stick. No alarms, SSIDs or location permission. */
final class GoWeather {
    private static final long HOUR = 3_600_000L, RETRY = 600_000L, SETTLE = 4_000L;
    // Only local connectivity checks until Android validates the network.
    private static final long[] PROBES = {5_000L, 10_000L, 30_000L, 60_000L};
    private static final long[] BACKOFF = {10_000L, 30_000L, 60_000L};
    private final Activity host;
    private final SharedPreferences prefs;
    private final ConnectivityManager cm;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refresh;
    private final int boot;
    private final float dp;
    final View button;
    private final TextView temp, title, detail;
    private final ImageView icon;
    private City city;
    private Reading sample;
    private long networkId = -1, next;
    private boolean active, focused, manual, enabled, immediate;
    private long stableAt, probeAt;
    private int failures, probes;
    private Thread job;
    private Dialog panel;
    private volatile int generation;
    private final ViewTreeObserver.OnWindowFocusChangeListener focus = this::focusChanged;

    GoWeather(Activity a, boolean initialWeather) {
        host = a;
        dp = a.getResources().getDisplayMetrics().density;
        button = a.findViewById(R.id.goWeather);
        temp = a.findViewById(R.id.goTemp);
        title = a.findViewById(R.id.goCity);
        detail = a.findViewById(R.id.goCondition);
        icon = a.findViewById(R.id.goSky);
        button.setOnClickListener(v -> menu());
        GoFeedback.bind(button);
        prefs = a.getSharedPreferences("go_weather", Context.MODE_PRIVATE);
        enabled = prefs.getBoolean("enabled", initialWeather);
        cm = a.getApplicationContext().getSystemService(ConnectivityManager.class);
        boot = Settings.Global.getInt(a.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        if (enabled && boot >= 0 && prefs.getInt("boot", -2) == boot) {
            networkId = prefs.getLong("network", -1);
            manual = prefs.getBoolean("manual", false);
            String name = prefs.getString("name", "");
            if (!name.isEmpty()) city = new City(name, prefs.getInt("lat",0)/10., prefs.getInt("lon",0)/10.);
            if (city != null && prefs.contains("degrees")) {
                sample = new Reading(prefs.getInt("degrees",0),prefs.getInt("code",0),prefs.getBoolean("day",true));
                next = prefs.getLong("next", 0);
            }
        }
        placeholder(enabled ? "Clima" : "Clima desactivado", enabled ? "" : "OK para activar");
    }

    private void save() {
        SharedPreferences.Editor e = prefs.edit().clear().putBoolean("enabled", enabled);
        if (enabled && city != null) {
            e.putInt("boot",boot).putLong("network",networkId).putBoolean("manual",manual)
             .putString("name",city.name).putInt("lat",(int)Math.round(city.lat*10))
             .putInt("lon",(int)Math.round(city.lon*10));
            if (sample != null) {
                e.putInt("degrees",sample.degrees).putInt("code",sample.code).putBoolean("day",sample.day)
                 .putLong("next",next);
            }
        }
        e.apply();
    }

    void resume() {
        if (!active) button.getViewTreeObserver().addOnWindowFocusChangeListener(focus);
        active = true;
        focusChanged(host.hasWindowFocus());
    }
    void pause() {
        if (active) button.getViewTreeObserver().removeOnWindowFocusChangeListener(focus);
        active = focused = false;
        dismiss();
        cancel();
    }
    // A DreamService can cover a resumed Home. Wait for focus again, without polling.
    private void focusChanged(boolean hasFocus) {
        focused = hasFocus;
        if (hasFocus) refresh();
        else cancel();
    }
    private void cancel() {
        main.removeCallbacks(tick);
        generation++;
        if (job != null) job.interrupt();
        job = null;
    }

    private long connection() { return connection(cm); }

    private static long connection(ConnectivityManager cm) {
        try {
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                return n.getNetworkHandle();
            }
        } catch (RuntimeException ignored) { }
        return -1;
    }

    void refresh() {
        if (!active || !focused || !enabled) return;
        long now = SystemClock.elapsedRealtime();
        long id = connection();
        if (id == -1) {
            cancel();
            stableAt = 0;
            immediate = false;
            placeholder("Clima", "Esperando Wi-Fi…");
            // A missed validation callback on Android 9 must not leave the widget stuck.
            if (now >= probeAt) probeAt = now + (probes < PROBES.length ? PROBES[probes++] : RETRY);
            main.postDelayed(tick, probeAt - now);
            return;
        }
        probes = 0;
        probeAt = 0;
        if (networkId != id) {
            cancel();
            networkId = id;
            city = null;
            manual = false;
            failures = 0;
            sample = null;
            next = stableAt = 0;
            save();
        }
        if (job != null) return;
        main.removeCallbacks(tick);
        // Use one absolute deadline: repeated onAvailable/onCapabilitiesChanged callbacks
        // cannot extend the wait or start concurrent requests. Valid cached data shows at once.
        if (stableAt == 0) stableAt = now + SETTLE;
        if (immediate) {
            stableAt = now;
            immediate = false;
        }
        long wait = next - now;
        if (wait > 0 && wait <= HOUR) {
            render();
            main.postDelayed(tick, wait);
            return;
        }
        if (sample == null || wait < -HOUR) {
            sample = null;
            loading();
        }
        if (now < stableAt) {
            main.postDelayed(tick, stableAt - now);
            return;
        }
        final City fixed = manual ? city : null;
        final int token = ++generation;
        job = new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try {
                if (generation != token) return;
                City place = fixed == null ? WeatherClient.detect() : fixed;
                if (generation != token || Thread.currentThread().isInterrupted()) return;
                Reading data = WeatherClient.current(place);
                main.post(() -> finish(token, place, data));
            } catch (IOException | RuntimeException unavailable) {
                main.post(() -> finish(token, null, null));
            }
        }, "TVHome-weather");
        job.start();
    }

    private void finish(int token, City place, Reading data) {
        if (!active || generation != token) return;
        job = null;
        if (connection() != networkId) { refresh(); return; }
        sample = data;
        long delay;
        if (data != null) {
            city = place;
            failures = 0;
            delay = HOUR;
        } else {
            // After the initial retry sequence keep a single ten-minute timer until
            // the next success, a new network or an explicit refresh.
            failures = Math.min(failures + 1, BACKOFF.length + 1);
            delay = failures <= BACKOFF.length ? BACKOFF[failures - 1] : RETRY;
        }
        next = SystemClock.elapsedRealtime() + delay;
        save();
        render();
        main.postDelayed(tick, delay);
    }

    private void loading() {
        placeholder(city == null ? "Clima" : shortName(city), "Actualizando…");
    }

    private static String shortName(City c) {
        int i = c.name.indexOf(',');
        return i > 0 ? c.name.substring(0, i) : c.name;
    }
    private void placeholder(String name, String info) {
        temp.setVisibility(View.GONE);
        title.setText(name);
        detail.setText(info);
        icon.setImageResource(R.drawable.go_cloud);
        button.setContentDescription(name + " " + info);
    }
    /** Same WMO condition and monochrome artwork in Home and the moving clock. */
    private static final class Sky {
        final String summary;
        final int art;
        Sky(int c, boolean day) {
            if (c <= 1) {
                art = day ? R.drawable.go_sun : R.drawable.go_moon;
                summary = c == 0 ? "Despejado" : "Poco nuboso";
            } else if (c <= 3) {
                art = R.drawable.go_cloud;
                summary = c == 2 ? "Parcialmente nublado" : "Nublado";
            } else if (c <= 48) {
                art = R.drawable.go_mist; summary = "Niebla";
            } else if (c >= 95) {
                art = R.drawable.go_storm; summary = "Tormenta";
            } else if ((c >= 71 && c <= 77) || c == 85 || c == 86) {
                art = R.drawable.go_snow; summary = "Nieve";
            } else {
                art = R.drawable.go_rain; summary = c < 60 ? "Llovizna" : c >= 80 ? "Chubascos" : "Lluvia";
            }
        }
    }

    /** ClockDream is a service, not an Activity. Only read a fresh sample saved by Home. */
    private static Reading clockSample(Context ctx) {
        try {
            SharedPreferences p = ctx.getSharedPreferences("go_weather", Context.MODE_PRIVATE);
            if (!p.getBoolean("enabled",false) || !p.contains("degrees") || !p.contains("day")
                    || TextUtils.isEmpty(p.getString("name",""))) return null;
            long left = p.getLong("next",0) - SystemClock.elapsedRealtime();
            if (left <= 0 || left > HOUR) return null;
            int boot = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
            if (boot < 0 || boot != p.getInt("boot",-2)) return null;
            long id = connection(ctx.getSystemService(ConnectivityManager.class));
            if (id == -1 || id != p.getLong("network",-1)) return null;
            int degrees = p.getInt("degrees",0), code = p.getInt("code",-1);
            if (degrees < -100 || degrees > 100 || code < 0 || code > 99) return null;
            return new Reading(degrees,code,p.getBoolean("day",true));
        } catch (RuntimeException unavailable) {
            // Invalid preferences or a system service still starting must not block the clock.
            return null;
        }
    }

    static void updateClock(TextView row) {
        Context ctx = row.getContext();
        Reading reading = clockSample(ctx);
        if (reading == null) {
            row.setVisibility(View.GONE);
            return;
        }
        Sky sky = new Sky(reading.code, reading.day);
        String label = reading.degrees + " °C  ·  " + sky.summary;
        if (!TextUtils.equals(row.getText(), label) || !Integer.valueOf(sky.art).equals(row.getTag())) {
            Drawable icon = ctx.getDrawable(sky.art);
            int size = Math.round(23 * ctx.getResources().getDisplayMetrics().density);
            if (icon != null) icon.setBounds(0,0,size,size);
            row.setCompoundDrawablesRelative(icon,null,null,null);
            row.setTag(sky.art);
            row.setText(label);
        }
        row.setVisibility(View.VISIBLE);
    }

    private void render() {
        if (sample == null) {
            if (failures <= BACKOFF.length) loading();
            else placeholder("Clima no disponible", "OK para elegir ciudad");
            return;
        }
        Sky sky = new Sky(sample.code, sample.day);
        String summary = sky.summary;
        int art = sky.art;
        temp.setVisibility(View.VISIBLE);
        temp.setText(sample.degrees + "°");
        title.setText(shortName(city));
        detail.setText(summary);
        icon.setImageResource(art);
        button.setContentDescription(city.name + ", " + sample.degrees + " grados Celsius, " + summary);
    }

    void dismiss() {
        if (panel != null) panel.dismiss();
        panel = null;
    }

    private int px(int count) { return Math.round(dp * count); }
    private LinearLayout begin(String caption) {
        dismiss();
        panel = new Dialog(host);
        panel.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.glass_panel);
        box.setPadding(px(24),px(20),px(24),px(20));
        label(box, caption, 21);
        return box;
    }
    private TextView label(LinearLayout box, String value, int size) {
        TextView v = new TextView(host);
        v.setTypeface(UiFont.get(host,size >= 20 ? R.string.font_medium : R.string.font_regular));
        v.setTextColor(size >= 20 ? Color.WHITE : 0xFFD0DAEB);
        v.setTextSize(size);
        v.setText(value);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0,px(3),0,px(4));
        box.addView(v, -1, -2);
        return v;
    }
    private TextView action(LinearLayout box,String label,Runnable op) {
        TextView v = new TextView(host,null,0,R.style.TopButton);
        v.setText(label);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setFocusable(true);
        v.setOnClickListener(x -> op.run());
        GoFeedback.bind(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,px(42));
        lp.topMargin = px(8);
        box.addView(v,lp);
        return v;
    }
    private void show(LinearLayout box, View focus) {
        panel.setContentView(box);
        Window w = panel.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(.54f);
            w.setLayout(px(478), -2);
        }
        panel.show();
        focus.requestFocus();
    }

    private void choose(boolean on, City local) {
        dismiss();
        cancel();
        enabled = on;
        manual = local != null;
        city = local;
        sample = null;
        failures = probes = 0;
        next = probeAt = 0;
        immediate = on;
        if (manual) {
            long id = connection();
            if (id != -1) networkId = id;
        }
        save();
        if (on) refresh();
        else placeholder("Clima desactivado","OK para activar");
    }
    private void menu() {
        LinearLayout box = begin("Clima" + (city == null ? "" : "  ·  " + shortName(city)));
        label(box, !enabled ? "Clima desactivado" : manual ? "Ciudad elegida para esta conexión"
                : "Ciudad automática según la IP de tu red", 15);
        TextView first = enabled ? action(box, "Actualizar ahora", () -> choose(true, manual ? city : null)) : null;
        TextView auto = action(box, "Detectar por IP", () -> choose(true,null));
        action(box, "Elegir ciudad para esta red", this::search);
        if (enabled) action(box, "Desactivar clima", () -> choose(false,null));
        label(box, "Ciudad automática por ipwho.is  ·  Datos de Open-Meteo\nSe usan coordenadas aproximadas y grados Celsius.", 13);
        show(box, first == null ? auto : first);
    }

    private void search() {
        LinearLayout box = begin("Elegir ciudad");
        TextView note = label(box,"Se mantiene hasta cambiar de red o reiniciar el Stick.",15);
        EditText field = new EditText(host);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setFilters(new InputFilter[]{ new InputFilter.LengthFilter(80) });
        field.setHint("Nombre de la ciudad");
        field.setHintTextColor(0xFFA9B7CA);
        field.setTextColor(Color.WHITE);
        field.setTextSize(18);
        box.addView(field,-1,px(54));
        final Dialog owner = panel;
        TextView submit = action(box,"Buscar en Open-Meteo", () -> {
            String term = field.getText().toString().trim();
            if (term.length() < 2) { note.setText("Escribe al menos dos letras."); return; }
            final long id = connection();
            if (id == -1) { note.setText("Comprueba tu conexión a Internet."); return; }
            InputMethodManager im = host.getSystemService(InputMethodManager.class);
            if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(),0);
            note.setText("Buscando…");
            View submitView = box.getChildAt(box.getChildCount()-1);
            submitView.setEnabled(false);
            new Thread(() -> {
                List<City> places;
                try { places = WeatherClient.search(term); }
                catch (IOException | RuntimeException e) { places = null; }
                final List<City> matches = places;
                main.post(() -> {
                    if (!active || panel != owner || !owner.isShowing()) return;
                    submitView.setEnabled(true);
                    if (matches == null) note.setText("No se pudo consultar. Inténtalo de nuevo.");
                    else if (matches.isEmpty()) note.setText("No se encontró la ciudad. Prueba con otro nombre.");
                    else results(matches,id);
                });
            }, "TVHome-city").start();
        });
        field.setOnEditorActionListener((v,code,event) -> {
            if (code != EditorInfo.IME_ACTION_SEARCH && code != EditorInfo.IME_ACTION_DONE) return false;
            if (submit.isEnabled()) submit.performClick();
            return true;
        });
        show(box,field);
    }

    private void results(List<City> places, long network) {
        LinearLayout box = begin("Selecciona tu ciudad");
        View first = null;
        for (City c : places) {
            TextView row = action(box,c.name,() -> {
                if (network == connection()) choose(true,c);
                else { dismiss(); Toast.makeText(host,"La red cambió. Vuelve a buscar.",Toast.LENGTH_SHORT).show(); }
            });
            if (first == null) first = row;
        }
        action(box,"Buscar de nuevo", this::search);
        show(box, first);
    }
}
