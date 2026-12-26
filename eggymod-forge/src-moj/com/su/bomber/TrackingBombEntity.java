package com.su.bomber;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The small tracking bomb: after a short ballistic hop it steers itself onto the nearest
 * creature within the configured radius, preferring hostile mobs ({@link Enemy}).
 */
public class TrackingBombEntity extends Entity {
    private static final int FUSE_TICKS = 120;

    private static final double GRAVITY = 0.035D;
    private static final int ARM_DELAY = 4;
    private static final double CRUISE_SPEED = 0.85D;
    private static final double MIN_SPEED = 0.4D;
    private static final double MAX_SPEED = 1.15D;
    private static final double TURN_RATE = 0.30D;
    private static final int RETARGET_INTERVAL = 5;
    public static final double SPHERE_RADIUS = 0.3409D;
    public static final float RENDER_SCALE = 1.0F;
    public static final float HIT_DAMAGE = ThrownBombEntity.TNT_BASE_DAMAGE * 0.5F;
    private static final double KNOCKBACK = 0.35D;

    private float radius = BomberConfig.trackingRadius;
    private int fuse = FUSE_TICKS;
    private Entity owner;
    private LivingEntity target;
    private ItemStack stack = ItemStack.EMPTY;

    public TrackingBombEntity(EntityType<? extends TrackingBombEntity> type, Level world) {
        super(type, world);
        this.setYRot(this.random.nextFloat() * 360.0F);
    }

    public TrackingBombEntity(Level world, LivingEntity thrower) {
        this(BomberMod.TRACKING_BOMB_ENTITY.get(), world);
        this.owner = thrower;
        this.setPos(thrower.getX(), thrower.getEyeY() - 0.15D, thrower.getZ());
    }

    @Override
    protected void defineSynchedData() {
    }

    public void throwAt(LivingEntity thrower, float speed) {
        float pitch = thrower.getXRot();
        float yaw = thrower.getYRot();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;

        double dx = -Mth.sin(radYaw) * Mth.cos(radPitch);
        double dy = -Mth.sin(radPitch);
        double dz = Mth.cos(radYaw) * Mth.cos(radPitch);

        this.setDeltaMovement(dx * speed, dy * speed + 0.14D, dz * speed);
        this.setYRot(yaw);
        this.setXRot(pitch);

        double offset = 0.35D;
        double sx = thrower.getX() + dx * offset;
        double sz = thrower.getZ() + dz * offset;
        double sy = Math.min(thrower.getEyeY() - 0.15D, thrower.getY() + 0.85D);
        this.setPos(sx, sy, sz);
        for (int i = 0; i < 8 && !this.level().isUnobstructed(this); i++) {
            sy -= 0.1D;
            this.setPos(sx, sy, sz);
        }

        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.TNT_PRIMED, SoundSource.NEUTRAL, 0.7F, 1.55F);
    }

    @Override
    public void tick() {
        super.tick();

        Level world = this.level();
        if (world.isClientSide) {
            return;
        }

        if (this.fuse <= 0) {
            this.fizzle(world);
            return;
        }
        this.fuse--;

        this.refreshTarget(world);
        Vec3 velocity = this.getDeltaMovement();
        boolean homing = this.target != null && this.tickCount >= ARM_DELAY;
        boolean hitBlock;

        if (homing) {
            Vec3 toTarget = this.target.getBoundingBox().getCenter().subtract(this.position());
            double distance = toTarget.length();
            Vec3 direction = distance > 1.0E-4D ? toTarget.multiply(1.0D / distance, 1.0D / distance, 1.0D / distance) : Vec3.ZERO;

            double approachSpeed = Mth.clamp(distance * 1.5D, 0.35D, CRUISE_SPEED);
            Vec3 desired = direction.multiply(approachSpeed, approachSpeed, approachSpeed);
            velocity = velocity.multiply(1.0D - TURN_RATE, 1.0D - TURN_RATE, 1.0D - TURN_RATE).add(desired.multiply(TURN_RATE, TURN_RATE, TURN_RATE));
            double speed = velocity.length();
            if (speed < MIN_SPEED) {
                velocity = (speed > 1.0E-4D ? velocity.multiply(1.0D / speed, 1.0D / speed, 1.0D / speed) : direction).multiply(MIN_SPEED, MIN_SPEED, MIN_SPEED);
            } else if (speed > MAX_SPEED) {
                velocity = velocity.multiply(MAX_SPEED / speed, MAX_SPEED / speed, MAX_SPEED / speed);
            }

            this.setDeltaMovement(velocity);
            this.move(MoverType.SELF, velocity);
            hitBlock = this.hitBlock();

            if ((this.tickCount & 1) == 0 && world instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY(0.5D), this.getZ(),
                        1, 0.05D, 0.05D, 0.05D, 0.005D);
            }
        } else {
            velocity = new Vec3(velocity.x * 0.99D, velocity.y - GRAVITY, velocity.z * 0.99D);
            this.setDeltaMovement(velocity);
            this.move(MoverType.SELF, velocity);
            hitBlock = this.hitBlock();
        }

        LivingEntity victim = this.findContact(world);
        if (victim != null) {
            this.detonate(world, victim);
        } else if (hitBlock) {
            this.detonate(world, null);
        }
    }

    private boolean hitBlock() {
        return this.horizontalCollision || this.verticalCollision || this.onGround();
    }

    private void refreshTarget(Level world) {
        if (this.target != null && (!this.target.isAlive() || this.target.isRemoved())) {
            this.target = null;
        }
        if (this.target != null && this.tickCount % RETARGET_INTERVAL != 0) {
            return;
        }

        double r = this.radius;
        AABB box = this.getBoundingBox().inflate(r);
        double maxSq = r * r;
        LivingEntity bestHostile = null;
        LivingEntity bestOther = null;
        double bestHostileSq = Double.MAX_VALUE;
        double bestOtherSq = Double.MAX_VALUE;

        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double d = living.distanceToSqr(this);
            if (d > maxSq) {
                continue;
            }
            if (living instanceof Enemy) {
                if (d < bestHostileSq) {
                    bestHostileSq = d;
                    bestHostile = living;
                }
            } else if (d < bestOtherSq) {
                bestOtherSq = d;
                bestOther = living;
            }
        }
        this.target = bestHostile != null ? bestHostile : bestOther;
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
        double r = Math.max(0.18D, SPHERE_RADIUS * RENDER_SCALE);
        AABB sphere = AABB.ofSize(this.getBoundingBox().getCenter(), r * 2.0D, r * 2.0D, r * 2.0D);
        AABB search = sphere.inflate(0.3D);

        LivingEntity fallback = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity entity : world.getEntities(this, search, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!sphere.intersects(living.getBoundingBox().inflate(0.15D))) {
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

    private void detonate(Level world, LivingEntity victim) {
        if (victim != null) {
            DamageSource source = world.damageSources().explosion(this, this.owner);

            double dx = this.getX() - victim.getX();
            double dz = this.getZ() - victim.getZ();

            float damage = DxheiHooks.formula(this.owner, 0.0F, 1.10F, true);
            if (damage < 0.0F) {
                damage = HIT_DAMAGE;
            }
            if (victim.hurt(source, damage) && victim.isAlive()) {
                victim.knockback(KNOCKBACK, dx, dz);
            }
        }

        world.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.NEUTRAL, 0.85F, 1.45F);
        if (world instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(0.5D), this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.sendParticles(ParticleTypes.POOF, this.getX(), this.getY(0.5D), this.getZ(),
                    6, 0.2D, 0.2D, 0.2D, 0.02D);
        }
        this.discard();
    }

    private void fizzle(Level world) {
        world.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.6F, 1.3F);
        if (world instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY(0.5D), this.getZ(),
                    8, 0.12D, 0.12D, 0.12D, 0.01D);
        }
        this.discard();
    }

    public float getRadius() {
        return this.radius;
    }

    public float getScale() {
        return RENDER_SCALE;
    }

    public void setItem(ItemStack stack) {
        this.stack = stack;
    }

    public ItemStack getItem() {
        return this.stack;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.contains("Fuse")) {
            this.fuse = nbt.getInt("Fuse");
        }
        if (nbt.contains("Radius")) {
            this.radius = nbt.getFloat("Radius");
        }
        this.stack = ItemStack.of(nbt.getCompound("Item"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("Fuse", this.fuse);
        nbt.putFloat("Radius", this.radius);
        CompoundTag itemTag = new CompoundTag();
        this.stack.save(itemTag);
        nbt.put("Item", itemTag);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    /** Thrower used by the card system to attribute projectile / explosion damage. */
    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
