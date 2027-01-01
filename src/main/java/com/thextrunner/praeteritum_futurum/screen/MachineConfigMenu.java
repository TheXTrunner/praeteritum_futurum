package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.inventory.ModuleAwareSlotItemHandler;
import com.thextrunner.praeteritum_futurum.inventory.ModuleConfigSlotItemHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Container menu for the main machine configuration screen.
 * <p>
 * Displays the machine's module or inventory grid, plus the player inventory.
 * Handles item placement, module configuration, and IO face toggling.
 * Opened when the player right-clicks the Machine Framework with a Yool.
 */
public class MachineConfigMenu extends BaseMachineContainerMenu implements MachineAccessMenu {
    /** Whether this menu is displaying the module grid (true) or module item slots (false). */
    private final boolean isConfigMode;
    private final MachineFrameworkBlockEntity blockEntity;
    private final int machineGridSize;
    private boolean syncedPublicState;
    private boolean syncedAccessPermission;

    /** Creates the menu from the machine position sent by the server.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param extraData opening data containing the machine block position
     */
    public MachineConfigMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, getBlockEntityFromBuffer(playerInventory, extraData));
    }

    /** Resolves the machine position from menu opening data in the viewer's level.
     *
     * @param playerInventory inventory whose player supplies the level
     * @param extraData serialized block position, or {@code null} when no opening data is available
     * @return machine block entity, or {@code null} when the data or target is unavailable
     */
    private static MachineFrameworkBlockEntity getBlockEntityFromBuffer(Inventory playerInventory, FriendlyByteBuf extraData) {
        // In spectator mode, extraData can be null
        if (extraData == null) {
            return null;
        }
        net.minecraft.core.BlockPos pos = extraData.readBlockPos();
        Object be = playerInventory.player.level().getBlockEntity(pos);
        if (be instanceof MachineFrameworkBlockEntity frameworkBe) {
            return frameworkBe;
        }
        return null;
    }

    /** Creates the menu for a resolved machine block entity.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param blockEntity machine whose grid and configuration state are displayed
     * @throws IllegalStateException if {@code blockEntity} is {@code null}
     */
    public MachineConfigMenu(int containerId, Inventory playerInventory, MachineFrameworkBlockEntity blockEntity) {
        super(ModMenuTypes.MACHINE_CONFIG_MENU.get(), containerId, blockEntity != null ? blockEntity.getBlockPos() : null);
        if (blockEntity == null) {
            throw new IllegalStateException("Invalid block entity for MachineConfigMenu");
        }
        this.blockEntity = blockEntity;
        this.machineGridSize = blockEntity.getGridSize();

        Player player = playerInventory.player;
        this.isConfigMode = player.getMainHandItem().is(ModItems.YOOL.get()) || player.getOffhandItem().is(ModItems.YOOL.get());
        this.syncedPublicState = blockEntity.isPublic();
        this.syncedAccessPermission = blockEntity.canChangeAccess(player);
        this.addDataSlots(new ContainerData() {
            /** Reads the public-state or access-permission value synchronized to the client. */
            @Override
            public int get(int index) {
                return switch (index) {
                    case 0 -> blockEntity.isPublic() ? 1 : 0;
                    case 1 -> blockEntity.canChangeAccess(playerInventory.player) ? 1 : 0;
                    default -> 0;
                };
            }

            /** Applies a synchronized access value to the client-side menu state.
             *
             * @param index data slot index
             * @param value synchronized integer value
             */
            @Override
            public void set(int index, int value) {
                if (index == 0) {
                    syncedPublicState = value != 0;
                } else if (index == 1) {
                    syncedAccessPermission = value != 0;
                }
            }

            /** Returns the number of access-state values synchronized by this menu. */
            @Override
            public int getCount() {
                return 2;
            }
        });

        // 1. Machine slots - Switches between module handler and inventory handler
        MachineGridLayout gridLayout = blockEntity.getGridLayout();
        for (int row = 0; row < gridLayout.rows(); ++row) {
            for (int col = 0; col < gridLayout.columns(); ++col) {
                int index = gridLayout.slotIndex(row, col);
                if (isConfigMode) {
                    this.addSlot(new ModuleConfigSlotItemHandler(
                            blockEntity, index, 8 + col * 18, 18 + row * 18));
                } else {
                    this.addSlot(new ModuleAwareSlotItemHandler(
                            blockEntity, index, 8 + col * 18, 18 + row * 18));
                }
            }
        }

        int playerInventoryY = gridLayout.rows() > MachineGridLayout.MACHINE_FRAMEWORK.rows() ? 140 : 84;
        addPlayerInventory(playerInventory, playerInventoryY, playerInventoryY + 58);
    }

    /** Prevents visitors without configuration permission from changing installed modules.
     *
     * @param slotId clicked menu slot
     * @param button mouse button index
     * @param clickType kind of menu click
     * @param player player performing the click
     */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (isConfigMode && slotId >= 0 && slotId < machineGridSize
                && !blockEntity.canEditConfiguration(player)) {
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    /** Moves items between the machine grid and player inventory, respecting configuration access.
     *
     * @param player player performing the quick move
     * @param index menu slot selected for transfer
     * @return the original stack when a transfer occurs, or an empty stack when it cannot
     */
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (isConfigMode && !blockEntity.canEditConfiguration(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();

            if (index < machineGridSize) {
                if (isConfigMode) {
                    if (slot instanceof ModuleConfigSlotItemHandler configSlot && !configSlot.mayPickup(player)) {
                        return ItemStack.EMPTY;
                    }
                } else {
                    if (slot instanceof ModuleAwareSlotItemHandler awareSlot && !awareSlot.mayPickup(player)) {
                        return ItemStack.EMPTY;
                    }
                }
                if (!this.moveItemStackTo(itemstack1, machineGridSize, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (isConfigMode) {
                    if (itemstack1.is(com.thextrunner.praeteritum_futurum.ModTags.Items.MACHINE_MODULES)) {
                        ItemStack singleModule = itemstack1.copyWithCount(1);
                        if (this.moveItemStackTo(singleModule, 0, machineGridSize, false)) {
                            itemstack1.shrink(1);
                        } else {
                            return ItemStack.EMPTY;
                        }
                    } else {
                        return ItemStack.EMPTY;
                    }
                } else {
                    if (!this.moveItemStackTo(itemstack1, 0, machineGridSize, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            }

            if (itemstack1.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.set(itemstack1);
            }
        }
        return itemstack;
    }

    /** Returns the synchronized public/private state shown by the access control button.
     *
     * @return whether the machine is public
     */
    @Override
    public boolean isPublicForDisplay() {
        return syncedPublicState;
    }

    /** Returns whether the current viewer may change machine access.
     *
     * @return whether the viewer has access-change permission
     */
    @Override
    public boolean canChangeAccessForDisplay() {
        return syncedAccessPermission;
    }

    /** Returns the number of module slots in the configured machine tier.
     *
     * @return machine grid slot count
     */
    public int getGridSize() {
        return machineGridSize;
    }

    /** Returns the layout describing the configured machine tier's grid.
     *
     * @return machine grid layout
     */
    public MachineGridLayout getGridLayout() {
        return blockEntity.getGridLayout();
    }
}