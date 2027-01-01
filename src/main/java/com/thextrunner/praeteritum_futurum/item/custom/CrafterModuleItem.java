package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.screen.CrafterModulePanel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import java.util.*;

/** Processing module that collects configured ingredients and crafts matching recipes into a result buffer. */
public class CrafterModuleItem extends ProcessingModuleItem
        implements IModulePanelProvider, IModuleRedstoneControl, IModuleObserverOutput {
    /** Returns the module's configured directional-link summary for the machine overview.
     *
     * @param stack installed Crafter Module stack
     * @return configured direction lines, or an empty list when no direction is configured
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Includes configured recipe cells when determining the overview's configured marker.
     *
     * @param stack installed Crafter Module stack
     * @param blockEntity machine containing the module, when available
     * @param slotIndex module-grid slot containing this module
     * @return whether a link, face, config item, or recipe filter is configured
     */
    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        if (super.isMachineOverviewConfigured(stack, blockEntity, slotIndex)) return true;
        if (blockEntity == null || blockEntity.getLevel() == null) return false;
        ItemStackHandler recipeFilters = getRecipeFilters(stack, blockEntity.getLevel().registryAccess());
        for (int cell = 0; cell < recipeFilters.getSlots(); cell++) {
            if (!recipeFilters.getStackInSlot(cell).isEmpty()) return true;
        }
        return false;
    }

    /** Adds the current recipe output or a missing-output status to the inherited overview lines.
     *
     * @param stack installed Crafter Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return inherited status lines plus recipe-output status when filters are configured
     */
    @Override
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        List<Component> status = new ArrayList<>(super.getMachineOverviewStatus(stack, blockEntity, slotIndex));
        if (blockEntity == null || blockEntity.getLevel() == null) return status;

        ItemStackHandler recipeFilters = getRecipeFilters(stack, blockEntity.getLevel().registryAccess());
        boolean hasRecipeCells = false;
        for (int cell = 0; cell < recipeFilters.getSlots(); cell++) {
            hasRecipeCells |= !recipeFilters.getStackInSlot(cell).isEmpty();
        }
        if (!hasRecipeCells) return status;

        ItemStack output = getRecipePreview(stack, blockEntity.getLevel());
        if (output.isEmpty()) {
            status.add(Component.translatable("tooltip.praeteritum_futurum.module_status.crafter_output_missing")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            status.add(Component.translatable("tooltip.praeteritum_futurum.module_status.crafter_output",
                    output.getHoverName(), output.getCount()).withStyle(ChatFormatting.GRAY));
        }
        return status;
    }

    /** Number of recipe cells in the module's 3×3 crafting grid. */
    public static final int GRID_SIZE = 9;
    /** Index of the result buffer after the nine ingredient cells. */
    public static final int RESULT_SLOT = GRID_SIZE;
    /** Total number of ingredient and result slots stored on the module. */
    public static final int INVENTORY_SIZE = GRID_SIZE + 1;

    private static final String MODE_KEY = "CrafterModes";
    private static final String RECIPE_KEY = "CrafterRecipe";
    private static final String INVENTORY_KEY = "CrafterInventory";
    private static final int REDSTONE_SIGNAL_STATE_CHANNEL = 5;

    /** Assigns an input, output, or disabled role to an adjacent module link. */
    public enum SlotMode implements ProcessingMode {
        /** Ignore the adjacent module. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pull matching ingredients from the adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull matching recipe items from this inventory", Role.INPUT),
        /** Send completed recipe results to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send crafted items to this inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Defines one module-link role and its compact panel presentation.
         *
         * @param labelChar one-character mode label
         * @param color packed color used by the panel
         * @param description user-facing mode description
         * @param role processing role assigned to the link
         */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the mode's compact panel label.
         * @return one-character label
         */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the mode's panel color.
         * @return packed color value
         */
        @Override public int getColor() { return color; }
        /** Returns the mode's user-facing description.
         * @return mode description
         */
        @Override public String getDescription() { return description; }
        /** Returns the processing role assigned to this mode.
         * @return input, output, or disabled role
         */
        @Override public Role getRole() { return role; }
    }

    /** Creates the Crafter Module item.
     *
     * @param properties item properties supplied by registration
     */
    public CrafterModuleItem(Properties properties) {
        super(properties);
    }

    /** Signals whether the Crafter's result buffer is occupied for boundary Observer checks.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Crafter
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Crafter Module stack
     * @return zero for an empty result buffer, otherwise one
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        if (level == null || moduleStack.isEmpty()) return 0L;
        ItemStackHandler moduleInventory = loadInventory(moduleStack, level.registryAccess());
        return moduleInventory.getStackInSlot(RESULT_SLOT).isEmpty() ? 0L : 1L;
    }

    /** Returns the shared panel definition used to display recipe and contents views.
     *
     * @return Crafter panel descriptor
     */
    @Override
    public ModulePanel getModulePanel() {
        return CrafterModulePanel.INSTANCE;
    }

    /** Returns the saved key used for the module's directional processing modes.
     *
     * @return Crafter mode data key
     */
    @Override
    public String getModuleConfigKey() {
        return MODE_KEY;
    }

    /** Declares the Crafter's module-specific configuration slot.
     *
     * @return always {@code true}
     */
    @Override
    public boolean hasConfigSlot() {
        return true;
    }

    /** Declares that the Crafter uses its center slot as a configuration control.
     *
     * @return always {@code true}
     */
    @Override
    public boolean usesCenterSlot() {
        return true;
    }

    /** Leaves center-slot interaction to the Crafter's custom panel instead of the default handler.
     *
     * @return always {@code false}
     */
    @Override
    public boolean useDefaultConfigSlotClick() {
        return false;
    }

    /** Draws the Crafter background overlay before the shared module indicators.
     *
     * @param graphics machine configuration graphics
     * @param slot module-grid slot view
     * @param stack installed Crafter Module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/crafter_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Adds the crafting-grid marker after rendering the shared configuration controls.
     *
     * @param graphics machine configuration graphics
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Crafter Module stack
     * @param blockEntity machine containing the module
     * @param font GUI font
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        super.renderCustomOverlay(graphics, slotX, slotY, stack, blockEntity, font);
        graphics.drawCenteredString(font, "#", slotX + 8, slotY + 4, 0xFFFFFFFF);
    }

    /** Returns a configuration hint when the pointer is over the Crafter's center slot.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Crafter Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return configuration hint lines or the shared overlay tooltip
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.crafter.configure")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.crafter.configure_hint")
                            .withStyle(ChatFormatting.GRAY)
            );
        }
        return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
    }

    /** Returns the link modes accepted by the Crafter.
     *
     * @return disabled, input, and output modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    /** Returns the redstone policies supported by the Crafter.
     *
     * @return ignore, high, low, and rising-pulse policies
     */
    @Override
    public RedstoneControlMode[] getRedstoneControlModes() {
        return new RedstoneControlMode[]{RedstoneControlMode.IGNORE, RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW, RedstoneControlMode.PULSE};
    }

    /** Applies the Crafter's redstone policy, detecting rising edges for pulse mode.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the current signal permits a processing tick
     */
    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return super.isRedstoneControlSatisfied(stack, blockEntity, slotIndex);
        }

        boolean powered = getRedstoneControlSignal(stack, blockEntity, slotIndex) > 0;
        boolean wasPowered = blockEntity.getModuleData(slotIndex, REDSTONE_SIGNAL_STATE_CHANNEL) > 0;
        blockEntity.setModuleData(slotIndex, REDSTONE_SIGNAL_STATE_CHANNEL, powered ? 1 : 0);

        if (getRedstoneControlMode(stack) == RedstoneControlMode.PULSE) {
            return powered && !wasPowered;
        }
        return super.isRedstoneControlSatisfied(stack, blockEntity, slotIndex);
    }

    /** Loads the configured ingredient type for each recipe cell from the module stack.
     *
     * @param moduleStack Crafter Module stack
     * @param registries registry access used to deserialize item data
     * @return a handler containing one filter slot for each crafting cell
     */
    public static ItemStackHandler getRecipeFilters(ItemStack moduleStack, HolderLookup.Provider registries) {
        ItemStackHandler filters = new ItemStackHandler(GRID_SIZE);
        CompoundTag stored = getCustomTag(moduleStack, RECIPE_KEY);
        if (!stored.isEmpty()) {
            filters.deserializeNBT(registries, stored);
        }
        return filters;
    }

    /** Saves an ingredient filter for a recipe cell, storing at most one sample item.
     *
     * @param moduleStack Crafter Module stack to update
     * @param cell zero-based crafting-grid cell
     * @param filter item type and components accepted in that cell, or empty to clear it
     * @param registries registry access used to serialize item data
     */
    public static void setRecipeFilter(ItemStack moduleStack, int cell, ItemStack filter,
                                       HolderLookup.Provider registries) {
        if (cell < 0 || cell >= GRID_SIZE) return;
        ItemStackHandler filters = getRecipeFilters(moduleStack, registries);
        filters.setStackInSlot(cell, filter.isEmpty() ? ItemStack.EMPTY : filter.copyWithCount(1));
        CompoundTag serialized = filters.serializeNBT(registries);
        modifyCustomData(moduleStack, RECIPE_KEY, tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, Objects.requireNonNull(serialized.get(key)).copy());
            }
        });
        updateStackSize(moduleStack, true);
    }

    /** Loads the Crafter's ingredient grid and result buffer from its module stack.
     *
     * @param moduleStack Crafter Module stack
     * @param registries registry access used to deserialize item data
     * @return the restored module inventory
     */
    public static ItemStackHandler loadInventory(ItemStack moduleStack, HolderLookup.Provider registries) {
        ItemStackHandler inventory = new ItemStackHandler(INVENTORY_SIZE);
        CompoundTag stored = getCustomTag(moduleStack, INVENTORY_KEY);
        if (!stored.isEmpty()) {
            inventory.deserializeNBT(registries, stored);
        }
        return inventory;
    }

    /** Persists the ingredient grid and result buffer on the module stack.
     *
     * @param moduleStack Crafter Module stack to update
     * @param inventory inventory contents to serialize
     * @param registries registry access used to serialize item data
     */
    public static void saveInventory(ItemStack moduleStack, ItemStackHandler inventory,
                                     HolderLookup.Provider registries) {
        CompoundTag serialized = inventory.serializeNBT(registries);
        modifyCustomData(moduleStack, INVENTORY_KEY, tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, Objects.requireNonNull(serialized.get(key)).copy());
            }
        });
        updateStackSize(moduleStack, true);
    }

    /** Reports fullness of the persisted Crafter inventory to adjacent comparator consumers.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Crafter
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Crafter Module stack
     * @return inventory fullness signal, or zero when no level is available
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return level == null ? 0
                : IModuleAnalogOutput.getItemHandlerSignal(loadInventory(moduleStack, level.registryAccess()));
    }

    /** Gets the machine-cached handler for this module's persisted inventory.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module slot in the machine grid
     * @param moduleStack Crafter Module stack
     * @param registries registry access for loading and saving its contents
     * @return the live module inventory handler
     */
    public ItemStackHandler getOrCreateInventoryHandler(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                         ItemStack moduleStack, HolderLookup.Provider registries) {
        return blockEntity.getOrCreateModuleInventoryHandler(slotIndex, moduleStack, INVENTORY_SIZE, registries,
                stack -> loadInventory(stack, registries),
                (stack, handler) -> saveInventory(stack, handler, registries));
    }

    /** Gets the panel-menu-cached handler for this module's persisted inventory.
     *
     * @param context active menu context that owns the module
     * @param slotIndex module slot in the machine grid
     * @param moduleStack Crafter Module stack
     * @return the live module inventory handler
     */
    public ItemStackHandler getOrCreateInventoryHandler(ModulePanel.MenuContext context, int slotIndex,
                                                         ItemStack moduleStack) {
        return context.getOrCreateModuleInventoryHandler(slotIndex, moduleStack, INVENTORY_SIZE,
                stack -> loadInventory(stack, context.registries()),
                (stack, handler) -> saveInventory(stack, handler, context.registries()));
    }

    /** Checks whether an ingredient matches the configured sample for one crafting cell.
     *
     * @param moduleStack Crafter Module stack containing the recipe filters
     * @param cell zero-based crafting-grid cell
     * @param ingredient candidate ingredient stack
     * @param registries registry access used to load the filters
     * @return whether the cell has a matching filter and the candidate is non-empty
     */
    public static boolean acceptsIngredient(ItemStack moduleStack, int cell, ItemStack ingredient,
                                            HolderLookup.Provider registries) {
        if (cell < 0 || cell >= GRID_SIZE || ingredient.isEmpty()) return false;
        ItemStack filter = getRecipeFilters(moduleStack, registries).getStackInSlot(cell);
        return !filter.isEmpty() && ItemStack.isSameItemSameComponents(filter, ingredient);
    }

    /** Resolves the recipe output represented by the configured 3×3 ingredient filters.
     *
     * @param moduleStack Crafter Module stack containing the recipe filters
     * @param level level whose recipe manager and registries are used
     * @return assembled recipe output, or an empty stack if no recipe matches
     */
    public static ItemStack getRecipePreview(ItemStack moduleStack, Level level) {
        ItemStackHandler filters = getRecipeFilters(moduleStack, level.registryAccess());
        List<ItemStack> gridItems = new ArrayList<>(GRID_SIZE);
        boolean hasConfiguredCell = false;
        for (int cell = 0; cell < GRID_SIZE; cell++) {
            ItemStack filter = filters.getStackInSlot(cell);
            hasConfiguredCell |= !filter.isEmpty();
            gridItems.add(filter.copy());
        }
        if (!hasConfiguredCell) return ItemStack.EMPTY;

        CraftingInput input = CraftingInput.of(3, 3, gridItems);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    /** Pulls matching ingredients from linked input slots into the Crafter grid on the server.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Crafter
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Crafter Module stack
     */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack moduleStack) {
        if (level.isClientSide()) return;

        ItemStackHandler moduleInventory = getOrCreateInventoryHandler(
                blockEntity, slotIndex, moduleStack, level.registryAccess());
        ModuleInventoryLinks.ResolvedIoSlots ioSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(moduleStack));
        ItemStackHandler recipeFilters = getRecipeFilters(moduleStack, level.registryAccess());
        collectIngredients(moduleInventory, blockEntity.getInventoryHandler(), ioSlots.inputs(), recipeFilters);
    }

    /** Moves buffered results to linked outputs, crafts at most one recipe, then retries output routing.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Crafter
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Crafter Module stack
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack moduleStack) {
        ItemStackHandler moduleInventory = getOrCreateInventoryHandler(
                blockEntity, slotIndex, moduleStack, level.registryAccess());
        ItemStackHandler machineInventory = blockEntity.getInventoryHandler();
        ModuleInventoryLinks.ResolvedIoSlots ioSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(moduleStack));

        pushResultToOutputs(moduleInventory, machineInventory, ioSlots.outputs());
        ItemStackHandler recipeFilters = getRecipeFilters(moduleStack, level.registryAccess());
        if (craftOne(level, moduleInventory, machineInventory, ioSlots.outputs(), recipeFilters)) {
            ModuleSoundHelper.play(level, pos, SoundEvents.CRAFTER_CRAFT);
        }
        pushResultToOutputs(moduleInventory, machineInventory, ioSlots.outputs());
    }

    /** Distributes matching input stacks across eligible recipe cells, filling the least-full first.
     *
     * @param moduleInventory Crafter inventory whose ingredient grid is updated
     * @param machineInventory machine inventory providing input stacks
     * @param inputSlots linked machine slots configured as inputs
     * @param recipeFilters configured ingredient samples for each grid cell
     */
    private static void collectIngredients(ItemStackHandler moduleInventory, ItemStackHandler machineInventory,
                                           List<Integer> inputSlots, ItemStackHandler recipeFilters) {
        for (int inputSlot : inputSlots) {
            ItemStack source = machineInventory.getStackInSlot(inputSlot);
            if (source.isEmpty()) continue;

            int[] plannedCounts = new int[GRID_SIZE];
            int[] limits = new int[GRID_SIZE];
            boolean[] eligible = new boolean[GRID_SIZE];
            for (int cell = 0; cell < GRID_SIZE; cell++) {
                ItemStack filter = recipeFilters.getStackInSlot(cell);
                ItemStack current = moduleInventory.getStackInSlot(cell);
                if (filter.isEmpty() || !ItemStack.isSameItemSameComponents(filter, source)
                        || (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, source))
                        || !moduleInventory.isItemValid(cell, source)) {
                    continue;
                }
                plannedCounts[cell] = current.getCount();
                limits[cell] = Math.min(source.getMaxStackSize(), moduleInventory.getSlotLimit(cell));
                eligible[cell] = plannedCounts[cell] < limits[cell];
            }

            int moved = 0;
            while (moved < source.getCount()) {
                int targetCell = -1;
                int lowestCount = Integer.MAX_VALUE;
                for (int cell = 0; cell < GRID_SIZE; cell++) {
                    if (eligible[cell] && plannedCounts[cell] < limits[cell]
                            && plannedCounts[cell] < lowestCount) {
                        targetCell = cell;
                        lowestCount = plannedCounts[cell];
                    }
                }
                if (targetCell < 0) break;
                plannedCounts[targetCell]++;
                moved++;
            }

            if (moved == 0) continue;
            for (int cell = 0; cell < GRID_SIZE; cell++) {
                int added = plannedCounts[cell] - moduleInventory.getStackInSlot(cell).getCount();
                if (added <= 0) continue;

                ItemStack current = moduleInventory.getStackInSlot(cell);
                if (current.isEmpty()) {
                    moduleInventory.setStackInSlot(cell, source.copyWithCount(added));
                } else {
                    current = current.copy();
                    current.grow(added);
                    moduleInventory.setStackInSlot(cell, current);
                }
            }
            machineInventory.extractItem(inputSlot, moved, false);
        }
    }

    /** Commits one matching recipe only when its result and every recipe remainder can be stored.
     *
     * @param level level providing the crafting recipe manager and registries
     * @param moduleInventory Crafter grid and result buffer
     * @param machineInventory machine inventory used for unplaced recipe remainders
     * @param outputSlots linked machine slots configured as outputs
     * @param recipeFilters configured ingredient samples for each grid cell
     * @return whether one recipe was committed
     */
    private static boolean craftOne(Level level, ItemStackHandler moduleInventory, ItemStackHandler machineInventory,
                                    List<Integer> outputSlots, ItemStackHandler recipeFilters) {
        List<ItemStack> gridItems = new ArrayList<>(GRID_SIZE);
        boolean hasConfiguredCell = false;
        for (int cell = 0; cell < GRID_SIZE; cell++) {
            ItemStack filter = recipeFilters.getStackInSlot(cell);
            ItemStack ingredient = moduleInventory.getStackInSlot(cell);
            if (filter.isEmpty()) {
                if (!ingredient.isEmpty()) return false;
            } else {
                hasConfiguredCell = true;
                if (ingredient.isEmpty() || !ItemStack.isSameItemSameComponents(filter, ingredient)) return false;
            }
            gridItems.add(ingredient.copy());
        }
        if (!hasConfiguredCell) return false;

        CraftingInput input = CraftingInput.of(3, 3, gridItems);
        Optional<RecipeHolder<CraftingRecipe>> matchingRecipe = level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level);
        if (matchingRecipe.isEmpty()) return false;

        CraftingRecipe recipe = matchingRecipe.get().value();
        ItemStack result = recipe.assemble(input, level.registryAccess());
        if (result.isEmpty() || !canStoreResult(moduleInventory.getStackInSlot(RESULT_SLOT), result,
                moduleInventory.getSlotLimit(RESULT_SLOT))) {
            return false;
        }

        ItemStack[] nextGrid = new ItemStack[GRID_SIZE];
        for (int cell = 0; cell < GRID_SIZE; cell++) {
            nextGrid[cell] = moduleInventory.getStackInSlot(cell).copy();
            if (!nextGrid[cell].isEmpty()) {
                nextGrid[cell].shrink(1);
                if (nextGrid[cell].isEmpty()) nextGrid[cell] = ItemStack.EMPTY;
            }
        }

        OutputInsertionPlan remainderPlan = new OutputInsertionPlan(machineInventory, outputSlots);
        List<ItemStack> remainders = recipe.getRemainingItems(input);
        for (int cell = 0; cell < Math.min(GRID_SIZE, remainders.size()); cell++) {
            ItemStack remainder = remainders.get(cell);
            if (remainder.isEmpty()) continue;

            ItemStack leftOver = insertIntoGrid(nextGrid, cell, remainder, moduleInventory.getSlotLimit(cell));
            if (!leftOver.isEmpty() && !remainderPlan.insert(leftOver)) return false;
        }

        for (int cell = 0; cell < GRID_SIZE; cell++) {
            moduleInventory.setStackInSlot(cell, nextGrid[cell]);
        }
        remainderPlan.commit();
        moduleInventory.insertItem(RESULT_SLOT, result, false);
        return true;
    }

    /** Checks whether a result can merge with or fit in the result buffer.
     *
     * @param current current result-buffer contents
     * @param result proposed recipe result
     * @param slotLimit result-buffer slot limit
     * @return whether the full result can be stored without exceeding stack limits
     */
    private static boolean canStoreResult(ItemStack current, ItemStack result, int slotLimit) {
        if (current.isEmpty()) {
            return result.getCount() <= Math.min(result.getMaxStackSize(), slotLimit);
        }
        if (!ItemStack.isSameItemSameComponents(current, result)) return false;
        int maxCount = Math.min(current.getMaxStackSize(), slotLimit);
        return current.getCount() + result.getCount() <= maxCount;
    }

    /** Inserts as much of a remainder as possible into one planned ingredient cell.
     *
     * @param plannedGrid grid state being prepared for a recipe commit
     * @param cell destination ingredient cell
     * @param incoming remainder stack to place
     * @param slotLimit destination slot limit
     * @return uninserted remainder, or empty when the full stack fit
     */
    private static ItemStack insertIntoGrid(ItemStack[] plannedGrid, int cell, ItemStack incoming, int slotLimit) {
        ItemStack current = plannedGrid[cell];
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, incoming)) {
            return incoming.copy();
        }

        int currentCount = current.isEmpty() ? 0 : current.getCount();
        int maxCount = Math.min(incoming.getMaxStackSize(), slotLimit);
        int inserted = Math.min(incoming.getCount(), maxCount - currentCount);
        if (inserted <= 0) return incoming.copy();

        if (current.isEmpty()) {
            plannedGrid[cell] = incoming.copyWithCount(inserted);
        } else {
            plannedGrid[cell].grow(inserted);
        }

        ItemStack remainder = incoming.copy();
        remainder.shrink(inserted);
        return remainder;
    }

    /** Moves buffered results into linked output slots and removes only the amount accepted.
     *
     * @param moduleInventory Crafter inventory containing the result buffer
     * @param machineInventory machine inventory receiving output
     * @param outputSlots linked machine slots configured as outputs
     */
    private static void pushResultToOutputs(ItemStackHandler moduleInventory, ItemStackHandler machineInventory,
                                            List<Integer> outputSlots) {
        for (int outputSlot : outputSlots) {
            ItemStack result = moduleInventory.getStackInSlot(RESULT_SLOT);
            if (result.isEmpty()) return;

            ItemStack remainder = machineInventory.insertItem(outputSlot, result.copy(), false);
            int moved = result.getCount() - remainder.getCount();
            if (moved > 0) {
                moduleInventory.extractItem(RESULT_SLOT, moved, false);
            }
        }
    }

    private static final class OutputInsertionPlan {
        private final ItemStackHandler machineInventory;
        private final List<Integer> outputSlots;
        private final Map<Integer, ItemStack> plannedContents = new LinkedHashMap<>();

        /** Creates a staged output insertion view without changing the machine inventory.
         *
         * @param machineInventory machine inventory to receive remainder items
         * @param outputSlots candidate destination slots in routing order
         */
        private OutputInsertionPlan(ItemStackHandler machineInventory, List<Integer> outputSlots) {
            this.machineInventory = machineInventory;
            this.outputSlots = outputSlots;
        }

        /** Stages insertion across valid output slots without committing any staged changes.
         *
         * @param stack remainder stack to stage
         * @return whether the complete stack fits in the staged output slots
         */
        private boolean insert(ItemStack stack) {
            ItemStack remainder = stack.copy();
            for (int slot : outputSlots) {
                ItemStack current = plannedContents.getOrDefault(slot, machineInventory.getStackInSlot(slot)).copy();
                if (!machineInventory.isItemValid(slot, remainder)) continue;
                if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, remainder)) continue;

                int currentCount = current.isEmpty() ? 0 : current.getCount();
                int maxCount = Math.min(remainder.getMaxStackSize(), machineInventory.getSlotLimit(slot));
                int inserted = Math.min(remainder.getCount(), maxCount - currentCount);
                if (inserted <= 0) continue;

                if (current.isEmpty()) {
                    current = remainder.copyWithCount(inserted);
                } else {
                    current.grow(inserted);
                }
                plannedContents.put(slot, current);
                remainder.shrink(inserted);
                if (remainder.isEmpty()) return true;
            }
            return false;
        }

        /** Applies all staged slot contents after the recipe transaction is ready to commit. */
        private void commit() {
            plannedContents.forEach(machineInventory::setStackInSlot);
        }
    }
}