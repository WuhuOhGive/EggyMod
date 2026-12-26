package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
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

import java.util.UUID;

/**
 * 爆破师 1 技能 粘性炸弹:
 * <ul>
 *   <li>thrown in a short upward arc, reusing the tracking bomb mesh;</li>
 *   <li>hitting a creature sticks the bomb to it (touching a block just makes the bomb vanish);</li>
 *   <li>while stuck the victim is slowed 30% and the thrower gains 30% attack speed;</li>
 *   <li>each hit the thrower lands on the victim adds one stack (+25% explosion damage),
 *       the 4th hit explodes immediately; otherwise it explodes 5 s after sticking;</li>
 *   <li>explosion damage is 12 + 75% physical attack, multiplied by 1 + 0.25 * stacks;</li>
 *   <li>the four billboard textures 01..04 show the stack count (0..3) above the victim's head.</li>
 * </ul>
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

    private static final TrackedData<Integer> VICTIM_ID =
            DataTracker.registerData(StickyBombEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> STACKS =
            DataTracker.registerData(StickyBombEntity.class, TrackedDataHandlerRegistry.INTEGER);

    @Nullable
    private Entity owner;
    @Nullable
    private LivingEntity victim;
    private int attachedTicks;
    private int flightTicks;
    private boolean slowApplied;
    private boolean stickyCounted;
    private boolean cleaned;
    private boolean exploding;

    public StickyBombEntity(EntityType<? extends StickyBombEntity> type, World world) {
        super(type, world);
    }

    public StickyBombEntity(World world, LivingEntity thrower) {
        this(BomberMod.STICKY_BOMB_ENTITY, world);
        this.owner = thrower;
        float pitch = thrower.getPitch();
        float yaw = thrower.getYaw();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;
        double dx = -MathHelper.sin(radYaw) * MathHelper.cos(radPitch);
        double dy = -MathHelper.sin(radPitch);
        double dz = MathHelper.cos(radYaw) * MathHelper.cos(radPitch);
        this.setVelocity(dx * THROW_SPEED, dy * THROW_SPEED + THROW_UP, dz * THROW_SPEED);
        this.setYaw(yaw);
        this.setPitch(pitch);
        double offset = 0.35D;
        double sx = thrower.getX() + dx * offset;
        double sz = thrower.getZ() + dz * offset;
        double sy = Math.min(thrower.getEyeY() - 0.15D, thrower.getY() + 0.85D);
        this.setPosition(sx, sy, sz);
        for (int i = 0; i < 8 && !world.isSpaceEmpty(this); i++) {
            sy -= 0.1D;
            this.setPosition(sx, sy, sz);
        }
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(VICTIM_ID, -1);
        this.dataTracker.startTracking(STACKS, 0);
    }

    public boolean isAttached() {
        return this.dataTracker.get(VICTIM_ID) >= 0;
    }

    public int getVictimId() {
        return this.dataTracker.get(VICTIM_ID);
    }

    /** 0..3 while attached (4 explodes immediately so is never shown). */
    public int getStacks() {
        return this.dataTracker.get(STACKS);
    }

    @Nullable
    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity living ? living : null;
    }

    @Override
    public void tick() {
        super.tick();
        World world = this.getWorld();
        if (world.isClient) {
            if (this.isAttached()) {
                Entity v = world.getEntityById(this.getVictimId());
                if (v != null) {
                    this.setPosition(v.getX(), v.getY() + v.getHeight() + ICON_HEIGHT, v.getZ());
                }
            }
            return;
        }

        int vid = this.getVictimId();
        if (vid >= 0) {
            this.tickAttached(world, vid);
            return;
        }

        // Flight: short upward arc, touching a block just makes it disappear.
        if (++this.flightTicks > FLIGHT_TIMEOUT) {
            this.discard();
            return;
        }
        Vec3d v = this.getVelocity();
        v = new Vec3d(v.x * 0.99D, v.y - GRAVITY, v.z * 0.99D);
        this.setVelocity(v);
        this.move(net.minecraft.entity.MovementType.SELF, v);

        LivingEntity target = this.findContact(world);
        if (target != null) {
            this.attachTo(target);
            return;
        }
        if (this.horizontalCollision || this.verticalCollision || this.isOnGround()) {
            if (world instanceof ServerWorld server) {
                server.spawnParticles(ParticleTypes.POOF, this.getX(), this.getBodyY(0.5D), this.getZ(),
                        5, 0.12D, 0.12D, 0.12D, 0.01D);
            }
            this.discard();
        }
    }

    private void tickAttached(World world, int vid) {
        LivingEntity v = this.victim;
        if (v == null || v.getId() != vid || v.isRemoved() || !v.isAlive()) {
            if (world instanceof ServerWorld server) {
                Entity e = world.getEntityById(vid);
                if (e instanceof LivingEntity living && living.isAlive()) {
                    this.victim = living;
                    v = living;
                }
            }
        }
        if (v == null || v.isRemoved() || !v.isAlive() || v.isSpectator()) {
            this.discard();
            return;
        }
        this.victim = v;
        this.setPosition(v.getX(), v.getY() + v.getHeight() + ICON_HEIGHT, v.getZ());
        this.attachedTicks++;
        if (this.attachedTicks >= FUSE_TICKS) {
            this.explode();
        }
    }

    @Nullable
    private LivingEntity findContact(World world) {
        Box search = this.getBoundingBox().expand(0.25D);
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity e : world.getOtherEntities(this, search, this::isValidTarget)) {
            if (!(e instanceof LivingEntity living)) {
                continue;
            }
            double d = living.squaredDistanceTo(this);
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
        return !(living instanceof PlayerEntity player && player.getAbilities().creativeMode);
    }

    private void attachTo(LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator()) {
            return;
        }
        this.victim = target;
        this.dataTracker.set(VICTIM_ID, target.getId());
        this.dataTracker.set(STACKS, 0);
        this.attachedTicks = 0;
        this.setVelocity(0.0D, 0.0D, 0.0D);
        this.setPosition(target.getX(), target.getY() + target.getHeight() + ICON_HEIGHT, target.getZ());
        this.applySlow(target);
        if (this.owner instanceof LivingEntity thrower) {
            this.countSticky(thrower);
        }
        StickyBombManager.attach(this, target);
    }

    private void applySlow(LivingEntity target) {
        try {
            EntityAttributeInstance inst = target.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            if (inst != null) {
                inst.removeModifier(SLOW_UUID);
                inst.addTemporaryModifier(new EntityAttributeModifier(SLOW_UUID, "bomber_sticky_slow",
                        -SLOW_AMOUNT, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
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
            EntityAttributeInstance inst = target.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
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

    /** Called by {@link StickyBombManager} when the thrower damages the victim this bomb sticks to. */
    void onOwnerDamaged(Entity attacker) {
        if (this.exploding || this.getWorld().isClient || !this.isAttached()) {
            return;
        }
        if (this.owner == null || attacker != this.owner) {
            return;
        }
        int stacks = this.getStacks() + 1;
        this.dataTracker.set(STACKS, stacks);
        if (stacks >= MAX_STACKS) {
            this.explode();
        }
    }

    /** Replaced by a newer sticky bomb on the same victim: clean up without exploding. */
    void silentDetach() {
        this.cleanup();
        this.discard();
    }

    private void explode() {
        if (this.exploding || this.getWorld().isClient) {
            return;
        }
        this.exploding = true;
        World world = this.getWorld();
        LivingEntity target = this.victim;
        int stacks = this.getStacks();
        Entity thrower = this.owner;
        // Detach first so the explosion hit can never add another stack / retrigger this bomb.
        this.cleanup();
        if (target != null && target.isAlive()) {
            float base = DxheiHooks.formula(thrower, FLAT_DAMAGE, RATIO_DAMAGE, false);
            if (base < 0.0F) {
                base = FLAT_DAMAGE + RATIO_DAMAGE * 10.0F;
            }
            float damage = base * (1.0F + STACK_BONUS * stacks);
            DamageSource source;
            if (thrower instanceof PlayerEntity player) {
                source = world.getDamageSources().playerAttack(player);
            } else if (thrower instanceof LivingEntity living) {
                source = world.getDamageSources().mobAttack(living);
            } else {
                source = world.getDamageSources().generic();
            }
            target.damage(source, damage);
        }
        world.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.NEUTRAL, 0.9F, 1.3F);
        if (world instanceof ServerWorld server) {
            server.spawnParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.spawnParticles(ParticleTypes.POOF, this.getX(), this.getY(), this.getZ(),
                    6, 0.2D, 0.2D, 0.2D, 0.02D);
        }
        this.discard();
    }

    private void cleanup() {
        if (this.cleaned || this.getWorld().isClient) {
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
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("Victim")) {
            this.dataTracker.set(VICTIM_ID, nbt.getInt("Victim"));
        }
        if (nbt.contains("Stacks")) {
            this.dataTracker.set(STACKS, nbt.getInt("Stacks"));
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Victim", this.getVictimId());
        nbt.putInt("Stacks", this.getStacks());
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }
}
