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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 蛋小蓝 技能3 头脑风暴: skids along the ground as a hex ball and unfolds on contact with a block
 * or creature; the unfolded zone deals 45 + 50% spell attack every 0.5 s for 5 s inside 5 blocks.
 */
public class DxlanStormEntity extends Entity {
    public static final int STATE_BALL = 0;
    public static final int STATE_EXPAND = 1;
    public static final int STATE_EXIT = 2;

    public static final double BALL_SPEED = 0.40D;
    public static final double BALL_GRAVITY = 0.04D;
    public static final int BALL_MAX_TICKS = 16;
    public static final double EXPAND_RADIUS = 5.0D;
    public static final double EXPAND_HEIGHT = 3.5D;
    public static final int EXPAND_TICKS = 100;
    public static final int DAMAGE_INTERVAL = 10;
    public static final int EXIT_TICKS = 10;
    public static final float DAMAGE_FLAT = 45.0F;
    public static final float DAMAGE_RATIO = 0.50F;

    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(DxlanStormEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE_AT =
            SynchedEntityData.defineId(DxlanStormEntity.class, EntityDataSerializers.INT);

    private Entity owner;
    private boolean damagedAtExpand;
    private int lastHitTick = -1;
    /** Client-side local tick origin of the current state (immune to server/client age offset). */
    private int clientState = -1;
    private int clientStateAt;

    public DxlanStormEntity(EntityType<? extends DxlanStormEntity> type, Level world) {
        super(type, world);
        // The unfolded hex zone is far larger than the entity hitbox: never let frustum culling
        // drop it just because the small hitbox left the screen.
        this.noCulling = true;
    }

    public DxlanStormEntity(Level world, LivingEntity thrower) {
        this(BomberMod.DXLAN_STORM.get(), world);
        this.owner = thrower;
        float yaw = thrower.getYRot();
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        this.setYRot(yaw);
        double sx = thrower.getX() + dx * 0.8D;
        double sz = thrower.getZ() + dz * 0.8D;
        double sy = thrower.getY() + 0.35D;
        this.setPos(sx, sy, sz);
        this.setDeltaMovement(dx * BALL_SPEED, 0.0D, dz * BALL_SPEED);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(STATE, STATE_BALL);
        this.entityData.define(STATE_AT, 0);
    }

    public int getState() {
        return this.entityData.get(STATE);
    }

    public int getStateAt() {
        return this.entityData.get(STATE_AT);
    }

    private void setState(int state, int at) {
        this.entityData.set(STATE, state);
        this.entityData.set(STATE_AT, at);
    }

    private void syncClientState() {
        int state = this.getState();
        if (state != this.clientState) {
            this.clientState = state;
            this.clientStateAt = this.tickCount;
        }
    }

    /** Ticks elapsed since the current state began, using a local origin on the client. */
    public float stateElapsed(float tickDelta) {
        int base = this.getStateAt();
        if (this.level().isClientSide && this.clientState >= 0) {
            base = this.clientStateAt;
        }
        return this.tickCount - base + tickDelta;
    }

    @Override
    public void tick() {
        super.tick();
        Level world = this.level();
        if (world.isClientSide) {
            this.syncClientState();
            return;
        }
        int state = this.getState();
        if (state == STATE_BALL) {
            Vec3 v = this.getDeltaMovement();
            Vec3 next = new Vec3(v.x, v.y - BALL_GRAVITY, v.z);
            this.setDeltaMovement(next);
            this.move(MoverType.SELF, next);
            if (this.horizontalCollision || this.findContact(world) != null || this.tickCount >= BALL_MAX_TICKS) {
                this.expand(world);
                return;
            }
            if (this.onGround()) {
                this.setDeltaMovement(v.x, 0.0D, v.z);
            }
            return;
        }
        if (state == STATE_EXPAND) {
            int elapsed = this.tickCount - this.getStateAt();
            if (elapsed >= EXPAND_TICKS) {
                this.setState(STATE_EXIT, this.tickCount);
                this.lastHitTick = -1;
                return;
            }
            if (elapsed > 0 && elapsed % DAMAGE_INTERVAL == 0 && elapsed != this.lastHitTick) {
                this.lastHitTick = elapsed;
                this.damageTargets(world);
            }
            return;
        }
        if (this.tickCount - this.getStateAt() >= EXIT_TICKS) {
            this.discard();
        }
    }

    private void expand(Level world) {
        if (this.getState() != STATE_BALL) {
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.setState(STATE_EXPAND, this.tickCount);
        this.damagedAtExpand = true;
        this.lastHitTick = 0;
        this.damageTargets(world);
        DxheiHooks.sound("dxlan_storm_expand");
        if (world instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.5D, this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(),
                    60, EXPAND_RADIUS * 0.6D, EXPAND_HEIGHT * 0.25D, EXPAND_RADIUS * 0.6D, 0.02D);
        }
    }

    private void damageTargets(Level world) {
        double r = EXPAND_RADIUS;
        AABB box = new AABB(this.getX() - r, this.getY() - EXPAND_HEIGHT, this.getZ() - r,
                this.getX() + r, this.getY() + EXPAND_HEIGHT + 1.0D, this.getZ() + r);
        DamageSource source = this.damageSource(world);
        float damage = DxheiHooks.spell(this.owner, DAMAGE_FLAT, DAMAGE_RATIO, false);
        if (damage < 0.0F) {
            damage = DAMAGE_FLAT;
        }
        boolean killed = false;
        for (Entity entity : world.getEntities(this, box, this::isValidTarget)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double dx = living.getX() - this.getX();
            double dz = living.getZ() - this.getZ();
            if (Math.hypot(dx, dz) > r + 0.4D) {
                continue;
            }
            double dy = living.getY() - this.getY();
            if (dy < -EXPAND_HEIGHT || dy > EXPAND_HEIGHT + 1.0D) {
                continue;
            }
            boolean wasAlive = living.isAlive();
            boolean hurt = living.hurt(source, damage);
            if (hurt && wasAlive && !living.isAlive()) {
                killed = true;
            }
        }
        if (killed) {
            DxheiHooks.sound("dxlan_kill");
        }
        if (world instanceof ServerLevel server && this.random.nextInt(2) == 0) {
            server.sendParticles(ParticleTypes.ENCHANT, this.getX(), this.getY() + 1.2D, this.getZ(),
                    8, r * 0.45D, 1.2D, r * 0.45D, 0.4D);
        }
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

    private DamageSource damageSource(Level world) {
        if (this.owner instanceof Player player) {
            return world.damageSources().playerAttack(player);
        }
        if (this.owner instanceof LivingEntity living) {
            return world.damageSources().mobAttack(living);
        }
        return world.damageSources().generic();
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity == this.owner || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof ArmorStand) {
            return false;
        }
        return !(living instanceof Player player && player.getAbilities().instabuild);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.entityData.set(STATE, nbt.getInt("StormState"));
        this.entityData.set(STATE_AT, nbt.getInt("StormStateAt"));
        this.lastHitTick = nbt.getInt("StormLastHit");
        this.damagedAtExpand = nbt.getBoolean("StormDamaged");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putInt("StormState", this.getState());
        nbt.putInt("StormStateAt", this.getStateAt());
        nbt.putInt("StormLastHit", this.lastHitTick);
        nbt.putBoolean("StormDamaged", this.damagedAtExpand);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
