package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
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
 * 技能1 投掷咸鱼: a salted fish thrown straight ahead; it spins rapidly around its vertical axis
 * while flying, deals 25 damage to the first creature it touches and vanishes on impact, after a
 * fixed flight distance or after hitting a block.
 */
public class XianyuEntity extends Entity {
    public static final float DAMAGE = 25.0F;
    private static final double SPEED = 1.15D;
    private static final double MAX_DISTANCE = 16.0D;
    private static final int MAX_TICKS = 40;

    @Nullable
    private Entity owner;
    private double travelled;

    public XianyuEntity(EntityType<? extends XianyuEntity> type, World world) {
        super(type, world);
    }

    public XianyuEntity(World world, LivingEntity thrower) {
        this(BomberMod.XIANYU, world);
        this.owner = thrower;
        float pitch = thrower.getPitch();
        float yaw = thrower.getYaw();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;
        double dx = -MathHelper.sin(radYaw) * MathHelper.cos(radPitch);
        double dy = -MathHelper.sin(radPitch);
        double dz = MathHelper.cos(radYaw) * MathHelper.cos(radPitch);
        this.setVelocity(dx * SPEED, dy * SPEED, dz * SPEED);
        this.setYaw(yaw);
        this.setPitch(pitch);
        double sx = thrower.getX() + dx * 0.5D;
        double sz = thrower.getZ() + dz * 0.5D;
        double sy = thrower.getEyeY() - 0.25D;
        this.setPosition(sx, sy, sz);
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
        if (this.age > MAX_TICKS) {
            this.discard();
            return;
        }
        Vec3d velocity = this.getVelocity();
        Vec3d pos = this.getPos();
        this.move(MovementType.SELF, velocity);
        this.travelled += this.getPos().distanceTo(pos);
        if (this.horizontalCollision || this.verticalCollision || this.isOnGround()
                || this.travelled >= MAX_DISTANCE) {
            this.discard();
            return;
        }
        LivingEntity victim = this.findContact(world);
        if (victim != null) {
            this.hit(world, victim);
            this.discard();
        }
    }

    private void hit(World world, LivingEntity target) {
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
        target.damage(source, damage);
        Vec3d v = this.getVelocity();
        double len = Math.hypot(v.x, v.z);
        if (len > 1.0E-3D) {
            target.setVelocity(v.x / len * 0.25D, 0.12D, v.z / len * 0.25D);
        }
        DxheiHooks.sound("skill1_hit");
    }

    @Nullable
    private LivingEntity findContact(World world) {
        Box box = this.getBoundingBox().expand(0.35D);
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
        this.travelled = nbt.getDouble("Travelled");
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putDouble("Travelled", this.travelled);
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
