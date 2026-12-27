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
            Class<?> itemClass = Class.forName("net.minecraft.class_1792", false, loader);
            cached = stackClass.getConstructor(itemClass).newInstance(item);
            return cached;
        } catch (Throwable t) {
            if (!failed) {
                failed = true;
                EggyMod.log("su moba held bomb unavailable: " + t);
            }
            return null;
        }
    }

    /** The display bomb stack, or null when the internal item is unavailable. */
    public static class_1799 heldStack() {
        Object stack = bombStack();
        return stack instanceof class_1799 ? (class_1799) stack : null;
    }

    public static class_1799 empty() {
        return class_1799.field_8037;
    }
}
