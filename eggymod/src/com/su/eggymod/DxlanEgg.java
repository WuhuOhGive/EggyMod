package com.su.eggymod;

import java.lang.reflect.Field;
import java.util.function.Consumer;

/**
 * 蛋小蓝 (Devil Blue) mode - everything the client side owns while the MmdSkin player model
 * folder is {@code dxlan}. The character floats (idle / walk clips, never sprints or sneaks,
 * hovers on the water surface) and projects the 智能平板:
 *
 * <ul>
 *   <li><b>普攻 智能平板</b> - left tap toggles the automatic lock-on: every 1 s (shorter with
 *       attack speed) a 数码魔方 flies at the nearest creature for 100% physical attack. The
 *       stream stops when no target is left in range, or when a skill is cast.</li>
 *   <li><b>技能1 引力炸弹</b> - right tap: throws a gravity bomb that drifts forward slowly and
 *       bursts after 1.2 s, pulling every creature in 5 blocks toward its core and dealing
 *       28 + 50% spell attack; a second right tap detonates a live bomb early. Cooldown 7 s.</li>
 *   <li><b>技能2 高能激光</b> - right hold 0.5 s: fires a laser forward (20 blocks) that hits the
 *       first creature on the line for 25 + 160% spell attack and also detonates a live gravity
 *       bomb. Cooldown 7 s.</li>
 *   <li><b>技能3 头脑风暴</b> - left hold 0.5 s: hurls a hex storm that skids along the ground up
 *       to ~6 blocks, or unfolds as soon as it touches a block or creature; for 5 s the unfolded
 *       zone damages every creature inside 5 blocks for 45 + 50% spell attack every 0.5 s.
 *       Cooldown 15 s.</li>
 * </ul>
 *
 * <p>Damage/entities are resolved on the integrated server by {@link DxlanCombat} and the bomber
 * prop entities.</p>
 */
public final class DxlanEgg {

    public static final String MODEL_FOLDER = "dxlan";

    static final String CLIP_IDLE = "moba_dxlan_idle";
    static final String CLIP_WALK = "moba_dxlan_walk";
    static final String CLIP_JUMP = "moba_dxlan_jump1_2";
    static final String CLIP_ATTACK = "moba_dxlan_attack1";
    static final String CLIP_SKILL1 = "moba_dxlan_skill1";
    static final String CLIP_SKILL2 = "moba_dxlan_skill2";
    static final String CLIP_SKILL3 = "moba_dxlan_skill3";

    static final long ATTACK_MS = 967L;
    static final long SKILL1_MS = 967L;
    static final long SKILL2_MS = 1133L;
    static final long SKILL3_MS = 1200L;

    static final long HOLD_MS = 500L;
    /** Base interval between two 数码魔方 shots; divided by attack speed. */
    static final long FIRE_PERIOD_MS = 1000L;
    static final long MIN_FIRE_PERIOD_MS = 150L;
    /** The auto stream gives up when the server could not spawn a cube for this long. */
    static final long TARGET_LOST_MS = 1600L;

    static final long BOMB_COOLDOWN_MS = 7000L;
    static final long LASER_COOLDOWN_MS = 7000L;
    static final long STORM_COOLDOWN_MS = 15000L;

    /** 普攻 智能平板: 100% physical attack. */
    static final float CUBE_RATIO = 1.00F;
    /** 技能1 引力炸弹: 28 + 50% spell attack. */
    static final float BOMB_FLAT = 28.0F;
    static final float BOMB_RATIO = 0.50F;
    /** 技能2 高能激光: 25 + 160% spell attack. */
    static final float LASER_FLAT = 25.0F;
    static final float LASER_RATIO = 1.60F;
    /** 技能3 头脑风暴: 45 + 50% spell attack per 0.5 s. */
    static final float STORM_FLAT = 45.0F;
    static final float STORM_RATIO = 0.50F;

    static final int PHASE_NONE = 0;
    static final int PHASE_ATTACK = 1;
    static final int PHASE_SKILL1 = 2;
    static final int PHASE_SKILL2 = 3;
    static final int PHASE_SKILL3 = 4;

    private static volatile boolean active;
    private static boolean wasActive;
    private static volatile String playerUuid = "";

    private static volatile int phase = PHASE_NONE;
    private static volatile long phaseStartAt;
    private static volatile long phaseEndAt;
    private static volatile long animSeq;

    private static boolean autoFire;
    private static long fireStartedAt;
    private static long nextFireAt;
    private static long bombReadyAt;
    private static long laserReadyAt;
    private static long stormReadyAt;
    /** HUD: actual cooldown length applied on the last cast (after card cooldown reduction). */
    private static long bombCdMs = BOMB_COOLDOWN_MS;
    private static long laserCdMs = LASER_COOLDOWN_MS;
    private static long stormCdMs = STORM_COOLDOWN_MS;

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

    private DxlanEgg() {
    }

    // ------------------------------------------------------------- accessors

    public static boolean active() {
        return active;
    }

    static String uuid() {
        return playerUuid;
    }

    /** Clip the animation controller should show as a one-shot, or null. */
    static String oneShotClip() {
        switch (phase) {
            case PHASE_ATTACK:
                return CLIP_ATTACK;
            case PHASE_SKILL1:
                return CLIP_SKILL1;
            case PHASE_SKILL2:
                return CLIP_SKILL2;
            case PHASE_SKILL3:
                return CLIP_SKILL3;
            default:
                return null;
        }
    }

    /** Bumped every time a one-shot starts so the controller restarts the same clip. */
    static long animSeq() {
        return animSeq;
    }

    /** True while a skill runs: movement input is swallowed (casters stay planted). */
    public static boolean locked() {
        int p = phase;
        return p == PHASE_SKILL1 || p == PHASE_SKILL2 || p == PHASE_SKILL3;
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
            DxlanSounds.halt();
        }
        active = false;
        wasActive = false;
        tracked = false;
        phase = PHASE_NONE;
        autoFire = false;
        bombReadyAt = 0L;
        laserReadyAt = 0L;
        stormReadyAt = 0L;
        attackDown = false;
        useDown = false;
        attackHeldLong = false;
        useHeldLong = false;
        playerUuid = "";
        AnimSpeed.clear();
        DxlanCombat.clear();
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
        autoFire = false;
        bombReadyAt = 0L;
        laserReadyAt = 0L;
        stormReadyAt = 0L;
        bombCdMs = BOMB_COOLDOWN_MS;
        laserCdMs = LASER_COOLDOWN_MS;
        stormCdMs = STORM_COOLDOWN_MS;
        attackDown = false;
        useDown = false;
        attackHeldLong = false;
        useHeldLong = false;
        DxlanSounds.load();
        try {
            com.su.suvoice.Sounds.halt();
        } catch (Throwable ignored) {
        }
        EggyMod.log("dxlan mode ON (model " + MODEL_FOLDER + "): voices " + DxlanSounds.describe());
    }

    private static void leave() {
        DxlanSounds.halt();
        phase = PHASE_NONE;
        autoFire = false;
        attackDown = false;
        useDown = false;
        attackHeldLong = false;
        useHeldLong = false;
        tracked = false;
        DxlanCombat.clear();
        EggyMod.log("dxlan mode OFF");
    }

    // ------------------------------------------------------------- client tick

    public static boolean tick(Object client, Object player) {
        boolean dxlan = AnimHold.isDxlanPlayer(player);
        if (!dxlan) {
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

            tickFloat(player);
            try {
                float speed = phase == PHASE_ATTACK ? CardState.statsOf(player, now).attackSpeedMul : 1.0F;
                AnimSpeed.set(MODEL_FOLDER, speed);
            } catch (Throwable t) {
                AnimSpeed.clear();
            }

            if (phase != PHASE_NONE && now >= phaseEndAt && !(phase == PHASE_ATTACK && autoFire)) {
                phase = PHASE_NONE;
            }
            tickVoices(player, now);

            boolean blocked = GameRefs.hasScreenBindings()
                    && (GameRefs.hasScreenOpen(client) || !GameRefs.isCursorLocked(client));
            if (blocked) {
                attackDown = false;
                useDown = false;
                attackHeldLong = false;
                useHeldLong = false;
                return true;
            }

            // right button: tap = 引力炸弹 (detonate a live one first), hold 0.5 s = 高能激光
            boolean use = GameRefs.isUseKeyHeld(client);
            if (use && !useDown) {
                usePressAt = now;
                useHeldLong = false;
            } else if (use && useDown) {
                if (!useHeldLong && now - usePressAt >= HOLD_MS) {
                    useHeldLong = true;
                    if (now >= laserReadyAt) {
                        startLaser(player, now);
                    }
                }
            } else if (!use && useDown) {
                if (!useHeldLong && now - usePressAt < HOLD_MS) {
                    if (DxlanCombat.gravityExists(player)) {
                        DxlanCombat.request(DxlanCombat.REQ_DETONATE, 0, player, now);
                    } else if (now >= bombReadyAt) {
                        startGravity(player, now);
                    }
                }
                useHeldLong = false;
            }
            useDown = use;

            // left button: tap = toggle 智能平板 auto fire, hold 0.5 s = 头脑风暴
            boolean attack = GameRefs.isAttackPressed(client);
            if (attack && !attackDown) {
                attackPressAt = now;
                attackHeldLong = false;
            } else if (attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt >= HOLD_MS) {
                    attackHeldLong = true;
                    if (now >= stormReadyAt) {
                        startStorm(player, now);
                    }
                }
            } else if (!attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt < HOLD_MS) {
                    autoFire = !autoFire;
                    fireStartedAt = now;
                    nextFireAt = now;
                    EggyMod.debug("dxlan auto fire " + (autoFire ? "ON" : "OFF"));
                }
                attackHeldLong = false;
            }
            attackDown = attack;

            if (autoFire) {
                tickAutoFire(player, now);
            }
            return true;
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                EggyMod.log("dxlan tick failed: " + t + " (still in dxlan mode)");
            }
            active = true;
            return true;
        }
    }

    /** 漂浮: never sprints or sneaks; hovers on the water surface instead of sinking. */
    private static void tickFloat(Object player) {
        try {
            GameRefs.setSprinting(player, false);
            GameRefs.setSneaking(player, false);
            if (GameRefs.isTouchingWater(player)) {
                double vx = GameRefs.velocityX(player);
                double vz = GameRefs.velocityZ(player);
                double vy = GameRefs.velocityY(player);
                if (GameRefs.isSubmergedInWater(player)) {
                    double lift = Math.min(0.18D, Math.max(vy, 0.0D) + 0.06D);
                    GameRefs.setVelocity(player, vx, lift, vz);
                } else if (vy < 0.0D) {
                    GameRefs.setVelocity(player, vx, 0.0D, vz);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tickAutoFire(Object player, long now) {
        if (now - DxlanCombat.lastCubeAt() > TARGET_LOST_MS && now - fireStartedAt > TARGET_LOST_MS) {
            autoFire = false;
            EggyMod.debug("dxlan auto fire OFF (no target)");
            return;
        }
        if (now < nextFireAt) {
            return;
        }
        float speed = 1.0F;
        try {
            speed = CardState.statsOf(player, now).attackSpeedMul;
        } catch (Throwable ignored) {
        }
        long period = (long) (FIRE_PERIOD_MS / Math.max(0.25F, speed));
        nextFireAt = now + Math.max(MIN_FIRE_PERIOD_MS, period);
        phase = PHASE_ATTACK;
        phaseStartAt = now;
        phaseEndAt = now + ATTACK_MS;
        animSeq++;
        DxlanCombat.request(DxlanCombat.REQ_CUBE, 0, player, now);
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
            DxlanSounds.playHurt();
            EggyMod.debug("dxlan voice: hurt");
        }
        lastHealth = health;
        if (wasOnGround && !onGround && !flying && velocityY > 0.08 && now - lastHurtAt > 300L) {
            DxlanSounds.playJump();
            EggyMod.debug("dxlan voice: jump");
        }
        wasOnGround = onGround;
    }

    // ------------------------------------------------------------- actions

    private static void startGravity(Object player, long now) {
        autoFire = false;
        phase = PHASE_SKILL1;
        phaseStartAt = now;
        phaseEndAt = now + SKILL1_MS;
        animSeq++;
        bombReadyAt = now + (long) (BOMB_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        bombCdMs = Math.max(1L, bombReadyAt - now);
        DxlanSounds.playSkill1Appear();
        DxlanCombat.request(DxlanCombat.REQ_GRAVITY, 0, player, now);
        EggyMod.debug("dxlan gravity bomb");
    }

    private static void startLaser(Object player, long now) {
        autoFire = false;
        phase = PHASE_SKILL2;
        phaseStartAt = now;
        phaseEndAt = now + SKILL2_MS;
        animSeq++;
        laserReadyAt = now + (long) (LASER_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        laserCdMs = Math.max(1L, laserReadyAt - now);
        DxlanCombat.request(DxlanCombat.REQ_LASER, 0, player, now);
        EggyMod.debug("dxlan laser");
    }

    private static void startStorm(Object player, long now) {
        autoFire = false;
        phase = PHASE_SKILL3;
        phaseStartAt = now;
        phaseEndAt = now + SKILL3_MS;
        animSeq++;
        stormReadyAt = now + (long) (STORM_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        stormCdMs = Math.max(1L, stormReadyAt - now);
        CardState.onUlt(player, now);
        DxlanSounds.playSkill3Throw();
        DxlanCombat.request(DxlanCombat.REQ_STORM, 0, player, now);
        EggyMod.debug("dxlan storm");
    }

    /** HUD skill indicator: {remainingMs, totalMs, active?1:0} of skill {@code index} (1..3). */
    public static long[] skillCooldown(int index, long now) {
        long readyAt;
        long total;
        boolean busy;
        if (index == 1) {
            readyAt = bombReadyAt;
            total = bombCdMs;
            busy = phase == PHASE_SKILL1;
        } else if (index == 2) {
            readyAt = laserReadyAt;
            total = laserCdMs;
            busy = phase == PHASE_SKILL2;
        } else if (index == 3) {
            readyAt = stormReadyAt;
            total = stormCdMs;
            busy = phase == PHASE_SKILL3;
        } else {
            return new long[]{0L, 0L, 0L};
        }
        return new long[]{Math.max(0L, readyAt - now), Math.max(1L, total), busy ? 1L : 0L};
    }

    /** 怒火中烧: reduce every skill cooldown by {@code ms}. */
    public static void reduceCooldowns(long ms) {
        bombReadyAt = Math.max(0L, bombReadyAt - ms);
        laserReadyAt = Math.max(0L, laserReadyAt - ms);
        stormReadyAt = Math.max(0L, stormReadyAt - ms);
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
