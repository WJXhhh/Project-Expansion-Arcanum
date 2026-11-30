package com.wjx.forge.projectexa.events;

import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.integrations.ProjectEIntegrationExtension;
import com.wjx.forge.projectexa.integrations.goety.GoetyIntegration;
import com.wjx.forge.projectexa.integrations.minecraft.MinecraftIntegration;
import com.wjx.forge.projectexa.integrations.top.TOPIntegration;
import moze_intel.projecte.integration.IntegrationHelper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;

@Mod.EventBusSubscriber(modid = Main.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class IMCEvents {
    @SubscribeEvent
    public static void interModEnqueueEvent(InterModEnqueueEvent event) {
        ModList modList = ModList.get();
        boolean useBuiltInEmc = !ProjectEIntegrationExtension.isLoaded();
        if (useBuiltInEmc) {
            MinecraftIntegration.sendIMC(event);
        }
        if (modList.isLoaded(IntegrationHelper.TOP_MODID)) {
            TOPIntegration.sendIMC(event);
        }
        if (useBuiltInEmc && modList.isLoaded(GoetyIntegration.MOD_ID)) {
            GoetyIntegration.sendIMC(event);
        }
    }
}
