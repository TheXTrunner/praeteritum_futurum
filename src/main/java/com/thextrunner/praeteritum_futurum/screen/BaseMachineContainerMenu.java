package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Base class for all machine-related container menus.
 * <p>
 * Provides common functionality shared by MachineConfigMenu, MachineInfoMenu,
 * GenericModuleConfigMenu, and their subclasses. Stores the block position of
 * the machine and provides helper methods for slot management and item transfer.
 */
public abstract class BaseMachineContainerMenu extends AbstractContainerMenu {
    /** The block position of the machine framework this menu is for. */
    protected final BlockPos blockPos;

    /** Creates a machine menu bound to a block position.
     *
     * @param menuType menu type, or {@code null} for an unregistered base menu
     * @param containerId server-assigned container ID
     * @param blockPos position of the machine represented by this menu
     */
    protected BaseMachineContainerMenu(@Nullable MenuType<?> menuType, int containerId, BlockPos blockPos) {
        super(menuType, containerId);
        this.blockPos = blockPos;
    }

    /** Returns the machine position associated with this menu.
     *
     * @return machine block position
     */
    public BlockPos getBlockPos() {
        return blockPos;
    }

    /** Adds the standard 27 main-inventory slots followed by the 9 hotbar slots.
     *
     * @param playerInventory inventory whose slots are displayed
     * @param mainInventoryY y-coordinate of the top main-inventory row
     * @param hotbarY y-coordinate of the hotbar row
     */
    protected void addPlayerInventory(Inventory playerInventory, int mainInventoryY, int hotbarY) {
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        8 + col * 18, mainInventoryY + row * 18) {
                    /** Defers slot visibility to the owning menu's player-inventory policy. */
                    @Override
                    public boolean isActive() {
                        return isPlayerInventorySlotActive(this);
                    }
                });
            }
        }

        for (int col = 0; col < 9; ++col) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, hotbarY) {
                /** Defers slot visibility to the owning menu's player-inventory policy. */
                @Override
                public boolean isActive() {
                    return isPlayerInventorySlotActive(this);
                }
            });
        }
    }

    /** Determines whether a player-inventory slot is currently available in this menu.
     *
     * @param slot player-inventory slot to inspect
     * @return {@code true} unless a menu subclass temporarily hides the slot
     */
    protected boolean isPlayerInventorySlotActive(Slot slot) {
        return true;
    }

    /** Checks that the machine still exists and that the player remains within menu range.
     *
     * @param player player attempting to keep the menu open
     * @return whether the machine is present and the player is within eight blocks
     */
    @Override
    public boolean stillValid(@NotNull Player player) {
        if (blockPos != null && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity) {
            return player.distanceToSqr(blockPos.getX() + 0.5D, blockPos.getY() + 0.5D, blockPos.getZ() + 0.5D) <= 64.0D;
        }
        return false;
    }
}