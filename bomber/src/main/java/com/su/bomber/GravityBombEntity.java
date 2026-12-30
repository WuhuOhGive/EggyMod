package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 蛋小蓝 技能1 引力炸弹: drifts forward horizontally for {@link #FLIGHT_TICKS} ticks (1.6 s),
 * then bursts - or bursts early when the caster taps right click again. The burst pulls every
 * creature within {@link #PULL_RADIUS} blocks toward the core and deals 28 + 50% spell attack.
 *
 * <p>Live bombs are tracked per owner UUID so the combat layer can ask
 * {@link #existsFor(String)} / {@link #detonateOwnedBy(String)} without holding a reference.</p>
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

    private static final TrackedData<Integer> STATE =
            DataTracker.registerData(GravityBombEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> STATE_AT =
            DataTracker.registerData(GravityBombEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final Map<String, GravityBombEntity> LIVE = new ConcurrentHashMap<>();

    @Nullable
    private Entity owner;
    private String ownerUuid = "";
    private boolean registered;

    public GravityBombEntity(EntityType<? extends GravityBombEntity> type, World world) {
        super(type, world);
        // Pull radius / prop mesh exceed the tiny hitbox: keep it rendering at screen edges.
        this.ignoreCameraFrustum = true;
    }

    public GravityBombEntity(World world, LivingEntity thrower) {
        this(BomberMod.DXLAN_GRAVITY, world);
        this.owner = thrower;
        try {
            this.ownerUuid = thrower.getUuidAsString();
        } catch (Throwable ignored) {
        }
        float yaw = thrower.getYaw();
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        this.setYaw(yaw);
        this.setVelocity(dx * SPEED, 0.0D, dz * SPEED);
        double sx = thrower.getX() + dx * 0.6D;
        double sz = thrower.getZ() + dz * 0.6D;
        double sy = thrower.getEyeY() - 0.35D;
        this.setPosition(sx, sy, sz);
        for (int i = 0; i < 8 && !world.isSpaceEmpty(this); i++) {
            sy -= 0.1D;
            this.setPosition(sx, sy, sz);
        }
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, STATE_FLYING);
        this.dataTracker.startTracking(STATE_AT, 0);
    }

    public int getState() {
        return this.dataTracker.get(STATE);
    }

    /** Age (ticks) at which the current state started; the renderer keys its clips off this. */
    public int getStateAt() {
        return this.dataTracker.get(STATE_AT);
    }

    private int clientState = -1;
    private int clientStateAt;

    private void syncClientState() {
        int state = this.getState();
        if (state != this.clientState) {
            this.clientState = state;
            this.clientStateAt = this.age;
        }
    }

    /** Ticks elapsed since the current state began, using a local origin on the client. */
    public float stateElapsed(float tickDelta) {
        int base = this.getStateAt();
        if (this.getWorld().isClient && this.clientState >= 0) {
            base = this.clientStateAt;
        }
        return this.age - base + tickDelta;
    }

    private void setState(int state, int at) {
        this.dataTracker.set(STATE, state);
        this.dataTracker.set(STATE_AT, at);
    }

    @Override
    public void tick() {
        super.tick();
        World world = this.getWorld();
        if (world.isClient) {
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
            Vec3d v = this.getVelocity();
            Vec3d next = new Vec3d(v.x, 0.0D, v.z);
            this.setVelocity(next);
            this.move(MovementType.SELF, next);
            if (this.horizontalCollision || this.verticalCollision) {
                this.detonate();
                return;
            }
            if (this.age >= FLIGHT_TICKS) {
                this.detonate();
            }
            return;
        }
        if (this.age - this.getStateAt() >= EXPLODE_TICKS) {
            this.discard();
        }
    }

    /** Bursts the bomb: pulls creatures in range toward the core and damages them once. */
    public void detonate() {
        World world = this.getWorld();
        if (world.isClient || this.getState() == STATE_EXPLODING) {
            return;
        }
        this.setVelocity(0.0D, 0.0D, 0.0D);
        this.setState(STATE_EXPLODING, this.age);
        if (!this.ownerUuid.isEmpty()) {
            LIVE.remove(this.ownerUuid, this);
        }
        this.applyBurst(world);
        DxheiHooks.sound("dxlan_gravity_explode");
        if (world instanceof ServerWorld server) {
            Vec3d c = this.getBoundingBox().getCenter();
            server.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.spawnParticles(ParticleTypes.PORTAL, c.x, c.y, c.z, 40, 1.6D, 1.6D, 1.6D, -0.25D);
        }
    }

    private void applyBurst(World world) {
        Vec3d center = this.getBoundingBox().getCenter();
        double r = PULL_RADIUS;
        Box box = new Box(center.x - r - 0.5D, center.y - r - 0.5D, center.z - r - 0.5D,
                center.x + r + 0.5D, center.y + r + 0.5D, center.z + r + 0.5D);
        DamageSource source = this.damageSource(world);
        float damage = DxheiHooks.spell(this.owner, DAMAGE_FLAT, DAMAGE_RATIO, false);
        if (damage < 0.0F) {
            damage = DAMAGE_FLAT;
        }
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            Vec3d target = living.getBoundingBox().getCenter();
            Vec3d delta = center.subtract(target);
            double dist = delta.length();
            if (dist > r + 0.5D) {
                continue;
            }
            // 蛋小蓝 (caster included) is pulled by the gravity well but never hurt by it.
            boolean dxlan = living == this.owner || DxheiHooks.isDxlan(living);
            if (!dxlan) {
                boolean wasAlive = living.isAlive();
                boolean hurt = living.damage(source, damage);
                if (hurt && wasAlive && !living.isAlive()) {
                    DxheiHooks.sound("dxlan_kill");
                }
            }
            // Suck toward the core: the closer the target, the gentler the final tug.
            Vec3d dir;
            if (dist > 1.0E-3D) {
                dir = delta.multiply(1.0D / dist);
            } else {
                dir = new Vec3d(0.0D, 0.4D, 0.0D);
            }
            double strength = PULL_SPEED * (0.55D + 0.45D * Math.min(1.0D, dist / r));
            living.setVelocity(dir.x * strength, Math.max(0.18D, dir.y * strength + 0.18D), dir.z * strength);
            living.velocityModified = true;
        }
    }

    private DamageSource damageSource(World world) {
        if (this.owner instanceof PlayerEntity player) {
            return world.getDamageSources().playerAttack(player);
        }
        if (this.owner instanceof LivingEntity living) {
            return world.getDamageSources().mobAttack(living);
        }
        return world.getDamageSources().generic();
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof ArmorStandEntity) {
            return false;
        }
        return !(living instanceof PlayerEntity player && player.getAbilities().creativeMode);
    }

    /** True while the owner has a flying (not yet burst) gravity bomb. */
    public static boolean existsFor(String uuid) {
        if (uuid == null) {
            return false;
        }
        GravityBombEntity e = LIVE.get(uuid);
        return e != null && !e.isRemoved() && e.getState() == STATE_FLYING;
    }

    /** Bursts the owner's live gravity bomb, if any. */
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
        if (!this.getWorld().isClient && !this.ownerUuid.isEmpty()) {
            LIVE.remove(this.ownerUuid, this);
        }
        super.remove(reason);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        this.dataTracker.set(STATE, nbt.getInt("BombState"));
        this.dataTracker.set(STATE_AT, nbt.getInt("BombStateAt"));
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("BombState", this.getState());
        nbt.putInt("BombStateAt", this.getStateAt());
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
