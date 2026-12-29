package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Intermediary-name reflection bridge used by the platform-neutral {@link CardState}.
 * Fabric production jars use intermediary names at runtime, so no Fabric API compile-time types
 * are needed here.
 */
public final class CardRefs {

    private static final Class<?> ENTITY;
    private static final Class<?> LIVING;
    private static final Class<?> PLAYER;
    private static final Class<?> DAMAGE_SOURCE;
    private static final Class<?> WORLD;
    private static final Class<?> ATTRIBUTE;
    private static final Class<?> ATTRIBUTE_INSTANCE;
    private static final Class<?> ATTRIBUTE_MODIFIER;
    private static final Class<?> ATTRIBUTE_OP;
    private static final Class<?> ATTRIBUTES;
    private static final Class<?> VEC3;

    private static final Method M_UUID;
    private static final Method M_GET_ATTACKER;
    private static final Method M_GET_ENTITY;
    private static final Method M_GET_WORLD;
    private static final Method M_GET_DAMAGE_SOURCES;
    private static final Method M_GENERIC;
    private static final Method M_ARMOR;
    private static final Method M_IS_DEAD;
    private static final Method M_IS_SPECTATOR;
    private static final Method M_HEALTH;
    private static final Method M_MAX_HEALTH;
    private static final Method M_GET_VELOCITY;
    private static final Method M_HEAL;
    private static final Method M_GET_ATTR_INSTANCE;
    private static final Method M_ADD_TEMP_MOD;
    private static final Method M_REMOVE_MOD;
    private static final Constructor<?> C_MODIFIER;
    private static final Object OP_MULTIPLY_TOTAL;
    private static final Object MOVEMENT_SPEED;
    private static Object ATTACK_DAMAGE;
    private static Field F_VEC_Y;
    private static Field F_WORLD_CLIENT;
    private static Method M_GET_ATTACK_DAMAGE;

    static {
        try {
            ENTITY = Class.forName("net.minecraft.class_1297");
            LIVING = Class.forName("net.minecraft.class_1309");
            PLAYER = Class.forName("net.minecraft.class_1657");
            DAMAGE_SOURCE = Class.forName("net.minecraft.class_1282");
            WORLD = Class.forName("net.minecraft.class_1937");
            ATTRIBUTE = Class.forName("net.minecraft.class_1320");
            ATTRIBUTE_INSTANCE = Class.forName("net.minecraft.class_1324");
            ATTRIBUTE_MODIFIER = Class.forName("net.minecraft.class_1322");
            ATTRIBUTE_OP = Class.forName("net.minecraft.class_1322$class_1323");
            ATTRIBUTES = Class.forName("net.minecraft.class_5134");
            VEC3 = Class.forName("net.minecraft.class_243");

            M_UUID = ENTITY.getMethod("method_5667");
            M_GET_ATTACKER = DAMAGE_SOURCE.getMethod("method_5529");
            M_GET_ENTITY = DAMAGE_SOURCE.getMethod("method_5526");
            M_GET_WORLD = ENTITY.getMethod("method_5770");
            M_GET_DAMAGE_SOURCES = WORLD.getMethod("method_48963");
            M_GENERIC = Class.forName("net.minecraft.class_8109").getMethod("method_48830");
            M_ARMOR = LIVING.getMethod("method_6096");
            M_IS_DEAD = LIVING.getMethod("method_29504");
            M_IS_SPECTATOR = PLAYER.getMethod("method_7325");
                        M_HEALTH = LIVING.getMethod("method_6032");
            M_MAX_HEALTH = LIVING.getMethod("method_6063");
            M_GET_VELOCITY = ENTITY.getMethod("method_18798");
            M_HEAL = LIVING.getMethod("method_6025", float.class);
            M_GET_ATTR_INSTANCE = LIVING.getMethod("method_5996", ATTRIBUTE);
            M_ADD_TEMP_MOD = ATTRIBUTE_INSTANCE.getMethod("method_26835", ATTRIBUTE_MODIFIER);
            M_REMOVE_MOD = ATTRIBUTE_INSTANCE.getMethod("method_6200", UUID.class);
            C_MODIFIER = ATTRIBUTE_MODIFIER.getConstructor(UUID.class, String.class, double.class, ATTRIBUTE_OP);
            OP_MULTIPLY_TOTAL = ATTRIBUTE_OP.getField("field_6331").get(null);
            MOVEMENT_SPEED = ATTRIBUTES.getField("field_23719").get(null);
            F_VEC_Y = VEC3.getField("field_1351");
        } catch (Throwable t) {
            throw new ExceptionInInitializerError(t);
        }
        // Optional handles (普攻扫击): isolated so a mapping slip cannot break the card system.
        try {
            ATTACK_DAMAGE = ATTRIBUTES.getField("field_23721").get(null);
            M_GET_ATTACK_DAMAGE = LIVING.getMethod("method_45325", ATTRIBUTE);
        } catch (Throwable ignored) {
        }
        try {
            Field f = WORLD.getDeclaredField("field_9236");
            f.setAccessible(true);
            F_WORLD_CLIENT = f;
        } catch (Throwable ignored) {
        }
    }

    private CardRefs() {
    }

    public static String configDir() {
        return com.su.eggymod.Config.configDir().getPath();
    }

    public static void log(String s) {
        EggyMod.log(s);
    }

    public static long now() {
        return System.currentTimeMillis();
    }

    public static boolean isLiving(Object entity) {
        return LIVING.isInstance(entity);
    }

    public static Object playerOf(Object living) {
        return PLAYER.isInstance(living) ? living : null;
    }

    public static boolean isPlayer(Object entity) {
        return entity != null && PLAYER.isInstance(entity);
    }

    /** True only on the logical server; used to run 普攻扫击 once per integrated-server tick. */
    public static boolean isServerWorld(Object world) {
        if (F_WORLD_CLIENT == null || world == null) {
            return false;
        }
        try {
            return !(Boolean) F_WORLD_CLIENT.get(world);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Bare-hand base melee damage including attribute modifiers (normally 1.0). */
    public static float attackDamageOf(Object player) {
        if (ATTACK_DAMAGE == null || M_GET_ATTACK_DAMAGE == null) {
            return 1.0F;
        }
        try {
            double value = ((Number) M_GET_ATTACK_DAMAGE.invoke(player, ATTACK_DAMAGE)).doubleValue();
            return (float) Math.max(1.0D, value);
        } catch (Throwable t) {
            return 1.0F;
        }
    }

    public static String uuidOf(Object entity) {
        if (entity == null) {
            return null;
        }
        try {
            return M_UUID.invoke(entity).toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static Object worldOf(Object entity) {
        if (entity == null) {
            return null;
        }
        try {
            return M_GET_WORLD.invoke(entity);
        } catch (Throwable t) {
            return null;
        }
    }

    public static Object damageAttacker(Object source) {
        if (source == null) {
            return null;
        }
        try {
            Object attacker = M_GET_ATTACKER.invoke(source);
            if (attacker != null) {
                return attacker;
            }
            return M_GET_ENTITY.invoke(source);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Player who caused a damage source: direct attacker, or owner of one of our projectiles. */
    public static Object playerSourceOf(Object source) {
        if (source == null) {
            return null;
        }
        Object attacker = damageAttacker(source);
        if (attacker != null && PLAYER.isInstance(attacker)) {
            return attacker;
        }
        Object entity = null;
        try {
            entity = M_GET_ENTITY.invoke(source);
        } catch (Throwable ignored) {
        }
        if (entity != null) {
            if (PLAYER.isInstance(entity)) {
                return entity;
            }
            if (entity.getClass().getName().startsWith("com.su.bomber.")) {
                try {
                    Object thrower = entity.getClass().getMethod("getThrower").invoke(entity);
                    if (PLAYER.isInstance(thrower)) {
                        return thrower;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    public static Object genericDamageSource(Object world) {
        if (world == null) {
            return null;
        }
        try {
            return M_GENERIC.invoke(M_GET_DAMAGE_SOURCES.invoke(world));
        } catch (Throwable t) {
            return null;
        }
    }

    public static float armorOf(Object living) {
        try {
            return ((Number) M_ARMOR.invoke(living)).floatValue();
        } catch (Throwable t) {
            return 0.0F;
        }
    }

    public static float healthOf(Object living) {
        try {
            return ((Number) M_HEALTH.invoke(living)).floatValue();
        } catch (Throwable t) {
            return 0.0F;
        }
    }

    public static float maxHealthOf(Object living) {
        try {
            return ((Number) M_MAX_HEALTH.invoke(living)).floatValue();
        } catch (Throwable t) {
            return 20.0F;
        }
    }

    public static boolean isDead(Object living) {
        try {
            return Boolean.TRUE.equals(M_IS_DEAD.invoke(living));
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isSpectator(Object entity) {
        try {
            return PLAYER.isInstance(entity) && Boolean.TRUE.equals(M_IS_SPECTATOR.invoke(entity));
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isHostile(Object entity) {
        try {
            return Class.forName("net.minecraft.class_1588").isInstance(entity);
        } catch (Throwable t) {
            return false;
        }
    }

    public static double velocityYOf(Object entity) {
        try {
            return F_VEC_Y.getDouble(M_GET_VELOCITY.invoke(entity));
        } catch (Throwable t) {
            return 0.0D;
        }
    }

    public static void setVelocityY(Object entity, double y) {
        try {
            Object velocity = M_GET_VELOCITY.invoke(entity);
            double x = com.su.eggymod.GameRefs.velocityX(entity);
            double z = com.su.eggymod.GameRefs.velocityZ(entity);
            com.su.eggymod.GameRefs.setVelocity(entity, x, y, z);
        } catch (Throwable ignored) {
        }
    }

    public static void heal(Object living, float amount) {
        try {
            M_HEAL.invoke(living, amount);
        } catch (Throwable ignored) {
        }
    }

    public static void hurt(Object living, Object source, float amount) {
        try {
            com.su.eggymod.GameRefs.hurtEntity(living, source, amount);
        } catch (Throwable ignored) {
        }
    }

    /** 普攻 = left-click bare-hand attack, only in 爆破师 (su) mode. */
    public static boolean isPunch(Object attacker, Object source) {
        String uuid = uuidOf(attacker);
        String key = GameRefs.mainHandKey(attacker);
        boolean empty = "minecraft:air".equals(key) || "block.minecraft.air".equals(key);
        return empty && CardState.CHAR_SU.equals(CardState.activeCharacter(uuid));
    }

    public static void reduceSkillCooldowns(Object player, long ms) {
        DevilEgg.reduceCooldowns(ms);
        DxheiEgg.reduceCooldowns(ms);
        SuMobaEgg.reduceCooldowns(ms);
        DxlanEgg.reduceCooldowns(ms);
    }

    public static void setAttributeModifier(Object living, UUID id, String name, double value, boolean add) {
        if (!isLiving(living)) {
            return;
        }
        try {
            Object instance = M_GET_ATTR_INSTANCE.invoke(living, MOVEMENT_SPEED);
            if (instance == null) {
                return;
            }
            M_REMOVE_MOD.invoke(instance, id);
            if (add) {
                Object modifier = C_MODIFIER.newInstance(id, name, value, OP_MULTIPLY_TOTAL);
                M_ADD_TEMP_MOD.invoke(instance, modifier);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void removeAttributeModifier(Object living, UUID id) {
        setAttributeModifier(living, id, "eggymod_mod", 0.0D, false);
    }

    public static void consumeVoucher(Object player, String itemId) {
        if (player == null || itemId == null) {
            return;
        }
        try {
            Class<?> inventoryClass = Class.forName("net.minecraft.class_1263");
            Object inventory = PLAYER.getMethod("method_31548").invoke(player);
            Method size = inventoryClass.getMethod("method_5439");
            Method getStack = inventoryClass.getMethod("method_5438", int.class);
            int n = ((Number) size.invoke(inventory)).intValue();
            for (int i = 0; i < n; i++) {
                Object stack = getStack.invoke(inventory, i);
                if (stack == null) {
                    continue;
                }
                Object item = stack.getClass().getMethod("method_7909").invoke(stack);
                String key = item.getClass().getMethod("method_7876").invoke(item).toString();
                String reg = "eggymod:" + key.substring(key.lastIndexOf('.') + 1);
                if (itemId.equals(key) || itemId.equals(reg)) {
                    stack.getClass().getMethod("method_7934", int.class).invoke(stack, 1);
                    return;
                }
            }
        } catch (Throwable t) {
            log("voucher consume failed: " + t);
        }
    }
}
