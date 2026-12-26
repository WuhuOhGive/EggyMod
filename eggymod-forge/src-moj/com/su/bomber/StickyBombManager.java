package com.su.bomber;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side registry of attached sticky bombs (Forge mirror). */
public final class StickyBombManager {

    private static final Map<Integer, StickyBombEntity> ACTIVE = new ConcurrentHashMap<>();

    private StickyBombManager() {
    }

    static void attach(StickyBombEntity bomb, LivingEntity victim) {
        StickyBombEntity old = ACTIVE.put(victim.getId(), bomb);
        if (old != null && old != bomb) {
            old.silentDetach();
        }
    }

    static void remove(StickyBombEntity bomb) {
        int id = bomb.getVictimId();
        if (id >= 0) {
            ACTIVE.remove(id, bomb);
        }
    }

    public static void onOwnerHit(Object ownerObj, Object victimObj) {
        try {
            if (!(victimObj instanceof LivingEntity victim) || !(ownerObj instanceof Entity owner)) {
                return;
            }
            int id = victim.getId();
            StickyBombEntity bomb = ACTIVE.get(id);
            if (bomb == null) {
                return;
            }
            if (bomb.isRemoved()) {
                ACTIVE.remove(id, bomb);
                return;
            }
            bomb.onOwnerDamaged(owner);
        } catch (Throwable ignored) {
        }
    }

    public static void clear() {
        ACTIVE.clear();
    }
}
