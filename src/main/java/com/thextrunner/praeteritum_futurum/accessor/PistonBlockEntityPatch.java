package com.thextrunner.praeteritum_futurum.accessor;

import net.minecraft.nbt.CompoundTag;

/**
 * Accessor interface applied to {@link net.minecraft.world.level.block.piston.PistonMovingBlockEntity}
 * via mixin, allowing the machine block entity's saved data to travel with a moving piston.
 * Placed outside the mixin package hierarchy to avoid IllegalClassLoadError.
 */
public interface PistonBlockEntityPatch {
    /** Stores a defensive copy of the original Machine Framework block-entity data. */
    void mte_setHeldBlockEntityData(CompoundTag data);

    /** Returns a defensive copy of the saved data, or {@code null} if none is attached. */
    CompoundTag mte_getHeldBlockEntityData();
}
