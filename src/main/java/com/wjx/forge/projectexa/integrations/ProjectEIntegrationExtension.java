package com.wjx.forge.projectexa.integrations;

import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;

public final class ProjectEIntegrationExtension {
    private static final String MOD_ID = "projecteintegration_ext";

    private ProjectEIntegrationExtension() {
    }

    public static boolean isLoaded() {
        // Mixin selection runs before Forge creates the runtime ModList.
        LoadingModList modList = FMLLoader.getLoadingModList();
        return modList != null && modList.getModFileById(MOD_ID) != null;
    }
}
