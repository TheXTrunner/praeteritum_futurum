package com.thextrunner.praeteritum_futurum.blockmanipulator;

import com.mojang.logging.LogUtils;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Coordinates a Block Manipulator pass: resolve its adjacent modules and inventory pools,
 * translate enabled IO faces into world directions, then dispatch placement and breaking.
 */
public final class BlockManipulatorProcessingEngine {

    private static final Logger LOGGER = LogUtils.getLogger();

    private BlockManipulatorProcessingEngine() {
    }

    /**
     * Resolves the selected IO Module and adjacent inventory pools, then performs configured
     * operations for each enabled face of that IO Module. INPUT faces break, OUTPUT faces
     * place, and OPEN faces try placement before breaking at the same target. In pulse mode,
     * a pending pulse is consumed after a usable IO Module and at least one adjacent Inventory Module
     * are found; it authorizes an attempt, not a guaranteed successful operation.
     *
     * @param level server world containing the machine and target blocks
     * @param pos machine block position
     * @param blockEntity machine state and module/item handlers
     * @param slotIndex grid slot containing the Block Manipulator
     * @param modes configured mode for each adjacent grid direction
     * @param ioSelectionConfigured whether the stack has an explicit IO selection (disables legacy fallback)
     * @param pulseMode whether this pass requires a queued redstone pulse
     * @param consumePendingPulse callback that consumes one queued pulse if available
     */
    public static void process(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            Map<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes,
            boolean ioSelectionConfigured,
            boolean pulseMode,
            BooleanSupplier consumePendingPulse
    ) {
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();
        BlockState machineState = blockEntity.getBlockState();
        Direction machineFacing = machineState.hasProperty(MachineFrameworkBlock.FACING)
                ? machineState.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;
        boolean logDebug = BlockManipulatorDebugLogging.shouldLog(level);

        if (logDebug) {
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

        // Resolve the module links and inventory pools before consuming an optional pulse.
        int ioModuleSlot = findAdjacentIoModule(blockEntity, slotIndex, modes, ioSelectionConfigured);
        if (ioModuleSlot < 0) {
            if (logDebug) {
                LOGGER.info("[BLOCK MANIPULATOR] No adjacent IO module found, doing nothing");
            }
            return;
        }

        ItemStack ioStack = moduleHandler.getStackInSlot(ioModuleSlot);
        IoModuleItem ioModule = (IoModuleItem) ioStack.getItem();
        Map<RelativeSide, IoModuleItem.FaceMode> faceModes = ioModule.getFaceModes(ioStack);
        List<Integer> inventorySlots = findAdjacentInventoryModules(blockEntity, slotIndex);
        if (inventorySlots.isEmpty()) {
            if (logDebug) {
                LOGGER.warn("[BLOCK MANIPULATOR] IO module at slot {} but no adjacent Inventory Modules found!", ioModuleSlot);
            }
            return;
        }
        List<Integer> placeSlots = findInventorySlotsByMode(blockEntity, slotIndex, modes,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE);
        List<Integer> breakSlots = findInventorySlotsByMode(blockEntity, slotIndex, modes,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK);

        if (pulseMode && !consumePendingPulse.getAsBoolean()) {
            return;
        }
        if (logDebug) {
            LOGGER.info("[BLOCK MANIPULATOR] IO Module at slot {}, inventory slots: {}", ioModuleSlot, inventorySlots);
        }

        // Execute each enabled IO face using its configured relative-side mode.
        for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : faceModes.entrySet()) {
            IoModuleItem.FaceMode faceMode = entry.getValue();
            if (faceMode == IoModuleItem.FaceMode.DISABLED) {
                continue;
            }
            Direction ioWorldDir = entry.getKey().toWorldDirection(machineFacing);
            if (logDebug) {
                LOGGER.info("[BLOCK MANIPULATOR]   IO face {} -> worldDir={}, faceMode={}",
                        entry.getKey(), ioWorldDir, faceMode);
            }

            if (faceMode == IoModuleItem.FaceMode.INPUT) {
                if (breakSlots.isEmpty()) {
                    if (logDebug) {
                        LOGGER.info("[BLOCK MANIPULATOR]   No Inventory Module with BREAK mode found for INPUT face");
                    }
                    continue;
                }
                if (logDebug) {
                    LOGGER.info("[BLOCK MANIPULATOR]   Breaking block at worldDir {} into inventory slots {}",
                            ioWorldDir, breakSlots);
                }
                BlockManipulatorBreakingEngine.breakBlockInSlots(
                        level, pos, blockEntity, itemHandler, breakSlots, slotIndex, ioModuleSlot, ioWorldDir);
            } else if (faceMode == IoModuleItem.FaceMode.OUTPUT) {
                int targetSlot = findPlacementSourceSlot(blockEntity, itemHandler, placeSlots, slotIndex, ioModuleSlot);
                if (targetSlot < 0) {
                    if (logDebug) {
                        LOGGER.info("[BLOCK MANIPULATOR]   No Inventory Module with PLACE mode found for OUTPUT face");
                    }
                    continue;
                }
                if (logDebug) {
                    LOGGER.info("[BLOCK MANIPULATOR]   Placing block at worldDir {} from inventory slot {}",
                            ioWorldDir, targetSlot);
                }
                BlockManipulatorPlacementEngine.placeBlockFromSlot(
                        level, pos, blockEntity, itemHandler, targetSlot, ioWorldDir);
            } else if (faceMode == IoModuleItem.FaceMode.OPEN) {
                int placeSlot = findPlacementSourceSlot(blockEntity, itemHandler, placeSlots, slotIndex, ioModuleSlot);
                if (placeSlot >= 0) {
                    if (logDebug) {
                        LOGGER.info("[BLOCK MANIPULATOR]   OPEN mode: placing at worldDir {} from slot {}",
                                ioWorldDir, placeSlot);
                    }
                    BlockManipulatorPlacementEngine.placeBlockFromSlot(
                            level, pos, blockEntity, itemHandler, placeSlot, ioWorldDir);
                }
                if (!breakSlots.isEmpty()) {
                    if (logDebug) {
                        LOGGER.info("[BLOCK MANIPULATOR]   OPEN mode: breaking at worldDir {} into slots {}",
                                ioWorldDir, breakSlots);
                    }
                    BlockManipulatorBreakingEngine.breakBlockInSlots(
                            level, pos, blockEntity, itemHandler, breakSlots, slotIndex, ioModuleSlot, ioWorldDir);
                }
            }
        }
    }

    // ========================================================================
    // Module-grid lookup and inventory selection
    // ========================================================================

    /** Returns the adjacent grid slot in a 2D module direction, or {@code -1} at an edge. */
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

    /**
     * Finds the selected adjacent IO Module. An unset selection uses the first adjacent IO as
     * a legacy fallback; a configured selection does not silently fall back if it is missing.
     */
    private static int findAdjacentIoModule(
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            Map<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes,
            boolean ioSelectionConfigured
    ) {
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        int firstAdjacentIo = -1;
        for (GridDirection gridDirection : GridDirection.getAdjacentDirectionsInSlotOrder(slotIndex)) {
            Direction direction = toDirection(gridDirection);
            int adjacentSlot = gridDirection.getAdjacentSlotIndex(slotIndex);
            if (adjacentSlot < 0 || adjacentSlot >= MachineFrameworkBlockEntity.GRID_SIZE) {
                continue;
            }
            if (moduleHandler.getStackInSlot(adjacentSlot).is(ModItems.IO_MODULE.get())) {
                if (firstAdjacentIo < 0) {
                    firstAdjacentIo = adjacentSlot;
                }
                if (modes.get(direction) == BlockManipulatorModuleItem.ManipulatorMode.PLACE) {
                    return adjacentSlot;
                }
            }
        }
        return ioSelectionConfigured ? -1 : firstAdjacentIo;
    }

    /** Returns every adjacent Inventory Module slot, regardless of its configured mode. */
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

    /** Returns adjacent Inventory Module slots whose configured direction uses {@code mode}. */
    private static List<Integer> findInventorySlotsByMode(
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            Map<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes,
            BlockManipulatorModuleItem.ManipulatorMode mode
    ) {
        List<Integer> slots = new ArrayList<>();
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        for (GridDirection gridDirection : GridDirection.getAdjacentDirectionsInSlotOrder(slotIndex)) {
            Direction direction = toDirection(gridDirection);
            int adjacentSlot = gridDirection.getAdjacentSlotIndex(slotIndex);
            if (adjacentSlot >= 0 && adjacentSlot < MachineFrameworkBlockEntity.GRID_SIZE
                    && moduleHandler.getStackInSlot(adjacentSlot).is(ModItems.INVENTORY_MODULE.get())
                    && modes.get(direction) == mode) {
                slots.add(adjacentSlot);
            }
        }
        return slots;
    }

    private static Direction toDirection(GridDirection direction) {
        return switch (direction) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case LEFT -> Direction.WEST;
            case RIGHT -> Direction.EAST;
        };
    }

    /** Finds the first configured, filter-allowed placement slot containing a block item. */
    private static int findPlacementSourceSlot(MachineFrameworkBlockEntity blockEntity,
                                               ItemStackHandler itemHandler,
                                               List<Integer> inventorySlots,
                                               int manipulatorModuleSlot,
                                               int ioModuleSlot) {
        for (int inventorySlot : inventorySlots) {
            ItemStack stack = itemHandler.getStackInSlot(inventorySlot);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem
                    && !FilterModuleItem.isItemBlockedByFilters(
                            blockEntity, stack, manipulatorModuleSlot, ioModuleSlot, inventorySlot)) {
                return inventorySlot;
            }
        }
        return -1;
    }
}