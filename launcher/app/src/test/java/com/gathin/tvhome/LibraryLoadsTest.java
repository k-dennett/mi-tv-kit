package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class LibraryLoadsTest {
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
