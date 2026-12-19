package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.FrameLayout;

import java.util.HashSet;
import java.util.Set;

/** Host the same library as Home, without moving Home in front of the current task. */
public final class LibraryPanelActivity extends Activity {
    private AppLibraryDialog library;
    private Config config;
    private Set<String> added, removed;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        config = Config.load(this);
        if (!config.appLibrary) {
            finish();
            return;
        }
        loadChoices();
        FrameLayout host = new FrameLayout(this);
        setContentView(host);
        // The popup's width is determined by the measured window. Never reveal a late
        // catalogue after Back, a second Apps press or another activity took focus.
        host.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (library != null || isFinishing() || isDestroyed() || r <= l) return;
            library = new AppLibraryDialog(this, config.animations, config.reducedMotion,
                    config.appLibrarySelection, config.libraryOkOpens, this::onHome,
                    this::choicesChanged, this::finish, new HashSet<>(config.libraryExcludedApps));
            library.show();
        });
    }

    private void loadChoices() {
        added = new HashSet<>(LibraryApps.load(this));
        added.addAll(config.libraryApps);
        removed = LibraryApps.loadRemoved(this);
    }

    private Set<String> visible = new HashSet<>();

    void prepareRows(java.util.List<android.content.pm.ResolveInfo> all, Set<String> tv) {
        visible = KitShelf.fromLibrary(this, config, all, tv, added, removed);
    }

    private boolean onHome(String pkg) { return visible.contains(pkg); }

    private void choicesChanged() {
        loadChoices();
        // Home only needs to reload its tiles if the user edited a shortcut here.
        SharedPreferences prefs = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        String key = Config.SETTINGS_REVISION_KEY;
        prefs.edit().putLong(key, prefs.getLong(key, 0) + 1).apply();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        finish(); // Apps a second time.
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onPause() {
        super.onPause();
        if (library != null) library.close();
        if (!isFinishing()) finish();
        overridePendingTransition(0, 0);
    }
}
