package com.wjx.forge.projectexa.mixin;

import moze_intel.projecte.utils.AnnotationHelper;
import net.minecraftforge.forgespi.language.ModFileScanData.AnnotationData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AnnotationHelper.class, remap = false)
public class ProjectEEmcIntegrationDiscoveryMixin {
    // ProjectE discovers these by annotation and registers their config keys by name.
    @Inject(method = "checkRequiredMods(Lnet/minecraftforge/forgespi/language/ModFileScanData$AnnotationData;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void projectexa$skipDuplicateEmcIntegrations(AnnotationData annotation,
                                                                CallbackInfoReturnable<Boolean> cir) {
        switch (annotation.memberName()) {
            case "com.wjx.forge.projectexa.integrations.goety.BrazierRecipeMapper",
                 "com.wjx.forge.projectexa.integrations.goety.CauldronRecipeMapper",
                 "com.wjx.forge.projectexa.integrations.goety.CursedInfuserRecipeMapper",
                 "com.wjx.forge.projectexa.integrations.goety.GoetyTotemCraftingMapper",
                 "com.wjx.forge.projectexa.integrations.goety.RitualRecipeMapper",
                 "com.wjx.forge.projectexa.integrations.tacz.TaczGunSmithTableMapper",
                 "com.wjx.forge.projectexa.integrations.tacz.TaczNBTProcessor" -> cir.setReturnValue(false);
        }
    }
}
