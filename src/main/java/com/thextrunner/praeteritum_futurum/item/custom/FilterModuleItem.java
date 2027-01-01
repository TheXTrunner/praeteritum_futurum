package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.fluid.FluidContainerAdapters;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuContext;
import com.thextrunner.praeteritum_futurum.api.module.ICustomScreenProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleItemTransferFilter;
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
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Filter Module: controls which item types pass through logistics routes and which fluids enter adjacent Tank banks.
 * <p>
 * Extends LogisticsModuleItem to provide whitelist/blacklist filtering. When placed
 * adjacent to a participating logistics module or inventory route, it checks each item
 * against its 27-slot filter list. Each slot contains either an item identity or a sampled fluid identity.
 * The basic item filter matches item identity only; item components and block-entity data are ignored.
 * <p>
 * Two modes:
 * <ul>
 *   <li>Whitelist: only listed items and sampled fluids are allowed through</li>
 *   <li>Blacklist: listed items and sampled fluids are rejected</li>
 * </ul>
 * <p>
 * Implements IModuleMenuProvider to provide a custom 27-slot config screen where
 * players can drag and drop items or sample fluids from compatible containers.
 */
public class FilterModuleItem extends LogisticsModuleItem
        implements IModuleMenuProvider, ICustomScreenProvider, IModuleAnalogOutput, IModuleItemTransferFilter {

    /** Returns the current whitelist or blacklist mode in the machine overview.
     *
     * @param stack installed Filter Module stack
     * @return one localized line describing the active mode
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        FilterMode mode = getFilterMode(stack);
        return List.of(Component.translatable("tooltip.praeteritum_futurum.filter_mode",
                Component.translatable("module.praeteritum_futurum.filter_module.mode."
                        + mode.name().toLowerCase(java.util.Locale.ROOT)))
                .withStyle(ChatFormatting.GRAY));
    }

    /** Adds counts of configured item and fluid samples to the machine overview.
     *
     * @param stack installed Filter Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return mode summary plus active sample counts when level context is available
     */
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
        int activeFluidFilters = getFluidFilterCount(stack, blockEntity.getLevel().registryAccess());
        if (activeFluidFilters > 0) {
            tooltip.add(Component.translatable("tooltip.praeteritum_futurum.filter_fluids",
                    activeFluidFilters, FILTER_SLOTS).withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }

    /** Marks blacklist mode as configured, or requires at least one sample for whitelist mode.
     *
     * @param stack installed Filter Module stack
     * @param blockEntity machine containing the module, when available
     * @param slotIndex module-grid slot containing this module
     * @return whether the saved mode and samples define a usable filter
     */
    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        if (getFilterMode(stack) != FilterMode.WHITELIST) return true;
        if (blockEntity == null || blockEntity.getLevel() == null) return false;
        ItemStackHandler filters = getFilterInventory(stack, blockEntity.getLevel().registryAccess());
        for (int slot = 0; slot < filters.getSlots(); slot++) {
            if (!filters.getStackInSlot(slot).isEmpty()) return true;
        }
        return hasFluidFilterSamples(stack, blockEntity.getLevel().registryAccess());
    }

    /** Number of filter slots in the module's config screen (3×9 grid). */
    public static final int FILTER_SLOTS = 27;
    private static final String FLUID_FILTERS_KEY = "FilterFluids";
    /** Config screen ID used to register the Filter Module's settings view. */
    public static final ResourceLocation CONFIG_SCREEN_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "filter_config");
    /** Setting ID used to synchronize the whitelist or blacklist mode. */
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
        /** Allow only item or fluid samples present in the filter. */
        WHITELIST("Whitelist"),
        /** Reject item or fluid samples present in the filter. */
        BLACKLIST("Blacklist");

        private final String label;

        /** Creates a filter mode with its configuration-control label.
         *
         * @param label English label used by the control
         */
        FilterMode(String label) {
            this.label = label;
        }

        /** Returns the mode's English label used by the configuration control.
         *
         * @return the mode label
         */
        public String getLabel() {
            return label;
        }

        /** Returns the other available filter mode.
         *
         * @return blacklist for whitelist, or whitelist for blacklist
         */
        public FilterMode next() {
            return this == WHITELIST ? BLACKLIST : WHITELIST;
        }

        /** Resolves a saved mode ordinal, defaulting to whitelist for invalid values.
         *
         * @param id saved mode ordinal
         * @return the matching mode or {@link #WHITELIST}
         */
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

    /** Reports fullness of the persisted 27-slot item-filter inventory.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Filter Module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Filter Module stack
     * @return comparator fullness signal, or zero when no level is available
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return level == null ? 0
                : IModuleAnalogOutput.getItemHandlerSignal(getFilterInventory(moduleStack, level.registryAccess()));
    }

    /** Returns the registered configuration-screen identifier for this module.
     *
     * @return Filter Module screen ID
     */
    @Override
    public ResourceLocation getConfigScreenId() {
        return CONFIG_SCREEN_ID;
    }

    /** Resolves the synchronized filter-mode setting or delegates other IDs to the base module.
     *
     * @param id setting identifier to resolve
     * @return matching setting descriptor, or the inherited result for another ID
     */
    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return FILTER_MODE_SETTING_ID.equals(id) ? filterModeSetting : super.getModuleSetting(id);
    }

    /** Returns the synchronized setting descriptor for filter mode.
     *
     * @return the mode setting
     */
    public ModuleSetting<Integer> getFilterModeSetting() {
        return filterModeSetting;
    }

    /** Draws the Filter Module overlay texture in its module slot.
     *
     * @param graphics machine configuration graphics
     * @param slot module-grid slot view
     * @param stack installed Filter Module stack
     * @param blockEntity machine containing the module
     */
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

    /** Shows filter-link indicators beside supported neighboring item or fluid routes.
     *
     * @param stack installed Filter Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return indicator for each valid adjacent module affected by this filter
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;

            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (!canAffectAdjacentModule(adjacentStack)) continue;

            indicators.add(new ModuleFlowIndicator(direction,
                    ModuleFlowIndicator.FlowDirection.NONE,
                    ModuleFlowIndicator.Shape.FILTER_LINK, 0xFFFFC1D6));
        }
        return indicators;
    }

    /** Checks whether the neighboring module type participates in item or fluid filtering.
     *
     * @param stack adjacent module stack
     * @return whether this Filter Module can affect that neighbor
     */
    private static boolean canAffectAdjacentModule(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(ModItems.INVENTORY_MODULE.get())
                || stack.is(ModItems.TANK_MODULE.get())
                || stack.is(ModItems.CATCHER_MODULE.get())
                || stack.is(ModItems.IO_MODULE.get())
                || stack.is(ModItems.EJECTION_MODULE.get())
                || stack.is(ModItems.BLOCK_MANIPULATOR_MODULE.get())
                || stack.is(ModItems.JUKEBOX_MODULE.get())) return true;
        return false;
    }

    /** Opens the generic module configuration menu for the selected Filter Module stack.
     *
     * @param player server player opening the configuration
     * @param moduleStack installed Filter Module stack
     * @param slotIndex module-grid slot containing this module
     * @param blockPos machine position
     */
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

    /** Adds 27 ghost filter slots that persist item samples and reject ordinary extraction.
     *
     * @param playerInventory inventory belonging to the viewer
     * @param moduleStack installed Filter Module stack
     * @param blockPos machine position
     * @param slotAdder consumer receiving each created menu slot
     * @param moduleSlotIndex module-grid slot containing this module
     */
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
                    /** Allows any carried item to be placed as a type-only filter sample. */
                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        return true;
                    }

                    /** Prevents normal extraction; custom click handling clears filter entries. */
                    @Override
                    public boolean mayPickup(@NotNull Player player) {
                        return false;
                    }
                });
            }
        }
    }

    /** Saves the menu's 27 item slots as single-stack filter samples.
     *
     * @param menu active module configuration menu
     * @param registries registry access used to serialize sample stacks
     */
    @Override
    public void saveMenuData(IModuleMenuContext menu, HolderLookup.Provider registries) {
        ItemStackHandler inventory = new ItemStackHandler(FILTER_SLOTS);
        for (int slot = 0; slot < FILTER_SLOTS && slot < menu.getSlots().size(); slot++) {
            ItemStack filter = menu.getSlots().get(slot).getItem();
            inventory.setStackInSlot(slot, filter.isEmpty() ? ItemStack.EMPTY : filter.copyWithCount(1));
        }
        saveFilterInventory(menu.getModuleStack(), inventory, registries);
    }

    /** Handles item-filter clearing, item sampling, fluid sampling, and quick-craft continuation.
     *
     * @param menu active module configuration menu
     * @param slotId clicked menu slot
     * @param button mouse button and quick-craft state
     * @param clickType menu click type
     * @param player player performing the click
     */
    @Override
    public void handleMenuClick(IModuleMenuContext menu, int slotId, int button, ClickType clickType, Player player) {
        if (clickType == ClickType.QUICK_CRAFT) {
            int quickCraftHeader = AbstractContainerMenu.getQuickcraftHeader(button);
            if (quickCraftHeader == AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE
                    && slotId >= 0 && slotId < FILTER_SLOTS && slotId < menu.getModuleSlotCount()) {
                int quickCraftType = AbstractContainerMenu.getQuickcraftType(button);
                if (quickCraftType == AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE
                        || quickCraftType == AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY) {
                    handleMenuClick(menu, slotId, quickCraftType, ClickType.PICKUP, player);
                }
                return;
            }
            menu.handleVanillaClick(slotId, button, clickType, player);
            return;
        }
        if (slotId >= 0 && slotId < FILTER_SLOTS && slotId < menu.getModuleSlotCount()) {
            ItemStack carried = menu.getCarried();
            ItemStack moduleStack = menu.getModuleStack();
            ItemStackHandler ghostHandler = getFilterInventory(moduleStack, player.registryAccess());
            boolean debugClick = Config.isDebugLoggingEnabled();
            if (debugClick) {
                PraeteritumFuturumMod.LOGGER.info(
                        "[FILTER CLICK DEBUG] provider side={} machine={} moduleSlot={} filterSlot={} button={} clickType={} carried={} beforeItem={} beforeFluid={}",
                        player.level().isClientSide ? "CLIENT" : "SERVER", menu.getBlockPos(),
                        menu.getSlotIndexInMachine(), slotId, button, clickType, carried,
                        ghostHandler.getStackInSlot(slotId),
                        getFluidFilterSample(moduleStack, slotId, player.registryAccess()));
            }

            String action;
            if (carried.isEmpty()) {
                ghostHandler.setStackInSlot(slotId, ItemStack.EMPTY);
                saveFilterInventory(moduleStack, ghostHandler, player.registryAccess());
                setFluidFilterSample(moduleStack, slotId, FluidStack.EMPTY, player.registryAccess());
                action = "CLEAR";
            } else {
                FluidStack sample = button == 1
                        && (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE)
                        ? sampleFluidFromContainer(carried) : FluidStack.EMPTY;
                if (!sample.isEmpty()) {
                    ghostHandler.setStackInSlot(slotId, ItemStack.EMPTY);
                    saveFilterInventory(moduleStack, ghostHandler, player.registryAccess());
                    setFluidFilterSample(moduleStack, slotId, sample, player.registryAccess());
                    action = "SAMPLE_FLUID";
                } else {
                    setFluidFilterSample(moduleStack, slotId, FluidStack.EMPTY, player.registryAccess());
                    ghostHandler.setStackInSlot(slotId, carried.copyWithCount(1));
                    saveFilterInventory(moduleStack, ghostHandler, player.registryAccess());
                    action = "SET_ITEM_FILTER";
                }
            }

            if (slotId < menu.getSlots().size()) {
                menu.getSlots().get(slotId).set(ghostHandler.getStackInSlot(slotId));
            }

            menu.broadcastChanges();
            if (debugClick) {
                PraeteritumFuturumMod.LOGGER.info(
                        "[FILTER CLICK DEBUG] applied side={} action={} filterSlot={} afterItem={} afterFluid={} carried={}",
                        player.level().isClientSide ? "CLIENT" : "SERVER", action, slotId,
                        getFilterInventory(moduleStack, player.registryAccess()).getStackInSlot(slotId),
                        getFluidFilterSample(moduleStack, slotId, player.registryAccess()), menu.getCarried());
            }
            return;
        }
        menu.handleVanillaClick(slotId, button, clickType, player);
    }

    /** Moves an item from the player's inventory into the first empty item-filter slot.
     *
     * @param menu active module configuration menu
     * @param player player performing the quick move
     * @param index clicked slot index in the menu
     * @return empty because filter samples are copied and do not consume the source stack
     */
    @Override
    public ItemStack handleQuickMove(IModuleMenuContext menu, Player player, int index) {
        List<Slot> slots = menu.getSlots();
        int moduleSlotCount = menu.getModuleSlotCount();
        if (index >= moduleSlotCount && index < slots.size()) {
            Slot slot = slots.get(index);
            if (slot.hasItem()) {
                ItemStack stackToFilter = slot.getItem();
                ItemStack moduleStack = menu.getModuleStack();
                ItemStackHandler ghostHandler = getFilterInventory(moduleStack, player.registryAccess());
                boolean debugClick = Config.isDebugLoggingEnabled();
                if (debugClick) {
                    PraeteritumFuturumMod.LOGGER.info(
                            "[FILTER CLICK DEBUG] quick-move side={} machine={} moduleSlot={} inventorySlot={} stack={}",
                            player.level().isClientSide ? "CLIENT" : "SERVER", menu.getBlockPos(),
                            menu.getSlotIndexInMachine(), index, stackToFilter);
                }
                boolean inserted = false;
                for (int i = 0; i < Math.min(FILTER_SLOTS, moduleSlotCount); i++) {
                    if (isFilterSlotEmpty(moduleStack, i, player.registryAccess(), ghostHandler)) {
                        setFluidFilterSample(moduleStack, i, FluidStack.EMPTY, player.registryAccess());
                        ghostHandler.setStackInSlot(i, stackToFilter.copyWithCount(1));
                        saveFilterInventory(moduleStack, ghostHandler, player.registryAccess());
                        if (i < slots.size()) {
                            slots.get(i).set(ghostHandler.getStackInSlot(i));
                        }
                        if (debugClick) {
                            PraeteritumFuturumMod.LOGGER.info(
                                    "[FILTER CLICK DEBUG] quick-move applied side={} filterSlot={} action=SET_ITEM_FILTER afterItem={} afterFluid={}",
                                    player.level().isClientSide ? "CLIENT" : "SERVER", i,
                                    getFilterInventory(moduleStack, player.registryAccess()).getStackInSlot(i),
                                    getFluidFilterSample(moduleStack, i, player.registryAccess()));
                        }
                        inserted = true;
                        break;
                    }
                }
                if (debugClick && !inserted) {
                    PraeteritumFuturumMod.LOGGER.info(
                            "[FILTER CLICK DEBUG] quick-move found no empty filter slot side={} moduleSlot={} stack={}",
                            player.level().isClientSide ? "CLIENT" : "SERVER", menu.getSlotIndexInMachine(),
                            stackToFilter);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Loads item filter samples stored on a Filter Module stack.
     *
     * @param stack Filter Module stack
     * @param registries registry access used to deserialize item data
     * @return handler containing the module's item filter slots
     */
    public static ItemStackHandler getFilterInventory(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(FILTER_SLOTS);
        CompoundTag filterTag = getCustomTag(stack, "FilterItems");
        if (!filterTag.isEmpty()) {
            handler.deserializeNBT(registries, filterTag);
        }
        return handler;
    }

    /** Saves item filter samples and updates whether the module stack must remain unstackable.
     *
     * @param stack Filter Module stack to update
     * @param handler item filter contents to serialize
     * @param registries registry access used to serialize item data
     */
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
        updateStackSize(stack, hasItems || hasFluidFilterSamples(stack, registries)
                || getFilterMode(stack) != FilterMode.WHITELIST);
    }

    /** Reads the configured filter mode, defaulting to whitelist behavior.
     *
     * @param stack Filter Module stack
     * @return the configured mode
     */
    public static FilterMode getFilterMode(ItemStack stack) {
        CompoundTag tag = getCustomTag(stack, "FilterConfig");
        return tag.contains("Mode") ? FilterMode.fromId(tag.getInt("Mode")) : FilterMode.WHITELIST;
    }

    /** Saves the filter mode on the module stack.
     *
     * @param stack Filter Module stack to update
     * @param mode whitelist or blacklist mode to save
     */
    public static void setFilterMode(ItemStack stack, FilterMode mode) {
        modifyCustomData(stack, "FilterConfig", tag -> tag.putInt("Mode", mode.ordinal()));
        updateStackSize(stack, true);
    }

    /** Returns whether an adjacent Filter Module rejects an item for any supplied route slot.
     *
     * @param blockEntity machine containing the linked modules
     * @param stack item stack being routed
     * @param linkedModuleSlots machine slots whose adjacent filters should be checked
     * @return whether any applicable adjacent Filter Module rejects the item
     */
    public static boolean isItemBlockedByFilters(MachineFrameworkBlockEntity blockEntity, ItemStack stack,
                                                 int... linkedModuleSlots) {
        return com.thextrunner.praeteritum_futurum.block.entity.ModuleItemFilterResolver
                .isItemBlocked(blockEntity, stack, linkedModuleSlots);
    }

    /** Rejects transferred items that do not pass this Filter Module's configured policy.
     *
     * @param level level containing the route
     * @param registries registry access used to load item samples
     * @param moduleStack Filter Module stack containing policy and samples
     * @param transferredStack item stack being routed
     * @return whether the item should be blocked
     */
    @Override
    public boolean blocksItem(Level level, HolderLookup.Provider registries,
                              ItemStack moduleStack, ItemStack transferredStack) {
        return !test(moduleStack, transferredStack, registries);
    }

    /** Returns whether an adjacent Filter Module rejects a fluid for any supplied route slot.
     *
     * @param blockEntity machine containing the linked modules
     * @param fluid fluid stack being routed
     * @param linkedModuleSlots machine slots whose adjacent filters should be checked
     * @return whether any applicable adjacent Filter Module rejects the fluid
     */
    public static boolean isFluidBlockedByFilters(MachineFrameworkBlockEntity blockEntity, FluidStack fluid,
                                                  int... linkedModuleSlots) {
        Level level = blockEntity.getLevel();
        if (level == null || fluid.isEmpty()) return false;
        HolderLookup.Provider registries = level.registryAccess();

        for (int linkedModuleSlot : linkedModuleSlots) {
            if (linkedModuleSlot < 0 || linkedModuleSlot >= blockEntity.getModuleHandler().getSlots()) {
                continue;
            }
            for (int adj : blockEntity.getAdjacentSlots(linkedModuleSlot)) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(adj);
                if (moduleStack.is(ModItems.FILTER_MODULE.get())
                        && !testFluid(moduleStack, fluid, registries)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Tests an item against a filter's type-only whitelist or blacklist. Empty targets match no type,
     * so they pass blacklists and fail whitelists.
     *
     * @param filterModuleStack Filter Module stack containing the policy and samples
     * @param targetStack item being tested
     * @param registries registry access used to load item samples
     * @return whether the target passes the configured filter mode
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

    /** Tests a fluid against the sampled-fluid entries in a Filter Module.
     *
     * @param filterModuleStack Filter Module stack containing the policy and samples
     * @param targetFluid fluid being tested
     * @param registries registry access used to load fluid samples
     * @return whether the target passes the configured filter mode
     */
    public static boolean testFluid(ItemStack filterModuleStack, FluidStack targetFluid,
                                    HolderLookup.Provider registries) {
        FilterMode mode = getFilterMode(filterModuleStack);
        if (targetFluid.isEmpty()) return mode == FilterMode.BLACKLIST;

        boolean foundMatch = false;
        for (int slot = 0; slot < FILTER_SLOTS; slot++) {
            FluidStack sample = getFluidFilterSample(filterModuleStack, slot, registries);
            if (!sample.isEmpty() && FluidStack.isSameFluidSameComponents(sample, targetFluid)) {
                foundMatch = true;
                break;
            }
        }
        return mode == FilterMode.WHITELIST ? foundMatch : !foundMatch;
    }

    /** Returns a copy of the fluid stored in the specified fluid-filter entry.
     *
     * @param stack Filter Module stack
     * @param slot zero-based filter slot
     * @param registries registry access used to deserialize the fluid sample
     * @return the sampled fluid, or an empty stack for an invalid or unset slot
     */
    public static FluidStack getFluidFilterSample(ItemStack stack, int slot,
                                                   HolderLookup.Provider registries) {
        if (stack.isEmpty() || slot < 0 || slot >= FILTER_SLOTS) return FluidStack.EMPTY;
        CompoundTag samples = getCustomTag(stack, FLUID_FILTERS_KEY);
        CompoundTag sampleTag = samples.getCompound(Integer.toString(slot));
        return FluidStack.parseOptional(registries, sampleTag);
    }

    /** Stores a sampled fluid identity and keeps item and fluid entries mutually exclusive per slot.
     *
     * @param stack Filter Module stack to update
     * @param slot zero-based filter slot
     * @param sample fluid sample to store, or empty to clear the fluid entry
     * @param registries registry access used to serialize the fluid sample
     */
    public static void setFluidFilterSample(ItemStack stack, int slot, FluidStack sample,
                                            HolderLookup.Provider registries) {
        if (stack.isEmpty() || slot < 0 || slot >= FILTER_SLOTS) return;
        if (!sample.isEmpty()) {
            ItemStackHandler itemFilters = getFilterInventory(stack, registries);
            if (!itemFilters.getStackInSlot(slot).isEmpty()) {
                itemFilters.setStackInSlot(slot, ItemStack.EMPTY);
                saveFilterInventory(stack, itemFilters, registries);
            }
        }
        modifyCustomData(stack, FLUID_FILTERS_KEY, samples -> {
            String key = Integer.toString(slot);
            if (sample.isEmpty()) {
                samples.remove(key);
            } else {
                samples.put(key, sample.saveOptional(registries));
            }
        });
        updateStackSize(stack, hasConfiguredFilterEntry(stack, registries)
                || getFilterMode(stack) != FilterMode.WHITELIST);
    }

    /** Reads the first supported fluid from a container without changing its contents or stack count.
     *
     * @param containerStack container stack to inspect
     * @return the first fluid sample, or an empty stack when no fluid is available
     */
    public static FluidStack sampleFluidFromContainer(ItemStack containerStack) {
        return FluidContainerAdapters.getFirstFluid(containerStack);
    }

    /** Counts the configured fluid samples on a Filter Module stack.
     *
     * @param stack Filter Module stack
     * @param registries registry access used to deserialize fluid samples
     * @return the number of non-empty fluid filter slots
     */
    public static int getFluidFilterCount(ItemStack stack, HolderLookup.Provider registries) {
        int count = 0;
        for (int slot = 0; slot < FILTER_SLOTS; slot++) {
            if (!getFluidFilterSample(stack, slot, registries).isEmpty()) count++;
        }
        return count;
    }

    /** Creates the localized tooltip for a sampled fluid identity.
     *
     * @param sample fluid whose name should be displayed
     * @return styled component naming the sampled fluid
     */
    public static Component getFluidFilterTooltip(FluidStack sample) {
        return Component.translatable("screen.praeteritum_futurum.filter.fluid_sample",
                Component.translatable(sample.getFluid().getFluidType().getDescriptionId()))
                .withStyle(ChatFormatting.AQUA);
    }

    /** Checks whether the module contains at least one configured fluid sample.
     *
     * @param stack Filter Module stack
     * @param registries registry access used to inspect fluid samples
     * @return whether any fluid filter slot is non-empty
     */
    public static boolean hasFluidFilterSamples(ItemStack stack, HolderLookup.Provider registries) {
        return getFluidFilterCount(stack, registries) > 0;
    }

    /** Checks whether any item or fluid sample is stored in the filter inventory.
     *
     * @param stack Filter Module stack to inspect
     * @param registries registry access used to read item and fluid samples
     * @return whether at least one filter entry is configured
     */
    private static boolean hasConfiguredFilterEntry(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler items = getFilterInventory(stack, registries);
        for (int slot = 0; slot < items.getSlots(); slot++) {
            if (!items.getStackInSlot(slot).isEmpty()) return true;
        }
        return hasFluidFilterSamples(stack, registries);
    }

    /** Checks that a filter position has neither an item sample nor a fluid sample.
     *
     * @param moduleStack Filter Module stack containing fluid samples
     * @param slot zero-based filter slot
     * @param registries registry access used to read the fluid sample
     * @param itemFilters deserialized item-filter inventory
     * @return whether both filter types are empty in this slot
     */
    private static boolean isFilterSlotEmpty(ItemStack moduleStack, int slot,
                                             HolderLookup.Provider registries, ItemStackHandler itemFilters) {
        return itemFilters.getStackInSlot(slot).isEmpty()
                && getFluidFilterSample(moduleStack, slot, registries).isEmpty();
    }

    /** Includes blacklist mode or stored item/fluid samples when deciding whether to show the marker.
     *
     * @param stack Filter Module stack to inspect
     * @param context item tooltip context providing optional registry access
     * @return whether filter configuration should be indicated on the item
     */
    @Override
    protected boolean hasItemTooltipConfiguration(ItemStack stack, Item.TooltipContext context) {
        boolean configured = getFilterMode(stack) != FilterMode.WHITELIST;
        if (context.registries() != null) {
            ItemStackHandler handler = getFilterInventory(stack, context.registries());
            for (int slot = 0; slot < handler.getSlots() && !configured; slot++) {
                configured = !handler.getStackInSlot(slot).isEmpty();
            }
            configured |= hasFluidFilterSamples(stack, context.registries());
        } else {
            configured |= stack.getMaxStackSize() == 1 || !getCustomTag(stack, FLUID_FILTERS_KEY).isEmpty();
        }
        return configured;
    }
}
