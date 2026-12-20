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
    @Test public void theClockReusesOnlyAnUnchangedWeatherReading() {
        GoWeather.ClockReading day = new GoWeather.ClockReading(18, 0, true);
        assertEquals(day, new GoWeather.ClockReading(18, 0, true));
        assertNotEquals(day, new GoWeather.ClockReading(18, 0, false));
        assertNotEquals(day, new GoWeather.ClockReading(18, 2, true));
        assertNotEquals(day, new GoWeather.ClockReading(17, 0, true));
    }

    @Test public void onlyTheSecondRowChangesTheLayout() {
        KitOptions.Header original = new KitOptions.Header(true, true, true, true, true);
        for (int bits = 0; bits < 32; bits++) {
            KitOptions.Header next = new KitOptions.Header((bits & 1) != 0, (bits & 2) != 0,
                    (bits & 4) != 0, (bits & 8) != 0, (bits & 16) != 0);
            assertEquals(!next.secondRow(), next.needsLayout(original));
            assertEquals(!next.secondRow(), original.needsLayout(next));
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

    @Test public void secondRowAndOverflowRespectFavorites() {
        for (int n = 0; n <= 40; ++n) {
            List<Integer> tiles = new ArrayList<>();
            for (int i=0; i<n; ++i) tiles.add(i);
            KitShelf.trim(tiles, 12, n-1);
            assertEquals(Math.min(12, n), tiles.size());
            assertEquals(n <= 6 ? 0 : 1, KitShelf.extraRows(tiles.size(),6));
            for (int i=0; i<Math.min(n,6); ++i) assertEquals(i,(int)tiles.get(i));
            if (n>12) assertEquals(n-1,(int)tiles.get(11));
        }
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
