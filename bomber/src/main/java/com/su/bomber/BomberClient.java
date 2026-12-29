package com.su.bomber;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class BomberClient implements ClientModInitializer {
    private static KeyBinding configKey;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(BomberMod.THROWN_BOMB, ThrownBombRenderer::new);
        EntityRendererRegistry.register(BomberMod.TRACKING_BOMB_ENTITY, TrackingBombRenderer::new);
        EntityRendererRegistry.register(BomberMod.STICKY_BOMB_ENTITY, StickyBombRenderer::new);
        EntityRendererRegistry.register(BomberMod.XIANYU, XianyuRenderer::new);
        EntityRendererRegistry.register(BomberMod.JINGXIAHEZI, JingxiaheziRenderer::new);
        EntityRendererRegistry.register(BomberMod.DXLAN_CUBE, DxlanCubeRenderer::new);
        EntityRendererRegistry.register(BomberMod.DXLAN_GRAVITY, GravityBombRenderer::new);
        EntityRendererRegistry.register(BomberMod.DXLAN_LASER, DxlanLaserRenderer::new);
        EntityRendererRegistry.register(BomberMod.DXLAN_STORM, DxlanStormRenderer::new);
        // Internal display item: its model is "builtin/entity", rendered as the baked bomb mesh.
        BuiltinItemRendererRegistry.INSTANCE.register(BomberMod.HELD_BOMB, new BombItemRenderer());

        // F8: the egg mod owns F9, the voice mod owns F10.
        configKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.bomber.config", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "category.bomber"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (configKey.wasPressed()) {
                if (!(client.currentScreen instanceof BomberConfigScreen)) {
                    client.setScreen(new BomberConfigScreen(client.currentScreen));
                }
            }
        });
    }
}
