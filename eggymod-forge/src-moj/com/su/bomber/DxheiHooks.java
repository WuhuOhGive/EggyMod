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

    /** Skill damage formula implemented by the egg-mod half: flat + ratio * physical attack. */
    public interface Formula {
        /** Returns the damage, or -1 when the thrower is not one of the 蛋仔 card characters. */
        float apply(Object thrower, float flat, float ratio, boolean basic);
    }

    /** Installed by the egg-mod half when cards initialise. */
    public static Formula formula;

    /** Spell (法术攻击) variant of {@link Formula}, used by 蛋小蓝's skills. */
    public interface SpellFormula {
        /** Returns the damage, or -1 when the thrower is not one of the 蛋仔 card characters. */
        float apply(Object thrower, float flat, float ratio, boolean basic);
    }

    /** Installed by the egg-mod half when cards initialise. */
    public static SpellFormula spell;
    /** Notified when a soft bomb attaches (+1) to / leaves (-1) a thrower (sticky bomb attack speed). */
    public static java.util.function.BiConsumer<Object, Integer> sticky;

    /** Checks whether a living entity is currently playing 蛋小蓝 (attracted by gravity bombs, never hurt by them). */
    public interface DxlanCheck {
        boolean test(Object entity);
    }

    /** Installed by the egg-mod half when cards initialise. */
    public static DxlanCheck dxlan;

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

    /** Skill formula with fallback -1 when the hook is not installed or the thrower is not a card character. */
    public static float formula(Object thrower, float flat, float ratio, boolean basic) {
        try {
            Formula f = formula;
            if (f != null && thrower != null) {
                return f.apply(thrower, flat, ratio, basic);
            }
        } catch (Throwable ignored) {
        }
        return -1.0F;
    }

    /** Spell formula (flat + ratio * spell attack) with fallback -1. */
    public static float spell(Object thrower, float flat, float ratio, boolean basic) {
        try {
            SpellFormula f = spell;
            if (f != null && thrower != null) {
                return f.apply(thrower, flat, ratio, basic);
            }
        } catch (Throwable ignored) {
        }
        return -1.0F;
    }

    public static void sticky(Object thrower, int delta) {
        try {
            java.util.function.BiConsumer<Object, Integer> handler = sticky;
            if (handler != null && thrower != null) {
                handler.accept(thrower, delta);
            }
        } catch (Throwable ignored) {
        }
    }

    /** True when the entity is a 蛋小蓝 player according to the egg-mod half. */
    public static boolean isDxlan(Object entity) {
        try {
            DxlanCheck c = dxlan;
            if (c != null && entity != null) {
                return c.test(entity);
            }
        } catch (Throwable ignored) {
        }
        return false;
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
