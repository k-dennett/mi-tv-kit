package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The same controls in the standalone launcher settings and over the control panel. */
final class LauncherSettings {
    private final Activity host;
    private final View root;
    private static final String LAST_PAGE = "settings_page";
    private static final int[] LAYOUTS = {R.layout.kit_settings_design, R.layout.kit_settings_header,
            R.layout.kit_settings_display, R.layout.kit_settings_alerts, R.layout.kit_settings_info};
    private static final int[] HINTS = {R.string.kit_design_hint, R.string.kit_header_hint,
            R.string.kit_display_hint, R.string.kit_alerts_hint, R.string.kit_info_hint};
    private final View[] tabs = new View[LAYOUTS.length];
    private final View[] pages = new View[LAYOUTS.length];
    private final Config config;
    private final Runnable reorder;
    private KitOptions.Grid grid;
    private int currentPage = -1;
    private int eligible = -1, previewColumns, previewRows;
    private PanelTasks counts;
    private KitGridPreview preview;
    private TextView capacity, help;

    private <T extends View> T findViewById(int id) { return root.findViewById(id); }

    static Dialog showPanel(Activity host, Runnable onClose) {
        Dialog panel = new Dialog(host);
        panel.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Config config = Config.load(host);
        panel.setContentView(layout(config));
        Window window = panel.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setDimAmount(.55f);
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        panel.setOnDismissListener(ignored -> {
            if (!host.isFinishing() && !host.isDestroyed()) onClose.run();
        });
        new LauncherSettings(host, panel.findViewById(android.R.id.content), config, null);
        NightMode.show(panel);
        return panel;
    }

    static int layout(Config config) {
        return KitShelf.enabled(config) ? R.layout.kit_options : R.layout.activity_launcher_settings;
    }

    private final SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
    private TextView[] rowChoices;
    private int[] dockOpacities;
    private TextView[] dockChoices;
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private final TextView[] clockChoices = new TextView[CLOCK_FORMATS.length];
    private TextView wallpaperChoice;
    private TextView animationsChoice;
    private TextView advancedChoice;
    private TextView followThemeChoice;
    private TextView openOnStartChoice;
    private int columns;
    private int rowsBelowDock;
    private int dockOpacity;
    private String clockFormat;
    private final boolean lake;
    private boolean animations;
    private boolean advancedEffects;

    LauncherSettings(Activity host, View root, Config config, Runnable reorder) {
        this.host = host;
        this.root = root;
        choices = host.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        this.config = config;
        this.reorder = reorder;
        lake = KitShelf.enabled(config);
        columns = config.columns;
        rowsBelowDock = config.rowsBelowDock;
        dockOpacity = config.dockOpacity;
        clockFormat = config.clockFormat;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;

        if (host.getResources().getBoolean(R.bool.rtl_menu_bar))
            root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (lake) {
            bindKit();
        } else {
            bindDesign();
            bindHeader();
            bindDisplay();
            GoFeedback.bindChoices(root);
            refresh();
            View button = findViewById(R.id.reorderChoice);
            if (button.getVisibility() == View.VISIBLE) button.requestFocus();
            else selected(columnChoices).requestFocus();
        }
    }

    private void bindDesign() {
        View reorderChoice = findViewById(R.id.reorderChoice);
        if (config.launcherSettingsButton && reorder != null) {
            reorderChoice.setVisibility(View.VISIBLE);
            reorderChoice.setOnClickListener(v -> reorder.run());
        } else {
            reorderChoice.setVisibility(View.GONE);
        }
        int[] ids = {R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7};
        for (int i = 0; i < ids.length; i++) {
            final int value = i + 4;
            columnChoices[i] = findViewById(ids[i]);
            columnChoices[i].setOnClickListener(v -> {
                if (columns == value) return;
                columns = value;
                choices.edit().putInt("columns", value).apply();
                changed();
                refresh();
            });
        }
        int[] rowIds = {R.id.rows0, R.id.rows1, R.id.rows2, R.id.rows3};
        rowChoices = new TextView[lake ? KitShelf.MAX_EXTRA_ROWS + 1 : rowIds.length];
        for (int i = 0; i < rowChoices.length; i++) {
            final int value = i;
            rowChoices[i] = findViewById(rowIds[i]);
            rowChoices[i].setOnClickListener(v -> {
                if (rowsBelowDock == value) return;
                rowsBelowDock = value;
                if (lake) KitOptions.prefs(host).edit().putInt(KitOptions.EXTRA_ROWS, value).apply();
                else choices.edit().putInt(Config.ROWS_BELOW_DOCK_KEY, value).apply();
                changed();
                refresh();
            });
        }
        // The lake starts at 85%. Allow returning to that value without resetting other choices.
        dockOpacities = lake ? new int[]{100, 85, 70, 50, 30} : new int[]{100, 70, 50, 30};
        int[] dockIds = lake ? new int[]{R.id.dock100, R.id.dock85, R.id.dock70, R.id.dock50, R.id.dock30}
                : new int[]{R.id.dock100, R.id.dock70, R.id.dock50, R.id.dock30};
        dockChoices = new TextView[dockIds.length];
        for (int i = 0; i < dockIds.length; i++) {
            final int value = dockOpacities[i];
            dockChoices[i] = findViewById(dockIds[i]);
            dockChoices[i].setOnClickListener(v -> {
                if (dockOpacity == value) return;
                dockOpacity = value;
                choices.edit().putInt(Config.DOCK_OPACITY_KEY, value).apply();
                if (!lake) changed();
                refresh();
            });
        }
        if (host.getResources().getBoolean(R.bool.rtl_app_grid)) {
            reverseRow(columnChoices);
            reverseRow(rowChoices);
            reverseRow(dockChoices);
        }
        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnClickListener(v -> {
            animations = !animations;
            if (!animations) advancedEffects = false;
            choices.edit().putBoolean("animations", animations)
                    .putBoolean("advanced_effects", advancedEffects).apply();
            changed();
            refresh();
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnClickListener(v -> {
            if (advancedEffects) {
                setAdvanced(false);
            } else {
                NightMode.show(new AlertDialog.Builder(host)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .create());
            }
        });
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (!hasOnTvChoices()) return;
            if (lake) {
                NightMode.show(new AlertDialog.Builder(host)
                        .setTitle(R.string.kit_reset)
                        .setMessage(R.string.kit_reset_help)
                        .setPositiveButton(R.string.kit_reset_ok, (dialog, which) -> resetTheme())
                        .setNegativeButton(android.R.string.cancel, null).create());
            } else resetTheme();
        });
        if (!lake) return;
        preview = findViewById(R.id.kitPreview);
        capacity = findViewById(R.id.kitCapacity);
        for (int i = 0; i < columnChoices.length; i++) {
            int count = i + 4;
            columnChoices[i].setNextFocusUpId(tabs[0].getId());
            columnChoices[i].setOnFocusChangeListener((v, focused) -> {
                if (focused) help.setText(R.string.kit_columns_hint);
                updatePreview(focused ? count : columns, rowsBelowDock);
            });
        }
        for (int i = 0; i < rowChoices.length; i++) {
            int count = i;
            rowChoices[i].setOnFocusChangeListener((v, focused) -> {
                if (focused) help.setText(R.string.kit_rows_hint);
                updatePreview(columns, focused ? count : rowsBelowDock);
            });
        }
        for (View choice : dockChoices) hint(choice, R.string.kit_opacity_hint);
        hint(animationsChoice, R.string.kit_animations_hint);
        hint(advancedChoice, R.string.kit_effects_hint);
        hint(followThemeChoice, R.string.kit_reset_help);
        hint(reorderChoice, R.string.reorder_hint);
        countShortcuts();
    }

    private void bindHeader() {
        int[] clockIds = {R.id.clockSystem, R.id.clock12, R.id.clock24};
        for (int i = 0; i < clockIds.length; i++) {
            final String value = CLOCK_FORMATS[i];
            clockChoices[i] = findViewById(clockIds[i]);
            clockChoices[i].setOnClickListener(v -> {
                if (value.equals(clockFormat)) return;
                clockFormat = value;
                choices.edit().putString(Config.CLOCK_FORMAT_KEY, value).apply();
                if (!lake) changed();
                refresh();
            });
        }
        if (host.getResources().getBoolean(R.bool.rtl_app_grid)) reverseRow(clockChoices);
        if (!lake) return;
        KitOptions.bindGroup(host, findViewById(R.id.kitHeaderGrid), help, grid, KitOptions.Grid.HEADER, null);
        for (View choice : clockChoices) {
            choice.setNextFocusUpId(tabs[1].getId());
            hint(choice, R.string.kit_clock_hint);
        }
    }

    private void bindDisplay() {
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        wallpaperChoice.setOnClickListener(v -> showWallpaperPicker());
        openOnStartChoice = findViewById(R.id.openOnStartChoice);
        if (config.openOnStartChoice) {
            openOnStartChoice.setVisibility(View.VISIBLE);
            openOnStartChoice.setOnClickListener(v -> showOpenOnStartPicker());
        }
        View picker = findViewById(R.id.defaultHomeChoice);
        if (SystemSettings.hasHomePicker(host)) {
            picker.setOnClickListener(v -> open(new Intent(host, HomeSettingsActivity.class)));
        } else {
            picker.setVisibility(View.GONE);
            if (!lake) findViewById(R.id.defaultHomeHelp).setVisibility(View.GONE);
        }
        findViewById(R.id.tvSettingsChoice).setOnClickListener(v ->
                open(SystemSettings.intent(host, Settings.ACTION_SETTINGS)));
        if (!lake) return;
        View display = KitOptions.bindGroup(host, findViewById(R.id.kitDisplayGrid), help, grid,
                KitOptions.Grid.DISPLAY, tabs[2]);
        tabs[2].setNextFocusDownId(display.getId());
        hint(wallpaperChoice, R.string.kit_wallpaper_hint);
        hint(openOnStartChoice, R.string.kit_start_hint);
        hint(picker, R.string.kit_default_hint);
        hint(findViewById(R.id.tvSettingsChoice), R.string.kit_tv_hint);
    }

    private void bindInfo() {
        TextView version = findViewById(R.id.kitVersion);
        version.setText(host.getString(R.string.kit_version, BuildConfig.VERSION_NAME));
        tabs[4].setNextFocusDownId(R.id.kitInfoApps);
        findViewById(R.id.kitInfoApps).setNextFocusUpId(tabs[4].getId());
        hint(findViewById(R.id.kitInfoApps), R.string.kit_guide_apps);
        hint(findViewById(R.id.kitInfoControl), R.string.kit_guide_control);
        hint(findViewById(R.id.kitInfoEdit), R.string.kit_guide_edit);
        hint(findViewById(R.id.kitInfoBack), R.string.kit_guide_back);
        hint(findViewById(R.id.kitInfoRestore), R.string.kit_guide_restore);
        hint(findViewById(R.id.kitInfoUpdate), R.string.kit_guide_update);
        hint(findViewById(R.id.kitInfoKeys), R.string.kit_guide_keys);
    }

    private static View selected(TextView[] choices) {
        for (TextView choice : choices) if (choice.isSelected()) return choice;
        return choices[0];
    }

    private void bindKit() {
        Configuration config = host.getResources().getConfiguration();
        grid = KitOptions.Grid.forScreen(config.screenWidthDp, config.fontScale);
        float dp = host.getResources().getDisplayMetrics().density;
        View panel = findViewById(R.id.kitPanel);
        ViewGroup.LayoutParams size = panel.getLayoutParams();
        size.width = Math.round(dp * grid.widthDp());
        size.height = Math.round(dp * Math.min(480, config.screenHeightDp - 40));
        panel.setLayoutParams(size);
        help = findViewById(R.id.kitOptionHelp);
        int[] ids = {R.id.kitDesign, R.id.kitHeader, R.id.kitDisplay, R.id.kitAlerts, R.id.kitInfo};
        for (int i = 0; i < tabs.length; i++) {
            int page = i;
            View tab = tabs[i] = findViewById(ids[i]);
            GoFeedback.bind(tab, 14f);
            tab.setOnFocusChangeListener((v, focused) -> { if (focused) showPage(page); });
            tab.setOnClickListener(v -> {
                showPage(page);
                findViewById(v.getNextFocusDownId()).requestFocus();
            });
        }
        SharedPreferences prefs = KitOptions.prefs(host);
        panel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                if (counts != null) counts.close();
                if (currentPage >= 0 && currentPage != prefs.getInt(LAST_PAGE, 0))
                    prefs.edit().putInt(LAST_PAGE, currentPage).apply();
            }
        });
        int page = prefs.getInt(LAST_PAGE, 0);
        if (page < 0 || page >= tabs.length) page = 0;
        showPage(page);
        tabs[page].requestFocus();
    }

    private void showPage(int page) {
        help.setText(HINTS[page]);
        if (currentPage == page) return;
        if (currentPage >= 0) {
            tabs[currentPage].setSelected(false);
            pages[currentPage].setVisibility(View.GONE);
        }
        currentPage = page;
        tabs[page].setSelected(true);
        if (pages[page] == null) {
            LinearLayout parent = findViewById(R.id.kitPages);
            View content = host.getLayoutInflater().inflate(LAYOUTS[page], parent, false);
            parent.addView(content);
            pages[page] = content;
            switch (page) {
                case 0 -> bindDesign();
                case 1 -> bindHeader();
                case 2 -> bindDisplay();
                case 3 -> {
                    View first = KitOptions.bindGroup(host, findViewById(R.id.kitAlertsGrid), help,
                            grid, KitOptions.Grid.ALERTS, tabs[3]);
                    tabs[3].setNextFocusDownId(first.getId());
                }
                case 4 -> bindInfo();
            }
            GoFeedback.bindChoices(content);
            refresh();
        }
        pages[page].setVisibility(View.VISIBLE);
        findViewById(R.id.kitScroll).scrollTo(0, 0);
    }

    // One cancellable snapshot per opening. Moving the focus never queries Android.
    private void countShortcuts() {
        Context app = host.getApplicationContext();
        String language = host.getResources().getConfiguration().getLocales().toLanguageTags();
        Config profile = config;
        counts = new PanelTasks(root::post);
        counts.submit(() -> {
            LibraryCatalog catalog = LibraryCatalog.read(app.getPackageManager(), app.getPackageName(),
                    language, new java.util.HashSet<>(profile.libraryExcludedApps));
            if (catalog == null) return -1;
            return KitShelf.candidates(app, profile, catalog).size();
        }, count -> {
            eligible = count;
            updatePreview(previewColumns, previewRows);
            counts.close();
        });
    }

    private void hint(View choice, int message) {
        choice.setOnFocusChangeListener((v, focused) -> {
            if (focused) help.setText(message);
        });
    }

    private void updatePreview(int cols, int rows) {
        previewColumns = cols;
        previewRows = rows;
        KitShelf.Preview model = new KitShelf.Preview(cols, rows, eligible);
        preview.showGrid(model);
        capacity.setText(eligible < 0 ? host.getString(R.string.kit_capacity, model.capacity())
                : model.overflow() == 0 ? host.getString(R.string.kit_count, model.shown(), model.capacity())
                : host.getString(R.string.kit_overflow_count, model.shown(), model.capacity(), model.overflow()));
    }

    private void resetTheme() {
        choices.edit().remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations")
                .remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY)
                .remove(Config.DOCK_OPACITY_KEY).remove(Config.CLOCK_FORMAT_KEY).remove(OpenOnStart.KEY).commit();
        if (lake) KitOptions.prefs(host).edit().remove(KitOptions.SECOND).remove(KitOptions.EXTRA_ROWS).apply();
        Config current = Config.load(host);
        columns = current.columns;
        rowsBelowDock = current.rowsBelowDock;
        dockOpacity = current.dockOpacity;
        clockFormat = current.clockFormat;
        animations = current.animations;
        advancedEffects = current.animations && current.advancedEffects;
        changed();
        refresh();
    }

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    private void showWallpaperPicker() {
        File dir = Config.dir(host);
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        for (int i = 0; i < images.size(); i++) labels[i] = images.get(i).getName();
        labels[images.size()] = host.getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = "none".equals(current) ? images.size()
                : indexOf(images, current);
        NightMode.show(new AlertDialog.Builder(host)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    changed();
                    NightMode.toast(host, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create());
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = host.getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(host.getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = host.getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        NightMode.show(new AlertDialog.Builder(host)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(host);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create());
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return host.getString(R.string.off);
        try {
            PackageManager pm = host.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    /**
     * A choice was saved. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void changed() {
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        choices.edit().putBoolean("advanced_effects", enabled).apply();
        changed();
        refresh();
    }

    private void refresh() {
        if (columnChoices[0] != null) refreshDesign();
        if (clockChoices[0] != null) {
            for (int i = 0; i < clockChoices.length; i++)
                clockChoices[i].setSelected(CLOCK_FORMATS[i].equals(clockFormat));
            if (lake) tabs[1].setNextFocusDownId(selected(clockChoices).getId());
        }
        if (wallpaperChoice != null) refreshDisplay();
    }

    private void refreshDisplay() {
        String wallpaperCurrent = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        wallpaperChoice.setText(host.getString(R.string.wallpaper_state,
                "none".equals(wallpaperCurrent) ? host.getString(R.string.wallpaper_none)
                        : wallpaperCurrent != null ? wallpaperCurrent
                        : host.getString(R.string.wallpaper_theme_default)));
        openOnStartChoice.setText(host.getString(R.string.open_on_start_state, openOnStartLabel()));
    }

    private void refreshDesign() {
        for (int i = 0; i < columnChoices.length; i++) {
            columnChoices[i].setSelected(columns == i + 4);
        }
        for (int i = 0; i < rowChoices.length; i++) {
            rowChoices[i].setSelected(rowsBelowDock == i);
        }
        for (int i = 0; i < dockChoices.length; i++) {
            dockChoices[i].setSelected(dockOpacity == dockOpacities[i]);
        }
        animationsChoice.setText(host.getString(R.string.animations_state,
                host.getString(animations ? R.string.on : R.string.off)));
        advancedChoice.setText(host.getString(R.string.advanced_effects_state,
                host.getString(advancedEffects ? R.string.on : R.string.off)));
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        boolean canReset = hasOnTvChoices();
        followThemeChoice.setSelected(!lake && !canReset);
        if (lake) {
            if (!canReset && followThemeChoice.hasFocus()) selected(columnChoices).requestFocus();
            followThemeChoice.setEnabled(canReset);
            followThemeChoice.setAlpha(canReset ? 1f : 0.5f);
            tabs[0].setNextFocusDownId(selected(columnChoices).getId());
            for (View column : columnChoices) column.setNextFocusDownId(selected(rowChoices).getId());
            for (View row : rowChoices) {
                row.setNextFocusUpId(selected(columnChoices).getId());
                row.setNextFocusDownId(selected(dockChoices).getId());
            }
            for (View opacity : dockChoices) opacity.setNextFocusUpId(selected(rowChoices).getId());
            updatePreview(columns, rowsBelowDock);
        }
    }

    private boolean hasOnTvChoices() {
        return (lake && (KitOptions.prefs(host).contains(KitOptions.SECOND)
                || KitOptions.prefs(host).contains(KitOptions.EXTRA_ROWS)))
                || choices.contains("columns") || choices.contains(Config.ROWS_BELOW_DOCK_KEY)
                || choices.contains("animations") || choices.contains("advanced_effects")
                || choices.contains(Config.WALLPAPER_CHOICE_KEY) || choices.contains(Config.DOCK_OPACITY_KEY)
                || choices.contains(Config.CLOCK_FORMAT_KEY) || choices.contains(OpenOnStart.KEY);
    }

    private void open(Intent intent) {
        try {
            host.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            NightMode.toast(host, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
