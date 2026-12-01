package com.wjx.forge.projectexa.mixin;

import moze_intel.projecte.api.nbt.INBTProcessor;
import moze_intel.projecte.emc.nbt.NBTManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(value = NBTManager.class, remap = false)
public interface NBTManagerAccessor {
    @Accessor("processors")
    static List<INBTProcessor> projectexa$getProcessors() {
        throw new AssertionError();
    }
}
