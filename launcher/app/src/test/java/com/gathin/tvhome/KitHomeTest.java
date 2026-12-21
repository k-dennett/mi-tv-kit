package com.gathin.tvhome;

import org.junit.Test;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class KitHomeTest {
    @Test public void onlyTheRowCountChangesTheLayout() {
        KitOptions.Header original = new KitOptions.Header(1, true, true, true, true);
        for (int bits = 0; bits < 48; bits++) {
            KitOptions.Header next = new KitOptions.Header(bits / 16, (bits & 1) != 0,
                    (bits & 2) != 0, (bits & 4) != 0, (bits & 8) != 0);
            assertEquals(next.extraRows() != 1, next.needsLayout(original));
            assertEquals(next.extraRows() != 1, original.needsLayout(next));
        }
    }

    @Test public void iconBudgetIncludesPartialCardsAndTwoNeighbours() {
        assertEquals(3, LibraryApps.iconSlots(80, 144));
        assertEquals(7, LibraryApps.iconSlots(720, 144));
        assertEquals(8, LibraryApps.iconSlots(800 - 44, 144));
        assertEquals(8, LibraryApps.iconSlots(2 * (800 - 44), 288));
    }

    @Test public void cancelledWeatherRequestsStopBeforeConnecting() {
        WeatherClient cancelled = new WeatherClient();
        cancelled.cancel();
        cancelled.cancel();
        assertThrows(java.io.IOException.class, () -> cancelled.search("Santiago"));
        assertThrows(java.io.IOException.class, cancelled::detect);
    }

    @Test public void restoredHomeIsNeverAnAppEvenIfManuallyAdded() {
        Set<String> old = Collections.singleton(KitShelf.PREVIOUS);
        Set<String> empty = Collections.emptySet();
        assertFalse(KitShelf.eligible(KitShelf.PREVIOUS, "kit", old, empty, old, empty));
        assertTrue(LibraryApps.excludedFromCatalog(empty, KitShelf.PREVIOUS));
        assertFalse(KitShelf.eligible("kit", "kit", empty, empty, Collections.singleton("kit"), empty));
        assertTrue(KitShelf.eligible("player", "kit", Collections.singleton("player"), empty, empty, empty));
        assertFalse(KitShelf.eligible("player", "kit", Collections.singleton("player"), empty, empty, Collections.singleton("player")));
    }

    @Test public void previewReflectsTheWholeSelectionEvenWhenSomeShortcutsAreHidden() {
        for (int cols = 4; cols <= 7; ++cols) for (int rows = 0; rows <= 2; ++rows) {
            for (int n = 0; n <= 40; ++n) {
                KitShelf.Preview preview = new KitShelf.Preview(cols, rows, n);
                assertEquals(n, preview.shown() + preview.overflow());
                assertEquals(Math.min(n, (rows + 1) * cols), preview.shown());
                assertEquals(cols * (rows + 1), preview.capacity());
            }
        }
        assertEquals(6, new KitShelf.Preview(6, 2, 6).shown());
        assertEquals(18, new KitShelf.Preview(6, 2, 6).capacity());
    }

    @Test public void protectTheFirstRowAndRequireConfirmationForOverflow() {
        for (int columns = 4; columns <= 7; ++columns) {
            for (int rows = 0; rows <= 2; ++rows) {
                int limit = KitShelf.capacity(columns, rows);
                assertEquals(KitShelf.Addition.ADD, KitShelf.addition(limit - 1, columns, rows));
                KitShelf.Addition expected = rows == 0 ? KitShelf.Addition.FULL : KitShelf.Addition.CONFIRM;
                assertEquals(expected, KitShelf.addition(limit, columns, rows));
                assertEquals(expected, KitShelf.addition(limit + 1, columns, rows));
            }
        }
    }

    @Test public void oldSwitchIsOnlyUsedUntilACountIsChosen() {
        assertEquals(1, KitOptions.savedRows(-1, true));
        assertEquals(0, KitOptions.savedRows(-1, false));
        assertEquals(0, KitOptions.savedRows(0, true));
        assertEquals(1, KitOptions.savedRows(1, false));
        assertEquals(2, KitOptions.savedRows(2, false));
        assertEquals(2, KitOptions.savedRows(3, true));
    }

    @Test public void extraRowsHaveNoGapsAndNeverReplaceFavorites() {
        for (int cols = 4; cols <= 7; cols++) {
            for (int rows = 0; rows <= 2; rows++) {
                int limit = KitShelf.capacity(cols, rows);
                assertEquals(cols * (rows + 1), limit);
                for (int n = 0; n <= 40; ++n) {
                    List<Integer> tiles = new ArrayList<>();
                    for (int i = 0; i < n; ++i) tiles.add(i);
                    KitShelf.trim(tiles, limit, rows == 0 ? null : n - 1);
                    assertEquals(Math.min(limit, n), tiles.size());
                    int used = n <= cols ? 0 : n <= 2 * cols ? 1 : 2;
                    assertEquals(Math.min(used, rows), KitShelf.extraRows(tiles.size(), cols));
                    for (int i = 0; i < Math.min(n, cols); ++i) assertEquals(i, (int) tiles.get(i));
                    if (rows > 0 && n > limit) assertEquals(n - 1, (int) tiles.get(limit - 1));
                }
            }
        }
        assertEquals(6, KitShelf.capacity(6, -1));
        assertEquals(18, KitShelf.capacity(6, 3));
        assertEquals(2, KitShelf.extraRows(80, 6));
    }

    @Test public void overflowRespectsFavoriteOrder() {
        List<String> favorites = Arrays.asList("first","second","third","fourth","fifth","sixth");
        Set<String> added = new HashSet<>(Collections.singleton("new"));
        assertTrue(KitShelf.priority("new",1,favorites,added,6) < KitShelf.priority("first",null,favorites,added,6));
        assertTrue(KitShelf.priority("sixth",null,favorites,added,6) < KitShelf.priority("new",null,favorites,added,6));
    }

    @Test public void cachedDaysCrossMonthOnlyWhenContiguous() {
        DailyForecast[] days = new DailyForecast[5];
        for (int i = 0; i < days.length; ++i)
            days[i] = new DailyForecast(LocalDate.of(2026,12,30).plusDays(i), 18, -3, 1, i == 0 ? -1 : 100);
        String compact = DailyForecast.encode(days);
        assertTrue(compact.length() < 160);
        DailyForecast[] cached = DailyForecast.decode(compact);
        assertEquals(LocalDate.of(2027,1,1),cached[2].date);
        assertEquals(-1,cached[0].rain);
        assertEquals(100,cached[4].rain);
        assertNull(DailyForecast.decode(""));
        assertNull(DailyForecast.decode(compact.replace("2027-01-01","2027-01-02")));
        assertNull(DailyForecast.decode(compact.replace(",100",",101")));
        assertNull(DailyForecast.decode(compact.replace(",18,",",-4,")));
        assertNull(DailyForecast.decode(compact + ";"));
    }

    @Test public void existingNetworkAndBouncesAreSilent() {
        NoticeBatch b = new NoticeBatch();
        b.seed("wifi",true);
        b.link("wifi","Wi-Fi",true);
        assertFalse(b.hasChanges());
        b.link("wifi","Wi-Fi",false);
        b.link("wifi","Wi-Fi",true);
        assertNull(b.drain(true));
        b.link("wifi","Wi-Fi",false);
        assertNull(b.drain(false));
        b.link("wifi","Wi-Fi",true);
        b.link("wifi","Wi-Fi",true);
        assertEquals("Wi-Fi conectado",b.drain(true));
        assertNull(b.drain(true));
    }

    @Test public void rapidAccessoriesAreGroupedAndStandbyCancels() {
        NoticeBatch b = new NoticeBatch();
        b.link(1,"Teclado",true);
        b.link(2,"Mando",true);
        assertEquals("2 cambios de conexión",b.drain(true));
        b.link(2,"Mando",false);
        b.cancel();
        assertFalse(b.hasChanges());
        b.link(1,"Teclado",false);
        assertEquals("Teclado desconectado",b.drain(true));
    }

    @Test public void noticesOmitRadioEvenWhenItIsPartOfTheName() {
        NoticeBatch b = new NoticeBatch();
        String keyboard = "Bluetooth 3.0 Keyboard";
        b.link(1, keyboard, true);
        assertEquals("3.0 Keyboard conectado", b.drain(true));
        b.link(1, keyboard, false);
        assertEquals("3.0 Keyboard desconectado", b.drain(true));
        b.link(2, "Mando Bluetooth", true);
        b.level("Mando Bluetooth", 20);
        assertEquals("Mando conectado\nBatería baja · Mando · 20 %", b.drain(true));
        assertEquals("Accesorio", NoticeBatch.accessory("BLUETOOTH®"));
        assertEquals("Sony", NoticeBatch.accessory("Bluetooth · Sony"));
        assertEquals("MyBluetooth", NoticeBatch.accessory("MyBluetooth"));
    }

    @Test public void batteryWarnsOnceUntilRecovered() {
        NoticeBatch b = new NoticeBatch();
        b.level("Mando",-1);
        b.level("Mando",101);
        assertNull(b.drain(true));
        b.level("Mando",20);
        assertEquals("Batería baja · Mando · 20 %",b.drain(true));
        b.level("Mando",12);
        b.level("Mando",0);
        assertNull(b.drain(true));
        b.level("Mando",86);
        b.level("Mando",19);
        assertTrue(b.hasChanges());
        b.level("Mando",100);
        assertFalse(b.hasChanges());
    }
}
