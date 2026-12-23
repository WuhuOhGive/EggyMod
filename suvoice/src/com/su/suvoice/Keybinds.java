package com.su.suvoice;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Registers a real key binding, so the settings screen is reachable from
 * <em>Options &rarr; Controls &rarr; Key Binds</em> and can be rebound there like any vanilla key.
 *
 * <p>Reflective on purpose: the binding class and the fabric helper are both optional at runtime.
 * When the fabric key-binding module is missing, {@link #available()} stays false and the mod falls
 * back to polling the raw key from {@code open_key}.</p>
 */
final class Keybinds {

    static final String OPEN_KEY = "key.suvoice.config";
    static final String CATEGORY = "key.categories.suvoice";

    private static Object binding;
    private static Method mWasPressed;
    private static Method mBoundKey;

    private Keybinds() {
    }

    /** Registers the binding; the game then owns the key, including any rebind the player makes. */
    static boolean register(int defaultKey) {
        try {
            Class<?> bindingClass = Class.forName("net.minecraft.class_304");          // KeyBinding
            Class<?> typeClass = Class.forName("net.minecraft.class_3675$class_307");  // InputUtil.Type
            Object keysym = enumConstant(typeClass, "KEYSYM");

            Constructor<?> constructor = bindingClass.getConstructor(
                    String.class, typeClass, int.class, String.class);
            Object created = constructor.newInstance(OPEN_KEY, keysym, defaultKey, CATEGORY);

            // Fabric appends it to GameOptions.allKeys, which is what fills the controls screen.
            Class<?> helper = Class.forName(
                    "net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper");
            Object registered = helper.getMethod("registerKeyBinding", bindingClass)
                    .invoke(null, created);

            binding = registered != null ? registered : created;
            mWasPressed = bindingClass.getMethod("method_1436");                       // wasPressed()
            mBoundKey = bindingClass.getMethod("method_1428");                         // getBoundKeyTranslationKey()
            return true;
        } catch (Throwable t) {
            SuVoice.log("key binding unavailable (" + t + "), polling the raw key instead");
            return false;
        }
    }

    static boolean available() {
        return binding != null && mWasPressed != null;
    }

    /**
     * Looks the enum constant up by name instead of by intermediary field name, so a mapping slip
     * on {@code InputUtil.Type} cannot silently bind the mouse instead of the keyboard.
     */
    private static Object enumConstant(Class<?> enumClass, String name) throws Exception {
        Object[] constants = enumClass.getEnumConstants();
        if (constants != null) {
            for (Object constant : constants) {
                if (constant instanceof Enum && ((Enum<?>) constant).name().equals(name)) {
                    return constant;
                }
            }
        }
        return enumClass.getField("field_1668").get(null);   // KEYSYM, the only one we ever want
    }

    /** True once per physical press; the pending counter is consumed either way. */
    static boolean consume() {
        if (!available()) {
            return false;
        }
        try {
            return (Boolean) mWasPressed.invoke(binding);
        } catch (Throwable t) {
            return false;
        }
    }

    /** The key as the player sees it: "F10", "鼠标左键", "未绑定". */
    static String describeKey() {
        if (!available() || mBoundKey == null) {
            return glfwName(Config.openKey);
        }
        try {
            Object key = mBoundKey.invoke(binding);
            return pretty(key == null ? null : key.toString());
        } catch (Throwable t) {
            return glfwName(Config.openKey);
        }
    }

    static String describe() {
        return available()
                ? describeKey() + " (keybind)"
                : glfwName(Config.openKey) + " (raw poll)";
    }

    /** GLFW numbers F1..F25 as 290..314; everything else is reported by its raw code. */
    private static String glfwName(int code) {
        return code >= 290 && code <= 314 ? "F" + (code - 289) : String.valueOf(code);
    }

    /** Turns "key.keyboard.f9" into "F9"; anything unexpected is shown as it came. */
    private static String pretty(String translationKey) {
        if (translationKey == null) {
            return "未绑定";
        }
        if (translationKey.endsWith(".unknown")) {
            return "未绑定";
        }
        if (translationKey.startsWith("key.keyboard.")) {
            String name = translationKey.substring("key.keyboard.".length());
            return name.replace('.', ' ').toUpperCase(Locale.ROOT);
        }
        if (translationKey.startsWith("key.mouse.")) {
            String name = translationKey.substring("key.mouse.".length());
            return "鼠标" + name.toUpperCase(Locale.ROOT);
        }
        return translationKey;
    }
}
