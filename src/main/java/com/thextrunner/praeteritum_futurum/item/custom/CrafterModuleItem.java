package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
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

public class CrafterModuleItem extends ProcessingModuleItem
        implements IModulePanelProvider, IModuleRedstoneControl {
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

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

    public static final int GRID_SIZE = 9;
    public static final int RESULT_SLOT = GRID_SIZE;
    public static final int INVENTORY_SIZE = GRID_SIZE + 1;

    private static final String MODE_KEY = "CrafterModes";
    private static final String RECIPE_KEY = "CrafterRecipe";
    private static final String INVENTORY_KEY = "CrafterInventory";
    private static final int REDSTONE_SIGNAL_STATE_CHANNEL = 5;

    public enum SlotMode implements ProcessingMode {
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        INPUT("I", 0xFF3366CC, "Pull matching recipe items from this inventory", Role.INPUT),
        OUTPUT("O", 0xFFCC3333, "Send crafted items to this inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        @Override public String getLabelChar() { return labelChar; }
        @Override public int getColor() { return color; }
        @Override public String getDescription() { return description; }
        @Override public Role getRole() { return role; }
    }

    public CrafterModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public ModulePanel getModulePanel() {
        return CrafterModulePanel.INSTANCE;
    }

    @Override
    public String getModuleConfigKey() {
        return MODE_KEY;
    }

    @Override
    public boolean hasConfigSlot() {
        return true;
    }

    @Override
    public boolean usesCenterSlot() {
        return true;
    }

    @Override
    public boolean useDefaultConfigSlotClick() {
        return false;
    }

    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/crafter_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        super.renderCustomOverlay(graphics, slotX, slotY, stack, blockEntity, font);
        graphics.drawCenteredString(font, "#", slotX + 8, slotY + 4, 0xFFFFFFFF);
    }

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

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    @Override
    public RedstoneControlMode[] getRedstoneControlModes() {
        return new RedstoneControlMode[]{RedstoneControlMode.IGNORE, RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW, RedstoneControlMode.PULSE};
    }

    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= MachineFrameworkBlockEntity.GRID_SIZE) {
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

    public static ItemStackHandler getRecipeFilters(ItemStack moduleStack, HolderLookup.Provider registries) {
        ItemStackHandler filters = new ItemStackHandler(GRID_SIZE);
        CompoundTag stored = getCustomTag(moduleStack, RECIPE_KEY);
        if (!stored.isEmpty()) {
            filters.deserializeNBT(registries, stored);
        }
        return filters;
    }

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

    public static ItemStackHandler loadInventory(ItemStack moduleStack, HolderLookup.Provider registries) {
        ItemStackHandler inventory = new ItemStackHandler(INVENTORY_SIZE);
        CompoundTag stored = getCustomTag(moduleStack, INVENTORY_KEY);
        if (!stored.isEmpty()) {
            inventory.deserializeNBT(registries, stored);
        }
        return inventory;
    }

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

    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return level == null ? 0
                : IModuleAnalogOutput.getItemHandlerSignal(loadInventory(moduleStack, level.registryAccess()));
    }

    public ItemStackHandler getOrCreateInventoryHandler(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                         ItemStack moduleStack, HolderLookup.Provider registries) {
        return blockEntity.getOrCreateModuleInventoryHandler(slotIndex, moduleStack, INVENTORY_SIZE, registries,
                stack -> loadInventory(stack, registries),
                (stack, handler) -> saveInventory(stack, handler, registries));
    }

    public ItemStackHandler getOrCreateInventoryHandler(ModulePanel.MenuContext context, int slotIndex,
                                                         ItemStack moduleStack) {
        return context.getOrCreateModuleInventoryHandler(slotIndex, moduleStack, INVENTORY_SIZE,
                stack -> loadInventory(stack, context.registries()),
                (stack, handler) -> saveInventory(stack, handler, context.registries()));
    }

    public static boolean acceptsIngredient(ItemStack moduleStack, int cell, ItemStack ingredient,
                                            HolderLookup.Provider registries) {
        if (cell < 0 || cell >= GRID_SIZE || ingredient.isEmpty()) return false;
        ItemStack filter = getRecipeFilters(moduleStack, registries).getStackInSlot(cell);
        return !filter.isEmpty() && ItemStack.isSameItemSameComponents(filter, ingredient);
    }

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

    private static boolean canStoreResult(ItemStack current, ItemStack result, int slotLimit) {
        if (current.isEmpty()) {
            return result.getCount() <= Math.min(result.getMaxStackSize(), slotLimit);
        }
        if (!ItemStack.isSameItemSameComponents(current, result)) return false;
        int maxCount = Math.min(current.getMaxStackSize(), slotLimit);
        return current.getCount() + result.getCount() <= maxCount;
    }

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

        private OutputInsertionPlan(ItemStackHandler machineInventory, List<Integer> outputSlots) {
            this.machineInventory = machineInventory;
            this.outputSlots = outputSlots;
        }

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

        private void commit() {
            plannedContents.forEach(machineInventory::setStackInSlot);
        }
    }
}