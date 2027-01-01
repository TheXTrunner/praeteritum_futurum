package com.thextrunner.praeteritum_futurum.blockmanipulator;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles all block breaking logic for the Block Manipulator Module.
 * <p>
 * Breaks blocks instantly (no progress tracking) and stores the block's Silk Touch loot
 * in the inventory, with special preservation for selected block-entity data.
 * <p>
 * Special handling for:
 * <ul>
 *   <li>Kelp columns — breaks the entire column and stores the correct count</li>
 *   <li>Machine Framework blocks — preserves all modules, inventory, and config data</li>
 *   <li>Shulker boxes — preserves contents via CONTAINER component</li>
 *   <li>Beehives/Bee nests — Silk Touch loot preserves bees</li>
 *   <li>Spawners and trial spawners — preserves block-entity data; budding amethyst is also collectible</li>
 *   <li>Double-height blocks (doors, tall plants) — removes both halves</li>
 *   <li>Beds — removes both head and foot parts</li>
 * </ul>
 */
public class BlockManipulatorBreakingEngine {
    /** Prevents construction of this static block-breaking utility. */
    private BlockManipulatorBreakingEngine() {
    }

    /**
     * Breaks a block in the world in the given world direction and stores it in a specific inventory slot.
     * Uses vanilla Silk Touch loot, except for the Block Manipulator's explicit pickup exceptions.
     *
     * @param level world containing the target block
     * @param machinePos position of the Machine Framework
     * @param blockEntity machine state used when preserving a Machine Framework block
     * @param itemHandler machine inventory handler receiving the drops
     * @param invSlot destination inventory slot
     * @param worldDirection direction from the machine toward the target block
     */
    public static void breakBlockInSlot(
            Level level,
            BlockPos machinePos,
            MachineFrameworkBlockEntity blockEntity,
            ItemStackHandler itemHandler,
            int invSlot,
            Direction worldDirection
    ) {
        breakBlockInSlots(level, machinePos, blockEntity, itemHandler, List.of(invSlot), -1, -1, worldDirection);
    }

    // ========================================================================
    // Target validation and loot preparation
    // ========================================================================

    /**
     * Breaks a block and distributes its Silk Touch loot across the configured inventory slots.
     * Any remainder that cannot fit is dropped at the broken block's position.
     *
     * @param level world containing the target block
     * @param machinePos position of the Machine Framework
     * @param blockEntity machine state used when preserving a Machine Framework block
     * @param itemHandler machine inventory handler receiving the drops
     * @param inventorySlots configured destination slots, in insertion-priority order
     * @param worldDirection direction from the machine toward the target block
     */
    public static void breakBlockInSlots(
            Level level,
            BlockPos machinePos,
            MachineFrameworkBlockEntity blockEntity,
            ItemStackHandler itemHandler,
            List<Integer> inventorySlots,
            Direction worldDirection
    ) {
        breakBlockInSlots(level, machinePos, blockEntity, itemHandler, inventorySlots, -1, -1, worldDirection);
    }

    /**
     * Breaks a target only if at least one configured destination route allows its block item type.
     * Filters beside the Block Manipulator or selected IO Module apply to every route; filters
     * beside a BREAK inventory determine whether that inventory can receive this block's loot.
     *
     * @param level world containing the target block
     * @param machinePos position of the Machine Framework
     * @param blockEntity machine state used when preserving a Machine Framework block
     * @param itemHandler machine inventory handler receiving the drops
     * @param inventorySlots configured destination slots, in insertion-priority order
     * @param manipulatorModuleSlot grid slot containing the Block Manipulator, or {@code -1} when unavailable
     * @param ioModuleSlot selected IO Module grid slot, or {@code -1} when there is no IO route
     * @param worldDirection direction from the machine toward the target block
     */
    public static void breakBlockInSlots(
            Level level,
            BlockPos machinePos,
            MachineFrameworkBlockEntity blockEntity,
            ItemStackHandler itemHandler,
            List<Integer> inventorySlots,
            int manipulatorModuleSlot,
            int ioModuleSlot,
            Direction worldDirection
    ) {
        if (inventorySlots.isEmpty()) {
            return;
        }

        BlockPos targetPos = machinePos.relative(worldDirection);

        // Check if there's a block to break
        BlockState targetState = level.getBlockState(targetPos);
        if (targetState.isAir() || targetState.is(Blocks.BEDROCK) || targetState.is(Blocks.BARRIER)) {
            return;
        }

        Block block = targetState.getBlock();

        // Moving pistons may be the only carrier of a pushed block entity's saved data.
        // Neither the moving block nor its temporary head is a valid manipulation target.
        if (block == Blocks.MOVING_PISTON || block == Blocks.PISTON_HEAD) {
            return;
        }

        // Skip indestructible portal frames — End Portal Frame, End Portal, and End Gateway cannot be broken in vanilla
        if (block == Blocks.END_PORTAL_FRAME || block == Blocks.END_PORTAL || block == Blocks.END_GATEWAY) {
            return;
        }

        // Skip redstone components — they belong in the Redstone Module, not the Block Manipulator
        if (block == Blocks.REDSTONE_WIRE || block == Blocks.REPEATER || block == Blocks.COMPARATOR ||
                block == Blocks.REDSTONE_TORCH || block == Blocks.LEVER || block instanceof ButtonBlock ||
                block instanceof RailBlock || block == Blocks.TRIPWIRE_HOOK || block == Blocks.TRIPWIRE) {
            return;
        }

        ItemStack targetBlockItem = block.asItem() == Items.AIR ? ItemStack.EMPTY : new ItemStack(block.asItem());
        List<Integer> allowedInventorySlots = inventorySlots.stream()
                .filter(inventorySlot -> !FilterModuleItem.isItemBlockedByFilters(
                        blockEntity, targetBlockItem, manipulatorModuleSlot, ioModuleSlot, inventorySlot))
                .toList();
        if (allowedInventorySlots.isEmpty()) {
            return;
        }

        BlockEntity blockEntityAtPos = level.getBlockEntity(targetPos);
        if (blockEntityAtPos instanceof MachineFrameworkBlockEntity targetMachine
                && !targetMachine.canBePickedUpByBlockManipulator()) {
            return;
        }
        List<ItemStack> drops = getSilkTouchDrops(level, block, targetState, targetPos, blockEntityAtPos);

        // Breaking the bottom kelp breaks the whole column, so collect one item per segment.
        if (isKelpColumnBlock(targetState) && !drops.isEmpty()) {
            int kelpCount = 1;
            BlockPos checkAbove = targetPos.above();
            while (checkAbove.getY() < level.getMaxBuildHeight()
                    && isKelpColumnBlock(level.getBlockState(checkAbove))) {
                kelpCount++;
                checkAbove = checkAbove.above();
            }
            drops.get(0).setCount(kelpCount);
        }

        // Handle block entity data preservation.
        // - Machine Framework blocks: preserve all data (modules, inventory, config) via BLOCK_ENTITY_DATA
        // - Shulker boxes: preserve contents via CONTAINER component (vanilla behavior)
        // - Beehives/Bee nests: Silk Touch loot preserves bees in their item component
        // - Spawners and trial spawners: preserve their block entity data in the item component
        // - Banners and similar blocks: rely on their vanilla loot tables to copy data components
        // All other vanilla blocks (chests, furnaces, signs, etc.) behave like normal vanilla block breaking —
        // they drop their contents as item entities and save only the block itself without data.
        if (blockEntityAtPos instanceof MachineFrameworkBlockEntity machineBe) {
            // Use the same block-entity item data as Yool pickup; orientation comes from the placer.
            for (ItemStack dropStack : drops) {
                if (dropStack.getItem() == block.asItem()) {
                    machineBe.saveToItem(dropStack, level.registryAccess());
                    break;
                }
            }

            // Clear the machine framework's inventory to prevent drops when the block is destroyed
            ItemStackHandler moduleHandler = machineBe.getModuleHandler();
            for (int i = 0; i < moduleHandler.getSlots(); i++) {
                moduleHandler.setStackInSlot(i, ItemStack.EMPTY);
            }
            ItemStackHandler invHandler = machineBe.getInventoryHandler();
            for (int i = 0; i < invHandler.getSlots(); i++) {
                invHandler.setStackInSlot(i, ItemStack.EMPTY);
            }
            machineBe.setChanged();
        } else if (blockEntityAtPos != null) {
            // Check if this is a shulker box (preserves contents via CONTAINER component)
            if (block instanceof net.minecraft.world.level.block.ShulkerBoxBlock) {
                IItemHandler itemHandlerCap =
                        level.getCapability(Capabilities.ItemHandler.BLOCK, targetPos, null);
                if (itemHandlerCap != null) {
                    List<ItemStack> inventoryStacks = new ArrayList<>(itemHandlerCap.getSlots());
                    for (int i = 0; i < itemHandlerCap.getSlots(); i++) {
                        inventoryStacks.add(itemHandlerCap.getStackInSlot(i).copy());
                    }
                    int nonEmptyCount = 0;
                    for (ItemStack s : inventoryStacks) {
                        if (!s.isEmpty()) nonEmptyCount++;
                    }
                    if (nonEmptyCount > 0) {
                        for (ItemStack dropStack : drops) {
                            if (dropStack.getItem() == block.asItem()) {
                                dropStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inventoryStacks));
                                break;
                            }
                        }
                        // Clear the shulker box inventory to prevent drops when destroyed
                        for (int i = 0; i < itemHandlerCap.getSlots(); i++) {
                            itemHandlerCap.extractItem(i, itemHandlerCap.getStackInSlot(i).getCount(), false);
                        }
                    }
                }
            } else if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
                for (ItemStack dropStack : drops) {
                    if (dropStack.getItem() == block.asItem()) {
                        blockEntityAtPos.saveToItem(dropStack, level.registryAccess());
                        break;
                    }
                }
            }
        }

        // Route each loot stack through the configured pool, then drop any remainder nearby.
        for (ItemStack dropStack : drops) {
            if (dropStack.isEmpty()) continue;

            ItemStack remainder = dropStack.copy();
            for (int inventorySlot : allowedInventorySlots) {
                if (remainder.isEmpty()) {
                    break;
                }
                remainder = itemHandler.insertItem(inventorySlot, remainder, false);
            }
            if (!remainder.isEmpty()) {
                // All configured inventory slots are full — drop the remainder in the world.
                net.minecraft.world.entity.item.ItemEntity itemEntity = new net.minecraft.world.entity.item.ItemEntity(
                        level, targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5, remainder
                );
                level.addFreshEntity(itemEntity);
            }
        }

        // Remove paired structures and then the target without asking vanilla to drop loot again.
        // Destroy the block instantly (drop=false means no block item drop)
        // For vanilla block entities, their contents are dropped as item entities by destroyBlock.
        // For machine frameworks, the inventory was already cleared above to prevent drops.
        // If this is a double-height block (doors, tall plants), also remove the other half
        if (targetState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            DoubleBlockHalf half = targetState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            BlockPos otherPos = half == DoubleBlockHalf.LOWER ? targetPos.above() : targetPos.below();
            BlockState otherState = level.getBlockState(otherPos);
            if (otherState.is(targetState.getBlock())) {
                level.destroyBlock(otherPos, false);
            }
        }

        boolean bedPairRemoved = false;

        // Remove both bed halves before notifying neighbors so the surviving head cannot drop a second item.
        if (targetState.hasProperty(BlockStateProperties.BED_PART) && targetState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            net.minecraft.world.level.block.state.properties.BedPart part = targetState.getValue(BlockStateProperties.BED_PART);
            Direction facing = targetState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            BlockPos otherPos = part == net.minecraft.world.level.block.state.properties.BedPart.FOOT
                    ? targetPos.relative(facing)
                    : targetPos.relative(facing.getOpposite());
            BlockState otherState = level.getBlockState(otherPos);
            if (otherState.is(block)) {
                int removalFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
                level.setBlock(targetPos, Blocks.AIR.defaultBlockState(), removalFlags);
                level.setBlock(otherPos, Blocks.AIR.defaultBlockState(), removalFlags);
                level.updateNeighborsAt(otherPos, block);
                level.updateNeighborsAt(targetPos, block);
                bedPairRemoved = true;
            }
        }

        // If this is kelp, also remove the entire column above (vanilla behavior:
        // breaking the bottom kelp breaks the whole column)
        if (isKelpColumnBlock(targetState)) {
            BlockPos checkAbove = targetPos.above();
            while (checkAbove.getY() < level.getMaxBuildHeight()
                    && isKelpColumnBlock(level.getBlockState(checkAbove))) {
                level.destroyBlock(checkAbove, false);
                checkAbove = checkAbove.above();
            }
        }

        if (!bedPairRemoved) {
            level.destroyBlock(targetPos, false);
        }
    }

    /** Returns whether the state is either the kelp base or one of its plant segments. */
    private static boolean isKelpColumnBlock(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.KelpBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.KelpPlantBlock;
    }

    /**
     * Gets the block's Silk Touch loot-table result, except for the explicit collectible
     * exceptions that vanilla normally prevents from dropping as items.
     */
    private static List<ItemStack> getSilkTouchDrops(Level level, Block block, BlockState state,
                                                      BlockPos pos, BlockEntity blockEntity) {
        if (block == Blocks.BUDDING_AMETHYST || block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
            ItemStack specialPickup = new ItemStack(block.asItem());
            return specialPickup.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(specialPickup));
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return new ArrayList<>();
        }

        ItemStack silkTouchTool = new ItemStack(Items.DIAMOND_PICKAXE);
        silkTouchTool.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SILK_TOUCH).orElseThrow(), 1);
        return new ArrayList<>(block.getDrops(state, serverLevel, pos, blockEntity, null, silkTouchTool));
    }
}
