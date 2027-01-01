package com.thextrunner.praeteritum_futurum.gametest.piston;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.accessor.PistonBlockEntityPatch;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorBreakingEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for piston movement and Block Manipulator interactions with moving blocks. */
@PrefixGameTestTemplate(false)
public final class BlockManipulatorPistonGameTests {
    private static final int MANIPULATOR_SLOT = 13;

    /** Creates the stateless GameTest suite instance. */
    private BlockManipulatorPistonGameTests() {
    }

    /** Ensures the Block Manipulator ignores transient piston blocks and preserves held machine data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPiston",
            timeoutTicks = 40)
    public static void blockBreakerIgnoresPistonTransitBlocksAndPreservesHeldMachineData(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(1, 1, 1);
        BlockPos movingPistonPos = machinePos.east();
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.EAST));
        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Block Manipulator machine block entity was not created", machinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));

        BlockState movingState = Blocks.MOVING_PISTON.defaultBlockState()
                .setValue(MovingPistonBlock.FACING, Direction.EAST);
        BlockState movedMachineState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.setBlock(movingPistonPos, movingState);
        BlockPos absoluteMovingPistonPos = helper.absolutePos(movingPistonPos);
        PistonMovingBlockEntity movingPiston = new PistonMovingBlockEntity(
                absoluteMovingPistonPos, movingState, movedMachineState, Direction.EAST, true, false);
        CompoundTag expectedHeldData = machine.saveCustomOnly(helper.getLevel().registryAccess());
        ((PistonBlockEntityPatch) movingPiston).mte_setHeldBlockEntityData(expectedHeldData);
        helper.getLevel().setBlockEntity(movingPiston);

        BlockManipulatorBreakingEngine.breakBlockInSlot(helper.getLevel(), helper.absolutePos(machinePos),
                machine, machine.getInventoryHandler(), 0, Direction.EAST);

        if (!helper.getBlockState(movingPistonPos).is(Blocks.MOVING_PISTON)) {
            helper.fail("Block Manipulator should not destroy a moving piston that holds machine data",
                    movingPistonPos);
            return;
        }
        if (!(helper.getLevel().getBlockEntity(absoluteMovingPistonPos)
                instanceof PistonMovingBlockEntity remainingMovingPiston)
                || !(remainingMovingPiston instanceof PistonBlockEntityPatch patch)
                || !expectedHeldData.equals(patch.mte_getHeldBlockEntityData())) {
            helper.fail("Moving piston should retain its held Machine Framework data", movingPistonPos);
            return;
        }

        helper.setBlock(movingPistonPos, Blocks.PISTON_HEAD.defaultBlockState());
        BlockManipulatorBreakingEngine.breakBlockInSlot(helper.getLevel(), helper.absolutePos(machinePos),
                machine, machine.getInventoryHandler(), 0, Direction.EAST);
        if (!helper.getBlockState(movingPistonPos).is(Blocks.PISTON_HEAD)) {
            helper.fail("Block Manipulator should not destroy a temporary piston head", movingPistonPos);
            return;
        }
        helper.succeed();
    }

    /** Ensures a sticky piston move preserves the Block Manipulator configuration and operation.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPiston",
            timeoutTicks = 240)
    public static void preservesManipulatorConfigurationAndResumesAfterStickyMove(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = pistonPos.east();
        BlockPos pushedMachinePos = machinePos.east();
        BlockPos powerPos = pistonPos.below();
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT);

        helper.setBlock(pistonPos, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));

        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block entity was not created", machinePos);
            return;
        }

        BlockManipulatorModuleItem manipulator = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack manipulatorStack = new ItemStack(manipulator);
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, Direction.DOWN,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, manipulator.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, manipulatorStack);
        machine.getModuleHandler().setStackInSlot(inventorySlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.STONE, 2));

        IoModuleItem.setFaceMode(machine.getModuleHandler().getStackInSlot(ioSlot),
                RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        manipulator.toggleDirectionMode(manipulatorStack, GridDirection.UP, machine, MANIPULATOR_SLOT, false);
        machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, manipulatorStack);

        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(pushedMachinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || !hasManipulatorState(helper, pushedMachinePos, inventorySlot, 2)) {
                helper.fail("Sticky piston push did not preserve the configured Block Manipulator", pushedMachinePos);
                return;
            }

            BlockPos targetPos = pushedMachinePos.relative(Direction.NORTH);
            helper.setBlock(targetPos, Blocks.STONE);
            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                MachineFrameworkBlockEntity movedMachine = helper.getBlockEntity(pushedMachinePos);
                if (!helper.getBlockState(targetPos).isAir()
                        || movedMachine == null
                        || movedMachine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 3
                        || !movedMachine.getInventoryHandler().getStackInSlot(inventorySlot).is(Items.STONE)) {
                    helper.fail("The moved Block Manipulator did not break the target into its configured inventory",
                            targetPos);
                    return;
                }

                helper.setBlock(powerPos, Blocks.AIR);
                helper.runAfterDelay(6, () -> {
                    if (helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                            || !helper.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                            || helper.getBlockState(pushedMachinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                            || !hasManipulatorState(helper, machinePos, inventorySlot, 3)) {
                        helper.fail("Sticky piston retraction did not preserve the Block Manipulator state",
                                machinePos);
                        return;
                    }
                    helper.succeed();
                });
            });
        });
    }

    /** Ensures a northward piston move preserves machine module and inventory data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPistonDirections",
            timeoutTicks = 40)
    public static void preservesMachineDataWhenPushedNorth(GameTestHelper helper) {
        verifyMachineMovementInDirection(helper, Direction.NORTH);
    }

    /** Ensures a southward piston move preserves machine module and inventory data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPistonDirections",
            timeoutTicks = 40)
    public static void preservesMachineDataWhenPushedSouth(GameTestHelper helper) {
        verifyMachineMovementInDirection(helper, Direction.SOUTH);
    }

    /** Ensures an eastward piston move preserves machine module and inventory data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPistonDirections",
            timeoutTicks = 40)
    public static void preservesMachineDataWhenPushedEast(GameTestHelper helper) {
        verifyMachineMovementInDirection(helper, Direction.EAST);
    }

    /** Ensures a westward piston move preserves machine module and inventory data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPistonDirections",
            timeoutTicks = 40)
    public static void preservesMachineDataWhenPushedWest(GameTestHelper helper) {
        verifyMachineMovementInDirection(helper, Direction.WEST);
    }

    /** Ensures an upward piston move preserves machine module and inventory data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPistonDirections",
            timeoutTicks = 40)
    public static void preservesMachineDataWhenPushedUp(GameTestHelper helper) {
        verifyMachineMovementInDirection(helper, Direction.UP);
    }

    /** Ensures a downward piston move preserves machine module and inventory data.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "blockManipulatorPistonDirections",
            timeoutTicks = 40)
    public static void preservesMachineDataWhenPushedDown(GameTestHelper helper) {
        verifyMachineMovementInDirection(helper, Direction.DOWN);
    }

    /** Verifies a piston moves a configured Machine Framework one block and preserves its data.
     *
     * @param helper active GameTest helper
     * @param direction direction of the piston movement
     */
    private static void verifyMachineMovementInDirection(GameTestHelper helper, Direction direction) {
        BlockPos pistonPos = new BlockPos(3, 5, 3);
        BlockPos machinePos = pistonPos.relative(direction);
        BlockPos destinationPos = machinePos.relative(direction);
        Direction powerDirection = direction == Direction.UP ? Direction.EAST : Direction.UP;

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, direction));
        helper.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        helper.setBlock(destinationPos, Blocks.AIR);

        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework block entity was not created for " + direction, machinePos);
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
        helper.setBlock(pistonPos.relative(powerDirection), Blocks.REDSTONE_BLOCK);

        helper.runAfterDelay(8, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(destinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || helper.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("Piston movement toward " + direction + " should move the machine exactly one block",
                        destinationPos);
                return;
            }
            if (!(helper.getBlockEntity(destinationPos) instanceof MachineFrameworkBlockEntity movedMachine)
                    || !movedMachine.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                    || !movedMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                    || movedMachine.getInventoryHandler().getStackInSlot(0).getCount() != 7) {
                helper.fail("Piston movement toward " + direction + " must preserve module and inventory data",
                        destinationPos);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks whether the moved machine retains the expected Block Manipulator setup and inventory.
     *
     * @param helper active GameTest helper
     * @param machinePos machine position to inspect
     * @param inventorySlot configured Inventory Module slot
     * @param expectedStoneCount expected number of Stone items in that inventory slot
     * @return whether the module modes, IO selection, face mode, and inventory match expectations
     */
    private static boolean hasManipulatorState(GameTestHelper helper, BlockPos machinePos,
                                               int inventorySlot, int expectedStoneCount) {
        if (!(helper.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            return false;
        }
        ItemStack manipulatorStack = machine.getModuleHandler().getStackInSlot(MANIPULATOR_SLOT);
        ItemStack inventoryModule = machine.getModuleHandler().getStackInSlot(inventorySlot);
        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(
                GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT));
        return manipulatorStack.is(ModItems.BLOCK_MANIPULATOR_MODULE.get())
                && BlockManipulatorModuleItem.getManipulatorModes(manipulatorStack,
                        ModItems.BLOCK_MANIPULATOR_MODULE.get().getModuleConfigKey()).get(Direction.DOWN)
                        == BlockManipulatorModuleItem.ManipulatorMode.BREAK
                && BlockManipulatorModuleItem.getManipulatorModes(manipulatorStack,
                        ModItems.BLOCK_MANIPULATOR_MODULE.get().getModuleConfigKey()).get(Direction.UP)
                        == BlockManipulatorModuleItem.ManipulatorMode.PLACE
                && ModItems.BLOCK_MANIPULATOR_MODULE.get().hasExplicitIoModuleSelection(manipulatorStack)
                && inventoryModule.is(ModItems.INVENTORY_MODULE.get())
                && ioStack.is(ModItems.IO_MODULE.get())
                && ioStack.getItem() instanceof IoModuleItem ioModule
                && ioModule.getFaceModes(ioStack).get(RelativeSide.FRONT) == IoModuleItem.FaceMode.INPUT
                && machine.getInventoryHandler().getStackInSlot(inventorySlot).is(Items.STONE)
                && machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() == expectedStoneCount;
    }
}