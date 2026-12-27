package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Server-side (integrated server) spawning of the 爆破师 MOBA mode projectiles.
 *
 * <p>The client state machine {@link SuMobaEgg} only decides when a bomb leaves the hand; this
 * class queues one tiny request per throw and spawns the matching bomber entity on the server
 * thread (tracking bomb = 普攻, sticky bomb = 技能1, ultimate bomb = 技能3). Damage, homing,
 * sticky stacking and card formulas all live inside the bomber entities and their existing
 * {@code DxheiHooks} wiring, so nothing here duplicates combat math.</p>
 */
final class SuMobaCombat {

    static final int REQ_TRACKING = 1;
    static final int REQ_STICKY = 2;
    static final int REQ_ULT = 3;

    private static final long FALLBACK_AFTER_MS = 1500L;

    private static final class Request {
        final int kind;
        final String uuid;
        final float yaw;
        final float pitch;

        Request(int kind, String uuid, float yaw, float pitch) {
            this.kind = kind;
            this.uuid = uuid;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }

    private static final Object LOCK = new Object();
    private static final Queue<Request> QUEUE = new ArrayDeque<>();

    private static volatile long lastEventAt;
    private static final AtomicBoolean FALLBACK_PENDING = new AtomicBoolean();
    private static boolean fallbackInUse;
    private static boolean errorLogged;

    private SuMobaCombat() {
    }

    // ------------------------------------------------------------- client side

    static void request(int kind, Object player, float yaw, float pitch) {
        if (player == null) {
            return;
        }
        try {
            String uuid = GameRefs.uuidOf(player);
            synchronized (LOCK) {
                QUEUE.add(new Request(kind, uuid, yaw, pitch));
            }
        } catch (Throwable t) {
            EggyMod.log("su moba combat request failed: " + t);
        }
    }

    static void clear() {
        synchronized (LOCK) {
            QUEUE.clear();
        }
    }

    /** Entry point of the Fabric/Forge server tick event. */
    static void onServerTick(Object server) {
        lastEventAt = System.currentTimeMillis();
        runTick(server);
    }

    /** Fallback when the server tick event is unavailable: queue the tick on the server thread. */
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
            EggyMod.log("server tick event is silent, driving su moba combat from the client");
        }
    }

    // ------------------------------------------------------------- server side

    private static void runTick(Object server) {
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
        List<?> players;
        try {
            players = GameRefs.getPlayerList(server);
        } catch (Throwable t) {
            return;
        }
        if (players == null || players.isEmpty()) {
            return;
        }
        for (Request r : requests) {
            Object caster = null;
            try {
                for (Object p : players) {
                    if (r.uuid != null && r.uuid.equals(GameRefs.uuidOf(p))) {
                        caster = p;
                        break;
                    }
                }
                if (caster == null) {
                    continue;
                }
                GameRefs.setYaw(caster, r.yaw);
                GameRefs.setPitch(caster, r.pitch);
                spawn(r.kind, caster);
            } catch (Throwable t) {
                if (!errorLogged) {
                    errorLogged = true;
                    EggyMod.log("su moba spawn failed: " + t);
                }
            }
        }
    }

    private static void spawn(int kind, Object player) throws Exception {
        if (player == null) {
            return;
        }
        Object world = GameRefs.getWorld(player);
        if (world == null) {
            return;
        }
        String name = kind == REQ_TRACKING ? "TrackingBombEntity"
                : kind == REQ_STICKY ? "StickyBombEntity" : "ThrownBombEntity";
        ClassLoader loader = SuMobaCombat.class.getClassLoader();
        Class<?> entityClass = Class.forName("com.su.bomber." + name, false, loader);
        Class<?> worldClass = Class.forName("net.minecraft.world.level.Level", false, loader);
        Class<?> livingClass = Class.forName("net.minecraft.world.entity.LivingEntity", false, loader);
        Constructor<?> ctor = entityClass.getConstructor(worldClass, livingClass);
        Object entity = ctor.newInstance(world, player);
        if (kind != REQ_STICKY) {
            entityClass.getMethod("throwAt", livingClass, float.class).invoke(entity, player, 0.95F);
        }
        Class<?> entityBase = Class.forName("net.minecraft.world.entity.Entity", false, loader);
        world.getClass().getMethod("m_7967_", entityBase).invoke(world, entity);
    }
}
