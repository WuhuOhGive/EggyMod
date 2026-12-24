package com.su.eggymod;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.class_437;

/**
 * Puts one "配置" button on the merged mod's row in ModMenu's mod list. It opens the hub
 * screen, from which the eggymod (F9), su voice (F10) and bomber (F8) settings screens are reached.
 *
 * <p>Only instantiated when ModMenu is installed and asks for this entrypoint, so the mod keeps
 * working on a bare Fabric setup.</p>
 */
public final class ModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return new ConfigScreenFactory<class_437>() {
            @Override
            public class_437 create(class_437 parent) {
                return MainConfigScreen.forParent(parent);
            }
        };
    }
}
