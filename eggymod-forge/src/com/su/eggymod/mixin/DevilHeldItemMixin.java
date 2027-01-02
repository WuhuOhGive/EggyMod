package com.su.eggymod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import com.su.eggymod.SuMobaHeld;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-person held item rendering:
 * <ul>
 *   <li>魔鬼蛋 / 蛋小黑 / 蛋小蓝 modes show no held item at all: every first-person item draw goes
 *       through {@code ItemInHandRenderer.renderArmWithItem}, so canceling it (for both hands) leaves
 *       the screen clean - the first-person arm is already hidden by {@link HideFirstPersonArmMixin};</li>
 *   <li>MOBA 爆破师 mode shows the internal display bomb in the main hand and nothing in the
 *       off-hand, although the real inventory holds no bomb.</li>
 * </ul>
 *
 * <p>The MOBA swap redirects the held-stack field reads in {@code m_109314_} (renderHandsWithItems)
 * instead of using {@code @ModifyArgs}: Forge's Mixin 0.8.5 generates an {@code Args$1} synthetic
 * class for ModifyArgs which the modlauncher class loader cannot resolve at runtime
 * ({@code NoClassDefFoundError: org/spongepowered/asm/synthetic/args/Args$1} when
 * {@code ItemInHandRenderer} is first loaded).</p>
 */
@Mixin(targets = "net.minecraft.client.renderer.ItemInHandRenderer")
public abstract class DevilHeldItemMixin {

    @Shadow
    @Final
    private ItemStack f_109300_;

    @Shadow
    @Final
    private ItemStack f_109301_;

    @Inject(method = "m_109371_", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideDevilHeldItem(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active() || DxlanEgg.active()) {
            ci.cancel();
        }
    }

    @Redirect(method = "m_109314_",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;f_109300_:Lnet/minecraft/world/item/ItemStack;",
                    opcode = Opcodes.GETFIELD))
    private ItemStack eggymod$suMobaMainHandItem(ItemInHandRenderer self) {
        if (SuMobaEgg.active()) {
            return SuMobaHeld.heldStack();
        }
        return this.f_109300_;
    }

    @Redirect(method = "m_109314_",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;f_109301_:Lnet/minecraft/world/item/ItemStack;",
                    opcode = Opcodes.GETFIELD))
    private ItemStack eggymod$suMobaOffHandItem(ItemInHandRenderer self) {
        if (SuMobaEgg.active()) {
            return ItemStack.f_41583_;
        }
        return this.f_109301_;
    }
}
