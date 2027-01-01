package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTests for machine-level redstone inputs, outputs, scheduled transitions, and adjacent circuit links. */
@PrefixGameTestTemplate(false)
public class RedstoneMachineIntegrationGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the machine redstone integration GameTest suite. */
    public RedstoneMachineIntegrationGameTests() {
    }

    /** Checks the scheduled machine tick releases a circuit Button when its pulse duration expires.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void machineScheduledTickReleasesButtonPulse(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int button = slot(RedstoneCircuit.GRID_WIDTH - 1, 3);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(button, RedstoneComponent.BUTTON);
        circuit.pressButton(button, helper.getLevel().getGameTime());
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        assertModuleOutput(helper, machine, 0, 3, 15, "A pressed edge button must publish its output immediately");
        helper.runAfterDelay(RedstoneCircuit.STONE_BUTTON_DURATION_GAME_TICKS - 1, () -> {
            assertModuleOutput(helper, machine, 0, 3, 15, "The machine must keep a stone button active before expiry");
            helper.runAfterDelay(1, () -> {
                assertModuleOutput(helper, machine, 0, 3, 0,
                        "The scheduled machine block tick must release the button at 20 game ticks");
                helper.succeed();
            });
        });
    }

    /** Checks the scheduled machine tick emits and expires an Observer pulse on its matching output edge.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void machineScheduledTickEmitsObserverPulseOnItsOutputEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int observer = slot(4, RedstoneCircuit.GRID_HEIGHT - 1);
        int watchedLever = slot(4, RedstoneCircuit.GRID_HEIGHT - 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observer, RedstoneComponent.OBSERVER);
        circuit.setRotation(observer, 0);
        circuit.setComponent(watchedLever, RedstoneComponent.LEVER);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(0);
        circuit = RedstoneCircuit.fromStack(moduleStack, helper.getLevel().registryAccess());
        circuit.toggleLever(watchedLever);
        circuit.toStack(moduleStack);
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        assertModuleOutput(helper, machine, 0, 1, 0, "Observer output must wait for its scheduled delay");

        helper.runAfterDelay(RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS + 1, () -> {
            assertModuleOutput(helper, machine, 0, 1, 15,
                    "The scheduled machine tick must expose the observer pulse on the matching edge");
            helper.runAfterDelay(RedstoneCircuit.OBSERVER_PULSE_GAME_TICKS + 1, () -> {
                assertModuleOutput(helper, machine, 0, 1, 0,
                        "The observer edge output must turn off when its two-tick pulse ends");
                helper.succeed();
            });
        });
    }

    /** Checks one machine's I/O output and a world repeater can feed a neighboring machine circuit.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void machineOutputFeedsAnotherCircuitThroughRepeater(GameTestHelper helper) {
        BlockPos sourcePos = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos repeaterPos = sourcePos.north();
        BlockPos receiverPos = repeaterPos.north();
        var northFacingState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlock(sourcePos, northFacingState, 3);
        helper.getLevel().setBlock(receiverPos, northFacingState, 3);
        if (!(helper.getLevel().getBlockEntity(sourcePos) instanceof MachineFrameworkBlockEntity sourceMachine) ||
            !(helper.getLevel().getBlockEntity(receiverPos) instanceof MachineFrameworkBlockEntity receiverMachine)) {
            helper.fail("Both machines must create their block entities");
            return;
        }

        RedstoneCircuit sourceCircuit = new RedstoneCircuit();
        int outputLever = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        sourceCircuit.setComponent(outputLever, RedstoneComponent.LEVER);
        sourceCircuit.getSlotData(outputLever).leverRotation = 1;
        sourceCircuit.setLeverState(outputLever, true);
        sourceMachine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), sourceCircuit));
        ItemStack sourceIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(sourceIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        sourceMachine.getModuleHandler().setStackInSlot(1, sourceIo);

        RedstoneCircuit receiverCircuit = new RedstoneCircuit();
        int borderTorch = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        receiverCircuit.setComponent(borderTorch, RedstoneComponent.TORCH);
        receiverCircuit.getSlotData(borderTorch).torchRotation = 1;
        receiverMachine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), receiverCircuit));
        ItemStack receiverIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(receiverIo, RelativeSide.BACK, IoModuleItem.FaceMode.INPUT);
        receiverMachine.getModuleHandler().setStackInSlot(1, receiverIo);

        helper.getLevel().setBlock(repeaterPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(repeaterPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.SOUTH), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), sourcePos, sourceMachine);
        if (sourceMachine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
            helper.fail("The source machine must emit its configured front output toward the receiver");
            return;
        }
        helper.runAfterDelay(5, () -> {
            if (!helper.getLevel().getBlockState(repeaterPos).getValue(RepeaterBlock.POWERED)) {
                helper.fail("The repeater between machines must be powered by the source machine");
                return;
            }
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), receiverPos, receiverMachine);
            helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
                if (isTorchPowered(receiverMachine, helper.getLevel().registryAccess(), borderTorch)) {
                    helper.fail("The receiver's configured BACK input must pass repeater output into its circuit");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks each configured I/O face mode gates world redstone inputs according to its direction policy.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioConfiguredFacesGateWorldRedstoneInputs(GameTestHelper helper) {
        // Keep this test's redstone input away from the framework's adjacent rerun command block.
        BlockPos machinePos = helper.absolutePos(new BlockPos(4, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        RedstoneCircuit circuit = new RedstoneCircuit();
        int torch = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        circuit.setComponent(torch, RedstoneComponent.TORCH);
        circuit.getSlotData(torch).torchRotation = 1;
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        verifyConfiguredIoInputFaces(helper, machine, machinePos, ioStack, machineFacing,
                RelativeSide.values(), 0, () -> verifyIoFaceModeGating(helper, machine, machinePos, ioStack,
                        machineFacing));
    }

    /** Recursively checks each relative I/O face can sense a matching world source.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine receiving redstone inputs
     * @param machinePos machine block position
     * @param ioStack I/O Module stack whose face modes are changed
     * @param machineFacing machine's world-facing orientation
     * @param sides relative I/O faces under test
     * @param sideIndex next face index to test
     * @param onComplete continuation invoked after all faces pass
     */
    private static void verifyConfiguredIoInputFaces(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                      BlockPos machinePos, ItemStack ioStack, Direction machineFacing,
                                                      RelativeSide[] sides, int sideIndex,
                                                      Runnable onComplete) {
        if (sideIndex >= sides.length) {
            onComplete.run();
            return;
        }

        RelativeSide side = sides[sideIndex];
        int torch = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        for (RelativeSide configuredSide : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioStack, configuredSide, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioStack, side, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction worldDirection = side.toWorldDirection(machineFacing);
        BlockPos sourcePos = machinePos.relative(worldDirection);
        if (worldDirection.getAxis().isHorizontal()) {
            helper.getLevel().setBlock(sourcePos.below(), Blocks.STONE.defaultBlockState(), 3);
            helper.getLevel().setBlock(sourcePos.relative(worldDirection),
                    Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            helper.getLevel().setBlock(sourcePos, Blocks.REPEATER.defaultBlockState()
                    .setValue(RepeaterBlock.FACING, worldDirection)
                    .setValue(RepeaterBlock.POWERED, true), 3);
        } else {
            helper.getLevel().setBlock(sourcePos, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        }
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            boolean torchPowered = isTorchPowered(machine, helper.getLevel().registryAccess(), torch);
            boolean expectedTorchPowered = !worldDirection.getAxis().isHorizontal();
            if (machine.getRedstoneInputSignal(1) <= 0 || torchPowered != expectedTorchPowered) {
                helper.fail("The configured " + side + " face must read its signal with the expected circuit strength; " +
                        "input=" + machine.getRedstoneInputSignal(1) + ", torch powered=" + torchPowered +
                        ", expected torch powered=" + expectedTorchPowered);
                return;
            }

            helper.getLevel().setBlock(sourcePos, Blocks.AIR.defaultBlockState(), 3);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
                if (!isTorchPowered(machine, helper.getLevel().registryAccess(), torch)) {
                    helper.fail("The configured " + side + " input face must let the border torch relight");
                    return;
                }
                verifyConfiguredIoInputFaces(helper, machine, machinePos, ioStack, machineFacing,
                        sides, sideIndex + 1, onComplete);
            });
        });
    }

    /** Checks OUTPUT, OPEN, and DISABLED face modes against the same adjacent world source.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine receiving redstone inputs
     * @param machinePos machine block position
     * @param ioStack I/O Module stack whose front face mode is changed
     * @param machineFacing machine's world-facing orientation
     */
    private static void verifyIoFaceModeGating(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                BlockPos machinePos, ItemStack ioStack,
                                                Direction machineFacing) {
        BlockPos frontSource = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(frontSource.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(frontSource.relative(machineFacing), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(frontSource, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, machineFacing)
                .setValue(RepeaterBlock.POWERED, true), 3);

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int torch = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        if (!isTorchPowered(machine, helper.getLevel().registryAccess(), torch)) {
            helper.fail("OUTPUT must not feed the adjacent world signal back into the circuit");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            if (isTorchPowered(machine, helper.getLevel().registryAccess(), torch)) {
                helper.fail("OPEN must allow the adjacent world signal to turn off the torch after its delay");
                return;
            }

            IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
            machine.getModuleHandler().setStackInSlot(1, ioStack);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
                if (!isTorchPowered(machine, helper.getLevel().registryAccess(), torch)) {
                    helper.fail("DISABLED must block the adjacent world signal and let the torch relight");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks world input requires an adjacent I/O Module and reaches only its matching circuit edge.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void worldRedstoneInputUsesOnlyAdjacentIoAndMatchingGridEdge(GameTestHelper helper) {
        // Keep this test's redstone input away from the framework's adjacent rerun command block.
        BlockPos machinePos = helper.absolutePos(new BlockPos(4, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int topTorch = slot(RedstoneCircuit.GRID_WIDTH / 2, 0);
        int rightTorch = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(topTorch, RedstoneComponent.TORCH);
        circuit.getSlotData(topTorch).torchRotation = 0;
        circuit.getSlotData(topTorch).torchPowered = true;
        circuit.setComponent(rightTorch, RedstoneComponent.TORCH);
        circuit.getSlotData(rightTorch).torchRotation = 1;
        circuit.getSlotData(rightTorch).torchPowered = true;
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack adjacentIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(adjacentIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, adjacentIo);
        BlockPos frontSource = machinePos.relative(RelativeSide.FRONT.toWorldDirection(
                helper.getLevel().getBlockState(machinePos).getValue(MachineFrameworkBlock.FACING)));
        helper.getLevel().setBlock(frontSource.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(frontSource.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(frontSource, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            if (!isTorchPowered(machine, helper.getLevel().registryAccess(), topTorch)) {
                helper.fail("An IO Module on the right must not route its signal into the top circuit edge");
                return;
            }
            if (isTorchPowered(machine, helper.getLevel().registryAccess(), rightTorch)) {
                helper.fail("An adjacent right-side IO Module must route its input into the right circuit edge");
                return;
            }

            IoModuleItem.setFaceMode(adjacentIo, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
            machine.getModuleHandler().setStackInSlot(1, adjacentIo);
            ItemStack nonAdjacentIo = createConfiguredIoModule();
            IoModuleItem.setFaceMode(nonAdjacentIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
            machine.getModuleHandler().setStackInSlot(2, nonAdjacentIo);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

            helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
                if (!isTorchPowered(machine, helper.getLevel().registryAccess(), rightTorch)) {
                    helper.fail("A non-adjacent IO Module must not feed the Redstone Module's circuit edge");
                    return;
                }
                if (!isTorchPowered(machine, helper.getLevel().registryAccess(), topTorch)) {
                    helper.fail("A non-adjacent IO Module must not affect another circuit edge");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks an I/O Module above the Redstone Module routes world input to the top circuit edge.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void worldRedstoneInputFromIoAboveUsesTopCircuitEdge(GameTestHelper helper) {
        // Keep this test's redstone input away from the framework's adjacent rerun command block.
        BlockPos machinePos = helper.absolutePos(new BlockPos(4, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int topTorch = slot(RedstoneCircuit.GRID_WIDTH / 2, 0);
        int rightTorch = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(topTorch, RedstoneComponent.TORCH);
        circuit.getSlotData(topTorch).torchRotation = 0;
        circuit.getSlotData(topTorch).torchPowered = true;
        circuit.setComponent(rightTorch, RedstoneComponent.TORCH);
        circuit.getSlotData(rightTorch).torchRotation = 1;
        circuit.getSlotData(rightTorch).torchPowered = true;
        machine.getModuleHandler().setStackInSlot(13,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(4, ioStack);
        BlockPos sourcePos = machinePos.north();
        helper.getLevel().setBlock(sourcePos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(sourcePos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(sourcePos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            if (isTorchPowered(machine, helper.getLevel().registryAccess(), 13, topTorch)) {
                helper.fail("An IO Module above the Redstone Module must feed its top circuit edge");
                return;
            }
            if (!isTorchPowered(machine, helper.getLevel().registryAccess(), 13, rightTorch)) {
                helper.fail("The top-adjacent IO input must not affect the right circuit edge");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks I/O output faces expose only the adjacent circuit edge and never alter world blocks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioOutputFacesExposeOnlyAdjacentMatchingCircuitEdges(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        RedstoneCircuit weakerCircuit = new RedstoneCircuit();
        weakerCircuit.setComponent(slot(1, 2), RedstoneComponent.REDSTONE_BLOCK);
        for (int x = 2; x < RedstoneCircuit.GRID_WIDTH; x++) {
            weakerCircuit.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), weakerCircuit));

        RedstoneCircuit strongerCircuit = new RedstoneCircuit();
        strongerCircuit.setComponent(slot(4, 0), RedstoneComponent.REDSTONE_BLOCK);
        machine.getModuleHandler().setStackInSlot(2,
                createRedstoneModule(helper.getLevel().registryAccess(), strongerCircuit));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.BACK, IoModuleItem.FaceMode.OPEN);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.LEFT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos frontWorldPos = machinePos.relative(RelativeSide.FRONT.toWorldDirection(machineFacing));
        helper.getLevel().setBlock(frontWorldPos, Blocks.AIR.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        assertModuleOutput(helper, machine, 0, 3, 9,
                "The weaker circuit must expose its reduced east-edge strength");
        assertModuleOutput(helper, machine, 2, 0, 15,
                "The stronger circuit must expose its north-edge strength");
        assertModuleOutput(helper, machine, 1, IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT), 0,
                "A boundary wire must not propagate through an OUTPUT face");
        assertModuleOutput(helper, machine, 1, IoModuleItem.getRedstoneSignalChannel(RelativeSide.BACK), 0,
                "A boundary wire must not propagate through an OPEN face");
        assertModuleOutput(helper, machine, 1, IoModuleItem.getRedstoneSignalChannel(RelativeSide.LEFT), 0,
                "An INPUT face must not publish circuit output");
        assertModuleOutput(helper, machine, 1, IoModuleItem.getRedstoneSignalChannel(RelativeSide.RIGHT), 0,
                "A DISABLED face must not publish circuit output");
        if (!helper.getLevel().getBlockState(frontWorldPos).isAir()) {
            helper.fail("Publishing an I/O output must not place or replace a world block");
            return;
        }
        helper.succeed();
    }

    /** Checks I/O output is not routed through a module that is not adjacent to the Redstone Module.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioOutputDoesNotPassThroughNonAdjacentIoModules(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        RedstoneCircuit circuit = new RedstoneCircuit();
        int outputLever = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        circuit.setComponent(outputLever, RedstoneComponent.LEVER);
        circuit.getSlotData(outputLever).leverRotation = 1;
        circuit.setLeverState(outputLever, true);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(2, ioStack);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        assertModuleOutput(helper, machine, 2, IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT), 0,
                "A non-adjacent IO Module must not receive Redstone Module output");
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 0) {
            helper.fail("A non-adjacent IO Module must not emit the Redstone Module's signal into the world");
            return;
        }

        machine.setModuleData(2, IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT), 15);
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 0) {
            helper.fail("A non-adjacent IO Module must not emit stale signal data without a connected Redstone Module");
            return;
        }
        helper.succeed();
    }

    /** Checks circuit output is emitted on the I/O Module's configured world-facing side.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioOutputSignalUsesConfiguredWorldFace(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        RedstoneCircuit circuit = new RedstoneCircuit();
        int outputLever = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        circuit.setComponent(outputLever, RedstoneComponent.LEVER);
        circuit.getSlotData(outputLever).leverRotation = 1;
        circuit.setLeverState(outputLever, true);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        for (RelativeSide outputSide : RelativeSide.values()) {
            for (RelativeSide side : RelativeSide.values()) {
                IoModuleItem.setFaceMode(ioStack, side, side == outputSide
                        ? IoModuleItem.FaceMode.OUTPUT : IoModuleItem.FaceMode.DISABLED);
            }
            machine.getModuleHandler().setStackInSlot(1, ioStack);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

            Direction outputDirection = outputSide.toWorldDirection(machineFacing);
            for (Direction direction : Direction.values()) {
                int expected = direction == outputDirection ? 15 : 0;
                int actual = helper.getLevel().getSignal(machinePos, direction.getOpposite());
                if (actual != expected) {
                    helper.fail("I/O output " + outputSide + " should emit " + expected +
                            " toward " + direction + " but emitted " + actual);
                    return;
                }
            }
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        for (RelativeSide side : RelativeSide.values()) {
            if (side != RelativeSide.FRONT) {
                IoModuleItem.setFaceMode(ioStack, side, IoModuleItem.FaceMode.DISABLED);
            }
        }
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (helper.getLevel().getSignal(machinePos, machineFacing.getOpposite()) != 0) {
            helper.fail("An INPUT face must not emit a world redstone signal");
            return;
        }
        helper.succeed();
    }

    /** Checks changing circuit output updates an adjacent vanilla Redstone Lamp.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioOutputUpdatesAdjacentRedstoneLamp(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos lampPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(lampPos, Blocks.REDSTONE_LAMP.defaultBlockState(), 3);

        RedstoneCircuit circuit = new RedstoneCircuit();
        int outputLever = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        circuit.setComponent(outputLever, RedstoneComponent.LEVER);
        circuit.getSlotData(outputLever).leverRotation = 1;
        circuit.setLeverState(outputLever, true);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        if (helper.getLevel().getBlockState(lampPos).getValue(RedstoneLampBlock.LIT)) {
            helper.fail("A lamp must stay off while its I/O face is disabled");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (!helper.getLevel().getBlockState(lampPos).getValue(RedstoneLampBlock.LIT)) {
            helper.fail("A neighboring lamp must turn on when the configured output becomes powered");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (!helper.getLevel().getBlockState(lampPos).getValue(RedstoneLampBlock.LIT)) {
            helper.fail("An OPEN face must continue emitting its circuit output");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(5, () -> {
            if (helper.getLevel().getBlockState(lampPos).getValue(RedstoneLampBlock.LIT)) {
                helper.fail("A neighboring lamp must turn off after the configured output is removed");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a machine containing only a comparator circuit schedules evaluation every game tick.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void machineTicksComparatorOnlyCircuitsEveryGameTick(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        RedstoneCircuit circuit = new RedstoneCircuit();
        int comparator = slot(3, 3);
        circuit.setComponent(slot(2, 3), RedstoneComponent.REDSTONE_BLOCK);
        circuit.setComponent(comparator, RedstoneComponent.COMPARATOR);
        circuit.setRotation(comparator, 1);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);
        assertMachineComparatorOutput(helper, machine, helper.getLevel().registryAccess(), comparator, 0,
                "A comparator-only machine must not output before its scheduled tick");
        helper.runAfterDelay(1, () -> {
            RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);
            assertMachineComparatorOutput(helper, machine, helper.getLevel().registryAccess(), comparator, 0,
                    "A comparator-only machine must evaluate while the two-tick update is pending");
            helper.runAfterDelay(1, () -> {
                RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);
                assertMachineComparatorOutput(helper, machine, helper.getLevel().registryAccess(), comparator, 15,
                        "A comparator-only machine must apply the output on its due game tick");
                helper.succeed();
            });
        });
    }

    /** Checks adjacent Redstone Modules settle aligned wall signals and clear them when their source is removed.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void adjacentModulesSettleAlignedSignalsAndClearRemovedSources(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int torchAligned = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        int torchUnaligned = slot(RedstoneCircuit.GRID_WIDTH - 1, 1);
        RedstoneCircuit leftCircuit = new RedstoneCircuit();
        leftCircuit.setComponent(torchAligned, RedstoneComponent.TORCH);
        leftCircuit.getSlotData(torchAligned).torchRotation = 1;

        RedstoneCircuit middleCircuit = new RedstoneCircuit();
        for (int x = 0; x < RedstoneCircuit.GRID_WIDTH; x++) {
            middleCircuit.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }

        int sourceLever = slot(0, 2);
        RedstoneCircuit rightCircuit = new RedstoneCircuit();
        rightCircuit.setComponent(sourceLever, RedstoneComponent.LEVER);
        rightCircuit.setLeverState(sourceLever, true);
        rightCircuit.getSlotData(sourceLever).leverRotation = 3;

        var registries = helper.getLevel().registryAccess();
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(registries, leftCircuit));
        machine.getModuleHandler().setStackInSlot(1, createRedstoneModule(registries, middleCircuit));
        machine.getModuleHandler().setStackInSlot(2, createRedstoneModule(registries, rightCircuit));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            assertModuleOutput(helper, machine, 0, 3, 0,
                    "A higher-index source must turn off a torch at the matching shared-wall position");
            assertModuleOutput(helper, machine, 1, 2, 7,
                    "The middle module must publish its dust signal at the aligned west-edge position");

            ItemStack extinguishedTorchModule = machine.getModuleHandler().getStackInSlot(0).copy();
            RedstoneCircuit extinguishedCircuit = RedstoneCircuit.fromStack(
                    extinguishedTorchModule, helper.getLevel().registryAccess());
            if (extinguishedCircuit.getSlotData(torchAligned).torchPowered) {
                helper.fail("The aligned torch must latch OFF after receiving the shared-wall signal");
                return;
            }

            RedstoneCircuit unalignedCircuit = new RedstoneCircuit();
            unalignedCircuit.setComponent(torchUnaligned, RedstoneComponent.TORCH);
            unalignedCircuit.getSlotData(torchUnaligned).torchRotation = 1;
            machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(registries, unalignedCircuit));
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            assertModuleOutput(helper, machine, 0, 3, 15,
                    "A torch at a different edge position must remain lit");

            ItemStack rightModule = machine.getModuleHandler().getStackInSlot(2);
            ItemStackHandler rightInventory = RedstoneModuleItem.getRedstoneInventory(rightModule, registries);
            rightInventory.setStackInSlot(sourceLever, ItemStack.EMPTY);
            RedstoneModuleItem.saveRedstoneInventory(rightModule, rightInventory, registries);
            machine.getModuleHandler().setStackInSlot(2, rightModule);
            machine.getModuleHandler().setStackInSlot(0, extinguishedTorchModule);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

            assertModuleOutput(helper, machine, 0, 3, 0,
                    "The torch must remain off until its delayed response to source removal");
            helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
                assertModuleOutput(helper, machine, 0, 3, 15,
                        "Removing the source must clear the shared-wall signal and relight the attached torch");
                helper.succeed();
            });
        });
    }

    /** Checks a weakly powered shared wall does not energize wire in an adjacent module circuit.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void weaklyPoweredSharedWallDoesNotPowerAdjacentWire(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int weakWire = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit sender = new RedstoneCircuit();
        sender.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 2, 2), RedstoneComponent.REDSTONE_BLOCK);
        sender.setComponent(weakWire, RedstoneComponent.WIRE);

        int weakDustReceiver = slot(0, 2);
        RedstoneCircuit receiver = new RedstoneCircuit();
        receiver.setComponent(weakDustReceiver, RedstoneComponent.WIRE);

        var registries = helper.getLevel().registryAccess();
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(registries, sender));
        machine.getModuleHandler().setStackInSlot(1, createRedstoneModule(registries, receiver));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        if (machine.getModuleData(1, RedstoneCircuit.getBoundarySideIndex(Direction.WEST)) != 0) {
            helper.fail("A weakly powered shared wall must not power dust in the adjacent circuit");
            return;
        }
        helper.succeed();
    }

    /** Checks a strongly powered shared wall energizes wire in an adjacent module circuit.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void stronglyPoweredSharedWallPowersAdjacentWire(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int button = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit sender = new RedstoneCircuit();
        sender.setComponent(button, RedstoneComponent.BUTTON);
        sender.getSlotData(button).buttonRotation = 1;
        sender.pressButton(button, helper.getLevel().getGameTime());

        RedstoneCircuit receiver = new RedstoneCircuit();
        receiver.setComponent(slot(0, 2), RedstoneComponent.WIRE);
        var registries = helper.getLevel().registryAccess();
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(registries, sender));
        machine.getModuleHandler().setStackInSlot(1, createRedstoneModule(registries, receiver));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        if (machine.getModuleData(1, RedstoneCircuit.getBoundarySideIndex(Direction.WEST)) != 15) {
            helper.fail("A wall strongly powered by an attached button must power adjacent dust");
            return;
        }
        helper.succeed();
    }

    /** Checks an OPEN output face cannot feed its own boundary wire through weak world dust power.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE,
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void openIoOutputCannotWeaklyPowerItsOwnBoundaryWire(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        var machineState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlock(machinePos, machineState, 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        BlockPos dustPos = machinePos.north();
        BlockPos externalSourcePos = dustPos.north();
        helper.getLevel().setBlock(dustPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(dustPos, Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
        helper.getLevel().setBlock(externalSourcePos, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);

        RedstoneCircuit poweredCircuit = new RedstoneCircuit();
        int outputSource = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        poweredCircuit.setComponent(outputSource, RedstoneComponent.LEVER);
        poweredCircuit.getSlotData(outputSource).leverRotation = 1;
        poweredCircuit.setLeverState(outputSource, true);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), poweredCircuit));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
            helper.fail("The internal source must power the OPEN I/O output and outside dust");
            return;
        }

        RedstoneCircuit circuitWithoutSource = new RedstoneCircuit();
        circuitWithoutSource.setComponent(outputSource, RedstoneComponent.WIRE);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuitWithoutSource));
        helper.getLevel().setBlock(externalSourcePos, Blocks.AIR.defaultBlockState(), 3);
        if (helper.getLevel().getSignal(dustPos, Direction.NORTH) <= 0) {
            helper.fail("The outside dust must remain powered by the machine while feedback is checked");
            return;
        }

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 0) {
            helper.fail("Weak outside dust power must not feed back into the boundary wire; output=" +
                    machine.getRedstoneOutputSignal(Direction.NORTH) + ", weak input=" +
                    machine.getRedstoneInputSignal(1) + ", direct input=" + machine.getStrongRedstoneInputSignal(1));
            return;
        }
        helper.succeed();
    }

    /** Checks dust from one OPEN output cannot feed a second OPEN I/O circuit edge.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE,
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void openIoOutputDustCannotPowerAnotherOpenIoCircuitEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        var machineState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlock(machinePos, machineState, 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int redstoneModuleSlot = MachineGridLayout.STANDARD_COLUMN_COUNT + 1;
        int outputIoSlot = 1;
        int inputIoSlot = MachineGridLayout.STANDARD_COLUMN_COUNT * 2 + 1;
        int outputEdgeWire = slot(4, 0);
        int inputEdgeRepeater = slot(4, RedstoneCircuit.GRID_HEIGHT - 1);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(slot(4, 1), RedstoneComponent.REDSTONE_BLOCK);
        circuit.setComponent(outputEdgeWire, RedstoneComponent.REPEATER);
        circuit.setRotation(outputEdgeWire, 0);
        circuit.setComponent(inputEdgeRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(inputEdgeRepeater, 0);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack outputIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(outputIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(outputIoSlot, outputIo);
        ItemStack inputIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(inputIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(inputIoSlot, inputIo);

        BlockPos externalDust = machinePos.north();
        helper.getLevel().setBlock(externalDust.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(externalDust, Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(3, () -> {
            RedstoneCircuit evaluatedCircuit = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(redstoneModuleSlot), helper.getLevel().registryAccess());
            var repeaterData = evaluatedCircuit.getSlotData(inputEdgeRepeater);
            if (machine.getRedstoneOutputSignal(Direction.NORTH) != 15 ||
                    helper.getLevel().getSignal(externalDust, Direction.NORTH) <= 0 ||
                    machine.getRedstoneInputSignal(inputIoSlot) <= 0 ||
                    repeaterData.inputStrength != 0 || repeaterData.repeaterPowered) {
                helper.fail("Weak dust between two OPEN I/O ports must not energize the circuit edge; output=" +
                        machine.getRedstoneOutputSignal(Direction.NORTH) +
                        ", dust=" + helper.getLevel().getSignal(externalDust, Direction.NORTH) +
                        ", weak input=" + machine.getRedstoneInputSignal(inputIoSlot) +
                        ", repeater input=" + repeaterData.inputStrength +
                        ", repeater powered=" + repeaterData.repeaterPowered);
                return;
            }

            helper.getLevel().setBlock(externalDust, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            helper.runAfterDelay(1, () -> {
                RedstoneCircuit afterRedstoneBlock = RedstoneCircuit.fromStack(
                        machine.getModuleHandler().getStackInSlot(redstoneModuleSlot),
                        helper.getLevel().registryAccess());
                var edgeRepeater = afterRedstoneBlock.getSlotData(inputEdgeRepeater);
                if (machine.getRedstoneInputSignal(inputIoSlot) <= 0 || edgeRepeater.inputStrength != 0 ||
                        edgeRepeater.repeaterPowered) {
                    helper.fail("A redstone block may be seen as world input, but must not inject into a circuit " +
                            "edge; weak input=" + machine.getRedstoneInputSignal(inputIoSlot) +
                            ", repeater input=" + edgeRepeater.inputStrength +
                            ", repeater powered=" + edgeRepeater.repeaterPowered);
                    return;
                }
                helper.succeed();
            });
        });
    }


    /** Checks a powered world repeater feeds the adjacent I/O boundary wire and bottom circuit edge.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void poweredRepeaterFeedsBottomAdjacentIoBoundaryWire(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        var machineState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlock(machinePos, machineState, 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        int ioModuleSlot = MachineGridLayout.STANDARD_COLUMN_COUNT;

        BlockPos repeaterPos = machinePos.north();
        helper.getLevel().setBlock(repeaterPos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(repeaterPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(repeaterPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);

        RedstoneCircuit circuit = new RedstoneCircuit();
        for (int row = 0; row < RedstoneCircuit.GRID_HEIGHT; row++) {
            circuit.setComponent(slot(5, row), RedstoneComponent.WIRE);
        }
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioModuleSlot, ioStack);

        helper.runAfterDelay(10, () -> {
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            int inputSignal = machine.getStrongRedstoneInputSignal(ioModuleSlot);
            int bottomEdgeSignal = machine.getModuleData(0,
                    RedstoneCircuit.getBoundarySideIndex(Direction.SOUTH));
            int topEdgeSignal = machine.getModuleData(0,
                    RedstoneCircuit.getBoundarySideIndex(Direction.NORTH));
            boolean repeaterPowered = helper.getLevel().getBlockState(repeaterPos).getValue(RepeaterBlock.POWERED);
            if (!repeaterPowered || inputSignal != 15 ||
                    bottomEdgeSignal != 15 || topEdgeSignal != 10) {
                helper.fail("A normally powered repeater through the RIGHT OPEN face must energize the bottom " +
                        "circuit edge and propagate through internal dust; repeater=" + repeaterPowered +
                        ", direct input=" + inputSignal + ", bottom edge output=" + bottomEdgeSignal +
                        ", top edge output=" + topEdgeSignal);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks an inward-facing boundary repeater powers internal dust and publishes its attenuated edge signal.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 30)
    public static void boundaryRepeaterPowersInternalDust(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        int ioModuleSlot = MachineGridLayout.STANDARD_COLUMN_COUNT;

        BlockPos inputRepeater = machinePos.north();
        helper.getLevel().setBlock(inputRepeater.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputRepeater.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputRepeater, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);

        RedstoneCircuit circuit = new RedstoneCircuit();
        int boundaryRepeater = slot(5, RedstoneCircuit.GRID_HEIGHT - 1);
        circuit.setComponent(boundaryRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(boundaryRepeater, 0);
        for (int row = 0; row < RedstoneCircuit.GRID_HEIGHT - 1; row++) {
            circuit.setComponent(slot(5, row), RedstoneComponent.WIRE);
        }
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioModuleSlot, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(10, () -> {
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            RedstoneCircuit evaluatedCircuit = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(0), helper.getLevel().registryAccess());
            int topEdgeSignal = machine.getModuleData(0,
                    RedstoneCircuit.getBoundarySideIndex(Direction.NORTH));
            var repeaterData = evaluatedCircuit.getSlotData(boundaryRepeater);
            if (!repeaterData.repeaterPowered || topEdgeSignal != 11) {
                helper.fail("An inward-facing boundary repeater must power and send dust through the circuit; " +
                        "direct input=" + machine.getStrongRedstoneInputSignal(ioModuleSlot) +
                        ", repeater powered=" + repeaterData.repeaterPowered +
                        ", scheduled time=" + repeaterData.repeaterScheduledGameTime +
                        ", top edge output=" + topEdgeSignal);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks an inward-facing boundary comparator powers internal dust after its scheduled update.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 30)
    public static void boundaryComparatorPowersInternalDust(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        int ioModuleSlot = MachineGridLayout.STANDARD_COLUMN_COUNT;

        BlockPos inputRepeater = machinePos.north();
        helper.getLevel().setBlock(inputRepeater.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputRepeater.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputRepeater, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);

        RedstoneCircuit circuit = new RedstoneCircuit();
        int boundaryComparator = slot(5, RedstoneCircuit.GRID_HEIGHT - 1);
        circuit.setComponent(boundaryComparator, RedstoneComponent.COMPARATOR);
        circuit.setRotation(boundaryComparator, 0);
        for (int row = 0; row < RedstoneCircuit.GRID_HEIGHT - 1; row++) {
            circuit.setComponent(slot(5, row), RedstoneComponent.WIRE);
        }
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioModuleSlot, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(10, () -> {
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            RedstoneCircuit evaluatedCircuit = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(0), helper.getLevel().registryAccess());
            int topEdgeSignal = machine.getModuleData(0,
                    RedstoneCircuit.getBoundarySideIndex(Direction.NORTH));
            var comparatorData = evaluatedCircuit.getSlotData(boundaryComparator);
            if (comparatorData.outputSignal != 15 || topEdgeSignal != 11) {
                helper.fail("An inward-facing boundary comparator must power and send dust through the circuit; " +
                        "direct input=" + machine.getStrongRedstoneInputSignal(ioModuleSlot) +
                        ", comparator output=" + comparatorData.outputSignal +
                        ", scheduled time=" + comparatorData.comparatorScheduledGameTime +
                        ", top edge output=" + topEdgeSignal);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a repeater input can read weak power from a shared wall even when adjacent dust cannot.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void weaklyPoweredSharedWallCanPowerRepeaterInput(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        RedstoneCircuit sender = new RedstoneCircuit();
        sender.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 2, 2), RedstoneComponent.REDSTONE_BLOCK);
        sender.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 1, 2), RedstoneComponent.WIRE);

        int repeater = slot(0, 2);
        RedstoneCircuit receiver = new RedstoneCircuit();
        receiver.setComponent(repeater, RedstoneComponent.REPEATER);
        receiver.setRotation(repeater, 1);
        for (int x = 1; x < RedstoneCircuit.GRID_WIDTH; x++) {
            receiver.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }

        var registries = helper.getLevel().registryAccess();
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(registries, sender));
        machine.getModuleHandler().setStackInSlot(1, createRedstoneModule(registries, receiver));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(3, () -> {
            if (machine.getModuleData(1, RedstoneCircuit.getBoundarySideIndex(Direction.EAST)) <= 0) {
                helper.fail("A repeater facing away from a weakly powered wall must be able to read it");
                return;
            }
            helper.succeed();
        });
    }

    /** Creates a Redstone Module stack populated from the supplied circuit design.
     *
     * @param registries registry access used to serialize component items
     * @param circuit circuit whose components are installed into the module
     * @return configured Redstone Module stack
     */
    private static ItemStack createRedstoneModule(HolderLookup.Provider registries, RedstoneCircuit circuit) {
        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(moduleStack, registries);
        for (int slot = 0; slot < RedstoneCircuit.GRID_SIZE; slot++) {
            RedstoneComponent component = circuit.getComponent(slot);
            if (component != null) {
                inventory.setStackInSlot(slot, new ItemStack(componentItem(component)));
            }
        }
        circuit.toStack(moduleStack);
        RedstoneModuleItem.saveRedstoneInventory(moduleStack, inventory, registries);
        return moduleStack;
    }

    /** Creates an I/O Module stack with each face initially disabled.
     *
     * @return configured I/O Module stack
     */
    private static ItemStack createConfiguredIoModule() {
        ItemStack moduleStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(moduleStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        return moduleStack;
    }

    /** Resolves the vanilla or mod item used to place the requested circuit component.
     *
     * @param component component to represent in the inventory
     * @return corresponding component item
     */
    private static Item componentItem(RedstoneComponent component) {
        return switch (component) {
            case WIRE -> Items.REDSTONE;
            case REPEATER -> Items.REPEATER;
            case COMPARATOR -> Items.COMPARATOR;
            case TORCH -> Items.REDSTONE_TORCH;
            case LEVER -> Items.LEVER;
            case BUTTON -> Items.STONE_BUTTON;
            case OBSERVER -> Items.OBSERVER;
            case SIGNAL_SOURCE -> ModItems.SIGNAL_SOURCE.get();
            case BLOCK_DETECTOR -> ModItems.BLOCK_DETECTOR.get();
            case ITEM_DETECTOR -> ModItems.ITEM_DETECTOR.get();
            case ENTITY_DETECTOR -> ModItems.ENTITY_DETECTOR.get();
            case REDSTONE_BLOCK -> Items.REDSTONE_BLOCK;
            case WALL -> ModItems.SCRAP_BLOCK_ITEM.get();
        };
    }

    /** Converts circuit coordinates to the row-major component slot index.
     *
     * @param x zero-based circuit column
     * @param y zero-based circuit row
     * @return row-major component slot index
     */
    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }

    /** Checks a circuit Comparator output against the expected strength.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine containing the Redstone Module
     * @param registries registry access used to read the circuit data
     * @param comparator comparator grid slot
     * @param expected expected output strength
     * @param message failure message when the strength differs
     */
    private static void assertMachineComparatorOutput(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                      HolderLookup.Provider registries, int comparator,
                                                      int expected, String message) {
        RedstoneCircuit circuit = RedstoneCircuit.fromStack(machine.getModuleHandler().getStackInSlot(0), registries);
        var data = circuit.getSlotData(comparator);
        int actual = data == null ? 0 : data.outputSignal;
        if (actual != expected) {
            helper.fail(message + "; expected " + expected + " but got " + actual);
        }
    }

    /** Checks whether a torch in the primary Redstone Module is latched on.
     *
     * @param machine machine containing the Redstone Module
     * @param registries registry access used to deserialize the circuit
     * @param torchSlot torch grid slot
     * @return whether the torch is powered
     */
    private static boolean isTorchPowered(MachineFrameworkBlockEntity machine, HolderLookup.Provider registries,
                                          int torchSlot) {
        return isTorchPowered(machine, registries, 0, torchSlot);
    }

    /** Checks whether a torch in the selected Redstone Module is latched on.
     *
     * @param machine machine containing the Redstone Module
     * @param registries registry access used to deserialize the circuit
     * @param moduleSlot Redstone Module grid slot
     * @param torchSlot torch grid slot within that module's circuit
     * @return whether the torch is powered
     */
    private static boolean isTorchPowered(MachineFrameworkBlockEntity machine, HolderLookup.Provider registries,
                                          int moduleSlot, int torchSlot) {
        RedstoneCircuit circuit = RedstoneCircuit.fromStack(
                machine.getModuleHandler().getStackInSlot(moduleSlot), registries);
        var torch = circuit.getSlotData(torchSlot);
        return torch != null && torch.torchPowered;
    }

    /** Checks a stored module output channel against the expected signal strength.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine whose module data is checked
     * @param moduleSlot module grid slot
     * @param channel status channel index
     * @param expected expected signal strength
     * @param message failure message when the value differs
     */
    private static void assertModuleOutput(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                           int moduleSlot, int channel, int expected, String message) {
        int actual = machine.getModuleData(moduleSlot, channel);
        if (actual != expected) {
            helper.fail(message + "; expected " + expected + " but got " + actual);
        }
    }
}