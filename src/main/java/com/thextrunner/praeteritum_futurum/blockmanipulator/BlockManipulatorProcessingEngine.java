package com.thextrunner.praeteritum_futurum.blockmanipulator;

import com.mojang.logging.LogUtils;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Coordinates Block Manipulator processing with adjacent IO and Inventory modules. */
public final class BlockManipulatorProcessingEngine {

    private static final Logger LOGGER = LogUtils.getLogger();

    private BlockManipulatorProcessingEngine() {
    }

    public static void process(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            Map<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes,
            boolean pulseMode,
            BooleanSupplier consumePendingPulse
    ) {
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();
        BlockState machineState = blockEntity.getBlockState();
        Direction machineFacing = machineState.hasProperty(MachineFrameworkBlock.FACING)
                ? machineState.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;

        if (Config.isDebugLoggingEnabled()) {
            LOGGER.info("[BLOCK MANIPULATOR] Tick at {}, slot {}, facing {}", pos, slotIndex, machineFacing);
            for (Direction dir : Direction.values()) {
                BlockManipulatorModuleItem.ManipulatorMode mode = modes.get(dir);
                if (mode != BlockManipulatorModuleItem.ManipulatorMode.DISABLED) {
                    int adjacentSlot = getAdjacentSlotByDirection(slotIndex, dir);
                    ItemStack adjacentModule = adjacentSlot >= 0
                            && adjacentSlot < MachineFrameworkBlockEntity.GRID_SIZE
                            ? moduleHandler.getStackInSlot(adjacentSlot)
                            : ItemStack.EMPTY;
                    LOGGER.info("[BLOCK MANIPULATOR]   Direction {}: mode={}, adjSlot={}, adjModule={}",
                            dir, mode, adjacentSlot,
                            adjacentModule.isEmpty() ? "empty" : adjacentModule.getItem().getDescriptionId());
                }
            }
        }

        int ioModuleSlot = findAdjacentIoModule(blockEntity, slotIndex);
        if (ioModuleSlot < 0) {
            if (Config.isDebugLoggingEnabled()) {
                LOGGER.info("[BLOCK MANIPULATOR] No adjacent IO module found, doing nothing");
            }
            return;
        }

        ItemStack ioStack = moduleHandler.getStackInSlot(ioModuleSlot);
        IoModuleItem ioModule = (IoModuleItem) ioStack.getItem();
        Map<RelativeSide, IoModuleItem.FaceMode> faceModes = ioModule.getFaceModes(ioStack);
        List<Integer> inventorySlots = findAdjacentInventoryModules(blockEntity, slotIndex);
        if (inventorySlots.isEmpty()) {
            if (Config.isDebugLoggingEnabled()) {
                LOGGER.warn("[BLOCK MANIPULATOR] IO module at slot {} but no adjacent Inventory Modules found!", ioModuleSlot);
            }
            return;
        }

        if (pulseMode && !consumePendingPulse.getAsBoolean()) {
            return;
        }
        if (Config.isDebugLoggingEnabled()) {
            LOGGER.info("[BLOCK MANIPULATOR] IO Module at slot {}, inventory slots: {}", ioModuleSlot, inventorySlots);
        }

        for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : faceModes.entrySet()) {
            IoModuleItem.FaceMode faceMode = entry.getValue();
            if (faceMode == IoModuleItem.FaceMode.DISABLED) {
                continue;
            }
            Direction ioWorldDir = entry.getKey().toWorldDirection(machineFacing);
            if (Config.isDebugLoggingEnabled()) {
                LOGGER.info("[BLOCK MANIPULATOR]   IO face {} -> worldDir={}, faceMode={}",
                        entry.getKey(), ioWorldDir, faceMode);
            }

            if (faceMode == IoModuleItem.FaceMode.INPUT) {
                int targetSlot = findInventorySlotByMode(blockEntity, slotIndex, inventorySlots, modes,
                        BlockManipulatorModuleItem.ManipulatorMode.BREAK);
                if (targetSlot < 0) {
                    if (Config.isDebugLoggingEnabled()) {
                        LOGGER.info("[BLOCK MANIPULATOR]   No Inventory Module with BREAK mode found for INPUT face");
                    }
                    continue;
                }
                if (Config.isDebugLoggingEnabled()) {
                    LOGGER.info("[BLOCK MANIPULATOR]   Breaking block at worldDir {} into inventory slot {}",
                            ioWorldDir, targetSlot);
                }
                BlockManipulatorBreakingEngine.breakBlockInSlot(
                        level, pos, blockEntity, itemHandler, targetSlot, ioWorldDir);
            } else if (faceMode == IoModuleItem.FaceMode.OUTPUT) {
                int targetSlot = findInventorySlotByMode(blockEntity, slotIndex, inventorySlots, modes,
                        BlockManipulatorModuleItem.ManipulatorMode.PLACE);
                if (targetSlot < 0) {
                    if (Config.isDebugLoggingEnabled()) {
                        LOGGER.info("[BLOCK MANIPULATOR]   No Inventory Module with PLACE mode found for OUTPUT face");
                    }
                    continue;
                }
                if (Config.isDebugLoggingEnabled()) {
                    LOGGER.info("[BLOCK MANIPULATOR]   Placing block at worldDir {} from inventory slot {}",
                            ioWorldDir, targetSlot);
                }
                BlockManipulatorPlacementEngine.placeBlockFromSlot(
                        level, pos, blockEntity, itemHandler, targetSlot, ioWorldDir);
            } else if (faceMode == IoModuleItem.FaceMode.OPEN) {
                int placeSlot = findInventorySlotByMode(blockEntity, slotIndex, inventorySlots, modes,
                        BlockManipulatorModuleItem.ManipulatorMode.PLACE);
                if (placeSlot >= 0) {
                    if (Config.isDebugLoggingEnabled()) {
                        LOGGER.info("[BLOCK MANIPULATOR]   OPEN mode: placing at worldDir {} from slot {}",
                                ioWorldDir, placeSlot);
                    }
                    BlockManipulatorPlacementEngine.placeBlockFromSlot(
                            level, pos, blockEntity, itemHandler, placeSlot, ioWorldDir);
                }
                int breakSlot = findInventorySlotByMode(blockEntity, slotIndex, inventorySlots, modes,
                        BlockManipulatorModuleItem.ManipulatorMode.BREAK);
                if (breakSlot >= 0) {
                    if (Config.isDebugLoggingEnabled()) {
                        LOGGER.info("[BLOCK MANIPULATOR]   OPEN mode: breaking at worldDir {} into slot {}",
                                ioWorldDir, breakSlot);
                    }
                    BlockManipulatorBreakingEngine.breakBlockInSlot(
                            level, pos, blockEntity, itemHandler, breakSlot, ioWorldDir);
                }
            }
        }
    }

    private static int getAdjacentSlotByDirection(int slotIndex, Direction dir) {
        int row = slotIndex / MachineFrameworkBlockEntity.GRID_WIDTH;
        int col = slotIndex % MachineFrameworkBlockEntity.GRID_WIDTH;
        return switch (dir) {
            case UP -> row > 0 ? slotIndex - MachineFrameworkBlockEntity.GRID_WIDTH : -1;
            case DOWN -> row < MachineFrameworkBlockEntity.GRID_ROWS - 1
                    ? slotIndex + MachineFrameworkBlockEntity.GRID_WIDTH : -1;
            case WEST -> col > 0 ? slotIndex - 1 : -1;
            case EAST -> col < MachineFrameworkBlockEntity.GRID_WIDTH - 1 ? slotIndex + 1 : -1;
            default -> -1;
        };
    }

    private static int findAdjacentIoModule(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        for (int adj : blockEntity.getAdjacentSlots(slotIndex)) {
            if (adj < 0 || adj >= MachineFrameworkBlockEntity.GRID_SIZE) {
                continue;
            }
            if (moduleHandler.getStackInSlot(adj).is(ModItems.IO_MODULE.get())) {
                return adj;
            }
        }
        return -1;
    }

    private static List<Integer> findAdjacentInventoryModules(
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex
    ) {
        List<Integer> slots = new ArrayList<>();
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        for (int adj : blockEntity.getAdjacentSlots(slotIndex)) {
            if (adj >= 0 && adj < MachineFrameworkBlockEntity.GRID_SIZE
                    && moduleHandler.getStackInSlot(adj).is(ModItems.INVENTORY_MODULE.get())) {
                slots.add(adj);
            }
        }
        return slots;
    }

    private static int findInventorySlotByMode(
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            List<Integer> inventorySlots,
            Map<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes,
            BlockManipulatorModuleItem.ManipulatorMode mode
    ) {
        for (int inventorySlot : inventorySlots) {
            for (Direction dir : Direction.values()) {
                if (getAdjacentSlotByDirection(slotIndex, dir) == inventorySlot && modes.get(dir) == mode) {
                    return inventorySlot;
                }
            }
        }
        return -1;
    }
}