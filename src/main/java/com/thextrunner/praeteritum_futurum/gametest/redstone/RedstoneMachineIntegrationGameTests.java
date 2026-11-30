package com.thextrunner.praeteritum_futurum.gametest.redstone;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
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
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@PrefixGameTestTemplate(false)
public class RedstoneMachineIntegrationGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void adjacentMachineOutputFeedsConfiguredInputFace(GameTestHelper helper) {
        BlockPos sourcePos = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos receiverPos = sourcePos.north();
        var northFacingState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlock(sourcePos, northFacingState, 3);
        helper.getLevel().setBlock(receiverPos, northFacingState, 3);
        if (!(helper.getLevel().getBlockEntity(sourcePos) instanceof MachineFrameworkBlockEntity sourceMachine) ||
            !(helper.getLevel().getBlockEntity(receiverPos) instanceof MachineFrameworkBlockEntity receiverMachine)) {
            helper.fail("Both adjacent machines must create their block entities");
            return;
        }

        RedstoneCircuit sourceCircuit = new RedstoneCircuit();
        sourceCircuit.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 1, 2), RedstoneComponent.REDSTONE_BLOCK);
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

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), sourcePos, sourceMachine);
        if (sourceMachine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
            helper.fail("The source machine must emit its configured front output toward the receiver");
            return;
        }
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), receiverPos, receiverMachine);
        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            if (isTorchPowered(receiverMachine, helper.getLevel().registryAccess(), borderTorch)) {
                helper.fail("The receiver's configured BACK input must turn off its right-border torch");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioConfiguredFacesGateWorldRedstoneInputs(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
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

        BlockPos sourcePos = machinePos.relative(side.toWorldDirection(machineFacing));
        helper.getLevel().setBlock(sourcePos, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(RedstoneCircuit.TORCH_DELAY_GAME_TICKS + 1, () -> {
            if (isTorchPowered(machine, helper.getLevel().registryAccess(), torch)) {
                helper.fail("The configured " + side + " input face must turn off the border torch");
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

    private static void verifyIoFaceModeGating(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                BlockPos machinePos, ItemStack ioStack,
                                                Direction machineFacing) {
        BlockPos frontSource = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(frontSource, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);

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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void worldRedstoneInputUsesOnlyAdjacentIoAndMatchingGridEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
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
        helper.getLevel().setBlock(frontSource, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void worldRedstoneInputFromIoAboveUsesTopCircuitEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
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
        IoModuleItem.setFaceMode(ioStack, RelativeSide.UP, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(4, ioStack);
        BlockPos sourcePos = machinePos.above();
        helper.getLevel().setBlock(sourcePos, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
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
        assertModuleOutput(helper, machine, 1, IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT), 9,
                "An OUTPUT face must expose only the adjacent circuit edge facing its IO Module");
        assertModuleOutput(helper, machine, 1, IoModuleItem.getRedstoneSignalChannel(RelativeSide.BACK), 9,
                "An OPEN face must expose only the adjacent circuit edge facing its IO Module");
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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioOutputDoesNotPassThroughNonAdjacentIoModules(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 1, 2), RedstoneComponent.REDSTONE_BLOCK);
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
        helper.succeed();
    }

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
        circuit.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 1, 2), RedstoneComponent.REDSTONE_BLOCK);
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
        circuit.setComponent(slot(RedstoneCircuit.GRID_WIDTH - 1, 2), RedstoneComponent.REDSTONE_BLOCK);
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

    private static ItemStack createConfiguredIoModule() {
        ItemStack moduleStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(moduleStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        return moduleStack;
    }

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
            case REDSTONE_BLOCK -> Items.REDSTONE_BLOCK;
            case WALL -> ModItems.SCRAP_BLOCK_ITEM.get();
        };
    }

    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }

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

    private static boolean isTorchPowered(MachineFrameworkBlockEntity machine, HolderLookup.Provider registries,
                                          int torchSlot) {
        return isTorchPowered(machine, registries, 0, torchSlot);
    }

    private static boolean isTorchPowered(MachineFrameworkBlockEntity machine, HolderLookup.Provider registries,
                                          int moduleSlot, int torchSlot) {
        RedstoneCircuit circuit = RedstoneCircuit.fromStack(
                machine.getModuleHandler().getStackInSlot(moduleSlot), registries);
        var torch = circuit.getSlotData(torchSlot);
        return torch != null && torch.torchPowered;
    }

    private static void assertModuleOutput(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                           int moduleSlot, int channel, int expected, String message) {
        int actual = machine.getModuleData(moduleSlot, channel);
        if (actual != expected) {
            helper.fail(message + "; expected " + expected + " but got " + actual);
        }
    }
}