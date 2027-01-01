package com.thextrunner.praeteritum_futurum.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Uses the vanilla fishing loot table and FishingHook's 1.21.1 open-water test. */
public final class FishingLootEngine {
    /** Horizontal distance searched from a Fishing Module for a source-water target. */
    public static final int TARGET_RANGE = 8;
    private static final int TICKS_PER_SECOND = 20;

    /** Prevents construction of this stateless fishing utility. */
    private FishingLootEngine() {}

    /** Loot and rod modifiers calculated for one fishing attempt.
     *
     * @param items generated catch stacks
     * @param openWater whether the target area passed the open-water check
     * @param luckBonus effective fishing luck used by the loot context
     * @param lureReduction fishing wait reduction from the rod
     */
    public record Catch(List<ItemStack> items, boolean openWater, int luckBonus, float lureReduction) {}

    /** Finds the nearest valid source-water target, preferring targets that pass the open-water check.
     *
     * @param level server level to search
     * @param origin position from which target distance is measured
     * @return nearest open-water target, or the nearest eligible water block if none pass, or {@code null}
     */
    public static BlockPos findWaterTarget(ServerLevel level, BlockPos origin) {
        return findWaterTarget(level, origin, Set.of());
    }

    /** Finds the nearest unclaimed source-water target that passes the open-water check when possible.
     *
     * @param level server level to search
     * @param origin position from which target distance is measured
     * @param excludedTargets water positions that are already claimed
     * @return nearest unclaimed open-water target, or the nearest eligible water block if none pass, or {@code null}
     */
    public static BlockPos findWaterTarget(ServerLevel level, BlockPos origin, Set<BlockPos> excludedTargets) {
        List<BlockPos> candidates = new ArrayList<>();
        for (int y = -2; y <= 2; y++) {
            for (int z = -TARGET_RANGE; z <= TARGET_RANGE; z++) {
                for (int x = -TARGET_RANGE; x <= TARGET_RANGE; x++) {
                    BlockPos candidate = origin.offset(x, y, z);
                    if (excludedTargets.contains(candidate) || !level.hasChunkAt(candidate)
                            || !isFishingWater(level, candidate)) continue;
                    candidates.add(candidate);
                }
            }
        }
        Vec3 originCenter = Vec3.atCenterOf(origin);
        candidates.sort(Comparator.comparingDouble(candidate -> candidate.distToCenterSqr(originCenter)));
        for (BlockPos candidate : candidates) {
            if (isOpenWater(level, candidate)) return candidate;
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    /** Applies the fishing enchantment's wait reduction, which is expressed in seconds, to a tick cooldown.
     *
     * @param baseWaitTicks randomly selected base cooldown in game ticks
     * @param lureReductionSeconds reduction reported by the fishing enchantment helper
     * @param minimumWaitTicks minimum cooldown retained by the module
     * @return cooldown after converting the reduction to ticks and applying the minimum
     */
    public static int calculateCatchCooldownTicks(int baseWaitTicks, float lureReductionSeconds,
                                                  int minimumWaitTicks) {
        int lureReductionTicks = Math.round(lureReductionSeconds * TICKS_PER_SECOND);
        return Math.max(minimumWaitTicks, baseWaitTicks - lureReductionTicks);
    }

    /** Checks whether a block is source water with air or a lily pad directly above it.
     *
     * @param level server level containing the candidate
     * @param pos candidate water position
     * @return whether the position is eligible for Fishing Module targeting
     */
    public static boolean isFishingWater(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.is(FluidTags.WATER) || !fluid.isSource()) return false;
        BlockState surface = level.getBlockState(pos.above());
        return surface.isAir() || surface.is(Blocks.LILY_PAD);
    }

    /** Evaluates the bounded volume around a bobber using the engine's layer classifications.
     * Each 5-by-5 layer from one block below through two blocks above must be uniformly source water
     * or uniformly air/lily pads; the layers may progress from water to above-water, but not back.
     *
     * @param level level containing the bobber area
     * @param bobberPos position used as the center of the open-water volume
     * @return whether the volume satisfies the fishing open-water rules
     */
    public static boolean isOpenWater(Level level, BlockPos bobberPos) {
        OpenWaterType previous = OpenWaterType.INVALID;
        for (int y = -1; y <= 2; y++) {
            OpenWaterType current = getOpenWaterTypeForArea(level,
                    bobberPos.offset(-2, y, -2), bobberPos.offset(2, y, 2));
            if (current == OpenWaterType.INVALID
                    || current == OpenWaterType.ABOVE_WATER && previous == OpenWaterType.INVALID
                    || current == OpenWaterType.INSIDE_WATER && previous == OpenWaterType.ABOVE_WATER) {
                return false;
            }
            previous = current;
        }
        return true;
    }

    /** Builds vanilla fishing loot parameters and rolls the vanilla fishing loot table.
     *
     * @param level server level providing the loot table and registries
     * @param rod fishing rod whose enchantments affect the loot roll
     * @param bobberPos position used for the fishing origin and open-water check
     * @return generated catch stacks and the calculated fishing modifiers
     */
    public static Catch rollCatch(ServerLevel level, ItemStack rod, BlockPos bobberPos) {
        boolean openWater = isOpenWater(level, bobberPos);
        Vec3 origin = Vec3.atCenterOf(bobberPos);
        FishingHook lootHook = new FishingHook(net.minecraft.world.entity.EntityType.FISHING_BOBBER, level) {
            /** Supplies the module's precomputed open-water result to fishing enchantment and loot logic. */
            @Override
            public boolean isOpenWaterFishing() {
                return openWater;
            }
        };
        lootHook.setPos(origin);
        int luckBonus = EnchantmentHelper.getFishingLuckBonus(level, rod, lootHook);
        float lureReduction = EnchantmentHelper.getFishingTimeReduction(level, rod, lootHook);
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, rod)
                .withParameter(LootContextParams.THIS_ENTITY, lootHook)
                .withLuck(luckBonus)
                .create(LootContextParamSets.FISHING);
        List<ItemStack> items = level.getServer().reloadableRegistries()
                .getLootTable(BuiltInLootTables.FISHING).getRandomItems(params);
        return new Catch(items, openWater, luckBonus, lureReduction);
    }

    /** Classifies a rectangular layer as uniformly above water, inside water, or invalid. */
    private static OpenWaterType getOpenWaterTypeForArea(Level level, BlockPos min, BlockPos max) {
        OpenWaterType areaType = null;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            OpenWaterType blockType = getOpenWaterTypeForBlock(level, pos);
            if (areaType == null) {
                areaType = blockType;
            } else if (areaType != blockType) {
                return OpenWaterType.INVALID;
            }
        }
        return areaType == null ? OpenWaterType.INVALID : areaType;
    }

    /** Classifies one block for the fishing open-water volume check. */
    private static OpenWaterType getOpenWaterTypeForBlock(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.LILY_PAD)) return OpenWaterType.ABOVE_WATER;
        FluidState fluid = state.getFluidState();
        if (fluid.is(FluidTags.WATER) && fluid.isSource()
                && state.getCollisionShape(level, pos).isEmpty()) {
            return OpenWaterType.INSIDE_WATER;
        }
        return OpenWaterType.INVALID;
    }

    private enum OpenWaterType {
        ABOVE_WATER,
        INSIDE_WATER,
        INVALID
    }
}