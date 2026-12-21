package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.Collection;

/**
 * Optional capability for modules that expose a comparator-style analog output from 0 to 15.
 * A Redstone Module comparator can read this value from a directly adjacent module.
 */
public interface IModuleAnalogOutput {
    /**
     * Gets this module's comparator-style output when read by an adjacent Redstone Module.
     * The framework clamps the returned value to 0-15 before using it as a comparator rear input.
     *
     * @param level the level containing the Machine Framework
     * @param pos the Machine Framework block position
     * @param blockEntity the Machine Framework block entity
     * @param slotIndex this module's slot in the Machine Framework grid
     * @param moduleStack this installed module's item stack
     * @return the module's analog signal strength
     */
    int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack moduleStack);

    /**
     * Returns the vanilla container-fullness signal for one stack, using that item's maximum stack size.
     * Empty or {@code null} stacks produce 0; non-empty stacks produce a value from 1 to 15.
     *
     * @param stack stack whose fullness is measured
     * @return comparator-style signal from 0 to 15
     */
    static int getItemStackSignal(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        int maxStackSize = stack.getMaxStackSize();
        if (maxStackSize <= 0) return 0;
        return Math.clamp((int) Math.floor((double) stack.getCount() / maxStackSize * 14.0D) + 1, 0, 15);
    }

    /**
     * Returns a vanilla-style fullness signal averaged across every handler slot. Empty slots count in
     * the divisor, while a handler with no non-empty stacks produces 0.
     *
     * @param handler inventory handler to measure
     * @return comparator-style signal from 0 to 15, or 0 for a {@code null} or zero-slot handler
     */
    static int getItemHandlerSignal(IItemHandler handler) {
        if (handler == null || handler.getSlots() == 0) return 0;

        float fullness = 0.0F;
        boolean hasItems = false;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) continue;

            int maxStackSize = Math.min(handler.getSlotLimit(slot), stack.getMaxStackSize());
            if (maxStackSize <= 0) continue;
            fullness += (float) stack.getCount() / maxStackSize;
            hasItems = true;
        }

        if (!hasItems) return 0;
        fullness /= handler.getSlots();
        return Math.clamp((int) Math.floor(fullness * 14.0F) + 1, 0, 15);
    }

    /**
     * Returns a vanilla-style fullness signal averaged across the valid selected handler slots. Empty
     * selected slots count in the divisor; invalid indices are ignored, and no selected items produces 0.
     *
     * @param handler inventory handler to measure
     * @param slots selected handler slot indices
     * @return comparator-style signal from 0 to 15, or 0 when the handler or selection is
     *         {@code null} or empty
     */
    static int getItemHandlerSignal(IItemHandler handler, Collection<Integer> slots) {
        if (handler == null || slots == null || slots.isEmpty()) return 0;

        float fullness = 0.0F;
        boolean hasItems = false;
        int consideredSlots = 0;
        for (int slot : slots) {
            if (slot < 0 || slot >= handler.getSlots()) continue;
            consideredSlots++;

            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) continue;

            int maxStackSize = Math.min(handler.getSlotLimit(slot), stack.getMaxStackSize());
            if (maxStackSize <= 0) continue;
            fullness += (float) stack.getCount() / maxStackSize;
            hasItems = true;
        }

        if (!hasItems || consideredSlots == 0) return 0;
        fullness /= consideredSlots;
        return Math.clamp((int) Math.floor(fullness * 14.0F) + 1, 0, 15);
    }
}