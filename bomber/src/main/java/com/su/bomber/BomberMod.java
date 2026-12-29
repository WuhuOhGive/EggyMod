package com.su.bomber;

import net.fabricmc.api.ModInitializer;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BomberMod implements ModInitializer {
    public static final String MOD_ID = "bomber";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Internal hand-display item only: never obtainable, renders the 3D bomb mesh in MOBA mode. */
    public static final Item HELD_BOMB = new Item(new Item.Settings().maxCount(1));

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

    public static final EntityType<DxlanCubeEntity> DXLAN_CUBE = Registry.register(
            Registries.ENTITY_TYPE,
            id("dxlan_cube"),
            EntityType.Builder.<DxlanCubeEntity>create(DxlanCubeEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.4F, 0.4F)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .build("bomber:dxlan_cube"));

    public static final EntityType<GravityBombEntity> DXLAN_GRAVITY = Registry.register(
            Registries.ENTITY_TYPE,
            id("dxlan_gravity"),
            EntityType.Builder.<GravityBombEntity>create(GravityBombEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.6F, 0.6F)
                    .maxTrackingRange(8)
                    .trackingTickInterval(1)
                    .build("bomber:dxlan_gravity"));

    public static final EntityType<DxlanLaserEntity> DXLAN_LASER = Registry.register(
            Registries.ENTITY_TYPE,
            id("dxlan_laser"),
            EntityType.Builder.<DxlanLaserEntity>create(DxlanLaserEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.5F, 0.5F)
                    .maxTrackingRange(24)
                    .trackingTickInterval(1)
                    .build("bomber:dxlan_laser"));

    public static final EntityType<DxlanStormEntity> DXLAN_STORM = Registry.register(
            Registries.ENTITY_TYPE,
            id("dxlan_storm"),
            EntityType.Builder.<DxlanStormEntity>create(DxlanStormEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.8F, 0.8F)
                    .maxTrackingRange(16)
                    .trackingTickInterval(1)
                    .build("bomber:dxlan_storm"));

    @Override
    public void onInitialize() {
        // Load config/bomber.properties before anything can spawn a thrown bomb.
        BomberConfig.load();
        Registry.register(Registries.ITEM, id("held_bomb"), HELD_BOMB);
        CardItems.register();
        LOGGER.info("Bomber ready: blast range {}, fuse {} ticks, tracking radius {} (edit config/bomber.properties or press F8)",
                BomberConfig.explosionRange, BomberConfig.fuseTicks,
                BomberConfig.trackingRadius);
    }

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }
}
