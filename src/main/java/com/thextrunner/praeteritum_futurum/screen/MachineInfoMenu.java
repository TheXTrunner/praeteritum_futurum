package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingMenu;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingProvider;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanelRegistry;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.inventory.ModuleAwareSlotItemHandler;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.HashMap;
import java.util.Map;

/**
 * Container menu backing the Machine Framework information screen.
 * <p>
 * Displays the machine's module inventory and the player's inventory. Private-machine visitors can
 * use operational item slots, but cannot change module configuration or placement.
 * Opened when the player right-clicks the Machine Framework without holding any item.
 */
public class MachineInfoMenu extends BaseMachineContainerMenu implements IModuleSettingMenu, MachineAccessMenu {
    /** Reference to the machine framework block entity. */
    private final MachineFrameworkBlockEntity blockEntity;
    private final MachineGridLayout gridLayout;
    private final int machineGridSize;
    private final int playerInventorySlotStart;
    private final int playerInventorySlotEnd;
    private final int moduleDataCount;
    private final int publicStateDataIndex;
    private final int accessPermissionDataIndex;
    private final Player player;
    private final int initialConfiguringSlotIndex;
    private final HolderLookup.Provider registries;
    private final Map<Integer, ModulePanelSlotInfo> modulePanelSlots = new HashMap<>();
    private final Map<PanelSlotKey, Integer> modulePanelMenuSlots = new HashMap<>();
    private int activeModulePanelSlot = -1;
    private int activeModulePanelState;
    private int activeModuleSettingTarget = -1;
    private boolean syncedPublicState;
    private boolean syncedAccessPermission;

    /** Creates the read-only menu from its network opening data.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param extraData machine position and optional initially configured module slot
     */
    public MachineInfoMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, readOpenData(playerInventory, extraData));
    }

    /** Resolves network opening data to the local machine and initial inline-overlay target.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param openData resolved machine and module target
     */
    private MachineInfoMenu(int containerId, Inventory playerInventory, OpenData openData) {
        this(containerId, playerInventory, openData.blockEntity(), openData.configuringSlotIndex());
    }

    /** Reads the machine position and optional configuring slot from menu opening data.
     *
     * @param playerInventory inventory used to resolve the machine in the viewer's level
     * @param extraData serialized opening data, or {@code null} when no data is available
     * @return resolved machine and target slot, with a {@code null} machine when resolution fails
     */
    private static OpenData readOpenData(Inventory playerInventory, FriendlyByteBuf extraData) {
        // In spectator mode, extraData can be null
        if (extraData == null) {
            return new OpenData(null, -1);
        }
        BlockPos pos = extraData.readBlockPos();
        int configuringSlotIndex = extraData.readableBytes() > 0 ? extraData.readVarInt() : -1;
        if (playerInventory.player.level().getBlockEntity(pos) instanceof MachineFrameworkBlockEntity be) {
            return new OpenData(be, configuringSlotIndex);
        }
        return new OpenData(null, -1);
    }

    /** Creates a read-only menu without an initially open module overlay.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param blockEntity machine whose grid is displayed, or {@code null} for an unavailable target
     */
    public MachineInfoMenu(int containerId, Inventory playerInventory, MachineFrameworkBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, -1);
    }

    /** Creates a read-only menu with an optional inline module overlay selected initially.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param blockEntity machine whose grid is displayed, or {@code null} for an unavailable target
     * @param initialConfiguringSlotIndex module grid slot to configure initially, or {@code -1} for none
     */
    public MachineInfoMenu(int containerId, Inventory playerInventory, MachineFrameworkBlockEntity blockEntity,
                           int initialConfiguringSlotIndex) {
        super(ModMenuTypes.MACHINE_INFO_MENU.get(), containerId, blockEntity != null ? blockEntity.getBlockPos() : BlockPos.ZERO);
        this.blockEntity = blockEntity;
        this.gridLayout = blockEntity == null
                ? MachineGridLayout.MACHINE_FRAMEWORK : blockEntity.getGridLayout();
        this.machineGridSize = gridLayout.slotCount();
        this.playerInventorySlotStart = machineGridSize;
        this.playerInventorySlotEnd = machineGridSize + 36;
        this.moduleDataCount = machineGridSize * 4;
        this.publicStateDataIndex = moduleDataCount;
        this.accessPermissionDataIndex = moduleDataCount + 1;
        this.player = playerInventory.player;
        this.initialConfiguringSlotIndex = initialConfiguringSlotIndex;
        this.activeModuleSettingTarget = -1;
        this.registries = playerInventory.player.registryAccess();
        if (initialConfiguringSlotIndex >= 0) {
            setActiveModuleSettingTarget(initialConfiguringSlotIndex);
        }
        this.syncedPublicState = blockEntity != null && blockEntity.isPublic();
        this.syncedAccessPermission = blockEntity != null && blockEntity.canChangeAccess(playerInventory.player);

        this.addDataSlots(new net.minecraft.world.inventory.ContainerData() {
            /** Reads a module data value or one of the machine access values for synchronization.
             *
             * @param index synchronized data index
             * @return the selected value, or zero when the machine or index is unavailable
             */
            @Override
            public int get(int index) {
                if (blockEntity == null) return 0;
                if (index == publicStateDataIndex) return blockEntity.isPublic() ? 1 : 0;
                if (index == accessPermissionDataIndex) {
                    return blockEntity.canChangeAccess(playerInventory.player) ? 1 : 0;
                }
                if (index < 0 || index >= moduleDataCount) return 0;
                int slot = index / 4;
                int channel = index % 4;
                return blockEntity.getModuleData(slot, channel);
            }

            /** Applies a client update to module data or the cached machine access state.
             *
             * @param index synchronized data index
             * @param value value received from the server
             */
            @Override
            public void set(int index, int value) {
                if (blockEntity == null) return;
                if (index == publicStateDataIndex) {
                    syncedPublicState = value != 0;
                    return;
                }
                if (index == accessPermissionDataIndex) {
                    syncedAccessPermission = value != 0;
                    return;
                }
                if (index < 0 || index >= moduleDataCount) return;
                int slot = index / 4;
                int channel = index % 4;
                blockEntity.setModuleData(slot, channel, value);
            }

            /** Returns the module data channels and two machine access values synchronized by this menu. */
            @Override
            public int getCount() {
                return moduleDataCount + 2;
            }
        });

        for (int row = 0; row < gridLayout.rows(); ++row) {
            for (int col = 0; col < gridLayout.columns(); ++col) {
                int index = gridLayout.slotIndex(row, col);
                this.addSlot(new ModuleAwareSlotItemHandler(
                        blockEntity,
                        index,
                        8 + col * 18,
                        18 + row * 18
                ) {
                    /** Allows insertion only when this module's inventory interaction is currently available. */
                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        return isInventorySlotInteractionAllowed(index) && super.mayPlace(stack);
                    }

                    /** Allows removal only when this module's inventory interaction is currently available. */
                    @Override
                    public boolean mayPickup(@NotNull Player player) {
                        return isInventorySlotInteractionAllowed(index) && super.mayPickup(player);
                    }

                    /** Hides this slot when an open module panel covers its screen bounds. */
                    @Override
                    public boolean isActive() {
                        return !isCoveredByModulePanel(this);
                    }
                });
            }
        }

        int playerInventoryY = gridLayout.rows() > MachineGridLayout.MACHINE_FRAMEWORK.rows() ? 140 : 84;
        addPlayerInventory(playerInventory, playerInventoryY, playerInventoryY + 58);

        addModulePanelSlots();
    }

    /** Hides player-inventory slots covered by the active inline module panel.
     *
     * @param slot player-inventory slot to inspect
     * @return whether the slot remains visible and usable outside the panel
     */
    @Override
    protected boolean isPlayerInventorySlotActive(Slot slot) {
        return !isCoveredByModulePanel(slot);
    }

    /** Checks whether normal inventory interaction is permitted for a machine grid slot.
     *
     * @param slotIndex module grid slot to inspect
     * @return whether the slot is usable outside an inline-only module overlay, or belongs to the active target
     */
    private boolean isInventorySlotInteractionAllowed(int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= machineGridSize) return false;
        int globalSlot = slotIndex;
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlot);
        return !(moduleStack.getItem() instanceof IModuleInventoryAccess module
                && module.getInventoryInteractionMode() == IModuleInventoryAccess.InteractionMode.INLINE_ONLY)
                || activeModuleSettingTarget == globalSlot;
    }

    /** Adds menu slots contributed by registered module panels and records their panel-local mapping. */
    private void addModulePanelSlots() {
        if (blockEntity == null) return;
        ModulePanel.MenuContext context = new ModulePanel.MenuContext() {
            /** Returns the player viewing this machine menu. */
            @Override
            public Player player() {
                return player;
            }

            /** Returns registries used to encode and decode panel item data. */
            @Override
            public HolderLookup.Provider registries() {
                return registries;
            }

            /** Returns the grid slot that currently owns the open panel. */
            @Override
            public int getActiveModuleSlot() {
                return activeModulePanelSlot;
            }

            /** Returns the installed stack for the active module, or an empty stack without a valid target. */
            @Override
            public ItemStack getActiveModuleStack() {
                int moduleSlot = getActiveModuleSlot();
                return moduleSlot < 0 || moduleSlot >= blockEntity.getModuleHandler().getSlots()
                        ? ItemStack.EMPTY
                        : blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
            }

            /** Checks whether a panel-local slot is enabled in the current panel state.
             *
             * @param moduleSlot grid slot owning the panel
             * @param panelSlot panel-local slot index
             * @return whether the panel slot is active
             */
            @Override
            public boolean isModulePanelSlotActive(int moduleSlot, int panelSlot) {
                return MachineInfoMenu.this.isModulePanelSlotActive(moduleSlot, panelSlot);
            }

            /** Returns whether the current player can edit machine configuration. */
            @Override
            public boolean canEditConfiguration() {
                return blockEntity.canEditConfiguration(player);
            }

            /** Gets or creates the saved item handler used by a module panel.
             *
             * @param moduleSlot owning module grid slot
             * @param moduleStack installed module stack
             * @param slotCount number of handler slots to create
             * @param loader reads an existing handler from the module stack
             * @param saver persists the handler back to the module stack
             * @return existing or newly created module inventory handler
             */
            @Override
            public ItemStackHandler getOrCreateModuleInventoryHandler(
                    int moduleSlot, ItemStack moduleStack, int slotCount,
                    Function<ItemStack, ItemStackHandler> loader,
                    BiConsumer<ItemStack, ItemStackHandler> saver) {
                return blockEntity.getOrCreateModuleInventoryHandler(
                        moduleSlot, moduleStack, slotCount, registries, loader, saver);
            }
        };
        for (ModulePanel panel : ModulePanelRegistry.getPanels()) {
            for (ModulePanel.SlotDefinition definition : panel.createMenuSlots(context)) {
                int panelSlot = definition.panelSlot();
                int menuSlot = this.slots.size();
                this.addSlot(new SlotItemHandler(definition.itemHandler(), definition.handlerSlot(),
                        definition.x(), definition.y()) {
                    /** Activates the panel slot only when its panel state enables it. */
                    @Override
                    public boolean isActive() {
                        return isModulePanelSlotActive(panel.getId(), panelSlot);
                    }

                    /** Allows item insertion only for an active panel slot when the viewer may edit configuration.
                     *
                     * @param stack candidate stack to place
                     * @return whether the stack may be inserted
                     */
                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        return isModulePanelSlotActive(panel.getId(), panelSlot)
                                && blockEntity.canEditConfiguration(player) && super.mayPlace(stack);
                    }

                    /** Allows item removal only for an active panel slot when the viewer may edit configuration.
                     *
                     * @param player player attempting to remove the item
                     * @return whether the item may be picked up
                     */
                    @Override
                    public boolean mayPickup(@NotNull Player player) {
                        return isModulePanelSlotActive(panel.getId(), panelSlot)
                                && blockEntity.canEditConfiguration(player) && super.mayPickup(player);
                    }
                });
                modulePanelSlots.put(menuSlot, new ModulePanelSlotInfo(panel, panelSlot));
                modulePanelMenuSlots.put(new PanelSlotKey(panel.getId(), panelSlot), menuSlot);
            }
        }
    }

    /** Checks whether an open module panel visually covers the supplied menu slot.
     *
     * @param slot menu slot to test
     * @return whether the active panel covers the slot and the slot is not one of the panel's own slots
     */
    private boolean isCoveredByModulePanel(Slot slot) {
        int menuSlotIndex = slots.indexOf(slot);
        if (activeModulePanelSlot < 0 || modulePanelSlots.containsKey(menuSlotIndex)) return false;
        ModulePanel panel = getActiveModulePanel();
        if (panel == null) return false;
        ModulePanel.Bounds bounds = panel.getBounds();
        return slot.x < bounds.x() + bounds.width()
                && slot.x + 16 > bounds.x()
                && slot.y < bounds.y() + bounds.height()
                && slot.y + 16 > bounds.y();
    }

    /** Opens, updates, or closes the panel for a module slot when its state is valid.
     *
     * @param moduleSlot module grid slot owning the panel
     * @param open whether the panel should be open
     * @param state panel-specific state value
     */
    public void setModulePanelState(int moduleSlot, boolean open, int state) {
        if (!open) {
            if (activeModulePanelSlot == moduleSlot) {
                activeModulePanelSlot = -1;
                activeModulePanelState = 0;
            }
            return;
        }
        if (blockEntity == null || moduleSlot < 0 || moduleSlot >= blockEntity.getGridSize()) {
            activeModulePanelSlot = -1;
            activeModulePanelState = 0;
            return;
        }
        ModulePanel panel = getModulePanel(moduleSlot);
        if (panel == null || !panel.isValidState(state)) return;
        activeModulePanelSlot = moduleSlot;
        activeModulePanelState = state;
    }

    /** Selects a module for inline settings, or clears the selection with {@code -1}.
     *
     * @param moduleSlot module grid slot to select, or {@code -1} to clear the target
     * @return whether the requested target is accepted
     */
    public boolean setActiveModuleSettingTarget(int moduleSlot) {
        if (moduleSlot == -1) {
            activeModuleSettingTarget = -1;
            return true;
        }
        if (blockEntity == null || moduleSlot < 0 || moduleSlot >= blockEntity.getGridSize()) {
            return false;
        }

        ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        if (!(stack.getItem() instanceof BaseModuleItem module) || !module.opensInlineOverlay()
                || !(stack.getItem() instanceof IModuleSettingProvider)) {
            return false;
        }
        activeModuleSettingTarget = moduleSlot;
        return true;
    }

    /** Returns the module slot currently selected for inline settings.
     *
     * @return active module grid slot, or {@code -1} when none is selected
     */
    public int getActiveModuleSettingTarget() {
        return activeModuleSettingTarget;
    }

    /** Returns the module slot owning the active module panel.
     *
     * @return active module grid slot, or {@code -1} when no panel is open
     */
    public int getActiveModulePanelSlot() {
        return activeModulePanelSlot;
    }

    /** Returns the current state value supplied to the active module panel.
     *
     * @return panel state value
     */
    public int getActiveModulePanelState() {
        return activeModulePanelState;
    }

    /** Checks whether a registered module panel is currently open.
     *
     * @return whether the active slot resolves to a panel
     */
    public boolean isModulePanelOpen() {
        return getActiveModulePanel() != null;
    }

    /** Returns the active registered module panel, if any.
     *
     * @return active panel, or {@code null} when none is available
     */
    @Nullable
    public ModulePanel getActiveModulePanel() {
        return getModulePanel(activeModulePanelSlot);
    }

    /** Resolves the registered panel supplied by the module installed at a grid slot.
     *
     * @param moduleSlot module grid slot to inspect
     * @return registered panel, or {@code null} when the slot has no registered panel
     */
    @Nullable
    public ModulePanel getModulePanel(int moduleSlot) {
        if (blockEntity == null || moduleSlot < 0
                || moduleSlot >= blockEntity.getModuleHandler().getSlots()) {
            return null;
        }
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        if (!(moduleStack.getItem() instanceof IModulePanelProvider provider)) return null;
        ModulePanel modulePanel = provider.getModulePanel();
        return ModulePanelRegistry.get(modulePanel.getId());
    }

    /** Resolves a panel-local slot to its menu slot for the module at the supplied grid position.
     *
     * @param moduleSlot module grid slot owning the panel
     * @param panelSlot panel-local slot index
     * @return menu slot index, or {@code -1} when no matching panel slot is registered
     */
    public int getModulePanelMenuSlot(int moduleSlot, int panelSlot) {
        ModulePanel panel = getModulePanel(moduleSlot);
        return panel == null ? -1 : getModulePanelMenuSlot(panel.getId(), panelSlot);
    }

    /** Resolves a panel ID and local slot to the corresponding menu slot.
     *
     * @param panelId registered panel identifier
     * @param panelSlot panel-local slot index
     * @return menu slot index, or {@code -1} when the pair is not registered
     */
    public int getModulePanelMenuSlot(ResourceLocation panelId, int panelSlot) {
        return modulePanelMenuSlots.getOrDefault(new PanelSlotKey(panelId, panelSlot), -1);
    }

    /** Checks whether a menu slot belongs to a registered module panel.
     *
     * @param menuSlot menu slot index
     * @return whether the slot is owned by a module panel
     */
    public boolean isModulePanelSlot(int menuSlot) {
        return modulePanelSlots.containsKey(menuSlot);
    }

    /** Returns the panel-local index associated with a menu slot.
     *
     * @param menuSlot menu slot index
     * @return panel-local slot index, or {@code -1} when it is not a panel slot
     */
    public int getModulePanelSlotIndex(int menuSlot) {
        ModulePanelSlotInfo info = modulePanelSlots.get(menuSlot);
        return info == null ? -1 : info.panelSlot();
    }

    /** Checks whether a panel-local slot is active for the panel and state currently displayed.
     *
     * @param moduleSlot module grid slot owning the panel
     * @param panelSlot panel-local slot index
     * @return whether the requested slot is active in the current panel state
     */
    public boolean isModulePanelSlotActive(int moduleSlot, int panelSlot) {
        ModulePanel panel = getModulePanel(moduleSlot);
        return panel != null && activeModulePanelSlot == moduleSlot
                && isModulePanelSlotActive(panel.getId(), panelSlot);
    }

    /** Checks whether a panel-local slot is active for the current panel state.
     *
     * @param panelId panel identifier to compare
     * @param panelSlot panel-local slot index
     * @return whether the current panel matches and activates the slot
     */
    private boolean isModulePanelSlotActive(ResourceLocation panelId, int panelSlot) {
        ModulePanel panel = getActiveModulePanel();
        return panel != null && panel.getId().equals(panelId)
                && panel.isMenuSlotActive(panelSlot, activeModulePanelState);
    }

    /** Checks whether a menu slot belongs to the viewer's inventory or hotbar.
     *
     * @param menuSlot menu slot index
     * @return whether the index is within the player inventory slot range
     */
    public boolean isPlayerInventoryMenuSlot(int menuSlot) {
        return menuSlot >= playerInventorySlotStart && menuSlot < playerInventorySlotEnd;
    }

    /** Returns the first menu index occupied by the viewer's inventory.
     *
     * @return inclusive player-inventory menu slot start
     */
    public int getPlayerInventorySlotStart() {
        return playerInventorySlotStart;
    }

    /** Returns the end of the viewer's inventory range in this menu.
     *
     * @return exclusive player-inventory menu slot end
     */
    public int getPlayerInventorySlotEnd() {
        return playerInventorySlotEnd;
    }

    /** Blocks clicks on covered slots and panel slots that are inactive or not editable.
     *
     * @param slotId clicked menu slot
     * @param button mouse button index
     * @param clickType kind of menu click
     * @param player player performing the click
     */
    @Override
    public void clicked(int slotId, int button, @NotNull ClickType clickType, @NotNull Player player) {
        if (slotId >= 0 && slotId < this.slots.size() && isCoveredByModulePanel(this.slots.get(slotId))) {
            return;
        }
        ModulePanelSlotInfo panelSlotInfo = modulePanelSlots.get(slotId);
        if (panelSlotInfo != null) {
            if (!isModulePanelSlotActive(panelSlotInfo.panel().getId(), panelSlotInfo.panelSlot())
                    || blockEntity == null || !blockEntity.canEditConfiguration(player)) {
                return;
            }
        }

        super.clicked(slotId, button, clickType, player);
    }

    /** Moves an item between machine and player slots, or from an active panel slot to player inventory.
     *
     * @param player player performing the quick move
     * @param index menu slot selected for transfer
     * @return the original stack when a transfer occurs, or an empty stack when it cannot
     */
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        if (isCoveredByModulePanel(this.slots.get(index))) return ItemStack.EMPTY;
        ModulePanelSlotInfo panelSlotInfo = modulePanelSlots.get(index);
        if (panelSlotInfo != null) {
            if (!isModulePanelSlotActive(panelSlotInfo.panel().getId(), panelSlotInfo.panelSlot())
                    || blockEntity == null || !blockEntity.canEditConfiguration(player)) {
                return ItemStack.EMPTY;
            }
            Slot panelSlot = this.slots.get(index);
            if (!panelSlot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = panelSlot.getItem();
            ItemStack original = stack.copy();
            if (!this.moveItemStackTo(stack, playerInventorySlotStart, playerInventorySlotEnd, true)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) panelSlot.set(ItemStack.EMPTY);
            else panelSlot.setChanged();
            return original;
        }
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();

            int totalMachineSlots = machineGridSize;

            if (index < totalMachineSlots) {
                if (!this.moveItemStackTo(itemstack1, totalMachineSlots,
                        playerInventorySlotEnd, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!this.moveItemStackTo(itemstack1, 0, totalMachineSlots, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (itemstack1.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }

        return itemstack;
    }

    /** Returns the machine block entity represented by this menu.
     *
     * @return machine block entity, or {@code null} when opening data did not resolve a machine
     */
    public MachineFrameworkBlockEntity getBlockEntity() {
        return blockEntity;
    }

    /** Checks that a setting packet targets the currently active slot and the same installed item.
     *
     * @param pos machine block position carried by the packet
     * @param moduleSlot targeted module grid slot
     * @param moduleItem item expected to remain installed in that slot
     * @return whether the active menu authorizes the exact setting target
     */
    @Override
    public boolean matchesModuleSettingTarget(BlockPos pos, int moduleSlot, Item moduleItem) {
        return blockEntity != null && getBlockPos().equals(pos)
                && moduleSlot >= 0 && moduleSlot < blockEntity.getModuleHandler().getSlots()
                && activeModuleSettingTarget == moduleSlot
                && blockEntity.getModuleHandler().getStackInSlot(moduleSlot).getItem() == moduleItem;
    }

    /** Returns the module slot requested for inline configuration when this menu opened.
     *
     * @return initially requested grid slot, or {@code -1} when none was supplied
     */
    public int getInitialConfiguringSlotIndex() {
        return initialConfiguringSlotIndex;
    }

    /** Returns the number of grid slots represented by this menu.
     *
     * @return machine grid slot count
     */
    public int getGridSize() {
        return machineGridSize;
    }

    /** Returns the grid layout used to build this menu.
     *
     * @return machine grid layout
     */
    public MachineGridLayout getGridLayout() {
        return gridLayout;
    }

    /** Maps a valid global module slot to its grid menu slot index.
     *
     * @param globalSlot machine-wide module grid slot
     * @return corresponding menu slot index, or {@code -1} when outside the grid
     */
    public int getGridMenuSlotIndex(int globalSlot) {
        return globalSlot >= 0 && globalSlot < machineGridSize ? globalSlot : -1;
    }

    /** Maps a grid menu slot back to its global module slot.
     *
     * @param menuSlot menu slot index
     * @return global module slot, or {@code -1} when the menu slot is outside the grid
     */
    public int getGlobalGridSlot(int menuSlot) {
        return getGridMenuSlotIndex(menuSlot);
    }

    /** Returns the menu index for a grid slot visible in this menu.
     *
     * @param globalSlot machine-wide module grid slot
     * @return visible menu slot index, or {@code -1} when outside the grid
     */
    public int getVisibleGridSlotIndex(int globalSlot) {
        return getGridMenuSlotIndex(globalSlot);
    }

    /** Returns the registry lookup used to serialize module panel data in this menu.
     *
     * @return menu registry lookup provider
     */
    public HolderLookup.Provider getRegistries() {
        return registries;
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

    private record ModulePanelSlotInfo(ModulePanel panel, int panelSlot) {}

    private record PanelSlotKey(ResourceLocation panelId, int panelSlot) {}

    private record OpenData(MachineFrameworkBlockEntity blockEntity, int configuringSlotIndex) {}
}