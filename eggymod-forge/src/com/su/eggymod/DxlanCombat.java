package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Server-side (integrated server) resolution of the 蛋小蓝 (Devil Blue) abilities: each request
 * spawns one of the bomber prop entities for the casting player. All effects (damage, pull,
 * lifetime, sound hooks) live in the entities themselves.
 *
 * <ul>
 *   <li>{@link #REQ_CUBE} - 普攻 智能平板: spawns a {@code bomber:dxlan_cube} homing at the
 *       nearest creature within 20 blocks (nothing is spawned when no target is in range);</li>
 *   <li>{@link #REQ_GRAVITY} - 技能1 引力炸弹: spawns {@code bomber:dxlan_gravity};</li>
 *   <li>{@link #REQ_DETONATE} - detonates the player's live gravity bomb right away;</li>
 *   <li>{@link #REQ_LASER} - 技能2 高能激光: detonates a live gravity bomb, then spawns
 *       {@code bomber:dxlan_laser};</li>
 *   <li>{@link #REQ_STORM} - 技能3 头脑风暴: spawns {@code bomber:dxlan_storm}.</li>
 * </ul>
 */
public final class DxlanCombat {

    static final int REQ_CUBE = 1;
    static final int REQ_GRAVITY = 2;
    static final int REQ_DETONATE = 3;
    static final int REQ_LASER = 4;
    static final int REQ_STORM = 5;

    /** Max lock-on range of 智能平板 (blocks). */
    static final double CUBE_RANGE = 20.0;
    private static final long FALLBACK_AFTER_MS = 1500L;
    /** Guard against a stalled server queuing requests forever. */
    private static final int MAX_QUEUE = 64;

    private static final class Request {
        final int kind;
        final String uuid;
        final long at;

        Request(int kind, String uuid, long at) {
            this.kind = kind;
            this.uuid = uuid;
            this.at = at;
        }
    }

    private static final Object LOCK = new Object();
    private static final Queue<Request> QUEUE = new ArrayDeque<>();
    private static volatile long lastCubeAt;
    private static volatile long lastEventAt;
    private static final java.util.concurrent.atomic.AtomicBoolean FALLBACK_PENDING =
            new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean fallbackInUse;
    private static boolean errorLogged;

    private DxlanCombat() {
    }

    // ------------------------------------------------------------- client side

    static void request(int kind, int targetId, Object player, long now) {
        if (player == null) {
            return;
        }
        try {
            String uuid = GameRefs.uuidOf(player);
            synchronized (LOCK) {
                if (QUEUE.size() >= MAX_QUEUE) {
                    return;
                }
                QUEUE.add(new Request(kind, uuid, now));
            }
        } catch (Throwable t) {
            EggyMod.log("dxlan combat request failed: " + t);
        }
    }

    /** True while the player has a live gravity bomb on the field. */
    static boolean gravityExists(Object player) {
        if (player == null) {
            return false;
        }
        try {
            String uuid = GameRefs.uuidOf(player);
            ClassLoader loader = DxlanCombat.class.getClassLoader();
            Class<?> c = Class.forName("com.su.bomber.GravityBombEntity", false, loader);
            Method m = c.getMethod("existsFor", String.class);
            return Boolean.TRUE.equals(m.invoke(null, uuid));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Time (ms) the last 数码魔方 was actually spawned for any player. */
    static long lastCubeAt() {
        return lastCubeAt;
    }

    static void clear() {
        synchronized (LOCK) {
            QUEUE.clear();
        }
    }

    static void onServerTick(Object server) {
        lastEventAt = System.currentTimeMillis();
        runTick(server);
    }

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
            EggyMod.log("server tick event is silent, driving dxlan combat from the client");
        }
    }

    // ------------------------------------------------------------- server side

    private static void runTick(Object server) {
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
        if (requests == null) {
            return;
        }
        for (Request r : requests) {
            try {
                Object caster = findPlayer(players, r.uuid);
                if (caster == null) {
                    continue;
                }
                handle(caster, r.uuid, r.kind);
            } catch (Throwable t) {
                if (!errorLogged) {
                    errorLogged = true;
                    EggyMod.log("dxlan combat failed: " + t);
                }
            }
        }
    }

    private static void handle(Object player, String uuid, int kind) throws Exception {
        Object world = GameRefs.getWorld(player);
        if (world == null) {
            return;
        }
        switch (kind) {
            case REQ_CUBE: {
                Object target = nearestTarget(world, player);
                if (target == null) {
                    return;
                }
                if (spawnCube(world, player, target)) {
                    lastCubeAt = System.currentTimeMillis();
                    DxheiHooksBridge.sound("dxlan_cube_fire");
                }
                break;
            }
            case REQ_GRAVITY:
                spawnProp(world, player, "GravityBombEntity");
                break;
            case REQ_DETONATE:
                detonateOwnedBy(uuid);
                break;
            case REQ_LASER: {
                detonateOwnedBy(uuid);
                if (spawnProp(world, player, "DxlanLaserEntity")) {
                    DxheiHooksBridge.sound("dxlan_laser_hit");
                }
                break;
            }
            case REQ_STORM:
                spawnProp(world, player, "DxlanStormEntity");
                break;
            default:
                break;
        }
    }

    private static boolean detonateOwnedBy(String uuid) {
        try {
            ClassLoader loader = DxlanCombat.class.getClassLoader();
            Class<?> c = Class.forName("com.su.bomber.GravityBombEntity", false, loader);
            Method m = c.getMethod("detonateOwnedBy", String.class);
            return Boolean.TRUE.equals(m.invoke(null, uuid));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Nearest living creature within {@link #CUBE_RANGE} of the caster, or null. */
    private static Object nearestTarget(Object world, Object caster) throws Exception {
        double px = GameRefs.getX(caster);
        double py = GameRefs.getY(caster);
        double pz = GameRefs.getZ(caster);
        double r = CUBE_RANGE;
        Object box = GameRefs.newBox(px - r, py - r, pz - r, px + r, py + r, pz + r);
        String casterUuid = GameRefs.uuidOf(caster);
        Object best = null;
        double bestSq = Double.MAX_VALUE;
        for (Object entity : GameRefs.getOtherEntities(world, caster, box)) {
            if (!isTargetable(caster, entity)) {
                continue;
            }
            if (entity.getClass().getSimpleName().contains("ArmorStand")) {
                continue;
            }
            String eu = GameRefs.uuidOf(entity);
            if (casterUuid != null && casterUuid.equals(eu)) {
                continue;
            }
            double ex = GameRefs.getX(entity);
            double ey = GameRefs.getY(entity) + GameRefs.entityHeight(entity) * 0.5;
            double ez = GameRefs.getZ(entity);
            double dx = ex - px;
            double dy = ey - (py + 1.0);
            double dz = ez - pz;
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= r * r && d < bestSq) {
                bestSq = d;
                best = entity;
            }
        }
        return best;
    }

    private static boolean isTargetable(Object caster, Object entity) {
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
            return true;
        } catch (Throwable t) {
            return false;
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

    /** Spawns one of the bomber prop entities (compiled separately) through reflection. */
    private static boolean spawnProp(Object world, Object player, String simpleName) throws Exception {
        if (world == null || player == null) {
            return false;
        }
        ClassLoader loader = DxlanCombat.class.getClassLoader();
        Class<?> entityClass = Class.forName("com.su.bomber." + simpleName, false, loader);
        Class<?> worldClass = Class.forName("net.minecraft.world.level.Level", false, loader);
        Class<?> livingClass = Class.forName("net.minecraft.world.entity.LivingEntity", false, loader);
        Constructor<?> ctor = entityClass.getConstructor(worldClass, livingClass);
        Object entity = ctor.newInstance(world, player);
        Class<?> entityBase = Class.forName("net.minecraft.world.entity.Entity", false, loader);
        Object spawnResult = world.getClass().getMethod("m_7967_", entityBase).invoke(world, entity);
        EggyMod.debug("dxlan spawned " + simpleName + " -> " + spawnResult);
        return spawnResult != null;
    }

    /** Spawns the homing cube with the locked target baked in. */
    private static boolean spawnCube(Object world, Object player, Object target) throws Exception {
        if (world == null || player == null || target == null) {
            return false;
        }
        ClassLoader loader = DxlanCombat.class.getClassLoader();
        Class<?> entityClass = Class.forName("com.su.bomber.DxlanCubeEntity", false, loader);
        Class<?> worldClass = Class.forName("net.minecraft.world.level.Level", false, loader);
        Class<?> livingClass = Class.forName("net.minecraft.world.entity.LivingEntity", false, loader);
        Class<?> entityBase = Class.forName("net.minecraft.world.entity.Entity", false, loader);
        Constructor<?> ctor = entityClass.getConstructor(worldClass, livingClass, entityBase);
        Object entity = ctor.newInstance(world, player, target);
        Object spawnResult = world.getClass().getMethod("m_7967_", entityBase).invoke(world, entity);
        EggyMod.debug("dxlan spawned cube -> " + spawnResult);
        return spawnResult != null;
    }

    /** Tiny reflective bridge to the bomber sound hook (compiled separately from eggymod). */
    private static final class DxheiHooksBridge {
        private static boolean bound;
        private static Method mSound;

        static void sound(String key) {
            try {
                if (!bound) {
                    bound = true;
                    Class<?> hooks = Class.forName("com.su.bomber.DxheiHooks");
                    mSound = hooks.getMethod("sound", String.class);
                }
                if (mSound != null) {
                    mSound.invoke(null, key);
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
