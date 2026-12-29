package com.su.eggymod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Card selections, per-character stats and combat effects for 蛋仔 characters.
 *
 * <p>A card only applies to the character it was chosen for (key {@code uuid|character}), where
 * character is {@code su} (爆破师), {@code mgd} (魔鬼蛋), {@code dxhei} (蛋小黑) or {@code dxlan} (蛋小蓝). Runtime stacks
 * and cooldowns are kept per character too; 生命能量 kill progress is persisted alongside the
 * chosen cards in {@code config/eggymod/cards.properties}.</p>
 *
 * <p>All game-type details go through {@link CardRefs}, so this file is identical in the Fabric and
 * Forge builds.</p>
 */
public final class CardState {

    public static final String CHAR_SU = "su";
    public static final String CHAR_MGD = "mgd";
    public static final String CHAR_DXHEI = "dxhei";
    public static final String CHAR_DXLAN = "dxlan";

    private static final UUID ICE_SPEED_ID = UUID.fromString("5f3a1c10-0001-4000-8000-000000000001");
    private static final UUID TURBINE_SPEED_ID = UUID.fromString("5f3a1c10-0002-4000-8000-000000000002");
    private static final Random RANDOM = new Random();

    private static final Map<String, Runtime> RUNTIME = new ConcurrentHashMap<>();
    /** target uuid -> {LivingEntity, expire ms} so the speed modifier is removed from the right entity. */
    private static final Map<String, Object[]> ICE_SPEED = new ConcurrentHashMap<>();
    private static final Map<String, Long> ICE_HEAL = new ConcurrentHashMap<>();
    /** Local/integrated player UUID -> active 蛋仔 character (null when not a card character). */
    private static final Map<String, String> ACTIVE = new ConcurrentHashMap<>();

    private static final ThreadLocal<HitCtx> LAST_HIT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> IN_REFLECT = ThreadLocal.withInitial(() -> Boolean.FALSE);
    /** Set by {@link #skillDamage} right before a hit so the 普攻 card effects know its kind. */
    private static final ThreadLocal<Boolean> BASIC_HIT = new ThreadLocal<>();
    /** 爆破师 -> number of attached 粘性炸弹 (gives +30% attack speed while at least one is stuck). */
    private static final Map<String, Integer> STICKY = new ConcurrentHashMap<>();
    private static final float BASE_ATTACK = 10.0F;
    private static final float STICKY_ATTACK_SPEED = 0.30F;
    private static volatile java.lang.reflect.Method mStickyOnHit;
    private static volatile boolean stickyLookupTried;

    static final class Runtime {
        String character;
        final Set<String> cards = ConcurrentHashMap.newKeySet();
        int calmStacks;
        int lifeKills;
        int turbineStacks;
        long turbineUntil;
        int punchCount;
        long scytheReadyAt;
        long hitRunReadyAt;
        boolean hitRunArmed;
        long ultUntil;
        long jumpReadyAt;
    }

    public static final class Stats {
        public float physicalAttack;
        public float spellAttack;
        public float attackSpeedMul = 1.0F;
        public float critChance;
        public float maxHealthFlat;
        public float maxHealthMul = 1.0F;
        public float cooldownReduction;
        public float reflectRatio;
        public float jumpHeightMul = 1.0F;
        public long jumpCooldownMs;
        public float cdReduceOnHurtChance;
        public long cdReduceOnHurtMs;
        public boolean ice;
        public boolean hitAndRun;
        public boolean ultBurst;
        public boolean springCat;
        public boolean anchor;
        public boolean heavyStrike;
        public boolean photon;
        public boolean scythe;
        public boolean turbine;
        public boolean calmPurple;
        public boolean calmRainbow;
        public boolean lifeEnergy;

        public float cooldownFactor() {
            return Math.max(0.10F, 1.0F - cooldownReduction);
        }
    }

    private static final class HitCtx {
        String uuid;
        String character;
        Object attacker;
        Object victim;
        Stats stats;
        boolean punch;
        boolean crit;
        float amount;
    }

    private CardState() {
    }

    // ------------------------------------------------------------- character mapping

    /** Maps an MmdSkin model folder to one of the three 蛋仔 characters, or null. */
    public static String characterOfFolder(String folder) {
        if (folder == null) {
            return null;
        }
        String f = folder.toLowerCase(java.util.Locale.ROOT);
        if ("dxhei".equals(f)) {
            return CHAR_DXHEI;
        }
        if ("dxlan".equals(f)) {
            return CHAR_DXLAN;
        }
        if ("mgd".equals(f)) {
            return CHAR_MGD;
        }
        if (f.startsWith("su")) {
            return CHAR_SU;
        }
        return null;
    }

    public static String characterName(String character) {
        if (CHAR_DXHEI.equals(character)) {
            return "蛋小黑";
        }
        if (CHAR_DXLAN.equals(character)) {
            return "蛋小蓝";
        }
        if (CHAR_MGD.equals(character)) {
            return "魔鬼蛋";
        }
        if (CHAR_SU.equals(character)) {
            return "爆破师";
        }
        return "蛋仔";
    }

    public static void setActiveCharacter(String uuid, String character) {
        if (uuid == null) {
            return;
        }
        if (character == null) {
            ACTIVE.remove(uuid);
        } else {
            ACTIVE.put(uuid, character);
        }
    }

    public static String activeCharacter(String uuid) {
        return uuid == null ? null : ACTIVE.get(uuid);
    }

    private static Runtime runtime(String uuid, String character) {
        if (uuid == null || character == null) {
            return null;
        }
        String key = uuid + "|" + character;
        Runtime rt = RUNTIME.get(key);
        if (rt == null) {
            rt = new Runtime();
            rt.character = character;
            RUNTIME.put(key, rt);
        }
        return rt;
    }

    public static List<String> cardsOf(String uuid, String character) {
        Runtime rt = runtime(uuid, character);
        return rt == null ? new ArrayList<>() : new ArrayList<>(rt.cards);
    }

    public static void choose(String uuid, String character, String cardId) {
        Runtime rt = runtime(uuid, character);
        if (rt == null || CardDefs.byId(cardId) == null) {
            return;
        }
        rt.cards.add(cardId);
        save();
    }

    // ------------------------------------------------------------- stats

    public static Stats stats(String uuid, String character, float armor, long now) {
        Stats s = new Stats();
        s.physicalAttack = BASE_ATTACK;
        s.spellAttack = BASE_ATTACK;
        float stickySpeed = stickyCount(uuid) > 0 ? STICKY_ATTACK_SPEED : 0.0F;
        Runtime rt = runtime(uuid, character);
        if (rt == null || rt.cards.isEmpty()) {
            s.attackSpeedMul = 1.0F + stickySpeed;
            return s;
        }
        Set<String> c = rt.cards;
        float physical = 0.0F;
        float spell = 0.0F;
        float speedAdd = stickySpeed;
        float crit = 0.0F;
        float hpFlat = 0.0F;
        float hpMul = 1.0F;
        float cdr = 0.0F;
        float reflect = 0.0F;
        float jumpMul = 1.0F;
        long jumpCd = 0L;
        float cdChance = 0.0F;
        long cdMs = 0L;

        if (c.contains("photon_crossbow")) {
            physical += 3.0F;
            speedAdd += 0.30F;
            s.photon = true;
        }
        if (c.contains("soul_scythe")) {
            physical += 2.0F;
            hpFlat += 20.0F;
            cdr += 0.05F;
            s.scythe = true;
        }
        if (c.contains("mech_turbine")) {
            physical += 2.0F;
            crit += 0.20F;
            s.turbine = true;
        }
        if (c.contains("super_slingshot")) {
            physical += 5.0F;
        }
        if (c.contains("spiky_shell")) {
            physical += Math.max(0.0F, armor) * 0.10F;
        }
        if (c.contains("calm_purple")) {
            physical += rt.calmStacks;
            spell += rt.calmStacks;
            s.calmPurple = true;
        }
        if (c.contains("calm_rainbow")) {
            physical += 2.0F * rt.calmStacks;
            spell += 2.0F * rt.calmStacks;
            s.calmRainbow = true;
        }
        if (c.contains("heavy_strike")) {
            speedAdd -= 0.50F;
            s.heavyStrike = true;
        }
        if (c.contains("ice_ice_ice")) {
            s.ice = true;
        }
        if (c.contains("hit_and_run")) {
            s.hitAndRun = true;
        }
        if (c.contains("ult_burst")) {
            s.ultBurst = true;
        }
        if (c.contains("spring_cat")) {
            jumpMul *= 2.0F;
            s.springCat = true;
        }
        if (c.contains("anchor_bond")) {
            hpMul *= 1.30F;
            jumpCd = 2000L;
            s.anchor = true;
        }
        if (c.contains("life_energy")) {
            hpFlat += rt.lifeKills + (rt.lifeKills >= 30 ? 30 : 0);
            s.lifeEnergy = true;
        }
        if (c.contains("reflect_blue")) {
            reflect += 0.40F;
        }
        if (c.contains("reflect_purple")) {
            reflect += 0.55F;
        }
        if (c.contains("reflect_rainbow")) {
            reflect += 0.80F;
        }
        if (c.contains("fury_blue")) {
            cdChance += 0.15F;
            cdMs = 1000L;
        }
        if (c.contains("fury_purple")) {
            cdChance += 0.30F;
            cdMs = 1000L;
        }
        if (rt.turbineUntil > now) {
            speedAdd += 0.15F * rt.turbineStacks;
        }

        s.physicalAttack = BASE_ATTACK + physical;
        s.spellAttack = BASE_ATTACK + spell;
        s.attackSpeedMul = Math.max(0.25F, 1.0F + speedAdd) * (rt.ultUntil > now ? 2.0F : 1.0F);
        s.critChance = Math.min(1.0F, crit);
        s.maxHealthFlat = hpFlat;
        s.maxHealthMul = hpMul;
        s.cooldownReduction = Math.min(0.80F, cdr);
        s.reflectRatio = Math.min(1.0F, reflect);
        s.jumpHeightMul = jumpMul;
        s.jumpCooldownMs = jumpCd;
        s.cdReduceOnHurtChance = cdChance;
        s.cdReduceOnHurtMs = cdMs;
        return s;
    }

    public static Stats statsOf(Object living, long now) {
        if (living == null || !MobaMode.activeFor(living)) {
            return new Stats();
        }
        String uuid = CardRefs.uuidOf(living);
        String character = activeCharacter(uuid);
        return stats(uuid, character, CardRefs.armorOf(living), now);
    }

    /** Extra max health (flat + percentage) contributed by cards for this player. */
    public static float maxHealthBonus(Object living, float baseMax, long now) {
        Stats s = statsOf(living, now);
        return s.maxHealthFlat + baseMax * (s.maxHealthMul - 1.0F);
    }

    /** Called from LivingEntity.heal so 冰冰冰 can cut healing received by 40%. */
    public static float scaleHealing(Object target, float amount, long now) {
        String uuid = CardRefs.uuidOf(target);
        if (uuid == null || !MobaMode.activeFor(target)) {
            return amount;
        }
        Long until = ICE_HEAL.get(uuid);
        if (until == null) {
            return amount;
        }
        if (until <= now) {
            ICE_HEAL.remove(uuid);
            return amount;
        }
        return amount * 0.60F;
    }

    // ------------------------------------------------------------- sticky bomb hooks

    /** Called by the bomber's sticky bomb when it attaches (+1) or leaves (-1) its thrower. */
    public static void onStickyChanged(Object player, int delta) {
        String uuid = CardRefs.uuidOf(player);
        if (uuid == null || delta == 0) {
            return;
        }
        STICKY.compute(uuid, (k, v) -> {
            int n = (v == null ? 0 : v) + delta;
            return n <= 0 ? null : n;
        });
    }

    private static int stickyCount(String uuid) {
        Integer n = uuid == null ? null : STICKY.get(uuid);
        return n == null ? 0 : n;
    }

    /**
     * Skill damage formula: {@code flat + ratio * physical attack} using the player's current
     * total physical attack (base 10 + card bonuses, + temp effects). Also tags the next hit as a
     * 普攻 or skill for the 普攻-only card effects.
     */
    public static float skillDamage(Object player, float flat, float ratio, boolean basic) {
        if (player == null || !MobaMode.activeFor(player)) {
            BASIC_HIT.remove();
            return Math.max(0.0F, flat);
        }
        String uuid = CardRefs.uuidOf(player);
        if (uuid == null) {
            BASIC_HIT.remove();
            return Math.max(0.0F, flat);
        }
        String character = activeCharacter(uuid);
        Stats s = stats(uuid, character, CardRefs.armorOf(player), System.currentTimeMillis());
        BASIC_HIT.set(basic ? Boolean.TRUE : Boolean.FALSE);
        return Math.max(0.0F, flat + ratio * s.physicalAttack);
    }

    /**
     * Spell variant of {@link #skillDamage}: {@code flat + ratio * spell attack} (法术攻击), used
     * by 蛋小蓝's skills. Also tags the hit as skill / basic for the 普攻 card effects.
     */
    public static float skillSpellDamage(Object player, float flat, float ratio, boolean basic) {
        if (player == null || !MobaMode.activeFor(player)) {
            BASIC_HIT.remove();
            return Math.max(0.0F, flat);
        }
        String uuid = CardRefs.uuidOf(player);
        if (uuid == null) {
            BASIC_HIT.remove();
            return Math.max(0.0F, flat);
        }
        String character = activeCharacter(uuid);
        Stats s = stats(uuid, character, CardRefs.armorOf(player), System.currentTimeMillis());
        BASIC_HIT.set(basic ? Boolean.TRUE : Boolean.FALSE);
        return Math.max(0.0F, flat + ratio * s.spellAttack);
    }

    /** Spell variant of {@link #skillDamageIfCard}: returns -1 for non-蛋仔 players. */
    public static float skillSpellDamageIfCard(Object player, float flat, float ratio, boolean basic) {
        if (player == null) {
            return -1.0F;
        }
        String uuid = CardRefs.uuidOf(player);
        if (uuid == null || activeCharacter(uuid) == null || !MobaMode.activeFor(player)) {
            return -1.0F;
        }
        return skillSpellDamage(player, flat, ratio, basic);
    }

    /** Same as {@link #skillDamage} but returns -1 for non-蛋仔 players (bomber legacy fallback). */
    public static float skillDamageIfCard(Object player, float flat, float ratio, boolean basic) {
        if (player == null) {
            return -1.0F;
        }
        String uuid = CardRefs.uuidOf(player);
        if (uuid == null || activeCharacter(uuid) == null || !MobaMode.activeFor(player)) {
            return -1.0F;
        }
        return skillDamage(player, flat, ratio, basic);
    }

    /** 普攻 percentage: 爆破师 110%, 魔鬼蛋 / 蛋小黑 100%. */
    public static float normalAttackRatio(Object player) {
        String uuid = CardRefs.uuidOf(player);
        String character = uuid == null ? null : activeCharacter(uuid);
        return CHAR_SU.equals(character) ? 1.10F : 1.00F;
    }

    /** Tells the bomber's sticky bombs that their owner just damaged a creature. */
    public static void onOwnerDealtDamage(Object attacker, Object victim) {
        if (attacker == null || victim == null) {
            return;
        }
        try {
            if (!stickyLookupTried) {
                stickyLookupTried = true;
                Class<?> c = Class.forName("com.su.bomber.StickyBombManager");
                mStickyOnHit = c.getMethod("onOwnerHit", Object.class, Object.class);
            }
            if (mStickyOnHit != null) {
                mStickyOnHit.invoke(null, attacker, victim);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------- damage pipeline

    /** Modifies outgoing player damage; stashes context for {@link #afterDamage}. */
    public static float modifyOutgoing(Object victim, Object source, float amount, long now) {
        LAST_HIT.remove();
        Boolean basicHit = BASIC_HIT.get();
        BASIC_HIT.remove();
        if (Boolean.TRUE.equals(IN_REFLECT.get())) {
            return amount;
        }
        Object attacker = CardRefs.playerSourceOf(source);
        if (attacker == null || !MobaMode.activeFor(attacker)) {
            return amount;
        }
        String uuid = CardRefs.uuidOf(attacker);
        String character = activeCharacter(uuid);
        Runtime rt = runtime(uuid, character);
        if (rt == null || rt.cards.isEmpty()) {
            return amount;
        }
        Stats s = stats(uuid, character, CardRefs.armorOf(attacker), now);
        boolean punch = Boolean.TRUE.equals(basicHit);

        if (punch && s.heavyStrike) {
            amount *= 2.40F;
        }
        if (punch && s.photon) {
            rt.punchCount++;
            if (rt.punchCount % 4 == 0) {
                amount *= 2.0F;
            }
        }
        if (s.hitAndRun) {
            if (now >= rt.hitRunReadyAt) {
                rt.hitRunArmed = true;
            }
            if (rt.hitRunArmed) {
                amount *= 1.50F;
                rt.hitRunArmed = false;
                rt.hitRunReadyAt = now + 6000L;
            }
        }
        boolean crit = false;
        if (s.critChance > 0.0F && RANDOM.nextFloat() < s.critChance) {
            crit = true;
            amount *= 1.50F;
            if (s.turbine) {
                rt.turbineStacks = Math.min(3, rt.turbineStacks + 1);
                rt.turbineUntil = now + 7000L;
            }
        }
        HitCtx ctx = new HitCtx();
        ctx.uuid = uuid;
        ctx.character = character;
        ctx.attacker = attacker;
        ctx.victim = victim;
        ctx.stats = s;
        ctx.punch = punch;
        ctx.crit = crit;
        ctx.amount = amount;
        LAST_HIT.set(ctx);
        return amount;
    }

    /**
     * Post-hit effects: reflect / hurt stacks / cooldown proc on the victim, debuffs on hit.
     * Returns whether the hit was a 暴击 from the card pipeline (used by the damage popup).
     */
    public static boolean afterDamage(Object victim, Object source, boolean applied, float dealt, long now) {
        HitCtx ctx = LAST_HIT.get();
        LAST_HIT.remove();
        if (!applied || victim == null) {
            return false;
        }
        boolean crit = ctx != null && ctx.crit;
        String victimUuid = CardRefs.uuidOf(victim);
        boolean victimMoba = MobaMode.activeFor(victim);
        Stats vs = victimMoba ? statsOf(victim, now) : new Stats();
        Runtime vrt = victimMoba ? runtime(victimUuid, activeCharacter(victimUuid)) : null;
        if (vrt != null && !vrt.cards.isEmpty()) {
            if (vs.calmPurple) {
                vrt.calmStacks = Math.min(10, vrt.calmStacks + 1);
            }
            if (vs.calmRainbow) {
                vrt.calmStacks = Math.min(10, vrt.calmStacks + 1);
            }
            if (vs.reflectRatio > 0.0F && source != null) {
                Object attacker = CardRefs.damageAttacker(source);
                if (attacker != null && !CardRefs.isSpectator(attacker)) {
                    Object generic = CardRefs.genericDamageSource(CardRefs.worldOf(victim));
                    if (generic != null) {
                        float beforeHurt = CardRefs.healthOf(attacker);
                        IN_REFLECT.set(Boolean.TRUE);
                        try {
                            CardRefs.hurt(attacker, generic, Math.max(0.0F, dealt) * vs.reflectRatio);
                        } catch (Throwable ignored) {
                        } finally {
                            IN_REFLECT.set(Boolean.FALSE);
                        }
                        float reflected = Math.max(0.0F, beforeHurt - CardRefs.healthOf(attacker));
                        if (reflected > 0.01F) {
                            DamagePopups.record(victimUuid, attacker, reflected, false);
                        }
                    }
                }
            }
            if (vs.cdReduceOnHurtChance > 0.0F && RANDOM.nextFloat() < vs.cdReduceOnHurtChance) {
                CardRefs.reduceSkillCooldowns(victim, vs.cdReduceOnHurtMs);
            }
        }

        if (ctx == null || ctx.attacker == null || !MobaMode.activeFor(ctx.attacker)) {
            return crit;
        }
        Runtime art = runtime(ctx.uuid, ctx.character);
        if (art == null) {
            return crit;
        }
        if (ctx.stats.ice && CardRefs.isLiving(victim) && victimUuid != null) {
            ICE_SPEED.put(victimUuid, new Object[]{victim, now + 3000L});
            ICE_HEAL.put(victimUuid, now + 3000L);
            CardRefs.setAttributeModifier(victim, ICE_SPEED_ID, "eggymod_ice_slow", -0.15D, true);
        }
        if (ctx.stats.scythe && ctx.punch && now >= art.scytheReadyAt) {
            art.scytheReadyAt = now + 10000L;
            float extra = 0.50F * ctx.stats.physicalAttack;
            if (extra > 0.0F && CardRefs.isLiving(victim)) {
                Object generic = CardRefs.genericDamageSource(CardRefs.worldOf(ctx.attacker));
                if (generic != null) {
                    float beforeHurt = CardRefs.healthOf(victim);
                    IN_REFLECT.set(Boolean.TRUE);
                    try {
                        CardRefs.hurt(victim, generic, extra);
                    } catch (Throwable ignored) {
                    } finally {
                        IN_REFLECT.set(Boolean.FALSE);
                    }
                    float extraDealt = Math.max(0.0F, beforeHurt - CardRefs.healthOf(victim));
                    if (extraDealt > 0.01F) {
                        DamagePopups.record(ctx.uuid, victim, extraDealt, false);
                    }
                }
            }
            float missing = Math.max(0.0F, CardRefs.maxHealthOf(ctx.attacker) - CardRefs.healthOf(ctx.attacker));
            float heal = 0.50F * ctx.stats.physicalAttack + 0.12F * missing;
            if (heal > 0.0F) {
                CardRefs.heal(ctx.attacker, heal);
            }
        }
        if (CardRefs.isDead(victim) && CardRefs.isHostile(victim) && ctx.stats.lifeEnergy) {
            art.lifeKills = Math.min(30, art.lifeKills + 1);
            save();
        }
        return crit;
    }

    // ------------------------------------------------------------- jump / ult / tick

    /** True when the player is allowed to jump (铁锚羁绊 2 s cooldown). */
    public static boolean canJump(Object player, long now) {
        Stats s = statsOf(player, now);
        if (s.jumpCooldownMs <= 0L) {
            return true;
        }
        Runtime rt = runtime(CardRefs.uuidOf(player), activeCharacter(CardRefs.uuidOf(player)));
        return rt == null || now >= rt.jumpReadyAt;
    }

    public static void noteJump(Object player, long now) {
        if (!MobaMode.activeFor(player)) {
            return;
        }
        String uuid = CardRefs.uuidOf(player);
        Runtime rt = runtime(uuid, activeCharacter(uuid));
        if (rt != null) {
            Stats s = stats(uuid, activeCharacter(uuid), CardRefs.armorOf(player), now);
            if (s.jumpCooldownMs > 0L) {
                rt.jumpReadyAt = now + s.jumpCooldownMs;
            }
        }
    }

    /** Doubles jump height (弹簧猫: velocity × sqrt(2)). */
    public static void boostJump(Object player, long now) {
        Stats s = statsOf(player, now);
        if (s.jumpHeightMul > 1.0F) {
            double vy = CardRefs.velocityYOf(player);
            if (vy > 0.0D) {
                CardRefs.setVelocityY(player, vy * Math.sqrt(s.jumpHeightMul));
            }
        }
    }

    /** 绝招爆发: triggered by each character's 3rd skill, +100% attack speed for 5 s. */
    public static void onUlt(Object player, long now) {
        if (!MobaMode.activeFor(player)) {
            return;
        }
        String uuid = CardRefs.uuidOf(player);
        Runtime rt = runtime(uuid, activeCharacter(uuid));
        if (rt != null && rt.cards.contains("ult_burst")) {
            rt.ultUntil = now + 5000L;
        }
    }

    /** Per-tick upkeep: expire ice debuffs and refresh 智械涡轮 movement bonus. */
    public static void tick(Object player, String character, long now) {
        Iterator<Map.Entry<String, Object[]>> it = ICE_SPEED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Object[]> e = it.next();
            if ((Long) e.getValue()[1] <= now) {
                CardRefs.removeAttributeModifier((Object) e.getValue()[0], ICE_SPEED_ID);
                it.remove();
            }
        }
        Iterator<Map.Entry<String, Long>> it2 = ICE_HEAL.entrySet().iterator();
        while (it2.hasNext()) {
            if (it2.next().getValue() <= now) {
                it2.remove();
            }
        }
        String uuid = CardRefs.uuidOf(player);
        Runtime rt = runtime(uuid, character);
        if (rt != null) {
            boolean active = MobaMode.activeFor(player) && rt.turbineUntil > now && rt.turbineStacks > 0;
            CardRefs.setAttributeModifier(player, TURBINE_SPEED_ID, "eggymod_turbine_speed",
                    active ? 0.06D * rt.turbineStacks : 0.0D, active);
            if (!rt.hitRunArmed && now >= rt.hitRunReadyAt) {
                rt.hitRunArmed = true;
            }
        }
    }

    public static String describe(Object player) {
        String uuid = CardRefs.uuidOf(player);
        String character = activeCharacter(uuid);
        List<String> ids = cardsOf(uuid, character);
        if (ids.isEmpty()) {
            return "none";
        }
        StringBuilder sb = new StringBuilder();
        for (String id : ids) {
            CardDefs.Card card = CardDefs.byId(id);
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(card == null ? id : card.name);
        }
        return characterName(character) + ": " + sb;
    }

    public static void clear() {
        RUNTIME.clear();
        ICE_SPEED.clear();
        ICE_HEAL.clear();
        ACTIVE.clear();
        STICKY.clear();
        LAST_HIT.remove();
        BASIC_HIT.remove();
    }

    // ------------------------------------------------------------- persistence

    private static String configPath() {
        return new File(CardRefs.configDir(), "cards.properties").getPath();
    }

    public static void load() {
        File file = new File(configPath());
        if (!file.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            p.load(in);
        } catch (Throwable t) {
            return;
        }
        for (String key : p.stringPropertyNames()) {
            String value = p.getProperty(key, "").trim();
            if (key.endsWith(".kills")) {
                String base = key.substring(0, key.length() - ".kills".length());
                int dot = base.lastIndexOf('.');
                if (dot < 0) {
                    continue;
                }
                String uuid = base.substring(0, dot);
                String character = base.substring(dot + 1);
                try {
                    runtime(uuid, character).lifeKills = Math.max(0, Math.min(30, Integer.parseInt(value)));
                } catch (Throwable ignored) {
                }
                continue;
            }
            int dot = key.lastIndexOf('.');
            if (dot < 0) {
                continue;
            }
            String uuid = key.substring(0, dot);
            String character = key.substring(dot + 1);
            Runtime rt = runtime(uuid, character);
            for (String id : value.split(",")) {
                id = id.trim();
                if (!id.isEmpty() && CardDefs.byId(id) != null) {
                    rt.cards.add(id);
                }
            }
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (Map.Entry<String, Runtime> e : RUNTIME.entrySet()) {
            Runtime rt = e.getValue();
            String key = e.getKey().replace('|', '.');
            if (!rt.cards.isEmpty()) {
                p.setProperty(key, String.join(",", rt.cards));
            }
            if (rt.lifeKills > 0) {
                p.setProperty(key + ".kills", Integer.toString(rt.lifeKills));
            }
        }
        File file = new File(configPath());
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        try (FileOutputStream out = new FileOutputStream(file, false)) {
            p.store(out, "EggyMod card choices (per character)");
        } catch (Throwable t) {
            CardRefs.log("card save failed: " + t);
        }
    }
}
