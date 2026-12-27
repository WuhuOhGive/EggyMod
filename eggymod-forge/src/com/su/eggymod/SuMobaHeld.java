package com.su.eggymod;

import net.minecraft.world.item.ItemStack;

/**
 * Supplies the bomb item stack the 爆破师 MOBA mode renders in hand. The actual inventory holds
 * no bomb (the bomb items were removed); only this client-side display stack of the internal
 * {@code bomber:held_bomb} item is handed to the first-person and MmdSkin third-person renderers.
 */
public final class SuMobaHeld {

    private static volatile ItemStack cached;

    private SuMobaHeld() {
    }

    /** The display bomb stack (never null; {@code ItemStack.f_41583_} (EMPTY) if the item is unavailable). */
    public static ItemStack heldStack() {
        ItemStack stack = cached;
        if (stack != null) {
            return stack;
        }
        try {
            stack = new ItemStack(com.su.bomber.BomberMod.HELD_BOMB.get());
            cached = stack;
            return stack;
        } catch (Throwable t) {
            EggyMod.log("su moba held bomb unavailable: " + t);
            return ItemStack.f_41583_;
        }
    }
}
