import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// Herramienta de consola para Android TV 9. Solo utiliza los permisos del shell
// de la sesión ADB autorizada. No instala servicios ni escucha eventos.
public final class TecladoKit {
    private static final String STOCK =
        "com.android.inputdevices/com.android.inputdevices.InputDeviceReceiver/keyboard_layout_";
    private static final Map<String, String> KNOWN = new LinkedHashMap<>();
    private static final List<String> TRIO = Arrays.asList("lat", "es", "intl");
    static {
        KNOWN.put("lat", STOCK + "spanish_latin");
        KNOWN.put("es", STOCK + "spanish");
        KNOWN.put("intl", STOCK + "english_us_intl");
        KNOWN.put("us", STOCK + "english_us");
    }
    private final Object input;
    private final Method get, enabled, add, set, remove;
    private final List<String> available = new ArrayList<>();

    private TecladoKit() throws Exception {
        Class<?> manager = Class.forName("android.hardware.input.InputManager");
        Class<?> ident = Class.forName("android.hardware.input.InputDeviceIdentifier");
        input = manager.getMethod("getInstance").invoke(null);
        get = manager.getMethod("getCurrentKeyboardLayoutForInputDevice", ident);
        enabled = manager.getMethod("getEnabledKeyboardLayoutsForInputDevice", ident);
        add = manager.getMethod("addKeyboardLayoutForInputDevice", ident, String.class);
        set = manager.getMethod("setCurrentKeyboardLayoutForInputDevice", ident, String.class);
        remove = manager.getMethod("removeKeyboardLayoutForInputDevice", ident, String.class);
        for (Object layout : (Object[])manager.getMethod("getKeyboardLayouts").invoke(input)) {
            String descriptor = (String)layout.getClass().getMethod("getDescriptor").invoke(layout);
            if (KNOWN.containsValue(descriptor)) available.add(descriptor);
        }
    }

    private static boolean keyboard(InputDevice d) {
        if (d == null || d.isVirtual() || !d.isExternal() ||
            d.getKeyboardType() != InputDevice.KEYBOARD_TYPE_ALPHABETIC ||
            !d.supportsSource(InputDevice.SOURCE_KEYBOARD)) return false;
        // Varios mandos y controles de juego también anuncian SOURCE_KEYBOARD.
        // En el Stick algunos teclados completos no declaran KEYCODE_ENTER.
        for (boolean has : d.hasKeys(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_Z,
                                     KeyEvent.KEYCODE_SPACE)) {
            if (!has) return false;
        }
        return true;
    }

    private static String digest(String state) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256").digest(state.getBytes(StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(Integer.toHexString(256 + (b & 255)).substring(1));
        return out.toString();
    }

    // Android 9 comparte la asignación entre equipos del mismo fabricante y producto.
    private static String group(InputDevice d) {
        if (d.getVendorId() == 0 && d.getProductId() == 0) return d.getDescriptor();
        return d.getVendorId() + ":" + d.getProductId();
    }

    private static boolean matches(InputDevice d, String code) {
        // Consultar caracteres teóricos del mapa, nunca lo que el usuario escribe.
        if (code.equals("auto")) return true;
        KeyCharacterMap map = d.getKeyCharacterMap();
        int alt = KeyEvent.META_ALT_ON | KeyEvent.META_ALT_RIGHT_ON;
        int shift = KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON;
        int afterL = map.get(KeyEvent.KEYCODE_SEMICOLON, 0);
        if (code.equals("us") || code.equals("intl"))
            return afterL == ';' && map.get(KeyEvent.KEYCODE_2, shift) == '@';
        return afterL == 'ñ' && map.get(KeyEvent.KEYCODE_SEMICOLON, shift) == 'Ñ' &&
            map.get(code.equals("es") ? KeyEvent.KEYCODE_2 : KeyEvent.KEYCODE_Q, alt) == '@';
    }

    private static String code(String descriptor) {
        if (descriptor == null) return "auto";
        for (Map.Entry<String, String> e : KNOWN.entrySet()) {
            if (e.getValue().equals(descriptor)) return e.getKey();
        }
        return "custom";
    }

    private List<String> layouts(Object id) throws Exception {
        List<String> values = Arrays.asList(((String[])enabled.invoke(input, id)).clone());
        Collections.sort(values);
        return values;
    }

    private boolean same(Object id, List<String> expected, String active) throws Exception {
        List<String> actual = layouts(id);
        return actual.size() == expected.size() && actual.containsAll(expected)
                && Objects.equals(get.invoke(input, id), active);
    }

    // Añadir primero evita dejar el teclado sin distribución al pasar de una a tres.
    // Solo quitar mapas incluidos en el cambio confirmado.
    private void apply(Object id, List<String> expected, String active, List<String> removable)
            throws Exception {
        List<String> before = layouts(id);
        for (String value : expected) {
            if (!before.contains(value)) add.invoke(input, id, value);
        }
        if (!layouts(id).containsAll(expected)) throw new IllegalStateException();
        if (active != null && !active.equals(get.invoke(input, id))) {
            set.invoke(input, id, active);
            if (!active.equals(get.invoke(input, id))) throw new IllegalStateException();
        }
        for (String value : removable) {
            if (before.contains(value) && !expected.contains(value)) remove.invoke(input, id, value);
        }
        if (!same(id, expected, active)) throw new IllegalStateException();
    }

    private JSONObject change(Object id, List<String> before, String current, String target,
                              boolean trio) throws Exception {
        List<String> expected = new ArrayList<>();
        if (trio) {
            for (String lang : TRIO) expected.add(KNOWN.get(lang));
        } else if (target != null) {
            expected.add(target);
        }
        if (!same(id, before, current)) throw new IllegalStateException();
        try {
            apply(id, expected, target, before);
            return new JSONObject().put("changed", true);
        } catch (Exception failed) {
            // Android puede rechazar una operación después de aceptar las anteriores.
            try {
                apply(id, before, current, expected);
            } catch (Exception incomplete) {
                return new JSONObject().put("error", "restore_failed");
            }
            return new JSONObject().put("error", "restored");
        }
    }

    private JSONObject run(String[] args) throws Exception {
        boolean trio = args.length == 3 && args[0].equals("trio");
        boolean change = trio || (args.length == 3 && args[0].equals("set"));
        if (!change && !(args.length == 1 && args[0].equals("list"))) throw new IllegalArgumentException();
        List<InputDevice> devices = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (keyboard(d)) devices.add(d);
        }
        JSONArray list = new JSONArray();
        for (InputDevice d : devices) {
            Object id = InputDevice.class.getMethod("getIdentifier").invoke(d);
            String current = (String)get.invoke(input, id);
            List<String> before = layouts(id);
            String model = digest(group(d));
            String token = digest(model + "|" + d.getId() + "|" + d.getDescriptor() + "|" +
                                  current + "|" + before);
            String active = code(current);
            List<String> codes = new ArrayList<>();
            for (String value : before) codes.add(code(value));
            boolean shared = false;
            for (InputDevice other : devices) {
                if (other != d && group(other).equals(group(d))) shared = true;
            }
            // Solo se admite como perfil múltiple la combinación exacta de Mi TV Kit.
            boolean editable = current == null ? before.isEmpty() :
                before.contains(current) && available.containsAll(before) &&
                (before.size() == 1 || (codes.size() == TRIO.size() && codes.containsAll(TRIO)));
            List<String> choices = new ArrayList<>();
            if (!shared && editable) {
                for (String code : KNOWN.keySet()) {
                    if (available.contains(KNOWN.get(code))) choices.add(code);
                }
            }
            if (!change) {
                list.put(new JSONObject().put("name", d.getName()).put("model", model).put("token", token)
                    .put("current", active).put("choices", new JSONArray(choices)).put("shared", shared)
                    .put("enabled", new JSONArray(codes)).put("verified", editable && matches(d, active)));
                continue;
            }
            if (!token.equals(args[1])) continue;
            if (shared || !editable) break;
            if (trio) {
                if (!TRIO.contains(args[2]) || !choices.containsAll(TRIO)) break;
            } else if (!choices.contains(args[2]) && !"auto".equals(args[2])) break;
            return change(id, before, current, KNOWN.get(args[2]), trio);
        }
        if (change) throw new IllegalStateException();
        return new JSONObject().put("devices", list);
    }

    public static void main(String[] args) {
        try {
            System.out.println(new TecladoKit().run(args));
        } catch (Exception | LinkageError e) {
            System.out.println("{\"error\":\"unavailable\"}");
        }
    }
}
