package com.su.bomber;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.List;
import java.util.function.Consumer;

/** Throws a small homing bomb ({@link TrackingBombEntity}); its reuse cooldown is fixed at 5 ticks. */
public class TrackingBombItem extends Item {
    public TrackingBombItem(Properties properties) {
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
            TrackingBombEntity bomb = new TrackingBombEntity(world, user);
            bomb.setItem(stack.copyWithCount(1));
            bomb.throwAt(user, 0.95F);
            // Bombs are unlimited: throwing one never consumes the stack.
            ((ServerLevel) world).addFreshEntity(bomb);
        }

        // Fixed cooldown: 5 ticks.
        user.getCooldowns().addCooldown(this, 5);
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.bomber.tracking_bomb.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
