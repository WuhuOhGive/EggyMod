package com.su.bomber;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 蛋小蓝 技能1 引力炸弹: drifts forward for 1.6 s then bursts (or bursts early on a second
 * right tap): pulls creatures within 5 blocks toward the core, 28 + 50% spell attack.
 */
public class GravityBombEntity extends Entity {
    public static final int STATE_FLYING = 0;
    public static final int STATE_EXPLODING = 1;

    public static final int FLIGHT_TICKS = 32;
    public static final int EXPLODE_TICKS = 6;
    public static final double SPEED = 0.44D;
    public static final double PULL_RADIUS = 5.0D;
    public static final double PULL_SPEED = 1.0D;
    public static final float DAMAGE_FLAT = 28.0F;
    public static final float DAMAGE_RATIO = 0.50F;

    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(GravityBombEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE_AT =
            SynchedEntityData.defineId(GravityBombEntity.class, EntityDataSerializers.INT);

    private static final Map<String, GravityBombEntity> LIVE = new ConcurrentHashMap<>();

    private Entity owner;
    private String ownerUuid = "";
    private boolean registered;
    private int clientState = -1;
    private int clientStateAt;

    public GravityBombEntity(EntityType<? extends GravityBombEntity> type, Level world) {
        super(type, world);
        // Pull radius / prop mesh exceed the tiny hitbox: keep it rendering at screen edges.
        this.noCulling = true;
    }

    public GravityBombEntity(Level world, LivingEntity thrower) {
        this(BomberMod.DXLAN_GRAVITY.get(), world);
        this.owner = thrower;
        try {
            this.ownerUuid = thrower.getStringUUID();
        } catch (Throwable ignored) {
        }
        float yaw = thrower.getYRot();
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        this.setYRot(yaw);
        this.setDeltaMovement(dx * SPEED, 0.0D, dz * SPEED);
        double sx = thrower.getX() + dx * 0.6D;
        double sz = thrower.getZ() + dz * 0.6D;
        double sy = thrower.getEyeY() - 0.35D;
        this.setPos(sx, sy, sz);
        for (int i = 0; i < 8 && !world.isUnobstructed(this); i++) {
            sy -= 0.1D;
            this.setPos(sx, sy, sz);
        }
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(STATE, STATE_FLYING);
        this.entityData.define(STATE_AT, 0);
    }

    public int getState() {
        return this.entityData.get(STATE);
    }

    public int getStateAt() {
        return this.entityData.get(STATE_AT);
    }

    private void setState(int state, int at) {
        this.entityData.set(STATE, state);
        this.entityData.set(STATE_AT, at);
    }

    private void syncClientState() {
        int state = this.getState();
        if (state != this.clientState) {
            this.clientState = state;
            this.clientStateAt = this.tickCount;
        }
    }

    /** Ticks elapsed since the current state began, using a local origin on the client. */
    public float stateElapsed(float tickDelta) {
        int base = this.getStateAt();
        if (this.level().isClientSide && this.clientState >= 0) {
            base = this.clientStateAt;
        }
        return this.tickCount - base + tickDelta;
    }

    @Override
    public void tick() {
        super.tick();
        Level world = this.level();
        if (world.isClientSide) {
            this.syncClientState();
            return;
        }
        if (!this.registered) {
            this.registered = true;
            if (!this.ownerUuid.isEmpty()) {
                LIVE.put(this.ownerUuid, this);
            }
        }
        int state = this.getState();
        if (state == STATE_FLYING) {
            Vec3 v = this.getDeltaMovement();
            Vec3 next = new Vec3(v.x, 0.0D, v.z);
            this.setDeltaMovement(next);
            this.move(MoverType.SELF, next);
            if (this.horizontalCollision || this.verticalCollision) {
                this.detonate();
                return;
            }
            if (this.tickCount >= FLIGHT_TICKS) {
                this.detonate();
            }
            return;
        }
        if (this.tickCount - this.getStateAt() >= EXPLODE_TICKS) {
            this.discard();
        }
    }

    public void detonate() {
        Level world = this.level();
        if (world.isClientSide || this.getState() == STATE_EXPLODING) {
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.setState(STATE_EXPLODING, this.tickCount);
        if (!this.ownerUuid.isEmpty()) {
            LIVE.remove(this.ownerUuid, this);
        }
        this.applyBurst(world);
        DxheiHooks.sound("dxlan_gravity_explode");
        if (world instanceof ServerLevel server) {
            Vec3 c = this.getBoundingBox().getCenter();
            server.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.sendParticles(ParticleTypes.PORTAL, c.x, c.y, c.z, 40, 1.6D, 1.6D, 1.6D, -0.25D);
        }
    }

    private void applyBurst(Level world) {
        Vec3 center = this.getBoundingBox().getCenter();
        double r = PULL_RADIUS;
        AABB box = new AABB(center.x - r - 0.5D, center.y - r - 0.5D, center.z - r - 0.5D,
                center.x + r + 0.5D, center.y + r + 0.5D, center.z + r + 0.5D);
        DamageSource source = this.damageSource(world);
        float damage = DxheiHooks.spell(this.owner, DAMAGE_FLAT, DAMAGE_RATIO, false);
        if (damage < 0.0F) {
            damage = DAMAGE_FLAT;
        }
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            Vec3 target = living.getBoundingBox().getCenter();
            Vec3 delta = center.subtract(target);
            double dist = delta.length();
            if (dist > r + 0.5D) {
                continue;
            }
            // 蛋小蓝 (caster included) is pulled by the gravity well but never hurt by it.
            boolean dxlan = living == this.owner || DxheiHooks.isDxlan(living);
            if (!dxlan) {
                boolean wasAlive = living.isAlive();
                boolean hurt = living.hurt(source, damage);
                if (hurt && wasAlive && !living.isAlive()) {
                    DxheiHooks.sound("dxlan_kill");
                }
            }
            Vec3 dir;
            if (dist > 1.0E-3D) {
                dir = delta.scale(1.0D / dist);
            } else {
                dir = new Vec3(0.0D, 0.4D, 0.0D);
            }
            double strength = PULL_SPEED * (0.55D + 0.45D * Math.min(1.0D, dist / r));
            living.setDeltaMovement(dir.x * strength, Math.max(0.18D, dir.y * strength + 0.18D), dir.z * strength);
            living.hurtMarked = true;
        }
    }

    private DamageSource damageSource(Level world) {
        if (this.owner instanceof Player player) {
            return world.damageSources().playerAttack(player);
        }
        if (this.owner instanceof LivingEntity living) {
            return world.damageSources().mobAttack(living);
        }
        return world.damageSources().generic();
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof ArmorStand) {
            return false;
        }
        return !(living instanceof Player player && player.getAbilities().instabuild);
    }

    public static boolean existsFor(String uuid) {
        if (uuid == null) {
            return false;
        }
        GravityBombEntity e = LIVE.get(uuid);
        return e != null && !e.isRemoved() && e.getState() == STATE_FLYING;
    }

    public static boolean detonateOwnedBy(String uuid) {
        if (uuid == null) {
            return false;
        }
        GravityBombEntity e = LIVE.get(uuid);
        if (e == null || e.isRemoved() || e.getState() != STATE_FLYING) {
            LIVE.remove(uuid);
            return false;
        }
        e.detonate();
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide && !this.ownerUuid.isEmpty()) {
            LIVE.remove(this.ownerUuid, this);
        }
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.entityData.set(STATE, nbt.getInt("BombState"));
        this.entityData.set(STATE_AT, nbt.getInt("BombStateAt"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("BombState", this.getState());
        nbt.putInt("BombStateAt", this.getStateAt());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
