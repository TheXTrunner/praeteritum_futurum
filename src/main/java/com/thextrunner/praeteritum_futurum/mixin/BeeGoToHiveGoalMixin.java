package com.thextrunner.praeteritum_futurum.mixin;

import com.thextrunner.praeteritum_futurum.block.entity.ApiaryBeeHome;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows a bee's valid Apiary machine to satisfy its home-navigation goal. */
@Mixin(Bee.BeeGoToHiveGoal.class)
public abstract class BeeGoToHiveGoalMixin {
    @Shadow @Final private Bee this$0;

    /** Accepts a valid Apiary home when the bee is ready to enter it.
     *
     * @param cir return value for the bee-home goal check
     */
    @Inject(method = "canBeeUse", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_acceptApiaryHome(CallbackInfoReturnable<Boolean> cir) {
        BlockPos homePos = ((BeeAccessor) this$0).praeteritumFuturum$getHivePos();
        if (ApiaryBeeHome.isValidHomeAtHivePosition(this$0.level(), homePos)
                && !this$0.hasRestriction()
                && ((BeeAccessor) this$0).praeteritumFuturum$wantsToEnterHive()) {
            cir.setReturnValue(true);
        }
    }
}