package com.thextrunner.praeteritum_futurum.block.entity;

import com.thextrunner.praeteritum_futurum.api.module.IModuleItemTransferFilter;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Resolves item-transfer filter policies from modules adjacent to the route's linked slots. */
public final class ModuleItemFilterResolver {
    /** Prevents construction of this static filter-resolution helper. */
    private ModuleItemFilterResolver() {
    }

    /** Checks whether a filter adjacent to any linked module slot blocks the transferred item.
     *
     * @param machine machine containing the linked modules and filters
     * @param transferredStack item stack being routed
     * @param linkedModuleSlots machine grid slots whose adjacent filters apply
     * @return whether any applicable adjacent filter blocks the item
     */
    public static boolean isItemBlocked(MachineFrameworkBlockEntity machine, ItemStack transferredStack,
                                        int... linkedModuleSlots) {
        Level level = machine.getLevel();
        if (level == null) return false;
        HolderLookup.Provider registries = level.registryAccess();

        for (int linkedModuleSlot : linkedModuleSlots) {
            if (linkedModuleSlot < 0 || linkedModuleSlot >= machine.getModuleHandler().getSlots()) continue;
            for (int adjacentSlot : machine.getAdjacentSlots(linkedModuleSlot)) {
                ItemStack filterStack = machine.getModuleHandler().getStackInSlot(adjacentSlot);
                if (filterStack.getItem() instanceof IModuleItemTransferFilter filter
                        && filter.blocksItem(level, registries, filterStack, transferredStack)) {
                    return true;
                }
            }
        }
        return false;
    }
}