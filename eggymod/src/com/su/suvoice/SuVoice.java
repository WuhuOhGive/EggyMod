package com.su.suvoice;

import com.su.eggymod.SprintStyle;
import com.su.eggymod.SprintStyle;
import net.fabricmc.api.ClientModInitializer;

import java.lang.reflect.Proxy;

/**
 * 爆破师苏语音 / Su Voice - a client-side Fabric mod for Minecraft 1.20.1.
 *
 * <p>Speaks on four moments, each with its own pools and its own numbers:</p>
 *
 * <ul>
 *   <li><b>jump</b> - three common 苏跳跃 takes with a decent chance, two rarer ones with a
 *       smaller one</li>
 *   <li><b>roll</b> - one 苏滚动 take per sprint start: two common, one rarer</li>
 *   <li><b>hurt</b> - one 苏受伤 take when the health bar drops: three takes, one chance</li>
 *   <li><b>hit</b> - one 苏撞击 take when the roll bangs into a living thing: three takes, one
 *       chance</li>
 * </ul>
 *
 * <p>Samples are owned by this mod alone and never overlap each other, across all four sets; see
 * {@link Sounds}.</p>
 *
 * <p>Deliberately independent of the egg mod: its own jar, its own config file, its own key (F10,
 * because the egg mod sits on F9), and its own audio stack. Both can be installed at once and
 * neither can silence the other. The one thing it borrows is the egg mod's idea of what the roll
 * hits - a cube 0.72 blocks out and 1.35 up - so that the bump voice fires for the same creatures
 * the roll knocks away.</p>
 */
public final class SuVoice implements ClientModInitializer {

    /** A jump leaves the ground with about 0.42 upward speed; a ledge is below 0.1. */
    private static final double JUMP_MIN_VELOCITY = 0.08;

    /** Sprinting in place (blocked by a wall, or just tapping the key) should not count as a roll. */
    private static final double ROLL_MIN_SPEED = 0.04;

    /**
     * How long a roll voice stays armed waiting for the player to actually move. Starting a sprint
     * from a standstill takes a tick or two to build velocity, so the rising edge alone is too
     * early; six ticks is comfortably longer than that and still far shorter than a step.
     */
    private static final int ROLL_GRACE_TICKS = 6;

    /**
     * The egg mod's knockback cube, in blocks: 0.72 out from the player's feet and 1.35 tall. Kept
     * the same on purpose - anything this finds is something a roll would actually have bumped,
     * so the voice never fires for a mob the player only ran past.
     */
    private static final double BUMP_RADIUS = 0.72;
    private static final double BUMP_HEIGHT = 1.35;

    /** Below this per-tick travel the player is leaning on something, not roll-hitting it. */
    private static final double BUMP_MIN_SPEED = 0.05;

    /**
     * Health is a float synced as quarter-hearts, so any real hit moves it by at least 0.5; the
     * epsilon only exists to keep float noise from looking like damage.
     */
    private static final float HEALTH_EPSILON = 0.01F;

    private static Object trackedPlayer;
    private static boolean tracked;
    private static boolean wasOnGround;
    private static boolean wasSprinting;
    private static float wasHealth = Float.NaN;
    /** Grace ticks left for an armed roll voice; 0 when nothing is pending. */
    private static int rollPending;
    private static boolean openKeyDown;

    @Override
    public void onInitializeClient() {
        Config.load();
        if (!GameRefs.bindClient()) {
            return;
        }
        Sounds.load();
        if (Config.openKey > 0) {
            Keybinds.register(Config.openKey);
        }
        try {
            registerClientTick();
        } catch (Throwable t) {
            log("client tick event unavailable (" + t + "), falling back to polling");
            startPolling();
        }
        log("ready: " + Sounds.describeAll()
                + ", jump volume=" + Config.volume
                + ", normal=" + Math.round(Config.normalChance * 100) + "%"
                + ", rare=" + Math.round(Config.rareChance * 100) + "%"
                + ", cooldown=" + Config.cooldownMs + "ms"
                + ", roll volume=" + Config.rollVolume
                + ", normal=" + Math.round(Config.rollNormalChance * 100) + "%"
                + ", rare=" + Math.round(Config.rollRareChance * 100) + "%"
                + ", cooldown=" + Config.rollCooldownMs + "ms"
                + ", hurt volume=" + Config.hurtVolume
                + ", chance=" + Math.round(Config.hurtChance * 100) + "%"
                + ", cooldown=" + Config.hurtCooldownMs + "ms"
                + ", hit volume=" + Config.hitVolume
                + ", chance=" + Math.round(Config.hitChance * 100) + "%"
                + ", cooldown=" + Config.hitCooldownMs + "ms"
                + ", key=" + Keybinds.describe());
    }

    // --------------------------------------------------------------- events

    private static void registerClientTick() throws Exception {
        Class<?> events = Class.forName(
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents");
        Object holder = events.getField("END_CLIENT_TICK").get(null);
        Class<?> listenerType = Class.forName(
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents$EndTick");

        Object listener = Proxy.newProxyInstance(listenerType.getClassLoader(),
                new Class<?>[]{listenerType}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "onEndTick":
                            if (args != null && args.length > 0) {
                                onClientTick(args[0]);
                            }
                            return null;
                        case "toString":
                            return "SuVoiceClientTick";
                        case "hashCode":
                            return System.identityHashCode(proxy);
                        case "equals":
                            return args != null && args.length > 0 && proxy == args[0];
                        default:
                            return null;
                    }
                });
        Class<?> eventType = Class.forName("net.fabricmc.fabric.api.event.Event");
        eventType.getMethod("register", Object.class).invoke(holder, listener);
    }

    // ----------------------------------------------------------- client tick

    private static void onClientTick(Object client) {
        pollOpenKey(client);
        if (com.su.eggymod.DevilEgg.active() || com.su.eggymod.DxheiEgg.active()
                || com.su.eggymod.DxlanEgg.active()) {
            // 魔鬼蛋 / 蛋小黑 mode: 苏语音 is switched off entirely (their own voice sets take over).
            if (tracked) {
                resetPlayerTracking();
            }
            return;
        }
        try {
            Object player = GameRefs.playerOf(client);
            if (player == null || GameRefs.worldOf(client) == null) {
                resetPlayerTracking();
                return;
            }
            if (player != trackedPlayer) {
                trackedPlayer = player;
                resetPlayerTracking();
            }

            boolean onGround = GameRefs.isOnGround(player);
            boolean sprinting = sprinting(player);
            float health = healthOf(player);

            if (!tracked) {
                tracked = true;
                wasOnGround = onGround;
                wasSprinting = sprinting;
                wasHealth = health;
                return;
            }

            // A jump that starts a sprint on the same tick is still a jump; all three sets share
            // one overlap guard, so whichever goes first wins and the others stay quiet.
            if (wasOnGround && !onGround && wantsJumpVoice(client, player)) {
                if (Sounds.onJump()) {
                    debug("jump -> " + Sounds.lastPlayed
                            + " (total " + Sounds.playCount + ")");
                }
            }
            if (!wasSprinting && sprinting) {
                rollPending = ROLL_GRACE_TICKS;
            }
            rollPending = tickRoll(player, onGround, sprinting, rollPending);

            // A dropping health bar is the only client-side evidence of damage that covers every
            // source at once - mobs, falls, fire, drowning, poison. No damage source is exposed to
            // the client, so the drop itself is the signal; anything that does not cost health
            // (absorption, creative mode) stays silent by definition.
            if (health < wasHealth - HEALTH_EPSILON) {
                if (Sounds.onHurt()) {
                    debug("hurt -> " + Sounds.lastPlayed
                            + " (total " + Sounds.playCount + ")");
                }
            }
            // Last in line on purpose: a bump is the least important thing that can happen on a
            // tick, so damage or a fresh jump gets the one available voice first.
            tickBump(client, player, onGround, sprinting);
            wasOnGround = onGround;
            wasSprinting = sprinting;
            wasHealth = health;
        } catch (Throwable ignored) {
        }
    }

    /** The sprint flag, or false when the binding is missing - which mutes the roll set. */
    private static boolean sprinting(Object player) {
        if (!GameRefs.hasSprint()) {
            return false;
        }
        try {
            return GameRefs.isSprinting(player);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Current health, or NaN when the binding is missing. NaN compares false against everything,
     * so a mapping slip mutes the hurt set instead of firing on every tick.
     */
    private static float healthOf(Object player) {
        if (!GameRefs.hasHealth()) {
            return Float.NaN;
        }
        try {
            return GameRefs.health(player);
        } catch (Throwable t) {
            return Float.NaN;
        }
    }

    /**
     * Resolves an armed roll voice, one tick at a time, and returns how many grace ticks are left.
     *
     * <p>The voice is armed on the tick the sprint flag rises - the moment the egg mod's rolling
     * animation starts - but it fires only once the feet are on the ground and the player is
     * actually moving. The speed is checked over a few ticks rather than on the rising edge alone
     * because starting a sprint from a standstill takes a tick or two to build up velocity, and
     * that is the ordinary case, not the exception. Sprinting held against a wall never reaches
     * the threshold within the window and stays silent.</p>
     */
    private static int tickRoll(Object player, boolean onGround, boolean sprinting, int pending) {
        if (pending <= 0) {
            return 0;
        }
        if (!sprinting || !onGround) {
            return 0;
        }
        try {
            if (GameRefs.isFlying(player)) {
                return 0;
            }
        } catch (Throwable t) {
            return 0;
        }
        if (GameRefs.horizontalSpeed(player) < ROLL_MIN_SPEED) {
            return pending - 1;
        }
        if (Sounds.onRoll()) {
            debug("roll -> " + Sounds.lastPlayed
                    + " (total " + Sounds.playCount + ")");
        }
        return 0;
    }

    /**
     * 撞击: while a roll is actually travelling, anything living inside the egg mod's knockback cube
     * counts as a bump and may speak.
     *
     * <p>There is no server-side event for this on the client, so the same query the egg mod uses to
     * decide what to knock away is repeated here - the cube of {@link #BUMP_RADIUS} out and
     * {@link #BUMP_HEIGHT} up, living entities only. At most one roll happens per tick whatever the
     * size of the crowd: a group hit gives a single voice, spread over the next ticks by the pool's
     * cooldown.</p>
     */
    private static void tickBump(Object client, Object player, boolean onGround, boolean sprinting) {
        if (!Config.hitEnabled || !GameRefs.hasEntityScan() || !sprinting || !onGround) {
            return;
        }
        // Only the rolling sprint counts as a bump: when the sprint animation is a plain run
        // (sprint_style switched away from roll), the player is not bulldozing anything.
        if (!SprintStyle.isRoll()) {
            return;
        }
        // Only the rolling sprint counts as a bump: when the sprint animation is a plain run
        // (sprint_style switched away from roll), the player is not bulldozing anything.
        if (!SprintStyle.isRoll()) {
            return;
        }
        try {
            Object world = GameRefs.worldOf(client);
            if (world == null || GameRefs.isFlying(player)) {
                return;
            }
            // A mount sits inside the same cube, so riding a horse while sprinting would otherwise
            // "hit" it on every tick.
            if (GameRefs.hasVehicle(player)) {
                return;
            }
            if (GameRefs.horizontalSpeed(player) < BUMP_MIN_SPEED) {
                return;
            }
            for (Object entity : GameRefs.entitiesAround(world, player, BUMP_RADIUS, BUMP_HEIGHT)) {
                if (entity == player || !GameRefs.isLiving(entity)) {
                    continue;
                }
                if (Sounds.onHit()) {
                    debug("hit -> " + Sounds.lastPlayed + " (total " + Sounds.playCount + ")");
                }
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * A jump, not just any way of leaving the ground.
     *
     * <p>The velocity test alone rejects a ledge but not a knockback, which throws the player up
     * with the same speed a jump does. So when the jump key can be read, it has to be held on the
     * very tick the feet leave the ground - which is true for a jump and false for being hit.</p>
     */
    private static boolean wantsJumpVoice(Object client, Object player) {
        try {
            if (GameRefs.isFlying(player)) {
                return false;
            }
            if (GameRefs.velocityY(player) <= JUMP_MIN_VELOCITY) {
                return false;
            }
        } catch (Throwable t) {
            return false;
        }
        if (Config.jumpKeyOnly && GameRefs.hasJumpKey() && !GameRefs.isJumpPressed(client)) {
            return false;
        }
        return true;
    }

    /**
     * Opens the settings screen on the key binding, or - when the binding could not be registered -
     * by polling the raw key from {@code open_key}.
     */
    private static void pollOpenKey(Object client) {
        boolean down;
        if (Keybinds.available()) {
            down = Keybinds.consume();
        } else {
            if (!GameRefs.hasScreenBindings() || Config.openKey <= 0) {
                return;
            }
            try {
                down = GameRefs.isKeyPressed(client, Config.openKey);
            } catch (Throwable t) {
                return;
            }
        }
        boolean rising = down && !openKeyDown;
        openKeyDown = down;
        if (rising && !GameRefs.hasScreenOpen(client)) {
            openSettings();
        }
    }

    /**
     * Loaded reflectively: if the screen class cannot link, the jump voices keep working instead
     * of dying with a NoClassDefFoundError.
     */
    private static void openSettings() {
        try {
            Class.forName("com.su.suvoice.ConfigScreen").getMethod("open").invoke(null);
        } catch (Throwable t) {
            log("config screen unavailable: " + t);
        }
    }

    /** Drops per-player state so a new world, respawn or login does not fire a false edge. */
    private static void resetPlayerTracking() {
        tracked = false;
        wasOnGround = false;
        wasSprinting = false;
        wasHealth = Float.NaN;
        rollPending = 0;
        Sounds.halt();
    }

    /**
     * Last resort when the fabric tick event cannot be registered: poll the client on a background
     * thread. Reading simple getters off-thread is safe enough for this purpose.
     */
    private static void startPolling() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(50L);
                } catch (InterruptedException e) {
                    return;
                }
                try {
                    Object client = GameRefs.newClient();
                    if (client != null) {
                        onClientTick(client);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "suvoice-poll");
        thread.setDaemon(true);
        thread.start();
    }

    static void log(String message) {
        System.out.println("[SuVoice] " + message);
    }

    /** Same sink, but silenced by the debug_log switch in the settings screen. */
    static void debug(String message) {
        if (Config.debugLog) {
            System.out.println("[SuVoice] " + message);
        }
    }
}
