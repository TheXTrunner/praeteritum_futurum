package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Base class for modules that perform a timed operation on inputs.
 * <p>
 * A timed operation may transform an item, produce an output, or provide another effect such as
 * Jukebox playback. Each subclass implements {@link #processModule} to define its operation.
 * <p>
 * Shared grid modes, direction controls, and optional configuration slots are provided by
 * {@link GridModuleBase}; this class adds timed-operation status and processing conventions.
 * <p>
 * Third-party modders should extend this class for modules that perform a timed operation on
 * inputs, overriding {@link #processModule} for the core logic.
 */
public abstract class ProcessingModuleItem extends GridModuleBase implements IModuleAnalogOutput {

    /** Renders the default vertical progress indicator when this module is processing. */
    @Override
    public void renderModuleStatusOverlay(
            GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
            MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        float progress = getProgressPercent(stack, blockEntity, slotIndex);
        if (progress > 0.0F) {
            int barHeight = (int) (progress * 14.0F);
            graphics.fill(slotX + 14, slotY + 1, slotX + 16, slotY + 15, 0xFF333333);
            graphics.fill(slotX + 14, slotY + 15 - barHeight, slotX + 16, slotY + 15, 0xFF33CC33);
        }
    }

    /**
     * Draws a compact, inset status bar when the current value is positive.
     *
     * @param graphics GUI graphics context
     * @param x left coordinate of the bar
     * @param y top coordinate of the bar
     * @param current current progress value
     * @param total value corresponding to a full bar
     * @param color ARGB fill color
     */
    protected static void renderInsetProgressBar(GuiGraphics graphics, int x, int y,
                                                 int current, int total, int color) {
        if (current <= 0 || total <= 0) {
            return;
        }

        graphics.fill(x + 1, y, x + 9, y + 1, 0xFF333333);
        int fillWidth = (int) (Math.min(1.0F, (float) current / total) * 8.0F);
        if (fillWidth > 0) {
            graphics.fill(x + 1, y, x + 1 + fillWidth, y + 1, color);
        }
    }

    /**
     * Calculates the progress percentage for rendering custom progress bars.
     *
     * @param stack       The module stack instance, reserved for reading stored progress or energy data
     * @param blockEntity The parent machine framework block entity
     * @param slotIndex   The inventory index of the module slot
     * @return A float value between 0.0 and 1.0 representing progress completion
     */
    public float getProgressPercent(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return 0.0F;
    }

    /** Combines the module's configured directions with its live status lines.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return configured directions and current processing status
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        List<Component> tooltip = new ArrayList<>(getMachineOverviewTooltip(stack));
        tooltip.addAll(getMachineOverviewStatus(stack, blockEntity, slotIndex));
        return tooltip;
    }

    /** Returns live status lines for this processing module, including its progress when available.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return status lines to show in the machine overview
     */
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                        int slotIndex) {
        if (!isValidOverviewContext(blockEntity, slotIndex)) return List.of();
        float progress = getProgressPercent(stack, blockEntity, slotIndex);
        if (!Float.isFinite(progress) || progress <= 0.0F) return List.of();
        int percent = Math.round(Math.max(0.0F, Math.min(1.0F, progress)) * 100.0F);
        return List.of(Component.translatable("tooltip.praeteritum_futurum.module_status.progress", percent)
                .withStyle(ChatFormatting.GRAY));
    }

    /** Returns active burn and operation percentages for furnace-family modules.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return status lines for active fuel and operation progress
     */
    protected List<Component> getBurnAndCookStatus(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (!isValidOverviewContext(blockEntity, slotIndex)) return List.of();
        List<Component> lines = new ArrayList<>(2);
        addActivePercentLine(lines, "tooltip.praeteritum_futurum.module_status.fuel",
                blockEntity.getModuleData(slotIndex, 0), blockEntity.getModuleData(slotIndex, 1));
        addActivePercentLine(lines, "tooltip.praeteritum_futurum.module_status.progress",
                blockEntity.getModuleData(slotIndex, 2), blockEntity.getModuleData(slotIndex, 3));
        return lines;
    }

    /** Consumes one fuel item only when any crafting remainder can be retained in its fuel slot.
     *
     * @param itemHandler inventory holding the fuel item
     * @param fuelSlot slot containing the fuel item
     * @return whether one fuel item was consumed
     */
    protected static boolean consumeFuel(ItemStackHandler itemHandler, int fuelSlot) {
        ItemStack fuelStack = itemHandler.getStackInSlot(fuelSlot);
        if (fuelStack.isEmpty()) return false;

        ItemStack remainder = fuelStack.getCraftingRemainingItem();
        if (!remainder.isEmpty() && fuelStack.getCount() > 1
                && (!ItemStack.isSameItemSameComponents(fuelStack, remainder)
                || fuelStack.getCount() - 1 + remainder.getCount() > fuelStack.getMaxStackSize())) {
            return false;
        }

        fuelStack.shrink(1);
        if (!remainder.isEmpty()) {
            if (fuelStack.isEmpty()) {
                itemHandler.setStackInSlot(fuelSlot, remainder);
            } else {
                fuelStack.grow(remainder.getCount());
            }
        }
        return true;
    }

    /** Checks whether a machine and module slot can supply overview status data. */
    private static boolean isValidOverviewContext(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return blockEntity != null && slotIndex >= 0 && slotIndex < blockEntity.getGridSize();
    }

    /** Adds a percentage status line when its current and total values describe active progress. */
    private static void addActivePercentLine(List<Component> lines, String translationKey, int current, int total) {
        if (current <= 0 || total <= 0) return;
        int percent = Math.round(Math.max(0.0F, Math.min(1.0F, (float) current / total)) * 100.0F);
        lines.add(Component.translatable(translationKey, percent).withStyle(ChatFormatting.GRAY));
    }

    /**
     * Reports average fullness across linked Inventory Modules enabled for any processing role.
     * Empty linked storage slots are included in the average.
     *
     * @param level world containing the machine
     * @param pos Machine Framework position
     * @param blockEntity machine whose inventory links are inspected
     * @param slotIndex slot containing this processing module
     * @param moduleStack installed module stack with its direction modes
     * @return comparator-style fullness from 0 to 15
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()) {
            return 0;
        }

        List<Integer> linkedInventorySlots = new ArrayList<>();
        Map<GridDirection, ProcessingMode> modes = getSlotModes(moduleStack);
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            ProcessingMode mode = modes.get(direction);
            if (adjacentSlot >= 0 && mode != null && mode.getRole() != ProcessingMode.Role.DISABLED
                    && blockEntity.hasInventoryModule(adjacentSlot)) {
                linkedInventorySlots.add(adjacentSlot);
            }
        }
        return IModuleAnalogOutput.getItemHandlerSignal(blockEntity.getInventoryHandler(), linkedInventorySlots);
    }

    /**
     * Constructs a ProcessingModuleItem with the given properties.
     * <p>
     * Third-party modders should extend this class for timed operations such as smelting, brewing,
     * crafting, or jukebox playback. Override {@link #processModule(Level, BlockPos, MachineFrameworkBlockEntity, int, ItemStack)}
     * to define the operation.
     *
     * @param properties The item properties (stack size, rarity, etc.)
     */
    public ProcessingModuleItem(Properties properties) {
        super(properties);
    }

    /** Identifies timed-operation modules as members of the processing family.
     *
     * @return the processing family
     */
    @Override
    public ModuleFamily getModuleFamily() {
        return ModuleFamily.PROCESSING;
    }

    /** Reports whether the configured redstone policy currently permits this module to tick.
     *
     * @param stack installed module stack containing its redstone policy
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return whether the module's redstone indicator should appear active
     */
    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        // Redstone-enabled processing modules use the dot to show whether their HIGH/LOW policy permits ticking.
        int signalStrength = getRedstoneControlSignal(stack, blockEntity, slotIndex);
        return getRedstoneControlMode(stack).allowsSignal(signalStrength);
    }

    /**
     * Returns the CustomData compound key used to store this module's direction and slot configuration.
     * The key is owned by the concrete module type and should remain stable for saved module stacks.
     *
     * @return stable CustomData key for this module's direction settings
     */
    @Override
    public abstract String getModuleConfigKey();

    /** Enables the compact inline configuration overlay used by processing modules. */
    @Override
    public boolean opensInlineOverlay() {
        return true; // Processing modules use inline overlays
    }




    /** Delegates each machine tick to this module's processing implementation. */
    @Override
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack stack) {
        processModule(level, pos, blockEntity, slotIndex, stack);
    }

    /**
     * Executes core ticking logic for processing modules.
     *
     * @param level       The world level instance
     * @param pos         The block position of the machine framework
     * @param blockEntity The parent machine framework block entity
     * @param slotIndex   The inventory index of the module slot
     * @param stack       The module stack instance
     */
    protected abstract void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack);

}