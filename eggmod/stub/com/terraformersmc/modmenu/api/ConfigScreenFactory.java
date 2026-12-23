package com.terraformersmc.modmenu.api;

import net.minecraft.class_437;

/** Compile-time stub for ModMenu's factory; the real one ships inside the modmenu jar. */
@FunctionalInterface
public interface ConfigScreenFactory<S extends class_437> {

    S create(class_437 parent);
}
