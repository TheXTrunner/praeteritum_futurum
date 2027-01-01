package com.thextrunner.praeteritum_futurum.fluid;

import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Calculates the visual fill layout for same-fluid Tanks in a machine grid. */
public final class TankBankLayout {
    /** Vertical pixel height available for rendering fluid inside a Tank slot. */
    public static final int FLUID_WINDOW_SIZE = 16;

    /** Prevents construction of this stateless layout utility. */
    private TankBankLayout() {
    }

    /** Sorts bank slots from the lowest row upward, then from left to right.
     *
     * @param bankSlots machine slot indices belonging to the bank
     * @param gridLayout layout used to map slot indices to rows and columns
     * @return an immutable bottom-first ordering
     */
    public static List<Integer> bottomFirstTankOrder(List<Integer> bankSlots, MachineGridLayout gridLayout) {
        return bankSlots.stream()
                .sorted(Comparator.comparingInt((Integer bankSlot) -> gridLayout.rowOf(bankSlot)).reversed()
                        .thenComparingInt(gridLayout::columnOf))
                .toList();
    }

    /** Groups bottom-first bank slots into contiguous horizontal runs.
     *
     * @param bankSlots machine slot indices belonging to the bank
     * @param gridLayout layout used to map slot indices to rows and columns
     * @return horizontal runs ordered from bottom to top and left to right
     */
    public static List<List<Integer>> horizontalRuns(List<Integer> bankSlots, MachineGridLayout gridLayout) {
        List<List<Integer>> horizontalRuns = new ArrayList<>();
        int previousSlot = -1;
        for (int bankSlot : bottomFirstTankOrder(bankSlots, gridLayout)) {
            boolean continuesRun = previousSlot >= 0
                    && gridLayout.rowOf(bankSlot) == gridLayout.rowOf(previousSlot)
                    && gridLayout.columnOf(bankSlot) == gridLayout.columnOf(previousSlot) + 1;
            if (!continuesRun) horizontalRuns.add(new ArrayList<>());
            horizontalRuns.getLast().add(bankSlot);
            previousSlot = bankSlot;
        }
        return horizontalRuns;
    }

    /** Scales a fluid amount to the 16-pixel Tank window, keeping a positive fill visible.
     *
     * @param fluidAmount stored amount in millibuckets
     * @param capacity capacity in millibuckets
     * @return pixel height between zero and {@link #FLUID_WINDOW_SIZE}
     */
    public static int getFluidFillHeight(int fluidAmount, int capacity) {
        if (fluidAmount <= 0 || capacity <= 0) return 0;
        int scaledHeight = (int) ((long) fluidAmount * FLUID_WINDOW_SIZE / capacity);
        return Math.min(FLUID_WINDOW_SIZE, Math.max(1, scaledHeight));
    }

    /** Calculates a slot's fill height using the bank's bottom-first horizontal-run distribution.
     *
     * @param fluidAmount total fluid amount stored in the bank
     * @param slotIndex slot whose visual fill is requested
     * @param bankSlots machine slot indices belonging to the bank
     * @param gridLayout layout used to map slot indices to rows and columns
     * @param tankCapacity capacity of each Tank slot
     * @return pixel height for the slot, or zero when it is outside the bank
     */
    public static int getBankSlotFillHeight(int fluidAmount, int slotIndex, List<Integer> bankSlots,
                                            MachineGridLayout gridLayout, int tankCapacity) {
        if (gridLayout == null) return 0;
        long remainingAmount = Math.max(0L, fluidAmount);
        for (List<Integer> horizontalRun : horizontalRuns(bankSlots, gridLayout)) {
            long runCapacity = (long) horizontalRun.size() * tankCapacity;
            if (horizontalRun.contains(slotIndex)) {
                int amountInRun = (int) Math.min(runCapacity, remainingAmount);
                return getFluidFillHeight(amountInRun, (int) runCapacity);
            }
            remainingAmount = Math.max(0L, remainingAmount - runCapacity);
        }
        return 0;
    }

    /** Returns the vertical texture offset corresponding to the scaled fluid fill.
     *
     * @param fluidAmount stored amount in millibuckets
     * @param capacity capacity in millibuckets
     * @return texture offset within the 16-pixel Tank window
     */
    public static int getFluidTextureVOffset(int fluidAmount, int capacity) {
        return FLUID_WINDOW_SIZE - getFluidFillHeight(fluidAmount, capacity);
    }
}