package com.su.eggymod;

import net.fabricmc.api.ModInitializer;

/**
 * Main (common) entrypoint for the merged mod.
 *
 * <p>MMD Skin 1.0.5 is bundled inside this jar (see {@code build.py} and
 * {@code third_party/mmdskin-...jar}), so nobody has to install the separate MmdSkin mod any
 * more. Fabric only runs entrypoints that are listed in our own {@code fabric.mod.json}, so the
 * bundled MmdSkin initializers are invoked here (common) and from
 * {@link EggYMod#onInitializeClient()} (client) by reflection - exactly once, and only if the
 * embedded classes are present.</p>
 */
public final class EggYModMain implements ModInitializer {

    private static final String MMD_SKIN_COMMON = "com.shiroha.mmdskin.fabric.MmdSkinFabric";
    private static final String MMD_SKIN_CLIENT = "com.shiroha.mmdskin.fabric.MmdSkinFabricClient";

    @Override
    public void onInitialize() {
        initBundledCommon();
    }

    /** Runs MmdSkin's common initializer (server-side network receivers, server events). */
    static boolean initBundledCommon() {
        try {
            Class<?> type = Class.forName(MMD_SKIN_COMMON);
            Object instance = type.getDeclaredConstructor().newInstance();
            type.getMethod("onInitialize").invoke(instance);
            EggYMod.log("bundled MMD Skin common init ok");
            return true;
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin common init failed: " + t);
            return false;
        }
    }

    /** Runs MmdSkin's client initializer (keybindings, render hooks, runtime, network). */
    static boolean initBundledClient() {
        try {
            Class<?> type = Class.forName(MMD_SKIN_CLIENT);
            Object instance = type.getDeclaredConstructor().newInstance();
            type.getMethod("onInitializeClient").invoke(instance);
            EggYMod.log("bundled MMD Skin client init ok");
            return true;
        } catch (Throwable t) {
            EggYMod.log("bundled MMD Skin client init failed: " + t);
            return false;
        }
    }
}
