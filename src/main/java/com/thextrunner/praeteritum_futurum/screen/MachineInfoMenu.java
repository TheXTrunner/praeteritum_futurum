package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingMenu;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingProvider;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanelRegistry;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.inventory.ModuleAwareSlotItemHandler;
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
 * Displays the 27-slot module grid and the player's inventory. Private-machine visitors can
 * use operational item slots, but cannot change module configuration or placement.
 * Opened when the player right-clicks the Machine Framework without holding any item.
 */
public class MachineInfoMenu extends BaseMachineContainerMenu implements IModuleSettingMenu, MachineAccessMenu {
    private static final int MODULE_DATA_COUNT = MachineFrameworkBlockEntity.GRID_SIZE * 4;
    private static final int PUBLIC_STATE_DATA_INDEX = MODULE_DATA_COUNT;
    private static final int ACCESS_PERMISSION_DATA_INDEX = MODULE_DATA_COUNT + 1;
    public static final int PLAYER_INVENTORY_SLOT_START = 27;
    public static final int PLAYER_INVENTORY_SLOT_END = 63;

    /** Reference to the machine framework block entity. */
    private final MachineFrameworkBlockEntity blockEntity;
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

    public MachineInfoMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, readOpenData(playerInventory, extraData));
    }

    private MachineInfoMenu(int containerId, Inventory playerInventory, OpenData openData) {
        this(containerId, playerInventory, openData.blockEntity(), openData.configuringSlotIndex());
    }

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

    public MachineInfoMenu(int containerId, Inventory playerInventory, MachineFrameworkBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, -1);
    }

    public MachineInfoMenu(int containerId, Inventory playerInventory, MachineFrameworkBlockEntity blockEntity,
                           int initialConfiguringSlotIndex) {
        super(ModMenuTypes.MACHINE_INFO_MENU.get(), containerId, blockEntity != null ? blockEntity.getBlockPos() : BlockPos.ZERO);
        this.blockEntity = blockEntity;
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
            @Override
            public int get(int index) {
                if (blockEntity == null) return 0;
                if (index == PUBLIC_STATE_DATA_INDEX) return blockEntity.isPublic() ? 1 : 0;
                if (index == ACCESS_PERMISSION_DATA_INDEX) {
                    return blockEntity.canChangeAccess(playerInventory.player) ? 1 : 0;
                }
                if (index < 0 || index >= MODULE_DATA_COUNT) return 0;
                int slot = index / 4;
                int channel = index % 4;
                return blockEntity.getModuleData(slot, channel);
            }

            @Override
            public void set(int index, int value) {
                if (blockEntity == null) return;
                if (index == PUBLIC_STATE_DATA_INDEX) {
                    syncedPublicState = value != 0;
                    return;
                }
                if (index == ACCESS_PERMISSION_DATA_INDEX) {
                    syncedAccessPermission = value != 0;
                    return;
                }
                if (index < 0 || index >= MODULE_DATA_COUNT) return;
                int slot = index / 4;
                int channel = index % 4;
                blockEntity.setModuleData(slot, channel, value);
            }

            @Override
            public int getCount() {
                return MODULE_DATA_COUNT + 2;
            }
        });

        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                int index = col + row * 9;
                this.addSlot(new ModuleAwareSlotItemHandler(
                        blockEntity,
                        index,
                        8 + col * 18,
                        18 + row * 18
                ) {
                    @Override
                    public boolean isActive() {
                        return !isCoveredByModulePanel(this);
                    }
                });
            }
        }

        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                this.addSlot(new Slot(
                        playerInventory,
                        col + row * 9 + 9,
                        8 + col * 18,
                        84 + row * 18
                ) {
                    @Override
                    public boolean isActive() {
                        return !isCoveredByModulePanel(this);
                    }
                });
            }
        }

        for (int col = 0; col < 9; ++col) {
            this.addSlot(new Slot(
                    playerInventory,
                    col,
                    8 + col * 18,
                    142
            ) {
                @Override
                public boolean isActive() {
                    return !isCoveredByModulePanel(this);
                }
            });
        }

        addModulePanelSlots();
    }

    private void addModulePanelSlots() {
        if (blockEntity == null) return;
        ModulePanel.MenuContext context = new ModulePanel.MenuContext() {
            @Override
            public Player player() {
                return player;
            }

            @Override
            public HolderLookup.Provider registries() {
                return registries;
            }

            @Override
            public int getActiveModuleSlot() {
                return activeModulePanelSlot;
            }

            @Override
            public ItemStack getActiveModuleStack() {
                int moduleSlot = getActiveModuleSlot();
                return moduleSlot < 0 || moduleSlot >= blockEntity.getModuleHandler().getSlots()
                        ? ItemStack.EMPTY
                        : blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
            }

            @Override
            public boolean isModulePanelSlotActive(int moduleSlot, int panelSlot) {
                return MachineInfoMenu.this.isModulePanelSlotActive(moduleSlot, panelSlot);
            }

            @Override
            public boolean canEditConfiguration() {
                return blockEntity.canEditConfiguration(player);
            }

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
                    @Override
                    public boolean isActive() {
                        return isModulePanelSlotActive(panel.getId(), panelSlot);
                    }

                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        return isModulePanelSlotActive(panel.getId(), panelSlot)
                                && blockEntity.canEditConfiguration(player) && super.mayPlace(stack);
                    }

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

    public void setModulePanelState(int moduleSlot, boolean open, int state) {
        if (!open) {
            if (activeModulePanelSlot == moduleSlot) {
                activeModulePanelSlot = -1;
                activeModulePanelState = 0;
            }
            return;
        }
        if (moduleSlot < 0 || moduleSlot >= MachineFrameworkBlockEntity.GRID_SIZE) {
            activeModulePanelSlot = -1;
            activeModulePanelState = 0;
            return;
        }
        ModulePanel panel = getModulePanel(moduleSlot);
        if (panel == null || !panel.isValidState(state)) return;
        activeModulePanelSlot = moduleSlot;
        activeModulePanelState = state;
    }

    public boolean setActiveModuleSettingTarget(int moduleSlot) {
        if (moduleSlot == -1) {
            activeModuleSettingTarget = -1;
            return true;
        }
        if (blockEntity == null || moduleSlot < 0 || moduleSlot >= MachineFrameworkBlockEntity.GRID_SIZE) {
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

    public int getActiveModuleSettingTarget() {
        return activeModuleSettingTarget;
    }

    public int getActiveModulePanelSlot() {
        return activeModulePanelSlot;
    }

    public int getActiveModulePanelState() {
        return activeModulePanelState;
    }

    public boolean isModulePanelOpen() {
        return getActiveModulePanel() != null;
    }

    @Nullable
    public ModulePanel getActiveModulePanel() {
        return getModulePanel(activeModulePanelSlot);
    }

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

    public int getModulePanelMenuSlot(int moduleSlot, int panelSlot) {
        ModulePanel panel = getModulePanel(moduleSlot);
        return panel == null ? -1 : getModulePanelMenuSlot(panel.getId(), panelSlot);
    }

    public int getModulePanelMenuSlot(ResourceLocation panelId, int panelSlot) {
        return modulePanelMenuSlots.getOrDefault(new PanelSlotKey(panelId, panelSlot), -1);
    }

    public boolean isModulePanelSlot(int menuSlot) {
        return modulePanelSlots.containsKey(menuSlot);
    }

    public int getModulePanelSlotIndex(int menuSlot) {
        ModulePanelSlotInfo info = modulePanelSlots.get(menuSlot);
        return info == null ? -1 : info.panelSlot();
    }

    public boolean isModulePanelSlotActive(int moduleSlot, int panelSlot) {
        ModulePanel panel = getModulePanel(moduleSlot);
        return panel != null && activeModulePanelSlot == moduleSlot
                && isModulePanelSlotActive(panel.getId(), panelSlot);
    }

    private boolean isModulePanelSlotActive(ResourceLocation panelId, int panelSlot) {
        ModulePanel panel = getActiveModulePanel();
        return panel != null && panel.getId().equals(panelId)
                && panel.isMenuSlotActive(panelSlot, activeModulePanelState);
    }

    public boolean isPlayerInventoryMenuSlot(int menuSlot) {
        return menuSlot >= PLAYER_INVENTORY_SLOT_START && menuSlot < PLAYER_INVENTORY_SLOT_END;
    }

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
            if (!this.moveItemStackTo(stack, PLAYER_INVENTORY_SLOT_START, PLAYER_INVENTORY_SLOT_END, true)) {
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

            int totalMachineSlots = MachineFrameworkBlockEntity.GRID_SIZE;

            if (index < totalMachineSlots) {
                if (!this.moveItemStackTo(itemstack1, totalMachineSlots,
                        PLAYER_INVENTORY_SLOT_END, true)) {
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

    public MachineFrameworkBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public boolean matchesModuleSettingTarget(BlockPos pos, int moduleSlot, Item moduleItem) {
        return blockEntity != null && getBlockPos().equals(pos)
                && moduleSlot >= 0 && moduleSlot < blockEntity.getModuleHandler().getSlots()
                && activeModuleSettingTarget == moduleSlot
                && blockEntity.getModuleHandler().getStackInSlot(moduleSlot).getItem() == moduleItem;
    }

    public int getInitialConfiguringSlotIndex() {
        return initialConfiguringSlotIndex;
    }

    public HolderLookup.Provider getRegistries() {
        return registries;
    }

    public boolean isPublicForDisplay() {
        return syncedPublicState;
    }

    public boolean canChangeAccessForDisplay() {
        return syncedAccessPermission;
    }

    private record ModulePanelSlotInfo(ModulePanel panel, int panelSlot) {}

    private record PanelSlotKey(ResourceLocation panelId, int panelSlot) {}

    private record OpenData(MachineFrameworkBlockEntity blockEntity, int configuringSlotIndex) {}
}