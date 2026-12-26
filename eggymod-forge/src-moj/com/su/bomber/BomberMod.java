package com.su.bomber;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge registration for the bomber half of the merged mod. Registry ids keep the {@code bomber:}
 * namespace (items, entities, creative tab, model and texture paths), so all assets under
 * {@code assets/bomber} and {@code data/bomber} stay valid unchanged.
 */
public class BomberMod {
    public static final String MOD_ID = "bomber";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    public static final RegistryObject<Item> BOMB = ITEMS.register("bomb",
            () -> new BombItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> TRACKING_BOMB = ITEMS.register("tracking_bomb",
            () -> new TrackingBombItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> STICKY_BOMB = ITEMS.register("sticky_bomb",
            () -> new StickyBombItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<EntityType<ThrownBombEntity>> THROWN_BOMB = ENTITIES.register("thrown_bomb",
            () -> EntityType.Builder.<ThrownBombEntity>of(ThrownBombEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.8F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("bomber:thrown_bomb"));

    public static final RegistryObject<EntityType<TrackingBombEntity>> TRACKING_BOMB_ENTITY = ENTITIES.register("thrown_tracking_bomb",
            () -> EntityType.Builder.<TrackingBombEntity>of(TrackingBombEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("bomber:thrown_tracking_bomb"));

    public static final RegistryObject<EntityType<StickyBombEntity>> STICKY_BOMB_ENTITY = ENTITIES.register("sticky_bomb",
            () -> EntityType.Builder.<StickyBombEntity>of(StickyBombEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("bomber:sticky_bomb"));

    public static final RegistryObject<EntityType<XianyuEntity>> XIANYU = ENTITIES.register("xianyu",
            () -> EntityType.Builder.<XianyuEntity>of(XianyuEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("bomber:xianyu"));

    public static final RegistryObject<EntityType<JingxiaheziEntity>> JINGXIAHEZI = ENTITIES.register("jingxiahezi",
            () -> EntityType.Builder.<JingxiaheziEntity>of(JingxiaheziEntity::new, MobCategory.MISC)
                    .sized(0.9F, 1.0F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("bomber:jingxiahezi"));

    public static final RegistryObject<CreativeModeTab> ITEM_GROUP = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(BOMB.get()))
                    .title(Component.translatable("itemGroup.bomber.main"))
                    .displayItems((context, entries) -> {
                        entries.accept(BOMB.get());
                        entries.accept(TRACKING_BOMB.get());
                        entries.accept(STICKY_BOMB.get());
                    })
                    .build());

    /** Called once from the merged mod constructor after the client-only guard. */
    public static void init() {
        // Load config/bomber.properties before anything can spawn a thrown bomb.
        BomberConfig.load();
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        TABS.register(modBus);
        modBus.addListener(BomberMod::onBuildContents);
        modBus.addListener(BomberClient::onRegisterRenderers);
        modBus.addListener(BomberClient::onRegisterKeys);
        LOGGER.info("Bomber ready: blast range {}, fuse {} ticks, tracking radius {} (edit config/bomber.properties or press F8)",
                BomberConfig.explosionRange, BomberConfig.fuseTicks,
                BomberConfig.trackingRadius);
    }

    private static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        // Also drop them into the vanilla Tools tab so they are easy to find.
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(BOMB);
            event.accept(TRACKING_BOMB);
            event.accept(STICKY_BOMB);
        }
    }
}
