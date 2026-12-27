package com.thextrunner.praeteritum_futurum.forester;

import com.thextrunner.praeteritum_futurum.api.forester.ForesterTreeDefinition;
import com.thextrunner.praeteritum_futurum.api.forester.ForesterTreeRegistry;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import java.util.*;

/** Recognizes bounded tree candidates and harvests their ordinary drops into a persistent item buffer. */
public final class ForesterHarvestEngine {
    public static final int OUTPUT_BUFFER_SIZE = 27;
    private static final int MAX_FEEDBACK_PARTICLE_BLOCKS = 64;

    static {
        ForesterTreeRegistry.register(ResourceLocation.fromNamespaceAndPath(
                "praeteritum_futurum", "vanilla_tree"), new VanillaTreeDefinition());
    }

    private ForesterHarvestEngine() {
    }

    /**
     * Harvests a recognized tree candidate using ordinary block loot. The world is left unchanged if the
     * candidate does not match a registered definition, the output buffer is occupied, or it cannot fit every drop.
     */
    public static boolean harvestTree(ServerLevel level, BlockPos root, ItemStackHandler outputBuffer) {
        if (!isBufferEmpty(outputBuffer)) return false;

        BlockState rootState = level.getBlockState(root);
        for (ForesterTreeDefinition definition : ForesterTreeRegistry.getDefinitions()) {
            if (!definition.isLog(rootState)) continue;

            TreeBlocks tree = findTreeBlocks(level, root, definition);
            if (tree == null || tree.logs().isEmpty()
                    || !definition.matchesTree(level, root.immutable(),
                    Collections.unmodifiableSet(tree.logs().keySet()),
                    Collections.unmodifiableSet(tree.leaves().keySet()))) {
                continue;
            }

            Map<BlockPos, BlockState> allTreeBlocks = new LinkedHashMap<>();
            tree.additionalParts().forEach((pos, state) -> {
                if (state.is(Blocks.MOSS_CARPET)) allTreeBlocks.put(pos, state);
            });
            tree.additionalParts().forEach((pos, state) -> {
                if (!state.is(Blocks.MOSS_CARPET)) allTreeBlocks.put(pos, state);
            });
            allTreeBlocks.putAll(tree.logs());
            allTreeBlocks.putAll(tree.leaves());
            ItemStackHandler stagedDrops = new ItemStackHandler(OUTPUT_BUFFER_SIZE);
            for (Map.Entry<BlockPos, BlockState> entry : allTreeBlocks.entrySet()) {
                BlockPos blockPos = entry.getKey();
                BlockState blockState = entry.getValue();
                for (ItemStack drop : blockState.getBlock().getDrops(
                        blockState, level, blockPos, level.getBlockEntity(blockPos), null, ItemStack.EMPTY)) {
                    ItemStack remainder = drop.copy();
                    for (int slot = 0; slot < stagedDrops.getSlots() && !remainder.isEmpty(); slot++) {
                        remainder = stagedDrops.insertItem(slot, remainder, false);
                    }
                    if (!remainder.isEmpty()) return false;
                }
            }

            List<BlockPos> removedBlocks = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> entry : allTreeBlocks.entrySet()) {
                BlockPos blockPos = entry.getKey();
                if (!level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 3)) {
                    for (int i = removedBlocks.size() - 1; i >= 0; i--) {
                        BlockPos removedPos = removedBlocks.get(i);
                        level.setBlock(removedPos, allTreeBlocks.get(removedPos), 3);
                    }
                    return false;
                }
                removedBlocks.add(blockPos);
            }

            playHarvestFeedback(level, root, rootState, allTreeBlocks);
            for (int slot = 0; slot < stagedDrops.getSlots(); slot++) {
                ItemStack drop = stagedDrops.getStackInSlot(slot);
                if (!drop.isEmpty()) outputBuffer.setStackInSlot(slot, drop.copy());
            }
            return true;
        }
        return false;
    }

    private static void playHarvestFeedback(ServerLevel level, BlockPos root, BlockState rootState,
                                             Map<BlockPos, BlockState> treeBlocks) {
        int particleStride = Math.max(1,
                (treeBlocks.size() + MAX_FEEDBACK_PARTICLE_BLOCKS - 1) / MAX_FEEDBACK_PARTICLE_BLOCKS);
        int blockIndex = 0;
        for (Map.Entry<BlockPos, BlockState> entry : treeBlocks.entrySet()) {
            if (blockIndex++ % particleStride != 0) continue;

            BlockPos pos = entry.getKey();
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, entry.getValue()),
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    6, 0.25D, 0.25D, 0.25D, 0.05D);
        }

        SoundType soundType = rootState.getSoundType();
        ModuleSoundHelper.play(level, root, soundType.getBreakSound(), SoundSource.BLOCKS,
                soundType.getVolume(), soundType.getPitch());
    }

    private static TreeBlocks findTreeBlocks(ServerLevel level, BlockPos root,
                                             ForesterTreeDefinition definition) {
        Map<BlockPos, BlockState> logs = new LinkedHashMap<>();
        Set<BlockPos> logPositions = new LinkedHashSet<>();
        ArrayDeque<BlockPos> logQueue = new ArrayDeque<>();
        BlockPos immutableRoot = root.immutable();
        logs.put(immutableRoot, level.getBlockState(immutableRoot));
        logPositions.add(immutableRoot);
        logQueue.add(immutableRoot);

        while (!logQueue.isEmpty()) {
            BlockPos current = logQueue.removeFirst();
            for (int xOffset = -1; xOffset <= 1; xOffset++) {
                for (int yOffset = -1; yOffset <= 1; yOffset++) {
                    for (int zOffset = -1; zOffset <= 1; zOffset++) {
                        if (xOffset == 0 && yOffset == 0 && zOffset == 0) continue;

                        BlockPos neighbor = current.offset(xOffset, yOffset, zOffset).immutable();
                        if (logPositions.contains(neighbor)) continue;

                        if (!isWithinBounds(neighbor, root, definition)) {
                            if (!level.hasChunkAt(neighbor)) return null;
                            if (definition.isLog(level.getBlockState(neighbor))) return null;
                            continue;
                        }
                        if (!level.hasChunkAt(neighbor)) return null;

                        BlockState neighborState = level.getBlockState(neighbor);
                        if (!definition.isLog(neighborState)) continue;
                        if (logPositions.size() >= definition.maximumLogBlocks()) return null;

                        logPositions.add(neighbor);
                        logs.put(neighbor, neighborState);
                        logQueue.addLast(neighbor);
                    }
                }
            }
        }

        Set<BlockPos> leafPositions = new LinkedHashSet<>();
        Map<BlockPos, BlockState> leaves = new LinkedHashMap<>();
        ArrayDeque<BlockPos> leafQueue = new ArrayDeque<>();
        for (BlockPos logPos : logPositions) {
            if (!addAdjacentLeaves(level, logPos, root, definition,
                    logs, leaves, leafPositions, leafQueue)) return null;
            if (!addNearbyLeaves(level, logPos, root, definition,
                    logs, leaves, leafPositions, leafQueue)) return null;
        }

        while (!leafQueue.isEmpty()) {
            BlockPos current = leafQueue.removeFirst();
            if (!addAdjacentLeaves(level, current, root, definition,
                    logs, leaves, leafPositions, leafQueue)) return null;
        }

        Map<BlockPos, BlockState> additionalParts = findAdditionalTreeParts(
                level, root, definition, logs, leaves);
        if (additionalParts == null) return null;
        return new TreeBlocks(logs, leaves, additionalParts);
    }

    private static Map<BlockPos, BlockState> findAdditionalTreeParts(ServerLevel level, BlockPos target,
                                                                      ForesterTreeDefinition definition,
                                                                      Map<BlockPos, BlockState> logs,
                                                                      Map<BlockPos, BlockState> leaves) {
        Map<BlockPos, BlockState> additionalParts = new LinkedHashMap<>();
        Set<BlockPos> checkedPositions = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.addAll(logs.keySet());
        queue.addAll(leaves.keySet());

        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            for (int xOffset = -1; xOffset <= 1; xOffset++) {
                for (int yOffset = -1; yOffset <= 1; yOffset++) {
                    for (int zOffset = -1; zOffset <= 1; zOffset++) {
                        if (xOffset == 0 && yOffset == 0 && zOffset == 0) continue;

                        BlockPos neighbor = current.offset(xOffset, yOffset, zOffset).immutable();
                        if (logs.containsKey(neighbor) || leaves.containsKey(neighbor)
                                || additionalParts.containsKey(neighbor) || !checkedPositions.add(neighbor)) {
                            continue;
                        }
                        if (!isWithinBounds(neighbor, target, definition)) {
                            if (!level.hasChunkAt(neighbor)) return null;
                            if (isAdditionalTreePart(level, neighbor, level.getBlockState(neighbor), definition)) {
                                return null;
                            }
                            continue;
                        }
                        if (!level.hasChunkAt(neighbor)) return null;

                        BlockState neighborState = level.getBlockState(neighbor);
                        if (!isAdditionalTreePart(level, neighbor, neighborState, definition)) continue;
                        if (logs.size() + leaves.size() + additionalParts.size()
                                >= definition.maximumTotalBlocks()) return null;

                        additionalParts.put(neighbor, neighborState);
                        queue.addLast(neighbor);
                    }
                }
            }
        }
        return additionalParts;
    }

    private static boolean isAdditionalTreePart(ServerLevel level, BlockPos pos, BlockState state,
                                                ForesterTreeDefinition definition) {
        if (definition.isAdditionalTreePart(state)) return true;
        if (!state.is(Blocks.MOSS_CARPET) || !level.hasChunkAt(pos.below())) return false;

        BlockState supportState = level.getBlockState(pos.below());
        return supportState.is(Blocks.MANGROVE_ROOTS) || supportState.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    private static boolean addAdjacentLeaves(ServerLevel level, BlockPos current, BlockPos target,
                                             ForesterTreeDefinition definition, Map<BlockPos, BlockState> logs,
                                             Map<BlockPos, BlockState> leaves, Set<BlockPos> leafPositions,
                                             ArrayDeque<BlockPos> leafQueue) {
        for (int xOffset = -1; xOffset <= 1; xOffset++) {
            for (int yOffset = -1; yOffset <= 1; yOffset++) {
                for (int zOffset = -1; zOffset <= 1; zOffset++) {
                    if (xOffset == 0 && yOffset == 0 && zOffset == 0) continue;
                    if (!addLeaf(level, current.offset(xOffset, yOffset, zOffset).immutable(), target,
                            definition, logs, leaves, leafPositions, leafQueue)) return false;
                }
            }
        }
        return true;
    }

    private static boolean addNearbyLeaves(ServerLevel level, BlockPos log, BlockPos target,
                                           ForesterTreeDefinition definition, Map<BlockPos, BlockState> logs,
                                           Map<BlockPos, BlockState> leaves, Set<BlockPos> leafPositions,
                                           ArrayDeque<BlockPos> leafQueue) {
        int radius = definition.maximumLeafSearchRadius();
        for (int xOffset = -radius; xOffset <= radius; xOffset++) {
            for (int yOffset = -radius; yOffset <= radius; yOffset++) {
                for (int zOffset = -radius; zOffset <= radius; zOffset++) {
                    if (xOffset == 0 && yOffset == 0 && zOffset == 0) continue;
                    if (!addLeaf(level, log.offset(xOffset, yOffset, zOffset).immutable(), target,
                            definition, logs, leaves, leafPositions, leafQueue)) return false;
                }
            }
        }
        return true;
    }

    private static boolean addLeaf(ServerLevel level, BlockPos pos, BlockPos target,
                                   ForesterTreeDefinition definition, Map<BlockPos, BlockState> logs,
                                   Map<BlockPos, BlockState> leaves, Set<BlockPos> leafPositions,
                                   ArrayDeque<BlockPos> leafQueue) {
        if (leafPositions.contains(pos) || logs.containsKey(pos)) return true;
        if (!isWithinBounds(pos, target, definition)) {
            if (!level.hasChunkAt(pos)) return false;
            return !definition.isLeaf(level.getBlockState(pos));
        }
        if (!level.hasChunkAt(pos)) return false;

        BlockState state = level.getBlockState(pos);
        if (!definition.isLeaf(state)) return true;
        if (logs.size() + leaves.size() >= definition.maximumTotalBlocks()) return false;

        leafPositions.add(pos);
        leaves.put(pos, state);
        leafQueue.addLast(pos);
        return true;
    }

    private static boolean isWithinBounds(BlockPos pos, BlockPos target, ForesterTreeDefinition definition) {
        return Math.abs(pos.getX() - target.getX()) <= definition.maximumHorizontalRadius()
                && Math.abs(pos.getZ() - target.getZ()) <= definition.maximumHorizontalRadius()
                && Math.abs(pos.getY() - target.getY()) <= definition.maximumVerticalDistance();
    }

    private record TreeBlocks(Map<BlockPos, BlockState> logs, Map<BlockPos, BlockState> leaves,
                              Map<BlockPos, BlockState> additionalParts) {
    }

    private static final class VanillaTreeDefinition implements ForesterTreeDefinition {
        @Override
        public boolean isLog(BlockState state) {
            return state.is(BlockTags.LOGS);
        }

        @Override
        public boolean isLeaf(BlockState state) {
            return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT)
                    && !state.getValue(LeavesBlock.PERSISTENT);
        }

        @Override
        public boolean isAdditionalTreePart(BlockState state) {
            return state.is(Blocks.MANGROVE_ROOTS) || state.is(Blocks.MUDDY_MANGROVE_ROOTS)
                    || state.is(Blocks.MANGROVE_PROPAGULE)
                    && state.getValue(MangrovePropaguleBlock.HANGING);
        }

        @Override
        public boolean matchesTree(ServerLevel level, BlockPos inputLog,
                                   Set<BlockPos> logs, Set<BlockPos> leaves) {
            if (leaves.size() < 3) return false;

            int lowestLogY = logs.stream().mapToInt(BlockPos::getY).min().orElse(Integer.MAX_VALUE);
            int highestLogY = logs.stream().mapToInt(BlockPos::getY).max().orElse(Integer.MIN_VALUE);
            boolean hasRootedTrunk = false;
            for (BlockPos log : logs) {
                if (log.getY() != lowestLogY || logs.contains(log.below())
                        || !level.hasChunkAt(log.below())) continue;

                BlockState trunkState = level.getBlockState(log);
                BlockState supportState = level.getBlockState(log.below());
                boolean supportedBySoil = supportState.is(BlockTags.DIRT);
                boolean mangroveSupportedByRoots = trunkState.is(Blocks.MANGROVE_LOG)
                        && (supportState.is(Blocks.MANGROVE_ROOTS)
                        || supportState.is(Blocks.MUDDY_MANGROVE_ROOTS));
                if (!supportedBySoil && !mangroveSupportedByRoots) continue;

                if (highestLogY - log.getY() >= 2) {
                    hasRootedTrunk = true;
                    break;
                }
            }
            if (!hasRootedTrunk) return false;

            Set<BlockPos> canopyColumns = new HashSet<>();
            int canopyLeaves = 0;
            for (BlockPos leaf : leaves) {
                if (leaf.getY() < lowestLogY + 2 || leaf.getY() < highestLogY - 4) continue;
                canopyLeaves++;
                canopyColumns.add(new BlockPos(leaf.getX(), 0, leaf.getZ()));
            }
            return canopyLeaves >= 3 && canopyColumns.size() >= 3;
        }
    }

    private static boolean isBufferEmpty(ItemStackHandler buffer) {
        for (int slot = 0; slot < buffer.getSlots(); slot++) {
            if (!buffer.getStackInSlot(slot).isEmpty()) return false;
        }
        return true;
    }
}