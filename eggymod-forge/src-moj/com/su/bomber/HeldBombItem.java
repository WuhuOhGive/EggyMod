package com.su.bomber;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/**
 * Internal hand-display item for the MOBA 爆破师: never obtainable or craftable, it exists so the
 * player's hand can render the baked bomb mesh while in MOBA mode (main hand appears to hold a
 * bomb although the inventory is locked and empty of bombs).
 */
public class HeldBombItem extends Item {
    public HeldBombItem(Properties properties) {
        super(properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer = new BombItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }
}
