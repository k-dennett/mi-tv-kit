package com.gathin.tvhome;

import android.app.Application;

/** A pressure callback also reaches processes currently hosting only a service. */
public final class KitApplication extends Application {
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (MemoryTrimPolicy.discardSnapshots(level)) discardSnapshots();
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        discardSnapshots();
    }

    private static void discardSnapshots() {
        Config.invalidate();
        LibraryCatalog.clear();
    }
}
