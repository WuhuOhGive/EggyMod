package com.su.bomber;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Four craftable card vouchers (blue / purple / rainbow / equipment) under the {@code eggymod}
 * namespace. Recipes live in {@code data/eggymod/recipes/}, textures in
 * {@code assets/eggymod/textures/item/}.
 */
public final class CardItems {

    public static final Item CARD_BLUE = new Item(new Item.Settings().maxCount(64));
    public static final Item CARD_PURPLE = new Item(new Item.Settings().maxCount(64));
    public static final Item CARD_RAINBOW = new Item(new Item.Settings().maxCount(64));
    public static final Item CARD_EQUIPMENT = new Item(new Item.Settings().maxCount(64));

    private CardItems() {
    }

    public static void register() {
        Registry.register(Registries.ITEM, new Identifier("eggymod", "card_blue"), CARD_BLUE);
        Registry.register(Registries.ITEM, new Identifier("eggymod", "card_purple"), CARD_PURPLE);
        Registry.register(Registries.ITEM, new Identifier("eggymod", "card_rainbow"), CARD_RAINBOW);
        Registry.register(Registries.ITEM, new Identifier("eggymod", "card_equipment"), CARD_EQUIPMENT);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            entries.add(CARD_BLUE);
            entries.add(CARD_PURPLE);
            entries.add(CARD_RAINBOW);
            entries.add(CARD_EQUIPMENT);
        });
    }
}
