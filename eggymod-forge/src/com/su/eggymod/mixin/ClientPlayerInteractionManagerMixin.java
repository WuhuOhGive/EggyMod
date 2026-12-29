package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.MobaKeys;
import com.su.eggymod.SuMobaEgg;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MOBA mode (魔鬼蛋 / 蛋小黑 / MOBA 爆破师) refuses every world interaction and inventory slot
 * click: no block placing, no block/entity interaction, no off-hand item use and no moving items
 * into the off-hand or rearranging the locked inventory. The character state machines read the
 * mouse buttons directly instead, so all vanilla item use and attacks stay out of the way.
 */
@Mixin(net.minecraft.client.multiplayer.MultiPlayerGameMode.class)
public abstract class ClientPlayerInteractionManagerMixin {

    private static boolean eggymod$moba() {
        return DevilEgg.active() || DxheiEgg.active() || SuMobaEgg.active() || DxlanEgg.active();
    }

    /** {@code interactBlock} - placing blocks and using blocks (doors, chests, buttons...). */
    @Inject(method = "m_233732_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                        CallbackInfoReturnable<InteractionResult> cir) {
        if (MobaKeys.PASS != null && eggymod$moba()) {
            cir.setReturnValue((InteractionResult) MobaKeys.PASS);
            cir.cancel();
        }
    }

    /** {@code interactEntity} - right-clicking an entity (villagers, horses, item frames...). */
    @Inject(method = "m_105226_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractEntity(Player player, Entity entity, InteractionHand hand,
                                         CallbackInfoReturnable<InteractionResult> cir) {
        if (MobaKeys.PASS != null && eggymod$moba()) {
            cir.setReturnValue((InteractionResult) MobaKeys.PASS);
            cir.cancel();
        }
    }

    /** {@code interactEntityAtLocation} - the precise-hit variant, tried before the plain one. */
    @Inject(method = "m_105230_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractEntityAt(Player player, Entity entity,
                                           EntityHitResult hit, InteractionHand hand,
                                           CallbackInfoReturnable<InteractionResult> cir) {
        if (MobaKeys.PASS != null && eggymod$moba()) {
            cir.setReturnValue((InteractionResult) MobaKeys.PASS);
            cir.cancel();
        }
    }

    /** {@code interactItem} - no item may be used in MOBA mode (both hands). */
    @Inject(method = "m_233721_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noOffhandUse(Player player, InteractionHand hand,
                                     CallbackInfoReturnable<InteractionResult> cir) {
        if (MobaKeys.PASS != null && eggymod$moba()) {
            cir.setReturnValue((InteractionResult) MobaKeys.PASS);
            cir.cancel();
        }
    }

    /** {@code clickSlot} - the whole inventory is locked in MOBA mode. */
    @Inject(method = "m_171799_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noOffhandSlot(int syncId, int slotId, int button,
                                      ClickType actionType, Player player, CallbackInfo ci) {
        if (eggymod$moba()) {
            ci.cancel();
        }
    }
}
