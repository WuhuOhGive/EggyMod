package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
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

/**
 * 蛋小蓝 技能2 高能激光: a straight beam along the caster's look direction. On its first server
 * tick it finds the first creature on the line (within 1.1 blocks of the ray, up to
 * {@link #RANGE} blocks) and deals 25 + 160% spell attack once. The beam visual lives
 * {@link #LIFETIME_TICKS} ticks (0.6 s).
 */
public class DxlanLaserEntity extends Entity {
    public static final int LIFETIME_TICKS = 12;
    public static final double RANGE = 28.0D;
    public static final float DAMAGE_FLAT = 25.0F;
    public static final float DAMAGE_RATIO = 1.60F;
    /** Half-width of the beam: a creature whose centre is this close to the ray is hit. */
    public static final double HIT_RADIUS = 1.80D;

    @Nullable
    private Entity owner;
    private boolean fired;

    public DxlanLaserEntity(EntityType<? extends DxlanLaserEntity> type, World world) {
        super(type, world);
        // The 20-block beam is far longer than the hitbox: never frustum-cull it.
        this.ignoreCameraFrustum = true;
    }

    public DxlanLaserEntity(World world, LivingEntity thrower) {
        this(BomberMod.DXLAN_LASER, world);
        this.owner = thrower;
        float yaw = thrower.getYaw();
        float pitch = thrower.getPitch();
        this.setYaw(yaw);
        this.setPitch(pitch);
        Vec3d dir = direction(yaw, pitch);
        double sx = thrower.getX() + dir.x * 0.3D;
        double sy = thrower.getEyeY() + dir.y * 0.3D;
        double sz = thrower.getZ() + dir.z * 0.3D;
        this.setPosition(sx, sy, sz);
        this.setVelocity(0.0D, 0.0D, 0.0D);
    }

    public static Vec3d direction(float yaw, float pitch) {
        double radYaw = Math.toRadians(yaw);
        double radPitch = Math.toRadians(pitch);
        double cp = Math.cos(radPitch);
        return new Vec3d(-Math.sin(radYaw) * cp, -Math.sin(radPitch), Math.cos(radYaw) * cp);
    }

    @Override
    protected void initDataTracker() {
    }

    @Override
    public void tick() {
        super.tick();
        World world = this.getWorld();
        if (world.isClient) {
            return;
        }
        if (!this.fired) {
            this.fired = true;
            this.fire(world);
        }
        if (this.age >= LIFETIME_TICKS) {
            this.discard();
        }
    }

    private void fire(World world) {
        Vec3d origin = new Vec3d(this.getX(), this.getY(), this.getZ());
        Vec3d dir = direction(this.getYaw(), this.getPitch());
        Vec3d end = origin.add(dir.multiply(RANGE));
        double pad = HIT_RADIUS + 1.0D;
        Box box = new Box(
                Math.min(origin.x, end.x) - pad, Math.min(origin.y, end.y) - pad, Math.min(origin.z, end.z) - pad,
                Math.max(origin.x, end.x) + pad, Math.max(origin.y, end.y) + pad, Math.max(origin.z, end.z) + pad);
        LivingEntity best = null;
        double bestT = Double.MAX_VALUE;
        double hitT = 0.0D;
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            Vec3d delta = living.getBoundingBox().getCenter().subtract(origin);
            double t = delta.dotProduct(dir);
            if (t < 0.0D || t > RANGE) {
                continue;
            }
            Vec3d perp = delta.subtract(dir.multiply(t));
            double radius = HIT_RADIUS + Math.min(1.0D, living.getWidth() * 0.5D);
            if (perp.lengthSquared() > radius * radius) {
                continue;
            }
            if (t < bestT) {
                bestT = t;
                hitT = t;
                best = living;
            }
        }
        if (best != null) {
            float damage = DxheiHooks.spell(this.owner, DAMAGE_FLAT, DAMAGE_RATIO, false);
            if (damage < 0.0F) {
                damage = DAMAGE_FLAT;
            }
            boolean wasAlive = best.isAlive();
            boolean hurt = best.damage(this.damageSource(world), damage);
            if (hurt && wasAlive && !best.isAlive()) {
                DxheiHooks.sound("dxlan_kill");
            }
            if (world instanceof ServerWorld server) {
                Vec3d hit = origin.add(dir.multiply(hitT));
                server.spawnParticles(ParticleTypes.END_ROD, hit.x, hit.y, hit.z, 8, 0.2D, 0.2D, 0.2D, 0.04D);
            }
        }
    }

    private net.minecraft.entity.damage.DamageSource damageSource(World world) {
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
        if (entity == this.owner || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof ArmorStandEntity) {
            return false;
        }
        return !(living instanceof PlayerEntity player && player.getAbilities().creativeMode);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        this.fired = nbt.getBoolean("Fired");
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putBoolean("Fired", this.fired);
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
