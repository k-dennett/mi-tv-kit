package com.gathin.tvhome;

import android.view.KeyEvent;

/**
 * Which catalogue load of the app library fills it, and when the popup appears. Opening the library starts a load
 * and so does a package change (install, update, removal) while it is open or still loading; only the latest load
 * fills the catalogue, so the reveal an opening asked for belongs to whichever load ends up the latest, not to the
 * one the opening started. Without that a package change in the middle of an opening left the popup unshown.
 */
final class LibraryLoads {
    private int latest;
    private boolean revealPending;

    static boolean blocksHomeKey(int key) {
        return switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> true;
            default -> false;
        };
    }

    /** Starts a load, from opening the library when reveal is true. Returns its number. */
    int start(boolean reveal) {
        if (reveal) revealPending = true;
        return ++latest;
    }

    /** Whether a finished load is the latest one, the only one that fills the catalogue. */
    boolean isLatest(int load) {
        return load == latest;
    }

    /** Once the latest load has filled the catalogue: whether the popup still has to appear. True once per opening. */
    boolean takeReveal() {
        boolean reveal = revealPending;
        revealPending = false;
        return reveal;
    }
}
