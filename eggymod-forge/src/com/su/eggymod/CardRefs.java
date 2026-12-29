package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Forge reflection bridge used by the platform-neutral {@link CardState}.
 * Forge 1.20.1 runtime uses Mojmap class names and SRG member names (m_ / f_); keeping every game
 * lookup reflective avoids any compile-time mapping mismatch.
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
    private static final Class<?> HOSTILE;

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
    private static final Field F_VEC_Y;
    private static Method M_GET_ATTACK_DAMAGE;
    private static Method M_IS_CLIENT_SIDE;
    private static Object ATTACK_DAMAGE;

    static {
        try {
            ENTITY = Class.forName("net.minecraft.world.entity.Entity");
            LIVING = Class.forName("net.minecraft.world.entity.LivingEntity");
            PLAYER = Class.forName("net.minecraft.world.entity.player.Player");
            DAMAGE_SOURCE = Class.forName("net.minecraft.world.damagesource.DamageSource");
            WORLD = Class.forName("net.minecraft.world.level.Level");
            ATTRIBUTE = Class.forName("net.minecraft.world.entity.ai.attributes.Attribute");
            ATTRIBUTE_INSTANCE = Class.forName("net.minecraft.world.entity.ai.attributes.AttributeInstance");
            ATTRIBUTE_MODIFIER = Class.forName("net.minecraft.world.entity.ai.attributes.AttributeModifier");
            ATTRIBUTE_OP = Class.forName("net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation");
            ATTRIBUTES = Class.forName("net.minecraft.world.entity.ai.attributes.Attributes");
            VEC3 = Class.forName("net.minecraft.world.phys.Vec3");
            Class<?> hostileCls;
            try {
                hostileCls = Class.forName("net.minecraft.world.entity.monster.Enemy");
            } catch (Throwable t) {
                hostileCls = Class.forName("net.minecraft.world.entity.monster.Monster");
            }
            HOSTILE = hostileCls;

            M_UUID = ENTITY.getMethod("m_20148_");
            // Forge DamageSource: getEntity() = causing entity/attacker, getDirectEntity() = direct source.
            M_GET_ATTACKER = DAMAGE_SOURCE.getMethod("m_7639_");
            M_GET_ENTITY = DAMAGE_SOURCE.getMethod("m_7640_");
            M_GET_WORLD = ENTITY.getMethod("m_9236_");
            M_GET_DAMAGE_SOURCES = WORLD.getMethod("m_269111_");
            M_GENERIC = Class.forName("net.minecraft.world.damagesource.DamageSources").getMethod("m_269264_");
            M_ARMOR = LIVING.getMethod("m_21230_");
            M_IS_DEAD = LIVING.getMethod("m_21224_");
            M_IS_SPECTATOR = PLAYER.getMethod("m_5833_");
            M_HEALTH = LIVING.getMethod("m_21223_");
            M_MAX_HEALTH = LIVING.getMethod("m_21233_");
            M_GET_VELOCITY = ENTITY.getMethod("m_20184_");
            M_HEAL = LIVING.getMethod("m_5634_", float.class);
            M_GET_ATTR_INSTANCE = LIVING.getMethod("m_21051_", ATTRIBUTE);
            M_ADD_TEMP_MOD = ATTRIBUTE_INSTANCE.getMethod("m_22118_", ATTRIBUTE_MODIFIER);
            M_REMOVE_MOD = ATTRIBUTE_INSTANCE.getMethod("m_22120_", UUID.class);
            C_MODIFIER = ATTRIBUTE_MODIFIER.getConstructor(UUID.class, String.class, double.class, ATTRIBUTE_OP);
            Object[] ops = (Object[]) ATTRIBUTE_OP.getMethod("values").invoke(null);
            Object multiplyTotal = ops.length > 2 ? ops[2] : ops[0];
            for (Object op : ops) {
                String n = String.valueOf(op);
                if ("MULTIPLY_TOTAL".equals(n) || n.endsWith("MULTIPLY_TOTAL")) {
                    multiplyTotal = op;
                    break;
                }
            }
            OP_MULTIPLY_TOTAL = multiplyTotal;
            MOVEMENT_SPEED = ATTRIBUTES.getField("f_22279_").get(null);
            F_VEC_Y = VEC3.getField("f_82480_");
        } catch (Throwable t) {
            throw new ExceptionInInitializerError(t);
        }
        // Optional handles (普攻扫击): isolated so a mapping slip cannot break the card system.
        try {
            ATTACK_DAMAGE = ATTRIBUTES.getField("f_22281_").get(null);
            M_GET_ATTACK_DAMAGE = LIVING.getMethod("m_21133_", ATTRIBUTE);
            M_IS_CLIENT_SIDE = WORLD.getMethod("m_5776_");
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
        if (M_IS_CLIENT_SIDE == null || world == null) {
            return false;
        }
        try {
            return !(Boolean) M_IS_CLIENT_SIDE.invoke(world);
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
            return entity != null && HOSTILE.isInstance(entity);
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
            com.su.eggymod.GameRefs.setVelocity(entity, com.su.eggymod.GameRefs.velocityX(entity),
                    y, com.su.eggymod.GameRefs.velocityZ(entity));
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
        boolean empty = "minecraft:air".equals(key) || "block.minecraft.air".equals(key)
                || "item.minecraft.air".equals(key);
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
            Class<?> inventoryClass = Class.forName("net.minecraft.world.entity.player.Inventory");
            Class<?> stackClass = Class.forName("net.minecraft.world.item.ItemStack");
            Object inventory = PLAYER.getMethod("m_150109_").invoke(player);
            Method size = inventoryClass.getMethod("m_6643_");
            Method getStack = inventoryClass.getMethod("m_8020_", int.class);
            Method getItem = stackClass.getMethod("m_41720_");
            Object empty = stackClass.getField("f_41583_").get(null);
            int n = ((Number) size.invoke(inventory)).intValue();
            for (int i = 0; i < n; i++) {
                Object stack = getStack.invoke(inventory, i);
                if (stack == null || stack == empty) {
                    continue;
                }
                Object item = getItem.invoke(stack);
                Class<?> regIface = Class.forName("net.minecraftforge.registries.IForgeRegistry");
                Object itemRegistry = Class.forName("net.minecraftforge.registries.ForgeRegistries")
                        .getField("ITEMS").get(null);
                Object rl = regIface.getMethod("getKey", Class.forName("net.minecraft.world.level.ItemLike"))
                        .invoke(itemRegistry, item);
                String reg = rl == null ? "" : rl.toString();
                String tl = "item." + reg.replace(':', '.');
                if (itemId.equals(reg) || itemId.equals(tl)) {
                    stackClass.getMethod("m_41774_", int.class).invoke(stack, 1);
                    return;
                }
            }
        } catch (Throwable t) {
            log("voucher consume failed: " + t);
        }
    }
}
