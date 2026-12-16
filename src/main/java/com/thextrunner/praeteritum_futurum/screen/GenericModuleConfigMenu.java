package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingMenu;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

/**
 * Container menu for configuring a single module's settings.
 * <p>
 * Used by modules that implement IModuleMenuProvider (Filter, Redstone, etc.).
 * Provides the module's custom slots plus the player's inventory. Private-machine visitors
 * may view these slots, but cannot change them or transfer items to or from them.
 */
public class GenericModuleConfigMenu extends BaseMachineContainerMenu implements IModuleSettingMenu {
    /** The module item stack being configured. */
    private final ItemStack moduleStack;

    /** The slot index of the module in the machine's grid. */
    private final int slotIndexInMachine;
    private final Level level;

    public GenericModuleConfigMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, ItemStack.STREAM_CODEC.decode(extraData), extraData.readInt(), extraData.readBlockPos());
    }

    public GenericModuleConfigMenu(int containerId, Inventory playerInventory, ItemStack moduleStack, int slotIndexInMachine, BlockPos blockPos) {
        this(ModMenuTypes.GENERIC_MODULE_CONFIG_MENU.get(), containerId, playerInventory, moduleStack, slotIndexInMachine, blockPos);
    }

    /**
     * Constructor allowing a custom menu type.
     * Third-party modules can use this to associate their own MenuType with the generic config menu,
     * enabling custom screen renderers via the screen registration system.
     *
     * @param menuType the menu type for this instance (determines which screen is rendered on the client)
     * @param containerId the container ID
     * @param playerInventory the player's inventory
     * @param moduleStack the module item stack being configured
     * @param slotIndexInMachine the slot index of this module in the machine grid
     * @param blockPos the position of the machine block
     */
    public GenericModuleConfigMenu(MenuType<?> menuType, int containerId, Inventory playerInventory, ItemStack moduleStack, int slotIndexInMachine, BlockPos blockPos) {
        super(menuType, containerId, blockPos);
        this.moduleStack = moduleStack;
        this.slotIndexInMachine = slotIndexInMachine;
        this.level = playerInventory.player.level();
        if (!level.isClientSide && level.getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity
                && slotIndexInMachine >= 0 && slotIndexInMachine < blockEntity.getModuleHandler().getSlots()) {
            ItemStack current = blockEntity.getModuleHandler().getStackInSlot(slotIndexInMachine);
            if (!current.isEmpty() && current.getItem() == moduleStack.getItem()) {
                blockEntity.addModuleConfigViewer(slotIndexInMachine, playerInventory.player);
            }
        }

        if (moduleStack.getItem() instanceof IModuleMenuProvider menuProvider) {
            menuProvider.addModuleSlots(playerInventory, moduleStack, blockPos, this::addSlot, slotIndexInMachine);
        }

        // Add player inventory with default positions (subclasses can override getInventoryYPositions)
        int[] positions = getInventoryYPositions();
        addPlayerInventory(playerInventory, positions[0], positions[1]);
    }

    /**
     * Returns the Y positions for the player inventory slots.
     * Override this in subclasses to change the layout (e.g., double-chest layout).
     * @return int array of size 2: [mainInventoryY, hotbarY]
     */
    protected int[] getInventoryYPositions() {
        // Default: single-chest layout (for Filter module with 27 slots)
        return new int[]{84, 142};
    }

    /**
     * Adds player inventory slots at the specified Y positions.
     * @param playerInventory the player's inventory
     * @param mainInventoryY Y position of the main inventory (top row of 3-row section)
     * @param hotbarY Y position of the hotbar
     */
    protected void addPlayerInventory(Inventory playerInventory, int mainInventoryY, int hotbarY) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, mainInventoryY + row * 18));
            }
        }

        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, hotbarY));
        }
    }

    @Override
    public void clicked(int slotId, int button, @NotNull ClickType clickType, @NotNull Player player) {
        if (!player.level().isClientSide() && !isCurrentConfigViewer(player)) {
            player.closeContainer();
            return;
        }
        if (!player.level().isClientSide() && slotId >= 0 && slotId < getModuleSlotCount()
                && !canEditMachine(player)) {
            return;
        }
        if (getModuleStack().getItem() instanceof IModuleMenuProvider provider) {
            provider.handleMenuClick(this, slotId, button, clickType, player);
            if (!player.level().isClientSide()
                    && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity) {
                blockEntity.markModuleSlotChanged(slotIndexInMachine);
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    public void superClicked(int slotId, int button, ClickType clickType, Player player) {
        super.clicked(slotId, button, clickType, player);
    }

    /**
     * Returns the number of module-specific slots (before player inventory slots).
     * Override this in subclasses to specify the module slot count.
     */
    protected int getModuleSlotCount() {
        // Default: single-chest layout (27 slots, for Filter module)
        return 27;
    }

    /**
     * Implements vanilla-like shift-click behavior using {@link AbstractContainerMenu#moveItemStackTo}.
     * This respects {@link Slot#mayPlace(ItemStack)} and {@link Slot#getMaxStackSize()} overrides,
     * so it works like a normal double chest.
     */
    public ItemStack superQuickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            result = slotStack;
            int moduleSlotCount = getModuleSlotCount();
            // If clicked on player inventory slot, move to module slots
            if (index >= moduleSlotCount) {
                if (!this.moveItemStackTo(slotStack, 0, moduleSlotCount, true)) {
                    return ItemStack.EMPTY;
                }
            }
            // If clicked on module slot, move to player inventory
            else {
                if (!this.moveItemStackTo(slotStack, moduleSlotCount, this.slots.size(), false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (slotStack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (!player.level().isClientSide() && !isCurrentConfigViewer(player)) {
            player.closeContainer();
            return ItemStack.EMPTY;
        }
        if (!player.level().isClientSide() && !canEditMachine(player)) {
            return ItemStack.EMPTY;
        }
        if (getModuleStack().getItem() instanceof IModuleMenuProvider provider) {
            ItemStack moved = provider.handleQuickMove(this, player, index);
            if (!player.level().isClientSide()
                    && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity) {
                blockEntity.markModuleSlotChanged(slotIndexInMachine);
            }
            return moved;
        }
        return ItemStack.EMPTY;
    }

    private boolean canEditMachine(Player player) {
        return player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity
                && blockEntity.canEditConfiguration(player);
    }

    public ItemStack getModuleStack() {
        if (!moduleStack.isEmpty() && !level.isClientSide
                && level.getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity
                && slotIndexInMachine >= 0 && slotIndexInMachine < blockEntity.getModuleHandler().getSlots()) {
            ItemStack current = blockEntity.getModuleHandler().getStackInSlot(slotIndexInMachine);
            if (!current.isEmpty() && current.getItem() == moduleStack.getItem()) return current;
        }
        return moduleStack;
    }

    private boolean isCurrentConfigViewer(Player player) {
        if (!(player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity)
                || slotIndexInMachine < 0 || slotIndexInMachine >= blockEntity.getModuleHandler().getSlots()) {
            return false;
        }
        ItemStack current = blockEntity.getModuleHandler().getStackInSlot(slotIndexInMachine);
        return blockEntity.hasModuleConfigViewer(slotIndexInMachine, player)
                && !current.isEmpty() && current.getItem() == moduleStack.getItem();
    }

    public int getSlotIndexInMachine() {//more future proofing!!!!
        return slotIndexInMachine;
    }

    public boolean matchesModule(BlockPos pos, int slotIndex) {
        return blockPos.equals(pos) && slotIndexInMachine == slotIndex;
    }

    @Override
    public boolean matchesModuleSettingTarget(BlockPos pos, int moduleSlot, Item moduleItem) {
        return matchesModule(pos, moduleSlot) && getModuleStack().getItem() == moduleItem;
    }

    @Override
    public void removed(@NotNull Player player) {
        if (!player.level().isClientSide()
                && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity be) {
            if (slotIndexInMachine >= 0 && slotIndexInMachine < be.getModuleHandler().getSlots()) {
                ItemStack current = be.getModuleHandler().getStackInSlot(slotIndexInMachine);
                if (!current.isEmpty() && current.getItem() == moduleStack.getItem()) {
                    if (be.canEditConfiguration(player)) {
                        if (current.getItem() instanceof IModuleMenuProvider provider) {
                            provider.saveMenuData(this, player.registryAccess());
                        }
                        be.markModuleSlotChanged(slotIndexInMachine);
                    }
                }
            }
            be.removeModuleConfigViewer(slotIndexInMachine, player);
        }
        super.removed(player);
    }

}