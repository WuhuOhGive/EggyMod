package com.su.bomber.mixin;

import com.su.bomber.ThrownBombEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla explosions compute entity damage from the explosion power, but the ultimate bomb's
 * damage is fixed at 1.5x TNT no matter how wide the blast-range slider sets the radius. Intercept
 * the single {@code hurt} call inside {@code Explosion.explode()} and substitute
 * {@link ThrownBombEntity#blastDamage}.
 *
 * <p>Shadow field names are written as SRG names on purpose: this class lives outside the
 * Minecraft mapping, so the build's Mojmap-to-SRG remapper leaves declared members alone.</p>
 */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow
    @Final
    private double f_46013_;
    @Shadow
    @Final
    private double f_46014_;
    @Shadow
    @Final
    private double f_46015_;
    @Shadow
    @Final
    private float f_46017_;

    @Redirect(
            method = "m_46061_",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z"
            )
    )
    private boolean bomber$fixedBlastDamage(Entity entity, DamageSource source, float amount) {
        Explosion self = (Explosion) (Object) this;
        if (self.getDirectSourceEntity() instanceof ThrownBombEntity) {
            if (((ThrownBombEntity) self.getDirectSourceEntity()).isOwner(entity)) {
                return false;
            }
            Vec3 center = new Vec3(this.f_46013_, this.f_46014_, this.f_46015_);
            double radius = this.f_46017_ * 2.0F;
            double distance = Math.sqrt(entity.distanceToSqr(center));
            double exposure = Explosion.getSeenPercent(center, entity);
            double impact = (1.0D - distance / radius) * exposure;
            amount = ThrownBombEntity.blastDamage(impact);
            if (amount <= 0.0F) {
                return false;
            }
        }
        return entity.hurt(source, amount);
    }

    /**
     * The thrower is also exempt from the blast's knockback (vanilla applies it even when the
     * hurt call is skipped), so their own ultimate bomb can never launch or hurt them.
     */
    @Redirect(
            method = "m_46061_",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;m_20256_(Lnet/minecraft/world/phys/Vec3;)V"
            )
    )
    private void bomber$noSelfKnockback(Entity entity, Vec3 motion) {
        Explosion self = (Explosion) (Object) this;
        if (self.getDirectSourceEntity() instanceof ThrownBombEntity) {
            if (((ThrownBombEntity) self.getDirectSourceEntity()).isOwner(entity)) {
                return;
            }
        }
        entity.setDeltaMovement(motion);
    }
}
