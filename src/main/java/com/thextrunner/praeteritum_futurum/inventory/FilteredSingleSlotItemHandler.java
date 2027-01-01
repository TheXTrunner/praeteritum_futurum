package com.thextrunner.praeteritum_futurum.inventory;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

/** A one-slot handler that applies the same item filter to automation insertion and direct writes. */
public class FilteredSingleSlotItemHandler extends SingleSlotItemHandler {
    private final Predicate<ItemStack> itemFilter;

    /**
     * Wraps one parent slot with a filter applied to automation insertion and direct writes.
     *
     * @param parent backing inventory handler
     * @param slot backing slot exposed as this handler's only slot
     * @param itemFilter predicate that accepts valid non-empty stacks
     */
    public FilteredSingleSlotItemHandler(
            IItemHandlerModifiable parent, int slot, Predicate<ItemStack> itemFilter) {
        super(parent, slot);
        this.itemFilter = itemFilter;
    }

    /** Writes the exposed slot only when the replacement stack is empty or accepted by the filter. */
    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (slot != 0 || (!stack.isEmpty() && !itemFilter.test(stack))) return;
        super.setStackInSlot(slot, stack);
    }

    /** Inserts into the exposed slot, leaving invalid slots or rejected stacks unchanged. */
    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (slot != 0 || !itemFilter.test(stack)) return stack;
        return super.insertItem(slot, stack, simulate);
    }

    /** Requires the exposed slot, the item filter, and the backing slot to accept the stack. */
    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot == 0 && itemFilter.test(stack) && super.isItemValid(slot, stack);
    }
}