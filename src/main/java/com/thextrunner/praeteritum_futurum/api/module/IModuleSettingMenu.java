package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;

/**
 * Marks a menu that opts into the shared module-setting update packet. Implementations must
 * authorize only the target module actually owned by the active menu; the framework separately
 * validates interaction range, machine edit permission, module lookup, and setting validation.
 */
public interface IModuleSettingMenu {
    /**
     * Returns whether this open menu is authorized to update the specified module setting target.
     *
     * @param blockPos target machine position
     * @param moduleSlot target module grid slot
     * @param moduleItem expected module item
     * @return whether the open menu owns this target
     */
    boolean matchesModuleSettingTarget(BlockPos blockPos, int moduleSlot, Item moduleItem);
}