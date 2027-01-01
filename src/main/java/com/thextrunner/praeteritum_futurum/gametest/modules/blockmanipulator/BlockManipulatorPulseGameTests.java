package com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for redstone pulse controls on the Block Manipulator. */
@PrefixGameTestTemplate(false)
public class BlockManipulatorPulseGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int MANIPULATOR_SLOT = 13;

    /** Creates the stateless GameTest suite instance. */
    public BlockManipulatorPulseGameTests() {
    }

    /** Verifies pulse mode is available without tying pulse activation to a specific action.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorSupportsActionNeutralPulseControl(GameTestHelper helper) {
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack stack = new ItemStack(module);
        module.setRedstoneControlMode(stack, RedstoneControlMode.PULSE);

        boolean supportsPulse = false;
        for (RedstoneControlMode mode : module.getSupportedRedstoneControlModes()) {
            if (mode == RedstoneControlMode.PULSE) {
                supportsPulse = true;
                break;
            }
        }
        boolean hasActionNeutralLabel = module.getRedstoneControlTooltip(stack).stream()
                .anyMatch(line -> line.getString().contains("Activate on pulse"));

        if (!supportsPulse || !hasActionNeutralLabel || !module.supportsRedstoneControlSourceSelection()) {
            helper.fail("Block Manipulator pulse control should be available and action-neutral");
            return;
        }
        helper.succeed();
    }

    /** Verifies selecting a redstone source does not alter the adjacent I/O mode.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorCanSelectRedstoneSourcesWithoutChangingIoModes(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int redstoneSlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int ioSlot = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack stack = new ItemStack(module);
        machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, stack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));
        machine.setModuleData(redstoneSlot, 3, 15);
        BlockManipulatorModuleItem.setManipulatorMode(stack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, module.getModuleConfigKey());

        if (module.getRedstoneControlSignal(stack, machine, MANIPULATOR_SLOT) != 15) {
            helper.fail("Adjacent redstone signal sources should be enabled by default");
            return;
        }

        module.toggleRedstoneControlSource(stack, machine, MANIPULATOR_SLOT, GridDirection.LEFT);
        if (module.getRedstoneControlSignal(stack, machine, MANIPULATOR_SLOT) != 0
                || BlockManipulatorModuleItem.getManipulatorModes(stack, module.getModuleConfigKey())
                .get(Direction.EAST) != BlockManipulatorModuleItem.ManipulatorMode.PLACE) {
            helper.fail("Ignoring a redstone source must leave the neighboring IO mode unchanged");
            return;
        }
        helper.succeed();
    }

    /** Verifies each rising edge triggers one operation and a sustained signal does not repeat it.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPulseRunsOncePerRisingEdge(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        module.setRedstoneControlMode(moduleStack, RedstoneControlMode.PULSE);

        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(
                GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT));
        IoModuleItem.setFaceMode(ioStack, RelativeSide.RIGHT, IoModuleItem.FaceMode.INPUT);

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        Direction breakDirection = RelativeSide.RIGHT.toWorldDirection(machineFacing);
        BlockPos targetPos = machine.getBlockPos().relative(breakDirection);
        helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);

        BlockPos leverPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(leverPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var unpoweredLever = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, false);
        helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
        module.isRedstoneControlSatisfied(moduleStack, machine, MANIPULATOR_SLOT);

        helper.runAfterDelay(2, () -> {
            helper.getLevel().setBlock(leverPos,
                    unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
            helper.runAfterDelay(1, () -> {
                helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
                helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                    if (!targetIsBroken(machine, helper, targetPos, inventorySlot, 1)) {
                        helper.fail("A short rising-edge pulse should execute one configured break pass");
                        return;
                    }

                    helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);
                    helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.STONE)
                                || machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 1) {
                            helper.fail("A consumed pulse must not repeat while the signal remains low");
                            return;
                        }

                        helper.getLevel().setBlock(leverPos,
                                unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
                        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                            if (!targetIsBroken(machine, helper, targetPos, inventorySlot, 2)) {
                                helper.fail("A second rising edge should execute one additional break pass");
                                return;
                            }

                            helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);
                            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                                if (!helper.getLevel().getBlockState(targetPos).is(Blocks.STONE)
                                        || machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 2) {
                                    helper.fail("Holding the signal high must not retrigger pulse-mode breaking");
                                    return;
                                }
                                helper.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    /** Verifies a blocked placement consumes its pulse and requires a fresh rising edge to retry.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 360)
    public static void blockedPlacementPulseIsConsumedAndRequiresAnotherRisingEdge(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        module.setRedstoneControlMode(moduleStack, RedstoneControlMode.PULSE);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.COBBLESTONE));

        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(
                GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT));
        IoModuleItem.setFaceMode(ioStack, RelativeSide.BACK, IoModuleItem.FaceMode.INPUT);

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);

        Direction signalDirection = RelativeSide.BACK.toWorldDirection(machineFacing);
        BlockPos leverPos = machine.getBlockPos().relative(signalDirection);
        helper.getLevel().setBlock(leverPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var unpoweredLever = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, false);
        helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
        module.isRedstoneControlSatisfied(moduleStack, machine, MANIPULATOR_SLOT);

        helper.runAfterDelay(2, () -> {
            helper.getLevel().setBlock(leverPos,
                    unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
            helper.runAfterDelay(1, () -> {
                helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
                helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                    ItemStack source = machine.getInventoryHandler().getStackInSlot(inventorySlot);
                    if (!helper.getLevel().getBlockState(targetPos).is(Blocks.STONE)
                            || !source.is(Items.COBBLESTONE) || source.getCount() != 1) {
                        helper.fail("A blocked placement attempt should consume one pulse without changing the block or item",
                                targetPos);
                        return;
                    }

                    helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
                    helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                        if (!helper.getLevel().getBlockState(targetPos).isAir()
                                || !machine.getInventoryHandler().getStackInSlot(inventorySlot)
                                .is(Items.COBBLESTONE)) {
                            helper.fail("A consumed pulse should not be deferred until the target becomes available",
                                    targetPos);
                            return;
                        }

                        helper.getLevel().setBlock(leverPos,
                                unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
                        helper.runAfterDelay(1, () -> {
                            helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
                            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                                if (!helper.getLevel().getBlockState(targetPos).is(Blocks.COBBLESTONE)
                                        || !machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()) {
                                    helper.fail("A fresh rising edge should activate placement once the target is clear",
                                            targetPos);
                                    return;
                                }
                                helper.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    /** Verifies the pending pulse queue caps at 64 and survives module item serialization.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 400)
    public static void pendingPulseQueueCapsAt64AndSurvivesItemSerialization(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        module.setRedstoneControlMode(moduleStack, RedstoneControlMode.PULSE);

        int redstoneModuleSlot = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        module.isRedstoneControlSatisfied(moduleStack, machine, MANIPULATOR_SLOT);
        for (int i = 0; i < 70; i++) {
            machine.setModuleData(redstoneModuleSlot, 2, 15);
            module.isRedstoneControlSatisfied(moduleStack, machine, MANIPULATOR_SLOT);
            machine.setModuleData(redstoneModuleSlot, 2, 0);
            module.isRedstoneControlSatisfied(moduleStack, machine, MANIPULATOR_SLOT);
        }

        if (getPendingManipulatorPulses(moduleStack) != 64) {
            helper.fail("The pending pulse queue should cap at 64 after more than 64 rising edges");
            return;
        }

        CompoundTag serialized = (CompoundTag) moduleStack.save(helper.getLevel().registryAccess());
        ItemStack restoredStack = ItemStack.parseOptional(helper.getLevel().registryAccess(), serialized);
        if (restoredStack.isEmpty()
                || !restoredStack.is(ModItems.BLOCK_MANIPULATOR_MODULE.get())
                || module.getRedstoneControlMode(restoredStack) != RedstoneControlMode.PULSE
                || getPendingManipulatorPulses(restoredStack) != 64) {
            helper.fail("The capped pulse queue and redstone mode should survive module item serialization");
            return;
        }

        machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, restoredStack);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);

        helper.runAfterDelay(1, () -> verifyFirstRestoredPulsePass(
                helper, machine, inventorySlot, module, targetPos));
    }

    /** Waits for the restored module to consume one queued pulse, then checks the break result and remaining count.
     *
     * @param helper active GameTest helper
     * @param machine machine containing the restored module
     * @param inventorySlot destination inventory slot for the broken block
     * @param module restored Block Manipulator implementation
     * @param targetPos block expected to be broken by the first restored pulse
     */
    private static void verifyFirstRestoredPulsePass(GameTestHelper helper,
                                                      MachineFrameworkBlockEntity machine,
                                                      int inventorySlot,
                                                      BlockManipulatorModuleItem module,
                                                      BlockPos targetPos) {
        ItemStack installedStack = machine.getModuleHandler().getStackInSlot(MANIPULATOR_SLOT);
        ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
        int pendingPulses = getPendingManipulatorPulses(installedStack);
        if (pendingPulses == 64) {
            helper.runAfterDelay(1, () -> verifyFirstRestoredPulsePass(
                    helper, machine, inventorySlot, module, targetPos));
            return;
        }
        if (!helper.getLevel().getBlockState(targetPos).isAir()
                || !stored.is(Items.STONE)
                || stored.getCount() != 1
                || pendingPulses != 63) {
            helper.fail("First restored pulse operation: target=" + helper.getLevel().getBlockState(targetPos)
                            + ", stored=" + stored
                            + ", pending=" + pendingPulses
                            + ", mode=" + module.getRedstoneControlMode(installedStack),
                    helper.absolutePos(targetPos));
            return;
        }
        helper.succeed();
    }

    /** Places the machine fixture and reports a test failure if its block entity is missing.
     *
     * @param helper active GameTest helper
     * @return placed machine, or {@code null} if placement did not create its block entity
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

    /** Installs a Block Manipulator, adjacent inventory, and front-face I/O routing for a test case.
     *
     * @param machine machine receiving the module and support modules
     * @param module Block Manipulator implementation to install
     * @param inventorySlot adjacent Inventory Module slot used by the operation
     * @param mode configured PLACE or BREAK operation
     * @param faceMode I/O mode assigned to the front face
     * @return configured module stack installed in the machine
     */
    private static ItemStack configureModule(MachineFrameworkBlockEntity machine,
                                             BlockManipulatorModuleItem module,
                                             int inventorySlot,
                                             BlockManipulatorModuleItem.ManipulatorMode mode,
                                             IoModuleItem.FaceMode faceMode) {
        ItemStack moduleStack = new ItemStack(module);
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.DOWN, mode,
                module.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, moduleStack);
        machine.getModuleHandler().setStackInSlot(inventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, faceMode);
        machine.getModuleHandler().setStackInSlot(
                GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT), ioStack);
        return moduleStack;
    }

    /** Checks that the target is air and the destination contains the expected stone drop count.
     *
     * @param machine machine whose destination inventory is checked
     * @param helper active GameTest helper for world state access
     * @param targetPos block position expected to have been broken
     * @param inventorySlot destination inventory slot
     * @param expectedCount expected number of recovered stone blocks
     * @return whether both world and inventory state match the expected break result
     */
    private static boolean targetIsBroken(MachineFrameworkBlockEntity machine, GameTestHelper helper,
                                          BlockPos targetPos, int inventorySlot, int expectedCount) {
        ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
        return helper.getLevel().getBlockState(targetPos).isAir()
                && stored.getItem() == Items.STONE && stored.getCount() == expectedCount;
    }

    /** Reads the queued redstone pulse count saved in the module's custom data.
     *
     * @param stack Block Manipulator stack to inspect
     * @return saved pending pulse count, or zero when no custom data is present
     */
    private static int getPendingManipulatorPulses(ItemStack stack) {
        var customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null
                ? 0
                : customData.copyTag().getCompound("ManipulatorRedstonePulse").getInt("PendingPulses");
    }
}