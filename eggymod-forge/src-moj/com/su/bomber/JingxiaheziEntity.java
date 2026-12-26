package com.su.bomber;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 技能3 惊吓箱: a jack-in-the-box thrown forward. FLYING -> LANDED (first frame, 5 s) or
 * TRIGGERED (appear animation, 30 damage + 3-block control for 2 s).
 */
public class JingxiaheziEntity extends Entity {
    public static final int STATE_FLYING = 0;
    public static final int STATE_LANDED = 1;
    public static final int STATE_TRIGGERED = 2;

    private static final double SPEED = 0.72D;
    private static final double UPWARD = 0.18D;
    private static final double GRAVITY = 0.04D;
    public static final int CONTROL_TICKS = 40;
    public static final int LANDED_LIFETIME_TICKS = 100;
    public static final double CONTROL_RADIUS = 3.0D;
    public static final double CONTROL_SPEED = 0.26D;
    public static final float DAMAGE = 30.0F;
    public static final float APPEAR_SECONDS = 1.467F;

    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(JingxiaheziEntity.class, EntityDataSerializers.INT);

    private Entity owner;
    private int landedTicks;
    private int triggeredTicks;

    public JingxiaheziEntity(EntityType<? extends JingxiaheziEntity> type, Level world) {
        super(type, world);
    }

    public JingxiaheziEntity(Level world, LivingEntity thrower) {
        this(BomberMod.JINGXIAHEZI.get(), world);
        this.owner = thrower;
        float pitch = thrower.getXRot();
        float yaw = thrower.getYRot();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;
        double dx = -Mth.sin(radYaw) * Mth.cos(radPitch);
        double dy = -Mth.sin(radPitch);
        double dz = Mth.cos(radYaw) * Mth.cos(radPitch);
        this.setDeltaMovement(dx * SPEED, Math.max(dy * SPEED, 0.0D) + UPWARD, dz * SPEED);
        this.setYRot(yaw);
        double sx = thrower.getX() + dx * 0.5D;
        double sz = thrower.getZ() + dz * 0.5D;
        double sy = thrower.getEyeY() - 0.35D;
        this.setPos(sx, sy, sz);
        for (int i = 0; i < 8 && !world.isUnobstructed(this); i++) {
            sy -= 0.1D;
            this.setPos(sx, sy, sz);
        }
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(STATE, STATE_FLYING);
    }

    public int getState() {
        return this.entityData.get(STATE);
    }

    private void setState(int state) {
        this.entityData.set(STATE, state);
    }

    public int getTriggeredTicks() {
        return this.triggeredTicks;
    }

    @Override
    public void tick() {
        super.tick();
        Level world = this.level();
        int state = this.getState();
        if (state == STATE_TRIGGERED) {
            this.triggeredTicks++;
        } else if (state == STATE_LANDED) {
            this.landedTicks++;
        }
        if (world.isClientSide) {
            return;
        }
        if (state == STATE_FLYING) {
            Vec3 v = this.getDeltaMovement();
            double vy = v.y - GRAVITY;
            Vec3 next = new Vec3(v.x, vy, v.z);
            this.setDeltaMovement(next);
            this.move(MoverType.SELF, next);
            if (this.horizontalCollision || this.verticalCollision || this.onGround()) {
                this.land();
                return;
            }
            LivingEntity hit = this.findContact(world, 0.3D);
            if (hit != null) {
                this.trigger(world);
            }
            return;
        }
        if (state == STATE_LANDED) {
            LivingEntity hit = this.findContact(world, 0.25D);
            if (hit != null) {
                this.trigger(world);
                return;
            }
            if (this.landedTicks > LANDED_LIFETIME_TICKS) {
                this.discard();
            }
            return;
        }
        this.applyControl(world);
        if (this.triggeredTicks > CONTROL_TICKS) {
            this.discard();
        }
    }

    private void land() {
        this.setDeltaMovement(Vec3.ZERO);
        this.setState(STATE_LANDED);
        this.landedTicks = 0;
    }

    private void trigger(Level world) {
        if (this.getState() == STATE_TRIGGERED) {
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.setState(STATE_TRIGGERED);
        this.triggeredTicks = 0;
        this.damageTargets(world);
        this.applyControl(world);
        DxheiHooks.sound("box_hit");
    }

    private void damageTargets(Level world) {
        double r = CONTROL_RADIUS;
        AABB box = new AABB(this.getX() - r, this.getY() - r, this.getZ() - r,
                this.getX() + r, this.getY() + r, this.getZ() + r);
        DamageSource source;
        if (this.owner instanceof Player player) {
            source = world.damageSources().playerAttack(player);
        } else if (this.owner instanceof LivingEntity living) {
            source = world.damageSources().mobAttack(living);
        } else {
            source = world.damageSources().generic();
        }
        float damage = DxheiHooks.formula(this.owner, 10.0F, 1.00F, false);
        if (damage < 0.0F) {
            damage = DAMAGE;
        }
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double dx = living.getX() - this.getX();
            double dz = living.getZ() - this.getZ();
            if (Math.hypot(dx, dz) > r) {
                continue;
            }
            living.hurt(source, damage);
        }
    }

    private void applyControl(Level world) {
        double r = CONTROL_RADIUS;
        AABB box = new AABB(this.getX() - r, this.getY() - r, this.getZ() - r,
                this.getX() + r, this.getY() + r, this.getZ() + r);
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double dx = living.getX() - this.getX();
            double dz = living.getZ() - this.getZ();
            double dist = Math.hypot(dx, dz);
            if (dist > r) {
                continue;
            }
            if (dist < 1.0E-3D) {
                dx = this.random.nextDouble() - 0.5D;
                dz = this.random.nextDouble() - 0.5D;
                dist = Math.max(1.0E-3D, Math.hypot(dx, dz));
            }
            if (living instanceof Mob mob) {
                mob.setTarget(null);
                mob.setAggressive(false);
            }
            Vec3 cur = living.getDeltaMovement();
            living.setDeltaMovement(dx / dist * CONTROL_SPEED, cur.y, dz / dist * CONTROL_SPEED);
            living.hurtMarked = true;
        }
    }

    private LivingEntity findContact(Level world, double expand) {
        AABB box = this.getBoundingBox().inflate(expand);
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity == this.owner || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        return !(living instanceof Player player && player.getAbilities().instabuild);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.setState(nbt.getInt("BoxState"));
        this.landedTicks = nbt.getInt("LandedTicks");
        this.triggeredTicks = nbt.getInt("TriggeredTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("BoxState", this.getState());
        nbt.putInt("LandedTicks", this.landedTicks);
        nbt.putInt("TriggeredTicks", this.triggeredTicks);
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
