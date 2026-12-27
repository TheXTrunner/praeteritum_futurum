package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuContext;
import com.thextrunner.praeteritum_futurum.api.module.ICustomScreenProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuProvider;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.screen.GenericModuleConfigMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Filter Module: controls which item types pass through adjacent logistics routes.
 * <p>
 * Extends LogisticsModuleItem to provide whitelist/blacklist filtering. When placed
 * adjacent to a participating logistics module or inventory route, it checks each item
 * against its 27-slot filter list. The basic filter matches item identity only; item
 * components and block-entity data are reserved for more advanced filtering behavior.
 * <p>
 * Two modes:
 * <ul>
 *   <li>Whitelist: only items in the filter list are allowed through</li>
 *   <li>Blacklist: all items except those in the filter list are allowed through</li>
 * </ul>
 * <p>
 * Implements IModuleMenuProvider to provide a custom 27-slot config screen where
 * players can drag and drop items to set their filter list.
 */
public class FilterModuleItem extends LogisticsModuleItem
        implements IModuleMenuProvider, ICustomScreenProvider, IModuleAnalogOutput {

    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        FilterMode mode = getFilterMode(stack);
        return List.of(Component.translatable("tooltip.praeteritum_futurum.filter_mode",
                Component.translatable("module.praeteritum_futurum.filter_module.mode."
                        + mode.name().toLowerCase(java.util.Locale.ROOT)))
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack,
                                                      MachineFrameworkBlockEntity blockEntity,
                                                      int slotIndex) {
        List<Component> tooltip = new ArrayList<>(getMachineOverviewTooltip(stack));
        if (blockEntity == null || blockEntity.getLevel() == null) {
            return tooltip;
        }

        ItemStackHandler filters = getFilterInventory(stack, blockEntity.getLevel().registryAccess());
        int activeFilters = 0;
        for (int slot = 0; slot < filters.getSlots(); slot++) {
            if (!filters.getStackInSlot(slot).isEmpty()) {
                activeFilters++;
            }
        }
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.filter_items",
                activeFilters, FILTER_SLOTS).withStyle(ChatFormatting.GRAY));
        return tooltip;
    }

    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        if (getFilterMode(stack) != FilterMode.WHITELIST) return true;
        if (blockEntity == null || blockEntity.getLevel() == null) return false;
        ItemStackHandler filters = getFilterInventory(stack, blockEntity.getLevel().registryAccess());
        for (int slot = 0; slot < filters.getSlots(); slot++) {
            if (!filters.getStackInSlot(slot).isEmpty()) return true;
        }
        return false;
    }

    /** Number of filter slots in the module's config screen (3×9 grid). */
    public static final int FILTER_SLOTS = 27;
    public static final ResourceLocation CONFIG_SCREEN_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "filter_config");
    public static final ResourceLocation FILTER_MODE_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "filter_mode");

    private final ModuleSetting<Integer> filterModeSetting = new ModuleSetting<>(
            FILTER_MODE_SETTING_ID, Codec.INT,
            (stack, context) -> getFilterMode(stack).ordinal(),
            (stack, value, context) -> value >= 0 && value < FilterMode.values().length,
            (stack, value, context) -> setFilterMode(stack, FilterMode.fromId(value)));

    /**
     * Enum defining the filter modes — whitelist allows only listed items,
     * blacklist blocks only listed items.
     */
    public enum FilterMode {
        WHITELIST("Whitelist"),
        BLACKLIST("Blacklist");

        private final String label;

        FilterMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public FilterMode next() {
            return this == WHITELIST ? BLACKLIST : WHITELIST;
        }

        public static FilterMode fromId(int id) {
            return id >= 0 && id < values().length ? values()[id] : WHITELIST;
        }
    }

    /**
     * Constructs the Filter Module with the given properties.
     *
     * @param properties The item properties
     */
    public FilterModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return level == null ? 0
                : IModuleAnalogOutput.getItemHandlerSignal(getFilterInventory(moduleStack, level.registryAccess()));
    }

    @Override
    public ResourceLocation getConfigScreenId() {
        return CONFIG_SCREEN_ID;
    }

    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return FILTER_MODE_SETTING_ID.equals(id) ? filterModeSetting : super.getModuleSetting(id);
    }

    public ModuleSetting<Integer> getFilterModeSetting() {
        return filterModeSetting;
    }

    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/filter_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
    }

    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= MachineFrameworkBlockEntity.GRID_SIZE) {
            return List.of();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
            if (adjacentSlot < 0) continue;

            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (!canAffectAdjacentModule(adjacentStack)) continue;

            indicators.add(new ModuleFlowIndicator(direction,
                    ModuleFlowIndicator.FlowDirection.NONE,
                    ModuleFlowIndicator.Shape.FILTER_LINK, 0xFFFFC1D6));
        }
        return indicators;
    }

    private static boolean canAffectAdjacentModule(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(ModItems.INVENTORY_MODULE.get())
                || stack.is(ModItems.IO_MODULE.get())
                || stack.is(ModItems.EJECTION_MODULE.get())
                || stack.is(ModItems.BLOCK_MANIPULATOR_MODULE.get())
                || stack.is(ModItems.JUKEBOX_MODULE.get())) return true;
        return false;
    }

    @Override
    public void openConfiguration(ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos) {
        SimpleMenuProvider provider = new SimpleMenuProvider(
                (containerId, playerInventory, p) -> new GenericModuleConfigMenu(containerId, playerInventory, moduleStack, slotIndex, blockPos),
                moduleStack.getHoverName()
        );

        player.openMenu(provider, buf -> {
            ItemStack.STREAM_CODEC.encode(buf, moduleStack);
            buf.writeInt(slotIndex);
            buf.writeBlockPos(blockPos);
        });
    }

    @Override
    public void addModuleSlots(Inventory playerInventory, ItemStack moduleStack, BlockPos blockPos,
                               Consumer<Slot> slotAdder, int moduleSlotIndex) {
        HolderLookup.Provider registries = playerInventory.player.registryAccess();
        MachineFrameworkBlockEntity blockEntity = playerInventory.player.level().getBlockEntity(blockPos)
                instanceof MachineFrameworkBlockEntity machine ? machine : null;
        ItemStackHandler ghostHandler = blockEntity != null && moduleSlotIndex >= 0
                ? blockEntity.getOrCreateModuleInventoryHandler(moduleSlotIndex, moduleStack, FILTER_SLOTS, registries,
                        stack -> getFilterInventory(stack, registries),
                        (stack, handler) -> saveFilterInventory(stack, handler, registries))
                : getFilterInventory(moduleStack, registries);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                slotAdder.accept(new SlotItemHandler(ghostHandler, index, 8 + col * 18, 18 + row * 18) {
                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        return true;
                    }

                    @Override
                    public boolean mayPickup(@NotNull Player player) {
                        return false;
                    }
                });
            }
        }
    }

    @Override
    public void saveMenuData(IModuleMenuContext menu, HolderLookup.Provider registries) {
        ItemStackHandler inventory = new ItemStackHandler(FILTER_SLOTS);
        for (int slot = 0; slot < FILTER_SLOTS && slot < menu.getSlots().size(); slot++) {
            ItemStack filter = menu.getSlots().get(slot).getItem();
            inventory.setStackInSlot(slot, filter.isEmpty() ? ItemStack.EMPTY : filter.copyWithCount(1));
        }
        saveFilterInventory(menu.getModuleStack(), inventory, registries);
    }

    @Override
    public void handleMenuClick(IModuleMenuContext menu, int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < FILTER_SLOTS && slotId < menu.getModuleSlotCount()) {
            ItemStack carried = menu.getCarried();
            ItemStackHandler ghostHandler = getFilterInventory(menu.getModuleStack(), player.registryAccess());

            if (carried.isEmpty()) {
                ghostHandler.setStackInSlot(slotId, ItemStack.EMPTY);
            } else {
                ItemStack ghostCopy = carried.copyWithCount(1);
                ghostHandler.setStackInSlot(slotId, ghostCopy);
            }
            saveFilterInventory(menu.getModuleStack(), ghostHandler, player.registryAccess());

            if (slotId < menu.getSlots().size()) {
                menu.getSlots().get(slotId).set(ghostHandler.getStackInSlot(slotId));
            }

            menu.broadcastChanges();
            return;
        }
        menu.handleVanillaClick(slotId, button, clickType, player);
    }

    @Override
    public ItemStack handleQuickMove(IModuleMenuContext menu, Player player, int index) {
        List<Slot> slots = menu.getSlots();
        int moduleSlotCount = menu.getModuleSlotCount();
        if (index >= moduleSlotCount && index < slots.size()) {
            Slot slot = slots.get(index);
            if (slot.hasItem()) {
                ItemStack stackToFilter = slot.getItem();
                ItemStackHandler ghostHandler = getFilterInventory(menu.getModuleStack(), player.registryAccess());
                for (int i = 0; i < Math.min(FILTER_SLOTS, moduleSlotCount); i++) {
                    if (ghostHandler.getStackInSlot(i).isEmpty()) {
                        ghostHandler.setStackInSlot(i, stackToFilter.copyWithCount(1));
                        if (i < slots.size()) {
                            slots.get(i).set(ghostHandler.getStackInSlot(i));
                        }
                        saveFilterInventory(menu.getModuleStack(), ghostHandler, player.registryAccess());
                        break;
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    public static ItemStackHandler getFilterInventory(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(FILTER_SLOTS);
        CompoundTag filterTag = getCustomTag(stack, "FilterItems");
        if (!filterTag.isEmpty()) {
            handler.deserializeNBT(registries, filterTag);
        }
        return handler;
    }

    public static void saveFilterInventory(ItemStack stack, ItemStackHandler handler, HolderLookup.Provider registries) {
        CompoundTag serialized = handler.serializeNBT(registries);
        modifyCustomData(stack, "FilterItems", tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, Objects.requireNonNull(serialized.get(key)));
            }
        });

        boolean hasItems = false;
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                hasItems = true;
                break;
            }
        }
        updateStackSize(stack, hasItems || getFilterMode(stack) != FilterMode.WHITELIST);
    }

    public static FilterMode getFilterMode(ItemStack stack) {
        CompoundTag tag = getCustomTag(stack, "FilterConfig");
        return tag.contains("Mode") ? FilterMode.fromId(tag.getInt("Mode")) : FilterMode.WHITELIST;
    }

    public static void setFilterMode(ItemStack stack, FilterMode mode) {
        modifyCustomData(stack, "FilterConfig", tag -> tag.putInt("Mode", mode.ordinal()));
        updateStackSize(stack, true);
    }

    /** Returns true when a filter beside any linked module slot rejects the item type. */
    public static boolean isItemBlockedByFilters(MachineFrameworkBlockEntity blockEntity, ItemStack stack,
                                                 int... linkedModuleSlots) {
        Level level = blockEntity.getLevel();
        if (level == null) return false;
        HolderLookup.Provider registries = level.registryAccess();

        for (int linkedModuleSlot : linkedModuleSlots) {
            if (linkedModuleSlot < 0 || linkedModuleSlot >= blockEntity.getModuleHandler().getSlots()) {
                continue;
            }
            for (int adj : blockEntity.getAdjacentSlots(linkedModuleSlot)) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(adj);
                if (moduleStack.is(ModItems.FILTER_MODULE.get())) {
                    if (!test(moduleStack, stack, registries)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * Tests an item against a filter's type-only whitelist or blacklist. Empty targets match no type,
     * so they pass blacklists and fail whitelists.
     */
    public static boolean test(ItemStack filterModuleStack, ItemStack targetStack, HolderLookup.Provider registries) {
        FilterMode mode = getFilterMode(filterModuleStack);
        if (targetStack.isEmpty()) return mode == FilterMode.BLACKLIST;

        ItemStackHandler handler = getFilterInventory(filterModuleStack, registries);

        boolean foundMatch = false;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack filterItem = handler.getStackInSlot(i);
            if (!filterItem.isEmpty() && filterItem.is(targetStack.getItem())) {
                foundMatch = true;
                break;
            }
        }

        if (mode == FilterMode.WHITELIST) {
            return foundMatch; // Whitelist: must match to pass
        } else {
            return !foundMatch; // Blacklist: must NOT match to pass
        }
    }

    @Override
    protected boolean hasItemTooltipConfiguration(ItemStack stack, Item.TooltipContext context) {
        boolean configured = getFilterMode(stack) != FilterMode.WHITELIST;
        if (context.registries() != null) {
            ItemStackHandler handler = getFilterInventory(stack, context.registries());
            for (int slot = 0; slot < handler.getSlots() && !configured; slot++) {
                configured = !handler.getStackInSlot(slot).isEmpty();
            }
        } else {
            configured |= stack.getMaxStackSize() == 1;
        }
        return configured;
    }
}
