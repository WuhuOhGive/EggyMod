package com.su.eggymod;

import net.minecraft.class_1799;

/**
 * Supplies the bomb item stack the 爆破师 MOBA mode renders in hand. The actual inventory holds
 * no bomb (the bomb items were removed); only this client-side display stack of the internal
 * {@code bomber:held_bomb} item is handed to the first-person and MmdSkin third-person renderers.
 */
public final class SuMobaHeld {

    private static Object cached;
    private static boolean tried;
    private static boolean failed;

    private SuMobaHeld() {
    }

    private static Object bombStack() {
        if (tried) {
            return cached;
        }
        tried = true;
        try {
            ClassLoader loader = SuMobaHeld.class.getClassLoader();
            Class<?> mod = Class.forName("com.su.bomber.BomberMod", false, loader);
            Object item = mod.getField("HELD_BOMB").get(null);
            if (item == null) {
                return null;
            }
            Class<?> stackClass = Class.forName("net.minecraft.class_1799", false, loader);
            // 1.20.1 ItemStack constructors take ItemConvertible (class_1935), which is a
            // super-interface of Item (class_1792); pick the matching single-arg constructor
            // reflectively so no extra intermediary stub is needed.
            for (java.lang.reflect.Constructor<?> ctor : stackClass.getConstructors()) {
                Class<?>[] params = ctor.getParameterTypes();
                if (params.length == 1 && params[0].isInstance(item)) {
                    cached = ctor.newInstance(item);
                    return cached;
                }
            }
            for (java.lang.reflect.Constructor<?> ctor : stackClass.getConstructors()) {
                Class<?>[] params = ctor.getParameterTypes();
                if (params.length == 2 && params[0].isInstance(item) && params[1] == int.class) {
                    cached = ctor.newInstance(item, 1);
                    return cached;
                }
            }
            EggyMod.log("su moba held bomb unavailable: no matching ItemStack constructor");
            return null;
        } catch (Throwable t) {
            if (!failed) {
                failed = true;
                EggyMod.log("su moba held bomb unavailable: " + t);
            }
            return null;
        }
    }

    /** The display bomb stack, or EMPTY when the internal item is unavailable. */
    public static class_1799 heldStack() {
        Object stack = bombStack();
        return stack instanceof class_1799 ? (class_1799) stack : class_1799.field_8037;
    }

    public static class_1799 empty() {
        return class_1799.field_8037;
    }
}
