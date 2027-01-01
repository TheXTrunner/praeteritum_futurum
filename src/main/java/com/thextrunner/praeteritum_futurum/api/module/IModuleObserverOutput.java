package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Optional capability for modules that expose meaningful state changes to an adjacent Redstone Module Observer.
 * The callback may be polled repeatedly while circuit Observers are active, so it must be inexpensive and must not
 * mutate module state. The returned signature should remain stable between meaningful changes rather than tracking
 * per-tick progress. Modules that complete work without retaining a result may expose a successful-action counter
 * through {@link ModuleObserverEvents}.
 */
public interface IModuleObserverOutput {
    /**
     * Gets the current Observer-visible state signature for this module.
     *
     * @param level the level containing the Machine Framework
     * @param pos the Machine Framework block position
     * @param blockEntity the Machine Framework block entity
     * @param slotIndex this module's slot in the Machine Framework grid
     * @param moduleStack this installed module's item stack
     * @return a stable value that changes when this module's chosen observable state changes
     */
    long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                   int slotIndex, ItemStack moduleStack);
}