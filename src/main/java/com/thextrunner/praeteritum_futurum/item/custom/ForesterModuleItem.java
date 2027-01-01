package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.*;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.forester.ForesterHarvestEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import java.util.*;

/** Harvests recognized trees through INPUT or OPEN faces on linked IO Modules and buffers their ordinary drops. */
public class ForesterModuleItem extends LogisticsModuleItem
        implements IModuleAnalogOutput, IModuleObserverOutput, IModuleRedstoneControl {

    /** Summarizes the configured directional links without reading world-dependent queue state.
     *
     * @param stack Forester Module stack to summarize
     * @return localized summary lines for configured directions
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Adds the queued harvest-item count when machine registry context is available.
     *
     * @param stack Forester Module stack to summarize
     * @param blockEntity machine containing the module, if available
     * @param slotIndex installed module slot
     * @return link summary and, when possible, the current queued item count
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        List<Component> tooltip = new ArrayList<>(getMachineOverviewTooltip(stack));
        if (blockEntity == null || blockEntity.getLevel() == null) return tooltip;
        int queuedItems = getQueuedOutputItemCount(stack, blockEntity.getLevel().registryAccess());
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.module_status.queued_items",
                queuedItems).withStyle(net.minecraft.ChatFormatting.GRAY));
        return tooltip;
    }

    private static final String NBT_KEY = "ForesterModes";
    private static final String OUTPUT_BUFFER_KEY = "ForesterOutputBuffer";
    /** Number of slots in the persistent harvest-drop queue. */
    public static final int OUTPUT_BUFFER_SIZE = ForesterHarvestEngine.OUTPUT_BUFFER_SIZE;

    /** Assigns an input, output, or disabled role to an adjacent module link. */
    public enum SlotMode implements ProcessingMode {
        /** Ignore the adjacent module. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Find harvest targets through an adjacent I/O Module's INPUT or OPEN faces. */
        INPUT("I", 0xFF3366CC, "Harvest through this adjacent IO module's INPUT or OPEN face", Role.INPUT),
        /** Route buffered harvest drops to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send harvested items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Combines the mode's compact display data with the role used for source/destination validation.
         *
         * @param labelChar one-character overlay label
         * @param color ARGB overlay color
         * @param description user-facing explanation of the mode
         * @param role processing role represented by the mode
         */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** {@inheritDoc} */
        @Override public String getLabelChar() { return labelChar; }
        /** {@inheritDoc} */
        @Override public int getColor() { return color; }
        /** {@inheritDoc} */
        @Override public String getDescription() { return description; }
        /** {@inheritDoc} */
        @Override public Role getRole() { return role; }
    }

    /** Creates the Forester Module item.
     *
     * @param properties item properties supplied by registration
     */
    public ForesterModuleItem(Properties properties) {
        super(properties);
    }

    /** Checks whether the module's configured redstone mode allows the current input signal.
     *
     * @param stack Forester Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return whether the current input permits module processing
     */
    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return getRedstoneControlMode(stack).allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
    }


    /** Draws the Forester-specific slot texture before the shared module overlay indicators.
     *
     * @param graphics screen graphics
     * @param slot displayed module slot
     * @param stack Forester Module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/forester_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Returns the custom-data key that stores this module's directional link modes.
     *
     * @return Forester mode key
     */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Limits the number of I/O Module links that can be configured as harvest inputs.
     *
     * @return maximum number of input links
     */
    @Override
    public int getMaxInputs() {
        return 2;
    }

    /** Limits the number of Inventory Module links that can receive harvested drops.
     *
     * @return maximum number of output links
     */
    @Override
    public int getMaxOutputs() {
        return 2;
    }

    /** Returns the disabled, input, and output roles supported by Forester links.
     *
     * @return supported link modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    /** Lists module families that may be linked as harvest sources or drop destinations.
     *
     * @return I/O and Inventory module families
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.IO);
    }

    /** Toggles a compatible neighbor between its Forester role and disabled, subject to per-role limits.
     *
     * <p>I/O neighbors can only be inputs and Inventory neighbors can only be outputs. The mode is binary,
     * so {@code shiftHeld} does not change the result.
     *
     * @param stack Forester Module stack to update
     * @param direction direction of the adjacent module
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param shiftHeld unused for this module's binary link modes
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        SlotMode enabledMode = switch (adjacentType) {
            case IO -> SlotMode.INPUT;
            case INVENTORY -> SlotMode.OUTPUT;
            default -> null;
        };
        if (enabledMode == null) return;

        SlotMode currentMode = (SlotMode) getSlotModes(stack).get(direction);
        if (currentMode == enabledMode) {
            setSlotMode(stack, direction, SlotMode.DISABLED, getModuleConfigKey());
            return;
        }

        if (countSlotMode(stack, enabledMode) < getMaxForMode(enabledMode)) {
            setSlotMode(stack, direction, enabledMode, getModuleConfigKey());
        } else {
            setSlotMode(stack, direction, SlotMode.DISABLED, getModuleConfigKey());
        }
    }

    /** Clears non-disabled link modes that no longer match their adjacent module family or Forester role.
     *
     * @param stack Forester Module stack to validate
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return whether any saved direction was reset
     */
    @Override
    public boolean validateDirectionConfig(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        boolean changed = super.validateDirectionConfig(stack, blockEntity, slotIndex);
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        for (GridDirection direction : GridDirection.VALUES) {
            ProcessingMode mode = modes.get(direction);
            AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
            boolean modeMatchesAdjacentType = adjacentType == AdjacentModuleType.IO
                    && mode == SlotMode.INPUT
                    || adjacentType == AdjacentModuleType.INVENTORY && mode == SlotMode.OUTPUT;
            if (mode.getRole() != ProcessingMode.Role.DISABLED && !modeMatchesAdjacentType) {
                resetDirection(stack, direction, blockEntity, slotIndex);
                changed = true;
            }
        }
        return changed;
    }

    /** Shows configured I/O links separately from the inherited output-inventory flow indicators. */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>(
                super.getModuleFlowIndicators(stack, blockEntity, slotIndex));
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        for (GridDirection direction : GridDirection.VALUES) {
            if (modes.get(direction) != SlotMode.INPUT) continue;

            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0 || !blockEntity.getModuleHandler().getStackInSlot(adjacentSlot)
                    .is(ModItems.IO_MODULE.get())) continue;

            indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.NONE,
                    ModuleFlowIndicator.Shape.EFFECT_LINK, SlotMode.INPUT.getColor()));
        }
        return indicators;
    }

    /** Reports queued-drop fullness as the module's comparator output.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param moduleStack Forester Module stack whose queue is measured
     * @return comparator fullness signal from 0 to 15
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return IModuleAnalogOutput.getItemHandlerSignal(loadOutputBuffer(moduleStack, level.registryAccess()));
    }

    /** Uses queue emptiness as the Observer signature, not the exact number of buffered items.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param moduleStack Forester Module stack whose queue is observed
     * @return {@code 1} while queued items remain, otherwise {@code 0}
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getQueuedOutputItemCount(moduleStack, level.registryAccess()) > 0 ? 1L : 0L;
    }

    /** Copies link configuration but omits queued drops so a blueprint does not duplicate pending output.
     *
     * @param stack Forester Module stack to copy
     * @return blueprint data without the persistent output queue, or {@code null} if the superclass has none
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData != null) blueprintData.remove(OUTPUT_BUFFER_KEY);
        return blueprintData;
    }

    /** Moves buffered harvest drops into enabled adjacent Inventory Module outputs. */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        ItemStackHandler outputBuffer = getOrCreateOutputBuffer(
                blockEntity, slotIndex, stack, serverLevel.registryAccess());
        List<Integer> outputSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack)).outputs();
        if (outputSlots.isEmpty()) return;

        ItemStackHandler machineInventory = blockEntity.getInventoryHandler();
        for (int bufferSlot = 0; bufferSlot < outputBuffer.getSlots(); bufferSlot++) {
            ItemStack pending = outputBuffer.getStackInSlot(bufferSlot);
            if (pending.isEmpty()) continue;

            ItemStack remainder = pending.copy();
            for (int outputSlot : outputSlots) {
                if (FilterModuleItem.isItemBlockedByFilters(blockEntity, remainder, slotIndex, outputSlot)) continue;
                remainder = machineInventory.insertItem(outputSlot, remainder, false);
                if (remainder.isEmpty()) break;
            }
            outputBuffer.setStackInSlot(bufferSlot, remainder);
        }
    }

    /** Harvests a recognized tree at an enabled I/O target log when output links exist and the queue is empty. */
    @Override
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        List<Integer> outputSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack)).outputs();
        if (outputSlots.isEmpty()) return;

        ItemStackHandler outputBuffer = getOrCreateOutputBuffer(
                blockEntity, slotIndex, stack, serverLevel.registryAccess());
        for (int slot = 0; slot < outputBuffer.getSlots(); slot++) {
            if (!outputBuffer.getStackInSlot(slot).isEmpty()) return;
        }

        for (BlockPos target : findInputTargets(pos, blockEntity, slotIndex, stack)) {
            if (ForesterHarvestEngine.harvestTree(serverLevel, target, outputBuffer)) return;
        }
    }

    /** Loads the persistent item queue saved on this module stack.
     *
     * @param stack Forester Module stack
     * @param registries registry access used to deserialize queued item data
     * @return handler containing the restored output queue
     */
    public static ItemStackHandler loadOutputBuffer(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(OUTPUT_BUFFER_SIZE);
        CompoundTag stored = getCustomTag(stack, OUTPUT_BUFFER_KEY);
        if (!stored.isEmpty()) handler.deserializeNBT(registries, stored);
        return handler;
    }

    /** Returns the number of items waiting in this module's persistent output queue.
     *
     * @param stack Forester Module stack
     * @param registries registry access used to load queued items
     * @return total item count across the output queue
     */
    public static int getQueuedOutputItemCount(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = loadOutputBuffer(stack, registries);
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            count += handler.getStackInSlot(slot).getCount();
        }
        return count;
    }

    /** Saves the persistent item queue back onto this module stack.
     *
     * @param stack Forester Module stack to update
     * @param handler queue contents to serialize
     * @param registries registry access used to serialize queued items
     */
    public static void saveOutputBuffer(ItemStack stack, ItemStackHandler handler,
                                        HolderLookup.Provider registries) {
        CompoundTag serialized = handler.serializeNBT(registries);
        modifyCustomData(stack, OUTPUT_BUFFER_KEY, tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, java.util.Objects.requireNonNull(serialized.get(key)).copy());
            }
        });
        updateStackSize(stack, true);
    }

    /** Returns the machine-cached queue, loading and persisting it through the module stack as needed.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param stack Forester Module stack that owns the queue
     * @param registries registry access used for item serialization
     * @return cached 27-slot output handler for this installed module
     */
    private ItemStackHandler getOrCreateOutputBuffer(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                      ItemStack stack, HolderLookup.Provider registries) {
        return blockEntity.getOrCreateModuleInventoryHandler(slotIndex, stack, OUTPUT_BUFFER_SIZE, registries,
                moduleStack -> loadOutputBuffer(moduleStack, registries),
                (moduleStack, handler) -> saveOutputBuffer(moduleStack, handler, registries));
    }

    /** Resolves target blocks from enabled Forester links and their I/O faces set to INPUT or OPEN. */
    private List<BlockPos> findInputTargets(BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                            ItemStack stack) {
        Direction machineFacing = blockEntity.getBlockState().hasProperty(MachineFrameworkBlock.FACING)
                ? blockEntity.getBlockState().getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;
        Set<BlockPos> targets = new LinkedHashSet<>();
        Map<GridDirection, ProcessingMode> slotModes = getSlotModes(stack);
        for (GridDirection direction : GridDirection.VALUES) {
            if (slotModes.get(direction) != SlotMode.INPUT) continue;
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;
            ItemStack ioStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;

            for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : ioModule.getFaceModes(ioStack).entrySet()) {
                if (entry.getValue() == IoModuleItem.FaceMode.INPUT
                        || entry.getValue() == IoModuleItem.FaceMode.OPEN) {
                    targets.add(pos.relative(entry.getKey().toWorldDirection(machineFacing)));
                }
            }
        }
        return new ArrayList<>(targets);
    }
}
