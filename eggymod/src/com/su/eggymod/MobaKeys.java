package com.su.eggymod;

/**
 * Shared constants the guard mixins hand back (ActionResult.PASS / Hand.OFF_HAND). Looked up
 * reflectively once so a mapping change can never crash a mixin at class load time.
 */
public final class MobaKeys {

    /** {@code ActionResult.PASS} (class_1269.field_5811) or null when unavailable. */
    public static final Object PASS = lookup("net.minecraft.class_1269", "field_5811");
    /** {@code Hand.OFF_HAND} (class_1268.field_5810) or null when unavailable. */
    public static final Object OFF_HAND = lookup("net.minecraft.class_1268", "field_5810");

    private MobaKeys() {
    }

    private static Object lookup(String className, String field) {
        try {
            return Class.forName(className).getField(field).get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean isOffHand(Object hand) {
        return hand != null && OFF_HAND != null && hand == OFF_HAND;
    }
}
