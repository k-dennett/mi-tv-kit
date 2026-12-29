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
    private final TextView temp, title, detail, tomorrow;
    private final ImageView icon;
    private City city;
    private Reading sample, rendered;
    private long networkId = -1, next;
    private boolean active, focused, manual, enabled, immediate;
    private long stableAt, probeAt;
    private int failures, probes;
    private Thread job;
    private WeatherClient forecastRequest, cityRequest;
    private PanelTasks searches;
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
        tomorrow = a.findViewById(R.id.kitTomorrow);
        button.setOnClickListener(v -> {
            if (freshForecast()) forecast();
            else menu();
        });
        button.setOnLongClickListener(v -> { menu(); return true; });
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
                sample = new Reading(prefs.getInt("degrees",0), prefs.getInt("code",0), prefs.getBoolean("day",true),
                        DailyForecast.decode(prefs.getString("daily", "")), prefs.getLong("midnight", 0));
                next = prefs.contains("daily") ? prefs.getLong("next", 0) : 0;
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
                 .putLong("next",next).putString("daily", DailyForecast.encode(sample.days))
                 .putLong("midnight", sample.midnight);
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
        if (forecastRequest != null) forecastRequest.cancel();
        forecastRequest = null;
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
        if (!ClockRefresh.valid(System.currentTimeMillis())) {
            // The network can validate before Android sets the time. Wait for ClockRefresh
            // instead of spending retries on requests that require a valid clock.
            cancel();
            stableAt = 0;
            // The entire clock block (including this button) stays hidden until sync.
            placeholder("Clima", host.getString(R.string.kit_clock_waiting));
            return;
        }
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
        if (sample != null && sample.days != null && sample.midnight <= System.currentTimeMillis()) next = 0;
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
        WeatherClient client = new WeatherClient();
        forecastRequest = client;
        job = new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try {
                if (generation != token) return;
                City place = fixed == null ? client.detect() : fixed;
                if (generation != token || Thread.currentThread().isInterrupted()) return;
                Reading data = client.current(place);
                if (generation == token) main.post(() -> finish(token, place, data));
            } catch (IOException | RuntimeException unavailable) {
                if (generation == token) main.post(() -> finish(token, null, null));
            }
        }, "TVHome-weather");
        job.start();
    }

    private void finish(int token, City place, Reading data) {
        if (!active || generation != token) return;
        job = null;
        forecastRequest = null;
        if (connection() != networkId || !ClockRefresh.valid(System.currentTimeMillis())) { refresh(); return; }
        sample = data;
        long delay;
        if (data != null) {
            city = place;
            failures = 0;
            long left = data.midnight - System.currentTimeMillis();
            delay = left > 0 && left < HOUR ? left + 1000 : HOUR;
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
        hideForecast();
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
        if (sample == rendered) return;
        rendered = sample;
        Sky sky = new Sky(sample.code, sample.day);
        String summary = sky.summary;
        int art = sky.art;
        temp.setVisibility(View.VISIBLE);
        temp.setText(sample.degrees + "°");
        title.setText(shortName(city));
        detail.setText(summary);
        icon.setImageResource(art);
        button.setContentDescription(city.name + ", " + sample.degrees + " grados Celsius, " + summary
                + (hasForecast() ? ". OK para ver cinco días" : ""));
        refreshTomorrow();
    }

    void refreshTomorrow() {
        if (tomorrow != null) {
            if (rendered == sample && hasForecast() && KitOptions.on(host, KitOptions.TOMORROW)) {
                DailyForecast day = sample.days[0];
                Drawable artTomorrow = host.getDrawable(new Sky(day.code, true).art);
                artTomorrow.setBounds(0,0,px(18),px(18));
                tomorrow.setCompoundDrawables(artTomorrow, null, null, null);
                tomorrow.setText("Mañana   " + day.high + "° / " + day.low + "°");
                tomorrow.setVisibility(View.VISIBLE);
            } else tomorrow.setVisibility(View.GONE);
        }
    }

    private boolean freshForecast() {
        return hasForecast() && networkId == connection();
    }

    void hideForecast() {
        // The forecast lives outside the clock block. A dialog can cover Home when the
        // clock changes, so force a fresh render once Home gets focus again.
        rendered = null;
        if (tomorrow != null) tomorrow.setVisibility(View.GONE);
    }

    private boolean hasForecast() {
        long now = System.currentTimeMillis();
        return sample != null && city != null && sample.days != null && next > SystemClock.elapsedRealtime()
                && ClockRefresh.valid(now) && sample.midnight > now;
    }

    private void forecast() {
        LinearLayout box = begin(shortName(city));
        label(box, "Próximos cinco días", 15);
        LinearLayout row = new LinearLayout(host);
        row.setPadding(0, px(14), 0, px(12));
        box.addView(row, -1, -2);
        for (int i = 0; i < sample.days.length; i++) {
            DailyForecast d = sample.days[i];
            LinearLayout col = new LinearLayout(host);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(i == 0 ? 0x334793D7 : 0x13FFFFFF);
            bg.setCornerRadius(px(14));
            col.setBackground(bg);
            col.setPadding(0,px(10),0,px(9));
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) slot.leftMargin = px(9);
            row.addView(col, slot);
            label(col, i == 0 ? "Mañana" : d.label(),16).setSingleLine();
            Sky sky = new Sky(d.code,true);
            ImageView symbol = new ImageView(host);
            symbol.setImageResource(sky.art);
            symbol.setContentDescription(sky.summary);
            if (d.code <= 1) symbol.setColorFilter(0xFFFFD573);
            col.addView(symbol,px(36),px(36));
            label(col,d.high + "° / " + d.low + "°",18).setTextColor(Color.WHITE);
            label(col,d.rain < 0 ? "—" : d.rain + " %",14).setTextColor(0xFFADDCFF);
        }
        label(box, "Máxima y mínima en °C   ·   Probabilidad de precipitación   ·   Open-Meteo",13);
        TextView settings = action(box, "Opciones del clima", this::menu);
        show(box, settings, 660);
    }

    private void releasePanel() {
        panel = null;
        if (searches != null) searches.close();
        searches = null;
        if (cityRequest != null) cityRequest.cancel();
        cityRequest = null;
    }

    void dismiss() {
        Dialog closing = panel;
        releasePanel();
        if (closing != null) closing.dismiss();
    }

    private int px(int count) { return Math.round(dp * count); }
    private LinearLayout begin(String caption) {
        dismiss();
        panel = new Dialog(host);
        panel.setOnDismissListener(closed -> {
            if (panel == closed) releasePanel(); // Back, including while a search is still in flight.
        });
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
    private void show(LinearLayout box, View focus) { show(box, focus, 478); }

    private void show(LinearLayout box, View focus, int width) {
        panel.setContentView(box);
        Window w = panel.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(.54f);
            w.setLayout(Math.min(px(width), host.getResources().getDisplayMetrics().widthPixels - px(40)), -2);
        }
        NightMode.show(panel);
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
        searches = new PanelTasks(main::post);
        TextView submit = action(box,"Buscar en Open-Meteo", () -> {
            String term = field.getText().toString().trim();
            if (term.length() < 2) { note.setText("Escribe al menos dos letras."); return; }
            final long id = connection();
            if (id == -1) { note.setText("Comprueba tu conexión a Internet."); return; }
            if (!ClockRefresh.valid(System.currentTimeMillis())) { note.setText(R.string.kit_clock_waiting); return; }
            InputMethodManager im = host.getSystemService(InputMethodManager.class);
            if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(),0);
            note.setText("Buscando…");
            View submitView = box.getChildAt(box.getChildCount()-1);
            submitView.setEnabled(false);
            WeatherClient client = new WeatherClient();
            cityRequest = client;
            searches.submit(() -> {
                try { return client.search(term); }
                catch (IOException | RuntimeException e) { return null; }
            }, matches -> {
                if (!active || panel != owner || !owner.isShowing()) return;
                cityRequest = null;
                submitView.setEnabled(true);
                if (matches == null) note.setText("No se pudo consultar. Inténtalo de nuevo.");
                else if (matches.isEmpty()) note.setText("No se encontró la ciudad. Prueba con otro nombre.");
                else results(matches, id);
            });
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
                else { dismiss(); NightMode.toast(host,"La red cambió. Vuelve a buscar.",Toast.LENGTH_SHORT).show(); }
            });
            if (first == null) first = row;
        }
        action(box,"Buscar de nuevo", this::search);
        show(box, first);
    }
}
