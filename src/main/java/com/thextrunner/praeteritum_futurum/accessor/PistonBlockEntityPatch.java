package com.thextrunner.praeteritum_futurum.accessor;

import net.minecraft.nbt.CompoundTag;

/**
 * Accessor interface applied to {@link net.minecraft.world.level.block.piston.PistonMovingBlockEntity}
 * via mixin, allowing the machine block entity's saved data to travel with a moving piston.
 * Placed outside the mixin package hierarchy to avoid IllegalClassLoadError.
 */
public interface PistonBlockEntityPatch {
    /** Stores a defensive copy of the original Machine Framework block-entity data.
     *
     * @param data serialized machine data to attach, or {@code null} to clear the payload
     */
    void mte_setHeldBlockEntityData(CompoundTag data);

    /** Returns a defensive copy of the saved data.
     *
     * @return saved machine data, or {@code null} when no payload is attached
     */
    CompoundTag mte_getHeldBlockEntityData();
}
