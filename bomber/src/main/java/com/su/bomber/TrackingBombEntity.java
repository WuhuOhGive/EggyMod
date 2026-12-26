package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The small tracking bomb: after a short ballistic hop it steers itself onto the nearest
 * creature within the configured radius, preferring hostile mobs ({@link Monster}). On
 * touching a creature it detonates with a single-target blast: only that creature is hurt
 * (and knocked back), no blocks are broken and no neighbours are harmed. Touching any block -
 * ground, wall or ceiling - while in flight sets it off on the spot as an air-burst: nothing
 * was touched, so no damage is dealt and no blocks are broken. A bomb that never touches
 * anything before its fuse runs out fizzles out harmlessly.
 *
 * <p>Search radius is snapshotted from {@link BomberConfig} when the entity is created, so
 * moving a slider does not retune bombs that are already in flight. Damage and size are not
 * settings: every hit deals half of a TNT blast's point-blank damage ({@link #HIT_DAMAGE} =
 * 28.5) and the render / contact scale is the fixed {@link #RENDER_SCALE} = 1.0.</p>
 */
public class TrackingBombEntity extends Entity {
    /** Ticks before a bomb that never touched anything fizzles out harmlessly. */
    private static final int FUSE_TICKS = 120;

    private static final double GRAVITY = 0.035D;
    /** Ticks after leaving the hand before homing kicks in. */
    private static final int ARM_DELAY = 4;
    private static final double CRUISE_SPEED = 0.85D;
    private static final double MIN_SPEED = 0.4D;
    private static final double MAX_SPEED = 1.15D;
    /** Fraction of the velocity redirected toward the target each tick. */
    private static final double TURN_RATE = 0.30D;
    /** How often the target list is refreshed while a target is already locked, in ticks. */
    private static final int RETARGET_INTERVAL = 5;
    /** Radius of the bomb sphere as a fraction of the 1-block-tall baked mesh. */
    public static final double SPHERE_RADIUS = 0.3409D;
    /** Fixed render size of the tracking bomb; also scales the sphere used for contact checks. */
    public static final float RENDER_SCALE = 1.0F;
    /** Fixed hit damage: half of a TNT blast's point-blank damage (57 / 2 = 28.5). */
    public static final float HIT_DAMAGE = ThrownBombEntity.TNT_BASE_DAMAGE * 0.5F;
    /** Fixed knockback of a hit (used to be scaled by the old power slider). */
    private static final double KNOCKBACK = 0.35D;

    private float radius = BomberConfig.trackingRadius;
    private int fuse = FUSE_TICKS;
    @Nullable
    private Entity owner;
    @Nullable
    private LivingEntity target;
    private ItemStack stack = ItemStack.EMPTY;

    public TrackingBombEntity(EntityType<? extends TrackingBombEntity> type, World world) {
        super(type, world);
        this.setYaw(this.random.nextFloat() * 360.0F);
    }

    public TrackingBombEntity(World world, LivingEntity thrower) {
        this(BomberMod.TRACKING_BOMB_ENTITY, world);
        this.owner = thrower;
        this.setPosition(thrower.getX(), thrower.getEyeY() - 0.15D, thrower.getZ());
    }

    @Override
    protected void initDataTracker() {
        // Nothing tracked: size and damage are fixed constants, only the radius varies per bomb
        // and that is server-side gameplay state.
    }

    public void throwAt(LivingEntity thrower, float speed) {
        float pitch = thrower.getPitch();
        float yaw = thrower.getYaw();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;

        double dx = -MathHelper.sin(radYaw) * MathHelper.cos(radPitch);
        double dy = -MathHelper.sin(radPitch);
        double dz = MathHelper.cos(radYaw) * MathHelper.cos(radPitch);

        this.setVelocity(dx * speed, dy * speed + 0.14D, dz * speed);
        this.setYaw(yaw);
        this.setPitch(pitch);

        // Nudge the spawn point in front of the thrower and low enough for the hitbox to clear a
        // two-block ceiling; if that spot is blocked (crawling under a one-block gap) step down,
        // so the bomb never starts inside a block and goes off on its first tick.
        double offset = 0.35D;
        double sx = thrower.getX() + dx * offset;
        double sz = thrower.getZ() + dz * offset;
        double sy = Math.min(thrower.getEyeY() - 0.15D, thrower.getY() + 0.85D);
        this.setPosition(sx, sy, sz);
        for (int i = 0; i < 8 && !this.getWorld().isSpaceEmpty(this); i++) {
            sy -= 0.1D;
            this.setPosition(sx, sy, sz);
        }

        this.getWorld().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.NEUTRAL, 0.7F, 1.55F);
    }

    @Override
    public void tick() {
        super.tick();

        World world = this.getWorld();
        if (world.isClient) {
            return;
        }

        if (this.fuse <= 0) {
            this.fizzle(world);
            return;
        }
        this.fuse--;

        this.refreshTarget(world);
        Vec3d velocity = this.getVelocity();
        boolean homing = this.target != null && this.age >= ARM_DELAY;
        boolean hitBlock;

        if (homing) {
            Vec3d toTarget = this.target.getBoundingBox().getCenter().subtract(this.getPos());
            double distance = toTarget.length();
            Vec3d direction = distance > 1.0E-4D ? toTarget.multiply(1.0D / distance) : Vec3d.ZERO;

            // Slow down for the final approach so it cannot orbit a small target it just missed.
            double approachSpeed = MathHelper.clamp(distance * 1.5D, 0.35D, CRUISE_SPEED);
            Vec3d desired = direction.multiply(approachSpeed);
            velocity = velocity.multiply(1.0D - TURN_RATE).add(desired.multiply(TURN_RATE));
            double speed = velocity.length();
            if (speed < MIN_SPEED) {
                velocity = (speed > 1.0E-4D ? velocity.multiply(1.0D / speed) : direction).multiply(MIN_SPEED);
            } else if (speed > MAX_SPEED) {
                velocity = velocity.multiply(MAX_SPEED / speed);
            }

            this.setVelocity(velocity);
            this.move(MovementType.SELF, velocity);
            hitBlock = this.hitBlock();

            // Flame trail while actively homing; helps tell it apart from the plain bomb.
            if ((this.age & 1) == 0 && world instanceof ServerWorld server) {
                server.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getBodyY(0.5D), this.getZ(),
                        1, 0.05D, 0.05D, 0.05D, 0.005D);
            }
        } else {
            velocity = new Vec3d(velocity.x * 0.99D, velocity.y - GRAVITY, velocity.z * 0.99D);
            this.setVelocity(velocity);
            this.move(MovementType.SELF, velocity);
            hitBlock = this.hitBlock();
        }

        // Contact with any living creature - the locked target or whatever it ran into - sets it
        // off on that creature. Touching any block otherwise (ground, wall or ceiling) sets it
        // off right there as an air-burst: no creature was touched, so nothing takes damage.
        LivingEntity victim = this.findContact(world);
        if (victim != null) {
            this.detonate(world, victim);
        } else if (hitBlock) {
            this.detonate(world, null);
        }
    }

    /** True when this tick's move touched a block: ground, wall or ceiling alike. */
    private boolean hitBlock() {
        return this.horizontalCollision || this.verticalCollision || this.isOnGround();
    }

    /** Locks the nearest hostile mob in range, or falls back to the nearest other creature. */
    private void refreshTarget(World world) {
        if (this.target != null && (!this.target.isAlive() || this.target.isRemoved())) {
            this.target = null;
        }
        if (this.target != null && this.age % RETARGET_INTERVAL != 0) {
            return;
        }

        double r = this.radius;
        Box box = this.getBoundingBox().expand(r);
        double maxSq = r * r;
        LivingEntity bestHostile = null;
        LivingEntity bestOther = null;
        double bestHostileSq = Double.MAX_VALUE;
        double bestOtherSq = Double.MAX_VALUE;

        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double d = living.squaredDistanceTo(this);
            if (d > maxSq) {
                continue;
            }
            if (living instanceof Monster) {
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
        if (living instanceof ArmorStandEntity) {
            return false;
        }
        return !(living instanceof PlayerEntity player && player.getAbilities().creativeMode);
    }

    /** @return the creature the bomb is touching right now, or {@code null} */
    @Nullable
    private LivingEntity findContact(World world) {
        double r = Math.max(0.18D, SPHERE_RADIUS * RENDER_SCALE);
        Box sphere = Box.of(this.getBoundingBox().getCenter(), r * 2.0D, r * 2.0D, r * 2.0D);
        Box search = sphere.expand(0.3D);

        LivingEntity fallback = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity entity : world.getOtherEntities(this, search, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!sphere.intersects(living.getBoundingBox().expand(0.15D))) {
                continue;
            }
            if (living == this.target) {
                return living;
            }
            double d = living.squaredDistanceTo(this);
            if (d < bestSq) {
                bestSq = d;
                fallback = living;
            }
        }
        return fallback;
    }

    /** Single-target blast on contact, or a harmless air-burst when {@code victim} is null. */
    private void detonate(World world, @Nullable LivingEntity victim) {
        if (victim != null) {
            DamageSource source = world.getDamageSources().explosion(this, this.owner);

            // Remember the direction before the hit: takeKnockback pushes along -(x,z).
            double dx = this.getX() - victim.getX();
            double dz = this.getZ() - victim.getZ();

            float damage = DxheiHooks.formula(this.owner, 0.0F, 1.10F, true);
            if (damage < 0.0F) {
                damage = HIT_DAMAGE;
            }
            if (victim.damage(source, damage) && victim.isAlive()) {
                victim.takeKnockback(KNOCKBACK, dx, dz);
            }
        }

        world.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.NEUTRAL, 0.85F, 1.45F);
        if (world instanceof ServerWorld server) {
            server.spawnParticles(ParticleTypes.EXPLOSION, this.getX(), this.getBodyY(0.5D), this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.spawnParticles(ParticleTypes.POOF, this.getX(), this.getBodyY(0.5D), this.getZ(),
                    6, 0.2D, 0.2D, 0.2D, 0.02D);
        }
        this.discard();
    }

    /** Ran out of time with nothing to hit: a harmless puff, no damage and no block damage. */
    private void fizzle(World world) {
        world.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.NEUTRAL, 0.6F, 1.3F);
        if (world instanceof ServerWorld server) {
            server.spawnParticles(ParticleTypes.SMOKE, this.getX(), this.getBodyY(0.5D), this.getZ(),
                    8, 0.12D, 0.12D, 0.12D, 0.01D);
        }
        this.discard();
    }

    public float getRadius() {
        return this.radius;
    }

    /** Fixed render scale (kept as a getter so the renderer does not need to know the source). */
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
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("Fuse")) {
            this.fuse = nbt.getInt("Fuse");
        }
        if (nbt.contains("Radius")) {
            this.radius = nbt.getFloat("Radius");
        }
        // Old saves carried a "Scale" tag; the size is a fixed constant now, so it is ignored.
        this.stack = ItemStack.fromNbt(nbt.getCompound("Item"));
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Fuse", this.fuse);
        nbt.putFloat("Radius", this.radius);
        NbtCompound itemTag = new NbtCompound();
        this.stack.writeNbt(itemTag);
        nbt.put("Item", itemTag);
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    /** Thrower used by the card system to attribute projectile / explosion damage. */
    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
