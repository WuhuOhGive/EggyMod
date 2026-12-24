package com.su.eggymod;

import java.lang.reflect.Method;

/**
 * Optional adapter for TACZ (Timeless &amp; Classics Guns: Zero), the gun mod.
 *
 * <p>Two of our behaviours fight it, both only while a gun is in the main hand:</p>
 *
 * <ul>
 *   <li>{@link SwingHold} pins {@code handSwinging} for 900 ms so MmdSkin can finish a swing clip.
 *       TACZ swings the hand on every shot, so the flag would come back on straight after every
 *       release and the arm would stay in the swing pose between shots - the hold has to stand
 *       down while a gun is held.</li>
 *   <li>Aiming, reloading and drawing all cancel the sprint in TACZ, but our roll layer and the
 *       knockback loop run off their own state machine, which still sees "sprinting" for the tick
 *       or two before TACZ applies its own change. Both should yield while the gun is busy.</li>
 * </ul>
 *
 * <p>No TACZ class is linked at compile time: everything is reflection behind
 * {@link #available()}, so the mod loads and behaves exactly as before when TACZ is missing, and a
 * TACZ update that renames a method only costs the compat layer - never the mod.</p>
 */
final class TaczCompat {

    /** Registry name of the one item every TACZ gun is an instance of (guns differ by NBT). */
    private static final String GUN_TRANSLATION_KEY = "item.tacz.modern_kinetic_gun";

    private static final int AIM = 1;
    private static final int RELOAD = 2;
    private static final int DRAW = 4;

    private static Boolean available;

    private static Method mFromLivingEntity;
    private static Method mIsAiming;
    private static Method mReloadState;
    private static Method mDrawCooldown;
    private static Method mStateType;
    private static Method mIsReloading;

    private static Method mGetMainHand;
    private static Method mGetItem;
    private static Method mItemKey;

    /** Item objects are singletons, so one entry is enough: main hand swaps are rare. */
    private static Object cachedItem;
    private static boolean cachedIsGun;

    private TaczCompat() {
    }

    /** TACZ installed *and* every reflective handle resolved. */
    static boolean available() {
        if (available == null) {
            available = GameRefs.modPresent("tacz") && bind();
        }
        return available;
    }

    static String version() {
        return GameRefs.modPresent("tacz") ? GameRefs.modVersion("tacz") : "absent";
    }

    private static boolean bind() {
        try {
            Class<?> living = Class.forName("net.minecraft.world.entity.LivingEntity");      // LivingEntity
            Class<?> stack = Class.forName("net.minecraft.world.item.ItemStack");       // ItemStack
            Class<?> item = Class.forName("net.minecraft.world.item.Item");        // Item
            mGetMainHand = living.getMethod("m_21205_");                   // getMainHandStack()
            mGetItem = stack.getMethod("m_41720_");                        // getItem()
            mItemKey = item.getMethod("m_5524_");                         // getTranslationKey()

            Class<?> operator = Class.forName("com.tacz.guns.api.entity.IGunOperator");
            for (Method m : operator.getMethods()) {
                if (m.getName().equals("fromLivingEntity") && m.getParameterCount() == 1) {
                    mFromLivingEntity = m;
                    break;
                }
            }
            if (mFromLivingEntity == null) {
                EggyMod.log("tacz has no fromLivingEntity(), compat disabled");
                return false;
            }
            mIsAiming = operator.getMethod("getSynIsAiming");
            mReloadState = operator.getMethod("getSynReloadState");
            mDrawCooldown = operator.getMethod("getSynDrawCoolDown");
            Class<?> reload = Class.forName("com.tacz.guns.api.entity.ReloadState");
            mStateType = reload.getMethod("getStateType");
            Class<?> stateType = Class.forName("com.tacz.guns.api.entity.ReloadState$StateType");
            mIsReloading = stateType.getMethod("isReloading");
            return true;
        } catch (Throwable t) {
            EggyMod.log("tacz is installed but the api does not match (" + t + "), compat disabled");
            return false;
        }
    }

    /** True when the main hand holds a TACZ gun. Cheap: the answer is cached per item object. */
    static boolean holdingGun(Object player) {
        if (!Config.taczCompat || player == null || !available()) {
            return false;
        }
        try {
            Object stack = mGetMainHand.invoke(player);
            if (stack == null) {
                return false;
            }
            Object item = mGetItem.invoke(stack);
            if (item == null) {
                return false;
            }
            if (item == cachedItem) {
                return cachedIsGun;
            }
            // The class name survives a registry rename; the translation key survives a refactor.
            boolean gun = item.getClass().getName().endsWith("ModernKineticGunItem")
                    || GUN_TRANSLATION_KEY.equals(itemKey(item));
            cachedItem = item;
            cachedIsGun = gun;
            return gun;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Should the roll layer and the knockback loop stand down for this player? True while the gun
     * is aiming, reloading or being drawn - the three states where a roll would look wrong and,
     * more importantly, where TACZ is about to cancel the sprint itself.
     */
    static boolean blocksRoll(Object player) {
        return stateFlags(player) > 0;
    }

    /** True while the gun is held up and being aimed - the trigger for the aim pose. */
    static boolean aiming(Object player) {
        return (stateFlags(player) & AIM) != 0;
    }

    /** Bit flags for the debug log: 0 = no gun or idle gun, -1 = could not be read. */
    static int stateFlags(Object player) {
        if (!holdingGun(player)) {
            return 0;
        }
        try {
            Object operator = mFromLivingEntity.invoke(null, player);
            if (operator == null) {
                return 0;
            }
            int flags = 0;
            if (Boolean.TRUE.equals(mIsAiming.invoke(operator))) {
                flags |= AIM;
            }
            Object reload = mReloadState.invoke(operator);
            if (reload != null) {
                Object type = mStateType.invoke(reload);
                if (type != null && Boolean.TRUE.equals(mIsReloading.invoke(type))) {
                    flags |= RELOAD;
                }
            }
            Object draw = mDrawCooldown.invoke(operator);
            if (draw instanceof Number && ((Number) draw).longValue() > 0L) {
                flags |= DRAW;
            }
            return flags;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Human readable state for the debug log; one line per transition, not per tick. */
    static String describe(int flags, boolean gun) {
        if (!gun) {
            return "no gun";
        }
        if (flags < 0) {
            return "gun (state unreadable)";
        }
        if (flags == 0) {
            return "gun idle";
        }
        StringBuilder sb = new StringBuilder("gun");
        if ((flags & AIM) != 0) {
            sb.append(" aim");
        }
        if ((flags & RELOAD) != 0) {
            sb.append(" reload");
        }
        if ((flags & DRAW) != 0) {
            sb.append(" draw");
        }
        return sb.toString();
    }

    private static String itemKey(Object item) {
        try {
            Object key = mItemKey.invoke(item);
            return key == null ? "" : key.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
