package com.thextrunner.praeteritum_futurum.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Bee.class)
public interface BeeAccessor {
    @Accessor("hivePos")
    BlockPos praeteritumFuturum$getHivePos();

    @Invoker("wantsToEnterHive")
    boolean praeteritumFuturum$wantsToEnterHive();

    @Invoker("setHasNectar")
    void praeteritumFuturum$setHasNectar(boolean hasNectar);
}