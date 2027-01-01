package com.thextrunner.praeteritum_futurum.module.ui;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;

/** Pure hit-testing and placement calculations shared by inline module overlays. */
public final class ModuleOverlayGeometry {
    /** Prevents construction of this static overlay hit-testing helper. */
    private ModuleOverlayGeometry() {
    }

    /** Checks whether a pointer lies inside a half-open rectangle.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param x rectangle left coordinate
     * @param y rectangle top coordinate
     * @param width rectangle width
     * @param height rectangle height
     * @return whether the pointer is inside the rectangle
     */
    public static boolean contains(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** Checks whether a pointer lies within a centered 16 by 16 button.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param centerX button center x coordinate
     * @param centerY button center y coordinate
     * @return whether the pointer is inside the button
     */
    public static boolean containsButton(double mouseX, double mouseY, int centerX, int centerY) {
        return contains(mouseX, mouseY, centerX - 8, centerY - 8, 16, 16);
    }

    /** Resolves a pointer position to a visible adjacent-direction button.
     *
     * @param slotX slot left coordinate
     * @param slotY slot top coordinate
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotIndex machine grid slot, or a negative value when grid boundaries are unavailable
     * @param layout machine grid layout used to hide buttons at borders
     * @return clicked grid direction, or {@code null} when no button is hit
     */
    public static GridDirection getClickedDirection(int slotX, int slotY, double mouseX, double mouseY,
                                                     int slotIndex, MachineGridLayout layout) {
        if (isDirectionButtonAt(mouseX, mouseY, slotX, slotY, slotIndex, layout, GridDirection.UP))
            return GridDirection.UP;
        if (isDirectionButtonAt(mouseX, mouseY, slotX, slotY, slotIndex, layout, GridDirection.LEFT))
            return GridDirection.LEFT;
        if (isDirectionButtonAt(mouseX, mouseY, slotX, slotY, slotIndex, layout, GridDirection.RIGHT))
            return GridDirection.RIGHT;
        if (isDirectionButtonAt(mouseX, mouseY, slotX, slotY, slotIndex, layout, GridDirection.DOWN))
            return GridDirection.DOWN;
        return null;
    }

    /** Checks whether the pointer is over one direction button and that direction has a grid neighbor.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX slot left coordinate
     * @param slotY slot top coordinate
     * @param slotIndex machine grid slot, or a negative value when grid boundaries are unavailable
     * @param layout machine grid layout used to determine adjacent slots
     * @param direction direction button to test
     * @return whether the button is hit and is available for this grid position
     */
    public static boolean isDirectionButtonAt(double mouseX, double mouseY, int slotX, int slotY,
                                              int slotIndex, MachineGridLayout layout,
                                              GridDirection direction) {
        if (direction == null || layout == null
                || slotIndex >= 0 && !direction.hasAdjacentSlot(slotIndex, layout)) {
            return false;
        }

        int centerX = slotX + 8;
        int centerY = slotY + 8;
        int buttonX = switch (direction) {
            case UP, DOWN -> centerX;
            case LEFT -> slotX - 10;
            case RIGHT -> slotX + 26;
        };
        int buttonY = switch (direction) {
            case UP -> slotY - 10;
            case DOWN -> slotY + 26;
            case LEFT, RIGHT -> centerY;
        };
        return containsButton(mouseX, mouseY, buttonX, buttonY);
    }
}