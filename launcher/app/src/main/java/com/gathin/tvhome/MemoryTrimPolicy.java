package com.gathin.tvhome;

import android.content.ComponentCallbacks2;

/** Memory that affects the picture is released only when Home is not on screen. */
final class MemoryTrimPolicy {
    private MemoryTrimPolicy() {
    }

    static boolean shouldRelease(int level, boolean homeStarted) {
        return !homeStarted && pressure(level);
    }

    static boolean pressure(int level) {
        return level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
                || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL;
    }

    static boolean discardSnapshots(int level) {
        return pressure(level) || level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN;
    }
}
