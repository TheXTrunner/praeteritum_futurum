package com.thextrunner.praeteritum_futurum.api.forester;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/**
 * Describes how the Forester recognizes and bounds a connected tree shape.
 * Definitions should be registered during mod initialization, before Forester modules are used.
 */
public interface ForesterTreeDefinition {
    /** Returns whether the state can be part of this tree's trunk and log connectivity scan.
     *
     * @param state block state being classified
     * @return whether the state is a log for this definition
     */
    boolean isLog(BlockState state);

    /** Returns whether the state is canopy foliage included in the candidate's loot and removal.
     *
     * @param state block state being classified
     * @return whether the state is a leaf for this definition
     */
    boolean isLeaf(BlockState state);

    /**
     * Returns whether a block belongs to the tree without being part of its logs or leaves, such as a root or fruit.
     *
     * @param state block state being classified
     * @return whether the state is an additional tree part
     */
    default boolean isAdditionalTreePart(BlockState state) {
        return false;
    }

    /**
     * Returns whether the connected candidate is a tree for this definition. The position sets are immutable
     * snapshots and contain only blocks accepted by {@link #isLog(BlockState)} and {@link #isLeaf(BlockState)}.
     *
     * @param level server level containing the candidate
     * @param inputLog position where the Forester found the candidate
     * @param logs connected log positions
     * @param leaves accepted canopy leaf positions
     * @return whether the candidate satisfies this definition
     */
    boolean matchesTree(ServerLevel level, BlockPos inputLog, Set<BlockPos> logs, Set<BlockPos> leaves);

    /** Maximum absolute X and Z distance from the input log; defaults to 12 blocks.
     *
     * @return allowed horizontal scan radius in blocks
     */
    default int maximumHorizontalRadius() {
        return 12;
    }

    /** Maximum absolute Y distance from the input log; defaults to 32 blocks.
     *
     * @return allowed vertical scan distance in blocks
     */
    default int maximumVerticalDistance() {
        return 32;
    }

    /** Maximum per-axis distance from a connected log at which disconnected canopy leaves are included.
     *
     * @return leaf search radius in blocks
     */
    default int maximumLeafSearchRadius() {
        return 3;
    }

    /** Maximum number of connected log blocks accepted for a candidate; defaults to 512.
     *
     * @return maximum accepted log count
     */
    default int maximumLogBlocks() {
        return 512;
    }

    /** Maximum combined number of logs, leaves, and additional tree parts; defaults to 2048.
     *
     * @return maximum accepted total block count
     */
    default int maximumTotalBlocks() {
        return 2048;
    }
}