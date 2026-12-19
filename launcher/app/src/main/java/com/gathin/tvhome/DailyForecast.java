package com.gathin.tvhome;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** An optional extension to the current reading. A partial response must not break current weather. */
final class DailyForecast {
    static final int DAYS = 5;
    final LocalDate date;
    final int high, low, code, rain;

    DailyForecast(LocalDate date, int high, int low, int code, int rain) {
        this.date = date;
        this.high = high;
        this.low = low;
        this.code = code;
        this.rain = rain;
    }

    static DailyForecast[] parse(JSONObject daily) {
        if (daily == null) return null;
        try {
            JSONArray times = daily.optJSONArray("time");
            JSONArray max = daily.optJSONArray("temperature_2m_max");
            JSONArray min = daily.optJSONArray("temperature_2m_min");
            JSONArray codes = daily.optJSONArray("weather_code");
            JSONArray prob = daily.optJSONArray("precipitation_probability_max");
            if (times == null || min == null || max == null || codes == null) return null;
            LocalDate today = LocalDate.parse(times.optString(0));
            DailyForecast[] days = new DailyForecast[DAYS];
            for (int i = 1; i <= DAYS; i++) {
                double hi = max.optDouble(i, Double.NaN), lo = min.optDouble(i, Double.NaN);
                if (!Double.isFinite(hi) || !Double.isFinite(lo) || hi < lo || hi > 100 || lo < -100) return null;
                LocalDate day = LocalDate.parse(times.optString(i));
                if (!day.equals(today.plusDays(i))) return null;
                days[i-1] = new DailyForecast(day, (int)Math.round(hi), (int)Math.round(lo),
                        codes.optInt(i,-1), prob == null ? -1 : prob.optInt(i,-1));
            }
            return valid(days) ? days : null;
        } catch (RuntimeException ignored) { return null; }
    }

    static boolean valid(DailyForecast[] days) {
        if (days == null || days.length != DAYS) return false;
        for (int i = 0; i < days.length; i++) {
            DailyForecast v = days[i];
            if (v == null || v.date == null || v.high < v.low || v.low < -100 || v.high > 100 ||
                    v.code < 0 || v.code > 99 || v.rain < -1 || v.rain > 100 ||
                    v.date.toEpochDay() != days[0].date.toEpochDay() + i) return false;
        }
        return true;
    }

    static String encode(DailyForecast[] days) {
        if (!valid(days)) return "";
        StringBuilder s = new StringBuilder();
        for (DailyForecast d : days) {
            if (s.length() > 0) s.append(';');
            s.append(d.date).append(',').append(d.high).append(',').append(d.low)
                    .append(',').append(d.code).append(',').append(d.rain);
        }
        return s.toString();
    }

    static DailyForecast[] decode(String value) {
        if (value == null || value.isEmpty() || value.length() > 256) return null;
        try {
            String[] rows = value.split(";", -1);
            if (rows.length != DAYS) return null;
            DailyForecast[] days = new DailyForecast[DAYS];
            for (int i = 0; i < DAYS; ++i) {
                String[] f = rows[i].split(",", -1);
                if (f.length != 5) return null;
                days[i] = new DailyForecast(LocalDate.parse(f[0]), Integer.parseInt(f[1]),
                        Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]));
            }
            return valid(days) ? days : null;
        } catch (RuntimeException ignored) { return null; }
    }

    String label() {
        String day = date.format(DateTimeFormatter.ofPattern("EEE d", new Locale("es","CL"))).replace(".", "");
        return Character.toUpperCase(day.charAt(0)) + day.substring(1);
    }
}
