package com.thextrunner.praeteritum_futurum.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Accesses bee home state and behavior needed by the Apiary integration. */
@Mixin(Bee.class)
public interface BeeAccessor {
    /** Reads the bee's saved home position.
     *
     * @return saved hive position, or {@code null} when no home is set
     */
    @Accessor("hivePos")
    BlockPos praeteritumFuturum$getHivePos();

    /** Invokes the bee's check for whether it wants to enter its home.
     *
     * @return whether the bee currently wants to enter its home
     */
    @Invoker("wantsToEnterHive")
    boolean praeteritumFuturum$wantsToEnterHive();

    /** Sets the bee's nectar state for Apiary integration.
     *
     * @param hasNectar whether the bee is carrying nectar
     */
    @Invoker("setHasNectar")
    void praeteritumFuturum$setHasNectar(boolean hasNectar);
}