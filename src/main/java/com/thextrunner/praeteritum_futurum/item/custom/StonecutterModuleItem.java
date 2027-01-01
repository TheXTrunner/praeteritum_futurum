package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverActionEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Map;

/**
 * Stonecutter Module — adds stonecutter processing capability to the Machine Framework.
 * <p>
 * Extends ProcessingModuleItem to provide stonecutter-style processing: takes input items
 * and converts them to a specific target item (set via the config slot). Unlike smelting
 * modules, it requires no fuel and processes items instantly. Supports up to 3 input slots
 * and 1 output slot.
 * <p>
 * The config slot holds the target item — only recipes that produce this exact item will
 * be processed. Multiple input items are processed at once (up to 64 per tick).
 */
public class StonecutterModuleItem extends ProcessingModuleItem
        implements IModuleRedstoneControl, IModuleObserverActionEvents {
    /** Returns the module's configured input and output directions. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Adds the configured target item, or a prompt when no target is selected.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return configured directions, processing progress, and target status
     */
    @Override
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        List<Component> status = new java.util.ArrayList<>(
                super.getMachineOverviewStatus(stack, blockEntity, slotIndex));
        if (blockEntity == null || blockEntity.getLevel() == null) return status;

        ItemStack target = getConfigSlotItem(stack, blockEntity.getLevel().registryAccess());
        if (target.isEmpty()) {
            status.add(Component.translatable("tooltip.praeteritum_futurum.module_status.stonecutter_output_not_set")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            status.add(Component.translatable("tooltip.praeteritum_futurum.module_status.stonecutter_output",
                    target.getHoverName()).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return status;
    }

    /** Direction modes for Stonecutter input and result inventories. */
    public enum SlotMode implements ProcessingMode {
        /** Leaves an adjacent grid direction unused. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls a stonecutting input from the adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        /** Routes cut output to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a direction mode with its label, color, tooltip, and transfer role. */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the compact label displayed for this direction mode. */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the color used to render this direction mode. */
        @Override public int getColor() { return color; }
        /** Returns the user-facing explanation of this direction mode. */
        @Override public String getDescription() { return description; }
        /** Returns the transfer role used to select compatible adjacent inventories. */
        @Override public Role getRole() { return role; }
    }

    /** NBT key for storing the module's slot mode configuration. */
    private static final String NBT_KEY = "StonecutterModes";

    /**
     * Constructs the Stonecutter Module with the given properties.
     *
     * @param properties The item properties
     */
    public StonecutterModuleItem(Properties properties) {
        super(properties);
    }

    /** Draws the stonecutter face overlay and the inherited config-slot marker.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/stonecutter_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }


    /** Returns the stable CustomData key that stores this module's direction modes. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Exposes a config slot for the desired stonecutting result. */
    @Override
    public boolean hasConfigSlot() {
        return true;
    }

    /** Uses the center slot as a ghost item representing the desired result.
     *
     * @return always {@code true}
     */
    @Override
    public boolean usesCenterSlot() {
        return true; // ghost target item slot
    }

    /** Allows up to three adjacent input inventories.
     *
     * @return maximum input links
     */
    @Override
    public int getMaxInputs() {
        return 3;
    }

    /** Allows one adjacent output inventory.
     *
     * @return maximum output links
     */
    @Override
    public int getMaxOutputs() {
        return 1;
    }

    /** Reads the desired stonecutter result from this stack's configuration data.
     *
     * @param stack installed module stack
     * @param registries registry access used to decode the saved item
     * @return configured target item, or empty when no target is set or its data is invalid
     */
    @Override
    public ItemStack getConfigSlotItem(ItemStack stack, HolderLookup.Provider registries) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains("TargetItem")) {
                return ItemStack.parseOptional(registries, tag.getCompound("TargetItem"));
            }
        }
        return ItemStack.EMPTY;
    }

    /** Saves or clears the desired stonecutter result in this stack's configuration data.
     *
     * @param stack installed module stack to update
     * @param target desired result, or empty to clear the target
     * @param registries registry access used to encode the item
     */
    @Override
    public void setConfigSlotItem(ItemStack stack, ItemStack target, HolderLookup.Provider registries) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();

        if (target.isEmpty()) {
            tag.remove("TargetItem");
        } else {
            CompoundTag itemTag = (CompoundTag) target.save(registries);
            tag.put("TargetItem", itemTag);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Lists the disabled, input, and output direction modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    /** Processes matching stonecutting inputs into the configured result, up to 64 items per tick.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with its target and direction configuration
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        ItemStack targetItem = getConfigSlotItem(stack, level.registryAccess());
        if (targetItem.isEmpty()) return;

        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, modes);

        List<Integer> inputSlots = resolved.inputs();
        List<Integer> outputSlots = resolved.outputs();

        if (inputSlots.isEmpty() || outputSlots.isEmpty()) return;

        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();

        for (int inSlot : inputSlots) {
            ItemStack inputStack = itemHandler.getStackInSlot(inSlot);
            if (inputStack.isEmpty()) continue;

            SingleRecipeInput recipeInput = new SingleRecipeInput(inputStack);
            List<RecipeHolder<StonecutterRecipe>> recipes = level.getRecipeManager().getAllRecipesFor(RecipeType.STONECUTTING);

            for (RecipeHolder<StonecutterRecipe> holder : recipes) {
                StonecutterRecipe recipe = holder.value();
                if (recipe.matches(recipeInput, level)) {
                    ItemStack baseResult = recipe.assemble(recipeInput, level.registryAccess());

                    if (ItemStack.isSameItemSameComponents(baseResult, targetItem)) {
                        for (int outSlot : outputSlots) {
                            if (outSlot == inSlot) continue;
                            ItemStack currentOut = itemHandler.getStackInSlot(outSlot);

                            int maxStackSize = baseResult.getMaxStackSize();
                            int currentCount = currentOut.isEmpty() ? 0 : currentOut.getCount();

                            if (!currentOut.isEmpty() && !ItemStack.isSameItemSameComponents(currentOut, baseResult)) {
                                continue;
                            }

                            int spaceAvailable = maxStackSize - currentCount;
                            if (spaceAvailable <= 0) continue;

                            int resultPerInput = baseResult.getCount();
                            int maxInputsForSpace = spaceAvailable / resultPerInput;
                            if (maxInputsForSpace <= 0) continue;

                            int itemsToProcess = Math.min(inputStack.getCount(), maxInputsForSpace);
                            itemsToProcess = Math.min(itemsToProcess, 64);
                            if (itemsToProcess <= 0) continue;

                            itemHandler.extractItem(inSlot, itemsToProcess, false);

                            ItemStack finalResult = baseResult.copy();
                            finalResult.setCount(itemsToProcess * resultPerInput);

                            if (currentOut.isEmpty()) {
                                itemHandler.setStackInSlot(outSlot, finalResult);
                            } else {
                                currentOut.grow(finalResult.getCount());
                            }
                            ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
                            ModuleSoundHelper.play(level, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT);
                            return;
                        }
                    }
                }
            }
        }
    }
}