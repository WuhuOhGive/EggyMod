package com.su.eggymod;

/**
 * Single receiver for the sound keys the bomber entities send through {@code DxheiHooks.sound}:
 * each character voice set gets a chance to handle the key.
 */
public final class PropSounds {

    private PropSounds() {
    }

    public static void play(String key) {
        if (key == null) {
            return;
        }
        try {
            DxheiSounds.playHook(key);
        } catch (Throwable ignored) {
        }
        try {
            DxlanSounds.playHook(key);
        } catch (Throwable ignored) {
        }
    }
}
