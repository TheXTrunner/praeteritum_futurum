package com.thextrunner.praeteritum_futurum.mixin;

import com.thextrunner.praeteritum_futurum.block.entity.ApiaryBeeHome;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Integrates valid Apiary modules with the bee's home validation and entry lifecycle. */
@Mixin(Bee.class)
public abstract class BeeMixin {
    /** Uses Apiary validity when the bee's saved home resolves to a machine.
     *
     * @param cir return value for the bee-home validity check
     */
    @Inject(method = "isHiveValid", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_acceptApiaryHome(CallbackInfoReturnable<Boolean> cir) {
        Bee bee = (Bee) (Object) this;
        BlockPos hivePos = ((BeeAccessor) bee).praeteritumFuturum$getHivePos();
        MachineFrameworkBlockEntity machine = ApiaryBeeHome.getMachineForHivePosition(bee.level(), hivePos);
        if (machine != null) {
            cir.setReturnValue(ApiaryBeeHome.isValidHome(bee.level(), machine.getBlockPos()));
        }
    }

    /** Stores a bee that reaches an open Apiary entrance before vanilla hive handling.
     *
     * @param ci callback cancelled when the Apiary stores the bee
     */
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_enterApiary(CallbackInfo ci) {
        if (ApiaryBeeHome.tryEnter((Bee) (Object) this)) ci.cancel();
    }
}