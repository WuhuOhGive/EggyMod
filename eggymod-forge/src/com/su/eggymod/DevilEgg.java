package com.su.eggymod;

import java.util.List;

/**
 * 魔鬼蛋 (Devil Egg) mode - everything the client side owns while the MmdSkin player model
 * folder is {@code mgd}.
 *
 * <p>Active when {@link AnimHold} resolves the local player's model to the {@code mgd} folder.
 * While active this class replaces the egg-mod rolling voice/hurt/jump audio with the devil egg
 * voice set and owns the input state machine:</p>
 *
 * <ul>
 *   <li><b>右勾拳</b>（普攻）- quick left click (released before 0.5 s): 100% physical attack in a
 *       short front cone, plays one of the attack voices + attack whoosh on every punch. Does not
 *       lock movement.</li>
 *   <li><b>技能1 冲刺</b> - press the sprint key (rising edge), 5 s cooldown: dash 8 blocks in
 *       1.2 s, 10 + 60% physical attack + knockback to creatures on the path, 50% damage
 *       reduction while dashing.</li>
 *   <li><b>技能2 过肩摔</b> - press the use key with a target within 3 blocks, 3 s cooldown:
 *       lift it in front, slam it to the ground 1 block ahead at 0.467 s for 10 + 75% physical
 *       attack, pin it until 1.0 s.</li>
 *   <li><b>技能3 炮拳</b>（绝招）- hold attack for 0.5 s, 10 s cooldown: punch animation, then at
 *       0.667 s a 3 block radius blast 2 blocks ahead for 25 + 135% physical attack and ~2 blocks
 *       knockback; the player recoils 0.6 blocks backwards.</li>
 * </ul>
 *
 * <p>Skills 1-3 lock movement for their full animation. None of the devil egg's own attacks can
 * damage the devil egg player. Damage itself is resolved on the integrated server by
 * {@link DevilCombat}; this class only decides when something starts and moves the local player
 * (dash / recoil).</p>
 *
 * <p>All timings are wall-clock milliseconds matched to the VMD clips (30 fps): attack contact
 * frame 8 = 267 ms, slam frame 14 = 467 ms, release frame 30 = 1000 ms, cannon blast 2/3 s =
 * 667 ms.</p>
 */
public final class DevilEgg {

    /** MmdSkin model folder that turns devil egg mode on. */
    static final String MODEL_FOLDER = "mgd";

    // ---- clip names (also the files in mgd/anims) and their lengths in ms
    static final String CLIP_IDLE = "moba_mgd_idle";
    static final String CLIP_WALK = "moba_mgd_walk";
    static final String CLIP_JUMP = "moba_mgd_jump1_2";
    static final String CLIP_HOOK = "moba_mgd_attack1";
    static final String CLIP_DASH = "moba_mgd_skill1";
    static final String CLIP_THROW = "moba_mgd_skill2";
    static final String CLIP_CANNON = "moba_mgd_skill3";
    static final long HOOK_MS = 967L;
    static final long DASH_MS = 1200L;
    static final long THROW_MS = 1300L;
    static final long CANNON_MS = 1633L;

    // ---- gameplay numbers (from 魔鬼蛋数值.csv + follow-up rules)
    static final long CANNON_HOLD_MS = 500L;
    static final long HOOK_DAMAGE_MS = 267L;
    static final long THROW_LAND_MS = 467L;
    static final long THROW_RELEASE_MS = 1000L;
    static final long CANNON_BLAST_MS = 667L;
    /** 普攻右勾拳: 100% physical attack. */
    static final float HOOK_RATIO = 1.00F;
    /** 1技能冲刺: 10 + 60% physical attack. */
    static final float DASH_FLAT = 10.0F;
    static final float DASH_RATIO = 0.60F;
    /** 2技能过肩摔: 10 + 75% physical attack. */
    static final float THROW_FLAT = 10.0F;
    static final float THROW_RATIO = 0.75F;
    /** 3技能/绝招炮拳: 25 + 135% physical attack. */
    static final float CANNON_FLAT = 25.0F;
    static final float CANNON_RATIO = 1.35F;
    static final long DASH_COOLDOWN_MS = 5000L;
    static final long THROW_COOLDOWN_MS = 3000L;
    static final long CANNON_COOLDOWN_MS = 10000L;
    static final double DASH_DISTANCE = 8.0;
    static final double THROW_RANGE = 3.0;
    static final double THROW_LAND_DISTANCE = 1.0;
    static final double THROW_CARRY_HEIGHT = 1.3;
    static final double THROW_OVERHEAD_HEIGHT = 2.1;
    static final double CANNON_DISTANCE = 2.0;
    static final double CANNON_HEIGHT = 1.0;
    static final double CANNON_RADIUS = 3.0;
    static final double CANNON_KNOCKBACK_SPEED = 1.0;
    static final double CANNON_KNOCKBACK_UP = 0.4;
    static final double CANNON_RECOIL = 0.6;
    static final float DASH_DAMAGE_FACTOR = 0.5F;

    static final int PHASE_NONE = 0;
    static final int PHASE_HOOK = 1;
    static final int PHASE_DASH = 2;
    static final int PHASE_THROW = 3;
    static final int PHASE_CANNON = 4;

    private static volatile boolean active;
    private static boolean wasActive;
    private static volatile String playerUuid = "";

    private static volatile int phase = PHASE_NONE;
    private static volatile long phaseStartAt;
    private static volatile long phaseEndAt;
    private static volatile boolean cannonRecoilDone;

    private static long dashReadyAt;
    private static long throwReadyAt;
    private static long cannonReadyAt;
    /** HUD: actual cooldown length applied on the last cast (after card cooldown reduction). */
    private static long dashCdMs = DASH_COOLDOWN_MS;
    private static long throwCdMs = THROW_COOLDOWN_MS;
    private static long cannonCdMs = CANNON_COOLDOWN_MS;
    private static double dashDirX = 0.0;
    private static double dashDirZ = 1.0;

    private static boolean tracked;
    private static float lastHealth = Float.NaN;
    private static boolean wasOnGround;
    private static long lastHurtAt;

    private static boolean attackDown;
    private static boolean useDown;
    private static boolean sprintDown;
    /** Last raw sprint signal (key held or natural sprint) seen, for the debug log. */
    private static boolean sprintSignalLogged;
    private static long attackPressAt;
    private static boolean attackHeldLong;

    private static boolean errorLogged;

    private DevilEgg() {
    }

    // ------------------------------------------------------------- accessors

    /** True while the local player's active model is the devil egg. */
    public static boolean active() {
        return active;
    }

    static String uuid() {
        return playerUuid;
    }

    /** Clip the animation controller should show instead of idle/walk/jump, or null. */
    static String oneShotClip() {
        switch (phase) {
            case PHASE_HOOK:
                return CLIP_HOOK;
            case PHASE_DASH:
                return CLIP_DASH;
            case PHASE_THROW:
                return CLIP_THROW;
            case PHASE_CANNON:
                return CLIP_CANNON;
            default:
                return null;
        }
    }

    /** True while skill 1/2/3 is running: the player's own movement input is swallowed. */
    public static boolean locked() {
        int p = phase;
        return p == PHASE_DASH || p == PHASE_THROW || p == PHASE_CANNON;
    }

    public static boolean blocksKey(Object keyBinding) {
        return active && GameRefs.isDevilBlockedKey(keyBinding);
    }

    public static boolean blocksSprinting(Object entity) {
        return active && isLocalPlayer(entity);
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

    /**
     * Damage hook: while skill 1 (dash) is running the devil egg player takes half damage.
     * Every other hit and every other entity passes through untouched.
     */
    public static float scaleIncomingDamage(Object entity, float amount) {
        if (!active || amount <= 0.0F) {
            return amount;
        }
        if (phase != PHASE_DASH || System.currentTimeMillis() >= phaseEndAt) {
            return amount;
        }
        return isLocalPlayer(entity) ? amount * DASH_DAMAGE_FACTOR : amount;
    }

    // ------------------------------------------------------------- lifecycle

    /** Forget everything - called when the world unloads. */
    static void reset() {
        if (wasActive) {
            DevilSounds.halt();
        }
        active = false;
        wasActive = false;
        tracked = false;
        phase = PHASE_NONE;
        attackDown = false;
        useDown = false;
        sprintDown = false;
        attackHeldLong = false;
        playerUuid = "";
        AnimSpeed.clear();
        DevilCombat.clear();
    }

    private static void enter(Object player) {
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
        dashReadyAt = 0L;
        throwReadyAt = 0L;
        cannonReadyAt = 0L;
        dashCdMs = DASH_COOLDOWN_MS;
        throwCdMs = THROW_COOLDOWN_MS;
        cannonCdMs = CANNON_COOLDOWN_MS;
        attackDown = false;
        useDown = false;
        sprintDown = false;
        attackHeldLong = false;
        DevilSounds.load();
        try {
            com.su.suvoice.Sounds.halt();
        } catch (Throwable ignored) {
        }
        EggyMod.log("devil mode ON (model " + MODEL_FOLDER + "): voices " + DevilSounds.describe());
    }

    private static void leave() {
        DevilSounds.halt();
        phase = PHASE_NONE;
        attackDown = false;
        useDown = false;
        sprintDown = false;
        attackHeldLong = false;
        tracked = false;
        DevilCombat.clear();
        EggyMod.log("devil mode OFF");
    }

    // ------------------------------------------------------------- client tick

    /**
     * Runs once per client tick before the animation controller. Returns true while devil egg
     * mode owns the tick (the caller skips egg-mod rolling audio/combat and suvoice).
     */
    public static boolean tick(Object client, Object player) {
        boolean devil = AnimHold.isDevilPlayer(player);
        if (!devil) {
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

            // Vanilla states the devil egg must never be in. Natural sprint (sprint key held
            // or vanilla's own double-tap sprint) is read first: it doubles as 技能1's trigger
            // because vanilla's sprint logic is the one place that always sees the sprint input.
            boolean naturalSprint = false;
            try {
                naturalSprint = GameRefs.isSprinting(player);
                GameRefs.setSprinting(player, false);
                GameRefs.setSneaking(player, false);
            } catch (Throwable ignored) {
            }

            if (phase != PHASE_NONE && now >= phaseEndAt) {
                phase = PHASE_NONE;
            }
            try {
                float speed = phase == PHASE_HOOK
                        ? CardState.statsOf(player, now).attackSpeedMul : 1.0F;
                AnimSpeed.set(MODEL_FOLDER, speed);
            } catch (Throwable t) {
                AnimSpeed.clear();
            }

            tickVoices(player, now);
            tickMovement(player, now);

            boolean blocked = GameRefs.hasScreenBindings()
                    && (GameRefs.hasScreenOpen(client) || !GameRefs.isCursorLocked(client));
            if (blocked) {
                attackDown = false;
                useDown = false;
                sprintDown = false;
                attackHeldLong = false;
                return true;
            }

            // 技能1: sprint key (or vanilla's own sprint state) rising edge
            boolean sprintKey = GameRefs.isSprintKeyHeld(client);
            boolean sprint = sprintKey || naturalSprint;
            if ((sprintKey || naturalSprint) != sprintSignalLogged) {
                sprintSignalLogged = sprintKey || naturalSprint;
                EggyMod.debug("devil sprint input: key=" + sprintKey + " natural=" + naturalSprint);
            }
            if (sprint && !sprintDown && phase == PHASE_NONE && now >= dashReadyAt) {
                startDash(player, now);
            }
            sprintDown = sprint;

            // 技能2: use key rising edge
            boolean use = GameRefs.isUseKeyHeld(client);
            if (use && !useDown && phase == PHASE_NONE && now >= throwReadyAt) {
                startThrow(client, player, now);
            }
            useDown = use;

            // 右勾拳 (tap) / 技能3 (hold 0.5 s)
            boolean attack = GameRefs.isAttackPressed(client);
            if (attack && !attackDown) {
                attackPressAt = now;
                attackHeldLong = false;
            } else if (attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt >= CANNON_HOLD_MS) {
                    attackHeldLong = true;
                    if (phase == PHASE_NONE && now >= cannonReadyAt) {
                        startCannon(player, now);
                    }
                }
            } else if (!attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt < CANNON_HOLD_MS && phase == PHASE_NONE) {
                    startHook(player, now);
                }
                attackHeldLong = false;
            }
            attackDown = attack;
            return true;
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                EggyMod.log("devil tick failed: " + t + " (still in devil mode)");
            }
            active = true;
            return true;
        }
    }

    // ------------------------------------------------------------- voices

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
            DevilSounds.playHurt();
            EggyMod.debug("devil voice: hurt");
        }
        lastHealth = health;
        if (wasOnGround && !onGround && !flying && velocityY > 0.08 && now - lastHurtAt > 300L) {
            DevilSounds.playJump();
            EggyMod.debug("devil voice: jump");
        }
        wasOnGround = onGround;
    }

    // ------------------------------------------------------------- movement

    private static void tickMovement(Object player, long now) {
        try {
            if (phase == PHASE_DASH && now < phaseEndAt) {
                // One velocity write per client tick: 8 blocks over the 1.2 s dash (24 ticks).
                double ticks = Math.max(1.0, DASH_MS / 50.0);
                double speed = DASH_DISTANCE / ticks;
                GameRefs.setVelocity(player, dashDirX * speed, GameRefs.velocityY(player), dashDirZ * speed);
            } else if (phase == PHASE_THROW
                    || (phase == PHASE_CANNON && now < phaseStartAt + CANNON_BLAST_MS)) {
                // Movement lock for 技能2 and the wind-up of 技能3: kill any horizontal momentum so
                // the player stays planted for the whole throw / until the blast recoil.
                GameRefs.setVelocity(player, 0.0, GameRefs.velocityY(player), 0.0);
            } else if (phase == PHASE_CANNON && !cannonRecoilDone && now >= phaseStartAt + CANNON_BLAST_MS) {
                cannonRecoilDone = true;
                double fx = forwardX(player);
                double fz = forwardZ(player);
                // Ground friction eats ~55% of horizontal speed per tick, so 0.6 blocks of recoil
                // distance is an impulse of about 0.6 * 0.46.
                double recoil = CANNON_RECOIL * 0.46;
                GameRefs.setVelocity(player, -fx * recoil, GameRefs.velocityY(player), -fz * recoil);
                EggyMod.debug("devil cannon recoil");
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

    private static void startHook(Object player, long now) {
        phase = PHASE_HOOK;
        phaseStartAt = now;
        phaseEndAt = now + HOOK_MS;
        DevilSounds.playAttack();
        DevilCombat.request(DevilCombat.REQ_HOOK, 0, player, now);
        EggyMod.debug("devil hook");
    }

    private static void startDash(Object player, long now) {
        double fx = forwardX(player);
        double fz = forwardZ(player);
        double len = Math.hypot(fx, fz);
        if (len < 1e-4) {
            fx = 0.0;
            fz = 1.0;
        } else {
            fx /= len;
            fz /= len;
        }
        dashDirX = fx;
        dashDirZ = fz;
        phase = PHASE_DASH;
        phaseStartAt = now;
        phaseEndAt = now + DASH_MS;
        dashReadyAt = now + (long) (DASH_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        dashCdMs = Math.max(1L, dashReadyAt - now);
        DevilSounds.playDash();
        DevilCombat.request(DevilCombat.REQ_DASH, 0, player, now);
        EggyMod.debug("devil dash " + String.format("%.2f,%.2f", fx, fz));
    }

    private static void startThrow(Object client, Object player, long now) {
        Object target = findThrowTarget(client, player);
        if (target == null) {
            EggyMod.debug("devil throw: no target in range");
            return;
        }
        int targetId;
        try {
            targetId = GameRefs.entityId(target);
        } catch (Throwable t) {
            return;
        }
        phase = PHASE_THROW;
        phaseStartAt = now;
        phaseEndAt = now + THROW_MS;
        throwReadyAt = now + (long) (THROW_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        throwCdMs = Math.max(1L, throwReadyAt - now);
        DevilSounds.playThrow();
        DevilCombat.request(DevilCombat.REQ_THROW, targetId, player, now);
        EggyMod.debug("devil throw target=" + targetId);
    }

    private static void startCannon(Object player, long now) {
        phase = PHASE_CANNON;
        phaseStartAt = now;
        phaseEndAt = now + CANNON_MS;
        cannonReadyAt = now + (long) (CANNON_COOLDOWN_MS * CardState.statsOf(player, now).cooldownFactor());
        cannonCdMs = Math.max(1L, cannonReadyAt - now);
        cannonRecoilDone = false;
        CardState.onUlt(player, now);
        DevilSounds.playCannon();
        DevilCombat.request(DevilCombat.REQ_CANNON, 0, player, now);
        EggyMod.debug("devil cannon");
    }

    /** Nearest valid living entity within 3 blocks (all living things except the player). */
    private static Object findThrowTarget(Object client, Object player) {
        try {
            Object world = GameRefs.worldOf(client);
            if (world == null) {
                return null;
            }
            double px = GameRefs.getX(player);
            double py = GameRefs.getY(player);
            double pz = GameRefs.getZ(player);
            double span = THROW_RANGE + 0.6;
            Object box = GameRefs.newBox(px - span, py - 1.5, pz - span,
                    px + span, py + 3.0, pz + span);
            List<?> near = GameRefs.getOtherEntities(world, player, box);
            Object best = null;
            double bestDist = Double.MAX_VALUE;
            for (Object entity : near) {
                if (!isTargetable(player, entity)) {
                    continue;
                }
                double dx = GameRefs.getX(entity) - px;
                double dz = GameRefs.getZ(entity) - pz;
                double horiz = Math.hypot(dx, dz);
                if (horiz > THROW_RANGE) {
                    continue;
                }
                double dy = (GameRefs.getY(entity) + GameRefs.entityHeight(entity) * 0.5) - (py + 1.0);
                if (Math.abs(dy) > 2.2) {
                    continue;
                }
                double dist = horiz * horiz + dy * dy;
                if (dist < bestDist) {
                    bestDist = dist;
                    best = entity;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * HUD skill indicator: {remainingMs, totalMs, active?1:0} of skill {@code index} (1..3).
     * {@code active} is 1 while the skill animation is running.
     */
    public static long[] skillCooldown(int index, long now) {
        long readyAt;
        long total;
        boolean busy;
        if (index == 1) {
            readyAt = dashReadyAt;
            total = dashCdMs;
            busy = phase == PHASE_DASH;
        } else if (index == 2) {
            readyAt = throwReadyAt;
            total = throwCdMs;
            busy = phase == PHASE_THROW;
        } else if (index == 3) {
            readyAt = cannonReadyAt;
            total = cannonCdMs;
            busy = phase == PHASE_CANNON;
        } else {
            return new long[]{0L, 0L, 0L};
        }
        return new long[]{Math.max(0L, readyAt - now), Math.max(1L, total), busy ? 1L : 0L};
    }

    /** 怒火中烧: reduce every skill cooldown by {@code ms}. */
    public static void reduceCooldowns(long ms) {
        dashReadyAt = Math.max(0L, dashReadyAt - ms);
        throwReadyAt = Math.max(0L, throwReadyAt - ms);
        cannonReadyAt = Math.max(0L, cannonReadyAt - ms);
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
