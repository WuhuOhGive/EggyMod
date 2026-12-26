package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Server-side (integrated server) resolution of the 蛋小黑 (Devil Black) abilities.
 *
 * <ul>
 *   <li>{@link #REQ_STRIKE} - 300 ms later: 100% physical attack + small shove in a short front
 *       arc (普攻);</li>
 *   <li>{@link #REQ_ENHANCE} - 350 ms later: 10 + 155% physical attack in the arc plus a 3-block
 *       knockback burst around the impact point;</li>
 *   <li>{@link #REQ_THROW} - 250 ms later spawns a {@code bomber:xianyu} projectile
 *       (10 + 100% physical attack);</li>
 *   <li>{@link #REQ_BOX} - 200 ms later spawns a {@code bomber:jingxiahezi} box (2 s control);</li>
 *   <li>{@link #REQ_INVIS_START} / {@link #REQ_INVIS_END} - tracks the 10 s invisibility window:
 *       while it runs every mob near the player loses its attack target each tick and
 *       {@code MobVisibilityCache.canSee} is masked to false (see the mixin), so no creature
 *       can see or attack the player; the player also gets +30% movement speed.</li>
 * </ul>
 */
public final class DxheiCombat {

    static final int REQ_STRIKE = 1;
    static final int REQ_ENHANCE = 2;
    static final int REQ_THROW = 3;
    static final int REQ_BOX = 4;
    static final int REQ_INVIS_START = 5;
    static final int REQ_INVIS_END = 6;

    private static final long FALLBACK_AFTER_MS = 1500L;
    /** uuid of the +30% movement speed modifier applied while invisible. */
    private static final UUID INVIS_SPEED_ID = UUID.fromString("7b1f0e52-9a44-4d3e-9c61-2f5a8d0e4b11");
    /** player uuids that may still carry the invisibility speed modifier. */
    private static final Set<String> SPEED_ON = new HashSet<>();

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
        boolean fired;

        Active(int kind, long startAt, long endAt, double dirX, double dirZ) {
            this.kind = kind;
            this.startAt = startAt;
            this.endAt = endAt;
            this.dirX = dirX;
            this.dirZ = dirZ;
        }
    }

    private static final Object LOCK = new Object();
    private static final Queue<Request> QUEUE = new ArrayDeque<>();
    private static final Map<String, Active> ACTIVE = new HashMap<>();
    /** uuid -> time (ms) the invisibility window ends. */
    private static final Map<String, Long> INVIS = new HashMap<>();
    private static volatile String ownUuid = "";

    private static volatile long lastEventAt;
    private static final AtomicBoolean FALLBACK_PENDING = new AtomicBoolean();
    private static boolean fallbackInUse;
    private static boolean errorLogged;

    private DxheiCombat() {
    }

    // ------------------------------------------------------------- client side

    static void request(int kind, int targetId, Object player, long now) {
        if (player == null) {
            return;
        }
        try {
            String uuid = GameRefs.uuidOf(player);
            ownUuid = uuid;
            double x = GameRefs.getX(player);
            double y = GameRefs.getY(player);
            double z = GameRefs.getZ(player);
            float yaw = GameRefs.getYaw(player);
            synchronized (LOCK) {
                QUEUE.add(new Request(kind, targetId, uuid, x, y, z, yaw, now));
            }
        } catch (Throwable t) {
            EggyMod.log("dxhei combat request failed: " + t);
        }
    }

    /** Client asks the server to drop the local player's invisibility right away. */
    static void requestEndInvis() {
        String uuid = ownUuid;
        if (uuid == null || uuid.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            QUEUE.add(new Request(REQ_INVIS_END, 0, uuid, 0, 0, 0, 0f, System.currentTimeMillis()));
        }
    }

    static void clear() {
        synchronized (LOCK) {
            QUEUE.clear();
            ACTIVE.clear();
            INVIS.clear();
        }
    }

    /**
     * True when the given entity is an invisible 蛋小黑 player. Called from the mob visibility
     * mixin on both sides; the map is keyed by player UUID so it works for the local player's
     * integrated server entity.
     */
    public static boolean isHiddenEntity(Object entity) {
        if (entity == null) {
            return false;
        }
        try {
            String uuid = GameRefs.uuidOf(entity);
            if (uuid == null || uuid.isEmpty()) {
                return false;
            }
            long now = System.currentTimeMillis();
            synchronized (LOCK) {
                Long until = INVIS.get(uuid);
                return until != null && until > now;
            }
        } catch (Throwable t) {
            return false;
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
            EggyMod.log("server tick event is silent, driving dxhei combat from the client");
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
                if (r.kind == REQ_INVIS_START) {
                    synchronized (LOCK) {
                        INVIS.put(r.uuid, r.startAt + DxheiEgg.INVIS_DURATION_MS);
                        SPEED_ON.add(r.uuid);
                    }
                    applyInvisSpeed(findPlayer(players, r.uuid), true);
                    continue;
                }
                if (r.kind == REQ_INVIS_END) {
                    synchronized (LOCK) {
                        INVIS.remove(r.uuid);
                    }
                    continue;
                }
                Object caster = findPlayer(players, r.uuid);
                if (caster == null) {
                    continue;
                }
                double rad = Math.toRadians(r.yaw);
                double dx = -Math.sin(rad);
                double dz = Math.cos(rad);
                long endAt;
                switch (r.kind) {
                    case REQ_STRIKE:
                        endAt = r.startAt + DxheiEgg.ATTACK_MS;
                        break;
                    case REQ_ENHANCE:
                        endAt = r.startAt + DxheiEgg.ENHANCE_MS;
                        break;
                    case REQ_THROW:
                        endAt = r.startAt + DxheiEgg.THROW_MS;
                        break;
                    case REQ_BOX:
                        endAt = r.startAt + DxheiEgg.BOX_MS;
                        break;
                    default:
                        continue;
                }
                Active a = new Active(r.kind, r.startAt, endAt, dx, dz);
                synchronized (LOCK) {
                    ACTIVE.put(r.uuid, a);
                }
            }
        }

        tickInvis(players, now);
        cleanupInvisSpeed(players);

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
                        EggyMod.log("dxhei combat tick failed: " + t);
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

    private static void tickInvis(List<?> players, long now) {
        Map<String, Long> alive;
        synchronized (LOCK) {
            INVIS.entrySet().removeIf(e -> e.getValue() <= now);
            if (INVIS.isEmpty()) {
                return;
            }
            alive = new HashMap<>(INVIS);
        }
        for (String uuid : alive.keySet()) {
            Object player = findPlayer(players, uuid);
            if (player == null) {
                continue;
            }
            Object world;
            try {
                world = GameRefs.getWorld(player);
            } catch (Throwable t) {
                continue;
            }
            if (world == null) {
                continue;
            }
            try {
                double px = GameRefs.getX(player);
                double py = GameRefs.getY(player);
                double pz = GameRefs.getZ(player);
                double span = 24.0;
                Object box = GameRefs.newBox(px - span, py - 8, pz - span,
                        px + span, py + 8, pz + span);
                for (Object entity : GameRefs.getOtherEntities(world, player, box)) {
                    if (!GameRefs.isLiving(entity)) {
                        continue;
                    }
                    Object target = GameRefs.attackTargetOf(entity);
                    if (target != null && uuid.equals(GameRefs.uuidOf(target))) {
                        GameRefs.clearAttackTarget(entity);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** Drops the invisibility speed buff for anyone who left the INVIS window. */
    private static void cleanupInvisSpeed(List<?> players) {
        List<String> stale = new ArrayList<>();
        synchronized (LOCK) {
            for (String u : SPEED_ON) {
                if (!INVIS.containsKey(u)) {
                    stale.add(u);
                }
            }
            SPEED_ON.removeAll(stale);
        }
        for (String u : stale) {
            applyInvisSpeed(findPlayer(players, u), false);
        }
    }

    /** +30% movement speed while invisible; removed when the window ends or is broken. */
    private static void applyInvisSpeed(Object player, boolean add) {
        if (player == null) {
            return;
        }
        try {
            CardRefs.setAttributeModifier(player, INVIS_SPEED_ID, "eggymod_dxhei_invis_speed",
                    0.30D, add);
        } catch (Throwable ignored) {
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
            case REQ_STRIKE:
                tickStrike(player, a, now, false);
                break;
            case REQ_ENHANCE:
                tickStrike(player, a, now, true);
                break;
            case REQ_THROW:
                tickThrowFish(player, a, now);
                break;
            case REQ_BOX:
                tickBox(player, a, now);
                break;
            default:
                break;
        }
    }

    private static void tickStrike(Object player, Active a, long now, boolean enhanced) throws Exception {
        if (a.fired) {
            return;
        }
        long hitAt = a.startAt + (enhanced ? DxheiEgg.ENHANCE_HIT_MS : DxheiEgg.STRIKE_HIT_MS);
        if (now < hitAt) {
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
        double reach = enhanced ? 3.6 : 3.2;
        float flat = enhanced ? DxheiEgg.ENHANCE_FLAT : 0.0F;
        float ratio = enhanced ? DxheiEgg.ENHANCE_RATIO : DxheiEgg.STRIKE_RATIO;
        boolean basic = !enhanced;
        Object box = GameRefs.newBox(px - reach, py - 0.8, pz - reach,
                px + reach, py + 2.8, pz + reach);
        double impactX = px + fx * 2.0;
        double impactY = py + 1.0;
        double impactZ = pz + fz * 2.0;
        boolean anyHit = false;
        boolean impactSet = false;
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
            if (hurt(world, player, entity, flat, ratio, basic, 0.22, fx, fz, 0.10)) {
                anyHit = true;
                if (!impactSet) {
                    impactSet = true;
                    impactX = GameRefs.getX(entity);
                    impactY = GameRefs.getY(entity) + GameRefs.entityHeight(entity) * 0.5;
                    impactZ = GameRefs.getZ(entity);
                }
            }
        }
        if (enhanced) {
            double radius = 3.0;
            Object burst = GameRefs.newBox(impactX - radius - 0.6, impactY - radius - 0.6,
                    impactZ - radius - 0.6, impactX + radius + 0.6, impactY + radius + 0.6,
                    impactZ + radius + 0.6);
            for (Object entity : GameRefs.getOtherEntities(world, player, burst)) {
                if (!isTarget(player, entity)) {
                    continue;
                }
                double ex = GameRefs.getX(entity);
                double ey = GameRefs.getY(entity) + GameRefs.entityHeight(entity) * 0.5;
                double ez = GameRefs.getZ(entity);
                double dx = ex - impactX;
                double dy = ey - impactY;
                double dz = ez - impactZ;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist > radius + 0.35) {
                    continue;
                }
                double h = Math.hypot(dx, dz);
                double nx = h > 1e-3 ? dx / h : fx;
                double nz = h > 1e-3 ? dz / h : fz;
                GameRefs.setVelocity(entity, nx * 0.55, 0.24, nz * 0.55);
            }
        }
        if (anyHit) {
            DxheiSounds.playHit();
        }
    }

    private static void tickThrowFish(Object player, Active a, long now) throws Exception {
        if (a.fired || now < a.startAt + DxheiEgg.THROW_RELEASE_MS) {
            return;
        }
        a.fired = true;
        Object world = GameRefs.getWorld(player);
        spawnProp(world, player, "XianyuEntity");
    }

    private static void tickBox(Object player, Active a, long now) throws Exception {
        if (a.fired || now < a.startAt + DxheiEgg.BOX_RELEASE_MS) {
            return;
        }
        a.fired = true;
        Object world = GameRefs.getWorld(player);
        spawnProp(world, player, "JingxiaheziEntity");
    }

    /** Spawns one of the bomber prop entities (compiled separately) through reflection. */
    private static void spawnProp(Object world, Object player, String simpleName) throws Exception {
        if (world == null || player == null) {
            return;
        }
        ClassLoader loader = DxheiCombat.class.getClassLoader();
        Class<?> entityClass = Class.forName("com.su.bomber." + simpleName, false, loader);
        Class<?> worldClass = Class.forName("net.minecraft.world.level.Level", false, loader);
        Class<?> livingClass = Class.forName("net.minecraft.world.entity.LivingEntity", false, loader);
        Constructor<?> ctor = entityClass.getConstructor(worldClass, livingClass);
        Object entity = ctor.newInstance(world, player);
        Class<?> entityBase = Class.forName("net.minecraft.world.entity.Entity", false, loader);
        Object spawnResult = world.getClass().getMethod("m_7967_", entityBase).invoke(world, entity);
        EggyMod.debug("dxhei spawned " + simpleName + " -> " + spawnResult);
    }

    private static boolean hurt(Object world, Object player, Object target, float flat, float ratio,
                                boolean basic, double knockSpeed, double dirX, double dirZ,
                                double up) {
        try {
            float amount = CardState.skillDamage(player, flat, ratio, basic);
            Object source = GameRefs.playerAttackSource(world, player);
            boolean ok = GameRefs.hurtEntity(target, source, amount);
            if (!ok) {
                return false;
            }
            if (knockSpeed > 0.0) {
                GameRefs.setVelocity(target, dirX * knockSpeed, up, dirZ * knockSpeed);
            }
            return true;
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                EggyMod.log("dxhei damage failed: " + t);
            }
            return false;
        }
    }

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
