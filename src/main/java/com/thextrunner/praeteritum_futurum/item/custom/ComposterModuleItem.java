package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

import java.util.List;
import java.util.Map;

/**
 * Composter Module adds composter processing capability to the Machine Framework.
 * <p>
 * Extends ProcessingModuleItem to provide composter-style processing: takes compostable
 * items and converts them to bone meal after reaching 7 compost levels and waiting 20 ticks
 * for the compost to mature. Each compostable item has a chance to increase the compost level
 * based on its Compostables data map entry.
 * Supports up to 3 input slots and 1 output slot.
 * <p>
 * Unlike other processing modules, it requires no fuel and uses a level-based progress
 * system (0-7) instead of a tick-based progress bar.
 */
public class ComposterModuleItem extends ProcessingModuleItem
        implements IModuleRedstoneControl, IModuleObserverOutput {
    /** Returns the configured input and output directions for the machine overview. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Assigns an input, output, or disabled role to an adjacent module link. */
    public enum SlotMode implements ProcessingMode {
        /** Ignore the adjacent module. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pull compostable items from the adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        /** Send produced bone meal to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a link mode with its display label, color, description, and transfer role. */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the compact label displayed for this link mode. */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the color used to render this link mode. */
        @Override public int getColor() { return color; }
        /** Returns the user-facing explanation of this link mode. */
        @Override public String getDescription() { return description; }
        /** Returns the role used to resolve compatible adjacent inventories. */
        @Override public Role getRole() { return role; }
    }

    /** NBT key for storing the module's slot mode configuration. */
    private static final String NBT_KEY = "ComposterModes";

    /** Maximum compost level before the maturation delay begins. */
    private static final int MAX_COMPOST_LEVEL = 7;
    /** Vanilla composter maturation delay in ticks. */
    private static final int MATURATION_TICKS = 20;
    private static final int COMPOST_LEVEL_CHANNEL = 0;
    private static final int MATURATION_TICKS_CHANNEL = 1;

    /**
     * Constructs the Composter Module with the given properties.
     *
     * @param properties The item properties
     */
    public ComposterModuleItem(Properties properties) {
        super(properties);
    }

    /** Uses the comparator fullness state as this module's Observer output signature. */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getComparatorOutputSignal(level, pos, blockEntity, slotIndex, moduleStack);
    }

    /** Draws the Composter face texture in the module's grid slot.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/composter_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
    }

    /** Renders the stored compost level as seven vertical progress pips.
     *
     * @param graphics GUI graphics context
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    @Override
    public void renderModuleStatusOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                          MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        int compostLevel = Math.max(0, Math.min(MAX_COMPOST_LEVEL,
                blockEntity.getModuleData(slotIndex, COMPOST_LEVEL_CHANNEL)));
        for (int pip = 0; pip < MAX_COMPOST_LEVEL; pip++) {
            int color = pip < compostLevel ? 0xFF71D77A : 0xFF383838;
            int pipY = slotY + 13 - pip * 2;
            graphics.fill(slotX + 7, pipY, slotX + 9, pipY + 1, color);
        }
    }

    /** Returns the CustomData key that stores this module's direction modes. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Allows up to three adjacent input inventories.
     *
     * @return maximum input links
     */
    @Override
    public int getMaxInputs() {
        return 3;
    }

    /** Allows one adjacent inventory for bone-meal output.
     *
     * @return maximum output links
     */
    @Override
    public int getMaxOutputs() {
        return 1;
    }

    /** Reports compost-level progress as a fraction of the full seven levels.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return current compost level divided by the maximum level
     */
    @Override
    public float getProgressPercent(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        int currentLevel = blockEntity.getModuleData(slotIndex, COMPOST_LEVEL_CHANNEL);
        return (float) currentLevel / (float) MAX_COMPOST_LEVEL;
    }

    /** Maps compost level and maturation state to the module's comparator output.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed module stack
     * @return signal from zero when empty through eight when mature compost is ready
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return 0;
        int compostLevel = Math.clamp(blockEntity.getModuleData(slotIndex, COMPOST_LEVEL_CHANNEL),
                0, MAX_COMPOST_LEVEL);
        if (compostLevel < MAX_COMPOST_LEVEL) return compostLevel;
        return blockEntity.getModuleData(slotIndex, MATURATION_TICKS_CHANNEL) > 0 ? 7 : 8;
    }

    /** Consumes compostable inputs, advances maturation, and outputs bone meal when ready.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with its link configuration
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, modes);

        List<Integer> inputSlots = resolved.inputs();
        List<Integer> outputSlots = resolved.outputs();

        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();
        int currentCompostLevel = Math.clamp(
                blockEntity.getModuleData(slotIndex, COMPOST_LEVEL_CHANNEL), 0, MAX_COMPOST_LEVEL);
        int maturationTicks = Math.max(0, blockEntity.getModuleData(slotIndex, MATURATION_TICKS_CHANNEL));

        if (currentCompostLevel >= MAX_COMPOST_LEVEL) {
            if (maturationTicks > 0) {
                maturationTicks--;
                blockEntity.setModuleData(slotIndex, MATURATION_TICKS_CHANNEL, maturationTicks);
                if (maturationTicks > 0) return;
            }

            if (tryOutputBoneMeal(itemHandler, outputSlots)) {
                blockEntity.setModuleData(slotIndex, COMPOST_LEVEL_CHANNEL, 0);
                GridModuleBase.clearSavedModuleChannels(stack);
            }
            return;
        }

        if (inputSlots.isEmpty() || outputSlots.isEmpty()) return;

        boolean statusChanged = false;

        for (int inSlot : inputSlots) {
            ItemStack inputStack = itemHandler.getStackInSlot(inSlot);
            if (inputStack.isEmpty()) continue;

            var compostData = inputStack.getItemHolder().getData(NeoForgeDataMaps.COMPOSTABLES);
            if (compostData == null || compostData.chance() <= 0.0F) continue;

            float chance = compostData.chance();

            itemHandler.extractItem(inSlot, 1, false);
            statusChanged = true;

            boolean composted = level.random.nextFloat() < chance;
            ModuleSoundHelper.play(level, pos,
                    composted ? SoundEvents.COMPOSTER_FILL_SUCCESS : SoundEvents.COMPOSTER_FILL);
            if (composted) {
                currentCompostLevel++;

                if (currentCompostLevel >= MAX_COMPOST_LEVEL) {
                    currentCompostLevel = MAX_COMPOST_LEVEL;
                    blockEntity.setModuleData(slotIndex, MATURATION_TICKS_CHANNEL, MATURATION_TICKS);
                    break;
                }
            }
        }

        if (statusChanged || currentCompostLevel != blockEntity.getModuleData(slotIndex, COMPOST_LEVEL_CHANNEL)) {
            blockEntity.setModuleData(slotIndex, COMPOST_LEVEL_CHANNEL, currentCompostLevel);
        }
    }

    /** Inserts one Bone Meal into the first compatible configured output slot.
     *
     * @param itemHandler machine inventory handler
     * @param outputSlots configured output inventory slots
     * @return whether the Bone Meal was inserted
     */
    private static boolean tryOutputBoneMeal(ItemStackHandler itemHandler, List<Integer> outputSlots) {
        ItemStack boneMeal = new ItemStack(Items.BONE_MEAL);
        for (int outSlot : outputSlots) {
            ItemStack currentOut = itemHandler.getStackInSlot(outSlot);
            if (currentOut.isEmpty()) {
                itemHandler.setStackInSlot(outSlot, boneMeal.copy());
                return true;
            }
            if (ItemStack.isSameItemSameComponents(currentOut, boneMeal)
                    && currentOut.getCount() < currentOut.getMaxStackSize()) {
                currentOut.grow(1);
                return true;
            }
        }
        return false;
    }

    /** Lists the disabled, input, and output modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }
}