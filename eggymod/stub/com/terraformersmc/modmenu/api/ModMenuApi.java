package com.terraformersmc.modmenu.api;

import net.minecraft.class_437;

/** Compile-time stub for ModMenu's entrypoint interface; only the method we override matters. */
public interface ModMenuApi {

    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return screen -> null;
    }
}
