package com.su.bomber;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/** 爆破师 1 技能 粘性炸弹: right-click to throw, never consumed, 5 s (100 tick) reuse cooldown. */
public class StickyBombItem extends Item {
    public StickyBombItem(Properties properties) {
        super(properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer = new TrackingBombItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);

        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL,
                0.7F, 1.05F / (world.random.nextFloat() * 0.4F + 0.8F));

        if (!world.isClientSide) {
            StickyBombEntity bomb = new StickyBombEntity(world, user);
            ((ServerLevel) world).addFreshEntity(bomb);
        }

        user.getCooldowns().addCooldown(this, 100);
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }
}
