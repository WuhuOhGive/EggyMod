package com.su.bomber;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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

    private Entity owner;
    private double travelled;

    public XianyuEntity(EntityType<? extends XianyuEntity> type, Level world) {
        super(type, world);
    }

    public XianyuEntity(Level world, LivingEntity thrower) {
        this(BomberMod.XIANYU.get(), world);
        this.owner = thrower;
        float pitch = thrower.getXRot();
        float yaw = thrower.getYRot();
        float radPitch = pitch * 0.017453292F;
        float radYaw = yaw * 0.017453292F;
        double dx = -Mth.sin(radYaw) * Mth.cos(radPitch);
        double dy = -Mth.sin(radPitch);
        double dz = Mth.cos(radYaw) * Mth.cos(radPitch);
        this.setDeltaMovement(dx * SPEED, dy * SPEED, dz * SPEED);
        this.setYRot(yaw);
        this.setXRot(pitch);
        double sx = thrower.getX() + dx * 0.5D;
        double sz = thrower.getZ() + dz * 0.5D;
        double sy = thrower.getEyeY() - 0.25D;
        this.setPos(sx, sy, sz);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        Level world = this.level();
        if (world.isClientSide) {
            return;
        }
        if (this.tickCount > MAX_TICKS) {
            this.discard();
            return;
        }
        Vec3 velocity = this.getDeltaMovement();
        Vec3 pos = this.position();
        this.move(MoverType.SELF, velocity);
        this.travelled += this.position().distanceTo(pos);
        if (this.horizontalCollision || this.verticalCollision || this.onGround()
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

    private void hit(Level world, LivingEntity target) {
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
        target.hurt(source, damage);
        Vec3 v = this.getDeltaMovement();
        double len = Math.hypot(v.x, v.z);
        if (len > 1.0E-3D) {
            target.setDeltaMovement(v.x / len * 0.25D, 0.12D, v.z / len * 0.25D);
        }
        DxheiHooks.sound("skill1_hit");
    }

    private LivingEntity findContact(Level world) {
        AABB box = this.getBoundingBox().inflate(0.35D);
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
        this.travelled = nbt.getDouble("Travelled");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putDouble("Travelled", this.travelled);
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
