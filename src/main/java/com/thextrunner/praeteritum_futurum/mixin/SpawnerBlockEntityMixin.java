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
    /** Allows spawner item data regardless of the vanilla operator-only NBT restriction.
     *
     * @param cir return value for the target permission check
     */
    @Inject(method = "onlyOpCanSetNbt", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_allowSpawnerItemData(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}