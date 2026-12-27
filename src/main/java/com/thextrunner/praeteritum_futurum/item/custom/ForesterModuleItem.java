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

    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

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
    public static final int OUTPUT_BUFFER_SIZE = ForesterHarvestEngine.OUTPUT_BUFFER_SIZE;

    public enum SlotMode implements ProcessingMode {
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        INPUT("I", 0xFF3366CC, "Harvest through this adjacent IO module's INPUT or OPEN face", Role.INPUT),
        OUTPUT("O", 0xFFCC3333, "Send harvested items to the adjacent inventory", Role.OUTPUT);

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

    public ForesterModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return getRedstoneControlMode(stack).allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
    }


    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/forester_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    @Override
    public int getMaxInputs() {
        return 2;
    }

    @Override
    public int getMaxOutputs() {
        return 2;
    }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.IO);
    }

    /** Shows configured I/O links separately from the inherited output-inventory flow indicators. */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= MachineFrameworkBlockEntity.GRID_SIZE) {
            return List.of();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>(
                super.getModuleFlowIndicators(stack, blockEntity, slotIndex));
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        for (GridDirection direction : GridDirection.VALUES) {
            if (modes.get(direction) != SlotMode.INPUT) continue;

            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
            if (adjacentSlot < 0 || !blockEntity.getModuleHandler().getStackInSlot(adjacentSlot)
                    .is(ModItems.IO_MODULE.get())) continue;

            indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.NONE,
                    ModuleFlowIndicator.Shape.EFFECT_LINK, SlotMode.INPUT.getColor()));
        }
        return indicators;
    }

    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return IModuleAnalogOutput.getItemHandlerSignal(loadOutputBuffer(moduleStack, level.registryAccess()));
    }

    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getQueuedOutputItemCount(moduleStack, level.registryAccess()) > 0 ? 1L : 0L;
    }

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

    /** Loads the persistent item queue saved on this module stack. */
    public static ItemStackHandler loadOutputBuffer(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(OUTPUT_BUFFER_SIZE);
        CompoundTag stored = getCustomTag(stack, OUTPUT_BUFFER_KEY);
        if (!stored.isEmpty()) handler.deserializeNBT(registries, stored);
        return handler;
    }

    /** Returns the number of items waiting in this module's persistent output queue. */
    public static int getQueuedOutputItemCount(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = loadOutputBuffer(stack, registries);
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            count += handler.getStackInSlot(slot).getCount();
        }
        return count;
    }

    /** Saves the persistent item queue back onto this module stack. */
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
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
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
