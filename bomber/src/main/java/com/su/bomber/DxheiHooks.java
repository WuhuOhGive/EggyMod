package com.su.bomber;

import java.util.function.Consumer;

/**
 * Hooks the bomber entities (compiled separately from eggymod) use to ask the egg-mod half for
 * things it owns: prop sound effects (played through Java Sound) and damage attribution.
 */
public final class DxheiHooks {
    /** Receives prop sound keys: "skill1_hit", "box_throw", "box_hit". */
    public static Consumer<String> sound;
    /** Optional damage scaling hook checked before a prop hurts a target. */
    public static Consumer<String> event;
    /** Notified when a 爆破师 throws 大招炸弹 (技能3 / ultimate) for 绝招爆发. */
    public static Consumer<Object> ult;

    private DxheiHooks() {
    }

    public static void sound(String key) {
        try {
            Consumer<String> handler = sound;
            if (handler != null) {
                handler.accept(key);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void ult(Object player) {
        try {
            Consumer<Object> handler = ult;
            if (handler != null) {
                handler.accept(player);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void event(String key) {
        try {
            Consumer<String> handler = event;
            if (handler != null) {
                handler.accept(key);
            }
        } catch (Throwable ignored) {
        }
    }
}
