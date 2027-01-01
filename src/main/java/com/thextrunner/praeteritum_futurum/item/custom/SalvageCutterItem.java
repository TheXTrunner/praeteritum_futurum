package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.ModTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

/**
 * Salvage Cutter — a custom tool specialized for mining salvage blocks.
 * <p>
 * Provides increased mining speed (1.8x) on blocks tagged with salvage_blocks
 * and is recognized as the correct tool for dropping them. Takes 1 durability
 * damage per block mined.
 */
public class SalvageCutterItem extends Item {
    /**
     * Constructs the Salvage Cutter with the given properties.
     *
     * @param properties The item properties (typically with durability)
     */
    public SalvageCutterItem(Properties properties) {
        super(properties);
    }

    /** Returns whether the cutter is the correct tool for a tagged salvage block.
     *
     * @param stack cutter stack being checked
     * @param state block state being mined
     * @return whether the block belongs to the salvage-block tag
     */
    @Override
    public boolean isCorrectToolForDrops(@NotNull ItemStack stack, BlockState state) {
        return state.is(ModTags.Blocks.SALVAGE_BLOCKS);
    }

    /** Returns increased mining speed for salvage blocks and the normal item speed otherwise.
     *
     * @param stack cutter stack used for mining
     * @param state block state being mined
     * @return {@code 1.8F} for tagged salvage blocks, or {@code 1.0F} otherwise
     */
    @Override
    public float getDestroySpeed(@NotNull ItemStack stack, BlockState state) {
        if (state.is(ModTags.Blocks.SALVAGE_BLOCKS)) {
            return 1.8f;
        }
        return 1.0f;
    }

    /** Damages the cutter once on the server when a non-instantly-broken block is mined.
     *
     * @param stack cutter stack being used
     * @param level world where mining occurred
     * @param state block state that was mined
     * @param pos position of the mined block
     * @param miningEntity entity that mined the block
     * @return always {@code true}, indicating the mining action was handled
     */
    @Override
    public boolean mineBlock(@NotNull ItemStack stack, @NotNull net.minecraft.world.level.Level level, @NotNull BlockState state, @NotNull net.minecraft.core.BlockPos pos, @NotNull net.minecraft.world.entity.LivingEntity miningEntity) {
        if (!level.isClientSide && state.getDestroySpeed(level, pos) != 0.0F) {
            stack.hurtAndBreak(1, miningEntity, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        }
        return true;
    }
}