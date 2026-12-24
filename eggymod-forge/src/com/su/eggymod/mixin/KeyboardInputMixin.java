package com.su.eggymod.mixin;

import com.su.eggymod.BombItems;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Input filtering for the two special modes, right after {@code Input.tick} has sampled the keys:
 *
 * <ul>
 *   <li>bomber bomb in hand: sneaking is cleared, so no crouch pose, sneak speed, sneak camera
 *       height or MmdSkin sneak layer;</li>
 *   <li>魔鬼蛋 mode: sneaking is cleared the same way (crouching is forbidden) and while one of
 *       the three skills runs every movement input - forward/sideways, the four pressing flags
 *       and jump - is zeroed, which freezes the player in place for the skill.</li>
 * </ul>
 *
 * <p>Because {@code ClientPlayerEntity.isSneaking()} is just a getter for the sneaking field,
 * clearing it here makes the player stand for every consumer.</p>
 */
@Mixin(net.minecraft.client.player.KeyboardInput.class)
public abstract class KeyboardInputMixin {

    @Inject(method = "m_214106_(ZF)V", at = @At("RETURN"))
    private void eggymod$filterInput(boolean slowDown, float factor, CallbackInfo ci) {
        net.minecraft.client.player.Input input = (net.minecraft.client.player.Input) (Object) this;
        boolean bomb = BombItems.holdingNow();
        boolean devil = DevilEgg.active() || DxheiEgg.active();
        if (bomb || devil) {
            input.f_108573_ = false;
        }
        if ((DevilEgg.active() && DevilEgg.locked()) || (DxheiEgg.active() && DxheiEgg.locked())) {
            input.f_108567_ = 0.0F;
            input.f_108566_ = 0.0F;
            input.f_108568_ = false;
            input.f_108569_ = false;
            input.f_108570_ = false;
            input.f_108571_ = false;
            input.f_108572_ = false;
        }
    }
}
