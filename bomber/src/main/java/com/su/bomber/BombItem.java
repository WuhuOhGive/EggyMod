package com.su.bomber;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class BombItem extends Item {
    public BombItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.NEUTRAL,
                0.7F, 0.75F / (world.random.nextFloat() * 0.4F + 0.8F));

        DxheiHooks.ult(user);
        if (!world.isClient) {
            ThrownBombEntity bomb = new ThrownBombEntity(world, user);
            bomb.setItem(stack.copyWithCount(1));
            bomb.throwAt(user, 0.95F);
            // Bombs are unlimited: throwing one never consumes the stack.
            world.spawnEntity(bomb);
        }

        // Fixed cooldown: none.
        return TypedActionResult.success(stack, world.isClient());
    }
}
