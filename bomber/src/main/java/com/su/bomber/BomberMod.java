package com.su.bomber;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BomberMod implements ModInitializer {
    public static final String MOD_ID = "bomber";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final Item BOMB = new BombItem(new Item.Settings().maxCount(16));
    public static final Item TRACKING_BOMB = new TrackingBombItem(new Item.Settings().maxCount(16));
    public static final Item STICKY_BOMB = new StickyBombItem(new Item.Settings().maxCount(16));

    public static final EntityType<ThrownBombEntity> THROWN_BOMB = Registry.register(
            Registries.ENTITY_TYPE,
            id("thrown_bomb"),
            EntityType.Builder.<ThrownBombEntity>create(ThrownBombEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.8F, 0.8F)
                    .maxTrackingRange(4)
                    .trackingTickInterval(1)
                    .build("bomber:thrown_bomb"));

    public static final EntityType<TrackingBombEntity> TRACKING_BOMB_ENTITY = Registry.register(
            Registries.ENTITY_TYPE,
            id("thrown_tracking_bomb"),
            EntityType.Builder.<TrackingBombEntity>create(TrackingBombEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.5F, 0.5F)
                    .maxTrackingRange(4)
                    .trackingTickInterval(1)
                    .build("bomber:thrown_tracking_bomb"));

    public static final EntityType<StickyBombEntity> STICKY_BOMB_ENTITY = Registry.register(
            Registries.ENTITY_TYPE,
            id("sticky_bomb"),
            EntityType.Builder.<StickyBombEntity>create(StickyBombEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.4F, 0.4F)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .build("bomber:sticky_bomb"));

    public static final EntityType<XianyuEntity> XIANYU = Registry.register(
            Registries.ENTITY_TYPE,
            id("xianyu"),
            EntityType.Builder.<XianyuEntity>create(XianyuEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.6F, 0.6F)
                    .maxTrackingRange(4)
                    .trackingTickInterval(1)
                    .build("bomber:xianyu"));

    public static final EntityType<JingxiaheziEntity> JINGXIAHEZI = Registry.register(
            Registries.ENTITY_TYPE,
            id("jingxiahezi"),
            EntityType.Builder.<JingxiaheziEntity>create(JingxiaheziEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.9F, 1.0F)
                    .maxTrackingRange(4)
                    .trackingTickInterval(1)
                    .build("bomber:jingxiahezi"));

    public static final ItemGroup ITEM_GROUP = Registry.register(
            Registries.ITEM_GROUP,
            id("main"),
            FabricItemGroup.builder()
                    .icon(() -> new ItemStack(BOMB))
                    .displayName(Text.translatable("itemGroup.bomber.main"))
                    .entries((context, entries) -> {
                        entries.add(BOMB);
                        entries.add(TRACKING_BOMB);
                        entries.add(STICKY_BOMB);
                    })
                    .build());

    @Override
    public void onInitialize() {
        // Load config/bomber.properties before anything can spawn a thrown bomb.
        BomberConfig.load();
        Registry.register(Registries.ITEM, id("bomb"), BOMB);
        Registry.register(Registries.ITEM, id("tracking_bomb"), TRACKING_BOMB);
        Registry.register(Registries.ITEM, id("sticky_bomb"), STICKY_BOMB);
        CardItems.register();
        // Also drop them into the vanilla Tools tab so they are easy to find.
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            entries.add(BOMB);
            entries.add(TRACKING_BOMB);
            entries.add(STICKY_BOMB);
        });
        LOGGER.info("Bomber ready: blast range {}, fuse {} ticks, tracking radius {} (edit config/bomber.properties or press F8)",
                BomberConfig.explosionRange, BomberConfig.fuseTicks,
                BomberConfig.trackingRadius);
    }

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }
}
