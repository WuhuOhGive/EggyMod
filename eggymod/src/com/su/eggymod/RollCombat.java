package com.su.eggymod;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The rolling half of the mod, running on the integrated server.
 *
 * <p>While a player is rolling (sprinting on the ground and the sprint animation is the roll),
 * every living entity inside a box the size of the egg model is knocked away - never damaged -
 * and the player is kept on full invulnerability frames so mobs cannot hurt them. Each entity
 * bumped also plays one of the hurt samples. The moment the sprint animation is a plain run, none
 * of this happens.</p>
 *
 * <p>Normally the fabric server tick event drives this. If that event never arrives (a mixin
 * conflict, or an api build without lifecycle events), the client tick spots the silence and
 * queues the same work onto the server thread, so the behaviour does not depend on the event.</p>
 *
 * <p>Client-side mods cannot change a remote server, so this only works in single player (the
 * integrated server runs in the same process).</p>
 */
public final class RollCombat {

    /** How long without a server tick before the client starts driving the combat itself. */
    private static final long FALLBACK_AFTER_MS = 1500L;

    private static final Map<Object, double[]> LAST_POS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, Long> LAST_HIT = Collections.synchronizedMap(new WeakHashMap<>());

    private static volatile long lastEventAt;
    private static final java.util.concurrent.atomic.AtomicBoolean PENDING =
            new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean announced;
    private static boolean fallbackInUse;
    private static long lastReportAt;
    private static int reports;
    /** Side used for an entity sitting dead centre in front, so a row of mobs fans out. */
    private static int lastSide = 1;

    private RollCombat() {
    }

    /** Entry point of the fabric event. */
    public static void onServerTick(Object server) {
        lastEventAt = System.currentTimeMillis();
        runTick(server);
    }

    /**
     * Called from the client tick. Does nothing while the real event is arriving; otherwise it
     * hands the tick to the server thread through the server's own task queue.
     */
    public static void driveFromClient(Object client) {
        if (System.currentTimeMillis() - lastEventAt < FALLBACK_AFTER_MS) {
            fallbackInUse = false;
            return;
        }
        // One queued task at a time: while the game is paused the server does not drain its
        // queue, and without this guard a long pause would leave thousands of tasks behind.
        if (!PENDING.compareAndSet(false, true)) {
            return;
        }
        Object server = GameRefs.serverOf(client);
        boolean queued = server != null && GameRefs.submitToServer(server, () -> {
            PENDING.set(false);
            runTick(server);
        });
        if (!queued) {
            PENDING.set(false);
            return;
        }
        if (!fallbackInUse) {
            fallbackInUse = true;
            EggyMod.log("server tick event is silent, driving rolling combat from the client");
        }
    }

    private static void runTick(Object server) {
        long now = System.currentTimeMillis();
        if (!Config.rollCombat || !GameRefs.hasServerBindings() || !SprintStyle.isRoll()) {
            if (!announced) {
                announced = true;
                EggyMod.log("combat idle: roll_combat=" + Config.rollCombat
                        + " bound=" + GameRefs.hasServerBindings()
                        + " roll=" + SprintStyle.isRoll());
            }
            return;
        }
        List<?> players = GameRefs.getPlayerList(server);
        if (!announced) {
            announced = true;
            EggyMod.debug("combat live: players=" + players.size());
        }
        for (Object player : players) {
            if (!GameRefs.isServerPlayer(player)) {
                continue;
            }
            if (!isRolling(player)) {
                continue;
            }
            if (Config.rollImmune) {
                GameRefs.setInvulnerableFrames(player, Config.rollInvulnerableFrames);
            }
            int[] counts = new int[2];
            int hits = knockAway(player, now, counts);
            report(counts, hits, player, now);
        }
    }

    /** A few lines per session, enough to tell what the server side is actually seeing. */
    private static void report(int[] counts, int hits, Object player, long now) {
        if (reports >= 5 || now - lastReportAt < 1000L) {
            return;
        }
        reports++;
        lastReportAt = now;
        EggyMod.debug("rolling: nearby=" + counts[0] + " living=" + counts[1]
                + " hits=" + hits + " regen=" + GameRefs.invulnerableFrames(player));
    }

    /** Same rule as the audio: sprinting, on the ground, actually moving. */
    private static boolean isRolling(Object player) {
        try {
            // A gun being aimed / reloaded / drawn cancels the sprint in TACZ. Until that lands
            // the player still reads as sprinting here, which would fire one last knockback and
            // one last immunity window - stand down while the gun is busy.
            if (TaczCompat.blocksRoll(player)) {
                LAST_POS.remove(player);
                return false;
            }
            if (!GameRefs.isSprinting(player) || !GameRefs.isOnGround(player)) {
                LAST_POS.remove(player);
                return false;
            }
            double x = GameRefs.getX(player);
            double z = GameRefs.getZ(player);
            double[] last = LAST_POS.get(player);
            if (last == null) {
                // x, z, heading x, heading z
                LAST_POS.put(player, new double[]{x, z, 0.0, 0.0});
                return true;
            }
            double stepX = x - last[0];
            double stepZ = z - last[1];
            double step = Math.hypot(stepX, stepZ);
            if (step > 1e-4) {
                // The direction actually travelled beats the look direction: strafing and mouse
                // turns keep the roll going where the legs do, and a stuck roll keeps its heading.
                last[2] = stepX / step;
                last[3] = stepZ / step;
            }
            last[0] = x;
            last[1] = z;
            return step >= Config.minStep;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Where a bumped entity should fly: forward of the roll and off to one side, never straight
     * back through the player. {@code radial} is the unit vector from the player to the entity.
     */
    private static double[] throwDirection(Object player, double radialX, double radialZ) {
        double headX;
        double headZ;
        double[] state = LAST_POS.get(player);
        if (state != null && (state[2] != 0.0 || state[3] != 0.0)) {
            headX = state[2];
            headZ = state[3];
        } else {
            try {
                double rad = Math.toRadians(GameRefs.getYaw(player));
                headX = -Math.sin(rad);
                headZ = Math.cos(rad);
            } catch (Throwable t) {
                headX = radialX;
                headZ = radialZ;
            }
        }
        // Right hand of the heading, with +X east and +Z south.
        double rightX = -headZ;
        double rightZ = headX;

        double lateral = radialX * rightX + radialZ * rightZ;
        double ahead = radialX * headX + radialZ * headZ;
        int side;
        if (Math.abs(lateral) > 0.12) {
            side = lateral > 0 ? 1 : -1;
        } else {
            side = -lastSide;
        }
        lastSide = side;

        // Directly behind, fanning "forward" would drag the entity through the player; push it
        // away along the line between the two instead, keeping the sideways cant.
        double baseX = ahead < -0.2 ? radialX : headX;
        double baseZ = ahead < -0.2 ? radialZ : headZ;

        double spread = Math.toRadians(Config.knockbackSpreadDegrees);
        double dirX = baseX * Math.cos(spread) + rightX * side * Math.sin(spread);
        double dirZ = baseZ * Math.cos(spread) + rightZ * side * Math.sin(spread);
        double n = Math.hypot(dirX, dirZ);
        if (n < 1e-6) {
            return new double[]{headX, headZ};
        }
        return new double[]{dirX / n, dirZ / n};
    }

    /** Knocks away everything living in the box; returns how many were actually bumped. */
    private static int knockAway(Object player, long now, int[] counts) {
        int hits = 0;
        try {
            double x = GameRefs.getX(player);
            double y = GameRefs.getY(player);
            double z = GameRefs.getZ(player);
            double r = Math.max(0.1, Config.hitRadius);
            Object box = GameRefs.newBox(x - r, y - 0.1, z - r, x + r, y + Config.hitHeight, z + r);
            Object world = GameRefs.getWorld(player);

            for (Object entity : GameRefs.getOtherEntities(world, player, box)) {
                counts[0]++;
                if (entity == player || !GameRefs.isLiving(entity)) {
                    continue;
                }
                counts[1]++;
                Long last = LAST_HIT.get(entity);
                if (last != null && now - last < Config.knockbackCooldownMs) {
                    continue;
                }
                double dx = GameRefs.getX(entity) - x;
                double dz = GameRefs.getZ(entity) - z;
                double length = Math.hypot(dx, dz);
                if (length < 1e-4) {
                    dx = 0.0;
                    dz = 1.0;
                    length = 1.0;
                }
                LAST_HIT.put(entity, now);
                // takeKnockback() subtracts the impulse from the entity's velocity, so the vector
                // handed over is the opposite of the direction it will fly in.
                double[] dir = throwDirection(player, dx / length, dz / length);
                GameRefs.knockback(entity, Config.knockbackStrength, -dir[0], -dir[1]);
                hits++;
                // One sample per entity bumped, on the same tick. No extra cooldown: a group
                // hit at once gives one sound each. The samples live in the client JVM, which
                // is the same process as the integrated server.
                if (Config.hitSound) {
                    Sounds.playHit();
                }
            }
        } catch (Throwable t) {
            if (reports < 5) {
                EggyMod.log("rolling combat failed: " + t);
            }
        }
        return hits;
    }
}
