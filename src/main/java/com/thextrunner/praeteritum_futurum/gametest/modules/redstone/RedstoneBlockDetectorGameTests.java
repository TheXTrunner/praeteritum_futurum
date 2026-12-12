package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundRedstoneConfigPacket;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuitState;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@PrefixGameTestTemplate(false)
public class RedstoneBlockDetectorGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockDetectorReadsMatchingBlockThroughAdjacentIo(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos.north(), Blocks.STONE.defaultBlockState(), 3);
        int detectorSlot = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuit.setBlockDetectorTarget(detectorSlot, BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString());
        for (int x = 0; x < RedstoneCircuit.GRID_WIDTH - 1; x++) {
            circuit.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        RedstoneCircuit evaluated = RedstoneCircuit.fromStack(
                machine.getModuleHandler().getStackInSlot(0), helper.getLevel().registryAccess());
        if (!BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString()
                .equals(evaluated.getSlotData(detectorSlot).blockDetectorTarget) ||
                !isDetectorPowered(machine) ||
                machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST)) != 0) {
            helper.fail("A matching block must power the circuit inward without powering the sensing edge");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockDetectorDoesNotPowerItsSensingIoButPowersCircuitInward(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        var machineState = helper.getLevel().getBlockState(machinePos);
        var facing = machineState.getValue(MachineFrameworkBlock.FACING);
        helper.getLevel().setBlock(machinePos.relative(facing), Blocks.STONE.defaultBlockState(), 3);

        int detectorSlot = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuit.setBlockDetectorTarget(detectorSlot, BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString());
        for (int x = 0; x < RedstoneCircuit.GRID_WIDTH - 1; x++) {
            circuit.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        if (!isDetectorPowered(machine)) {
            helper.fail("A matching detector must power the circuit on its inward side");
            return;
        }
        int frontChannel = IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT);
        var outputDirection = RelativeSide.FRONT.toWorldDirection(facing);
        if (machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST)) != 0 ||
                machine.getModuleData(1, frontChannel) != 0 || machine.getRedstoneOutputSignal(outputDirection) != 0) {
            helper.fail("A detector must not send its sensed signal back through its adjacent OPEN IO Module");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockDetectorRequiresAnAdjacentEnabledIoAndMatchingBlock(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos.north(), Blocks.STONE.defaultBlockState(), 3);
        int detectorSlot = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuit.setBlockDetectorTarget(detectorSlot, BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString());
        for (int x = 0; x < RedstoneCircuit.GRID_WIDTH - 1; x++) {
            circuit.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack ioStack = createConfiguredIoModule();
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (isDetectorPowered(machine)) {
            helper.fail("A disabled IO face must not activate a block detector");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (!isDetectorPowered(machine)) {
            helper.fail("An OPEN IO face must be observed by a block detector");
            return;
        }

        machine.getModuleHandler().setStackInSlot(1, ItemStack.EMPTY);
        machine.getModuleHandler().setStackInSlot(2, ioStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (isDetectorPowered(machine)) {
            helper.fail("A non-adjacent IO Module must not activate the block detector");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        machine.getModuleHandler().setStackInSlot(2, ItemStack.EMPTY);
        helper.getLevel().setBlock(machinePos.north(), Blocks.DIRT.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (isDetectorPowered(machine)) {
            helper.fail("A different block on the observed face must not match the configured target");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockDetectorTargetPersistsButMatchIsRecomputed(GameTestHelper helper) {
        int detectorSlot = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        String target = BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString();
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuit.setBlockDetectorTarget(detectorSlot, target);
        circuit.setBlockDetectorSensingSide(detectorSlot,
                RedstoneCircuit.getBlockDetectorSideIndex(Direction.EAST));
        circuit.setBlockDetectorPowered(detectorSlot, true);

        RedstoneCircuit restored = RedstoneCircuit.deserializeNBT(circuit.serializeNBT());
        if (!target.equals(restored.getSlotData(detectorSlot).blockDetectorTarget) ||
                restored.getBlockDetectorSensingSide(detectorSlot) !=
                        RedstoneCircuit.getBlockDetectorSideIndex(Direction.EAST) ||
                restored.getSlotData(detectorSlot).blockDetectorPowered) {
            helper.fail("The detector target and sensing side should persist while transient match state resets on load");
            return;
        }

        CompoundTag legacyTag = circuit.serializeNBT();
        legacyTag.getList("Slots", 10).getCompound(0).remove("BlockDetectorSensingSide");
        RedstoneCircuit legacyCircuit = RedstoneCircuit.deserializeNBT(legacyTag);
        if (legacyCircuit.getBlockDetectorSensingSide(detectorSlot) !=
                RedstoneCircuit.BLOCK_DETECTOR_SIDE_LEGACY_AUTO) {
            helper.fail("A circuit saved before side selection should retain legacy automatic sensing");
            return;
        }

        RedstoneCircuit signalCircuit = new RedstoneCircuit();
        int wireSlot = slot(RedstoneCircuit.GRID_WIDTH - 2, 2);
        signalCircuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        signalCircuit.setBlockDetectorTarget(detectorSlot, target);
        signalCircuit.setBlockDetectorPowered(detectorSlot, true);
        signalCircuit.setComponent(wireSlot, RedstoneComponent.WIRE);
        int[] outputs = signalCircuit.propagateSignals(null);
        if (signalCircuit.getSlotData(wireSlot).signalStrength != 15 || outputs[3] != 0) {
            helper.fail("A matching detector must power inward through dust without outputting directly through its edge");
            return;
        }
        RedstoneCircuitState synchronizedState = RedstoneCircuitState.deserializeNBT(
                new RedstoneCircuitState(signalCircuit).serializeNBT());
        if (!target.equals(synchronizedState.getBlockDetectorTarget(detectorSlot)) ||
                synchronizedState.getBlockDetectorSensingSide(detectorSlot) !=
                        RedstoneCircuit.BLOCK_DETECTOR_SIDE_UNSELECTED ||
                !synchronizedState.isBlockDetectorPowered(detectorSlot)) {
            helper.fail("The detector target, sensing-side state, and live match must reach the configuration screen");
            return;
        }

        if (!new ServerboundRedstoneConfigPacket(0, 0,
                ServerboundRedstoneConfigPacket.ACTION_SET_BLOCK_DETECTOR_TARGET, -1, target, BlockPos.ZERO).isValid() ||
                !new ServerboundRedstoneConfigPacket(0, 0,
                        ServerboundRedstoneConfigPacket.ACTION_SET_BLOCK_DETECTOR_TARGET, -1, "", BlockPos.ZERO).isValid() ||
                new ServerboundRedstoneConfigPacket(0, 0,
                        ServerboundRedstoneConfigPacket.ACTION_SET_BLOCK_DETECTOR_TARGET, -1, "invalid id", BlockPos.ZERO).isValid()) {
            helper.fail("The detector configuration packet must accept valid targets and clearing, and reject malformed IDs");
            return;
        }
        if (!new ServerboundRedstoneConfigPacket(0, 0,
                ServerboundRedstoneConfigPacket.ACTION_CYCLE_BLOCK_DETECTOR_SENSING_SIDE, BlockPos.ZERO).isValid() ||
                new ServerboundRedstoneConfigPacket(0, 0,
                        ServerboundRedstoneConfigPacket.ACTION_CYCLE_BLOCK_DETECTOR_SENSING_SIDE,
                        -1, target, BlockPos.ZERO).isValid()) {
            helper.fail("The sensing-side action must accept an empty payload and reject target data");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void cornerBlockDetectorSelectsOneSensingRoute(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos northTarget = machinePos.north();
        BlockPos westTarget = machinePos.relative(RelativeSide.RIGHT.toWorldDirection(Direction.NORTH));
        int redstoneModuleSlot = 13;
        int northIoSlot = 4;
        int westIoSlot = 12;
        int detectorSlot = slot(0, 0);
        int northEdgeWireSlot = slot(1, 0);
        int westEdgeWireSlot = slot(0, 1);
        String targetId = BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString();

        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuit.setBlockDetectorTarget(detectorSlot, targetId);
        circuit.setComponent(northEdgeWireSlot, RedstoneComponent.WIRE);
        circuit.setComponent(westEdgeWireSlot, RedstoneComponent.WIRE);

        ItemStack northIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(northIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        ItemStack westIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(westIo, RelativeSide.RIGHT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, createRedstoneModule(
                helper.getLevel().registryAccess(), circuit));
        machine.getModuleHandler().setStackInSlot(northIoSlot, northIo);
        machine.getModuleHandler().setStackInSlot(westIoSlot, westIo);

        helper.getLevel().setBlock(northTarget, Blocks.STONE.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.NORTH) != 0 ||
                getEdgeSignal(machine, redstoneModuleSlot, Direction.WEST) != 0) {
            helper.fail("A new corner detector should remain inactive until a sensing side is selected");
            return;
        }

        ItemStack redstoneStack = machine.getModuleHandler().getStackInSlot(redstoneModuleSlot).copy();
        RedstoneCircuit selectedCircuit = RedstoneCircuit.fromStack(redstoneStack, helper.getLevel().registryAccess());
        selectedCircuit.cycleBlockDetectorSensingSide(detectorSlot);
        if (selectedCircuit.getBlockDetectorSensingSide(detectorSlot) !=
                RedstoneCircuit.getBlockDetectorSideIndex(Direction.NORTH)) {
            helper.fail("The first sensing-side cycle should select the north edge of a north-west corner detector");
            return;
        }
        selectedCircuit.toStack(redstoneStack);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, redstoneStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.NORTH) == 0) {
            helper.fail("A detector selected for the north edge should detect its north-adjacent IO route");
            return;
        }

        helper.getLevel().setBlock(northTarget, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(westTarget, Blocks.STONE.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.NORTH) != 0 ||
                getEdgeSignal(machine, redstoneModuleSlot, Direction.WEST) != 0) {
            helper.fail("A match through the unselected west IO route must not activate a north-selected detector");
            return;
        }

        redstoneStack = machine.getModuleHandler().getStackInSlot(redstoneModuleSlot).copy();
        selectedCircuit = RedstoneCircuit.fromStack(redstoneStack, helper.getLevel().registryAccess());
        selectedCircuit.cycleBlockDetectorSensingSide(detectorSlot);
        if (selectedCircuit.getBlockDetectorSensingSide(detectorSlot) !=
                RedstoneCircuit.getBlockDetectorSideIndex(Direction.WEST)) {
            helper.fail("The next sensing-side cycle should select the west edge");
            return;
        }
        selectedCircuit.toStack(redstoneStack);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, redstoneStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.WEST) == 0) {
            helper.fail("The sensing-side cycle should select the west route and detect its matching block");
            return;
        }

        redstoneStack = machine.getModuleHandler().getStackInSlot(redstoneModuleSlot).copy();
        selectedCircuit = RedstoneCircuit.fromStack(redstoneStack, helper.getLevel().registryAccess());
        selectedCircuit.getSlotData(detectorSlot).blockDetectorSensingSide =
                RedstoneCircuit.BLOCK_DETECTOR_SIDE_LEGACY_AUTO;
        selectedCircuit.toStack(redstoneStack);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, redstoneStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.WEST) == 0) {
            helper.fail("Legacy corner detectors should keep checking either adjacent IO route");
            return;
        }

        redstoneStack = machine.getModuleHandler().getStackInSlot(redstoneModuleSlot).copy();
        selectedCircuit = RedstoneCircuit.fromStack(redstoneStack, helper.getLevel().registryAccess());
        selectedCircuit.setBlockDetectorSensingSide(detectorSlot,
                RedstoneCircuit.getBlockDetectorSideIndex(Direction.WEST));
        selectedCircuit.toStack(redstoneStack);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, redstoneStack);
        machine.getModuleHandler().setStackInSlot(westIoSlot, ItemStack.EMPTY);
        helper.getLevel().setBlock(northTarget, Blocks.STONE.defaultBlockState(), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.NORTH) == 0) {
            helper.fail("With only one adjacent IO Module, the detector should automatically use it");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE,
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void cornerBlockDetectorRoutesToSelectedIoAndOpenCanRouteBack(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        int redstoneModuleSlot = 13;
        int northIoSlot = 4;
        int westIoSlot = 12;
        int detectorSlot = slot(0, 0);
        int westEdgeWireSlot = slot(0, 2);
        int northEdgeWireSlot = slot(2, 0);
        int frontChannel = IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT);

        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuit.setBlockDetectorTarget(detectorSlot, BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString());
        circuit.setBlockDetectorSensingSide(detectorSlot,
                RedstoneCircuit.getBlockDetectorSideIndex(Direction.NORTH));
        circuit.setComponent(westEdgeWireSlot, RedstoneComponent.WIRE);
        circuit.setComponent(northEdgeWireSlot, RedstoneComponent.WIRE);
        circuit.setComponent(slot(1, 0), RedstoneComponent.WIRE);
        circuit.setComponent(slot(0, 1), RedstoneComponent.WIRE);
        circuit.setComponent(slot(1, 1), RedstoneComponent.WIRE);
        circuit.setComponent(slot(1, 2), RedstoneComponent.WIRE);
        circuit.setComponent(slot(2, 1), RedstoneComponent.WIRE);

        ItemStack northIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(northIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        ItemStack westIo = createConfiguredIoModule();
        IoModuleItem.setFaceMode(westIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, createRedstoneModule(
                helper.getLevel().registryAccess(), circuit));
        machine.getModuleHandler().setStackInSlot(northIoSlot, northIo);
        machine.getModuleHandler().setStackInSlot(westIoSlot, westIo);
        helper.getLevel().setBlock(machinePos.north(), Blocks.STONE.defaultBlockState(), 3);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getEdgeSignal(machine, redstoneModuleSlot, Direction.WEST) == 0 ||
                machine.getModuleData(westIoSlot, frontChannel) != 0 ||
                machine.getModuleData(northIoSlot, frontChannel) != 0) {
            helper.fail("A matching detector may light boundary dust, but dust alone must not emit through an IO face");
            return;
        }

        RedstoneCircuit circuitWithWestRepeater = new RedstoneCircuit();
        circuitWithWestRepeater.setComponent(detectorSlot, RedstoneComponent.BLOCK_DETECTOR);
        circuitWithWestRepeater.setBlockDetectorTarget(
                detectorSlot, BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString());
        circuitWithWestRepeater.setBlockDetectorSensingSide(detectorSlot,
                RedstoneCircuit.getBlockDetectorSideIndex(Direction.NORTH));
        circuitWithWestRepeater.setComponent(westEdgeWireSlot, RedstoneComponent.REPEATER);
        circuitWithWestRepeater.setRotation(westEdgeWireSlot, 3);
        circuitWithWestRepeater.setComponent(northEdgeWireSlot, RedstoneComponent.WIRE);
        circuitWithWestRepeater.setComponent(slot(1, 0), RedstoneComponent.WIRE);
        circuitWithWestRepeater.setComponent(slot(0, 1), RedstoneComponent.WIRE);
        circuitWithWestRepeater.setComponent(slot(1, 1), RedstoneComponent.WIRE);
        circuitWithWestRepeater.setComponent(slot(1, 2), RedstoneComponent.WIRE);
        circuitWithWestRepeater.setComponent(slot(2, 1), RedstoneComponent.WIRE);
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, createRedstoneModule(
                helper.getLevel().registryAccess(), circuitWithWestRepeater));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(3, () -> {
            if (machine.getModuleData(westIoSlot, frontChannel) == 0 ||
                    machine.getModuleData(northIoSlot, frontChannel) != 0) {
                helper.fail("A west-facing boundary repeater should intentionally route the detector signal to the " +
                        "west OUTPUT IO, while the north INPUT face remains silent");
                return;
            }

            ItemStack openNorthIo = machine.getModuleHandler().getStackInSlot(northIoSlot).copy();
            IoModuleItem.setFaceMode(openNorthIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
            machine.getModuleHandler().setStackInSlot(northIoSlot, openNorthIo);
            RedstoneCircuit circuitWithNorthRepeater = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(redstoneModuleSlot), helper.getLevel().registryAccess());
            circuitWithNorthRepeater.setComponent(northEdgeWireSlot, RedstoneComponent.REPEATER);
            circuitWithNorthRepeater.setRotation(northEdgeWireSlot, 0);
            machine.getModuleHandler().setStackInSlot(redstoneModuleSlot, createRedstoneModule(
                    helper.getLevel().registryAccess(), circuitWithNorthRepeater));
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            helper.runAfterDelay(3, () -> {
                if (machine.getModuleData(northIoSlot, frontChannel) == 0 ||
                        machine.getModuleData(westIoSlot, frontChannel) == 0) {
                    helper.fail("Directional repeaters should route the detector signal through both OPEN output " +
                            "faces intentionally; north edge=" + getEdgeSignal(machine, redstoneModuleSlot,
                            Direction.NORTH) + ", west edge=" + getEdgeSignal(machine, redstoneModuleSlot,
                            Direction.WEST) + ", north IO=" + machine.getModuleData(northIoSlot, frontChannel) +
                            ", west IO=" + machine.getModuleData(westIoSlot, frontChannel));
                    return;
                }
                helper.succeed();
            });
        });
    }

    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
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

    private static boolean isDetectorPowered(MachineFrameworkBlockEntity machine) {
        return machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.WEST)) > 0;
    }

    private static int getEdgeSignal(MachineFrameworkBlockEntity machine, int redstoneModuleSlot, Direction direction) {
        return machine.getModuleData(redstoneModuleSlot, RedstoneCircuit.getBoundarySideIndex(direction));
    }

    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }
}