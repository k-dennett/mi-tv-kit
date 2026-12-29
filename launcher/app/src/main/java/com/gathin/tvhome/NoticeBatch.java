package com.gathin.tvhome;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Only final state changes survive a short burst. No persistent history. */
final class NoticeBatch {
    private static final Pattern RADIO = Pattern.compile("(?i)\\bbluetooth\\b[®™]?");
    private static final Pattern EDGE = Pattern.compile("^[\\s·:|–-]+|[\\s·:|–-]+$");

    // Clean only the ephemeral label. Keep the name in the accessories panel intact.
    static String accessory(String name) {
        String shortName = RADIO.matcher(name).replaceAll("");
        shortName = EDGE.matcher(shortName).replaceAll("").replaceAll("\\s{2,}", " ");
        return shortName.isEmpty() ? "Accesorio" : shortName;
    }

    private static final class Change {
        final boolean connected;
        final String text;
        Change(boolean up, String label) { connected = up; text = label; }
    }
    private final Map<Object,Change> pending = new LinkedHashMap<>();
    private final Map<Object,Boolean> links = new HashMap<>();
    private final Set<String> low = new HashSet<>();
    private String battery;

    void seed(Object key, boolean connected) {
        Boolean previous = links.put(key, connected);
        if (previous != null && previous != connected) pending.remove(key);
    }

    void confirmPreviousConnection(Object key) {
        links.putIfAbsent(key, true);
    }

    void link(Object key, String name, boolean connected) {
        // The first "down" is a baseline, not a loss. The first "up" is still useful.
        boolean wasConnected = Boolean.TRUE.equals(links.put(key, connected));
        if (connected == wasConnected) return;
        if (!connected && name.equals(batteryName)) battery = null;
        if (pending.remove(key) == null)
            pending.put(key, new Change(connected, name));
    }

    void level(String name, int value) {
        if (value < 0 || value > 100) return;
        if (value > 20) {
            low.remove(name);
            if (name.equals(batteryName)) battery = null;
        } else if (low.add(name)) {
            batteryName = name;
            battery = "Batería baja · " + accessory(name) + " · " + value + " %";
        }
    }
    private String batteryName;

    void forget(Object key) {
        pending.remove(key);
        links.remove(key);
    }

    void cancel() { pending.clear(); battery = null; }

    void resetLinks() {
        cancel();
        links.clear();
    }

    boolean hasChanges() { return !pending.isEmpty() || battery != null; }

    String drain(boolean allowLoss) {
        String first = null;
        int count = 0;
        for (Change change : pending.values()) {
            if (!change.connected && !allowLoss) continue;
            if (first == null) {
                String label = "Wi-Fi".equals(change.text) ? change.text : accessory(change.text);
                first = label + (change.connected ? " conectado" : " desconectado");
            }
            count++;
        }
        if (count > 1) first = count + " cambios de conexión";
        String text = battery == null ? first : first == null ? battery : first + "\n" + battery;
        cancel();
        return text;
    }
}
