package com.su.bomber;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 蛋小蓝 技能3 头脑风暴: thrown forward as a hex ball that skids along the ground (up to
 * {@link #BALL_MAX_TICKS} ticks / ~6 blocks) and unfolds as soon as it runs into a block or a
 * creature. The unfolded zone stays for 5 s and damages every creature inside
 * {@link #EXPAND_RADIUS} blocks for 45 + 50% spell attack once every 0.5 s, then plays its exit
 * animation and disappears.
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

    private static final TrackedData<Integer> STATE =
            DataTracker.registerData(DxlanStormEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> STATE_AT =
            DataTracker.registerData(DxlanStormEntity.class, TrackedDataHandlerRegistry.INTEGER);

    @Nullable
    private Entity owner;
    private boolean damagedAtExpand;
    private int lastHitTick = -1;
    /** Client-side local tick origin of the current state (immune to server/client age offset). */
    private int clientState = -1;
    private int clientStateAt;

    public DxlanStormEntity(EntityType<? extends DxlanStormEntity> type, World world) {
        super(type, world);
        // The unfolded hex zone is far larger than the entity hitbox: never let frustum culling
        // drop it just because the small hitbox left the screen.
        this.ignoreCameraFrustum = true;
    }

    public DxlanStormEntity(World world, LivingEntity thrower) {
        this(BomberMod.DXLAN_STORM, world);
        this.owner = thrower;
        float yaw = thrower.getYaw();
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        this.setYaw(yaw);
        double sx = thrower.getX() + dx * 0.8D;
        double sz = thrower.getZ() + dz * 0.8D;
        double sy = thrower.getY() + 0.35D;
        this.setPosition(sx, sy, sz);
        this.setVelocity(dx * BALL_SPEED, 0.0D, dz * BALL_SPEED);
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, STATE_BALL);
        this.dataTracker.startTracking(STATE_AT, 0);
    }

    public int getState() {
        return this.dataTracker.get(STATE);
    }

    /** Age (ticks) at which the current state started; the renderer keys its clips off this. */
    public int getStateAt() {
        return this.dataTracker.get(STATE_AT);
    }

    private void setState(int state, int at) {
        this.dataTracker.set(STATE, state);
        this.dataTracker.set(STATE_AT, at);
    }

    private void syncClientState() {
        int state = this.getState();
        if (state != this.clientState) {
            this.clientState = state;
            this.clientStateAt = this.age;
        }
    }

    /** Ticks elapsed since the current state began, using a local origin on the client. */
    public float stateElapsed(float tickDelta) {
        int base = this.getStateAt();
        if (this.getWorld().isClient && this.clientState >= 0) {
            base = this.clientStateAt;
        }
        return this.age - base + tickDelta;
    }

    @Override
    public void tick() {
        super.tick();
        World world = this.getWorld();
        if (world.isClient) {
            this.syncClientState();
            return;
        }
        int state = this.getState();
        if (state == STATE_BALL) {
            Vec3d v = this.getVelocity();
            Vec3d next = new Vec3d(v.x, v.y - BALL_GRAVITY, v.z);
            this.setVelocity(next);
            this.move(MovementType.SELF, next);
            if (this.horizontalCollision || this.findContact(world) != null || this.age >= BALL_MAX_TICKS) {
                this.expand(world);
                return;
            }
            if (this.isOnGround()) {
                // Skid along the floor without losing forward speed.
                this.setVelocity(v.x, 0.0D, v.z);
            }
            return;
        }
        if (state == STATE_EXPAND) {
            int elapsed = this.age - this.getStateAt();
            if (elapsed >= EXPAND_TICKS) {
                this.setState(STATE_EXIT, this.age);
                this.lastHitTick = -1;
                return;
            }
            if (elapsed > 0 && elapsed % DAMAGE_INTERVAL == 0 && elapsed != this.lastHitTick) {
                this.lastHitTick = elapsed;
                this.damageTargets(world);
            }
            return;
        }
        if (this.age - this.getStateAt() >= EXIT_TICKS) {
            this.discard();
        }
    }

    private void expand(World world) {
        if (this.getState() != STATE_BALL) {
            return;
        }
        this.setVelocity(0.0D, 0.0D, 0.0D);
        this.setState(STATE_EXPAND, this.age);
        this.damagedAtExpand = true;
        this.lastHitTick = 0;
        this.damageTargets(world);
        DxheiHooks.sound("dxlan_storm_expand");
        if (world instanceof ServerWorld server) {
            server.spawnParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.5D, this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.spawnParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(),
                    60, EXPAND_RADIUS * 0.6D, EXPAND_HEIGHT * 0.25D, EXPAND_RADIUS * 0.6D, 0.02D);
        }
    }

    private void damageTargets(World world) {
        double r = EXPAND_RADIUS;
        Box box = new Box(this.getX() - r, this.getY() - EXPAND_HEIGHT, this.getZ() - r,
                this.getX() + r, this.getY() + EXPAND_HEIGHT + 1.0D, this.getZ() + r);
        DamageSource source = this.damageSource(world);
        float damage = DxheiHooks.spell(this.owner, DAMAGE_FLAT, DAMAGE_RATIO, false);
        if (damage < 0.0F) {
            damage = DAMAGE_FLAT;
        }
        boolean killed = false;
        for (Entity entity : world.getOtherEntities(this, box, this::isValidTarget)) {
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
            boolean hurt = living.damage(source, damage);
            if (hurt && wasAlive && !living.isAlive()) {
                killed = true;
            }
        }
        if (killed) {
            DxheiHooks.sound("dxlan_kill");
        }
        if (world instanceof ServerWorld server && this.random.nextInt(2) == 0) {
            server.spawnParticles(ParticleTypes.ENCHANT, this.getX(), this.getY() + 1.2D, this.getZ(),
                    8, r * 0.45D, 1.2D, r * 0.45D, 0.4D);
        }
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

    private DamageSource damageSource(World world) {
        if (this.owner instanceof PlayerEntity player) {
            return world.getDamageSources().playerAttack(player);
        }
        if (this.owner instanceof LivingEntity living) {
            return world.getDamageSources().mobAttack(living);
        }
        return world.getDamageSources().generic();
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity == this.owner || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof ArmorStandEntity) {
            return false;
        }
        return !(living instanceof PlayerEntity player && player.getAbilities().creativeMode);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        this.dataTracker.set(STATE, nbt.getInt("StormState"));
        this.dataTracker.set(STATE_AT, nbt.getInt("StormStateAt"));
        this.lastHitTick = nbt.getInt("StormLastHit");
        this.damagedAtExpand = nbt.getBoolean("StormDamaged");
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("StormState", this.getState());
        nbt.putInt("StormStateAt", this.getStateAt());
        nbt.putInt("StormLastHit", this.lastHitTick);
        nbt.putBoolean("StormDamaged", this.damagedAtExpand);
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    public LivingEntity getThrower() {
        return this.owner instanceof LivingEntity ? (LivingEntity) this.owner : null;
    }
}
