package com.thextrunner.praeteritum_futurum.mixin;

import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows data-bearing mob and trial spawner items to be placed by non-operator players. */
@Mixin({SpawnerBlockEntity.class, TrialSpawnerBlockEntity.class})
public abstract class SpawnerBlockEntityMixin {
    @Inject(method = "onlyOpCanSetNbt", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_allowSpawnerItemData(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}