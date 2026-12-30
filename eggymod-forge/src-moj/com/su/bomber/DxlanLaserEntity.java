package com.su.bomber;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 蛋小蓝 技能2 高能激光: hits the first creature on the line once for 25 + 160% spell attack;
 * the visual lives 0.6 s.
 */
public class DxlanLaserEntity extends Entity {
    public static final int LIFETIME_TICKS = 12;
    public static final double RANGE = 28.0D;
    public static final float DAMAGE_FLAT = 25.0F;
    public static final float DAMAGE_RATIO = 1.60F;
    public static final double HIT_RADIUS = 1.80D;

    private Entity owner;
    private boolean fired;

    public DxlanLaserEntity(EntityType<? extends DxlanLaserEntity> type, Level world) {
        super(type, world);
        // The 20-block beam is far longer than the hitbox: never frustum-cull it.
        this.noCulling = true;
    }

    public DxlanLaserEntity(Level world, LivingEntity thrower) {
        this(BomberMod.DXLAN_LASER.get(), world);
        this.owner = thrower;
        float yaw = thrower.getYRot();
        float pitch = thrower.getXRot();
        this.setYRot(yaw);
        this.setXRot(pitch);
        Vec3 dir = direction(yaw, pitch);
        double sx = thrower.getX() + dir.x * 0.3D;
        double sy = thrower.getEyeY() + dir.y * 0.3D;
        double sz = thrower.getZ() + dir.z * 0.3D;
        this.setPos(sx, sy, sz);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public static Vec3 direction(float yaw, float pitch) {
        double radYaw = Math.toRadians(yaw);
        double radPitch = Math.toRadians(pitch);
        double cp = Math.cos(radPitch);
        return new Vec3(-Math.sin(radYaw) * cp, -Math.sin(radPitch), Math.cos(radYaw) * cp);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        Level world = this.level();
        if (world.isClientSide) {
            return;
        }
        if (!this.fired) {
            this.fired = true;
            this.fire(world);
        }
        if (this.tickCount >= LIFETIME_TICKS) {
            this.discard();
        }
    }

    private void fire(Level world) {
        Vec3 origin = new Vec3(this.getX(), this.getY(), this.getZ());
        Vec3 dir = direction(this.getYRot(), this.getXRot());
        Vec3 end = origin.add(dir.scale(RANGE));
        double pad = HIT_RADIUS + 1.0D;
        AABB box = new AABB(
                Math.min(origin.x, end.x) - pad, Math.min(origin.y, end.y) - pad, Math.min(origin.z, end.z) - pad,
                Math.max(origin.x, end.x) + pad, Math.max(origin.y, end.y) + pad, Math.max(origin.z, end.z) + pad);
        LivingEntity best = null;
        double bestT = Double.MAX_VALUE;
        double hitT = 0.0D;
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            Vec3 delta = living.getBoundingBox().getCenter().subtract(origin);
            double t = delta.dot(dir);
            if (t < 0.0D || t > RANGE) {
                continue;
            }
            Vec3 perp = delta.subtract(dir.scale(t));
            double radius = HIT_RADIUS + Math.min(1.0D, living.getBbWidth() * 0.5D);
            if (perp.lengthSqr() > radius * radius) {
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
            boolean hurt = best.hurt(this.damageSource(world), damage);
            if (hurt && wasAlive && !best.isAlive()) {
                DxheiHooks.sound("dxlan_kill");
            }
            if (world instanceof ServerLevel server) {
                Vec3 hit = origin.add(dir.scale(bestT));
                server.sendParticles(ParticleTypes.END_ROD, hit.x, hit.y, hit.z, 8, 0.2D, 0.2D, 0.2D, 0.04D);
            }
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
        if (entity == this.owner || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof ArmorStand) {
            return false;
        }
        return !(living instanceof Player player && player.getAbilities().instabuild);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.fired = nbt.getBoolean("Fired");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putBoolean("Fired", this.fired);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
