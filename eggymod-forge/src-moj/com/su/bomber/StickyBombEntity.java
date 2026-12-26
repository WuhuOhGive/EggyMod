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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 爆破师 1 技能 粘性炸弹 (Forge mirror of the Fabric entity).
 */
public class StickyBombEntity extends Entity {

    public static final int FUSE_TICKS = 100;
    private static final int FLIGHT_TIMEOUT = 120;
    private static final double GRAVITY = 0.035D;
    private static final double THROW_SPEED = 1.02D;
    private static final double THROW_UP = 0.16D;
    public static final float FLAT_DAMAGE = 12.0F;
    public static final float RATIO_DAMAGE = 0.75F;
    public static final float STACK_BONUS = 0.25F;
    public static final int MAX_STACKS = 4;
    public static final double SLOW_AMOUNT = 0.30D;
    public static final double ICON_HEIGHT = 0.45D;
    private static final UUID SLOW_UUID = UUID.fromString("c3a1d2e4-5b6f-4a70-9d11-8e2f0a5b6c7d");

    private static final EntityDataAccessor<Integer> VICTIM_ID =
            SynchedEntityData.defineId(StickyBombEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STACKS =
            SynchedEntityData.defineId(StickyBombEntity.class, EntityDataSerializers.INT);

    private Entity owner;
    private LivingEntity victim;
    private int attachedTicks;
    private int flightTicks;
    private boolean slowApplied;
    private boolean stickyCounted;
    private boolean cleaned;
    private boolean exploding;

    public StickyBombEntity(EntityType<? extends StickyBombEntity> type, Level world) {
        super(type, world);
    }

    public StickyBombEntity(Level world, LivingEntity thrower) {
        this(BomberMod.STICKY_BOMB_ENTITY.get(), world);
        this.owner = thrower;
        float pitch = thrower.getXRot();
        float yaw = thrower.getYRot();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;
        double dx = -Mth.sin(radYaw) * Mth.cos(radPitch);
        double dy = -Mth.sin(radPitch);
        double dz = Mth.cos(radYaw) * Mth.cos(radPitch);
        this.setDeltaMovement(dx * THROW_SPEED, dy * THROW_SPEED + THROW_UP, dz * THROW_SPEED);
        this.setYRot(yaw);
        this.setXRot(pitch);
        double offset = 0.35D;
        double sx = thrower.getX() + dx * offset;
        double sz = thrower.getZ() + dz * offset;
        double sy = Math.min(thrower.getEyeY() - 0.15D, thrower.getY() + 0.85D);
        this.setPos(sx, sy, sz);
        for (int i = 0; i < 8 && !world.isUnobstructed(this); i++) {
            sy -= 0.1D;
            this.setPos(sx, sy, sz);
        }
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(VICTIM_ID, -1);
        this.entityData.define(STACKS, 0);
    }

    public boolean isAttached() {
        return this.entityData.get(VICTIM_ID) >= 0;
    }

    public int getVictimId() {
        return this.entityData.get(VICTIM_ID);
    }

    public int getStacks() {
        return this.entityData.get(STACKS);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity living ? living : null;
    }

    @Override
    public void tick() {
        super.tick();
        Level world = this.level();
        if (world.isClientSide) {
            if (this.isAttached()) {
                Entity v = world.getEntity(this.getVictimId());
                if (v != null) {
                    this.setPos(v.getX(), v.getY() + v.getBbHeight() + ICON_HEIGHT, v.getZ());
                }
            }
            return;
        }

        int vid = this.getVictimId();
        if (vid >= 0) {
            this.tickAttached(world, vid);
            return;
        }

        if (++this.flightTicks > FLIGHT_TIMEOUT) {
            this.discard();
            return;
        }
        Vec3 v = this.getDeltaMovement();
        v = new Vec3(v.x * 0.99D, v.y - GRAVITY, v.z * 0.99D);
        this.setDeltaMovement(v);
        this.move(MoverType.SELF, v);

        LivingEntity target = this.findContact(world);
        if (target != null) {
            this.attachTo(target);
            return;
        }
        if (this.horizontalCollision || this.verticalCollision || this.onGround()) {
            if (world instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.POOF, this.getX(), this.getY(0.5D), this.getZ(),
                        5, 0.12D, 0.12D, 0.12D, 0.01D);
            }
            this.discard();
        }
    }

    private void tickAttached(Level world, int vid) {
        LivingEntity v = this.victim;
        if (v == null || v.getId() != vid || v.isRemoved() || !v.isAlive()) {
            Entity e = world.getEntity(vid);
            if (e instanceof LivingEntity living && living.isAlive()) {
                this.victim = living;
                v = living;
            }
        }
        if (v == null || v.isRemoved() || !v.isAlive() || v.isSpectator()) {
            this.discard();
            return;
        }
        this.victim = v;
        this.setPos(v.getX(), v.getY() + v.getBbHeight() + ICON_HEIGHT, v.getZ());
        this.attachedTicks++;
        if (this.attachedTicks >= FUSE_TICKS) {
            this.explode();
        }
    }

    private LivingEntity findContact(Level world) {
        AABB search = this.getBoundingBox().inflate(0.25D);
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity e : world.getEntities(this, search, this::isValidTarget)) {
            if (!(e instanceof LivingEntity living)) {
                continue;
            }
            double d = living.distanceToSqr(this);
            if (d < bestSq) {
                bestSq = d;
                best = living;
            }
        }
        return best;
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity == this.owner || !living.isAlive() || living.isSpectator() || living.isRemoved()) {
            return false;
        }
        return !(living instanceof Player player && player.getAbilities().instabuild);
    }

    private void attachTo(LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator()) {
            return;
        }
        this.victim = target;
        this.entityData.set(VICTIM_ID, target.getId());
        this.entityData.set(STACKS, 0);
        this.attachedTicks = 0;
        this.setDeltaMovement(Vec3.ZERO);
        this.setPos(target.getX(), target.getY() + target.getBbHeight() + ICON_HEIGHT, target.getZ());
        this.applySlow(target);
        if (this.owner instanceof LivingEntity thrower) {
            this.countSticky(thrower);
        }
        StickyBombManager.attach(this, target);
    }

    private void applySlow(LivingEntity target) {
        try {
            AttributeInstance inst = target.getAttribute(Attributes.MOVEMENT_SPEED);
            if (inst != null) {
                inst.removeModifier(SLOW_UUID);
                inst.addTransientModifier(new AttributeModifier(SLOW_UUID, "bomber_sticky_slow",
                        -SLOW_AMOUNT, AttributeModifier.Operation.MULTIPLY_TOTAL));
                this.slowApplied = true;
            }
        } catch (Throwable ignored) {
        }
    }

    private void removeSlow(LivingEntity target) {
        if (!this.slowApplied || target == null) {
            return;
        }
        this.slowApplied = false;
        try {
            AttributeInstance inst = target.getAttribute(Attributes.MOVEMENT_SPEED);
            if (inst != null) {
                inst.removeModifier(SLOW_UUID);
            }
        } catch (Throwable ignored) {
        }
    }

    private void countSticky(LivingEntity thrower) {
        if (!this.stickyCounted && thrower != null) {
            this.stickyCounted = true;
            DxheiHooks.sticky(thrower, 1);
        }
    }

    void onOwnerDamaged(Entity attacker) {
        if (this.exploding || this.level().isClientSide || !this.isAttached()) {
            return;
        }
        if (this.owner == null || attacker != this.owner) {
            return;
        }
        int stacks = this.getStacks() + 1;
        this.entityData.set(STACKS, stacks);
        if (stacks >= MAX_STACKS) {
            this.explode();
        }
    }

    void silentDetach() {
        this.cleanup();
        this.discard();
    }

    private void explode() {
        if (this.exploding || this.level().isClientSide) {
            return;
        }
        this.exploding = true;
        Level world = this.level();
        LivingEntity target = this.victim;
        int stacks = this.getStacks();
        Entity thrower = this.owner;
        this.cleanup();
        if (target != null && target.isAlive()) {
            float base = DxheiHooks.formula(thrower, FLAT_DAMAGE, RATIO_DAMAGE, false);
            if (base < 0.0F) {
                base = FLAT_DAMAGE + RATIO_DAMAGE * 10.0F;
            }
            float damage = base * (1.0F + STACK_BONUS * stacks);
            DamageSource source;
            if (thrower instanceof Player player) {
                source = world.damageSources().playerAttack(player);
            } else if (thrower instanceof LivingEntity living) {
                source = world.damageSources().mobAttack(living);
            } else {
                source = world.damageSources().generic();
            }
            target.hurt(source, damage);
        }
        world.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.NEUTRAL, 0.9F, 1.3F);
        if (world instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.sendParticles(ParticleTypes.POOF, this.getX(), this.getY(), this.getZ(),
                    6, 0.2D, 0.2D, 0.2D, 0.02D);
        }
        this.discard();
    }

    private void cleanup() {
        if (this.cleaned || this.level().isClientSide) {
            return;
        }
        this.cleaned = true;
        StickyBombManager.remove(this);
        this.removeSlow(this.victim);
        if (this.stickyCounted && this.owner != null) {
            this.stickyCounted = false;
            DxheiHooks.sticky(this.owner, -1);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        this.cleanup();
        super.remove(reason);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.contains("Victim")) {
            this.entityData.set(VICTIM_ID, nbt.getInt("Victim"));
        }
        if (nbt.contains("Stacks")) {
            this.entityData.set(STACKS, nbt.getInt("Stacks"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("Victim", this.getVictimId());
        nbt.putInt("Stacks", this.getStacks());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
