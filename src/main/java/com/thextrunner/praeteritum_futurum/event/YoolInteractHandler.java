package com.thextrunner.praeteritum_futurum.event;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Event handler for Yool (wrench) right-click interactions.
 * <p>
 * Listens for player right-click events and rotates directional blocks when
 * the player is holding a Yool. Supports two modes:
 * <ul>
 *   <li>Hoppers: cycles through all facing directions (including up/down)</li>
 *   <li>Other directional blocks: rotates 90° counterclockwise horizontally</li>
 * </ul>
 * <p>
 * Machine Framework blocks are skipped to preserve their menu interaction.
 * The rotation feature for general blocks can be disabled via config.
 */
@EventBusSubscriber(modid = PraeteritumFuturumMod.MODID)
public class YoolInteractHandler {

    /** Creates the Yool interaction event subscriber. */
    public YoolInteractHandler() {
    }

    /**
     * Handles right-clicking blocks while holding a Yool.
     * <p>
     * Rotates the targeted block's facing direction. For hoppers, cycles through
     * all 6 directions. For other directional blocks, rotates 90° counterclockwise.
     * Runs on both client and server, but only modifies the world on the server.
     *
     * @param event right-click event containing the player, hand, and targeted block
     */
    @SuppressWarnings("deprecation")
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack stack = player.getItemInHand(event.getHand());

        if (stack.is(ModItems.YOOL.get())) {
            Level level = event.getLevel();
            BlockPos pos = event.getPos();
            BlockState state = level.getBlockState(pos);

            // Skips machine frameworks to preserve menu interaction behavior
            if (state.getBlock() instanceof MachineFrameworkBlock) {
                return;
            }

            // Cycles hopper states to support downward and horizontal facings
            if (state.is(Blocks.HOPPER)) {
                if (!level.isClientSide()) {
                    BlockState newState = findNextSurvivableState(level, pos, state, true);
                    if (newState != null && setBlockStateIfSurvivable(level, pos, newState)) {
                        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS,
                                0.5F, 1.0F);
                    }
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }

            // Rotates general directional blocks counterclockwise
            // This feature can be disabled via config: Config.General.ENABLE_YOOL_ROTATION
            if (state.hasProperty(BlockStateProperties.FACING) || state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                // Check whether Yool rotation is enabled in the config.
                if (!Config.isYoolRotationEnabled()) {
                    return;
                }
                if (!level.isClientSide()) {
                    if (isPartOfPairedStructure(state)) {
                        event.setCanceled(true);
                        event.setCancellationResult(InteractionResult.SUCCESS);
                        return;
                    }
                    BlockState newState = findNextSurvivableState(level, pos, state, false);
                    if (newState != null && setBlockStateIfSurvivable(level, pos, newState)) {
                        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS,
                                0.5F, 1.0F);
                    }
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        }
    }

    /** Checks whether the state belongs to a paired block or a piston structure that must rotate atomically.
     *
     * @param state block state being considered for rotation
     * @return whether the block is a paired chest, bed/door, piston head/moving piston, or extended piston
     */
    private static boolean isPartOfPairedStructure(BlockState state) {
        if (state.is(Blocks.PISTON_HEAD) || state.is(Blocks.MOVING_PISTON)) {
            return true;
        }
        if (state.getBlock() instanceof ChestBlock) {
            return state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
        }
        if (state.getBlock() instanceof BedBlock || state.getBlock() instanceof DoorBlock) {
            return true;
        }
        return state.getBlock() instanceof PistonBaseBlock
                && state.getValue(PistonBaseBlock.EXTENDED);
    }

    /** Searches cyclically for the next supported orientation of a directional block.
     *
     * @param level world containing the block
     * @param pos block position
     * @param state current block state
     * @param cycleHopperFacings whether to cycle hopper facing values instead of horizontal rotation
     * @return next distinct state that can survive at the position, or {@code null} if none exists
     */
    private static BlockState findNextSurvivableState(Level level, BlockPos pos, BlockState state,
                                                       boolean cycleHopperFacings) {
        int orientationsToCheck = cycleHopperFacings
                ? HopperBlock.FACING.getPossibleValues().size() - 1
                : 3;
        BlockState candidate = state;
        for (int i = 0; i < orientationsToCheck; i++) {
            candidate = cycleHopperFacings
                    ? candidate.cycle(HopperBlock.FACING)
                    : candidate.rotate(Rotation.COUNTERCLOCKWISE_90);
            if (!candidate.equals(state) && candidate.canSurvive(level, pos)) {
                return candidate;
            }
        }
        return null;
    }

    /** Places a candidate state only when its support requirements are satisfied.
     *
     * @param level world containing the block
     * @param pos target block position
     * @param newState candidate state to place
     * @return whether the state survived and was placed
     */
    private static boolean setBlockStateIfSurvivable(Level level, BlockPos pos, BlockState newState) {
        if (!newState.canSurvive(level, pos)) {
            return false;
        }

        level.setBlock(pos, newState, 3);
        return true;
    }
}