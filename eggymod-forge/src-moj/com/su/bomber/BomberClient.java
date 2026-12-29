package com.su.bomber;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public class BomberClient {
    private static KeyMapping configKey;

    /** Mod bus: entity renderers for the two thrown bombs. */
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BomberMod.THROWN_BOMB.get(), ThrownBombRenderer::new);
        event.registerEntityRenderer(BomberMod.TRACKING_BOMB_ENTITY.get(), TrackingBombRenderer::new);
        event.registerEntityRenderer(BomberMod.STICKY_BOMB_ENTITY.get(), StickyBombRenderer::new);
        event.registerEntityRenderer(BomberMod.XIANYU.get(), XianyuRenderer::new);
        event.registerEntityRenderer(BomberMod.JINGXIAHEZI.get(), JingxiaheziRenderer::new);
        event.registerEntityRenderer(BomberMod.DXLAN_CUBE.get(), DxlanCubeRenderer::new);
        event.registerEntityRenderer(BomberMod.DXLAN_GRAVITY.get(), GravityBombRenderer::new);
        event.registerEntityRenderer(BomberMod.DXLAN_LASER.get(), DxlanLaserRenderer::new);
        event.registerEntityRenderer(BomberMod.DXLAN_STORM.get(), DxlanStormRenderer::new);
    }

    /** Mod bus: F8 - the egg mod owns F9, the voice mod owns F10. */
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        configKey = new KeyMapping("key.bomber.config", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "category.bomber");
        event.register(configKey);
    }

    /** Called from the client tick end phase by the merged entry point. */
    public static void tick() {
        if (configKey == null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        while (configKey.consumeClick()) {
            if (!(client.screen instanceof BomberConfigScreen)) {
                client.setScreen(new BomberConfigScreen(client.screen));
            }
        }
    }
}
