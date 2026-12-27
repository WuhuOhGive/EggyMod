package com.su.eggymod;

/**
 * Playback-speed factor for the active 蛋仔 character's basic-attack clip.
 *
 * <p>MmdSkin's native engine has no per-animation speed argument: the update loop simply feeds
 * it the frame delta. {@code AnimSpeedMixin} therefore scales the delta passed into that model
 * for the ticks where its basic-attack clip is on screen, so a higher 攻击速度 makes the normal
 * attack motion play faster and a slower one (e.g. 蓄力重击) makes it play slower. Every other
 * model and every other clip keeps the untouched 1.0 factor.</p>
 */
public final class AnimSpeed {

    private static volatile String folder = "";
    private static volatile float factor = 1.0F;

    private AnimSpeed() {
    }

    /** Called once per client tick by the active character state machine. */
    static void set(String modelFolder, float speed) {
        if (modelFolder == null || modelFolder.isEmpty() || Math.abs(speed - 1.0F) < 0.01F) {
            folder = "";
            factor = 1.0F;
            return;
        }
        folder = modelFolder;
        factor = Math.max(0.25F, Math.min(4.0F, speed));
    }

    static void clear() {
        folder = "";
        factor = 1.0F;
    }

    /** Factor to apply to the model living in {@code modelDir} (0.25..4.0, 1.0 for everything else). */
    public static float factorFor(String modelDir) {
        String want = folder;
        float f = factor;
        if (want.isEmpty() || Math.abs(f - 1.0F) < 0.01F || modelDir == null) {
            return 1.0F;
        }
        String norm = modelDir.replace('\\', '/');
        while (norm.endsWith("/")) {
            norm = norm.substring(0, norm.length() - 1);
        }
        int slash = norm.lastIndexOf('/');
        String last = slash >= 0 ? norm.substring(slash + 1) : norm;
        return want.equals(last) ? f : 1.0F;
    }
}
