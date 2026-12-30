package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 蛋小蓝 普攻 智能平板: a homing 数码魔方. It is spawned already locked onto a target, steers
 * onto it and deals 100% physical attack on contact. If the target dies or escapes, it re-locks
 * the nearest creature within {@link #SEARCH_RANGE} blocks; with nothing left it fizzles out
 * harmlessly. Touching a block drops it without damage.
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
    /** Contact radius of the cube. */
    public static final double HIT_RADIUS = 0.45D;
    private static final float FALLBACK_DAMAGE = 10.0F;

    private int fuse = FUSE_TICKS;
    @Nullable
    private Entity owner;
    @Nullable
    private LivingEntity target;

    public DxlanCubeEntity(EntityType<? extends DxlanCubeEntity> type, World world) {
        super(type, world);
        this.setYaw(this.random.nextFloat() * 360.0F);
    }

    public DxlanCubeEntity(World world, LivingEntity thrower, Entity target) {
        this(BomberMod.DXLAN_CUBE, world);
        this.owner = thrower;
        if (target instanceof LivingEntity living) {
            this.target = living;
        }
        this.setYaw(thrower.getYaw());
        double sx = thrower.getX();
        double sy = thrower.getEyeY() - 0.14D;
        double sz = thrower.getZ();
        this.setPosition(sx, sy, sz);
        Vec3d dir = Vec3d.ZERO;
        if (this.target != null) {
            dir = this.target.getBoundingBox().getCenter().subtract(sx, sy, sz);
            double len = dir.length();
            if (len > 1.0E-3D) {
                dir = dir.multiply(1.0D / len);
            }
        }
        this.setVelocity(dir.x * 0.35D, dir.y * 0.35D + 0.05D, dir.z * 0.35D);
    }

    @Override
    protected void initDataTracker() {
    }

    @Override
    public void tick() {
        super.tick();
        World world = this.getWorld();
        if (world.isClient) {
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

        Vec3d velocity = this.getVelocity();
        if (this.age >= ARM_DELAY) {
            Vec3d toTarget = this.target.getBoundingBox().getCenter().subtract(this.getPos());
            double distance = toTarget.length();
            Vec3d direction = distance > 1.0E-4D ? toTarget.multiply(1.0D / distance) : Vec3d.ZERO;
            double approach = MathHelper.clamp(distance * 1.5D, 0.35D, CRUISE_SPEED);
            Vec3d desired = direction.multiply(approach);
            velocity = velocity.multiply(1.0D - TURN_RATE).add(desired.multiply(TURN_RATE));
            double speed = velocity.length();
            if (speed < MIN_SPEED) {
                velocity = (speed > 1.0E-4D ? velocity.multiply(1.0D / speed) : direction).multiply(MIN_SPEED);
            } else if (speed > MAX_SPEED) {
                velocity = velocity.multiply(MAX_SPEED / speed);
            }
        }
        this.setYaw((float) (Math.toDegrees(Math.atan2(-velocity.x, velocity.z))));
        this.setPitch((float) (Math.toDegrees(-Math.atan2(velocity.y, Math.hypot(velocity.x, velocity.z)))));
        this.setVelocity(velocity);
        this.move(MovementType.SELF, velocity);

        if (this.horizontalCollision || this.verticalCollision || this.isOnGround()) {
            LivingEntity victim = this.findContact(world);
            if (victim != null) {
                this.hit(world, victim);
            } else {
                this.discard();
            }
            return;
        }
        LivingEntity victim = this.findContact(world);
        if (victim != null) {
            this.hit(world, victim);
            return;
        }
        if ((this.age & 1) == 0 && world instanceof ServerWorld server) {
            server.spawnParticles(ParticleTypes.END_ROD, this.getX(), this.getBodyY(0.5D), this.getZ(),
                    1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    private void refreshTarget(World world) {
        if (this.target != null
                && (!this.target.isAlive() || this.target.isRemoved() || this.target.isSpectator())) {
            this.target = null;
        }
        if (this.target != null && this.age % RETARGET_INTERVAL != 0) {
            return;
        }
        double r = SEARCH_RANGE;
        Box box = new Box(this.getX() - r, this.getY() - r, this.getZ() - r,
                this.getX() + r, this.getY() + r, this.getZ() + r);
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double d = living.squaredDistanceTo(this);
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
        if (living instanceof ArmorStandEntity) {
            return false;
        }
        if (living instanceof PlayerEntity player && player.getAbilities().creativeMode) {
            return false;
        }
        return true;
    }

    @Nullable
    private LivingEntity findContact(World world) {
        double r = HIT_RADIUS;
        Box sphere = Box.of(this.getBoundingBox().getCenter(), r * 2.0D, r * 2.0D, r * 2.0D);
        Box search = sphere.expand(0.35D);
        LivingEntity fallback = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity entity : world.getOtherEntities(this, search, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!sphere.intersects(living.getBoundingBox().expand(0.12D))) {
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

    private DamageSource damageSource(World world) {
        if (this.owner instanceof PlayerEntity player) {
            return world.getDamageSources().playerAttack(player);
        }
        if (this.owner instanceof LivingEntity living) {
            return world.getDamageSources().mobAttack(living);
        }
        return world.getDamageSources().generic();
    }

    private void hit(World world, LivingEntity victim) {
        boolean wasAlive = victim.isAlive();
        float damage = DxheiHooks.formula(this.owner, 0.0F, 1.00F, true);
        if (damage < 0.0F) {
            damage = FALLBACK_DAMAGE;
        }
        boolean hurt = victim.damage(this.damageSource(world), damage);
        if (hurt) {
            DxheiHooks.sound("dxlan_cube_hit");
            if (wasAlive && !victim.isAlive()) {
                DxheiHooks.sound("dxlan_kill");
            }
        }
        if (world instanceof ServerWorld server) {
            server.spawnParticles(ParticleTypes.END_ROD, this.getX(), this.getBodyY(0.5D), this.getZ(),
                    6, 0.15D, 0.15D, 0.15D, 0.03D);
        }
        this.discard();
    }

    public float getScale() {
        return 0.30F;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("Fuse")) {
            this.fuse = nbt.getInt("Fuse");
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Fuse", this.fuse);
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
