package com.su.eggymod;

/**
 * Keeps the swing animation alive long enough to finish, so the held item stays in the hand.
 *
 * <p>MmdSkin puts a swing on layer 1 only while {@code LivingEntity.handSwinging} is true, and
 * the game clears that flag after 6 ticks (0.3 s). The swing clips are 24 frames (0.8 s), so the
 * layer is torn down while the arm is still up: {@code GetRightHandMat} snaps back to the idle
 * pose in a single frame while the mesh blends back over 0.25 s, and since the item is drawn from
 * that matrix it teleports out of the hand at the start of the retraction. Measured with the
 * native engine (nat/T20): 8.4 units (about half a block) of separation during the fade-out, and
 * 0.99 (the constant surface offset) when the layer is only dropped after the clip has settled.
 *
 * <p>Holding the flag on until the clip has returned to idle makes the teardown pose equal the
 * layer-0 pose, which is the one case the native matrix agrees with the mesh.
 */
final class SwingHold {

    /** Clip length in ms (24 frames at 30 fps) plus margin for the tick the layer starts on. */
    private static final long DEFAULT_HOLD_MS = 900L;

    private static Object trackedPlayer;
    private static boolean forcing;
    private static long holdUntil;
    private static Boolean mmdskinPresent;

    private SwingHold() {
    }

    static void tick(Object player) {
        if (!Config.swingHold || !available() || !GameRefs.hasSwingBindings()) {
            return;
        }
        if (player == null) {
            reset();
            return;
        }
        if (player != trackedPlayer) {
            trackedPlayer = player;
            reset();
        }
        try {
            boolean swinging = GameRefs.isHandSwinging(player);
            long now = System.currentTimeMillis();
            if (swinging && !forcing) {
                // A swing started on its own - remember when the clip has to be released.
                forcing = true;
                holdUntil = now + holdMs();
            }
            if (!forcing) {
                return;
            }
            if (now < holdUntil) {
                // The game clears the flag itself after 6 ticks; put it back until the clip ends.
                GameRefs.setHandSwinging(player, true);
            } else {
                // Clip is back at idle: drop the layer here instead of somewhere mid-arc.
                GameRefs.setHandSwinging(player, false);
                reset();
            }
        } catch (Throwable ignored) {
        }
    }

    static void reset() {
        forcing = false;
        holdUntil = 0L;
    }

    static String describe() {
        if (!Config.swingHold) {
            return "off";
        }
        if (!available()) {
            return "off (no mmdskin)";
        }
        return GameRefs.hasSwingBindings() ? holdMs() + "ms" : "unavailable";
    }

    /**
     * Without MmdSkin there is no swing layer to keep alive, and forcing the flag would only make
     * the vanilla arm swing repeat on its own.
     */
    private static boolean available() {
        if (mmdskinPresent == null) {
            mmdskinPresent = GameRefs.mmdskinPresent();
        }
        return mmdskinPresent;
    }

    private static long holdMs() {
        long ms = Config.swingHoldMs > 0 ? Config.swingHoldMs : DEFAULT_HOLD_MS;
        return Math.max(300L, Math.min(3000L, ms));
    }
}
