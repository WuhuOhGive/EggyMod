package com.su.bomber;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The thrown ultimate bomb (大招炸弹): it is lobbed upward in an arc and goes off the moment it
 * touches any block - floor, wall or ceiling - as well as when the fuse runs out (for a bomb that
 * never lands, e.g. one that burns out in mid-air). Its blast size follows the 爆炸范围 slider,
 * while the damage it deals is always 1.5× a vanilla TNT blast (see {@link #blastDamage}).
 */
public class ThrownBombEntity extends Entity {
    private static final double GRAVITY = 0.038D;
    private static final double UPWARD_BIAS = 0.34D;

    public static final float TNT_BASE_DAMAGE = 57.0F;
    public static final float DAMAGE_MULTIPLIER = 1.5F;
    private static final double TNT_RADIUS = 8.0D;

    private static final EntityDataAccessor<Integer> FUSE =
            SynchedEntityData.defineId(ThrownBombEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SETTLED =
            SynchedEntityData.defineId(ThrownBombEntity.class, EntityDataSerializers.BOOLEAN);

    private int fuse = BomberConfig.fuseTicks;
    private float range = BomberConfig.explosionRange;
    private boolean settled;
    private int bounces;
    private ItemStack stack = ItemStack.EMPTY;
    private LivingEntity owner;

    public ThrownBombEntity(EntityType<? extends ThrownBombEntity> type, Level world) {
        super(type, world);
        this.setYRot(this.random.nextFloat() * 360.0F);
    }

    public ThrownBombEntity(Level world, LivingEntity thrower) {
        this(BomberMod.THROWN_BOMB.get(), world);
        this.setPos(thrower.getX(), thrower.getEyeY() - 0.15D, thrower.getZ());
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(FUSE, BomberConfig.fuseTicks);
        this.entityData.define(SETTLED, false);
    }

    public void throwAt(LivingEntity thrower, float speed) {
        this.owner = thrower;
        float pitch = thrower.getXRot();
        float yaw = thrower.getYRot();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;

        double dx = -Mth.sin(radYaw) * Mth.cos(radPitch);
        double dy = -Mth.sin(radPitch);
        double dz = Mth.cos(radYaw) * Mth.cos(radPitch);

        double vy = Math.max(dy * speed, 0.0D) + UPWARD_BIAS;
        this.setDeltaMovement(dx * speed, vy, dz * speed);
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
                SoundEvents.TNT_PRIMED, SoundSource.NEUTRAL, 0.9F, 1.15F);
    }

    @Override
    public void tick() {
        super.tick();

        Level world = this.level();
        if (world.isClientSide) {
            return;
        }

        if (this.fuse <= 0) {
            this.explode();
            return;
        }
        if (this.fuse > 0) {
            this.fuse--;
            this.entityData.set(FUSE, this.fuse);
        }

        Vec3 velocity = this.getDeltaMovement();
        double vx = velocity.x;
        double vy = velocity.y - GRAVITY;
        double vz = velocity.z;

        this.move(MoverType.SELF, new Vec3(vx, vy, vz));

        if (this.horizontalCollision || this.verticalCollision || this.onGround()) {
            this.explode();
            return;
        }

        this.setDeltaMovement(vx, vy, vz);
    }

    public void explode() {
        Level world = this.level();
        if (!world.isClientSide) {
            world.explode(this, this.getX(), this.getY(0.0625D), this.getZ(),
                    this.range, Level.ExplosionInteraction.TNT);
        }
        this.discard();
    }

    /**
     * Damage the blast deals to one entity, given the vanilla falloff term
     * {@code impact = (1 - distance / radius) * exposure} (0..1).
     */
    public static float blastDamage(double impact) {
        return blastDamage(impact, null);
    }

    /**
     * 爆破师绝招 (大招炸弹) damage: 30 + 100% physical attack at the centre, falling off with the
     * vanilla distance/exposure term {@code tnt / 57}. Non-card throwers keep 1.5x TNT.
     */
    public static float blastDamage(double impact, LivingEntity thrower) {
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
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide) {
            return false;
        }
        if (source.getEntity() instanceof Player) {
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
        return this.entityData.get(FUSE);
    }

    public boolean isSettled() {
        return this.entityData.get(SETTLED);
    }

    public int getBounces() {
        return this.bounces;
    }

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
    protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.contains("Fuse")) {
            this.fuse = nbt.getInt("Fuse");
            this.entityData.set(FUSE, this.fuse);
        }
        if (nbt.contains("Range")) {
            this.range = nbt.getFloat("Range");
        } else if (nbt.contains("Power")) {
            this.range = nbt.getFloat("Power");
        }
        this.settled = nbt.getBoolean("Settled");
        this.entityData.set(SETTLED, this.settled);
        this.bounces = nbt.getInt("Bounces");
        this.stack = ItemStack.of(nbt.getCompound("Item"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("Fuse", this.fuse);
        nbt.putFloat("Range", this.range);
        nbt.putBoolean("Settled", this.settled);
        nbt.putInt("Bounces", this.bounces);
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
