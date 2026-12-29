package com.gathin.tvhome;

import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * wallpaper_moods: which group of a rotating wallpaper collection fits the time of day. Morning from sunrise to noon,
 * evening until half an hour after sunset, night the rest. The sun is the one at config.xml's latitude and longitude,
 * worked out offline by {@link Sun} as the sky does, or 07:00 and 18:30 without a place. A group that is missing, or
 * has none of the collection's pictures, falls back to the whole collection. An optional daylight group
 * covers the daytime between 10:00 and 17:00 in four-part themes.
 */
final class WallpaperMood {
    static final String MORNING = "morning", DAYLIGHT = "daylight", EVENING = "evening", NIGHT = "night";
    static final String[] ALL = {MORNING, DAYLIGHT, EVENING, NIGHT};
    /** Sunrise and sunset in minutes of the day, without a place (or where the sun does not rise or set that day). */
    static final int DEFAULT_SUNRISE = 7 * 60, DEFAULT_SUNSET = 18 * 60 + 30;
    private static final int NOON = 12 * 60;
    /** Evening lasts this long after sunset, while the sky still glows. */
    private static final int DUSK_MINUTES = 30;

    private WallpaperMood() {
    }

    /** The mood at this minute of the day, for a sunrise and sunset in minutes of the day. */
    static String timeOfDay(int minute, int sunrise, int sunset) {
        if (minute >= sunrise && minute < NOON) return MORNING;
        if (minute >= NOON && minute < sunset + DUSK_MINUTES) return EVENING;
        return NIGHT;
    }

    /** That day's {sunrise, sunset} at config.xml's latitude and longitude; the defaults when either is unusable. */
    static int[] sun(LocalDate day, String latitude, String longitude, ZoneId zone) {
        int[] times = null;
        try {
            if (!latitude.trim().isEmpty() && !longitude.trim().isEmpty()) {
                times = Sun.riseAndSet(day, Double.parseDouble(latitude.trim()), Double.parseDouble(longitude.trim()), zone);
            }
        } catch (NumberFormatException ignored) {
            // not a number: the defaults
        }
        return times != null ? times : new int[]{DEFAULT_SUNRISE, DEFAULT_SUNSET};
    }

    /** Four-part themes split the existing daylight hours, keeping the same sunrise and dusk. */
    static List<File> select(List<File> all, Map<String, Set<String>> groups, ZonedDateTime now, int[] sun) {
        // A saved night picture does not tell us what time it is after a cold boot.
        if (!ClockRefresh.valid(now.toInstant().toEpochMilli())) return select(all, groups, DAYLIGHT);
        int minute = now.getHour() * 60 + now.getMinute();
        String mood = timeOfDay(minute, sun[0], sun[1]);
        if (minute >= 10 * 60 && minute < 17 * 60 && !NIGHT.equals(mood) && groups.containsKey(DAYLIGHT)) {
            mood = DAYLIGHT;
        }
        return select(all, groups, mood);
    }

    /** The pictures in the mood's group, in the collection's order; all of them when the group has none. */
    static List<File> select(List<File> all, Map<String, Set<String>> groups, String mood) {
        Set<String> names = groups.get(mood);
        if (names == null) return all;
        List<File> group = new ArrayList<>();
        for (File file : all) if (names.contains(file.getName())) group.add(file);
        return group.isEmpty() ? all : group;
    }
}
