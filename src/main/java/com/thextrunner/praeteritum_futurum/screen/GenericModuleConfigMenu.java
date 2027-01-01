package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuContext;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingMenu;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

/**
 * Container menu for configuring a single module's settings.
 * <p>
 * Used by modules that implement IModuleMenuProvider (Filter, Redstone, etc.).
 * Provides the module's custom slots plus the player's inventory. Private-machine visitors
 * may view these slots, but cannot change them or transfer items to or from them.
 */
public class GenericModuleConfigMenu extends BaseMachineContainerMenu implements IModuleSettingMenu, IModuleMenuContext {
    /** The module item stack being configured. */
    private final ItemStack moduleStack;

    /** The slot index of the module in the machine's grid. */
    private final int slotIndexInMachine;
    private final Level level;
    private final int moduleSlotCount;

    /**
     * Creates the menu from the module stack, module slot, and machine position encoded in the opening payload.
     * The payload fields are decoded in that order.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the opening player
     * @param extraData module stack, module-grid slot index, and machine position
     */
    public GenericModuleConfigMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, ItemStack.STREAM_CODEC.decode(extraData), extraData.readInt(), extraData.readBlockPos());
    }

    /**
     * Creates the standard generic configuration menu for an installed module.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the opening player
     * @param moduleStack module stack captured when the menu opens
     * @param slotIndexInMachine module-grid slot containing the module
     * @param blockPos position of the Machine Framework
     */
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
        moduleSlotCount = slots.size();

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
     * Routes clicks to the module provider after validating the viewer and protecting module slots
     * from players who cannot edit the machine. Marks the installed module slot changed after provider handling.
     *
     * @param slotId menu slot being clicked, or a negative value for a non-slot click
     * @param button mouse button or click-specific button value
     * @param clickType type of menu click
     * @param player player performing the click
     */
    @Override
    public void clicked(int slotId, int button, @NotNull ClickType clickType, @NotNull Player player) {
        if (Config.isDebugLoggingEnabled() && getModuleStack().is(ModItems.FILTER_MODULE.get())) {
            PraeteritumFuturumMod.LOGGER.info(
                    "[FILTER CLICK DEBUG] menu side={} machine={} moduleSlot={} clickedSlot={} button={} clickType={} carried={}",
                    player.level().isClientSide ? "CLIENT" : "SERVER", blockPos, slotIndexInMachine,
                    slotId, button, clickType, getCarried());
        }
        if (!player.level().isClientSide() && !isCurrentConfigViewer(player)) {
            player.closeContainer();
            return;
        }
        if (!player.level().isClientSide() && slotId >= 0 && slotId < getModuleSlotCount()
                && !canEditMachine(player)) {
            return;
        }
        if (getModuleStack().getItem() instanceof IModuleMenuProvider provider) {
            provider.handleMenuClick((IModuleMenuContext) this, slotId, button, clickType, player);
            if (!player.level().isClientSide()
                    && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity) {
                blockEntity.markModuleSlotChanged(slotIndexInMachine);
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    /** Applies the vanilla click handler directly for providers that need default slot behavior.
     *
     * @param slotId clicked menu slot, or a negative ID for an outside click
     * @param button mouse button or click-specific button value
     * @param clickType kind of inventory click
     * @param player player performing the click
     */
    public void superClicked(int slotId, int button, ClickType clickType, Player player) {
        super.clicked(slotId, button, clickType, player);
    }

    /** Forwards a provider's request to use the menu's vanilla slot-click behavior. */
    @Override
    public void handleVanillaClick(int slotId, int button, ClickType clickType, Player player) {
        super.clicked(slotId, button, clickType, player);
    }

    /** Returns the number of module-specific slots declared before player inventory slots. */
    public int getModuleSlotCount() {
        return moduleSlotCount;
    }

    /** Returns the menu's slots as an unmodifiable list.
     *
     * @return module and player inventory slots in menu order
     */
    @Override
    public List<Slot> getSlots() {
        return Collections.unmodifiableList(slots);
    }

    /**
     * Implements vanilla-like shift-click behavior using {@link AbstractContainerMenu#moveItemStackTo}.
     * This respects {@link Slot#mayPlace(ItemStack)} and {@link Slot#getMaxStackSize()} overrides,
     * so it works like a normal double chest.
     *
     * @param player player performing the transfer
     * @param index clicked menu slot index
     * @return the original stack when a transfer succeeds, or an empty stack when nothing moved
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

    /** Lets a module provider request the standard player/module shift-click transfer behavior. */
    @Override
    public ItemStack handleVanillaQuickMove(Player player, int index) {
        return superQuickMoveStack(player, index);
    }

    /**
     * Routes shift-click handling to the module provider after validating the active viewer and edit permission.
     * Read-only visitors cannot use shift-click to move items through the configuration menu.
     *
     * @param player player performing the transfer
     * @param index clicked menu slot index
     * @return the provider's moved stack, or an empty stack when transfer is denied or unavailable
     */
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
            ItemStack moved = provider.handleQuickMove((IModuleMenuContext) this, player, index);
            if (!player.level().isClientSide()
                    && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity) {
                blockEntity.markModuleSlotChanged(slotIndexInMachine);
            }
            return moved;
        }
        return ItemStack.EMPTY;
    }

    /** @return whether the player is currently allowed to edit configuration on the target machine */
    private boolean canEditMachine(Player player) {
        return player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity
                && blockEntity.canEditConfiguration(player);
    }

    /**
     * Returns the installed module stack while the same item remains in the target slot.
     * The client reads the block entity's synchronized module data so module-owned settings stay current.
     * If the slot is unavailable or no longer matches, returns the snapshot captured when the menu opened.
     *
     * @return current installed stack when available, otherwise the opening snapshot
     */
    public ItemStack getModuleStack() {
        if (!moduleStack.isEmpty()
                && level.getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity
                && slotIndexInMachine >= 0 && slotIndexInMachine < blockEntity.getModuleHandler().getSlots()) {
            ItemStack current = blockEntity.getModuleHandler().getStackInSlot(slotIndexInMachine);
            if (!current.isEmpty() && current.getItem() == moduleStack.getItem()) return current;
        }
        return moduleStack;
    }


    /**
     * Checks that this player still owns the viewer claim for the same module item in the configured slot.
     * Server click handlers use this to reject stale menus after the module is removed or replaced.
     *
     * @param player player whose viewer claim is checked
     * @return whether the player still owns a valid claim for this configured module
     */
    private boolean isCurrentConfigViewer(Player player) {
        if (!(player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity)
                || slotIndexInMachine < 0 || slotIndexInMachine >= blockEntity.getModuleHandler().getSlots()) {
            return false;
        }
        ItemStack current = blockEntity.getModuleHandler().getStackInSlot(slotIndexInMachine);
        return blockEntity.hasModuleConfigViewer(slotIndexInMachine, player)
                && !current.isEmpty() && current.getItem() == moduleStack.getItem();
    }

    /** @return configured module's slot index in the machine grid */
    public int getSlotIndexInMachine() {
        return slotIndexInMachine;
    }

    /** Returns whether the supplied machine position and module slot identify this menu's target.
     *
     * @param pos machine position to compare
     * @param slotIndex module-grid slot to compare
     * @return whether the supplied position and slot identify this menu's target
     */
    public boolean matchesModule(BlockPos pos, int slotIndex) {
        return blockPos.equals(pos) && slotIndexInMachine == slotIndex;
    }

    /**
     * Checks both the configured target coordinates and module item for a setting update.
     *
     * @param pos machine position from the setting request
     * @param moduleSlot module-grid slot from the setting request
     * @param moduleItem expected installed module item
     * @return whether the request's coordinates and expected module item match this menu's target
     */
    @Override
    public boolean matchesModuleSettingTarget(BlockPos pos, int moduleSlot, Item moduleItem) {
        return matchesModule(pos, moduleSlot) && getModuleStack().getItem() == moduleItem;
    }

    /**
     * Saves provider state only when the installed module still matches and the player may edit it,
     * releases this player's viewer claim, then performs normal menu cleanup.
     *
     * @param player player whose menu is closing
     */
    @Override
    public void removed(@NotNull Player player) {
        if (!player.level().isClientSide()
                && player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity be) {
            if (slotIndexInMachine >= 0 && slotIndexInMachine < be.getModuleHandler().getSlots()) {
                ItemStack current = be.getModuleHandler().getStackInSlot(slotIndexInMachine);
                if (!current.isEmpty() && current.getItem() == moduleStack.getItem()) {
                    if (be.canEditConfiguration(player)) {
                        if (current.getItem() instanceof IModuleMenuProvider provider) {
                            provider.saveMenuData((IModuleMenuContext) this, player.registryAccess());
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