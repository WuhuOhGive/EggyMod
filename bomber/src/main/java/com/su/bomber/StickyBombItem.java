package com.su.bomber;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * 爆破师 1 技能 粘性炸弹: right-click to throw a sticky bomb ({@link StickyBombEntity});
 * never consumed, 5 s (100 tick) reuse cooldown.
 */
public class StickyBombItem extends Item {
    public StickyBombItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.NEUTRAL,
                0.7F, 1.05F / (world.random.nextFloat() * 0.4F + 0.8F));

        if (!world.isClient) {
            StickyBombEntity bomb = new StickyBombEntity(world, user);
            world.spawnEntity(bomb);
        }

        user.getItemCooldownManager().set(this, 100);
        return TypedActionResult.success(stack, world.isClient());
    }
}
