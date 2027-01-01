package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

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
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for scheduled machine redstone clocks and parity with world repeater behavior. */
@PrefixGameTestTemplate(false)
public class RedstoneMachineClockGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the machine redstone clock GameTest suite. */
    public RedstoneMachineClockGameTests() {
    }

    /** Checks the machine tick keeps a minimum-delay two-repeater loop alternating after startup.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void machineTickKeepsMinimumDelayTwoRepeaterClockAlternating(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int firstRepeater = slot(2, 1);
        int secondRepeater = slot(5, 4);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(firstRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(firstRepeater, 1);
        circuit.getSlotData(firstRepeater).repeaterDelay = 1;
        circuit.setComponent(secondRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(secondRepeater, 2);
        circuit.getSlotData(secondRepeater).repeaterDelay = 1;

        int[][] wires = {
                {3, 1}, {4, 1}, {5, 1}, {5, 2}, {5, 3},
                {5, 5}, {4, 5}, {3, 5}, {2, 5}, {1, 5}, {0, 5},
                {0, 4}, {0, 3}, {0, 2}, {0, 1}, {1, 1}
        };
        for (int[] wire : wires) {
            circuit.setComponent(slot(wire[0], wire[1]), RedstoneComponent.WIRE);
        }

        int startupLever = slot(1, 0);
        circuit.setComponent(startupLever, RedstoneComponent.LEVER);
        circuit.setLeverState(startupLever, true);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);
        ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(0);
        RedstoneCircuit runningCircuit = RedstoneCircuit.fromStack(moduleStack, helper.getLevel().registryAccess());
        runningCircuit.setLeverState(startupLever, false);
        runningCircuit.toStack(moduleStack);
        machine.getModuleHandler().setStackInSlot(0, moduleStack);

        StringBuilder timeline = new StringBuilder();
        appendRepeaterClockState(timeline, runningCircuit, firstRepeater, secondRepeater);
        int[] elapsedTicks = {0};
        Runnable[] nextTick = new Runnable[1];
        nextTick[0] = () -> helper.runAfterDelay(1, () -> {
            elapsedTicks[0]++;
            RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);
            ItemStack updatedStack = machine.getModuleHandler().getStackInSlot(0);
            RedstoneCircuit updatedCircuit = RedstoneCircuit.fromStack(
                    updatedStack, helper.getLevel().registryAccess());
            appendRepeaterClockState(timeline, updatedCircuit, firstRepeater, secondRepeater);

            if (elapsedTicks[0] == 12) {
                String expectedTimeline = "00 00 10 10 01 01 10 10 01 01 10 10 01 ";
                if (!expectedTimeline.contentEquals(timeline)) {
                    helper.fail("Machine ticks must preserve the minimum-delay repeater clock; timeline=" + timeline);
                    return;
                }
                helper.succeed();
                return;
            }
            nextTick[0].run();
        });
        nextTick[0].run();
    }

    /** Checks repeater-clock transitions reach machine output while the vanilla lamp remains lit through its delay.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void repeaterClockPulsesMachineOutputWhileLampOffDelayKeepsItLit(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos lampPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(lampPos, Blocks.REDSTONE_LAMP.defaultBlockState(), 3);

        int firstRepeater = slot(2, 1);
        int secondRepeater = slot(5, 4);
        int outputRepeater = slot(0, 5);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(firstRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(firstRepeater, 1);
        circuit.getSlotData(firstRepeater).repeaterDelay = 1;
        circuit.setComponent(secondRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(secondRepeater, 2);
        circuit.getSlotData(secondRepeater).repeaterDelay = 1;
        circuit.setComponent(outputRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(outputRepeater, 3);
        int[][] wires = {
                {3, 1}, {4, 1}, {5, 1}, {5, 2}, {5, 3},
                {5, 5}, {4, 5}, {3, 5}, {2, 5}, {1, 5},
                {1, 4},
                {0, 4}, {0, 3}, {0, 2}, {0, 1}, {1, 1}
        };
        for (int[] wire : wires) {
            circuit.setComponent(slot(wire[0], wire[1]), RedstoneComponent.WIRE);
        }
        int startupLever = slot(1, 0);
        circuit.setComponent(startupLever, RedstoneComponent.LEVER);
        circuit.setLeverState(startupLever, true);
        machine.getModuleHandler().setStackInSlot(1,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(0, ioStack);
        RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);

        ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(1);
        RedstoneCircuit runningCircuit = RedstoneCircuit.fromStack(moduleStack, helper.getLevel().registryAccess());
        runningCircuit.setLeverState(startupLever, false);
        runningCircuit.toStack(moduleStack);
        machine.getModuleHandler().setStackInSlot(1, moduleStack);

        int[] elapsedTicks = {0};
        int[] signalTransitions = {0};
        int[] previousSignal = {helper.getLevel().getSignal(machinePos, machineFacing.getOpposite())};
        boolean[] sawPoweredSignal = {previousSignal[0] > 0};
        boolean[] sawUnpoweredSignal = {previousSignal[0] == 0};
        StringBuilder signalTimeline = new StringBuilder();
        Runnable[] nextTick = new Runnable[1];
        nextTick[0] = () -> helper.runAfterDelay(1, () -> {
            elapsedTicks[0]++;
            RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);

            int signal = helper.getLevel().getSignal(machinePos, machineFacing.getOpposite());
            boolean lampLit = helper.getLevel().getBlockState(lampPos).getValue(RedstoneLampBlock.LIT);
            signalTimeline.append(elapsedTicks[0]).append(':').append(signal).append('/')
                    .append(machine.getRedstoneOutputSignal(machineFacing)).append('/').append(lampLit).append(' ');
            if (signal != previousSignal[0]) signalTransitions[0]++;
            previousSignal[0] = signal;
            sawPoweredSignal[0] |= signal > 0;
            sawUnpoweredSignal[0] |= signal == 0;

            if (elapsedTicks[0] == 5) {
                if (signalTransitions[0] < 2 || !sawPoweredSignal[0] || !sawUnpoweredSignal[0]) {
                    helper.fail("The configured machine output must pulse with the repeater clock; transitions=" +
                            signalTransitions[0] + ", sawOn=" + sawPoweredSignal[0] + ", sawOff=" +
                            sawUnpoweredSignal[0]);
                    return;
                }
                if (!helper.getLevel().getBlockState(lampPos).getValue(RedstoneLampBlock.LIT)) {
                    helper.fail("A lamp should remain lit through the clock's first two-tick off phase; " +
                            "signal timeline=" + signalTimeline);
                    return;
                }
                helper.succeed();
                return;
            }
            nextTick[0].run();
        });
        nextTick[0].run();
    }

    /** Checks the machine's two-tick repeater clock switches on the same ticks as a vanilla circuit.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE,
            batch = "redstoneClockParity", timeoutTicks = 80)
    public static void machineTwoTickRepeaterClockMatchesVanillaOutputTicks(GameTestHelper helper) {
        int repeaterDelay = 2;
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var machineState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlock(machinePos, machineState, 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int firstRepeater = slot(2, 1);
        int secondRepeater = slot(5, 4);
        int outputRepeater = slot(0, 5);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(firstRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(firstRepeater, 1);
        circuit.getSlotData(firstRepeater).repeaterDelay = repeaterDelay;
        circuit.setComponent(secondRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(secondRepeater, 2);
        circuit.getSlotData(secondRepeater).repeaterDelay = repeaterDelay;
        circuit.setComponent(outputRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(outputRepeater, 3);
        int[][] moduleWires = {
                {3, 1}, {4, 1}, {5, 1}, {5, 2}, {5, 3},
                {5, 5}, {4, 5}, {3, 5}, {2, 5}, {1, 5},
                {1, 4},
                {0, 4}, {0, 3}, {0, 2}, {0, 1}, {1, 1}
        };
        for (int[] wire : moduleWires) {
            circuit.setComponent(slot(wire[0], wire[1]), RedstoneComponent.WIRE);
        }
        int startupLever = slot(1, 0);
        circuit.setComponent(startupLever, RedstoneComponent.LEVER);
        circuit.setLeverState(startupLever, true);
        machine.getModuleHandler().setStackInSlot(1,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(0, ioStack);

        BlockPos vanillaRepeaterA = vanillaCircuitPosition(helper, 2, 1);
        BlockPos vanillaRepeaterB = vanillaCircuitPosition(helper, 5, 4);
        BlockPos vanillaOutputRepeater = vanillaCircuitPosition(helper, 0, 5);
        BlockPos vanillaOutputWire = vanillaOutputRepeater.west();
        BlockPos vanillaStartupLever = vanillaCircuitPosition(helper, 1, 0);

        for (int x = 0; x <= 8; x++) {
            for (int y = 4; y <= 6; y++) {
                for (int z = 1; z <= 7; z++) {
                    helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)),
                            Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        for (int[] wire : moduleWires) {
            BlockPos wirePos = vanillaCircuitPosition(helper, wire[0], wire[1]);
            helper.getLevel().setBlock(wirePos.below(), Blocks.STONE.defaultBlockState(), 3);
        }
        helper.getLevel().setBlock(vanillaRepeaterA.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(vanillaRepeaterB.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(vanillaOutputRepeater.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(vanillaOutputWire.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(vanillaStartupLever.below(), Blocks.STONE.defaultBlockState(), 3);

        helper.getLevel().setBlock(vanillaRepeaterA,
                Blocks.REPEATER.defaultBlockState()
                        .setValue(RepeaterBlock.FACING, Direction.WEST)
                        .setValue(RepeaterBlock.DELAY, repeaterDelay), 3);
        helper.getLevel().setBlock(vanillaRepeaterB,
                Blocks.REPEATER.defaultBlockState()
                        .setValue(RepeaterBlock.FACING, Direction.NORTH)
                        .setValue(RepeaterBlock.DELAY, repeaterDelay), 3);
        helper.getLevel().setBlock(vanillaOutputRepeater,
                Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.EAST), 3);
        helper.getLevel().setBlock(vanillaOutputWire, Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
        for (int[] wire : moduleWires) {
            helper.getLevel().setBlock(vanillaCircuitPosition(helper, wire[0], wire[1]),
                    Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
        }
        helper.getLevel().setBlock(vanillaStartupLever,
                Blocks.LEVER.defaultBlockState()
                        .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                        .setValue(LeverBlock.POWERED, true), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        StringBuilder machineSignalTimeline = new StringBuilder();
        StringBuilder vanillaSignalTimeline = new StringBuilder();
        int[] elapsedTicks = {0};
        Runnable[] nextTick = new Runnable[1];
        nextTick[0] = () -> helper.runAfterDelay(1, () -> {
            elapsedTicks[0]++;
            if (elapsedTicks[0] == 1) {
                helper.getLevel().setBlock(vanillaStartupLever,
                        helper.getLevel().getBlockState(vanillaStartupLever)
                                .setValue(LeverBlock.POWERED, false), 3);
                ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(1);
                RedstoneCircuit runningCircuit = RedstoneCircuit.fromStack(
                        moduleStack, helper.getLevel().registryAccess());
                runningCircuit.setLeverState(startupLever, false);
                runningCircuit.toStack(moduleStack);
                machine.getModuleHandler().setStackInSlot(1, moduleStack);
                RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            }

            machineSignalTimeline.append(helper.getLevel().getSignal(machinePos, Direction.SOUTH) > 0
                    ? '1' : '0');
            vanillaSignalTimeline.append(getDustPower(helper, vanillaOutputWire) > 0 ? '1' : '0');

            if (elapsedTicks[0] == 40) {
                if (!hasBothSignalStates(machineSignalTimeline) || !hasBothSignalStates(vanillaSignalTimeline)) {
                    helper.fail("Both two-tick repeater clocks must produce ON and OFF output; machine=" +
                            machineSignalTimeline + ", vanilla=" + vanillaSignalTimeline + ", vanilla source=" +
                            helper.getLevel().getBlockState(vanillaStartupLever) + ", A=" +
                            helper.getLevel().getBlockState(vanillaRepeaterA) + ", B=" +
                            helper.getLevel().getBlockState(vanillaRepeaterB) + ", output wire=" +
                            helper.getLevel().getBlockState(vanillaOutputWire));
                    return;
                }
                if (!machineSignalTimeline.toString().contentEquals(vanillaSignalTimeline)) {
                    helper.fail("Machine and vanilla clock outputs must switch on the same game ticks; machine=" +
                            machineSignalTimeline + ", vanilla=" + vanillaSignalTimeline);
                    return;
                }
                helper.succeed();
                return;
            }
            nextTick[0].run();
        });
        nextTick[0].run();
    }

    /** Checks a powered external repeater starts a continuing minimum-delay machine repeater clock.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void externalRepeaterStartsMinimumDelayRepeaterClock(GameTestHelper helper) {
        // Keep the repeater's support block away from the framework's adjacent rerun command block.
        BlockPos machinePos = helper.absolutePos(new BlockPos(4, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }
        for (Direction direction : Direction.values()) {
            helper.getLevel().setBlock(machinePos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        int firstRepeater = slot(2, 1);
        int secondRepeater = slot(5, 3);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(firstRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(firstRepeater, 1);
        circuit.getSlotData(firstRepeater).repeaterDelay = 1;
        circuit.setComponent(secondRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(secondRepeater, 2);
        circuit.getSlotData(secondRepeater).repeaterDelay = 1;

        int[][] wires = {
                {1, 1}, {1, 2}, {1, 3}, {1, 4}, {2, 4}, {3, 4}, {4, 4}, {5, 4},
                {5, 2}, {5, 1}, {4, 1}, {3, 1}
        };
        for (int[] wire : wires) {
            circuit.setComponent(slot(wire[0], wire[1]), RedstoneComponent.WIRE);
        }
        int externalInputWire = slot(3, 0);
        circuit.setComponent(externalInputWire, RedstoneComponent.REPEATER);
        circuit.setRotation(externalInputWire, 2);
        circuit.getSlotData(externalInputWire).repeaterDelay = 1;
        int redstoneModuleSlot = 10;
        machine.getModuleHandler().setStackInSlot(redstoneModuleSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos repeaterPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(repeaterPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var poweredRepeater = Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, machineFacing)
                .setValue(RepeaterBlock.POWERED, true);
        helper.getLevel().setBlock(repeaterPos, poweredRepeater, 3);
        if (helper.getLevel().getDirectSignal(repeaterPos, machineFacing) <= 0) {
            helper.fail("The powered external repeater must emit a direct signal toward the machine");
            return;
        }

        RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);
        StringBuilder timeline = new StringBuilder();
        ItemStack initialStack = machine.getModuleHandler().getStackInSlot(redstoneModuleSlot);
        RedstoneCircuit initialCircuit = RedstoneCircuit.fromStack(initialStack, helper.getLevel().registryAccess());
        appendRepeaterClockState(timeline, initialCircuit, firstRepeater, secondRepeater);

        int[] elapsedTicks = {0};
        int[] transitions = {0};
        boolean[] previousFirst = {initialCircuit.getSlotData(firstRepeater).repeaterPowered};
        boolean[] previousSecond = {initialCircuit.getSlotData(secondRepeater).repeaterPowered};
        Runnable[] nextTick = new Runnable[1];
        nextTick[0] = () -> helper.runAfterDelay(1, () -> {
            elapsedTicks[0]++;
            if (elapsedTicks[0] == 1) {
                helper.getLevel().setBlock(repeaterPos, poweredRepeater.setValue(RepeaterBlock.POWERED, false), 3);
            }
            RedstoneModuleItem.tickMachineCircuits(helper.getLevel(), machinePos, machine);

            ItemStack updatedStack = machine.getModuleHandler().getStackInSlot(redstoneModuleSlot);
            RedstoneCircuit updatedCircuit = RedstoneCircuit.fromStack(
                    updatedStack, helper.getLevel().registryAccess());
            boolean firstPowered = updatedCircuit.getSlotData(firstRepeater).repeaterPowered;
            boolean secondPowered = updatedCircuit.getSlotData(secondRepeater).repeaterPowered;
            if (firstPowered != previousFirst[0] || secondPowered != previousSecond[0]) transitions[0]++;
            timeline.append(firstPowered ? '1' : '0').append(secondPowered ? '1' : '0').append(' ');
            previousFirst[0] = firstPowered;
            previousSecond[0] = secondPowered;

            if (elapsedTicks[0] == 12) {
                if (transitions[0] < 4 || timeline.indexOf("10") < 0 || timeline.indexOf("01") < 0 ||
                    timeline.indexOf("11") >= 0) {
                    helper.fail("An external lever pulse should start a continuing one-tick repeater clock; " +
                            "transitions=" + transitions[0] + ", timeline=" + timeline);
                    return;
                }
                helper.succeed();
                return;
            }
            nextTick[0].run();
        });
        nextTick[0].run();
    }

    /** Saves a circuit into a Redstone Module stack and mirrors its components into the item inventory.
     *
     * @param registries registry access for component item serialization
     * @param circuit circuit whose component layout and state are copied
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

    /** Creates an I/O Module stack with every face explicitly disabled.
     *
     * @return I/O Module stack ready for test-specific face configuration
     */
    private static ItemStack createConfiguredIoModule() {
        ItemStack moduleStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(moduleStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        return moduleStack;
    }

    /** Maps a circuit component enum to the item installed in its corresponding test slot.
     *
     * @param component component to represent as an item
     * @return vanilla or mod item used by the component inventory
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

    /** Appends the two repeater powered bits and a separator to the observed clock timeline.
     *
     * @param timeline output buffer for the timeline
     * @param circuit circuit providing repeater states
     * @param firstRepeater first repeater circuit slot
     * @param secondRepeater second repeater circuit slot
     */
    private static void appendRepeaterClockState(StringBuilder timeline, RedstoneCircuit circuit,
                                                 int firstRepeater, int secondRepeater) {
        timeline.append(circuit.getSlotData(firstRepeater).repeaterPowered ? '1' : '0')
                .append(circuit.getSlotData(secondRepeater).repeaterPowered ? '1' : '0')
                .append(' ');
    }

    /** Converts local vanilla-circuit coordinates to the GameTest structure's absolute position.
     *
     * @param helper GameTest access for structure-relative coordinate conversion
     * @param circuitX logical circuit X coordinate
     * @param circuitY logical circuit Z coordinate
     * @return absolute world position at the fixture's fixed Y level
     */
    private static BlockPos vanillaCircuitPosition(GameTestHelper helper, int circuitX, int circuitY) {
        return helper.absolutePos(new BlockPos(circuitX + 2, 5, circuitY + 1));
    }

    /** Checks whether a timeline contains at least one zero and one one signal sample.
     *
     * @param timeline signal samples to inspect
     * @return whether both powered and unpowered states were observed
     */
    private static boolean hasBothSignalStates(CharSequence timeline) {
        String value = timeline.toString();
        return value.indexOf('0') >= 0 && value.indexOf('1') >= 0;
    }

    /** Reads redstone-wire power at a position, returning {@code -1} for a block without that property.
     *
     * @param helper GameTest access for world state lookup
     * @param pos block position to inspect
     * @return wire power value, or {@code -1} when the block is not redstone wire
     */
    private static int getDustPower(GameTestHelper helper, BlockPos pos) {
        var state = helper.getLevel().getBlockState(pos);
        return state.hasProperty(RedStoneWireBlock.POWER)
                ? state.getValue(RedStoneWireBlock.POWER)
                : -1;
    }

    /** Converts a 2D circuit coordinate to its row-major slot index.
     *
     * @param x circuit column
     * @param y circuit row
     * @return flattened circuit slot index
     */
    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }
}