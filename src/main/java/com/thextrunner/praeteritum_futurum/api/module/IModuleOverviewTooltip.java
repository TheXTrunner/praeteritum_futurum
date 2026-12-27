package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Provides module-specific lines for its hover tooltip in the Machine Framework overview.
 * <p>
 * Implement this interface to contribute concise configuration and operational-status lines beneath
 * the module's item name. The context-aware overload receives the machine and installed slot so a
 * module can report values such as progress, fuel, or queued items. Only read data available to the
 * client; the Machine Framework synchronizes its module data channels and installed module stacks.
 */
public interface IModuleOverviewTooltip {
    /**
     * Returns concise saved-configuration lines for the module overview tooltip.
     *
     * @param stack installed module stack
     * @return tooltip lines, or an empty list when no summary is useful
     */
    List<Component> getMachineOverviewTooltip(ItemStack stack);

    /**
     * Returns whether Machine Mode should replace this module's normal item tooltip with an
     * overview tooltip.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module, or {@code null} if unavailable
     * @param slotIndex module-grid slot containing this module
     * @return whether the machine overview tooltip should be shown
     */
    default boolean shouldShowMachineOverviewTooltip(ItemStack stack,
                                                     MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        return true;
    }

    /**
     * Returns whether this module has a meaningful setup saved for Machine Mode's overview tooltip.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module, or {@code null} if unavailable
     * @param slotIndex module-grid slot containing this module
     * @return whether the module should be labeled as configured
     */
    default boolean isMachineOverviewConfigured(ItemStack stack,
                                                MachineFrameworkBlockEntity blockEntity,
                                                int slotIndex) {
        return false;
    }

    /**
     * Returns configuration and live-status lines for the module overview tooltip.
     * <p>
     * The default implementation retains the configuration-only summary. Override this method when
     * the module has useful machine-side status to show.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module, or {@code null} if unavailable
     * @param slotIndex module-grid slot containing this module
     * @return tooltip lines, or an empty list when no summary is useful
     */
    default List<Component> getMachineOverviewTooltip(ItemStack stack,
                                                       MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        return getMachineOverviewTooltip(stack);
    }
}