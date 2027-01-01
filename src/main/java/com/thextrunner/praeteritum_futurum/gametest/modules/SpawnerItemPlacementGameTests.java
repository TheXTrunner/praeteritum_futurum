package com.thextrunner.praeteritum_futurum.gametest.modules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for placing Spawner and Trial Spawner items with saved block-entity data. */
@PrefixGameTestTemplate(false)
public class SpawnerItemPlacementGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the spawner item placement GameTest suite. */
    public SpawnerItemPlacementGameTests() {
    }

    /** Checks a Survival player can place a Spawner item and restore its saved data.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void survivalPlayerCanPlaceSpawnerWithStoredData(GameTestHelper helper) {
        assertSurvivalPlacementPreservesData(helper, Blocks.SPAWNER);
    }

    /** Checks a Survival player can place a Trial Spawner item and restore its saved data.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void survivalPlayerCanPlaceTrialSpawnerWithStoredData(GameTestHelper helper) {
        assertSurvivalPlacementPreservesData(helper, Blocks.TRIAL_SPAWNER);
    }

    /** Places a configured spawner item as a Survival player and verifies its data and consumption.
     *
     * @param helper GameTest fixture and assertion context
     * @param block spawner block type used to create the item and expected result
     */
    private static void assertSurvivalPlacementPreservesData(GameTestHelper helper, Block block) {
        var level = helper.getLevel();
        BlockPos sourcePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos supportPos = helper.absolutePos(new BlockPos(4, 1, 1));
        BlockPos targetPos = supportPos.above();
        level.setBlock(sourcePos, block.defaultBlockState(), 3);
        level.setBlock(supportPos, Blocks.STONE.defaultBlockState(), 3);

        BlockEntity sourceBlockEntity = level.getBlockEntity(sourcePos);
        if (sourceBlockEntity instanceof SpawnerBlockEntity spawner) {
            spawner.getSpawner().setEntityId(EntityType.ZOMBIE, level, level.getRandom(), sourcePos);
        } else if (sourceBlockEntity instanceof TrialSpawnerBlockEntity trialSpawner) {
            trialSpawner.setEntityId(EntityType.ZOMBIE, level.getRandom());
        } else {
            helper.fail("Expected a spawner block entity for " + block);
            return;
        }

        CompoundTag expectedData = sourceBlockEntity.saveCustomOnly(level.registryAccess());
        ItemStack spawnerItem = new ItemStack(block.asItem());
        sourceBlockEntity.saveToItem(spawnerItem, level.registryAccess());
        level.setBlock(sourcePos, Blocks.AIR.defaultBlockState(), 3);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(supportPos.getX() + 0.5, supportPos.getY() + 1.0, supportPos.getZ() + 0.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, spawnerItem);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(supportPos), Direction.UP, supportPos, false);
        InteractionResult result = ((BlockItem) block.asItem()).useOn(
                new UseOnContext(player, InteractionHand.MAIN_HAND, hit));

        if (!result.consumesAction() || !level.getBlockState(targetPos).is(block)) {
            helper.fail("A Survival player should be able to place " + block + " from its item", targetPos);
            return;
        }

        BlockEntity placedBlockEntity = level.getBlockEntity(targetPos);
        if (placedBlockEntity == null
                || !expectedData.equals(placedBlockEntity.saveCustomOnly(level.registryAccess()))) {
            helper.fail("Survival placement should restore the saved block-entity data for " + block, targetPos);
            return;
        }
        if (!player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
            helper.fail("Survival placement should consume the spawner item", targetPos);
            return;
        }

        helper.succeed();
    }
}