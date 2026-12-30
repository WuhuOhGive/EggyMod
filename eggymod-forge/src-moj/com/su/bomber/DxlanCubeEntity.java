package com.su.bomber;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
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

/**
 * 蛋小蓝 普攻 智能平板: a homing 数码魔方 locked onto a target, 100% physical attack on contact.
 */
public class DxlanCubeEntity extends Entity {
    private static final int FUSE_TICKS = 80;
    private static final int ARM_DELAY = 2;
    private static final double CRUISE_SPEED = 1.05D;
    private static final double MIN_SPEED = 0.35D;
    private static final double MAX_SPEED = 1.35D;
    private static final double TURN_RATE = 0.45D;
    private static final int RETARGET_INTERVAL = 5;
    public static final double SEARCH_RANGE = 20.0D;
    public static final double HIT_RADIUS = 0.45D;
    private static final float FALLBACK_DAMAGE = 10.0F;

    private int fuse = FUSE_TICKS;
    private Entity owner;
    private LivingEntity target;

    public DxlanCubeEntity(EntityType<? extends DxlanCubeEntity> type, Level world) {
        super(type, world);
        this.setYRot(this.random.nextFloat() * 360.0F);
    }

    public DxlanCubeEntity(Level world, LivingEntity thrower, Entity target) {
        this(BomberMod.DXLAN_CUBE.get(), world);
        this.owner = thrower;
        if (target instanceof LivingEntity living) {
            this.target = living;
        }
        this.setYRot(thrower.getYRot());
        double sx = thrower.getX();
        double sy = thrower.getEyeY() - 0.14D;
        double sz = thrower.getZ();
        this.setPos(sx, sy, sz);
        Vec3 dir = Vec3.ZERO;
        if (this.target != null) {
            dir = this.target.getBoundingBox().getCenter().subtract(sx, sy, sz);
            double len = dir.length();
            if (len > 1.0E-3D) {
                dir = dir.scale(1.0D / len);
            }
        }
        this.setDeltaMovement(dir.x * 0.35D, dir.y * 0.35D + 0.05D, dir.z * 0.35D);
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
        if (this.fuse <= 0) {
            this.discard();
            return;
        }
        this.fuse--;

        this.refreshTarget(world);
        if (this.target == null) {
            this.discard();
            return;
        }

        Vec3 velocity = this.getDeltaMovement();
        if (this.tickCount >= ARM_DELAY) {
            Vec3 toTarget = this.target.getBoundingBox().getCenter().subtract(this.position());
            double distance = toTarget.length();
            Vec3 direction = distance > 1.0E-4D ? toTarget.scale(1.0D / distance) : Vec3.ZERO;
            double approach = Mth.clamp(distance * 1.5D, 0.35D, CRUISE_SPEED);
            Vec3 desired = direction.scale(approach);
            velocity = velocity.scale(1.0D - TURN_RATE).add(desired.scale(TURN_RATE));
            double speed = velocity.length();
            if (speed < MIN_SPEED) {
                velocity = (speed > 1.0E-4D ? velocity.scale(1.0D / speed) : direction).scale(MIN_SPEED);
            } else if (speed > MAX_SPEED) {
                velocity = velocity.scale(MAX_SPEED / speed);
            }
        }
        this.setYRot((float) Math.toDegrees(Math.atan2(-velocity.x, velocity.z)));
        this.setXRot((float) Math.toDegrees(-Math.atan2(velocity.y, Math.hypot(velocity.x, velocity.z))));
        this.setDeltaMovement(velocity);
        this.move(MoverType.SELF, velocity);

        LivingEntity victim = this.findContact(world);
        if (victim != null) {
            this.hit(world, victim);
            return;
        }
        if (this.horizontalCollision || this.verticalCollision || this.onGround()) {
            this.discard();
            return;
        }
        if ((this.tickCount & 1) == 0 && world instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(0.5D), this.getZ(),
                    1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    private void refreshTarget(Level world) {
        if (this.target != null
                && (!this.target.isAlive() || this.target.isRemoved() || this.target.isSpectator())) {
            this.target = null;
        }
        if (this.target != null && this.tickCount % RETARGET_INTERVAL != 0) {
            return;
        }
        double r = SEARCH_RANGE;
        AABB box = new AABB(this.getX() - r, this.getY() - r, this.getZ() - r,
                this.getX() + r, this.getY() + r, this.getZ() + r);
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double d = living.distanceToSqr(this);
            if (d <= r * r && d < bestSq) {
                bestSq = d;
                best = living;
            }
        }
        this.target = best;
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity == this || entity == this.owner) {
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

    private LivingEntity findContact(Level world) {
        double r = HIT_RADIUS;
        Vec3 c = this.getBoundingBox().getCenter();
        AABB sphere = new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
        AABB search = sphere.inflate(0.35D);
        LivingEntity fallback = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity entity : world.getEntities(this, search, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!sphere.intersects(living.getBoundingBox().inflate(0.12D))) {
                continue;
            }
            if (living == this.target) {
                return living;
            }
            double d = living.distanceToSqr(this);
            if (d < bestSq) {
                bestSq = d;
                fallback = living;
            }
        }
        return fallback;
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

    private void hit(Level world, LivingEntity victim) {
        boolean wasAlive = victim.isAlive();
        float damage = DxheiHooks.formula(this.owner, 0.0F, 1.00F, true);
        if (damage < 0.0F) {
            damage = FALLBACK_DAMAGE;
        }
        boolean hurt = victim.hurt(this.damageSource(world), damage);
        if (hurt) {
            DxheiHooks.sound("dxlan_cube_hit");
            if (wasAlive && !victim.isAlive()) {
                DxheiHooks.sound("dxlan_kill");
            }
        }
        if (world instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(0.5D), this.getZ(),
                    6, 0.15D, 0.15D, 0.15D, 0.03D);
        }
        this.discard();
    }

    public float getScale() {
        return 0.30F;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.contains("Fuse")) {
            this.fuse = nbt.getInt("Fuse");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("Fuse", this.fuse);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
