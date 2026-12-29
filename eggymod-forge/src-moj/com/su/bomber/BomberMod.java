package com.su.bomber;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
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

    /** Internal hand-display item only: never obtainable, renders the 3D bomb mesh in MOBA mode. */
    public static final RegistryObject<Item> HELD_BOMB = ITEMS.register("held_bomb",
            () -> new HeldBombItem(new Item.Properties().stacksTo(1)));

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

    public static final RegistryObject<EntityType<DxlanCubeEntity>> DXLAN_CUBE = ENTITIES.register("dxlan_cube",
            () -> EntityType.Builder.<DxlanCubeEntity>of(DxlanCubeEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("bomber:dxlan_cube"));

    public static final RegistryObject<EntityType<GravityBombEntity>> DXLAN_GRAVITY = ENTITIES.register("dxlan_gravity",
            () -> EntityType.Builder.<GravityBombEntity>of(GravityBombEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("bomber:dxlan_gravity"));

    public static final RegistryObject<EntityType<DxlanLaserEntity>> DXLAN_LASER = ENTITIES.register("dxlan_laser",
            () -> EntityType.Builder.<DxlanLaserEntity>of(DxlanLaserEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(24)
                    .updateInterval(1)
                    .build("bomber:dxlan_laser"));

    public static final RegistryObject<EntityType<DxlanStormEntity>> DXLAN_STORM = ENTITIES.register("dxlan_storm",
            () -> EntityType.Builder.<DxlanStormEntity>of(DxlanStormEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.8F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("bomber:dxlan_storm"));

    /** Called once from the merged mod constructor after the client-only guard. */
    public static void init() {
        // Load config/bomber.properties before anything can spawn a thrown bomb.
        BomberConfig.load();
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(BomberClient::onRegisterRenderers);
        modBus.addListener(BomberClient::onRegisterKeys);
        LOGGER.info("Bomber ready: blast range {}, fuse {} ticks, tracking radius {} (edit config/bomber.properties or press F8)",
                BomberConfig.explosionRange, BomberConfig.fuseTicks,
                BomberConfig.trackingRadius);
    }

}
