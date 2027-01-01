package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Optional item-acceptance policy for logistics modules linked to this module. */
public interface IModuleItemTransferFilter {
    /** Returns whether the module's policy rejects this item from the supplied route.
     *
     * @param level level where the transfer is occurring
     * @param registries registry access for comparing stored filter data
     * @param moduleStack module whose filter policy is being checked
     * @param transferredStack item stack proposed for transfer
     * @return whether the module blocks the item
     */
    boolean blocksItem(Level level, HolderLookup.Provider registries,
                       ItemStack moduleStack, ItemStack transferredStack);
}