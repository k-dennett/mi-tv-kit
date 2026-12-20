package com.gathin.tvhome;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.widget.FrameLayout;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Host the same library as Home, without moving Home in front of the current task. */
public final class LibraryPanelActivity extends Activity {
    // Both activities live in the same process. A new process already reads the saved choices.
    static int shortcutRevision;
    private AppLibraryDialog library;
    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            if (library != null) library.refresh();
        }
    };
    Config config;
    Set<String> visible = Collections.emptySet();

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
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(packages, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(packages, filter);
        FrameLayout host = new FrameLayout(this);
        setContentView(host);
        // The popup's width is determined by the measured window. Never reveal a late
        // catalogue after Back, a second Apps press or another activity took focus.
        host.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (library != null || config == null || isFinishing() || isDestroyed() || r <= l) return;
            library = new AppLibraryDialog(this, config.animations, config.reducedMotion,
                    config.appLibrarySelection, config.libraryOkOpens, this::onHome,
                    this::choicesChanged, this::finish, new HashSet<>(config.libraryExcludedApps));
            library.show();
        });
    }

    private boolean onHome(String pkg) { return visible.contains(pkg); }

    private void choicesChanged() { shortcutRevision++; }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (library != null && MemoryTrimPolicy.pressure(level)) library.trimIcons();
    }

    private void releaseLibrary() {
        if (config == null) return;
        if (config.appLibrary) unregisterReceiver(packages);
        config = null;
        if (library != null) library.close();
        library = null;
        visible = Collections.emptySet();
    }

    @Override protected void onDestroy() {
        releaseLibrary();
        super.onDestroy();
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
        releaseLibrary();
        if (!isFinishing()) finish();
        overridePendingTransition(0, 0);
    }
}
