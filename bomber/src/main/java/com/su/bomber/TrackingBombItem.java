package com.su.bomber;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Throws a small homing bomb ({@link TrackingBombEntity}); its reuse cooldown is fixed at 5 ticks. */
public class TrackingBombItem extends Item {
    public TrackingBombItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.NEUTRAL,
                0.7F, 1.05F / (world.random.nextFloat() * 0.4F + 0.8F));

        if (!world.isClient) {
            TrackingBombEntity bomb = new TrackingBombEntity(world, user);
            bomb.setItem(stack.copyWithCount(1));
            bomb.throwAt(user, 0.95F);
            // Bombs are unlimited: throwing one never consumes the stack.
            world.spawnEntity(bomb);
        }

        // Fixed cooldown: 5 ticks.
        user.getItemCooldownManager().set(this, 5);
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("item.bomber.tracking_bomb.tooltip").formatted(Formatting.GRAY));
    }
}
