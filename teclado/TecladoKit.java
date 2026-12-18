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
    static {
        KNOWN.put("es", STOCK + "spanish");
        KNOWN.put("lat", STOCK + "spanish_latin");
        KNOWN.put("us", STOCK + "english_us");
    }
    private final Object input;
    private final Method get, enabled, set, remove;
    private final List<String> available = new ArrayList<>();

    private TecladoKit() throws Exception {
        Class<?> manager = Class.forName("android.hardware.input.InputManager");
        Class<?> ident = Class.forName("android.hardware.input.InputDeviceIdentifier");
        input = manager.getMethod("getInstance").invoke(null);
        get = manager.getMethod("getCurrentKeyboardLayoutForInputDevice", ident);
        enabled = manager.getMethod("getEnabledKeyboardLayoutsForInputDevice", ident);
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
        if (code.equals("us")) return afterL == ';' && map.get(KeyEvent.KEYCODE_2, shift) == '@';
        return afterL == 'ñ' && map.get(KeyEvent.KEYCODE_SEMICOLON, shift) == 'Ñ' &&
            map.get(code.equals("es") ? KeyEvent.KEYCODE_2 : KeyEvent.KEYCODE_Q, alt) == '@';
    }

    private JSONObject run(String[] args) throws Exception {
        boolean change = args.length == 3 && args[0].equals("set");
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
            String[] layouts = (String[])enabled.invoke(input, id);
            Arrays.sort(layouts);
            String model = digest(group(d));
            String token = digest(model + "|" + d.getId() + "|" + d.getDescriptor() + "|" +
                                  current + "|" + Arrays.toString(layouts));
            String active = current == null ? "auto" : "custom";
            for (String code : KNOWN.keySet()) if (KNOWN.get(code).equals(current)) active = code;
            boolean shared = false;
            for (InputDevice other : devices) {
                if (other != d && group(other).equals(group(d))) shared = true;
            }
            // No reemplazar configuraciones personalizadas o de varios idiomas.
            boolean simple = current == null ? layouts.length == 0 :
                layouts.length == 1 && current.equals(layouts[0]) && available.contains(current);
            List<String> choices = new ArrayList<>();
            if (!shared && simple) {
                for (String code : KNOWN.keySet()) {
                    if (available.contains(KNOWN.get(code)) && !code.equals(active)) choices.add(code);
                }
                if (current != null) choices.add("auto");
            }
            if (!change) {
                list.put(new JSONObject().put("name", d.getName()).put("model", model).put("token", token)
                    .put("current", active).put("choices", new JSONArray(choices)).put("shared", shared)
                    .put("verified", simple && matches(d, active)));
                continue;
            }
            if (!token.equals(args[1])) continue;
            if (!choices.contains(args[2])) break;
            String target = KNOWN.get(args[2]); // auto vuelve al mapa genérico del dispositivo.
            if (target != null) set.invoke(input, id, target);
            if (current != null && Objects.equals(get.invoke(input, id), target == null ? current : target)) {
                remove.invoke(input, id, current);
            }
            if (!Objects.equals(get.invoke(input, id), target)) break;
            return new JSONObject().put("changed", true);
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
