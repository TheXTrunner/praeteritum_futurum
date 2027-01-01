package com.thextrunner.praeteritum_futurum.block;

import java.util.ArrayList;
import java.util.List;

/** Immutable dimensions and row-major adjacency rules for a machine's module grid.
 *
 * @param columns number of module columns; must be positive
 * @param rows number of module rows; must be positive
 */
public record MachineGridLayout(int columns, int rows) {
    /** Column count used by the built-in machine tiers. */
    public static final int STANDARD_COLUMN_COUNT = 9;
    /** Standard Machine Framework's 3-row grid. */
    public static final MachineGridLayout MACHINE_FRAMEWORK = new MachineGridLayout(STANDARD_COLUMN_COUNT, 3);
    /** Advanced Framework's 6-row grid. */
    public static final MachineGridLayout ADVANCED_FRAMEWORK = new MachineGridLayout(STANDARD_COLUMN_COUNT, 6);

    /** Validates that both grid dimensions are positive.
     *
     * @param columns number of module columns
     * @param rows number of module rows
     * @throws IllegalArgumentException if either dimension is not positive
     */
    public MachineGridLayout {
        if (columns <= 0 || rows <= 0) {
            throw new IllegalArgumentException("Machine grid dimensions must be positive");
        }
    }

    /** Returns a built-in layout when its row count is known, or a standard-width layout otherwise.
     *
     * @param rows requested number of rows
     * @return the matching machine layout
     */
    public static MachineGridLayout forRows(int rows) {
        if (rows == MACHINE_FRAMEWORK.rows) return MACHINE_FRAMEWORK;
        if (rows == ADVANCED_FRAMEWORK.rows) return ADVANCED_FRAMEWORK;
        return new MachineGridLayout(STANDARD_COLUMN_COUNT, rows);
    }

    /** Returns the total number of module slots in this layout.
     *
     * @return column count multiplied by row count
     */
    public int slotCount() {
        return columns * rows;
    }

    /** Checks whether the supplied row-major index identifies a slot in this layout.
     *
     * @param slotIndex row-major grid index
     * @return whether the index is within this layout's slot range
     */
    public boolean containsSlot(int slotIndex) {
        return slotIndex >= 0 && slotIndex < slotCount();
    }

    /** Returns the row containing a slot, or {@code -1} for an invalid index.
     *
     * @param slotIndex row-major grid index
     * @return zero-based row, or {@code -1} when the index is outside the layout
     */
    public int rowOf(int slotIndex) {
        return containsSlot(slotIndex) ? slotIndex / columns : -1;
    }

    /** Returns the column containing a slot, or {@code -1} for an invalid index.
     *
     * @param slotIndex row-major grid index
     * @return zero-based column, or {@code -1} when the index is outside the layout
     */
    public int columnOf(int slotIndex) {
        return containsSlot(slotIndex) ? slotIndex % columns : -1;
    }

    /** Converts a row and column to a row-major slot index, or returns {@code -1} outside the grid.
     *
     * @param row zero-based row
     * @param column zero-based column
     * @return row-major slot index, or {@code -1} when either coordinate is outside the grid
     */
    public int slotIndex(int row, int column) {
        return row < 0 || row >= rows || column < 0 || column >= columns
                ? -1 : row * columns + column;
    }

    /** Returns the slot in the requested grid direction, or {@code -1} at a border or for invalid input.
     *
     * @param slotIndex row-major index of the origin slot
     * @param direction direction to traverse from the origin
     * @return adjacent slot index, or {@code -1} if the origin/direction has no valid neighbor
     */
    public int getAdjacentSlotIndex(int slotIndex, GridDirection direction) {
        if (!containsSlot(slotIndex) || direction == null) return -1;

        int row = rowOf(slotIndex);
        int column = columnOf(slotIndex);
        return switch (direction) {
            case UP -> slotIndex(row - 1, column);
            case DOWN -> slotIndex(row + 1, column);
            case LEFT -> slotIndex(row, column - 1);
            case RIGHT -> slotIndex(row, column + 1);
        };
    }

    /** Returns valid neighboring directions ordered by their adjacent row-major slot indices.
     *
     * @param slotIndex row-major index of the origin slot
     * @return immutable list of directions with a neighboring slot, or an empty list for an invalid origin
     */
    public List<GridDirection> getAdjacentDirectionsInSlotOrder(int slotIndex) {
        if (!containsSlot(slotIndex)) return List.of();
        List<GridDirection> directions = new ArrayList<>(GridDirection.VALUES.length);
        for (GridDirection direction : GridDirection.VALUES) {
            if (getAdjacentSlotIndex(slotIndex, direction) >= 0) directions.add(direction);
        }
        directions.sort((first, second) -> Integer.compare(
                getAdjacentSlotIndex(slotIndex, first), getAdjacentSlotIndex(slotIndex, second)));
        return List.copyOf(directions);
    }
}