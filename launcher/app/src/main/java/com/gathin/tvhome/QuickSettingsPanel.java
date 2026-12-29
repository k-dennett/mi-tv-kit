package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.ColorDrawable;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** On-demand controls shared by the Home dialog and the standalone activity. */
final class QuickSettingsPanel {
    private final Activity host;
    private final Window window;
    private final PanelTasks tasks;
    private boolean closed, settingsOpened;
    private PanelTasks.Job wifiRead, memoryRead;
    private Map<Integer, Integer> reportedLevels;
    private boolean reloading;
    private Dialog devices, personalization;
    private Dialog audioChoice, audioConfirmation;
    private GoAudio audio;
    private GoBattery batteries;
    // A present key with a null value identifies a completed read with no level.
    private final Map<BluetoothDevice, GoBattery.Reading> batteryReadings = new HashMap<>();
    private List<String> lastNames, pairedOffline;
    private List<GoBluetooth.Link> audioSinks;
    private Map<Integer, BluetoothDevice> lastMissing;
    private long lastRead;
    private boolean reading, refreshPending;
    private int snapshot;
    private TextView btLabel;
    private InputManager inputs;
    private boolean linkEvents;
    private final BroadcastReceiver clockEvents;
    private final Runnable refresh = this::readDevices;
    private final BroadcastReceiver links = new BroadcastReceiver() {
        @SuppressWarnings("deprecation")
        @Override public void onReceive(Context c, Intent intent) {
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                stopBatteries();
                batteryReadings.clear();
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction())) {
                batteryReadings.remove(device);
            }
            changed();
        }
    };
    private final InputManager.InputDeviceListener monitor = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { changed(); }
        @Override public void onInputDeviceRemoved(int id) { changed(); }
        @Override public void onInputDeviceChanged(int id) { changed(); }
    };

    private void invalidateDevices() {
        ++snapshot;
        lastNames = null;
        lastMissing = null;
        audioSinks = null;
        btLabel.removeCallbacks(refresh);
    }

    private void changed() {
        if (closed || (inputs == null && !linkEvents)) return;
        invalidateDevices();
        refreshPending = true;
        btLabel.postDelayed(refresh, 350);
    }

    /** A single-use dialog. Close the listeners synchronously, even when Home itself is pausing. */
    static Dialog show(Activity host, int animationStyle, Consumer<Boolean> dismissed) {
        class HomeDialog extends Dialog {
            final QuickSettingsPanel panel;

            HomeDialog() {
                super(host, R.style.Theme_TvHome_LibraryPanel);
                setCanceledOnTouchOutside(true);
                Window window = getWindow();
                window.getAttributes().setTitle(host.getString(R.string.go_controls));
                window.setWindowAnimations(animationStyle);
                panel = new QuickSettingsPanel(host, window, true, this::dismiss);
            }

            @Override protected void onStop() {
                panel.close();
                super.onStop();
            }
        }
        HomeDialog dialog = new HomeDialog();
        dialog.setOnDismissListener(ignored -> dismissed.accept(dialog.panel.settingsOpened));
        dialog.show();
        return dialog;
    }

    private <T extends View> T findViewById(int id) { return window.findViewById(id); }

    QuickSettingsPanel(Activity host, Window window, boolean fromHome, Runnable dismiss) {
        this.host = host;
        this.window = window;
        tasks = new PanelTasks(host::runOnUiThread);
        window.setContentView(R.layout.activity_quick_settings);
        // Let the system dim the app underneath. Only the panel needs a drawing surface.
        window.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0x46 / 255f);
        NightMode.bind(findViewById(R.id.panel));
        findViewById(R.id.scrim).setOnClickListener(v -> dismiss.run());
        View wifi = button(R.id.controlWifi, R.drawable.ic_wifi, R.string.go_wifi,
                () -> {
                    if (wifiRead != null) wifiRead.cancel();
                    GoNetwork.showPanel(host, findViewById(R.id.controlWifi), this::readWifi);
                });
        wifi.setOnLongClickListener(v -> {
            SystemSettings.openPage(host, Settings.ACTION_WIFI_SETTINGS);
            return true;
        });

        View bt = button(R.id.controlBluetooth, R.drawable.ic_go_bt, R.string.go_bluetooth,
                this::showDevices);
        btLabel = bt.findViewById(R.id.status);
        btLabel.setText(R.string.go_bt_loading);
        View memory = button(R.id.controlMemory, R.drawable.ic_memory_go,
                fromHome ? R.string.go_memory : R.string.go_memory_info,
                () -> {
                    if (memoryRead != null) memoryRead.cancel();
                    MemoryAction.show(host, fromHome, this::readMemory);
                });
        View storage = button(R.id.controlStorage, R.drawable.ic_go_storage, R.string.go_storage,
                () -> SystemSettings.openPage(host, Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        View apps = button(R.id.controlApps, R.drawable.ic_apps, R.string.go_apps,
                () -> SystemSettings.openPage(host, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        View updates = button(R.id.controlUpdates, R.drawable.ic_go_updates, R.string.go_updates,
                () -> SystemSettings.openPlayUpdates(host));
        View settings = button(R.id.controlSettings, R.drawable.ic_settings, R.string.go_settings,
                () -> SystemSettings.openPage(host, Settings.ACTION_SETTINGS));
        settings.setOnLongClickListener(v -> {
            settingsOpened = true;
            personalization = LauncherSettings.showPanel(host, () -> {
                personalization = null;
                if (!closed) updateModes();
            });
            return true;
        });
        View sleep = button(R.id.controlSleep, R.drawable.ic_go_sleep, R.string.go_sleep,
                () -> GoSleep.show(host, this::updateModes));
        View cinema = button(R.id.controlCinema, R.drawable.ic_go_cinema, R.string.go_cinema,
                () -> {
                    NightMode.cycle(host);
                    updateModes();
                    NightMode.toast(host, "Modo nocturno · " + NightMode.status(host), Toast.LENGTH_SHORT).show();
                });
        cinema.setOnLongClickListener(v -> {
            NightMode.cycleStrength(host);
            updateModes();
            int level = NightMode.strength(host);
            String text = "Atenuación de la interfaz · " + level + " %";
            if (level == 0) text += " · Modo nocturno desactivado";
            else if (!NightMode.activeNow(host)) text += " de noche";
            NightMode.toast(host, text, Toast.LENGTH_SHORT).show();
            return true;
        });
        clockEvents = ClockRefresh.listen(host, () -> {
            NightMode.refresh();
            updateModes();
        });
        updateModes();
        sleep.setNextFocusRightId(cinema.getId());
        cinema.setNextFocusLeftId(sleep.getId());
        settings.setNextFocusDownId(sleep.getId());
        sleep.setNextFocusUpId(settings.getId());
        cinema.setNextFocusUpId(settings.getId());
        wifi.setNextFocusRightId(bt.getId());
        bt.setNextFocusLeftId(wifi.getId());
        wifi.setNextFocusDownId(memory.getId());
        bt.setNextFocusDownId(memory.getId());
        View[] rows = {memory,storage,apps,updates,settings};
        for (int i = 1; i < rows.length; ++i) {
            rows[i-1].setNextFocusDownId(rows[i].getId());
            rows[i].setNextFocusUpId(rows[i-1].getId());
        }
        TextView hint = findViewById(R.id.controlHint);
        View.OnFocusChangeListener guide = (v, focused) -> {
            if (!focused) return;
            if (v == wifi || v == bt) memory.setNextFocusUpId(v.getId());
            if (v == sleep || v == cinema) settings.setNextFocusDownId(v.getId());
            hint.setText(controlHint(v.getId()));
        };
        for (View control : new View[]{wifi, bt, memory, storage, apps, updates, settings, sleep, cinema})
            control.setOnFocusChangeListener(guide);
        String loading = host.getString(R.string.go_bt_loading);
        value(wifi, loading);
        value(memory, loading);
        value(storage, loading);
        wifi.requestFocus();
        // The view is still detached. Let the first layout and focus finish before querying services.
        wifi.post(this::startReadings);
    }

    static int controlHint(int id) {
        if (id == R.id.controlUpdates) return R.string.go_hint_updates;
        if (id == R.id.controlWifi) return R.string.go_hint_wifi;
        if (id == R.id.controlSettings) return R.string.go_hint_settings;
        if (id == R.id.controlCinema) return R.string.go_hint_cinema;
        return R.string.go_hint_normal;
    }

    private void startReadings() {
        if (closed || host.isFinishing() || host.isDestroyed()) return;
        readWifi();
        readMemory(-1);
        tasks.submit(QuickSettingsPanel::freeStorage,
                text -> value(findViewById(R.id.controlStorage), text));
        // No polling. Only watch hot-plug events while the control panel is visible.
        inputs = host.getSystemService(InputManager.class);
        if (inputs != null) inputs.registerInputDeviceListener(monitor, null);
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) {
            IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            filter.addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
            if (GoAudio.supported()) filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
            try {
                host.registerReceiver(links, filter);
                linkEvents = true;
            } catch (SecurityException ignored) { /* Manual refresh remains available. */ }
        }
        readDevices();
    }

    private static void value(View row, String text) {
        TextView status = row.findViewById(R.id.status);
        if (!text.contentEquals(status.getText())) status.setText(text);
        if (status.getVisibility() != View.VISIBLE) status.setVisibility(View.VISIBLE);
    }

    private void updateModes() {
        if (closed) return;
        View timer = findViewById(R.id.controlSleep);
        View cinema = findViewById(R.id.controlCinema);
        String time = GoSleep.status(host);
        value(timer, time);
        value(cinema, NightMode.status(host));
        ((ImageView) timer.findViewById(R.id.icon)).setColorFilter(
                time.equals(host.getString(R.string.go_sleep_off)) ? 0xFF879DB7 : 0xFF3291FF);
        ((ImageView) cinema.findViewById(R.id.icon)).setColorFilter(
                NightMode.activeNow(host) ? 0xFF8D82FD : 0xFF879DB7);
    }

    private void readWifi() {
        if (closed) return;
        Context app = host.getApplicationContext();
        if (wifiRead != null) wifiRead.cancel();
        wifiRead = tasks.submit(() -> GoNetwork.read(app, false),
                state -> GoNetwork.paintTile(findViewById(R.id.controlWifi), state));
    }

    private void readMemory(long recent) {
        if (closed) return;
        if (memoryRead != null) memoryRead.cancel();
        if (recent >= 0) {
            showMemory(recent);
            return;
        }
        Context app = host.getApplicationContext();
        memoryRead = tasks.submit(() -> {
            ActivityManager.MemoryInfo info = MemoryAction.memoryInfo(app.getSystemService(ActivityManager.class));
            return info == null ? -1L : info.availMem >> 20;
        }, this::showMemory);
    }

    private void showMemory(long free) {
        value(findViewById(R.id.controlMemory), free < 0 ? "Sin lectura" : free + " MB libres");
    }

    private static String freeStorage() {
        try {
            StatFs data = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            return String.format(new Locale("es"), "%.1f GB libres", data.getAvailableBytes() / 1_000_000_000d);
        } catch (RuntimeException unavailable) { return "Sin lectura"; }
    }

    private void readDevices() {
        refreshPending = false;
        if (reading) return; // A stale completion starts the replacement after the debounce.
        reading = true;
        int token = snapshot;
        Context app = host.getApplicationContext();
        tasks.submit(() -> new GoBluetooth.Report(app), report -> {
            reading = false;
            if (closed || host.isFinishing() || host.isDestroyed()) return;
            if (token != snapshot) {
                if (!refreshPending) readDevices();
                return;
            }
            lastRead = SystemClock.elapsedRealtime();
            lastNames = report.names;
            pairedOffline = report.offline;
            audioSinks = report.sinks;
            lastMissing = report.missing;
            reportedLevels = report.reported;
            lowNotice(lastNames, reportedLevels);
            acknowledgeRefresh();
            if (devices != null && devices.isShowing()) showLevels();
        });
    }

    private void showLevels() {
        Dialog dialog = devices;
        // BLE can raise link events while we read. Keep one reader per dialog
        // and apply results by bonded identity after each device list refresh.
        batteryReadings.keySet().retainAll(lastMissing.values());
        renderLevels(true);
        if (batteries == null && !lastMissing.isEmpty()) {
            batteries = new GoBattery(host, (device, level) -> {
                if (devices != dialog || !dialog.isShowing()) return;
                if (lastMissing != null && !lastMissing.containsValue(device)) return;
                batteryReadings.put(device, level);
                if (lastMissing != null) renderLevels(false);
            });
        }
        if (batteries != null) batteries.read(lastMissing.values());
    }

    private void renderLevels(boolean resetScroll) {
        List<String> names = new ArrayList<>(lastNames);
        Map<Integer, Integer> percentages = new HashMap<>(reportedLevels);
        lastMissing.forEach((row, device) -> {
            GoBattery.Reading saved = batteryReadings.get(device);
            if (saved != null) {
                String name = names.get(row);
                names.set(row, saved.multiple
                        ? host.getString(R.string.go_bt_battery_min, name, saved.percent)
                        : GoBluetooth.withLevel(name, saved.percent));
                percentages.put(row, saved.percent);
            }
        });
        lowNotice(names, percentages);
        BluetoothDevice single = names.size() == 1 ? lastMissing.get(0) : null;
        String unavailable = single != null && batteryReadings.containsKey(single)
                ? host.getString(R.string.go_bt_battery_unavailable) : null;
        render(devices.findViewById(R.id.goDeviceNames), describeBatteryRows(names, percentages, unavailable),
                resetScroll);
    }

    private void render(TextView list, List<String> names, boolean resetScroll) {
        String label = names.isEmpty() ? "Sin dispositivos conectados" : android.text.TextUtils.join("\n", names);
        if (pairedOffline != null && !pairedOffline.isEmpty()) {
            label += "\n\nVinculados sin conexión\n" + android.text.TextUtils.join("\n", pairedOffline);
        }
        if (label.contentEquals(list.getText())) return;
        list.setText(label);
        if (resetScroll) ((View) list.getParent()).scrollTo(0, 0);
    }

    private void stopBatteries() {
        if (batteries != null) batteries.cancel();
        batteries = null;
    }

    private String summary(List<String> names) {
        if (names.isEmpty()) return host.getString(R.string.go_bt_empty);
        if (names.size() == 1) return names.get(0);
        return names.size() + " conectados";
    }

    static List<String> describeBatteryRows(List<String> names, Map<Integer, Integer> levels, String unavailable) {
        List<String> result = new ArrayList<>(names);
        for (int row = 0; row < names.size(); ++row) {
            Integer percent = levels.get(row);
            if (percent == null && unavailable != null && names.size() == 1)
                result.set(row, names.get(row) + " · " + unavailable);
            else if (percent != null && GoBluetooth.low(percent))
                result.set(row, names.get(row) + " · Batería baja");
        }
        return result;
    }

    private void lowNotice(List<String> names, Map<Integer, Integer> levels) {
        int low = 101;
        for (int n : levels.values()) if (GoBluetooth.low(n)) low = Math.min(low, n);
        ImageView icon = findViewById(R.id.controlBluetooth).findViewById(R.id.icon);
        for (Map.Entry<Integer,Integer> e : levels.entrySet()) {
            String title = names.get(e.getKey());
            int sep = title.lastIndexOf(" · ");
            KitAlerts.battery(sep < 0 ? title : title.substring(0, sep), e.getValue());
        }
        String label = low <= 20 ? "Batería baja · " + low + " %" : summary(names);
        if (!label.contentEquals(btLabel.getText())) {
            if (low <= 20) icon.setColorFilter(0xFFFFA32B);
            else icon.clearColorFilter();
            btLabel.setText(label);
        }
        if (devices != null && devices.isShowing()) {
            TextView header = devices.findViewById(R.id.goDeviceStatus);
            header.setTextColor(low <= 20 ? 0xFFFFBB65 : 0xFFB7C6D9);
            if (low <= 20) header.setText("Batería baja · " + low + " %");
            else header.setText(R.string.go_bt_detected);
        }
    }

    private void acknowledgeRefresh() {
        if (!reloading || devices == null || !devices.isShowing()) return;
        reloading = false;
        TextView button = devices.findViewById(R.id.goReloadDevices);
        button.setText("✓ Lista actualizada");
        button.removeCallbacks(resetRefresh);
        button.postDelayed(resetRefresh, 1300);
    }
    private final Runnable resetRefresh = () -> {
        if (devices != null && !reloading)
            ((TextView) devices.findViewById(R.id.goReloadDevices)).setText(R.string.go_bt_reload);
    };

    private void showDevices() {
        if (devices != null) return;
        Dialog d = new Dialog(host);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.go_devices);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setDimAmount(0.55f);
            w.setGravity(Gravity.CENTER);
            w.setLayout(Math.round(410 * host.getResources().getDisplayMetrics().density),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        d.setOnDismissListener(v -> {
            if (devices == d) {
                d.findViewById(R.id.goReloadDevices).removeCallbacks(resetRefresh);
                reloading = false;
                devices = null;
                stopAudio();
                stopBatteries();
                batteryReadings.clear();
            }
        });
        TextView reload = d.findViewById(R.id.goReloadDevices);
        TextView reconnect = d.findViewById(R.id.goReconnectAudio);
        GoFeedback.bind(reload);
        GoFeedback.bind(d.findViewById(R.id.goAddDevice));
        if (GoAudio.supported()) {
            reconnect.setVisibility(View.VISIBLE);
            GoFeedback.bind(reconnect);
            reconnect.setOnClickListener(v -> chooseAudio(d, reconnect));
        }
        reload.setOnClickListener(v -> {
            if (reloading) return;
            reloading = true;
            reload.setText("Actualizando…");
            ((TextView) d.findViewById(R.id.goDeviceNames)).setText(R.string.go_bt_loading);
            stopBatteries();
            batteryReadings.clear();
            invalidateDevices();
            readDevices();
        });
        d.findViewById(R.id.goAddDevice).setOnClickListener(v -> {
            d.dismiss();
            openAccessories();
        });
        devices = d;
        NightMode.show(d);
        reload.requestFocus();
        if (reading || refreshPending) return;
        if (lastNames != null && SystemClock.elapsedRealtime() - lastRead < 5_000) showLevels();
        else readDevices();
    }

    private void chooseAudio(Dialog dialog, TextView button) {
        if (audio != null || audioChoice != null || audioConfirmation != null) return;
        if (audioSinks == null || audioSinks.isEmpty()) {
            int message = audioSinks == null ? R.string.go_bt_loading : R.string.go_audio_no_sinks;
            NightMode.toast(host, message, Toast.LENGTH_SHORT).show();
            return;
        }
        List<GoBluetooth.Link> choices = new ArrayList<>(audioSinks);
        String[] names = new String[choices.size()];
        Map<String, Integer> occurrences = new HashMap<>();
        for (int i = 0; i < choices.size(); ++i) {
            String name = choices.get(i).name;
            int count = occurrences.merge(name.toLowerCase(Locale.ROOT), 1, Integer::sum);
            names[i] = count == 1 ? name : name + " (" + count + ")";
        }
        audioChoice = new AlertDialog.Builder(host)
                .setTitle(R.string.go_audio_choose)
                .setItems(names, (ignored, selected) -> connectAudio(dialog, button, choices.get(selected), null))
                .create();
        audioChoice.setOnDismissListener(ignored -> audioChoice = null);
        NightMode.show(audioChoice);
    }

    private void connectAudio(Dialog dialog, TextView button, GoBluetooth.Link selected, BluetoothDevice previous) {
        if (closed || devices != dialog || !dialog.isShowing()) return;
        button.setText(previous == null ? R.string.go_audio_connecting : R.string.go_audio_switching);
        audio = new GoAudio(host.getApplicationContext(), selected.device, previous,
                other -> {
                    audio = null;
                    if (closed || devices != dialog || !dialog.isShowing()) return;
                    button.setText(R.string.go_audio_reconnect);
                    confirmAudioSwitch(dialog, button, selected, other);
                },
                message -> {
                    audio = null;
                    if (closed || devices != dialog || !dialog.isShowing()) return;
                    button.setText(R.string.go_audio_reconnect);
                    NightMode.toast(host, message, Toast.LENGTH_LONG).show();
                    changed();
                });
        audio.start();
    }

    @SuppressLint("MissingPermission") // The audio action is only offered on Android 9.
    private void confirmAudioSwitch(Dialog dialog, TextView button, GoBluetooth.Link selected, BluetoothDevice other) {
        String name = GoBluetooth.label(other.getName());
        if (name.isEmpty()) name = host.getString(R.string.go_audio_current_accessory);
        AlertDialog confirmation = new AlertDialog.Builder(host)
                .setTitle(R.string.go_audio_switch_question)
                .setMessage(host.getString(R.string.go_audio_switch_message, name, selected.name))
                .setNegativeButton(R.string.go_audio_cancel, null)
                .setPositiveButton(R.string.go_audio_switch, (ignored, which) ->
                        connectAudio(dialog, button, selected, other))
                .create();
        audioConfirmation = confirmation;
        confirmation.setOnDismissListener(ignored -> {
            if (audioConfirmation == confirmation) audioConfirmation = null;
        });
        NightMode.show(confirmation);
        confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private void stopAudio() {
        if (audioChoice != null) audioChoice.dismiss();
        if (audioConfirmation != null) audioConfirmation.dismiss();
        if (audio != null) audio.detach();
        audio = null;
    }

    private void openAccessories() {
        Intent add = new Intent("com.google.android.intent.action.CONNECT_INPUT")
                .setPackage("com.android.tv.settings");
        Intent standard = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        if (add.resolveActivity(host.getPackageManager()) != null) open(add);
        else if (standard.resolveActivity(host.getPackageManager()) != null) open(standard);
        else {
            SystemSettings.openPage(host, Settings.ACTION_SETTINGS);
            NightMode.toast(host, R.string.go_bt_hint, Toast.LENGTH_LONG).show();
        }
    }

    private void open(Intent intent) {
        try {
            host.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            NightMode.toast(host, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private View button(int id, int icon, int title, Runnable action) {
        View row = findViewById(id);
        ((ImageView) row.findViewById(R.id.icon)).setImageResource(icon);
        ((TextView) row.findViewById(R.id.title)).setText(title);
        GoFeedback.bind(row);
        row.setOnClickListener(v -> action.run());
        return row;
    }

    void close() {
        if (closed) return;
        closed = true;
        host.unregisterReceiver(clockEvents);
        stopAudio();
        tasks.close();
        invalidateDevices();
        stopBatteries();
        batteryReadings.clear();
        if (inputs != null) {
            inputs.unregisterInputDeviceListener(monitor);
            inputs = null;
        }
        if (linkEvents) {
            host.unregisterReceiver(links);
            linkEvents = false;
        }
        if (devices != null) devices.dismiss();
        if (personalization != null) personalization.dismiss();
        reportedLevels = null;
        GoNetwork.dismiss(host);
        GoSleep.dismiss();
        MemoryAction.dismiss();
    }
}
