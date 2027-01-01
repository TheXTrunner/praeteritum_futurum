package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;

/**
 * Interface for modules that expose an item handler to machine IO and external automation.
 * <p>
 * When a module implements this interface, adjacent IO modules can pull items into
 * and push items out of the module's exposed item handler. This enables modules
 * like the Jukebox Module to receive and return items through the standard IO module
 * system, without requiring an Inventory module intermediary.
 * <p>
 * The framework calls {@link #getItemHandlerForSide} for adjacent IO transfers and when
 * aggregating the Machine Framework's world-facing item capability. If the method returns
 * {@code null}, the module is skipped for that side. The handler should remain valid for the
 * current transfer and enforce any module-specific insertion or extraction rules.
 * <p>
 * Implementing modules include Jukebox and Fishing, which expose filtered module-owned slots.
 */
public interface IItemHandlerModule {

    /**
     * Returns the item handler exposed by this module for item transfer on the given side.
     * <p>
     * Called by the machine framework when an adjacent IO module attempts to pull or
     * push items, and when external automation requests the machine's item handler on
     * a world side. The returned handler is used as the source or target of a transfer,
     * depending on the IO module's face mode (INPUT/OUTPUT).
     * <p>
     * Return {@code null} if the module does not expose an item handler on this side
     * or does not support item transfer at all.
     *
     * @param level world level containing the machine
     * @param pos world position of the machine framework block
     * @param blockEntity machine framework block entity
     * @param slotIndex grid slot index of this module
     * @param stack currently installed module item stack
     * @param side world-facing direction through which automation accesses the handler
     * @return item handler for this side, or {@code null} when the module exposes none
     */
    @Nullable
    IItemHandlerModifiable getItemHandlerForSide(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side
    );
}
