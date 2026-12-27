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

@Mixin(Bee.class)
public abstract class BeeMixin {
    @Inject(method = "isHiveValid", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_acceptApiaryHome(CallbackInfoReturnable<Boolean> cir) {
        Bee bee = (Bee) (Object) this;
        BlockPos hivePos = ((BeeAccessor) bee).praeteritumFuturum$getHivePos();
        MachineFrameworkBlockEntity machine = ApiaryBeeHome.getMachineForHivePosition(bee.level(), hivePos);
        if (machine != null) {
            cir.setReturnValue(ApiaryBeeHome.isValidHome(bee.level(), machine.getBlockPos()));
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void praeteritumFuturum_enterApiary(CallbackInfo ci) {
        if (ApiaryBeeHome.tryEnter((Bee) (Object) this)) ci.cancel();
    }
}