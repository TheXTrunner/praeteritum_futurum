package com.thextrunner.praeteritum_futurum.block;

import java.util.List;

/**
 * Directions for navigating the machine's internal 3×9 or 6×9 grid of slots.
 * <p>
 * This enum is used exclusively for grid-adjacent slot navigation — finding which
 * slot sits above, below, to the left, or to the right of a given slot in the
 * machine's inventory grid. The row count depends on the machine tier. It is NOT related to
 * world-facing directions.
 * <p>
 * World-facing directions (NORTH, SOUTH, WEST, EAST, UP, DOWN) are handled by
 * {@link net.minecraft.core.Direction} and {@link RelativeSide}, which are used
 * by the IO module to determine which block faces interact with the world.
 * <p>
 * The four grid directions are resolved by the active {@link MachineGridLayout}:
 * <ul>
 *   <li>{@link #UP} is the adjacent slot in the row above</li>
 *   <li>{@link #DOWN} is the adjacent slot in the row below</li>
 *   <li>{@link #LEFT} is the adjacent slot to the left</li>
 *   <li>{@link #RIGHT} is the adjacent slot to the right</li>
 * </ul>
 * <p>
 * Using this enum instead of {@link net.minecraft.core.Direction} for grid
 * navigation prevents confusion between grid-adjacent slots and world-facing
 * block directions. For example, {@link net.minecraft.core.Direction#UP} and
 * {@link net.minecraft.core.Direction#DOWN} are valid world-facing directions
 * (ceiling/floor) but have different meanings in the grid context.
 */
public enum GridDirection {
    /** Slot in the row above the current slot */
    UP,
    /** Slot in the row below the current slot */
    DOWN,
    /** Slot to the left of the current slot */
    LEFT,
    /** Slot to the right of the current slot */
    RIGHT;

    /**
     * All grid directions in enum declaration order. Use
     * {@link #getAdjacentDirectionsInSlotOrder(int)} when scanning neighboring modules by
     * machine-grid reading order.
     */
    public static final GridDirection[] VALUES = values();

    /**
     * Returns the directions to adjacent slots ordered by ascending module-grid slot index,
     * which scans top-to-bottom and left-to-right.
     *
     * @param slotIndex valid module-grid slot index
     * @return existing adjacent directions in machine-grid reading order
     */
    public static List<GridDirection> getAdjacentDirectionsInSlotOrder(int slotIndex) {
        return MachineGridLayout.MACHINE_FRAMEWORK.getAdjacentDirectionsInSlotOrder(slotIndex);
    }

    /**
     * Returns adjacent directions ordered by slot index for a grid with the supplied row count.
     *
     * @param slotIndex slot whose neighbors are requested
     * @param gridRows number of rows used by the machine grid
     * @return existing adjacent directions in machine-grid reading order
     */
    public static List<GridDirection> getAdjacentDirectionsInSlotOrder(int slotIndex, int gridRows) {
        return MachineGridLayout.forRows(gridRows).getAdjacentDirectionsInSlotOrder(slotIndex);
    }

    /**
     * Returns adjacent directions ordered by slot index for the supplied grid layout.
     *
     * @param slotIndex slot whose neighbors are requested
     * @param layout grid layout to use; a {@code null} layout produces an empty list
     * @return existing adjacent directions in machine-grid reading order
     */
    public static List<GridDirection> getAdjacentDirectionsInSlotOrder(int slotIndex, MachineGridLayout layout) {
        return layout == null ? List.of() : layout.getAdjacentDirectionsInSlotOrder(slotIndex);
    }

    /**
     * Returns the label character used in overlay UI buttons.
     *
     * @return one-letter direction label
     */
    public String labelChar() {
        return switch (this) {
            case UP -> "U";
            case DOWN -> "D";
            case LEFT -> "L";
            case RIGHT -> "R";
        };
    }

    /**
     * Returns the NBT key name for this direction.
     * Uses lowercase names matching the enum constant names.
     *
     * @return lowercase persistent key
     */
    public String nbtKey() {
        return name().toLowerCase();
    }

    /**
     * Computes the grid slot index adjacent to the given slot in this direction.
     * Returns -1 if no adjacent slot exists in that direction (border of the grid).
     * The input must be a valid module-grid slot index.
     *
     * @param slotIndex valid module-grid slot index
     * @return adjacent slot index, or {@code -1} at the grid border
     */
    public int getAdjacentSlotIndex(int slotIndex) {
        return MachineGridLayout.MACHINE_FRAMEWORK.getAdjacentSlotIndex(slotIndex, this);
    }

    /**
     * Returns the neighboring slot in this direction using a grid with the supplied row count.
     *
     * @param slotIndex slot to navigate from
     * @param gridRows number of rows used by the machine grid
     * @return adjacent slot index, or {@code -1} when the slot has no neighbor in this direction
     */
    public int getAdjacentSlotIndex(int slotIndex, int gridRows) {
        return MachineGridLayout.forRows(gridRows).getAdjacentSlotIndex(slotIndex, this);
    }

    /**
     * Returns the neighboring slot in this direction using the supplied grid layout.
     *
     * @param slotIndex slot to navigate from
     * @param layout grid layout to use; a {@code null} layout has no adjacent slot
     * @return adjacent slot index, or {@code -1} when no neighbor exists
     */
    public int getAdjacentSlotIndex(int slotIndex, MachineGridLayout layout) {
        return layout == null ? -1 : layout.getAdjacentSlotIndex(slotIndex, this);
    }

    /**
     * Checks if the given slot index has an adjacent slot in this direction.
     * Returns false for border positions where no adjacent slot exists.
     * The input must be a valid module-grid slot index.
     *
     * @param slotIndex valid module-grid slot index
     * @return whether a neighboring grid slot exists in this direction
     */
    public boolean hasAdjacentSlot(int slotIndex) {
        return getAdjacentSlotIndex(slotIndex) >= 0;
    }

    /**
     * Checks whether a grid with the supplied row count has a neighbor in this direction.
     *
     * @param slotIndex slot to check
     * @param gridRows number of rows used by the machine grid
     * @return whether an adjacent slot exists
     */
    public boolean hasAdjacentSlot(int slotIndex, int gridRows) {
        return getAdjacentSlotIndex(slotIndex, gridRows) >= 0;
    }

    /**
     * Checks whether the supplied grid layout has a neighbor in this direction.
     *
     * @param slotIndex slot to check
     * @param layout grid layout to use; a {@code null} layout has no adjacent slot
     * @return whether an adjacent slot exists
     */
    public boolean hasAdjacentSlot(int slotIndex, MachineGridLayout layout) {
        return getAdjacentSlotIndex(slotIndex, layout) >= 0;
    }

    /**
     * Parses a GridDirection from an NBT key string.
     * Returns null if the key doesn't match any grid direction.
     *
     * @param key lowercase grid-direction key
     * @return parsed direction, or {@code null} if the key is not recognized
     */
    public static GridDirection fromNbtKey(String key) {
        for (GridDirection dir : VALUES) {
            if (dir.nbtKey().equals(key)) {
                return dir;
            }
        }
        return null;
    }
}
