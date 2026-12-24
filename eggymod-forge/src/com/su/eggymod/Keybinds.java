package com.su.eggymod;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;

import java.util.Locale;

/**
 * The real Forge key binding for the settings screen, so the screen is reachable from
 * <em>Options &rarr; Controls &rarr; Key Binds</em> and can be rebound there like any vanilla key.
 *
 * <p>The fork drops the reflective lookup the Fabric build needed: with the Forge jars on the
 * compile path the binding is a plain {@link KeyMapping} field, so it cannot go missing at runtime.
 * The raw-key poll in {@link EggyMod} stays as the fallback for when {@code open_key} is 0.</p>
 */
final class Keybinds {

    static final String OPEN_KEY = "key.eggymod.config";
    static final String CATEGORY = "key.categories.eggymod";

    private static KeyMapping binding;

    private Keybinds() {
    }

    /** Builds the mapping; called from the mod constructor, after the config file is read. */
    static void create() {
        if (Config.openKey <= 0) {
            binding = null;
            return;
        }
        binding = new KeyMapping(OPEN_KEY, InputConstants.Type.KEYSYM, Config.openKey, CATEGORY);
    }

    /** Registers it on the mod bus, which is what fills the controls screen. */
    static void register(RegisterKeyMappingsEvent event) {
        if (binding != null) {
            event.register(binding);
        }
    }

    static boolean available() {
        return binding != null;
    }

    /** True while the key is held; {@link EggyMod} turns that into a rising edge. */
    static boolean consume() {
        return binding != null && binding.m_90857_();
    }

    /** The key as the player sees it: "F9", "鼠标左键", "未绑定". */
    static String describeKey() {
        if (binding == null) {
            return glfwName(Config.openKey);
        }
        try {
            return pretty(binding.m_90863_().getString());
        } catch (Throwable t) {
            return glfwName(Config.openKey);
        }
    }

    static String describe() {
        return available() ? describeKey() + " (keybind)" : glfwName(Config.openKey) + " (raw poll)";
    }

    /** GLFW numbers F1..F25 as 290..314; everything else is reported by its raw code. */
    private static String glfwName(int code) {
        return code >= 290 && code <= 314 ? "F" + (code - 289) : String.valueOf(code);
    }

    /** Vanilla hands back a translated name already ("F9"); anything odd is shown as it came. */
    private static String pretty(String translated) {
        if (translated == null || translated.isEmpty()) {
            return "未绑定";
        }
        if (translated.startsWith("key.keyboard.")) {
            String name = translated.substring("key.keyboard.".length());
            return name.replace('.', ' ').toUpperCase(Locale.ROOT);
        }
        if (translated.startsWith("key.mouse.")) {
            String name = translated.substring("key.mouse.".length());
            return "鼠标" + name.toUpperCase(Locale.ROOT);
        }
        return translated;
    }
}
