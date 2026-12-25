package com.su.eggymod;

import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Four craftable card vouchers (blue / purple / rainbow / equipment) under the {@code eggymod}
 * namespace. Recipes live in {@code data/eggymod/recipes/}, textures in
 * {@code assets/eggymod/textures/item/}.
 */
public final class CardItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, "eggymod");

    public static final RegistryObject<Item> CARD_BLUE = ITEMS.register("card_blue",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CARD_PURPLE = ITEMS.register("card_purple",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CARD_RAINBOW = ITEMS.register("card_rainbow",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CARD_EQUIPMENT = ITEMS.register("card_equipment",
            () -> new Item(new Item.Properties()));

    private CardItems() {
    }
}
