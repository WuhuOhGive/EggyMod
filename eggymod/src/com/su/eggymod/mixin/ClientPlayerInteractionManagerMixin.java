package com.su.eggymod.mixin;

import com.su.eggymod.BombItems;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import net.minecraft.class_1268;
import net.minecraft.class_1269;
import net.minecraft.class_1297;
import net.minecraft.class_1657;
import net.minecraft.class_1713;
import net.minecraft.class_3965;
import net.minecraft.class_3966;
import net.minecraft.class_636;
import net.minecraft.class_746;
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
@Mixin(class_636.class)
public abstract class ClientPlayerInteractionManagerMixin {

    /** {@code interactBlock} - placing blocks and using blocks (doors, chests, buttons...). */
    @Inject(method = "method_2896", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractBlock(class_746 player, class_1268 hand, class_3965 hit,
                                        CallbackInfoReturnable<class_1269> cir) {
        if (BombItems.PASS != null && (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active())) {
            cir.setReturnValue((class_1269) BombItems.PASS);
            cir.cancel();
        }
    }

    /** {@code interactEntity} - right-clicking an entity (villagers, horses, item frames...). */
    @Inject(method = "method_2905", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractEntity(class_1657 player, class_1297 entity, class_1268 hand,
                                         CallbackInfoReturnable<class_1269> cir) {
        if (BombItems.PASS != null && (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active())) {
            cir.setReturnValue((class_1269) BombItems.PASS);
            cir.cancel();
        }
    }

    /** {@code interactEntityAtLocation} - the precise-hit variant, tried before the plain one. */
    @Inject(method = "method_2917", at = @At("HEAD"), cancellable = true)
    private void eggymod$noInteractEntityAt(class_1657 player, class_1297 entity,
                                           class_3966 hit, class_1268 hand,
                                           CallbackInfoReturnable<class_1269> cir) {
        if (BombItems.PASS != null && (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active())) {
            cir.setReturnValue((class_1269) BombItems.PASS);
            cir.cancel();
        }
    }

    /**
     * {@code interactItem} - only the main hand may use an item (that is the bomb throw), and that
     * call is also how the throw animation learns a bomb left the hand. 魔鬼蛋 mode never uses
     * items at all.
     */
    @Inject(method = "method_2919", at = @At("HEAD"), cancellable = true)
    private void eggymod$noOffhandUse(class_1657 player, class_1268 hand,
                                     CallbackInfoReturnable<class_1269> cir) {
        if (BombItems.PASS == null) {
            return;
        }
        if (DevilEgg.active() || DxheiEgg.active()) {
            cir.setReturnValue((class_1269) BombItems.PASS);
            cir.cancel();
            return;
        }
        if (!BombItems.holdingNow()) {
            return;
        }
        if (BombItems.isOffHand(hand)) {
            cir.setReturnValue((class_1269) BombItems.PASS);
            cir.cancel();
        } else {
            BombItems.noteMainHandUse();
        }
    }

    /**
     * {@code clickSlot} - no moving items into the off-hand slot (index 45 of the player handler);
     * in 魔鬼蛋 mode every slot click is refused while the inventory is locked.
     */
    @Inject(method = "method_2906", at = @At("HEAD"), cancellable = true)
    private void eggymod$noOffhandSlot(int syncId, int slotId, int button,
                                      class_1713 actionType, class_1657 player, CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active() || (syncId == 0 && slotId == 45 && BombItems.holdingNow())) {
            ci.cancel();
        }
    }
}
