package com.thextrunner.praeteritum_futurum.inventory;

import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.NotNull;

import java.util.function.IntSupplier;

/** Maps one visible 3×9 machine page onto its global range in a machine handler. */
public final class PagedItemHandler implements IItemHandlerModifiable {
    private final IItemHandlerModifiable handler;
    private final IntSupplier pageOffset;

    /** Creates a fixed-size visible page over a machine's global item handler.
     *
     * @param handler backing machine item handler
     * @param pageOffset supplies the global slot offset of the currently displayed page
     */
    public PagedItemHandler(IItemHandlerModifiable handler, IntSupplier pageOffset) {
        this.handler = handler;
        this.pageOffset = pageOffset;
    }

    /** Returns the number of visible slots in one standard machine page.
     *
     * @return standard Machine Framework slot count
     */
    @Override
    public int getSlots() {
        return MachineGridLayout.MACHINE_FRAMEWORK.slotCount();
    }

    /** Returns the stack at a visible slot, or empty when that page slot has no backing slot.
     *
     * @param slot visible page slot index
     * @return backing stack, or an empty stack for an unmapped index
     */
    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        int globalSlot = getGlobalSlot(slot);
        return globalSlot < 0 ? ItemStack.EMPTY : handler.getStackInSlot(globalSlot);
    }

    /** Inserts into the mapped backing slot, returning the input unchanged when it is unmapped.
     *
     * @param slot visible page slot index
     * @param stack stack to insert
     * @param simulate whether to simulate without changing the backing handler
     * @return remainder after insertion, or the original stack when unmapped
     */
    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        int globalSlot = getGlobalSlot(slot);
        return globalSlot < 0 ? stack : handler.insertItem(globalSlot, stack, simulate);
    }

    /** Extracts from the mapped backing slot, returning empty when the page slot is unmapped.
     *
     * @param slot visible page slot index
     * @param amount maximum amount to extract
     * @param simulate whether to simulate without changing the backing handler
     * @return extracted stack, or empty when unmapped
     */
    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        int globalSlot = getGlobalSlot(slot);
        return globalSlot < 0 ? ItemStack.EMPTY : handler.extractItem(globalSlot, amount, simulate);
    }

    /** Returns the mapped backing slot limit, or zero when the page slot is unmapped.
     *
     * @param slot visible page slot index
     * @return backing slot limit, or zero when unmapped
     */
    @Override
    public int getSlotLimit(int slot) {
        int globalSlot = getGlobalSlot(slot);
        return globalSlot < 0 ? 0 : handler.getSlotLimit(globalSlot);
    }

    /** Checks whether the mapped backing slot accepts an item stack.
     *
     * @param slot visible page slot index
     * @param stack stack to validate
     * @return whether the mapped slot accepts the stack
     */
    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        int globalSlot = getGlobalSlot(slot);
        return globalSlot >= 0 && handler.isItemValid(globalSlot, stack);
    }

    /** Sets the mapped backing slot when the visible slot resolves to a valid global slot.
     *
     * @param slot visible page slot index
     * @param stack replacement stack
     */
    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        int globalSlot = getGlobalSlot(slot);
        if (globalSlot >= 0) {
            handler.setStackInSlot(globalSlot, stack);
        }
    }

    /** Maps a visible slot to the backing handler, rejecting either page or handler bounds violations.
     *
     * @param slot visible page slot index
     * @return global handler slot, or {@code -1} when the index is invalid
     */
    private int getGlobalSlot(int slot) {
        int globalSlot = pageOffset.getAsInt() + slot;
        return slot < 0 || slot >= getSlots() || globalSlot < 0 || globalSlot >= handler.getSlots()
                ? -1 : globalSlot;
    }
}