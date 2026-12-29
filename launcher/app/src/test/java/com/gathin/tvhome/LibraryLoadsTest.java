package com.gathin.tvhome;

import android.view.KeyEvent;

import org.junit.Test;
import static org.junit.Assert.*;

public class LibraryLoadsTest {
    @Test public void thumbnailsAreLimitedToTheFirstRowAndTheStickPixelBudget() {
        assertTrue(LibraryCatalog.previewSlot(0, 60));
        assertTrue(LibraryCatalog.previewSlot(5, 120));
        assertFalse(LibraryCatalog.previewSlot(-1, 120));
        assertFalse(LibraryCatalog.previewSlot(6, 120));
        assertFalse(LibraryCatalog.previewSlot(0, 121));
        assertFalse(LibraryCatalog.previewSlot(0, 0));
    }

    @Test public void openingGuardsOnlyNavigationAndActivationOnTheUnderlyingHome() {
        for (int code : new int[]{KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER})
            assertTrue(LibraryLoads.blocksHomeKey(code));
        for (int code : new int[]{KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_ALL_APPS})
            assertFalse(LibraryLoads.blocksHomeKey(code));
    }

    @Test public void catalogueRespectsPackageChangesLanguageAndExclusions() {
        java.util.Set<String> excluded = new java.util.HashSet<>();
        LibraryCatalog catalog = new LibraryCatalog(17, "es", excluded);
        assertTrue(catalog.reusable(17, "es", excluded));
        assertFalse(catalog.reusable(18, "es", excluded));
        assertFalse(catalog.reusable(17, "ca", excluded));
        excluded.add("another.launcher");
        assertFalse(catalog.reusable(17, "es", excluded));
        assertFalse(new LibraryCatalog(-1, "es", excluded).reusable(-1, "es", excluded));
    }

    @Test public void aRefreshDuringTheOpeningStillRevealsOnce() {
        LibraryLoads loads = new LibraryLoads();
        int opening = loads.start(true);
        int refresh = loads.start(false);   // a package changed before the opening's result came back
        assertFalse(loads.isLatest(opening));
        assertTrue(loads.isLatest(refresh));
        assertTrue(loads.takeReveal());
        assertFalse(loads.takeReveal());
    }

    @Test public void aRefreshOnItsOwnNeverReveals() {
        LibraryLoads loads = new LibraryLoads();
        assertTrue(loads.isLatest(loads.start(false)));
        assertFalse(loads.takeReveal());
    }

    @Test public void anOpeningAfterARefreshRevealsWithItsOwnLoad() {
        LibraryLoads loads = new LibraryLoads();
        int refresh = loads.start(false);
        int opening = loads.start(true);
        assertFalse(loads.isLatest(refresh));
        assertTrue(loads.isLatest(opening));
        assertTrue(loads.takeReveal());
    }

    @Test public void refreshesAfterTheRevealDoNotRevealAgain() {
        LibraryLoads loads = new LibraryLoads();
        loads.start(true);
        assertTrue(loads.takeReveal());
        loads.start(false);
        assertFalse(loads.takeReveal());
    }
}
