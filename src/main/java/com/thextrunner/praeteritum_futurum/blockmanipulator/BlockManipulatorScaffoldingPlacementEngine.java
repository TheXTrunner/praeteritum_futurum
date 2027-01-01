package com.thextrunner.praeteritum_futurum.blockmanipulator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Handles scaffolding's stacking and chain extension, which can target occupied scaffolding. */
final class BlockManipulatorScaffoldingPlacementEngine {

    /** Prevents construction of this static scaffolding placement helper. */
    private BlockManipulatorScaffoldingPlacementEngine() {
    }

    /**
     * Places scaffolding by stacking vertically or extending a horizontal chain.
     *
     * @param level world receiving the scaffolding
     * @param targetPos position adjacent to the machine selected by its IO face
     * @param itemHandler machine inventory containing the scaffold item
     * @param invSlot source inventory slot
     * @param worldDirection direction from the machine toward the selected target
     * @return true if one scaffold was placed and consumed
     */
    static boolean tryPlace(
            Level level,
            BlockPos targetPos,
            ItemStackHandler itemHandler,
            int invSlot,
            Direction worldDirection
    ) {
        BlockPos placePos;

        if (worldDirection.getAxis().isVertical()) {
            if (level.getBlockState(targetPos).is(Blocks.SCAFFOLDING)) {
                BlockPos stackTop = findScaffoldingStackTop(level, targetPos);
                if (stackTop == null || stackTop.getY() >= level.getMaxBuildHeight() - 1) {
                    return false;
                }
                placePos = stackTop.above();
            } else {
                placePos = targetPos;
            }
        } else if (level.getBlockState(targetPos).is(Blocks.SCAFFOLDING)) {
            BlockPos chainEnd = findScaffoldingChainEnd(level, targetPos, worldDirection);
            placePos = chainEnd.relative(worldDirection);
        } else {
            placePos = targetPos;
        }

        if (!BlockManipulatorPlacementEngine.isPositionValidForPlacement(level, placePos, Blocks.SCAFFOLDING)) {
            return false;
        }

        BlockPos machinePos = targetPos.relative(worldDirection.getOpposite());
        int distance = calculateScaffoldingDistance(level, placePos, machinePos);
        boolean bottom = !level.getBlockState(placePos.below()).is(Blocks.SCAFFOLDING);
        BlockState placeState = Blocks.SCAFFOLDING.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ScaffoldingBlock.DISTANCE, distance)
                .setValue(net.minecraft.world.level.block.ScaffoldingBlock.BOTTOM, bottom);
        if (placeState.hasProperty(BlockStateProperties.WATERLOGGED)) {
            FluidState fluidState = level.getFluidState(placePos);
            placeState = placeState.setValue(BlockStateProperties.WATERLOGGED,
                    fluidState.is(Fluids.WATER) && fluidState.isSource());
        }

        if (!level.setBlock(placePos, placeState, 3)) {
            return false;
        }

        itemHandler.extractItem(invSlot, 1, false);
        net.minecraft.world.level.block.SoundType soundType = placeState.getSoundType();
        net.minecraft.sounds.SoundEvent placeSound = soundType.getPlaceSound();
        if (placeSound != null) {
            level.playSound(null, placePos, placeSound,
                    net.minecraft.sounds.SoundSource.BLOCKS, soundType.getVolume(), soundType.getPitch());
        }
        return true;
    }

    /** Finds the last contiguous scaffolding position in the requested horizontal direction. */
    private static BlockPos findScaffoldingChainEnd(Level level, BlockPos startPos, Direction direction) {
        BlockPos current = startPos;
        while (level.getBlockState(current).is(Blocks.SCAFFOLDING)) {
            BlockPos next = current.relative(direction);
            if (!level.getBlockState(next).is(Blocks.SCAFFOLDING)) {
                break;
            }
            current = next;
        }
        return current;
    }

    /** Returns the highest contiguous scaffolding position at or above {@code pos}. */
    private static BlockPos findScaffoldingStackTop(Level level, BlockPos pos) {
        BlockPos top = pos;
        while (level.getBlockState(top).is(Blocks.SCAFFOLDING)) {
            top = top.above();
        }
        return top.below();
    }

    /**
     * Calculates scaffolding's distance state from solid supports and neighboring scaffolding,
     * excluding the machine block from support checks.
     */
    private static int calculateScaffoldingDistance(Level level, BlockPos pos, BlockPos machinePos) {
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (below.is(Blocks.SCAFFOLDING)) {
            return below.getValue(net.minecraft.world.level.block.ScaffoldingBlock.DISTANCE);
        }
        if (!belowPos.equals(machinePos) && below.isSolidRender(level, belowPos)
                && below.getBlock() != Blocks.AIR) {
            return 0;
        }

        int minDistance = 7;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos adjPos = pos.relative(dir);
            if (adjPos.equals(machinePos)) {
                continue;
            }
            BlockState adjState = level.getBlockState(adjPos);
            if (adjState.is(Blocks.SCAFFOLDING)) {
                int adjDistance = adjState.getValue(net.minecraft.world.level.block.ScaffoldingBlock.DISTANCE);
                if (adjDistance < minDistance) {
                    minDistance = adjDistance;
                }
            } else if (adjState.isSolidRender(level, adjPos) && adjState.getBlock() != Blocks.AIR) {
                return 0;
            }
        }
        return Math.min(minDistance + 1, 7);
    }
}