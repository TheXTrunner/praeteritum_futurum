package com.thextrunner.praeteritum_futurum.inventory;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.NotNull;

/**
 * Wraps a single slot from a larger item handler as its own 1-slot handler.
 * <p>
 * Used by IO modules to transfer items to/from a specific inventory slot
 * without exposing the entire machine inventory. Maps slot index 0 to the
 * actual slot in the parent handler.
 */
public class SingleSlotItemHandler implements IItemHandlerModifiable {
    /** The parent item handler containing the actual slots. */
    private final IItemHandlerModifiable parent;

    /** The slot index in the parent handler that this wrapper exposes. */
    private final int slot;

    /**
     * Creates a single-slot wrapper around a modifiable item handler.
     *
     * @param parent The parent item handler
     * @param slot The slot index to expose
     */
    public SingleSlotItemHandler(IItemHandlerModifiable parent, int slot) {
        this.parent = parent;
        this.slot = slot;
    }

    /**
     * Creates a single-slot wrapper, validating that the parent is modifiable.
     * Throws IllegalArgumentException if the parent is not IItemHandlerModifiable.
     *
     * @param parent The parent item handler
     * @param slot The slot index to expose
     */
    public SingleSlotItemHandler(net.neoforged.neoforge.items.IItemHandler parent, int slot) {
        // Fallback if parent is regular IItemHandler, though inventoryHandler is Modifiable
        if (parent instanceof IItemHandlerModifiable modifiable) {
            this.parent = modifiable;
        } else {
            throw new IllegalArgumentException("Parent must be IItemHandlerModifiable");
        }
        this.slot = slot;
    }

    /** Writes the replacement stack when the exposed slot index is zero; other indices are ignored.
     *
     * @param slot index in this one-slot view
     * @param stack replacement stack
     */
    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (slot == 0) {
            parent.setStackInSlot(this.slot, stack);
        }
    }

    /** Returns the fixed size of this view.
     *
     * @return one exposed slot
     */
    @Override
    public int getSlots() {
        return 1;
    }

    /** Reads the parent stack for index zero, or an empty stack for any other index.
     *
     * @param slot index in this one-slot view
     * @return parent stack or {@link ItemStack#EMPTY} when the index is not zero
     */
    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return slot == 0 ? parent.getStackInSlot(this.slot) : ItemStack.EMPTY;
    }

    /** Inserts through to the parent slot, preserving the input stack for any other index.
     *
     * @param slot index in this one-slot view
     * @param stack stack to insert
     * @param simulate whether to simulate without changing the parent handler
     * @return uninserted remainder, or the original stack when the index is not zero
     */
    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return slot == 0 ? parent.insertItem(this.slot, stack, simulate) : stack;
    }

    /** Extracts through to the parent slot, returning empty for any other index.
     *
     * @param slot index in this one-slot view
     * @param amount maximum amount to extract
     * @param simulate whether to simulate without changing the parent handler
     * @return extracted stack, or an empty stack when the index is not zero
     */
    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return slot == 0 ? parent.extractItem(this.slot, amount, simulate) : ItemStack.EMPTY;
    }

    /** Returns the parent slot limit for index zero, or zero for any other index.
     *
     * @param slot index in this one-slot view
     * @return parent slot limit, or zero when the index is not zero
     */
    @Override
    public int getSlotLimit(int slot) {
        return slot == 0 ? parent.getSlotLimit(this.slot) : 0;
    }

    /** Checks item validity through the parent slot for index zero.
     *
     * @param slot index in this one-slot view
     * @param stack stack to validate
     * @return whether the parent accepts the stack, or {@code false} when the index is not zero
     */
    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot == 0 && parent.isItemValid(this.slot, stack);
    }
}