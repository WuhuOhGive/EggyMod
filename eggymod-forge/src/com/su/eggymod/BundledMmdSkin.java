package com.su.eggymod;

import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Starts the MMD Skin 1.0.5 classes that are merged into this jar (see {@code build.py}).
 *
 * <p>MMD Skin for Forge declares {@code modId = "mmdskin"} and registers everything from a
 * {@code @Mod} class and an {@code @Mod.EventBusSubscriber} - neither of which runs once its
 * classes live inside the egg-mod jar, because this mod is the only one listed in its
 * {@code mods.toml}. The very same hooks are therefore invoked here, by reflection, at the
 * matching Forge lifecycle events: common setup, key mappings, entity renderers and client setup.
 * Reflection keeps {@link EggYModForge} loadable even if something in the merged payload changes.</p>
 */
final class BundledMmdSkin {

    private static final String REGISTER_COMMON = "com.shiroha.mmdskin.forge.register.MmdSkinRegisterCommon";
    private static final String REGISTER_CLIENT = "com.shiroha.mmdskin.forge.register.MmdSkinRegisterClient";
    private static final String CLIENT_SETUP_CONFIG = "com.shiroha.mmdskin.forge.config.MmdSkinConfig";
    private static final String MMD_CLIENT = "com.shiroha.mmdskin.MmdSkinClient";
    private static final String RUNTIME = "com.shiroha.mmdskin.render.bootstrap.ClientRenderRuntime";
    private static final String SETTINGS_PORT = "com.shiroha.mmdskin.render.port.RenderBackendSettingsPort";
    private static final String CONFIG_MANAGER = "com.shiroha.mmdskin.config.ConfigManager";

    private BundledMmdSkin() {
    }

    /** Hooks the common/client setup listeners on the mod event bus (call from mod construction). */
    static void registerHooks(IEventBus modBus) {
        modBus.addListener(BundledMmdSkin::onCommonSetup);
        modBus.addListener(BundledMmdSkin::onRegisterRenderers);
        modBus.addListener(BundledMmdSkin::onClientSetup);
    }

    static void onCommonSetup(FMLCommonSetupEvent event) {
        try {
            Class<?> type = Class.forName(REGISTER_COMMON);
            type.getMethod("Register").invoke(null);
            EggYMod.log("bundled MMD Skin common init ok");
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin common init failed: " + t);
        }
    }

    static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        try {
            Class<?> type = Class.forName(REGISTER_CLIENT);
            type.getMethod("onRegisterKeyMappings", RegisterKeyMappingsEvent.class)
                    .invoke(null, event);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin key mappings failed: " + t);
        }
    }

    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        try {
            Class<?> type = Class.forName(REGISTER_CLIENT);
            type.getMethod("onRegisterEntityRenderers", EntityRenderersEvent.RegisterRenderers.class)
                    .invoke(null, event);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin entity renderers failed: " + t);
        }
    }

    /** The body of MMD Skin's own {@code MmdSkinForgeClient.clientSetup}, step by step. */
    static void onClientSetup(FMLClientSetupEvent event) {
        try {
            Class.forName(CLIENT_SETUP_CONFIG).getMethod("init").invoke(null);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin config init failed: " + t);
        }
        try {
            Class.forName(MMD_CLIENT).getMethod("initClient").invoke(null);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin client runtime failed: " + t);
        }
        try {
            Class.forName(REGISTER_CLIENT).getMethod("Register").invoke(null);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin client registration failed: " + t);
        }
        try {
            Object runtime = Class.forName(RUNTIME).getMethod("get").invoke(null);
            Object settings = runtime.getClass().getMethod("renderBackendSettings").invoke(runtime);
            boolean shader = (Boolean) Class.forName(CONFIG_MANAGER)
                    .getMethod("isMMDShaderEnabled").invoke(null);
            Class.forName(SETTINGS_PORT).getMethod("setShaderEnabled", boolean.class)
                    .invoke(settings, shader);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin render settings failed: " + t);
        }
        registerGameHandler("com.shiroha.mmdskin.forge.entity.MobReplacementRenderEventHandler");
        registerGameHandler("com.shiroha.mmdskin.forge.maid.MaidRenderEventHandler");
        EggYMod.log("bundled MMD Skin client init ok");
    }

    private static void registerGameHandler(String className) {
        try {
            Object handler = Class.forName(className).getDeclaredConstructor().newInstance();
            MinecraftForge.EVENT_BUS.register(handler);
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin handler " + className + " failed: " + t);
        }
    }
}
