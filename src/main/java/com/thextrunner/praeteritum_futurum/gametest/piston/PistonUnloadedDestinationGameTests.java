package com.thextrunner.praeteritum_futurum.gametest.piston;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorPlacementEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;

/** GameTests for piston push/pull aborts, sticky side branches, and machine data preservation. */
public final class PistonUnloadedDestinationGameTests {
    /** Prevents construction of this static GameTest suite. */
    private PistonUnloadedDestinationGameTests() {
    }

    /** Checks an unavailable push destination aborts movement without changing the machine or piston state.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "unloadedDestination", timeoutTicks = 40)
    public static void abortsMachinePushWhenDestinationIsUnavailable(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = pistonPos.relative(Direction.EAST);
        BlockPos destinationPos = machinePos.relative(Direction.EAST);
        BlockPos absoluteDestinationPos = helper.absolutePos(destinationPos);

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(destinationPos, Blocks.AIR);

        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created", machinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));

        // Only the mod's piston preflight sees this destination as unavailable.
        // The real GameTest chunk stays loaded so the test can inspect world state.
        PistonAbortTestFixture.forceUnloadedDestination(helper.getLevel(), absoluteDestinationPos, 20);
        helper.setBlock(pistonPos.below(), Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(5, () -> {
            int destinationChecks = PistonAbortTestFixture.destinationCheckCount(
                    helper.getLevel(), absoluteDestinationPos);
            PistonAbortTestFixture.clear(helper.getLevel(), absoluteDestinationPos);

            if (destinationChecks == 0) {
                helper.fail("Piston preflight did not check the simulated-unloaded destination", destinationPos);
                return;
            }
            if (!helper.getBlockState(pistonPos).hasProperty(PistonBaseBlock.EXTENDED)
                    || helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)) {
                helper.fail("Piston extended despite the unloaded-destination abort", pistonPos);
                return;
            }
            if (!helper.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("Machine moved or was removed despite the abort", machinePos);
                return;
            }
            if (!helper.getBlockState(destinationPos).isAir()) {
                helper.fail("Destination changed despite the abort", destinationPos);
                return;
            }

            MachineFrameworkBlockEntity remaining = helper.getBlockEntity(machinePos);
            if (remaining == null
                    || !remaining.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                    || remaining.getInventoryHandler().getStackInSlot(0).getCount() != 3
                    || !remaining.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)) {
                helper.fail("Machine module or inventory data changed despite the abort", machinePos);
                return;
            }

            helper.succeed();
        });
    }

    /** Checks a sticky piston preserves two machines and their contents through extension and retraction.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "multipleMachineMovement", timeoutTicks = 80)
    public static void stickyPistonPreservesTwoMachinesThroughPushAndRetraction(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 1, 1);
        BlockPos firstMachinePos = pistonPos.east();
        BlockPos secondMachinePos = firstMachinePos.east();
        BlockPos powerPos = pistonPos.below();

        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(firstMachinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(secondMachinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.SOUTH));

        if (!(helper.getBlockEntity(firstMachinePos) instanceof MachineFrameworkBlockEntity firstMachine)
                || !(helper.getBlockEntity(secondMachinePos) instanceof MachineFrameworkBlockEntity secondMachine)) {
            helper.fail("Both Machine Framework block entities should be created before the piston moves them");
            return;
        }
        firstMachine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        firstMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        secondMachine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        secondMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.EMERALD, 5));

        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);
        BlockPos firstPushedPos = firstMachinePos.east();
        BlockPos secondPushedPos = secondMachinePos.east();
        helper.runAfterDelay(8, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !hasMachineInventory(helper, firstPushedPos, Items.DIAMOND, 3)
                    || !hasMachineInventory(helper, secondPushedPos, Items.EMERALD, 5)) {
                helper.fail("Piston extension should move both machines while preserving their distinct data",
                        firstPushedPos);
                return;
            }

            helper.setBlock(powerPos, Blocks.AIR);
            helper.runAfterDelay(8, () -> {
                BlockPos pulledMachinePos = firstMachinePos;
                if (helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                        || !hasMachineInventory(helper, pulledMachinePos, Items.DIAMOND, 3)
                        || !helper.getBlockState(firstPushedPos).isAir()
                        || !hasMachineInventory(helper, secondPushedPos, Items.EMERALD, 5)) {
                    helper.fail("Sticky retraction should restore one machine and leave the other intact",
                            pulledMachinePos);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks ordinary blocks on a slime side branch move with the attached machine.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickyOrdinarySideBranch", timeoutTicks = 40)
    public static void movesOrdinaryBlocksOnSlimeSideBranchWithMachine(GameTestHelper helper) {
        verifyStickyOrdinarySideBranchMoves(helper, Blocks.SLIME_BLOCK);
    }

    /** Checks ordinary blocks on a honey side branch move with the attached machine.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickyOrdinarySideBranch", timeoutTicks = 40)
    public static void movesOrdinaryBlocksOnHoneySideBranchWithMachine(GameTestHelper helper) {
        verifyStickyOrdinarySideBranchMoves(helper, Blocks.HONEY_BLOCK);
    }

    /** Checks an immovable obsidian side branch aborts the entire sticky machine move.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickyImmovableSideBranch", timeoutTicks = 40)
    public static void abortsEntireMachineMoveWhenSideBranchContainsObsidian(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 3, 1);
        BlockPos firstStickyPos = pistonPos.east();
        BlockPos stickyPos = firstStickyPos.east();
        BlockPos machinePos = stickyPos.south();
        BlockPos obsidianPos = machinePos.east();

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(firstStickyPos, Blocks.SLIME_BLOCK);
        helper.setBlock(stickyPos, Blocks.SLIME_BLOCK);
        helper.setBlock(machinePos.below(), Blocks.STONE);
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(obsidianPos, Blocks.OBSIDIAN);

        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created before resolving the immovable side branch",
                    machinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        helper.setBlock(pistonPos.below(), Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(6, () -> {
            MachineFrameworkBlockEntity remainingMachine = helper.getLevel()
                    .getBlockEntity(helper.absolutePos(machinePos)) instanceof MachineFrameworkBlockEntity blockEntity
                    ? blockEntity
                    : null;
            boolean pistonExtended = helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED);
            boolean machineStillAtSource = helper.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get());
            boolean firstStickyStillAtSource = helper.getBlockState(firstStickyPos).is(Blocks.SLIME_BLOCK);
            boolean stickyStillAtSource = helper.getBlockState(stickyPos).is(Blocks.SLIME_BLOCK);
            boolean obsidianStillAtSource = helper.getBlockState(obsidianPos).is(Blocks.OBSIDIAN);
            boolean machineAtDestination = helper.getBlockState(obsidianPos)
                    .is(ModBlocks.MACHINE_FRAMEWORK.get());
            if (helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !machineStillAtSource
                    || !firstStickyStillAtSource
                    || !stickyStillAtSource
                    || !obsidianStillAtSource
                    || machineAtDestination
                    || !hasRegressionMachineData(remainingMachine)) {
                helper.fail("Immovable branch should abort intact: extended=" + pistonExtended
                                + ", sourceMachine=" + helper.getBlockState(machinePos)
                                + ", blockedDestination=" + helper.getBlockState(obsidianPos)
                                + ", firstSticky=" + helper.getBlockState(firstStickyPos)
                                + ", sticky=" + helper.getBlockState(stickyPos)
                                + ", obsidian=" + helper.getBlockState(obsidianPos)
                                + ", machineDataPreserved=" + hasRegressionMachineData(remainingMachine),
                        machinePos);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks blocked sticky retraction keeps both the machine and side-branch obsidian in place.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickyRetractionImmovableSideBranch", timeoutTicks = 60)
    public static void keepsMachineAndObsidianWhenStickyRetractionHasBlockedSideBranch(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 3, 1);
        BlockPos firstStickyPos = pistonPos.east();
        BlockPos secondStickyPos = firstStickyPos.east();
        BlockPos machineSourcePos = secondStickyPos.south();
        BlockPos machineDestinationPos = machineSourcePos.east();
        BlockPos powerPos = pistonPos.below();

        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(firstStickyPos, Blocks.SLIME_BLOCK);
        helper.setBlock(secondStickyPos, Blocks.SLIME_BLOCK);
        helper.setBlock(machineSourcePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        if (!(helper.getBlockEntity(machineSourcePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework block entity was not created before sticky side-branch movement",
                    machineSourcePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(machineDestinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || !helper.getBlockState(secondStickyPos.east()).is(Blocks.SLIME_BLOCK)) {
                helper.fail("The initial sticky push should move the machine and its slime side branch",
                        machineDestinationPos);
                return;
            }

            helper.setBlock(machineSourcePos, Blocks.OBSIDIAN);
            helper.setBlock(powerPos, Blocks.AIR);
            helper.runAfterDelay(8, () -> {
                MachineFrameworkBlockEntity remainingMachine = helper.getLevel()
                        .getBlockEntity(helper.absolutePos(machineDestinationPos))
                        instanceof MachineFrameworkBlockEntity blockEntity ? blockEntity
                        : helper.getLevel().getBlockEntity(helper.absolutePos(machineSourcePos))
                        instanceof MachineFrameworkBlockEntity blockEntity ? blockEntity : null;
                if (!helper.getBlockState(machineSourcePos).is(Blocks.OBSIDIAN)
                        || !hasRegressionMachineData(remainingMachine)) {
                    helper.fail("A failed sticky retraction must not overwrite the immovable destination or lose machine data",
                            machineSourcePos);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks a sticky retraction does not move more than twelve side-branch blocks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickyRetractionPushLimit", timeoutTicks = 40)
    public static void stickyRetractionDoesNotExceedVanillaTwelveBlockLimitForSideMachines(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 3, 1);
        BlockPos powerPos = pistonPos.below();
        BlockPos machinePos = pistonPos.east(2).south();
        int slimeCount = 12;

        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);
        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST)
                .setValue(PistonBaseBlock.EXTENDED, true));
        helper.setBlock(pistonPos.east(), Blocks.PISTON_HEAD.defaultBlockState()
                .setValue(PistonHeadBlock.FACING, Direction.EAST));
        for (int i = 0; i < slimeCount; i++) {
            helper.setBlock(pistonPos.east(i + 2), Blocks.SLIME_BLOCK);
        }
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework block entity should be created beside the sticky chain", machinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));

        helper.setBlock(powerPos, Blocks.AIR);
        helper.runAfterDelay(8, () -> {
            boolean allSlimeStayedInPlace = true;
            for (int i = 0; i < slimeCount; i++) {
                allSlimeStayedInPlace &= helper.getBlockState(pistonPos.east(i + 2)).is(Blocks.SLIME_BLOCK);
            }
            MachineFrameworkBlockEntity remainingMachine = helper.getLevel()
                    .getBlockEntity(helper.absolutePos(machinePos)) instanceof MachineFrameworkBlockEntity blockEntity
                    ? blockEntity : null;
            if (!allSlimeStayedInPlace || !hasRegressionMachineData(remainingMachine)) {
                helper.fail("Sticky retraction must not move more than vanilla's 12-block limit by adding side-branch machines",
                        machinePos);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a machine move containing another block entity is aborted safely.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "unsupportedBlockEntity", timeoutTicks = 40)
    public static void abortsMachineMoveContainingAnotherBlockEntity(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = pistonPos.relative(Direction.EAST);
        BlockPos chestPos = machinePos.relative(Direction.EAST);
        BlockPos absoluteChestPos = helper.absolutePos(chestPos);

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(chestPos, Blocks.CHEST);

        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created", machinePos);
            return;
        }
        if (!(helper.getBlockEntity(chestPos) instanceof ChestBlockEntity chest)) {
            helper.fail("Chest block entity was not created", chestPos);
            return;
        }
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        chest.setItem(0, new ItemStack(Items.EMERALD, 4));

        // Simulate another mod making the chest pushable so the machine-specific
        // move path must reject the unsupported mixed block-entity structure.
        PistonAbortTestFixture.forcePushableBlockEntity(helper.getLevel(), absoluteChestPos, 20);
        helper.setBlock(pistonPos.below(), Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(5, () -> {
            int pushabilityChecks = PistonAbortTestFixture.pushabilityCheckCount(
                    helper.getLevel(), absoluteChestPos);
            PistonAbortTestFixture.clearForcedPushableBlockEntity(helper.getLevel(), absoluteChestPos);

            if (pushabilityChecks == 0) {
                helper.fail("Test fixture did not make the chest pushable", chestPos);
                return;
            }
            if (helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)) {
                helper.fail("Piston moved a structure containing an unsupported block entity", pistonPos);
                return;
            }
            if (!helper.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || !helper.getBlockState(chestPos).is(Blocks.CHEST)) {
                helper.fail("Machine or chest changed despite the unsupported block-entity abort", machinePos);
                return;
            }

            MachineFrameworkBlockEntity remainingMachine = helper.getBlockEntity(machinePos);
            ChestBlockEntity remainingChest = helper.getBlockEntity(chestPos);
            if (remainingMachine == null
                    || remainingMachine.getInventoryHandler().getStackInSlot(0).getCount() != 3
                    || !remainingMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                    || remainingChest == null
                    || remainingChest.getItem(0).getCount() != 4
                    || !remainingChest.getItem(0).is(Items.EMERALD)) {
                helper.fail("Block-entity data changed despite the unsupported block-entity abort", machinePos);
                return;
            }

            helper.succeed();
        });
    }

    /** Checks an unavailable destruction position aborts the machine push without losing its contents.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "unloadedDestruction", timeoutTicks = 40)
    public static void abortsMachinePushWhenDestructionPositionIsUnavailable(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = pistonPos.relative(Direction.EAST);
        BlockPos destructionPos = pistonPos.relative(Direction.EAST, 13);
        BlockPos absoluteDestructionPos = helper.absolutePos(destructionPos);

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        for (int x = 3; x <= 13; x++) {
            helper.setBlock(new BlockPos(x, 1, 1), Blocks.COBBLESTONE);
        }
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(new BlockPos(14, 0, 1), Blocks.COBBLESTONE);
        helper.setBlock(destructionPos, Blocks.TORCH);

        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created", machinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));

        // The regular destination checks see fully loaded GameTest chunks. This
        // role-specific override reaches the separate toDestroy preflight check.
        PistonAbortTestFixture.forceUnloadedDestructionPosition(
                helper.getLevel(), absoluteDestructionPos, 20);
        helper.setBlock(pistonPos.below(), Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(5, () -> {
            int destructionChecks = PistonAbortTestFixture.destructionCheckCount(
                    helper.getLevel(), absoluteDestructionPos);
            PistonAbortTestFixture.clearDestructionPosition(helper.getLevel(), absoluteDestructionPos);

            if (destructionChecks == 0) {
                helper.fail("Piston preflight did not check the simulated-unloaded destruction position",
                        destructionPos);
                return;
            }
            if (!helper.getBlockState(pistonPos).hasProperty(PistonBaseBlock.EXTENDED)
                    || helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)) {
                helper.fail("Piston extended despite the unloaded-destruction abort", pistonPos);
                return;
            }
            if (!helper.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || !helper.getBlockState(destructionPos).is(Blocks.TORCH)) {
                helper.fail("Machine or destroyable block changed despite the abort", machinePos);
                return;
            }
            for (int x = 3; x <= 13; x++) {
                if (!helper.getBlockState(new BlockPos(x, 1, 1)).is(Blocks.COBBLESTONE)) {
                    helper.fail("Push line changed despite the unloaded-destruction abort", new BlockPos(x, 1, 1));
                    return;
                }
            }

            MachineFrameworkBlockEntity remaining = helper.getBlockEntity(machinePos);
            if (remaining == null
                    || !remaining.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                    || remaining.getInventoryHandler().getStackInSlot(0).getCount() != 3
                    || !remaining.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)) {
                helper.fail("Machine module or inventory data changed despite the abort", machinePos);
                return;
            }

            helper.succeed();
        });
    }

    /** Checks a sticky pull with an unavailable destination leaves the piston and machine consistent.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickyRetractionUnavailable", timeoutTicks = 50)
    public static void keepsMachineAndPistonConsistentWhenStickyPullDestinationIsUnavailable(
            GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 1, 1);
        BlockPos headPos = pistonPos.relative(Direction.EAST);
        BlockPos initialMachinePos = headPos;
        BlockPos pushedMachinePos = pistonPos.relative(Direction.EAST, 2);
        BlockPos absolutePullDestination = helper.absolutePos(headPos);
        BlockPos powerPos = pistonPos.below();

        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(initialMachinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));

        if (!(helper.getBlockEntity(initialMachinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created", initialMachinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(5, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(pushedMachinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("Sticky piston did not complete the initial machine push", pushedMachinePos);
                return;
            }
            MachineFrameworkBlockEntity pushedMachine = helper.getBlockEntity(pushedMachinePos);
            if (pushedMachine == null
                    || !pushedMachine.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                    || pushedMachine.getInventoryHandler().getStackInSlot(0).getCount() != 3
                    || !pushedMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)) {
                helper.fail("Machine data was not intact after the initial push", pushedMachinePos);
                return;
            }

            // The pull destination is the sticky piston head position. Simulate
            // it as unavailable only for the retraction preflight.
            PistonAbortTestFixture.forceUnloadedDestination(helper.getLevel(), absolutePullDestination, 20);
            helper.setBlock(powerPos, Blocks.AIR);

            helper.runAfterDelay(8, () -> {
                int destinationChecks = PistonAbortTestFixture.destinationCheckCount(
                        helper.getLevel(), absolutePullDestination);
                PistonAbortTestFixture.clear(helper.getLevel(), absolutePullDestination);

                if (destinationChecks == 0) {
                    helper.fail("Sticky retraction did not check the simulated-unloaded pull destination",
                            headPos);
                    return;
                }
                if (!helper.getBlockState(pushedMachinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                        || helper.getBlockState(initialMachinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                    helper.fail("Machine moved or duplicated despite the unavailable pull destination",
                            pushedMachinePos);
                    return;
                }
                MachineFrameworkBlockEntity remaining = helper.getBlockEntity(pushedMachinePos);
                if (remaining == null
                        || !remaining.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                        || remaining.getInventoryHandler().getStackInSlot(0).getCount() != 3
                        || !remaining.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)) {
                    helper.fail("Machine module or inventory data was lost during aborted sticky retraction",
                            pushedMachinePos);
                    return;
                }

                boolean pistonExtended = helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED);
                boolean pistonHeadPresent = helper.getBlockState(headPos).is(Blocks.PISTON_HEAD);
                if (pistonExtended != pistonHeadPresent) {
                    helper.fail("Piston base/head state is inconsistent after aborted sticky retraction", pistonPos);
                    return;
                }

                helper.succeed();
            });
        });
    }

    /** Checks machine data survives retraction of a slime side branch with a two-block chain.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickySideBranchData", timeoutTicks = 60)
    public static void preservesMachineDataOnSlimeChainSideBranchRetraction(GameTestHelper helper) {
        verifyStickySideBranchRetraction(helper, Blocks.SLIME_BLOCK, 2);
    }

    /** Checks machine data survives retraction of a honey side branch with its configured chain length.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickySideBranchData", timeoutTicks = 60)
    public static void preservesMachineDataOnHoneySideBranchRetraction(GameTestHelper helper) {
        verifyStickySideBranchRetraction(helper, Blocks.HONEY_BLOCK, 1);
    }

    /** Checks an occupied sticky side-branch destination preserves both machine inventories.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "stickySideBranchCollision", timeoutTicks = 60)
    public static void preservesBothMachinesWhenStickySideBranchDestinationIsOccupied(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 3, 1);
        BlockPos stickyPos = pistonPos.east();
        BlockPos movingMachineSourcePos = stickyPos.south();
        BlockPos movingMachineDestinationPos = movingMachineSourcePos.east();
        BlockPos powerPos = pistonPos.below();

        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(stickyPos, Blocks.HONEY_BLOCK);
        helper.setBlock(movingMachineSourcePos.below(), Blocks.STONE);
        helper.setBlock(movingMachineSourcePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        if (!(helper.getBlockEntity(movingMachineSourcePos) instanceof MachineFrameworkBlockEntity movingMachine)) {
            helper.fail("Moving machine block entity was not created", movingMachineSourcePos);
            return;
        }
        movingMachine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        movingMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));

        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(movingMachineDestinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("Sticky piston did not establish the initial machine side branch",
                        movingMachineDestinationPos);
                return;
            }

            BlockPos absoluteSourcePos = helper.absolutePos(movingMachineSourcePos);
            BlockPos absoluteDestinationPos = helper.absolutePos(movingMachineDestinationPos);
            MachineFrameworkBlockEntity pushedMachine = helper.getBlockEntity(movingMachineDestinationPos);
            if (!hasRegressionMachineData(pushedMachine)) {
                helper.fail("Machine inventory data was lost during the initial sticky push",
                        movingMachineDestinationPos);
                return;
            }
            if (helper.getLevel().getBlockEntity(absoluteSourcePos) != null) {
                helper.fail("The old machine position should not retain a block entity after the piston push",
                        movingMachineSourcePos);
                return;
            }
            pushedMachine.getInventoryHandler().setStackInSlot(1,
                    new ItemStack(ModBlocks.MACHINE_FRAMEWORK.get()));
            String placementTargetBefore = helper.getLevel().getBlockState(absoluteSourcePos).toString();
            var staleBlockEntity = helper.getLevel().getBlockEntity(absoluteSourcePos);
            String placementTargetBlockEntity = staleBlockEntity == null
                    ? "none"
                    : staleBlockEntity.getClass().getSimpleName() + ", removed=" + staleBlockEntity.isRemoved();
            var candidateState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                    .setValue(MachineFrameworkBlock.FACING, Direction.WEST);
            boolean candidateCanSurvive = candidateState.canSurvive(helper.getLevel(), absoluteSourcePos);
            BlockManipulatorPlacementEngine.placeBlockFromSlot(helper.getLevel(), absoluteDestinationPos,
                    pushedMachine, pushedMachine.getInventoryHandler(), 1, Direction.WEST);
            if (!helper.getBlockState(movingMachineSourcePos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("Block Manipulator placement failed; target before=" + placementTargetBefore
                                + ", after=" + helper.getBlockState(movingMachineSourcePos)
                                + ", target block entity=" + placementTargetBlockEntity
                                + ", support=" + helper.getBlockState(movingMachineSourcePos.below())
                                + ", candidate survives=" + candidateCanSurvive
                                + ", source item=" + pushedMachine.getInventoryHandler().getStackInSlot(1),
                        movingMachineSourcePos);
                return;
            }
            MachineFrameworkBlockEntity placedMachine = helper.getBlockEntity(movingMachineSourcePos);
            if (placedMachine == null) {
                helper.fail("Block Manipulator placement should create a block entity in the pull destination",
                        movingMachineSourcePos);
                return;
            }
            placedMachine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
            placedMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.EMERALD, 5));
            if (!hasMachineInventory(helper, movingMachineSourcePos, Items.EMERALD, 5)) {
                helper.fail("The newly placed machine should retain the inventory set before retraction",
                        movingMachineSourcePos);
                return;
            }

            helper.setBlock(movingMachineSourcePos.west(), Blocks.OBSIDIAN);
            helper.setBlock(powerPos, Blocks.AIR);
            helper.runAfterDelay(8, () -> {
                int movingMachineCopies = countMachinesWithInventory(
                        helper, 0, 7, Items.DIAMOND, 3);
                int stationaryMachineCopies = countMachinesWithInventory(
                        helper, 0, 7, Items.EMERALD, 5);
                if (movingMachineCopies != 1 || stationaryMachineCopies != 1) {
                    helper.fail("Sticky retraction overwrote or lost one of the colliding machine block entities",
                            movingMachineSourcePos);
                    return;
                }
                boolean pistonExtended = helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED);
                boolean pistonHeadPresent = helper.getBlockState(pistonPos.east()).is(Blocks.PISTON_HEAD);
                if (pistonExtended != pistonHeadPresent) {
                    helper.fail("Piston base and head should remain in a consistent state after blocked retraction",
                            pistonPos);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks machine inventory remains intact after retracting a sticky side branch.
     *
     * @param helper GameTest fixture and assertion context
     * @param stickyBlock sticky block type used by the branch
     * @param chainLength number of sticky blocks in the side branch
     */
    private static void verifyStickySideBranchRetraction(GameTestHelper helper,
                                                          net.minecraft.world.level.block.Block stickyBlock,
                                                          int chainLength) {
        // Keep the structure above the template floor so the test isolates
        // sticky side branches instead of pulling the surrounding ground.
        BlockPos pistonPos = new BlockPos(1, 3, 1);
        BlockPos firstStickyPos = pistonPos.relative(Direction.EAST);
        BlockPos machineSourcePos = firstStickyPos.relative(Direction.EAST, chainLength - 1).south();
        BlockPos machineDestinationPos = machineSourcePos.east();
        BlockPos powerPos = pistonPos.below();

        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        for (int i = 0; i < chainLength; i++) {
            helper.setBlock(firstStickyPos.relative(Direction.EAST, i), stickyBlock);
        }
        helper.setBlock(machineSourcePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));

        if (!(helper.getBlockEntity(machineSourcePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created", machineSourcePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(machineDestinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("Sticky piston did not extend the chain and side-branch machine", machineDestinationPos);
                return;
            }
            MachineFrameworkBlockEntity pushedMachine = helper.getBlockEntity(machineDestinationPos);
            if (!hasRegressionMachineData(pushedMachine)) {
                helper.fail("Machine data was lost during the sticky push", machineDestinationPos);
                return;
            }

            helper.setBlock(powerPos, Blocks.AIR);
            helper.runAfterDelay(6, () -> {
                if (helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                        || !helper.getBlockState(machineSourcePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                        || helper.getBlockState(machineDestinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                    helper.fail("Sticky retraction did not return the side-branch machine", machineSourcePos);
                    return;
                }
                if (!hasRegressionMachineData(helper.getBlockEntity(machineSourcePos))) {
                    helper.fail("Module or inventory data was lost during sticky side-branch retraction",
                            machineSourcePos);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks a movable ordinary block travels with a machine on a sticky side branch.
     *
     * @param helper GameTest fixture and assertion context
     * @param stickyBlock sticky block type used by the branch
     */
    private static void verifyStickyOrdinarySideBranchMoves(GameTestHelper helper,
                                                             net.minecraft.world.level.block.Block stickyBlock) {
        BlockPos pistonPos = new BlockPos(1, 3, 1);
        BlockPos firstStickySourcePos = pistonPos.east();
        BlockPos stickySourcePos = firstStickySourcePos.east();
        BlockPos machineSourcePos = stickySourcePos.south();
        BlockPos ordinarySourcePos = stickySourcePos.above();
        BlockPos firstStickyDestinationPos = firstStickySourcePos.east();
        BlockPos stickyDestinationPos = stickySourcePos.east();
        BlockPos machineDestinationPos = machineSourcePos.east();
        BlockPos ordinaryDestinationPos = ordinarySourcePos.east();

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(firstStickySourcePos, stickyBlock);
        helper.setBlock(stickySourcePos, stickyBlock);
        helper.setBlock(machineSourcePos.below(), Blocks.STONE);
        helper.setBlock(machineSourcePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(ordinarySourcePos, Blocks.STONE);

        if (!(helper.getBlockEntity(machineSourcePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine block entity was not created before moving its sticky side branch",
                    machineSourcePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        helper.setBlock(pistonPos.below(), Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(6, () -> {
            MachineFrameworkBlockEntity movedMachine = helper.getLevel()
                    .getBlockEntity(helper.absolutePos(machineDestinationPos)) instanceof MachineFrameworkBlockEntity blockEntity
                    ? blockEntity
                    : null;
            boolean pistonExtended = helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED);
            boolean machineSourceIsAir = helper.getBlockState(machineSourcePos).isAir();
            boolean pistonHeadAtFirstStickySource = helper.getBlockState(firstStickySourcePos)
                    .is(Blocks.PISTON_HEAD);
            boolean ordinarySourceIsAir = helper.getBlockState(ordinarySourcePos).isAir();
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(machineDestinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || !helper.getBlockState(firstStickyDestinationPos).is(stickyBlock)
                    || !helper.getBlockState(stickyDestinationPos).is(stickyBlock)
                    || !helper.getBlockState(ordinaryDestinationPos).is(Blocks.STONE)
                    || !machineSourceIsAir
                    || !pistonHeadAtFirstStickySource
                    || !helper.getBlockState(stickySourcePos).is(stickyBlock)
                    || !ordinarySourceIsAir
                    || !hasRegressionMachineData(movedMachine)) {
                helper.fail("Sticky side branch move: extended=" + pistonExtended
                                + ", machine=" + helper.getBlockState(machineSourcePos) + " -> "
                                + helper.getBlockState(machineDestinationPos)
                                + ", first sticky=" + helper.getBlockState(firstStickySourcePos) + " -> "
                                + helper.getBlockState(firstStickyDestinationPos)
                                + ", shifted sticky=" + helper.getBlockState(stickySourcePos) + " -> "
                                + helper.getBlockState(stickyDestinationPos)
                                + ", ordinary=" + helper.getBlockState(ordinarySourcePos) + " -> "
                                + helper.getBlockState(ordinaryDestinationPos)
                                + ", machineDataPreserved=" + hasRegressionMachineData(movedMachine),
                        machineDestinationPos);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks whether a machine contains the regression fixture's module and expected items.
     *
     * @param machine machine to inspect
     * @return whether the expected module and inventory data are present
     */
    private static boolean hasRegressionMachineData(MachineFrameworkBlockEntity machine) {
        return machine != null
                && machine.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                && machine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                && machine.getInventoryHandler().getStackInSlot(0).getCount() == 3;
    }

    /** Checks whether the machine at a relative test position has the expected inventory stack.
     *
     * @param helper GameTest fixture and assertion context
     * @param pos machine position relative to the test structure
     * @param item expected inventory item
     * @param count expected stack count
     * @return whether the machine exists and contains the expected stack
     */
    private static boolean hasMachineInventory(GameTestHelper helper, BlockPos pos,
                                               net.minecraft.world.item.Item item, int count) {
        return helper.getLevel().getBlockEntity(helper.absolutePos(pos))
                instanceof MachineFrameworkBlockEntity machine
                && machine.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                && machine.getInventoryHandler().getStackInSlot(0).is(item)
                && machine.getInventoryHandler().getStackInSlot(0).getCount() == count;
    }

    /** Counts matching machines along a relative x-coordinate range.
     *
     * @param helper GameTest fixture and assertion context
     * @param minX inclusive minimum relative x coordinate
     * @param maxX inclusive maximum relative x coordinate
     * @param item expected inventory item
     * @param count expected stack count
     * @return number of machines in the range containing the expected stack
     */
    private static int countMachinesWithInventory(GameTestHelper helper, int minX, int maxX,
                                                  net.minecraft.world.item.Item item, int count) {
        int matches = 0;
        for (int x = minX; x <= maxX; x++) {
            BlockPos pos = new BlockPos(x, 3, 2);
            if (hasMachineInventory(helper, pos, item, count)) {
                matches++;
            }
        }
        return matches;
    }
}
