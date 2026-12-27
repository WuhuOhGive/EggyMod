package com.su.eggymod;

/**
 * Shared constants the guard mixins hand back (InteractionResult.PASS / InteractionHand.OFF_HAND).
 * Looked up reflectively once so a mapping change can never crash a mixin at class load time.
 */
public final class MobaKeys {

    /** {@code InteractionResult.PASS} or null when unavailable. */
    public static final Object PASS = lookup("net.minecraft.world.InteractionResult", "PASS");
    /** {@code InteractionHand.OFF_HAND} or null when unavailable. */
    public static final Object OFF_HAND = lookup("net.minecraft.world.InteractionHand", "OFF_HAND");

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
