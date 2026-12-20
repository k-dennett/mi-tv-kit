package com.gathin.tvhome;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.HttpsURLConnection;

/** Blocking calls for the Home weather display. The caller handles scheduling and caching. */
final class WeatherClient {
    private static final int MAX_BYTES = 64 * 1024;

    // Each lookup owns its connection. Opening a new dialog cannot cancel the next lookup.
    private volatile boolean cancelled;
    private final AtomicReference<HttpsURLConnection> active = new AtomicReference<>();

    void cancel() {
        cancelled = true;
        HttpsURLConnection connection = active.getAndSet(null);
        // Disconnect may block on the socket. Never wait for it on the UI thread.
        if (connection != null) new Thread(connection::disconnect, "TVHome-weather-close").start();
    }

    private void checkActive() throws IOException {
        if (cancelled || Thread.currentThread().isInterrupted()) throw new IOException("Lookup cancelled");
    }

    static final class City {
        final String name;
        final double lat, lon;

        City(String name, double lat, double lon) {
            this.name = name;
            // Keep only the approximate position, including in the caller's cache.
            this.lat = Math.round(lat * 10) / 10.0;
            this.lon = Math.round(lon * 10) / 10.0;
        }
    }

    static final class Reading {
        final int degrees, code;
        final boolean day;
        final DailyForecast[] days;
        final long midnight;

        Reading(int degrees, int code, boolean day) {
            this(degrees, code, day, null, 0L);
        }

        Reading(int degrees, int code, boolean day, DailyForecast[] days, long midnight) {
            this.days = days;
            this.midnight = midnight;
            this.degrees = degrees;
            this.code = code;
            this.day = day;
        }
    }

    City detect() throws IOException {
        // Omit the address so the service uses the connection's public IPv4 or IPv6 address.
        JSONObject reply = get("https://ipwho.is/?fields=success,city,latitude,longitude&lang=es");
        if (!reply.optBoolean("success")) throw new IOException("City lookup failed");
        City city = parseCity(reply, label(reply, "city"));
        if (city == null) throw new IOException("Missing city or coordinates");
        return city;
    }

    List<City> search(String query) throws IOException {
        List<City> cities = new ArrayList<>(6);
        String term = query == null ? "" : query.trim();
        if (term.length() < 2) return cities;
        if (term.length() > 160) throw new IOException("City query too long");
        JSONObject reply = get("https://geocoding-api.open-meteo.com/v1/search?count=6&language=es"
                + "&format=json&name=" + URLEncoder.encode(term, "UTF-8"));
        JSONArray results = reply.optJSONArray("results");
        if (results == null) return cities; // No matches.
        for (int i = 0; i < results.length() && cities.size() < 6; i++) {
            JSONObject result = results.optJSONObject(i);
            if (result == null) continue;
            String name = label(result, "name");
            if (name.isEmpty()) continue;
            String region = label(result, "admin1");
            String country = label(result, "country");
            if (country.isEmpty()) country = label(result, "country_code");
            String display = name;
            if (!region.isEmpty() && !region.equalsIgnoreCase(name)
                    && !region.equalsIgnoreCase(country)) display += ", " + region;
            if (!country.isEmpty() && !country.equalsIgnoreCase(name)) display += ", " + country;
            City city = parseCity(result, display);
            if (city != null) cities.add(city);
        }
        return cities;
    }

    private static String label(JSONObject object, String key) {
        Object value = object.opt(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static City parseCity(JSONObject object, String name) {
        double lat = object.optDouble("latitude", Double.NaN);
        double lon = object.optDouble("longitude", Double.NaN);
        if (name.isEmpty() || !(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) return null;
        return new City(name, lat, lon);
    }

    Reading current(City city) throws IOException {
        // Double's string form always uses a decimal point, even on a Spanish-language TV.
        JSONObject reply = get("https://api.open-meteo.com/v1/forecast?latitude=" + city.lat
                + "&longitude=" + city.lon + "&current=temperature_2m,weather_code,is_day"
                + "&temperature_unit=celsius&timezone=auto&forecast_days=6"
                + "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max");
        JSONObject now = reply.optJSONObject("current");
        if (now == null) throw new IOException("Missing current weather");
        double temperature = now.optDouble("temperature_2m", Double.NaN);
        int code = now.optInt("weather_code", -1);
        int day = now.optInt("is_day", -1);
        if (!Double.isFinite(temperature) || Math.abs(temperature) > 100
                || code < 0 || code > 99 || (day != 0 && day != 1)) {
            throw new IOException("Invalid current weather");
        }
        DailyForecast[] days = DailyForecast.parse(reply.optJSONObject("daily"));
        long midnight = 0;
        if (days != null) {
            try {
                java.time.ZoneId zone = java.time.ZoneId.of(reply.optString("timezone"));
                midnight = days[0].date.atStartOfDay(zone).toInstant().toEpochMilli();
            } catch (RuntimeException unavailable) {
                int offset = reply.optInt("utc_offset_seconds", 0);
                midnight = days[0].date.toEpochDay() * 86_400_000L - offset * 1000L;
            }
        }
        // The forecast service may still return yesterday's daily block at midnight.
        // Retain current conditions and retry on the usual schedule, never on every resume.
        if (midnight <= System.currentTimeMillis()) days = null;
        return new Reading((int) Math.round(temperature), code, day == 1, days, midnight);
    }

    private JSONObject get(String url) throws IOException {
        checkActive();
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        active.set(connection);
        try {
            checkActive();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            checkActive();
            int status = connection.getResponseCode();
            checkActive();
            if (status != 200) throw new IOException("Weather HTTP " + status);
            if (connection.getContentLengthLong() > MAX_BYTES) throw new IOException("Response too large");
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[2048];
                long start = System.nanoTime();
                int count;
                while ((count = input.read(chunk)) != -1) {
                    checkActive();
                    if (System.nanoTime() - start > 10_000_000_000L) {
                        throw new IOException("Weather download interrupted");
                    }
                    if (buffer.size() + count > MAX_BYTES) throw new IOException("Response too large");
                    buffer.write(chunk, 0, count);
                }
                return new JSONObject(buffer.toString("UTF-8"));
            } catch (JSONException invalid) {
                throw new IOException("Invalid weather response");
            }
        } finally {
            if (active.compareAndSet(connection, null)) connection.disconnect();
        }
    }
}
