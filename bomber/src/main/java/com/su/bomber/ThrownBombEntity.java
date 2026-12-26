package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The thrown ultimate bomb (大招炸弹): it is lobbed upward in an arc and goes off the moment it
 * touches any block - floor, wall or ceiling - as well as when the fuse runs out (for a bomb that
 * never lands, e.g. one that burns out in mid-air). Its blast size follows the 爆炸范围 slider,
 * while the damage it deals is always 1.5× a vanilla TNT blast (see {@link #blastDamage}).
 */
public class ThrownBombEntity extends Entity {
    private static final double GRAVITY = 0.038D;
    /**
     * Upward launch bias: the ultimate bomb is meant to be lobbed, so every throw carries
     * this much upward velocity on top of the aim (looking down only flattens the arc).
     */
    private static final double UPWARD_BIAS = 0.34D;

    /**
     * Point-blank damage of a vanilla TNT blast: impact 1, radius 4 × 2 = 8 →
     * (1² + 1) / 2 × 7 × 8 + 1 = 57. Shared with the tracking bomb (half of this).
     */
    public static final float TNT_BASE_DAMAGE = 57.0F;
    /** The ultimate bomb always deals 1.5× a TNT blast (85.5 at the centre). */
    public static final float DAMAGE_MULTIPLIER = 1.5F;
    /** TNT's blast radius (power 4 × 2): the coefficient in the fixed damage curve. */
    private static final double TNT_RADIUS = 8.0D;

    private static final TrackedData<Integer> FUSE =
            DataTracker.registerData(ThrownBombEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> SETTLED =
            DataTracker.registerData(ThrownBombEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    /**
     * Blast range (the vanilla explosion power) and fuse are snapshotted from
     * {@link BomberConfig} when the entity is created, so changing a slider later does not
     * retune bombs that are already flying.
     */
    private int fuse = BomberConfig.fuseTicks;
    private float range = BomberConfig.explosionRange;
    private boolean settled;
    private int bounces;
    private ItemStack stack = ItemStack.EMPTY;
    private LivingEntity owner;

    public ThrownBombEntity(EntityType<? extends ThrownBombEntity> type, World world) {
        super(type, world);
        this.setYaw(this.random.nextFloat() * 360.0F);
    }

    public ThrownBombEntity(World world, LivingEntity thrower) {
        this(BomberMod.THROWN_BOMB, world);
        this.setPosition(thrower.getX(), thrower.getEyeY() - 0.15D, thrower.getZ());
    }

    @Override
    protected void initDataTracker() {
        // Runs from the super constructor, before this class's field initialisers: read the
        // config statically instead of touching this.fuse.
        this.dataTracker.startTracking(FUSE, BomberConfig.fuseTicks);
        this.dataTracker.startTracking(SETTLED, false);
    }

    public void throwAt(LivingEntity thrower, float speed) {
        this.owner = thrower;
        float pitch = thrower.getPitch();
        float yaw = thrower.getYaw();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;

        double dx = -MathHelper.sin(radYaw) * MathHelper.cos(radPitch);
        double dy = -MathHelper.sin(radPitch);
        double dz = MathHelper.cos(radYaw) * MathHelper.cos(radPitch);

        // Biased upward: every throw gets the fixed upward lift, and a downward aim only
        // flattens the arc (dy clamped at 0) instead of throwing the bomb at your feet.
        // The tracking bomb keeps the plain aimed throw in TrackingBombEntity.
        double vy = Math.max(dy * speed, 0.0D) + UPWARD_BIAS;
        this.setVelocity(dx * speed, vy, dz * speed);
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
                SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.NEUTRAL, 0.9F, 1.15F);
    }

    @Override
    public void tick() {
        super.tick();

        World world = this.getWorld();
        if (world.isClient) {
            return;
        }

        if (this.fuse <= 0) {
            this.explode();
            return;
        }
        if (this.fuse > 0) {
            this.fuse--;
            this.dataTracker.set(FUSE, this.fuse);
        }

        Vec3d velocity = this.getVelocity();
        double vx = velocity.x;
        double vy = velocity.y - GRAVITY;
        double vz = velocity.z;

        this.move(MovementType.SELF, new Vec3d(vx, vy, vz));

        // Any block it touches - floor, wall or ceiling - sets it off on the spot.
        if (this.horizontalCollision || this.verticalCollision || this.isOnGround()) {
            this.explode();
            return;
        }

        this.setVelocity(vx, vy, vz);
    }

    public void explode() {
        World world = this.getWorld();
        if (!world.isClient) {
            world.createExplosion(this, this.getX(), this.getBodyY(0.0625D), this.getZ(),
                    this.range, World.ExplosionSourceType.TNT);
        }
        this.discard();
    }

    /**
     * Damage the blast deals to one entity, given the vanilla falloff term
     * {@code impact = (1 - distance / radius) * exposure} (0..1).
     *
     * <p>The peak at the blast centre is always 1.5 × TNT's 57 = 85.5, no matter how wide
     * 爆炸范围 is set: the slider widens the blast and its falloff radius, it never rescales
     * the damage. At the default range (4.0, same as TNT) this is exactly 1.5× what a TNT
     * blast would deal at the same spot. {@code ExplosionMixin} feeds this into vanilla's
     * damage call for explosions caused by this entity.</p>
     */
    public static float blastDamage(double impact) {
        return blastDamage(impact, null);
    }

    /**
     * 爆破师绝招 (大招炸弹) damage: 30 + 100% physical attack at the centre, falling off with the
     * vanilla distance/exposure term {@code tnt / 57}. Non-card throwers keep 1.5x TNT.
     */
    public static float blastDamage(double impact, @Nullable LivingEntity thrower) {
        if (impact <= 0.0D) {
            return 0.0F;
        }
        double tnt = 0.5D * (impact * impact + impact) * 7.0D * TNT_RADIUS + 1.0D;
        float max = DxheiHooks.formula(thrower, 30.0F, 1.00F, false);
        if (max < 0.0F) {
            max = (float) (TNT_BASE_DAMAGE * DAMAGE_MULTIPLIER);
        }
        return (float) (max * (tnt / TNT_BASE_DAMAGE));
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (this.getWorld().isClient) {
            return false;
        }
        // Hitting it lights it off immediately.
        if (source.getAttacker() instanceof PlayerEntity) {
            this.fuse = Math.min(this.fuse, 1);
            return true;
        }
        return false;
    }

    /** True when {@code entity} is the player who threw this bomb (never harmed by its own blast). */
    public boolean isOwner(Entity entity) {
        return entity != null && entity == this.owner;
    }

    public int getFuse() {
        return this.dataTracker.get(FUSE);
    }

    public boolean isSettled() {
        return this.dataTracker.get(SETTLED);
    }

    public int getBounces() {
        return this.bounces;
    }

    /** Stable resting angle per entity so it does not jitter between frames. */
    public float getRestYaw() {
        return (this.getId() * 47 % 360);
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
            this.dataTracker.set(FUSE, this.fuse);
        }
        if (nbt.contains("Range")) {
            this.range = nbt.getFloat("Range");
        } else if (nbt.contains("Power")) {
            // Old name from before the power slider became the blast-range slider.
            this.range = nbt.getFloat("Power");
        }
        this.settled = nbt.getBoolean("Settled");
        this.dataTracker.set(SETTLED, this.settled);
        this.bounces = nbt.getInt("Bounces");
        this.stack = ItemStack.fromNbt(nbt.getCompound("Item"));
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Fuse", this.fuse);
        nbt.putFloat("Range", this.range);
        nbt.putBoolean("Settled", this.settled);
        nbt.putInt("Bounces", this.bounces);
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
