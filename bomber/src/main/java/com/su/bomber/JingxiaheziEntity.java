package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 技能3 惊吓箱: a jack-in-the-box thrown forward.
 *
 * <ul>
 *   <li>FLYING: arcs forward; hitting a creature or any block stops it.</li>
 *   <li>LANDED: rests on its first frame for 5 s; any creature (other than the thrower) that
 *       touches it sets it off.</li>
 *   <li>TRIGGERED: plays the {@code appear} animation once; every creature within 3 blocks of
 *       the box takes 30 damage, loses its attack target and walks away from the box for 2 s.
 *       The box stops rendering after the 1.467 s animation and is removed once the 2 s are
 *       over.</li>
 * </ul>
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
    /** One-shot damage dealt when the box triggers. */
    public static final float DAMAGE = 30.0F;
    /** Ticks the appear clip lasts (1.467 s at 20 tps); after that the box is invisible. */
    public static final float APPEAR_SECONDS = 1.467F;

    private static final TrackedData<Integer> STATE =
            DataTracker.registerData(JingxiaheziEntity.class, TrackedDataHandlerRegistry.INTEGER);

    @Nullable
    private Entity owner;
    private int landedTicks;
    private int triggeredTicks;

    public JingxiaheziEntity(EntityType<? extends JingxiaheziEntity> type, World world) {
        super(type, world);
    }

    public JingxiaheziEntity(World world, LivingEntity thrower) {
        this(BomberMod.JINGXIAHEZI, world);
        this.owner = thrower;
        float pitch = thrower.getPitch();
        float yaw = thrower.getYaw();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;
        double dx = -MathHelper.sin(radYaw) * MathHelper.cos(radPitch);
        double dy = -MathHelper.sin(radPitch);
        double dz = MathHelper.cos(radYaw) * MathHelper.cos(radPitch);
        this.setVelocity(dx * SPEED, Math.max(dy * SPEED, 0.0D) + UPWARD, dz * SPEED);
        this.setYaw(yaw);
        double sx = thrower.getX() + dx * 0.5D;
        double sz = thrower.getZ() + dz * 0.5D;
        double sy = thrower.getEyeY() - 0.35D;
        this.setPosition(sx, sy, sz);
        for (int i = 0; i < 8 && !world.isSpaceEmpty(this); i++) {
            sy -= 0.1D;
            this.setPosition(sx, sy, sz);
        }
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, STATE_FLYING);
    }

    public int getState() {
        return this.dataTracker.get(STATE);
    }

    private void setState(int state) {
        this.dataTracker.set(STATE, state);
    }

    public int getTriggeredTicks() {
        return this.triggeredTicks;
    }

    @Override
    public void tick() {
        super.tick();
        World world = this.getWorld();
        int state = this.getState();
        if (state == STATE_TRIGGERED) {
            this.triggeredTicks++;
        } else if (state == STATE_LANDED) {
            this.landedTicks++;
        }
        if (world.isClient) {
            return;
        }
        if (state == STATE_FLYING) {
            Vec3d v = this.getVelocity();
            double vy = v.y - GRAVITY;
            Vec3d next = new Vec3d(v.x, vy, v.z);
            this.setVelocity(next);
            this.move(MovementType.SELF, next);
            if (this.horizontalCollision || this.verticalCollision || this.isOnGround()) {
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
        // triggered: keep steering every creature around the box away from it
        this.applyControl(world);
        if (this.triggeredTicks > CONTROL_TICKS) {
            this.discard();
        }
    }

    private void land() {
        this.setVelocity(0.0D, 0.0D, 0.0D);
        this.setState(STATE_LANDED);
        this.landedTicks = 0;
    }

    private void trigger(World world) {
        if (this.getState() == STATE_TRIGGERED) {
            return;
        }
        this.setVelocity(0.0D, 0.0D, 0.0D);
        this.setState(STATE_TRIGGERED);
        this.triggeredTicks = 0;
        this.damageTargets(world);
        this.applyControl(world);
        DxheiHooks.sound("box_hit");
    }

    private void damageTargets(World world) {
        double r = CONTROL_RADIUS;
        Box box = new Box(this.getX() - r, this.getY() - r, this.getZ() - r,
                this.getX() + r, this.getY() + r, this.getZ() + r);
        DamageSource source;
        if (this.owner instanceof PlayerEntity player) {
            source = world.getDamageSources().playerAttack(player);
        } else if (this.owner instanceof LivingEntity living) {
            source = world.getDamageSources().mobAttack(living);
        } else {
            source = world.getDamageSources().generic();
        }
        float damage = DxheiHooks.formula(this.owner, 10.0F, 1.00F, false);
        if (damage < 0.0F) {
            damage = DAMAGE;
        }
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double dx = living.getX() - this.getX();
            double dz = living.getZ() - this.getZ();
            if (Math.hypot(dx, dz) > r) {
                continue;
            }
            living.damage(source, damage);
        }
    }

    private void applyControl(World world) {
        double r = CONTROL_RADIUS;
        Box box = new Box(this.getX() - r, this.getY() - r, this.getZ() - r,
                this.getX() + r, this.getY() + r, this.getZ() + r);
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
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
            if (living instanceof MobEntity mob) {
                mob.setTarget(null);
                mob.setAttacking(false);
            }
            living.setVelocity(dx / dist * CONTROL_SPEED, living.getVelocity().y, dz / dist * CONTROL_SPEED);
            living.velocityModified = true;
        }
    }

    @Nullable
    private LivingEntity findContact(World world, double expand) {
        Box box = this.getBoundingBox().expand(expand);
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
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
        return !(living instanceof PlayerEntity player && player.getAbilities().creativeMode);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        this.setState(nbt.getInt("BoxState"));
        this.landedTicks = nbt.getInt("LandedTicks");
        this.triggeredTicks = nbt.getInt("TriggeredTicks");
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("BoxState", this.getState());
        nbt.putInt("LandedTicks", this.landedTicks);
        nbt.putInt("TriggeredTicks", this.triggeredTicks);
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
