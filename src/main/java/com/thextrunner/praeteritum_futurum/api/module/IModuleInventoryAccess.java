package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Describes how a module exposes its own inventory slot to players in the Machine Framework UI.
 * Item automation remains provided separately by {@link IItemHandlerModule}.
 */
public interface IModuleInventoryAccess {
    /** Player interaction policy for the module's own grid slot. */
    enum InteractionMode {
        /** The player cannot interact with this module's own inventory slot. */
        NONE,
        /** The player may insert or extract items only while this module's inline overlay is open. */
        INLINE_ONLY,
        /** The player may use the inline overlay and may directly insert valid items with it closed. */
        INLINE_AND_DIRECT
    }

    /** Returns the player interaction policy for this module's inventory slot.
     *
     * @return the policy controlling direct and inline player interaction
     */
    default InteractionMode getInventoryInteractionMode() {
        return InteractionMode.NONE;
    }

    /** Returns whether the supplied item may be inserted into this module's inventory slot.
     *
     * @param stack item stack being inserted
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return whether the module accepts the item through player interaction
     */
    default boolean isItemValidForInventorySlot(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return false;
    }

    /** Called when the paired item slot for this module changes.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot whose paired item changed
     */
    default void onPairedItemSlotChanged(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
    }
}