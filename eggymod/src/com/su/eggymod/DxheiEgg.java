package com.su.eggymod;

import java.lang.reflect.Field;
import java.util.function.Consumer;

/**
 * 蛋小黑 (Devil Black) mode - everything the client side owns while the MmdSkin player model
 * folder is {@code dxhei}.
 *
 * <p>Controls match 魔鬼蛋 (left tap / left hold 0.5 s, right tap / right hold 0.5 s):</p>
 * <ul>
 *   <li><b>咸鱼棒</b>（普攻）- left tap: 100% physical attack + small shove in a short front arc, voice 36% +
 *       swing effect.</li>
 *   <li><b>技能1 投掷咸鱼</b> - right tap, 3 s cooldown: throws a spinning salted fish that deals
 *       10 + 100% physical attack to the first creature it touches.</li>
 *   <li><b>技能2 隐身</b> - right hold 0.5 s: 10 s invisibility (mobs cannot see or target the
 *       player, the model vanishes completely, +30% movement speed while invisible). A fish-rod
 *       strike while invisible is the
 *       enhanced strike (10 + 155% physical attack + knockback around the impact point, anim
 *       {@code moba_dxhei_skill2}); the skill2 voice plays on that enhanced strike, not when
 *       going invisible. Any attack ends the invisibility early. Cooldown 5 s after it ends.</li>
 *   <li><b>技能3/绝招 惊吓箱</b> - left hold 0.5 s, 6 s cooldown: throws the jack-in-the-box
 *       which deals 10 + 100% physical attack to creatures within 3 blocks and makes them stop
 *       attacking and walk away from it for 2 s.</li>
 * </ul>
 *
 * <p>Damage/effects are resolved on the integrated server by {@link DxheiCombat}.</p>
 */
public final class DxheiEgg {

    public static final String MODEL_FOLDER = "dxhei";

    static final String CLIP_IDLE = "moba_dxhei_idle";
    static final String CLIP_WALK = "moba_dxhei_walk";
    static final String CLIP_JUMP = "moba_dxhei_jump1_2";
    static final String CLIP_ATTACK = "moba_dxhei_attack1";
    static final String CLIP_THROW = "moba_dxhei_skill1";
    static final String CLIP_ENHANCE = "moba_dxhei_skill2";
    static final String CLIP_BOX = "moba_ssdxhei_skill3";

    static final long ATTACK_MS = 1000L;
    static final long THROW_MS = 1000L;
    static final long ENHANCE_MS = 1167L;
    static final long BOX_MS = 733L;

    static final long HOLD_MS = 500L;
    static final long STRIKE_HIT_MS = 300L;
    static final long ENHANCE_HIT_MS = 350L;
    static final long THROW_RELEASE_MS = 250L;
    static final long BOX_RELEASE_MS = 200L;

    /** 普攻咸鱼棒: 100% physical attack. */
    static final float STRIKE_RATIO = 1.00F;
    /** 技能2 隐身强化咸鱼棒: 10 + 155% physical attack. */
    static final float ENHANCE_FLAT = 10.0F;
    static final float ENHANCE_RATIO = 1.55F;
    /** 技能1 投掷咸鱼: 10 + 100% physical attack. */
    static final float FISH_FLAT = 10.0F;
    static final float FISH_RATIO = 1.00F;
    /** 技能3/绝招 惊吓箱: 10 + 100% physical attack. */
    static final float BOX_FLAT = 10.0F;
    static final float BOX_RATIO = 1.00F;

    static final long THROW_COOLDOWN_MS = 3000L;
    static final long BOX_COOLDOWN_MS = 6000L;
    static final long INVIS_DURATION_MS = 10000L;
    static final long INVIS_COOLDOWN_MS = 5000L;

    static final int PHASE_NONE = 0;
    static final int PHASE_STRIKE = 1;
    static final int PHASE_THROW = 2;
    static final int PHASE_BOX = 3;
    static final int PHASE_ENHANCE = 4;

    private static volatile boolean active;
    private static boolean wasActive;
    private static volatile String playerUuid = "";

    private static volatile int phase = PHASE_NONE;
    private static volatile long phaseStartAt;
    private static volatile long phaseEndAt;

    private static long throwReadyAt;
    private static long boxReadyAt;
    /** HUD: actual cooldown length applied on the last cast (after card cooldown reduction). */
    private static long throwCdMs = THROW_COOLDOWN_MS;
    private static long boxCdMs = BOX_COOLDOWN_MS;
    private static long invisCdMs = INVIS_COOLDOWN_MS;
    private static volatile boolean invisible;
    private static volatile long invisEndAt;
    private static volatile long invisReadyAt;

    private static boolean tracked;
    private static float lastHealth = Float.NaN;
    private static boolean wasOnGround;
    private static long lastHurtAt;

    private static boolean attackDown;
    private static boolean useDown;
    private static long attackPressAt;
    private static long usePressAt;
    private static boolean attackHeldLong;
    private static boolean useHeldLong;

    private static boolean hooksInstalled;
    private static boolean errorLogged;

    private DxheiEgg() {
    }

    // ------------------------------------------------------------- accessors

    public static boolean active() {
        return active;
    }

    /** True while the local dxhei player is in the 10 s invisibility window. */
    public static boolean invisible() {
        return active && invisible;
    }

    static String uuid() {
        return playerUuid;
    }

    /** Clip the animation controller should show as a one-shot, or null. */
    static String oneShotClip() {
        switch (phase) {
            case PHASE_STRIKE:
                return CLIP_ATTACK;
            case PHASE_THROW:
                return CLIP_THROW;
            case PHASE_ENHANCE:
                return CLIP_ENHANCE;
            case PHASE_BOX:
                return CLIP_BOX;
            default:
                return null;
        }
    }

    /** True while a one-shot skill runs: movement input is swallowed. */
    public static boolean locked() {
        int p = phase;
        return p == PHASE_THROW || p == PHASE_BOX || p == PHASE_ENHANCE;
    }

    public static boolean blocksKey(Object keyBinding) {
        return active && GameRefs.isDevilBlockedKey(keyBinding);
    }

    public static boolean isLocalPlayer(Object entity) {
        if (entity == null || playerUuid.isEmpty()) {
            return false;
        }
        try {
            return playerUuid.equals(GameRefs.uuidOf(entity));
        } catch (Throwable t) {
            return false;
        }
    }

    public static float scaleIncomingDamage(Object entity, float amount) {
        return amount;
    }

    // ------------------------------------------------------------- lifecycle

    static void reset() {
        if (wasActive) {
            DxheiSounds.halt();
        }
        active = false;
        wasActive = false;
        tracked = false;
        phase = PHASE_NONE;
        invisible = false;
        invisEndAt = 0L;
        invisReadyAt = 0L;
        attackDown = false;
        useDown = false;
        attackHeldLong = false;
        useHeldLong = false;
        playerUuid = "";
        AnimSpeed.clear();
        DxheiCombat.clear();
    }

    private static void installHooks() {
        if (hooksInstalled) {
            return;
        }
        try {
            Class<?> hooks = Class.forName("com.su.bomber.DxheiHooks");
            Field f = hooks.getField("sound");
            if (f.get(null) == null) {
                f.set(null, (Consumer<String>) PropSounds::play);
            }
            hooksInstalled = true;
        } catch (Throwable ignored) {
        }
    }

    private static void enter(Object player) {
        installHooks();
        try {
            playerUuid = GameRefs.uuidOf(player);
        } catch (Throwable t) {
            playerUuid = "";
        }
        tracked = false;
        lastHealth = Float.NaN;
        wasOnGround = false;
        lastHurtAt = 0L;
        phase = PHASE_NONE;
        throwReadyAt = 0L;
        boxReadyAt = 0L;
        throwCdMs = THROW_COOLDOWN_MS;
        boxCdMs = BOX_COOLDOWN_MS;
        invisCdMs = INVIS_COOLDOWN_MS;
        invisible = false;
        invisEndAt = 0L;
        invisReadyAt = 0L;
        attackDown = false;
        useDown = false;
        attackHeldLong = false;
        useHeldLong = false;
        DxheiSounds.load();
        try {
            com.su.suvoice.Sounds.halt();
        } catch (Throwable ignored) {
        }
        EggyMod.log("dxhei mode ON (model " + MODEL_FOLDER + "): voices " + DxheiSounds.describe());
    }

    private static void leave() {
        DxheiSounds.halt();
        phase = PHASE_NONE;
        invisible = false;
        attackDown = false;
        useDown = false;
        attackHeldLong = false;
        useHeldLong = false;
        tracked = false;
        DxheiCombat.clear();
        EggyMod.log("dxhei mode OFF");
    }

    // ------------------------------------------------------------- client tick

    public static boolean tick(Object client, Object player) {
        boolean dxhei = AnimHold.isDxheiPlayer(player);
        if (!dxhei) {
            if (wasActive) {
                leave();
            }
            active = false;
            wasActive = false;
            return false;
        }
        try {
            if (!wasActive) {
                enter(player);
            }
            active = true;
            wasActive = true;
            long now = System.currentTimeMillis();

            try {
                GameRefs.setSprinting(player, false);
                GameRefs.setSneaking(player, false);
            } catch (Throwable ignored) {
            }

            if (phase != PHASE_NONE && now >= phaseEndAt) {
                phase = PHASE_NONE;
            }
            try {
                float speed = (phase == PHASE_STRIKE || phase == PHASE_ENHANCE)
                        ? CardState.statsOf(player, now).attackSpeedMul : 1.0F;
                AnimSpeed.set(MODEL_FOLDER, speed);
            } catch (Throwable t) {
                AnimSpeed.clear();
            }
            tickInvis(player, now);
            tickVoices(player, now);
            tickMovement(player, now);

            boolean blocked = GameRefs.hasScreenBindings()
                    && (GameRefs.hasScreenOpen(client) || !GameRefs.isCursorLocked(client));
            if (blocked) {
                attackDown = false;
                useDown = false;
                attackHeldLong = false;
                useHeldLong = false;
                return true;
            }

            // right button: tap = 技能1 投掷咸鱼, hold 0.5 s = 技能2 隐身
            boolean use = GameRefs.isUseKeyHeld(client);
            if (use && !useDown) {
                usePressAt = now;
                useHeldLong = false;
            } else if (use && useDown) {
                if (!useHeldLong && now - usePressAt >= HOLD_MS) {
                    useHeldLong = true;
                    if (phase == PHASE_NONE && !invisible && now >= invisReadyAt) {
                        startInvis(player, now);
                    }
                }
            } else if (!use && useDown) {
                if (!useHeldLong && now - usePressAt < HOLD_MS && phase == PHASE_NONE
                        && now >= throwReadyAt) {
                    startThrowFish(player, now);
                }
                useHeldLong = false;
            }
            useDown = use;

            // left button: tap = 咸鱼棒 (强化 while invisible), hold 0.5 s = 技能3 惊吓箱
            boolean attack = GameRefs.isAttackPressed(client);
            if (attack && !attackDown) {
                attackPressAt = now;
                attackHeldLong = false;
            } else if (attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt >= HOLD_MS) {
                    attackHeldLong = true;
                    if (phase == PHASE_NONE && now >= boxReadyAt) {
                        startBox(player, now);
                    }
                }
            } else if (!attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt < HOLD_MS && phase == PHASE_NONE) {
                    startStrike(player, now);
                }
                attackHeldLong = false;
            }
            attackDown = attack;
            return true;
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                EggyMod.log("dxhei tick failed: " + t + " (still in dxhei mode)");
            }
            active = true;
            return true;
        }
    }

    private static void tickInvis(Object player, long now) {
        if (invisible && now >= invisEndAt) {
            endInvis(player, now);
        }
    }

    private static void tickVoices(Object player, long now) {
        float health;
        boolean onGround;
        double velocityY;
        boolean flying;
        try {
            health = GameRefs.getHealth(player);
            onGround = GameRefs.isOnGround(player);
            velocityY = GameRefs.velocityY(player);
            flying = GameRefs.isFlying(player);
        } catch (Throwable t) {
            return;
        }
        if (!tracked) {
            tracked = true;
            lastHealth = health;
            wasOnGround = onGround;
            return;
        }
        if (health < lastHealth - 0.01F) {
            lastHurtAt = now;
            DxheiSounds.playHurt();
            EggyMod.debug("dxhei voice: hurt");
        }
        lastHealth = health;
        if (wasOnGround && !onGround && !flying && velocityY > 0.08 && now - lastHurtAt > 300L) {
            DxheiSounds.playJump();
            EggyMod.debug("dxhei voice: jump");
        }
        wasOnGround = onGround;
    }

    private static void tickMovement(Object player, long now) {
        try {
            if (phase == PHASE_THROW || phase == PHASE_BOX || phase == PHASE_ENHANCE) {
                GameRefs.setVelocity(player, 0.0, GameRefs.velocityY(player), 0.0);
            }
        } catch (Throwable ignored) {
        }
    }

    static double forwardX(Object player) {
        try {
            return -Math.sin(Math.toRadians(GameRefs.getYaw(player)));
        } catch (Throwable t) {
            return 0.0;
        }
    }

    static double forwardZ(Object player) {
        try {
            return Math.cos(Math.toRadians(GameRefs.getYaw(player)));
        } catch (Throwable t) {
            return 1.0;
        }
    }

    // ------------------------------------------------------------- actions

    private static void startStrike(Object player, long now) {
        boolean enhanced = invisible;
        if (enhanced) {
            endInvis(player, now);
        }
        phase = enhanced ? PHASE_ENHANCE : PHASE_STRIKE;
        phaseStartAt = now;
        phaseEndAt = now + (enhanced ? ENHANCE_MS : ATTACK_MS);
        if (enhanced) {
            DxheiSounds.playEnhance();
            DxheiCombat.request(DxheiCombat.REQ_ENHANCE, 0, player, now);
            EggyMod.debug("dxhei enhanced strike");
        } else {
            DxheiSounds.playAttack();
            DxheiCombat.request(DxheiCombat.REQ_STRIKE, 0, player, now);
            EggyMod.debug("dxhei strike");
        }
    }

    private static void startThrowFish(Object player, long now) {
        if (invisible) {
            endInvis(player, now);
        }
        phase = PHASE_THROW;
        phaseStartAt = now;
        phaseEndAt = now + THROW_MS;
        throwReadyAt = now + (long) (THROW_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        throwCdMs = Math.max(1L, throwReadyAt - now);
        DxheiSounds.playThrowFish();
        DxheiCombat.request(DxheiCombat.REQ_THROW, 0, player, now);
        EggyMod.debug("dxhei throw fish");
    }

    private static void startBox(Object player, long now) {
        if (invisible) {
            endInvis(player, now);
        }
        phase = PHASE_BOX;
        phaseStartAt = now;
        phaseEndAt = now + BOX_MS;
        boxReadyAt = now + (long) (BOX_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        boxCdMs = Math.max(1L, boxReadyAt - now);
        CardState.onUlt(player, now);
        DxheiSounds.playBoxThrow();
        DxheiCombat.request(DxheiCombat.REQ_BOX, 0, player, now);
        EggyMod.debug("dxhei box");
    }

    private static void startInvis(Object player, long now) {
        invisible = true;
        invisEndAt = now + INVIS_DURATION_MS;
        DxheiSounds.playInvis();
        DxheiCombat.request(DxheiCombat.REQ_INVIS_START, 0, player, now);
        EggyMod.debug("dxhei invis start");
    }

    private static void endInvis(Object player, long now) {
        if (!invisible) {
            return;
        }
        invisible = false;
        invisReadyAt = now + (long) (INVIS_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        invisCdMs = Math.max(1L, invisReadyAt - now);
        DxheiCombat.requestEndInvis();
        EggyMod.debug("dxhei invis end");
    }

    /**
     * HUD skill indicator: {remainingMs, totalMs, active?1:0} of skill {@code index} (1..3).
     * Skill 2 counts down the 10 s invisibility window while it is active, then its cooldown.
     */
    public static long[] skillCooldown(int index, long now) {
        if (index == 1) {
            return new long[]{Math.max(0L, throwReadyAt - now), Math.max(1L, throwCdMs),
                    phase == PHASE_THROW ? 1L : 0L};
        }
        if (index == 2) {
            if (invisible) {
                return new long[]{Math.max(0L, invisEndAt - now), INVIS_DURATION_MS, 1L};
            }
            return new long[]{Math.max(0L, invisReadyAt - now), Math.max(1L, invisCdMs), 0L};
        }
        if (index == 3) {
            return new long[]{Math.max(0L, boxReadyAt - now), Math.max(1L, boxCdMs),
                    phase == PHASE_BOX ? 1L : 0L};
        }
        return new long[]{0L, 0L, 0L};
    }

    /** 怒火中烧: reduce every skill cooldown by {@code ms}. */
    public static void reduceCooldowns(long ms) {
        throwReadyAt = Math.max(0L, throwReadyAt - ms);
        boxReadyAt = Math.max(0L, boxReadyAt - ms);
        invisReadyAt = Math.max(0L, invisReadyAt - ms);
    }

    static boolean isTargetable(Object player, Object entity) {
        if (entity == null || entity == player) {
            return false;
        }
        try {
            return GameRefs.isLiving(entity)
                    && GameRefs.isAliveEntity(entity)
                    && !GameRefs.isRemoved(entity)
                    && !GameRefs.isDeadLiving(entity)
                    && !GameRefs.isSpectator(entity);
        } catch (Throwable t) {
            return false;
        }
    }
}
