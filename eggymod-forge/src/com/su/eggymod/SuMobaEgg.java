package com.su.eggymod;

import java.util.List;

/**
 * 爆破师 (Bomber) MOBA mode - active while the local player's MmdSkin model folder is one of
 * {@code su00moba / su01moba / su02moba} (the three MOBA editions of the bomber skins).
 *
 * <p>Same MOBA rules as 魔鬼蛋 / 蛋小黑: hotbar and inventory locked, no block breaking/placing,
 * no interaction, no sneaking, no natural sprinting, no rolling, hunger pinned full, cards
 * active. The player still visibly holds a bomb - the hand renders the internal display bomb
 * even though no bomb item exists in the inventory.</p>
 *
 * <p>Controls:</p>
 * <ul>
 *   <li><b>左键单击 普攻</b> - locks the nearest creature and automatically throws tracking bombs
 *       every {@code 500 / 攻击速度} ms. Clicking again does not speed it up; it keeps going
 *       until the target dies and no new creature is in range (or another skill starts).</li>
 *   <li><b>左键长按 技能3 大招炸弹</b> - after holding 0.5 s, lobs ultimate bombs every
 *       {@code 500 / 攻击速度} ms. Once held for a cumulative 5 s the skill ends and goes on a
 *       5 s cooldown; releasing earlier just stops it.</li>
 *   <li><b>右键单击 技能1 粘性炸弹</b> - throws a sticky bomb, 5 s cooldown.</li>
 *   <li><b>疾跑键 技能2 疾跑</b> - un-interruptible forward sprint for 5 s, then 5 s cooldown.</li>
 * </ul>
 *
 * <p>All percentages/cooldowns fold in the character's chosen cards ({@link CardState#statsOf}),
 * so attack-speed cards shorten both attack intervals and the attack animation gets faster
 * through {@link AnimSpeed}. The projectile entities themselves are spawned by
 * {@link SuMobaCombat} on the integrated server through the bomber mod's entity classes.</p>
 */
public final class SuMobaEgg {

    /** MmdSkin model folders that turn 爆破师 MOBA mode on. */
    static final String[] MODEL_FOLDERS = {"su00moba", "su01moba", "su02moba"};

    static final String CLIP_IDLE = "moba_idle";
    static final String CLIP_WALK = "moba_walk";
    static final String CLIP_JUMP = "moba_jump1_2";
    static final String CLIP_ATTACK = "moba_attack1";
    static final String CLIP_STICKY = "moba_skill1";
    static final String CLIP_SPRINT = "moba_skill2";
    static final String CLIP_ULT = "moba_skill3";

    static final long ATTACK_MS = 967L;
    static final long STICKY_MS = 1000L;
    static final long ULT_MS = 1133L;
    static final long SPRINT_MS = 400L;

    static final long BASE_INTERVAL_MS = 500L;
    static final long MIN_INTERVAL_MS = 120L;
    static final long HOLD_MS = 500L;
    static final long ULT_DURATION_MS = 5000L;
    static final long ULT_COOLDOWN_MS = 5000L;
    static final long STICKY_COOLDOWN_MS = 5000L;
    static final long SPRINT_DURATION_MS = 5000L;
    static final long SPRINT_COOLDOWN_MS = 5000L;
    /** Forward speed of 技能2 疾跑 in blocks per client tick. */
    static final double SPRINT_SPEED = 0.30D;
    static final double TARGET_RANGE = 20.0D;
    static final double TARGET_KEEP_RANGE = 28.0D;

    private static volatile boolean active;
    private static boolean wasActive;
    private static volatile String playerUuid = "";
    private static volatile String modelFolder = "";

    private static boolean autoAttack;
    private static Object target;
    private static long nextAttackAt;
    private static volatile long attackAnimUntil;
    private static volatile long stickyAnimUntil;
    private static volatile long ultAnimUntil;
    private static volatile long animSeq;
    private static volatile float attackSpeed = 1.0F;

    private static boolean ultActive;
    private static volatile long ultStartAt;
    private static long nextUltAt;
    private static long ultReadyAt;

    private static long stickyReadyAt;
    private static long sprintReadyAt;
    private static volatile boolean sprintActive;
    private static volatile long sprintEndAt;

    private static boolean attackDown;
    private static boolean useDown;
    private static boolean sprintDown;
    private static long attackPressAt;
    private static boolean attackHeldLong;
    private static boolean errorLogged;

    private SuMobaEgg() {
    }

    // ------------------------------------------------------------- accessors

    /** True while the local player's active model is one of the MOBA bomber skins. */
    public static boolean active() {
        return active;
    }

    /** True when {@code folder} names one of the MOBA bomber model folders. */
    public static boolean isMobaFolder(String folder) {
        if (folder == null || folder.isEmpty()) {
            return false;
        }
        String f = folder.toLowerCase(java.util.Locale.ROOT);
        for (String want : MODEL_FOLDERS) {
            if (want.equals(f)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the given player (local, remote or server-side) is a MOBA 爆破师. Checked by
     * {@link MobaMode#activeFor(Object)}.
     */
    public static boolean activeFor(Object player) {
        if (player == null) {
            return false;
        }
        try {
            String uuid = GameRefs.uuidOf(player);
            if (active && uuid != null && !uuid.isEmpty() && uuid.equals(playerUuid)) {
                return true;
            }
            return isMobaFolder(AnimHold.currentModelFolder(player));
        } catch (Throwable t) {
            return false;
        }
    }

    public static String modelFolder() {
        return modelFolder;
    }

    /** Clip the animation controller should show instead of idle/walk/jump, or null. */
    static String oneShotClip() {
        long now = System.currentTimeMillis();
        if (sprintActive) {
            return CLIP_SPRINT;
        }
        if (now < ultAnimUntil) {
            return CLIP_ULT;
        }
        if (now < stickyAnimUntil) {
            return CLIP_STICKY;
        }
        if (now < attackAnimUntil) {
            return CLIP_ATTACK;
        }
        return null;
    }

    /** True while the selected one-shot clip should loop (the 5 s 疾跑). */
    static boolean clipLoops() {
        return sprintActive;
    }

    /** Increments on every new throw so the same clip restarts instead of being skipped. */
    static long animSeq() {
        return animSeq;
    }

    /** Playback-speed factor for the basic-attack clip while it is playing. */
    static float attackAnimSpeed() {
        return System.currentTimeMillis() < attackAnimUntil ? attackSpeed : 1.0F;
    }

    /** True while 技能2 疾跑 runs: movement input is swallowed and velocity is driven forward. */
    public static boolean locked() {
        return sprintActive;
    }

    public static boolean blocksKey(Object keyBinding) {
        return active && GameRefs.isDevilBlockedKey(keyBinding);
    }

    // ------------------------------------------------------------- lifecycle

    static void reset() {
        active = false;
        wasActive = false;
        autoAttack = false;
        ultActive = false;
        sprintActive = false;
        attackDown = false;
        useDown = false;
        sprintDown = false;
        attackHeldLong = false;
        attackAnimUntil = 0L;
        stickyAnimUntil = 0L;
        ultAnimUntil = 0L;
        target = null;
        playerUuid = "";
        modelFolder = "";
        AnimSpeed.clear();
        SuMobaCombat.clear();
    }

    private static void enter(Object player, String folder) {
        modelFolder = folder;
        try {
            playerUuid = GameRefs.uuidOf(player);
        } catch (Throwable t) {
            playerUuid = "";
        }
        autoAttack = false;
        ultActive = false;
        sprintActive = false;
        target = null;
        nextAttackAt = 0L;
        attackAnimUntil = 0L;
        stickyAnimUntil = 0L;
        ultAnimUntil = 0L;
        ultStartAt = 0L;
        nextUltAt = 0L;
        ultReadyAt = 0L;
        stickyReadyAt = 0L;
        sprintReadyAt = 0L;
        sprintEndAt = 0L;
        attackDown = false;
        useDown = false;
        sprintDown = false;
        attackHeldLong = false;
        attackSpeed = 1.0F;
        try {
            com.su.suvoice.Sounds.halt();
        } catch (Throwable ignored) {
        }
        EggyMod.log("su moba mode ON (model " + folder + ")");
    }

    private static void leave() {
        AnimSpeed.clear();
        autoAttack = false;
        ultActive = false;
        sprintActive = false;
        attackDown = false;
        useDown = false;
        sprintDown = false;
        attackHeldLong = false;
        target = null;
        SuMobaCombat.clear();
        EggyMod.log("su moba mode OFF");
    }

    // ------------------------------------------------------------- client tick

    public static boolean tick(Object client, Object player) {
        String folder = AnimHold.currentModelFolder(player);
        if (player == null || !isMobaFolder(folder)) {
            if (wasActive) {
                leave();
            }
            active = false;
            wasActive = false;
            return false;
        }
        try {
            if (!wasActive) {
                enter(player, folder);
            }
            active = true;
            wasActive = true;
            modelFolder = folder;
            long now = System.currentTimeMillis();

            // Sneak never starts in MOBA mode. Sprint is 技能2: while the skill runs the player
            // is genuinely sprinting (FOV + sprint state); outside it natural sprint is kept off
            // so the 5 s cooldown actually gates sprinting.
            try {
                if (!sprintActive) {
                    GameRefs.setSprinting(player, false);
                }
                GameRefs.setSneaking(player, false);
            } catch (Throwable ignored) {
            }

            // Card stats need MobaMode.activeFor(player) true - active/uuid are set by now.
            try {
                attackSpeed = Math.max(0.25F, CardState.statsOf(player, now).attackSpeedMul);
            } catch (Throwable t) {
                attackSpeed = 1.0F;
            }

            if (sprintActive && now >= sprintEndAt) {
                sprintActive = false;
                try {
                    GameRefs.setSprinting(player, false);
                } catch (Throwable ignored) {
                }
                sprintReadyAt = now + (long) (SPRINT_COOLDOWN_MS * cooldownFactor(player, now));
                EggyMod.debug("su moba sprint end, cooldown " + (sprintReadyAt - now) + "ms");
            }
            if (ultActive && now >= ultStartAt + ULT_DURATION_MS) {
                finishUlt(player, now, true);
            }

            AnimSpeed.set(folder, System.currentTimeMillis() < attackAnimUntil ? attackSpeed : 1.0F);

            boolean blocked = GameRefs.hasScreenBindings()
                    && (GameRefs.hasScreenOpen(client) || !GameRefs.isCursorLocked(client));
            if (blocked) {
                attackDown = false;
                useDown = false;
                sprintDown = false;
                attackHeldLong = false;
                tickMovement(player, now);
                return true;
            }

            // ---- left button: tap = 普攻 auto attack, hold 0.5 s = 技能3 大招炸弹
            boolean attack = GameRefs.isAttackPressed(client);
            if (attack && !attackDown) {
                attackPressAt = now;
                attackHeldLong = false;
            } else if (attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt >= HOLD_MS) {
                    attackHeldLong = true;
                    if (!sprintActive && !ultActive && now >= ultReadyAt) {
                        startUlt(player, now);
                    }
                }
            } else if (!attack && attackDown) {
                if (!attackHeldLong && now - attackPressAt < HOLD_MS && !sprintActive && !ultActive) {
                    if (!autoAttack) {
                        startAuto(player, now);
                    }
                }
                attackHeldLong = false;
                if (ultActive) {
                    finishUlt(player, now, false);
                }
            }
            attackDown = attack;

            // ---- right button: 技能1 粘性炸弹
            boolean use = GameRefs.isUseKeyHeld(client);
            if (use && !useDown && !sprintActive && now >= stickyReadyAt) {
                startSticky(player, now);
            }
            useDown = use;

            // ---- sprint key: 技能2 疾跑 (un-interruptible 5 s)
            boolean sprintKey = GameRefs.isSprintKeyHeld(client);
            if (sprintKey && !sprintDown && !sprintActive && now >= sprintReadyAt) {
                startSprint(player, now);
            }
            sprintDown = sprintKey;

            tickAuto(player, now);
            tickUlt(player, now);
            tickMovement(player, now);
            return true;
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                EggyMod.log("su moba tick failed: " + t + " (still in su moba mode)");
            }
            active = true;
            return true;
        }
    }

    private static float cooldownFactor(Object player, long now) {
        try {
            return CardState.statsOf(player, now).cooldownFactor();
        } catch (Throwable t) {
            return 1.0F;
        }
    }

    private static long intervalMs(float speed) {
        long ms = Math.round(BASE_INTERVAL_MS / Math.max(0.25F, speed));
        return Math.max(MIN_INTERVAL_MS, ms);
    }

    // ------------------------------------------------------------- actions

    private static void startAuto(Object player, long now) {
        Object t = findTarget(player);
        if (t == null) {
            EggyMod.debug("su moba auto attack: no target");
            return;
        }
        target = t;
        autoAttack = true;
        nextAttackAt = now;
        EggyMod.debug("su moba auto attack start target=" + idOf(t));
    }

    private static void startUlt(Object player, long now) {
        autoAttack = false;
        attackAnimUntil = 0L;
        ultActive = true;
        ultStartAt = now;
        nextUltAt = now;
        CardState.onUlt(player, now);
        EggyMod.debug("su moba ult start");
    }

    private static void finishUlt(Object player, long now, boolean full) {
        ultActive = false;
        ultAnimUntil = 0L;
        if (full) {
            ultReadyAt = now + (long) (ULT_COOLDOWN_MS * cooldownFactor(player, now));
            EggyMod.debug("su moba ult end, cooldown " + (ultReadyAt - now) + "ms");
        } else {
            ultReadyAt = now + 250L;
            EggyMod.debug("su moba ult cancelled");
        }
    }

    private static void startSticky(Object player, long now) {
        float[] aim = aimAt(player, validTarget(player) ? target : null);
        if (aim == null) {
            try {
                aim = new float[]{GameRefs.getYaw(player), GameRefs.getPitch(player)};
            } catch (Throwable t) {
                aim = new float[]{0.0F, 0.0F};
            }
        }
        stickyAnimUntil = now + STICKY_MS;
        animSeq++;
        stickyReadyAt = now + (long) (STICKY_COOLDOWN_MS * cooldownFactor(player, now));
        SuMobaCombat.request(SuMobaCombat.REQ_STICKY, player, aim[0], aim[1]);
        EggyMod.debug("su moba sticky bomb");
    }

    private static void startSprint(Object player, long now) {
        autoAttack = false;
        attackAnimUntil = 0L;
        ultActive = false;
        ultAnimUntil = 0L;
        stickyAnimUntil = 0L;
        sprintActive = true;
        sprintEndAt = now + SPRINT_DURATION_MS;
        try {
            GameRefs.setSprinting(player, true);
        } catch (Throwable ignored) {
        }
        EggyMod.debug("su moba sprint start");
    }

    private static void tickAuto(Object player, long now) {
        if (!autoAttack || sprintActive || ultActive) {
            return;
        }
        if (now < nextAttackAt) {
            return;
        }
        if (!validTarget(player)) {
            target = findTarget(player);
            if (target == null) {
                autoAttack = false;
                EggyMod.debug("su moba auto attack stop: no target");
                return;
            }
        }
        float[] aim = aimAt(player, target);
        if (aim == null) {
            try {
                aim = new float[]{GameRefs.getYaw(player), GameRefs.getPitch(player)};
            } catch (Throwable t) {
                aim = new float[]{0.0F, 0.0F};
            }
        }
        animSeq++;
        attackAnimUntil = now + (long) (ATTACK_MS / Math.max(0.25F, attackSpeed));
        nextAttackAt = now + intervalMs(attackSpeed);
        SuMobaCombat.request(SuMobaCombat.REQ_TRACKING, player, aim[0], aim[1]);
    }

    private static void tickUlt(Object player, long now) {
        if (!ultActive || sprintActive) {
            return;
        }
        if (now < nextUltAt) {
            return;
        }
        if (!validTarget(player)) {
            target = findTarget(player);
        }
        float[] aim = aimAt(player, validTarget(player) ? target : null);
        if (aim == null) {
            try {
                aim = new float[]{GameRefs.getYaw(player), GameRefs.getPitch(player)};
            } catch (Throwable t) {
                aim = new float[]{0.0F, 0.0F};
            }
        }
        animSeq++;
        ultAnimUntil = now + ULT_MS;
        nextUltAt = now + intervalMs(attackSpeed);
        SuMobaCombat.request(SuMobaCombat.REQ_ULT, player, aim[0], aim[1]);
    }

    private static void tickMovement(Object player, long now) {
        if (!sprintActive) {
            return;
        }
        try {
            // Keep the real sprint state every tick (vanilla clears it on collisions): the
            // 5 s 技能2 run must not be interrupted, and releasing keys cannot stop it.
            GameRefs.setSprinting(player, true);
            double rad = Math.toRadians(GameRefs.getYaw(player));
            double fx = -Math.sin(rad);
            double fz = Math.cos(rad);
            GameRefs.setVelocity(player, fx * SPRINT_SPEED, GameRefs.velocityY(player), fz * SPRINT_SPEED);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------- targeting

    private static boolean validTarget(Object player) {
        Object t = target;
        if (t == null) {
            return false;
        }
        try {
            if (!isTargetable(player, t) || GameRefs.isRemoved(t)) {
                target = null;
                return false;
            }
            double dx = GameRefs.getX(t) - GameRefs.getX(player);
            double dy = GameRefs.getY(t) - GameRefs.getY(player);
            double dz = GameRefs.getZ(t) - GameRefs.getZ(player);
            if (dx * dx + dy * dy + dz * dz > TARGET_KEEP_RANGE * TARGET_KEEP_RANGE) {
                target = null;
                return false;
            }
            return true;
        } catch (Throwable t2) {
            target = null;
            return false;
        }
    }

    private static Object findTarget(Object player) {
        try {
            Object world = GameRefs.getWorld(player);
            if (world == null) {
                return null;
            }
            double px = GameRefs.getX(player);
            double py = GameRefs.getY(player);
            double pz = GameRefs.getZ(player);
            Object box = GameRefs.newBox(px - TARGET_RANGE, py - 4.0, pz - TARGET_RANGE,
                    px + TARGET_RANGE, py + 5.0, pz + TARGET_RANGE);
            List<?> near = GameRefs.getOtherEntities(world, player, box);
            Object best = null;
            double bestDist = Double.MAX_VALUE;
            for (Object entity : near) {
                if (!isTargetable(player, entity)) {
                    continue;
                }
                double dx = GameRefs.getX(entity) - px;
                double dy = GameRefs.getY(entity) + GameRefs.entityHeight(entity) * 0.5 - (py + 1.0);
                double dz = GameRefs.getZ(entity) - pz;
                double dist = dx * dx + dy * dy + dz * dz;
                if (dist > TARGET_RANGE * TARGET_RANGE) {
                    continue;
                }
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

    /** Turns the local player toward {@code target} (null = keep current aim) and returns {yaw, pitch}. */
    private static float[] aimAt(Object player, Object target) {
        if (target == null) {
            return null;
        }
        try {
            double ex = GameRefs.getX(player);
            double ey = GameRefs.getY(player) + 1.62D;
            double ez = GameRefs.getZ(player);
            double tx = GameRefs.getX(target);
            double ty = GameRefs.getY(target) + GameRefs.entityHeight(target) * 0.55D;
            double tz = GameRefs.getZ(target);
            double dx = tx - ex;
            double dy = ty - ey;
            double dz = tz - ez;
            double horiz = Math.hypot(dx, dz);
            if (horiz < 1e-4 && Math.abs(dy) < 1e-4) {
                return null;
            }
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(1e-4, horiz)));
            GameRefs.setYaw(player, yaw);
            GameRefs.setPitch(player, pitch);
            return new float[]{yaw, pitch};
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isTargetable(Object player, Object entity) {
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

    private static int idOf(Object entity) {
        try {
            return GameRefs.entityId(entity);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 怒火中烧: reduce every skill cooldown by {@code ms}. */
    public static void reduceCooldowns(long ms) {
        ultReadyAt = Math.max(0L, ultReadyAt - ms);
        stickyReadyAt = Math.max(0L, stickyReadyAt - ms);
        sprintReadyAt = Math.max(0L, sprintReadyAt - ms);
    }
}
