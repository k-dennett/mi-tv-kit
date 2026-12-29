package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Locale;

/** Small per-Stick choices, independent of the installed theme and the recovery copy. */
final class KitOptions {
    static final String EXTRA_ROWS = "extra_rows", SECOND = "second";
    static final String DEVICE = "device", TOMORROW = "tomorrow", SSID = "ssid",
            SECONDS = "seconds", WIFI = "wifi", BT = "bt", LOSS = "disconnect", BATTERY = "battery";
    static final String DIM_CLOCK = "dim_clock";
    private static final String CINEMA = "cinema_mode", DEPTH = "cinema_depth";

    record Option(String key, String label, String help) {
        boolean night() { return CINEMA.equals(key) || DEPTH.equals(key); }
        boolean affectsAlerts() {
            return WIFI.equals(key) || BT.equals(key) || LOSS.equals(key) || BATTERY.equals(key);
        }
    }

    record Grid(int widthDp, int columns) {
        static final Option[] HEADER = {
                new Option(SECONDS, "Segundos del reloj", "Muestra los segundos en el reloj de Inicio."),
                new Option(TOMORROW, "Clima de mañana", "Con el clima activo, muestra el pronóstico de mañana junto a la fecha."),
                new Option(DEVICE, "Nombre del Stick", "Muestra el nombre del Stick para reconocerlo al transmitir."),
                new Option(SSID, "Nombre del Wi-Fi", "Muestra la red conectada en Inicio. Requiere el permiso de ubicación aproximada.")
        };
        static final Option[] DISPLAY = {
                new Option(CINEMA, "Modo nocturno", "Auto atenúa los menús de 19:00 a 07:00 si el reloj está en hora. El vídeo conserva su brillo."),
                new Option(DEPTH, "Atenuación de la interfaz", "Pulsa OK para cambiar la intensidad. El 0 % apaga el modo nocturno."),
                new Option(DIM_CLOCK, "Salvapantallas tenue", "Atenúa el reloj del salvapantallas incluso con el modo nocturno apagado.")
        };
        static final Option[] ALERTS = {
                new Option(WIFI, "Avisos de Wi-Fi", "Avisa cuando el Stick se conecta a una red Wi-Fi."),
                new Option(BT, "Avisos de Bluetooth", "Avisa cuando se conecta un accesorio Bluetooth."),
                new Option(LOSS, "Avisar también al desconectar", "Incluye las desconexiones en los avisos de Wi-Fi y Bluetooth activos."),
                new Option(BATTERY, "Avisar con batería baja (20 %)", "Avisa si un accesorio indica que le queda un 20 % de batería o menos.")
        };

        static Grid forScreen(int screenDp, float fontScale) {
            int available = screenDp - 48;
            float scale = Math.max(1f, fontScale);
            // Allow for the panel padding, cell margins and the longest label with its value.
            int columns = available >= 44 + 2 * (38 + 270 * scale) ? 2 : 1;
            return new Grid(Math.min(available, Math.round(824 * scale)), columns);
        }

        int leftOf(int i) { return i % columns == 0 ? -1 : i - 1; }
        int above(int i) { return i < columns ? -1 : i - columns; }
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("kit_home", Context.MODE_PRIVATE);
    }
    static boolean on(Context c, String key) { return prefs(c).getBoolean(key, true); }

    // Read the saved second-row switch until a row count is chosen.
    static int extraRows(Context c) {
        SharedPreferences p = prefs(c);
        return savedRows(p.getInt(EXTRA_ROWS, -1), p.getBoolean(SECOND, true));
    }

    static int savedRows(int count, boolean second) {
        return count < 0 ? (second ? 1 : 0) : Math.min(count, KitShelf.MAX_EXTRA_ROWS);
    }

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

    record Header(int extraRows, boolean device, boolean tomorrow, boolean ssid, boolean seconds) {
        boolean needsLayout(Header previous) { return extraRows != previous.extraRows; }
    }

    static Header headerOptions(Context c) {
        SharedPreferences p = prefs(c);
        return new Header(extraRows(c), p.getBoolean(DEVICE, true),
                p.getBoolean(TOMORROW, true), p.getBoolean(SSID, true), p.getBoolean(SECONDS, true));
    }

    static void seconds(Activity a, String mode, boolean show) {
        TextClock clock = a.findViewById(R.id.clock);
        clock.setFormat12Hour(show ? "h:mm:ss" : "h:mm");
        clock.setFormat24Hour(show ? "HH:mm:ss" : "HH:mm");
        // Rebuild both patterns. Forcing 12 or 24 hours overwrote the other one last time.
        ClockFormat.apply(clock, mode);
        TextClock period = a.findViewById(R.id.ampm);
        period.setFormat12Hour("a");
        period.setFormat24Hour("");
        ClockFormat.apply(period, mode);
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

    private static void paintNight(Activity a, View cell, Option option) {
        String state;
        if (option.key.equals(CINEMA)) state = NightMode.status(a);
        else {
            int level = NightMode.strength(a);
            state = level + " %";
            if (level != 0 && !NightMode.activeNow(a)) state += " de noche";
        }
        TextView status = cell.findViewById(R.id.status);
        status.setText(state);
        cell.setContentDescription(option.label + ", " + state);
    }

    private static void refreshNight(Activity a, Option[] group, View[] cells) {
        for (int i = 0; i < cells.length; ++i)
            if (group[i].night()) paintNight(a, cells[i], group[i]);
    }

    private static View optionCell(Activity a, LinearLayout row, Option[] group, int index, View[] cells) {
        Option option = group[index];
        if (!option.night()) {
            Switch toggle = (Switch) a.getLayoutInflater().inflate(R.layout.kit_option_switch, row, false);
            toggle.setText(option.label);
            toggle.setChecked(on(a, option.key));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                prefs(a).edit().putBoolean(option.key, checked).apply();
                if (option.affectsAlerts()) KitAlerts.optionsChanged();
            });
            return toggle;
        }
        View cell = a.getLayoutInflater().inflate(R.layout.kit_option, row, false);
        TextView label = cell.findViewById(R.id.title);
        label.setText(option.label);
        paintNight(a, cell, option);
        cell.setOnClickListener(v -> {
            if (option.key.equals(CINEMA)) NightMode.cycle(a);
            else NightMode.cycleStrength(a);
            // Changing either setting can also change the other one's value.
            refreshNight(a, group, cells);
        });
        return cell;
    }

    static View bindGroup(Activity a, LinearLayout list, TextView help, Grid grid, Option[] group, View up) {
        View[] cells = new View[group.length];
        LinearLayout row = null;
        for (int i = 0; i < cells.length; ++i) {
            int left = grid.leftOf(i), above = grid.above(i);
            if (left < 0) {
                row = new LinearLayout(a);
                row.setBaselineAligned(false);
                list.addView(row, -1, -2);
            }
            Option option = group[i];
            View cell = optionCell(a, row, group, i, cells);
            cells[i] = cell;
            cell.setId(View.generateViewId());
            row.addView(cell);
            if (left >= 0) {
                cells[left].setNextFocusRightId(cell.getId());
                cell.setNextFocusLeftId(cells[left].getId());
            }
            if (above >= 0) {
                cells[above].setNextFocusDownId(cell.getId());
                cell.setNextFocusUpId(cells[above].getId());
            } else if (up != null) {
                cell.setNextFocusUpId(up.getId());
            }
            cell.setOnFocusChangeListener((v, focused) -> {
                if (focused) help.setText(option.help);
            });
            GoFeedback.bind(cell, 14f);
        }
        if (group == Grid.DISPLAY) {
            // Settings can be a separate activity or a dialog above another app.
            View.OnAttachStateChangeListener watch = new View.OnAttachStateChangeListener() {
                private android.content.BroadcastReceiver clock;
                @Override public void onViewAttachedToWindow(View view) {
                    clock = ClockRefresh.listen(a, () -> {
                        NightMode.refresh();
                        refreshNight(a, group, cells);
                    });
                }
                @Override public void onViewDetachedFromWindow(View view) {
                    a.unregisterReceiver(clock);
                    clock = null;
                }
            };
            list.addOnAttachStateChangeListener(watch);
            if (list.isAttachedToWindow()) watch.onViewAttachedToWindow(list);
        }
        return cells[0];
    }

    private KitOptions() {}
}
