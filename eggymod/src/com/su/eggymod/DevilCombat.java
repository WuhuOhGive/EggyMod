package com.su.eggymod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Server-side (integrated server) resolution of the 魔鬼蛋 (Devil Egg) abilities.
 *
 * <p>The client ({@link DevilEgg}) decides when an ability starts, plays the matching voice and
 * drives the local player's own movement (dash / cannon recoil); every bit of damage, knockback
 * and target pinning happens here on the server thread so it obeys vanilla rules (death, drops,
 * credit) and can never touch the caster:
 * <ul>
 *   <li>{@link #REQ_HOOK} - 267 ms later: everything living in a ~2.8 block front arc takes
 *       100% physical attack and a small shove;</li>
 *   <li>{@link #REQ_DASH} - during the 467 ms dash: each creature passed (1.45 block sweep)
 *       takes 10 + 60% physical attack once and is thrown along the dash direction;</li>
 *   <li>{@link #REQ_THROW} - holds the chosen target in front of the caster for 467 ms, slams it
 *       to the ground 1 block ahead for 10 + 75% physical attack, and pins it there until
 *       1000 ms have passed;</li>
 *   <li>{@link #REQ_CANNON} - 667 ms later: 25 + 135% physical attack and a ~2 block knock
 *       away from a sphere 1 block ahead (radius 3) plus the explosion particles and boom.</li>
 * </ul>
 * Every successful hit on a creature plays the 击中 effect once.
 *
 * <p>Requests are produced on the client thread and resolved against the matching
 * {@code ServerPlayerEntity} found by UUID, so nothing here assumes the two halves share a
 * player object. When the fabric server tick event never arrives the client queues the same
 * work through the server task queue (same fallback as rolling combat).</p>
 */
final class DevilCombat {

    static final int REQ_HOOK = 1;
    static final int REQ_DASH = 2;
    static final int REQ_THROW = 3;
    static final int REQ_CANNON = 4;

    /** How long without a server tick before the client starts driving combat itself. */
    private static final long FALLBACK_AFTER_MS = 1500L;

    private static final class Request {
        final int kind;
        final int targetId;
        final String uuid;
        final double x;
        final double y;
        final double z;
        final float yaw;
        final long startAt;

        Request(int kind, int targetId, String uuid, double x, double y, double z, float yaw,
                long startAt) {
            this.kind = kind;
            this.targetId = targetId;
            this.uuid = uuid;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.startAt = startAt;
        }
    }

    private static final class Active {
        final int kind;
        final long startAt;
        final long endAt;
        final double dirX;
        final double dirZ;
        final int targetId;
        final Set<Integer> hit = new HashSet<>();
        boolean fired;
        boolean slammed;

        Active(int kind, long startAt, long endAt, double dirX, double dirZ, int targetId) {
            this.kind = kind;
            this.startAt = startAt;
            this.endAt = endAt;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.targetId = targetId;
        }
    }

    private static final Object LOCK = new Object();
    private static final Queue<Request> QUEUE = new ArrayDeque<>();
    private static final Map<String, Active> ACTIVE = new HashMap<>();

    private static volatile long lastEventAt;
    private static final AtomicBoolean FALLBACK_PENDING = new AtomicBoolean();
    private static boolean fallbackInUse;
    private static boolean errorLogged;

    private DevilCombat() {
    }

    // ------------------------------------------------------------- client side

    /** Queues one ability for the integrated server; called on the client tick it starts. */
    static void request(int kind, int targetId, Object player, long now) {
        if (player == null) {
            return;
        }
        try {
            String uuid = GameRefs.uuidOf(player);
            double x = GameRefs.getX(player);
            double y = GameRefs.getY(player);
            double z = GameRefs.getZ(player);
            float yaw = GameRefs.getYaw(player);
            synchronized (LOCK) {
                QUEUE.add(new Request(kind, targetId, uuid, x, y, z, yaw, now));
            }
        } catch (Throwable t) {
            EggyMod.log("devil combat request failed: " + t);
        }
    }

    /** Drops every pending request and running ability (left devil mode / world unloaded). */
    static void clear() {
        synchronized (LOCK) {
            QUEUE.clear();
            ACTIVE.clear();
        }
    }

    /** Entry point of the fabric server tick event. */
    static void onServerTick(Object server) {
        lastEventAt = System.currentTimeMillis();
        runTick(server);
    }

    /** Fallback when the fabric event is unavailable: queue the tick on the server thread. */
    static void driveFromClient(Object client) {
        if (System.currentTimeMillis() - lastEventAt < FALLBACK_AFTER_MS) {
            fallbackInUse = false;
            return;
        }
        if (!FALLBACK_PENDING.compareAndSet(false, true)) {
            return;
        }
        Object server = GameRefs.serverOf(client);
        boolean queued = server != null && GameRefs.submitToServer(server, () -> {
            FALLBACK_PENDING.set(false);
            runTick(server);
        });
        if (!queued) {
            FALLBACK_PENDING.set(false);
            return;
        }
        if (!fallbackInUse) {
            fallbackInUse = true;
            EggyMod.log("server tick event is silent, driving devil combat from the client");
        }
    }

    // ------------------------------------------------------------- server side

    private static void runTick(Object server) {
        long now = System.currentTimeMillis();
        List<?> players = GameRefs.getPlayerList(server);
        if (players.isEmpty()) {
            return;
        }

        List<Request> requests = null;
        synchronized (LOCK) {
            if (!QUEUE.isEmpty()) {
                requests = new ArrayList<>(QUEUE);
                QUEUE.clear();
            }
        }
        if (requests != null) {
            for (Request r : requests) {
                Object caster = findPlayer(players, r.uuid);
                if (caster == null) {
                    continue;
                }
                double rad = Math.toRadians(r.yaw);
                double dx = -Math.sin(rad);
                double dz = Math.cos(rad);
                long endAt;
                switch (r.kind) {
                    case REQ_HOOK:
                        endAt = r.startAt + DevilEgg.HOOK_MS;
                        break;
                    case REQ_DASH:
                        endAt = r.startAt + DevilEgg.DASH_MS;
                        break;
                    case REQ_THROW:
                        endAt = r.startAt + DevilEgg.THROW_MS;
                        break;
                    case REQ_CANNON:
                        endAt = r.startAt + DevilEgg.CANNON_MS;
                        break;
                    default:
                        continue;
                }
                Active a = new Active(r.kind, r.startAt, endAt, dx, dz, r.targetId);
                synchronized (LOCK) {
                    ACTIVE.put(r.uuid, a);
                }
            }
        }

        List<Map.Entry<String, Active>> snapshot;
        synchronized (LOCK) {
            if (ACTIVE.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(ACTIVE.entrySet());
        }
        for (Map.Entry<String, Active> entry : snapshot) {
            String uuid = entry.getKey();
            Active a = entry.getValue();
            Object player = findPlayer(players, uuid);
            boolean done = player == null || now > a.endAt + 250L;
            if (!done) {
                try {
                    tickActive(player, a, now);
                } catch (Throwable t) {
                    if (!errorLogged) {
                        errorLogged = true;
                        EggyMod.log("devil combat tick failed: " + t);
                    }
                    done = true;
                }
            }
            if (done) {
                synchronized (LOCK) {
                    ACTIVE.remove(uuid);
                }
            }
        }
    }

    private static Object findPlayer(List<?> players, String uuid) {
        for (Object p : players) {
            if (!GameRefs.isServerPlayer(p)) {
                continue;
            }
            try {
                if (uuid.equals(GameRefs.uuidOf(p))) {
                    return p;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void tickActive(Object player, Active a, long now) throws Exception {
        switch (a.kind) {
            case REQ_HOOK:
                tickHook(player, a, now);
                break;
            case REQ_DASH:
                tickDash(player, a, now);
                break;
            case REQ_THROW:
                tickThrow(player, a, now);
                break;
            case REQ_CANNON:
                tickCannon(player, a, now);
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------- abilities

    /** 右勾拳: short front arc, one hit per creature. */
    private static void tickHook(Object player, Active a, long now) throws Exception {
        if (a.fired || now < a.startAt + DevilEgg.HOOK_DAMAGE_MS) {
            return;
        }
        a.fired = true;
        Object world = GameRefs.getWorld(player);
        double px = GameRefs.getX(player);
        double py = GameRefs.getY(player);
        double pz = GameRefs.getZ(player);
        float yaw = GameRefs.getYaw(player);
        double fx = -Math.sin(Math.toRadians(yaw));
        double fz = Math.cos(Math.toRadians(yaw));
        double reach = 3.4;
        Object box = GameRefs.newBox(px - reach, py - 0.8, pz - reach,
                px + reach, py + 2.8, pz + reach);
        for (Object entity : GameRefs.getOtherEntities(world, player, box)) {
            if (!isTarget(player, entity)) {
                continue;
            }
            double dx = GameRefs.getX(entity) - px;
            double dz = GameRefs.getZ(entity) - pz;
            double dist = Math.hypot(dx, dz);
            if (dist > reach) {
                continue;
            }
            if (dist > 0.15 && (dx * fx + dz * fz) < dist * 0.45) {
                continue;
            }
            double dy = GameRefs.getY(entity) - py;
            if (dy < -1.2 || dy > 2.8) {
                continue;
            }
            hurt(world, player, entity, 0.0F, DevilEgg.HOOK_RATIO, true,
                    0.22, fx, fz, 0.10);
        }
    }

    /** 技能1 冲刺: sweep along the path, each creature hit once. */
    private static void tickDash(Object player, Active a, long now) throws Exception {
        if (now > a.startAt + DevilEgg.DASH_MS) {
            return;
        }
        Object world = GameRefs.getWorld(player);
        double px = GameRefs.getX(player);
        double py = GameRefs.getY(player);
        double pz = GameRefs.getZ(player);
        double r = 1.45;
        Object box = GameRefs.newBox(px - r, py - 0.3, pz - r, px + r, py + 2.6, pz + r);
        for (Object entity : GameRefs.getOtherEntities(world, player, box)) {
            if (!isTarget(player, entity)) {
                continue;
            }
            int id = GameRefs.entityId(entity);
            if (a.hit.contains(id)) {
                continue;
            }
            double dx = GameRefs.getX(entity) - px;
            double dz = GameRefs.getZ(entity) - pz;
            double dist = Math.hypot(dx, dz);
            if (dist > 1.55) {
                continue;
            }
            double dy = GameRefs.getY(entity) - py;
            if (dy < -1.4 || dy > 2.6) {
                continue;
            }
            a.hit.add(id);
            double nx = dist > 1e-3 ? dx / dist : a.dirX;
            double nz = dist > 1e-3 ? dz / dist : a.dirZ;
            double kx = a.dirX * 0.75 + nx * 0.25;
            double kz = a.dirZ * 0.75 + nz * 0.25;
            double kl = Math.hypot(kx, kz);
            if (kl < 1e-3) {
                kx = a.dirX;
                kz = a.dirZ;
                kl = 1.0;
            }
            hurt(world, player, entity, DevilEgg.DASH_FLAT, DevilEgg.DASH_RATIO, false,
                    0.5, kx / kl, kz / kl, 0.26);
        }
    }

    /** 技能2 过肩摔: carry the target in front, slam it down 1 block ahead, pin briefly. */
    private static void tickThrow(Object player, Active a, long now) throws Exception {
        Object world = GameRefs.getWorld(player);
        Object target = GameRefs.entityById(world, a.targetId);
        if (target == null || !isTarget(player, target)) {
            return;
        }
        double px = GameRefs.getX(player);
        double py = GameRefs.getY(player);
        double pz = GameRefs.getZ(player);
        float yaw = GameRefs.getYaw(player);
        double fx = -Math.sin(Math.toRadians(yaw));
        double fz = Math.cos(Math.toRadians(yaw));
        long landAt = a.startAt + DevilEgg.THROW_LAND_MS;
        long releaseAt = a.startAt + DevilEgg.THROW_RELEASE_MS;
        if (now < landAt) {
            double t = Math.max(0.0, Math.min(1.0,
                    (now - a.startAt) / (double) DevilEgg.THROW_LAND_MS));
            double lift = 0.85 + 0.45 * t;
            pin(target, px + fx * 0.9, py + lift, pz + fz * 0.9);
            return;
        }
        double landX = px + fx * DevilEgg.THROW_LAND_DISTANCE;
        double landZ = pz + fz * DevilEgg.THROW_LAND_DISTANCE;
        if (!a.slammed) {
            a.slammed = true;
            pin(target, landX, py, landZ);
            hurt(world, player, target, DevilEgg.THROW_FLAT, DevilEgg.THROW_RATIO, false,
                    0.0, 0.0, 0.0, 0.0);
            return;
        }
        if (now < releaseAt) {
            pin(target, landX, py, landZ);
        }
    }

    /** 技能3 炮拳: delayed blast 1 block ahead, radius 3. */
    private static void tickCannon(Object player, Active a, long now) throws Exception {
        if (a.fired || now < a.startAt + DevilEgg.CANNON_BLAST_MS) {
            return;
        }
        a.fired = true;
        Object world = GameRefs.getWorld(player);
        double px = GameRefs.getX(player);
        double py = GameRefs.getY(player);
        double pz = GameRefs.getZ(player);
        float yaw = GameRefs.getYaw(player);
        double fx = -Math.sin(Math.toRadians(yaw));
        double fz = Math.cos(Math.toRadians(yaw));
        double cx = px + fx * DevilEgg.CANNON_DISTANCE;
        double cy = py + DevilEgg.CANNON_HEIGHT;
        double cz = pz + fz * DevilEgg.CANNON_DISTANCE;
        double radius = DevilEgg.CANNON_RADIUS;
        Object box = GameRefs.newBox(cx - radius - 0.6, cy - radius - 0.6, cz - radius - 0.6,
                cx + radius + 0.6, cy + radius + 0.6, cz + radius + 0.6);
        for (Object entity : GameRefs.getOtherEntities(world, player, box)) {
            if (!isTarget(player, entity)) {
                continue;
            }
            double ex = GameRefs.getX(entity);
            double ey = GameRefs.getY(entity) + GameRefs.entityHeight(entity) * 0.5;
            double ez = GameRefs.getZ(entity);
            double dx = ex - cx;
            double dy = ey - cy;
            double dz = ez - cz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > radius + 0.35) {
                continue;
            }
            double h = Math.hypot(dx, dz);
            double nx = h > 1e-3 ? dx / h : fx;
            double nz = h > 1e-3 ? dz / h : fz;
            hurt(world, player, entity, DevilEgg.CANNON_FLAT, DevilEgg.CANNON_RATIO, false,
                    0.45, nx, nz, 0.30);
        }
        GameRefs.explosionFx(world, cx, cy, cz);
    }

    // ------------------------------------------------------------- helpers

    private static void pin(Object entity, double x, double y, double z) throws Exception {
        GameRefs.setPos(entity, x, y, z);
        GameRefs.setVelocity(entity, 0.0, 0.0, 0.0);
    }

    /**
     * Deals {@code flat + ratio * physical attack} to one creature with the caster as the
     * attacker; on success shoves it with the velocity
     * {@code (dirX * knockSpeed, up, dirZ * knockSpeed)} when {@code knockSpeed} is positive and
     * plays the 击中 effect. The caster is never a valid target.
     */
    private static void hurt(Object world, Object player, Object target, float flat, float ratio,
                             boolean basic, double knockSpeed, double dirX, double dirZ,
                             double up) {
        try {
            float amount = CardState.skillDamage(player, flat, ratio, basic);
            Object source = GameRefs.playerAttackSource(world, player);
            boolean ok = GameRefs.hurtEntity(target, source, amount);
            if (!ok) {
                return;
            }
            if (knockSpeed > 0.0) {
                GameRefs.setVelocity(target, dirX * knockSpeed, up, dirZ * knockSpeed);
            }
            DevilSounds.playHit();
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                EggyMod.log("devil damage failed: " + t);
            }
        }
    }

    /** Living, hittable, not removed/dead/spectator, and never the caster itself. */
    private static boolean isTarget(Object caster, Object entity) {
        if (entity == null || entity == caster) {
            return false;
        }
        try {
            if (!GameRefs.isLiving(entity)) {
                return false;
            }
            if (GameRefs.isRemoved(entity) || !GameRefs.isAliveEntity(entity)
                    || GameRefs.isDeadLiving(entity) || GameRefs.isSpectator(entity)) {
                return false;
            }
            String cu = GameRefs.uuidOf(caster);
            String eu = GameRefs.uuidOf(entity);
            return cu != null && !cu.equals(eu);
        } catch (Throwable t) {
            return false;
        }
    }
}
