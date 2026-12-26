package com.su.eggymod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 普攻扫击 (normal-attack sweep): while the basic-attack animation of a 蛋仔 character is playing,
 * the attack sector in front of the player stays live. A creature is damaged at the instant it
 * enters that sector; spinning back and forth sweeps the sector over the same creature again and
 * again, and each fresh entry lands another normal-attack hit.
 *
 * <p>The window opens on every server-side bare-hand {@code swingHand} (an air swing counts, so
 * the animation alone starts it) and lasts as long as the swing animation ({@link Config#swingHold}
 * keeps it alive for {@link Config#swingHoldMs}, otherwise vanilla's 0.3 s). Creatures already in
 * the sector when the swing starts are treated as inside (the vanilla click already hit the aimed
 * one); only later outside-to-inside transitions deal damage. Each entry hit goes through the
 * normal player-attack damage pipeline, so 物理攻击 / 暴击 / 蓄力重击 / 光子速击弩 / 夺魂之镰 all
 * apply and the damage popup is shown.</p>
 */
public final class NormalAttack {

    /** Reach of the attack sector in blocks. */
    static final double RANGE = 3.0D;
    /** Half-angle of the sector in degrees (120° wide in front of the player). */
    static final double HALF_ANGLE_DEG = 60.0D;
    private static final double COS_HALF = Math.cos(Math.toRadians(HALF_ANGLE_DEG));
    /** Fallback when SwingHold is disabled: vanilla keeps handSwinging for 6 ticks. */
    private static final long DEFAULT_WINDOW_MS = 300L;

    private static final class State {
        long endAt;
        final Set<Integer> inside = new HashSet<>();
    }

    private static final Map<String, State> STATES = new ConcurrentHashMap<>();

    private NormalAttack() {
    }

    public static void reset() {
        STATES.clear();
    }

    private static long windowMs() {
        long ms = Config.swingHold ? Config.swingHoldMs : DEFAULT_WINDOW_MS;
        return Math.max(300L, Math.min(3000L, ms));
    }

    private static boolean bareHanded(Object player) {
        String held = GameRefs.mainHandKey(player);
        return "minecraft:air".equals(held) || "block.minecraft.air".equals(held);
    }

    /** Called from the swingHand hook on both sides; only the server thread continues. */
    public static void onSwing(Object player) {
        try {
            if (player == null || !CardRefs.isPlayer(player)) {
                return;
            }
            String uuid = CardRefs.uuidOf(player);
            if (uuid == null || CardState.activeCharacter(uuid) == null) {
                return;
            }
            Object world = CardRefs.worldOf(player);
            if (world == null || !CardRefs.isServerWorld(world)) {
                return;
            }
            if (!bareHanded(player) || CardRefs.isSpectator(player) || CardRefs.isDead(player)) {
                return;
            }
            long now = System.currentTimeMillis();
            State state = STATES.get(uuid);
            if (state == null) {
                state = new State();
                STATES.put(uuid, state);
            }
            if (state.endAt <= now) {
                // A fresh swing: creatures already inside are the ones the click itself handles.
                state.inside.clear();
                state.inside.addAll(scan(player));
            }
            state.endAt = now + windowMs();
        } catch (Throwable ignored) {
        }
    }

    /** Runs every integrated-server tick, right after the card upkeep. */
    public static void serverTick(Object server, long now) {
        if (STATES.isEmpty()) {
            return;
        }
        List<Object> players = new ArrayList<>();
        for (Object p : GameRefs.getPlayerList(server)) {
            players.add(p);
        }
        Iterator<Map.Entry<String, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, State> entry = it.next();
            String uuid = entry.getKey();
            State state = entry.getValue();
            Object player = null;
            for (Object p : players) {
                if (uuid.equals(CardRefs.uuidOf(p))) {
                    player = p;
                    break;
                }
            }
            if (player == null || now > state.endAt || CardState.activeCharacter(uuid) == null
                    || CardRefs.isDead(player) || !bareHanded(player)) {
                it.remove();
                continue;
            }
            Object world = CardRefs.worldOf(player);
            if (world == null) {
                it.remove();
                continue;
            }
            Set<Integer> current = scan(player);
            for (Integer id : current) {
                if (!state.inside.contains(id)) {
                    Object victim = GameRefs.entityById(world, id);
                    if (victim != null) {
                        strike(player, victim);
                    }
                }
            }
            state.inside.clear();
            state.inside.addAll(current);
        }
    }

    /** Living creatures currently inside the facing sector, as entity ids. */
    private static Set<Integer> scan(Object player) {
        Set<Integer> ids = new HashSet<>();
        try {
            Object world = CardRefs.worldOf(player);
            if (world == null) {
                return ids;
            }
            double px = GameRefs.getX(player);
            double py = GameRefs.getY(player);
            double pz = GameRefs.getZ(player);
            double r = RANGE;
            Object box = GameRefs.newBox(px - r - 1.0D, py - 1.0D, pz - r - 1.0D,
                    px + r + 1.0D, py + 3.0D, pz + r + 1.0D);
            for (Object entity : GameRefs.getOtherEntities(world, player, box)) {
                if (entity == player || !CardRefs.isLiving(entity) || CardRefs.isDead(entity)
                        || CardRefs.isSpectator(entity)) {
                    continue;
                }
                if (inSector(player, entity)) {
                    ids.add(GameRefs.entityId(entity));
                }
            }
        } catch (Throwable ignored) {
        }
        return ids;
    }

    /** Inside the 120° front sector (radius 3) and within the player's vertical reach band. */
    static boolean inSector(Object player, Object entity) {
        try {
            double px = GameRefs.getX(player);
            double py = GameRefs.getY(player);
            double pz = GameRefs.getZ(player);
            double ex = GameRefs.getX(entity);
            double ey = GameRefs.getY(entity);
            double ez = GameRefs.getZ(entity);
            double eh = GameRefs.entityHeight(entity);
            if (ey + eh < py - 0.3D || ey > py + 2.2D) {
                return false;
            }
            double dx = ex - px;
            double dz = ez - pz;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > RANGE) {
                return false;
            }
            if (dist < 0.08D) {
                return true;
            }
            double yawRad = Math.toRadians(GameRefs.getYaw(player));
            double fx = -Math.sin(yawRad);
            double fz = Math.cos(yawRad);
            return (dx * fx + dz * fz) / dist >= COS_HALF;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void strike(Object player, Object victim) {
        try {
            Object world = CardRefs.worldOf(player);
            if (world == null) {
                return;
            }
            double px = GameRefs.getX(player);
            double pz = GameRefs.getZ(player);
            double vx = GameRefs.getX(victim);
            double vz = GameRefs.getZ(victim);
            double dx = vx - px;
            double dz = vz - pz;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.01D) {
                dx /= len;
                dz /= len;
            } else {
                dx = 0.0D;
                dz = 1.0D;
            }
            Object source = GameRefs.playerAttackSource(world, player);
            float damage = CardState.skillDamage(player, 0.0F,
                    CardState.normalAttackRatio(player), true);
            if (damage <= 0.0F) {
                damage = CardRefs.attackDamageOf(player);
            }
            // Every fresh entry must land: clear 受击无敌帧 so re-entering the sector hits again.
            GameRefs.setInvulnerableFrames(victim, 0);
            boolean hit = GameRefs.hurtEntity(victim, source, damage);
            if (hit && !CardRefs.isDead(victim)) {
                double vy = GameRefs.velocityY(victim);
                GameRefs.setVelocity(victim, GameRefs.velocityX(victim) * 0.4D + dx * 0.28D,
                        vy, GameRefs.velocityZ(victim) * 0.4D + dz * 0.28D);
                GameRefs.markVelocityChanged(victim);
            }
        } catch (Throwable ignored) {
        }
    }
}
