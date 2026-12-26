package com.su.bomber.mixin;

import com.su.bomber.ThrownBombEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla explosions compute entity damage as {@code (impact² + impact) / 2 × 7 × (2 × power) + 1},
 * which ties the damage to the explosion power — and our blast-range slider is exactly that power.
 * To keep the ultimate bomb's damage fixed at 1.5× TNT no matter how wide the blast is, intercept
 * the one {@code damage} call in {@code Explosion.collectBlocksAndDamageEntities} and substitute
 * {@link ThrownBombEntity#blastDamage}. Block breaking, knockback, particles and every other
 * explosion source (vanilla TNT, creepers, ...) are left untouched.
 */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow
    @Final
    private double x;
    @Shadow
    @Final
    private double y;
    @Shadow
    @Final
    private double z;
    @Shadow
    @Final
    private float power;

    @Redirect(
            method = "collectBlocksAndDamageEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z"
            )
    )
    private boolean bomber$fixedBlastDamage(Entity entity, DamageSource source, float amount) {
        Explosion self = (Explosion) (Object) this;
        if (self.getEntity() instanceof ThrownBombEntity) {
            ThrownBombEntity bomb = (ThrownBombEntity) self.getEntity();
            if (bomb.isOwner(entity)) {
                return false;
            }
            Vec3d center = new Vec3d(this.x, this.y, this.z);
            double radius = this.power * 2.0F;
            double distance = Math.sqrt(entity.squaredDistanceTo(center));
            double exposure = Explosion.getExposure(center, entity);
            double impact = (1.0D - distance / radius) * exposure;
            amount = ThrownBombEntity.blastDamage(impact, bomb.getThrower());
            if (amount <= 0.0F) {
                return false;
            }
        }
        return entity.damage(source, amount);
    }

    /**
     * The thrower is also exempt from the blast's knockback (vanilla applies it even when the
     * damage call is skipped), so their own ultimate bomb can never launch or hurt them.
     */
    @Redirect(
            method = "collectBlocksAndDamageEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setVelocity(Lnet/minecraft/util/math/Vec3d;)V"
            )
    )
    private void bomber$noSelfKnockback(Entity entity, Vec3d motion) {
        Explosion self = (Explosion) (Object) this;
        if (self.getEntity() instanceof ThrownBombEntity) {
            if (((ThrownBombEntity) self.getEntity()).isOwner(entity)) {
                return;
            }
        }
        entity.setVelocity(motion);
    }
}
