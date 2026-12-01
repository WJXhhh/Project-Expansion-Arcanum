package com.wjx.forge.projectexa.mixin;

import moze_intel.projecte.api.mapper.IEMCMapper;
import moze_intel.projecte.api.nss.NormalizedSimpleStack;
import moze_intel.projecte.emc.EMCMappingHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(value = EMCMappingHandler.class, remap = false)
public interface EmcMappingHandlerAccessor {
    @Accessor("mappers")
    static List<IEMCMapper<NormalizedSimpleStack, Long>> projectexa$getMappers() {
        throw new AssertionError();
    }
}
