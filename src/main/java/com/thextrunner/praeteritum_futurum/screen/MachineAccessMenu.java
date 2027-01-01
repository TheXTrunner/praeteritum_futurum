package com.thextrunner.praeteritum_futurum.screen;

import net.minecraft.core.BlockPos;

/** Supplies synchronized machine access state to menus that display the access lock control. */
interface MachineAccessMenu {
    /** Returns the position of the machine represented by this menu.
     *
     * @return machine block position
     */
    BlockPos getBlockPos();

    /** Returns the synchronized public/private state shown by the menu.
     *
     * @return whether the machine is public
     */
    boolean isPublicForDisplay();

    /** Returns the synchronized permission state for changing access.
     *
     * @return whether the current viewer may change machine access
     */
    boolean canChangeAccessForDisplay();
}