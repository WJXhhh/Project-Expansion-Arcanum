package com.wjx.forge.projectexa.mixin;

import appeng.api.stacks.AEKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "appeng.api.stacks.VariantCounter", remap = false)
public abstract class Ae2StorageCountMixin {
    @Shadow
    public abstract long get(AEKey key);

    @Shadow
    public abstract void set(AEKey key, long amount);

    @Inject(method = "add(Lappeng/api/stacks/AEKey;J)V", at = @At("HEAD"), cancellable = true)
    private void projectexa$capOverflowingStock(AEKey key, long amount, CallbackInfo ci) {
        // Several storage providers can contribute to the same signed long total.
        if (amount > 0 && get(key) > Long.MAX_VALUE - amount) {
            set(key, Long.MAX_VALUE);
            ci.cancel();
        }
    }
}
