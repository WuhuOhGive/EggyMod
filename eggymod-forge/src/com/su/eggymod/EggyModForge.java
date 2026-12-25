package com.su.eggymod;

import com.su.bomber.BomberClient;
import com.su.bomber.BomberMod;
import com.su.suvoice.SuVoice;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Forge entry point for 蛋仔模组 / EggyMod.
 *
 * <p>Client-only by construction: the constructor returns early on a dedicated server, and the mod
 * declares MmdSkin as a CLIENT-side mandatory dependency plus {@code displayTest =
 * "IGNORE_ALL_VERSION"}, so servers never ask a joining player for it.</p>
 *
 * <p>Both tick hooks matter here: the client tick runs the animation/sound state machine, and the
 * integrated server tick runs the rolling knockback and damage immunity.</p>
 */
@Mod(EggyModForge.MODID)
public final class EggyModForge {

    public static final String MODID = "eggymod";

    public EggyModForge() {
        net.minecraftforge.eventbus.api.IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        CardItems.ITEMS.register(modBus);
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        // Models packed in this jar (mgd / su00-02) must reach 3d-skin/EntityPlayer before the
        // merged MMD Skin scans that folder during client setup, so unpack them first thing.
        EggyMod.log("models: " + BundledModels.install());
        // MMD Skin 1.0.5 is merged into this jar (no separate mod); hook its Forge entry points.
        BundledMmdSkin.registerHooks(modBus);
        // Only the settings file: game classes are touched from the first client tick instead, so
        // nothing initialises them before Forge has finished building the registries.
        Config.load();
        com.su.suvoice.Config.load();
        BomberMod.init();
        CardSystem.init();
        MinecraftForge.EVENT_BUS.addListener(EggyModForge::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(EggyModForge::onServerTick);
        registerConfigButton();
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            EggyMod.tick();
            try {
                SuVoice.tick();
            } catch (Throwable ignored) {
            }
            try {
                BomberClient.tick();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Integrated server only; on a dedicated server the mod never initialises. */
    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.getServer() != null) {
            EggyMod.serverTick(event.getServer());
        }
    }

    /** The "config" button next to the mod in the Forge mod list; a no-op if the API moved. */
    @SuppressWarnings("removal")
    private static void registerConfigButton() {
        try {
            ModLoadingContext.get().registerExtensionPoint(
                    ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory(
                            (client, parent) -> MainConfigScreen.forParent(parent)));
        } catch (Throwable t) {
            EggyMod.log("no config button (" + t + ")");
        }
    }

    /** Mod-bus events: the key binding has to be handed over while the game is still starting. */
    @Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            Keybinds.create();
            Keybinds.register(event);
            SuVoice.registerKeys(event);
            BundledMmdSkin.onRegisterKeys(event);
        }
    }
}
