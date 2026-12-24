package com.su.eggymod.mixin;

import com.su.eggymod.BombItems;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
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
 * Right click while a bomber bomb is held: no block placing, no block/entity interaction, no
 * off-hand item use and no moving items into the off-hand. The bomb itself is thrown by the
 * main-hand {@code interactItem} path, which stays open.
 *
 * <p>In 魔鬼蛋 mode every one of these (and any slot click) is refused outright: the player may
 * not interact with the world, use items, attack or rearrange the locked inventory.</p>
 */
@Mixin(net.minecraft.client.multiplayer.MultiPlayerGameMode.class)
public abstract class ClientPlayerInteractionManagerMixin {

    /** {@code interactBlock} - placing blocks and using blocks (doors, chests, buttons...). */
    @Inject(method = "m_233732_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractBlock(net.minecraft.client.player.LocalPlayer player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit,
                                        CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (BombItems.PASS != null && (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active())) {
            cir.setReturnValue((net.minecraft.world.InteractionResult) BombItems.PASS);
            cir.cancel();
        }
    }

    /** {@code interactEntity} - right-clicking an entity (villagers, horses, item frames...). */
    @Inject(method = "m_105226_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractEntity(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity, net.minecraft.world.InteractionHand hand,
                                         CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (BombItems.PASS != null && (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active())) {
            cir.setReturnValue((net.minecraft.world.InteractionResult) BombItems.PASS);
            cir.cancel();
        }
    }

    /** {@code interactEntityAtLocation} - the precise-hit variant, tried before the plain one. */
    @Inject(method = "m_105230_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractEntityAt(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity,
                                           net.minecraft.world.phys.EntityHitResult hit, net.minecraft.world.InteractionHand hand,
                                           CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (BombItems.PASS != null && (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active())) {
            cir.setReturnValue((net.minecraft.world.InteractionResult) BombItems.PASS);
            cir.cancel();
        }
    }

    /**
     * {@code interactItem} - only the main hand may use an item (that is the bomb throw), and that
     * call is also how the throw animation learns a bomb left the hand. 魔鬼蛋 mode never uses
     * items at all.
     */
    @Inject(method = "m_233721_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noOffhandUse(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                                     CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (BombItems.PASS == null) {
            return;
        }
        if (DevilEgg.active() || DxheiEgg.active()) {
            cir.setReturnValue((net.minecraft.world.InteractionResult) BombItems.PASS);
            cir.cancel();
            return;
        }
        if (!BombItems.holdingNow()) {
            return;
        }
        if (BombItems.isOffHand(hand)) {
            cir.setReturnValue((net.minecraft.world.InteractionResult) BombItems.PASS);
            cir.cancel();
        } else {
            BombItems.noteMainHandUse();
        }
    }

    /**
     * {@code clickSlot} - no moving items into the off-hand slot (index 45 of the player handler);
     * in 魔鬼蛋 mode every slot click is refused while the inventory is locked.
     */
    @Inject(method = "m_171799_", at = @At("HEAD"), cancellable = true)
    private void eggymod$noOffhandSlot(int syncId, int slotId, int button,
                                      net.minecraft.world.inventory.ClickType actionType, net.minecraft.world.entity.player.Player player, CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active() || (syncId == 0 && slotId == 45 && BombItems.holdingNow())) {
            ci.cancel();
        }
    }
}
