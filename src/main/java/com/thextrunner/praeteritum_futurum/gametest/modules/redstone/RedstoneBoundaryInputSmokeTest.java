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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTests for I/O redstone input strength, circuit boundaries, and world-face isolation. */
@PrefixGameTestTemplate(false)
public class RedstoneBoundaryInputSmokeTest {
    /** Creates the redstone boundary-input GameTest suite. */
    public RedstoneBoundaryInputSmokeTest() {
    }

    /** Checks strong I/O input powers edge dust while weak external dust cannot feed back into the circuit.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void strongIoInputPowersEdgeDustButWeakDustCannotFeedBack(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int edgeWire = RedstoneCircuit.GRID_WIDTH - 1 + RedstoneCircuit.GRID_WIDTH * 2;
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(edgeWire, RedstoneComponent.WIRE);
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        inventory.setStackInSlot(edgeWire, new ItemStack(Items.REDSTONE));
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioModule);

        BlockPos inputPos = machinePos.north();
        helper.getLevel().setBlock(inputPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos, Blocks.COMPARATOR.defaultBlockState()
                .setValue(ComparatorBlock.FACING, Direction.NORTH)
                .setValue(ComparatorBlock.POWERED, true), 3);
        if (!(helper.getLevel().getBlockEntity(inputPos) instanceof ComparatorBlockEntity comparator)) {
            helper.fail("Comparator did not create its block entity");
            return;
        }
        comparator.setOutputSignal(7);
        comparator.setChanged();
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int comparatorEdge = machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        if (helper.getLevel().getSignal(inputPos, Direction.NORTH) != 7 ||
                machine.getRedstoneInputSignal(1) != 7 || comparatorEdge != 7) {
            helper.fail("Comparator input should power dust on its matching circuit edge at analog strength; world=" +
                    helper.getLevel().getSignal(inputPos, Direction.NORTH) +
                    ", IO=" + machine.getRedstoneInputSignal(1) + ", edge=" + comparatorEdge);
            return;
        }
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 0) {
            helper.fail("An INPUT port must not emit the circuit signal back into the world");
            return;
        }

        helper.getLevel().setBlock(inputPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int repeaterEdge = machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        if (repeaterEdge != 15) {
            helper.fail("Repeater input should strongly power dust on its matching circuit edge; edge=" +
                    repeaterEdge);
            return;
        }

        helper.getLevel().setBlock(inputPos.north().below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos, Blocks.REDSTONE_WIRE.defaultBlockState()
                .setValue(RedStoneWireBlock.POWER, 15), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int dustEdge = machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        if (dustEdge != 0) {
            helper.fail("Weak outside dust must not inject into the circuit edge; edge=" + dustEdge);
            return;
        }
        helper.succeed();
    }

    /** Checks strong I/O input reaches repeaters across the full circuit wall and powers boundary dust.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void strongIoInputPowersTheWholeCircuitWallIncludingItsDust(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int[] extractors = {
                RedstoneCircuit.GRID_WIDTH * (RedstoneCircuit.GRID_HEIGHT - 1),
                RedstoneCircuit.GRID_WIDTH * (RedstoneCircuit.GRID_HEIGHT - 1) + RedstoneCircuit.GRID_WIDTH / 2,
                RedstoneCircuit.GRID_WIDTH * RedstoneCircuit.GRID_HEIGHT - 1
        };
        RedstoneCircuit circuit = new RedstoneCircuit();
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        for (int slot : extractors) {
            circuit.setComponent(slot, RedstoneComponent.REPEATER);
            circuit.setRotation(slot, 0);
            inventory.setStackInSlot(slot, new ItemStack(Items.REPEATER));
        }
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(RedstoneCircuit.GRID_WIDTH, ioModule);

        BlockPos inputPos = machinePos.north();
        helper.getLevel().setBlock(inputPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(4, () -> {
            RedstoneCircuit evaluated = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(0), helper.getLevel().registryAccess());
            for (int slot : extractors) {
                var data = evaluated.getSlotData(slot);
                if (data == null || !data.repeaterPowered) {
                    int directSignalNorth = helper.getLevel().getDirectSignal(inputPos, Direction.NORTH);
                    int directSignalSouth = helper.getLevel().getDirectSignal(inputPos, Direction.SOUTH);
                    helper.fail("Strong input through the adjacent IO must power repeaters across its whole circuit wall; " +
                            "world signal=" + helper.getLevel().getSignal(inputPos, Direction.NORTH) +
                            ", direct north/south=" + directSignalNorth + "/" + directSignalSouth +
                            ", IO strong=" + machine.getStrongRedstoneInputSignal(1) +
                            ", IO weak=" + machine.getRedstoneInputSignal(1));
                    return;
                }
            }

            IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
            machine.getModuleHandler().setStackInSlot(RedstoneCircuit.GRID_WIDTH, ioModule);
            RedstoneCircuit wireCircuit = new RedstoneCircuit();
            int edgeWire = RedstoneCircuit.GRID_WIDTH * (RedstoneCircuit.GRID_HEIGHT - 1) +
                    RedstoneCircuit.GRID_WIDTH / 2;
            wireCircuit.setComponent(edgeWire, RedstoneComponent.WIRE);
            ItemStack wireModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
            ItemStackHandler wireItems = RedstoneModuleItem.getRedstoneInventory(wireModule,
                    helper.getLevel().registryAccess());
            wireItems.setStackInSlot(edgeWire, new ItemStack(Items.REDSTONE));
            wireCircuit.toStack(wireModule);
            RedstoneModuleItem.saveRedstoneInventory(wireModule, wireItems, helper.getLevel().registryAccess());
            machine.getModuleHandler().setStackInSlot(0, wireModule);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            int wireSignal = machine.getModuleData(0,
                    RedstoneCircuit.getBoundarySideIndex(Direction.SOUTH));
            if (wireSignal != 15) {
                helper.fail("A strong IO port signal must power dust on the circuit boundary; signal=" +
                        wireSignal);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks an INPUT face does not conduct its signal through the machine to an unrelated world face.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void inputPortDoesNotConductSignalAcrossMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioModule);

        BlockPos inputPos = machinePos.north();
        BlockPos outputWirePos = machinePos.south();
        helper.getLevel().setBlock(inputPos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(outputWirePos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH)
                .setValue(RepeaterBlock.POWERED, true), 3);
        helper.getLevel().setBlock(outputWirePos, Blocks.REDSTONE_WIRE.defaultBlockState(), 3);

        int inputSignal = machine.getRedstoneInputSignal(1);
        if (inputSignal <= 0) {
            helper.fail("The configured INPUT face must read a repeater facing into the machine; signal=" +
                    inputSignal);
            return;
        }
        if (machine.getRedstoneInputSignal() <= 0) {
            helper.fail("The machine-wide input bus must read signals enabled by an I/O Module");
            return;
        }
        if (machine.getStrongRedstoneInputSignal(1) <= 0) {
            helper.fail("The configured INPUT face must read direct repeater power");
            return;
        }

        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioModule);
        if (machine.getRedstoneInputSignal(1) <= 0 || machine.getRedstoneInputSignal() <= 0) {
            helper.fail("The configured OPEN face must read the incoming repeater signal");
            return;
        }

        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
        machine.getModuleHandler().setStackInSlot(1, ioModule);
        if (machine.getRedstoneInputSignal(1) != 0 || machine.getRedstoneInputSignal() != 0) {
            helper.fail("A DISABLED I/O face must not read the external repeater signal");
            return;
        }
        if (machine.getBlockState().isRedstoneConductor(helper.getLevel(), machinePos)) {
            helper.fail("The machine body must not conduct the INPUT signal to other world faces");
            return;
        }
        if (machine.getRedstoneOutputSignal(Direction.SOUTH) != 0) {
            helper.fail("An unconfigured world face must not emit a signal");
            return;
        }

        helper.runAfterDelay(2, () -> {
            int wirePower = helper.getLevel().getBlockState(outputWirePos).getValue(RedStoneWireBlock.POWER);
            if (wirePower > 0) {
                helper.fail("The INPUT signal must not conduct through the machine into disabled-side dust; power=" +
                        wirePower);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a naturally powered world repeater feeds a circuit repeater through an I/O input face.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void naturallyPoweredWorldRepeaterFeedsCircuitThroughIo(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int edgeRepeater = RedstoneCircuit.slotIndex(RedstoneCircuit.GRID_WIDTH / 2,
                RedstoneCircuit.GRID_HEIGHT - 1);
        int internalWire = edgeRepeater - RedstoneCircuit.GRID_WIDTH;
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(edgeRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(edgeRepeater, 0);
        circuit.setComponent(internalWire, RedstoneComponent.WIRE);
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        inventory.setStackInSlot(edgeRepeater, new ItemStack(Items.REPEATER));
        inventory.setStackInSlot(internalWire, new ItemStack(Items.REDSTONE));
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(RedstoneCircuit.GRID_WIDTH, ioModule);

        BlockPos worldRepeaterPos = machinePos.north();
        helper.getLevel().setBlock(worldRepeaterPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(worldRepeaterPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH), 3);
        helper.getLevel().setBlock(worldRepeaterPos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);

        helper.runAfterDelay(8, () -> {
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            RedstoneCircuit evaluated = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(0), helper.getLevel().registryAccess());
            var edgeData = evaluated.getSlotData(edgeRepeater);
            boolean worldRepeaterPowered = helper.getLevel().getBlockState(worldRepeaterPos)
                    .getValue(RepeaterBlock.POWERED);
            if (!worldRepeaterPowered || machine.getStrongRedstoneInputSignal(RedstoneCircuit.GRID_WIDTH) <= 0 ||
                    edgeData == null || !edgeData.repeaterPowered) {
                helper.fail("A naturally powered repeater facing into the INPUT port must feed the boundary " +
                        "repeater and internal dust; sourcePowered=" + worldRepeaterPowered +
                        ", io=" + machine.getStrongRedstoneInputSignal(RedstoneCircuit.GRID_WIDTH) +
                        ", edgePowered=" + (edgeData != null && edgeData.repeaterPowered));
                return;
            }
            helper.succeed();
        });
    }

    /** Checks comparator strength remains analog at the input and attenuates along internal dust.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void comparatorInputPreservesAnalogStrengthThroughIo(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int edgeComparator = RedstoneCircuit.slotIndex(RedstoneCircuit.GRID_WIDTH / 2,
                RedstoneCircuit.GRID_HEIGHT - 1);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(edgeComparator, RedstoneComponent.COMPARATOR);
        circuit.setRotation(edgeComparator, 0);
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        inventory.setStackInSlot(edgeComparator, new ItemStack(Items.COMPARATOR));
        for (int row = 0; row < RedstoneCircuit.GRID_HEIGHT - 1; row++) {
            int wireSlot = RedstoneCircuit.slotIndex(RedstoneCircuit.GRID_WIDTH / 2, row);
            circuit.setComponent(wireSlot, RedstoneComponent.WIRE);
            inventory.setStackInSlot(wireSlot, new ItemStack(Items.REDSTONE));
        }
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(RedstoneCircuit.GRID_WIDTH, ioModule);

        BlockPos comparatorPos = machinePos.north();
        helper.getLevel().setBlock(comparatorPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(comparatorPos, Blocks.COMPARATOR.defaultBlockState()
                .setValue(ComparatorBlock.FACING, Direction.NORTH)
                .setValue(ComparatorBlock.POWERED, true), 3);
        if (!(helper.getLevel().getBlockEntity(comparatorPos) instanceof ComparatorBlockEntity comparator)) {
            helper.fail("World comparator did not create its block entity");
            return;
        }
        comparator.setOutputSignal(7);
        comparator.setChanged();
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (machine.getStrongRedstoneInputSignal(RedstoneCircuit.GRID_WIDTH) != 7) {
            helper.fail("The circuit input must preserve comparator strength 7; received=" +
                    machine.getStrongRedstoneInputSignal(RedstoneCircuit.GRID_WIDTH));
            return;
        }

        helper.runAfterDelay(3, () -> {
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            int edgeSignal = machine.getModuleData(0,
                    RedstoneCircuit.getBoundarySideIndex(Direction.NORTH));
            if (edgeSignal != 3) {
                helper.fail("A strength-7 comparator input must attenuate along the internal dust to strength 3; " +
                        "top edge=" + edgeSignal);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks input power does not route through sibling faces without a directional component, but a repeater can.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void ioInputRequiresDirectionalComponentToRouteThroughSiblingFaces(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int edgeWire = RedstoneCircuit.GRID_WIDTH - 1 + RedstoneCircuit.GRID_WIDTH * 2;
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(edgeWire, RedstoneComponent.WIRE);
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        inventory.setStackInSlot(edgeWire, new ItemStack(Items.REDSTONE));
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        IoModuleItem.setFaceMode(ioModule, RelativeSide.BACK, IoModuleItem.FaceMode.OUTPUT);
        IoModuleItem.setFaceMode(ioModule, RelativeSide.LEFT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioModule);

        BlockPos inputPos = machinePos.north();
        helper.getLevel().setBlock(inputPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(inputPos, Blocks.COMPARATOR.defaultBlockState()
                .setValue(ComparatorBlock.FACING, Direction.NORTH)
                .setValue(ComparatorBlock.POWERED, true), 3);
        if (!(helper.getLevel().getBlockEntity(inputPos) instanceof ComparatorBlockEntity comparator)) {
            helper.fail("Comparator did not create its block entity");
            return;
        }
        comparator.setOutputSignal(7);
        comparator.setChanged();

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int edgeSignal = machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        int backOutput = machine.getRedstoneOutputSignal(Direction.SOUTH);
        int leftOutput = machine.getRedstoneOutputSignal(
                RelativeSide.LEFT.toWorldDirection(Direction.NORTH));
        int frontOutput = machine.getRedstoneOutputSignal(Direction.NORTH);
        if (machine.getStrongRedstoneInputSignal(1) != 7 || edgeSignal != 7) {
            helper.fail("The incoming comparator signal must still power its matching edge wire; input=" +
                    machine.getStrongRedstoneInputSignal(1) + ", edge=" + edgeSignal);
            return;
        }
        if (backOutput != 0 || leftOutput != 0 || frontOutput != 0) {
            helper.fail("An edge wire powered by an I/O input must not propagate through any output-enabled face; " +
                    "back=" + backOutput + ", left=" + leftOutput + ", input face=" + frontOutput);
            return;
        }

        int internalSource = edgeWire - 1;
        ItemStack updatedRedstoneModule = machine.getModuleHandler().getStackInSlot(0).copy();
        RedstoneCircuit updatedCircuit = RedstoneCircuit.fromStack(updatedRedstoneModule,
                helper.getLevel().registryAccess());
        updatedCircuit.setComponent(internalSource, RedstoneComponent.REDSTONE_BLOCK);
        updatedCircuit.setComponent(edgeWire, RedstoneComponent.REPEATER);
        updatedCircuit.setRotation(edgeWire, 1);
        updatedCircuit.toStack(updatedRedstoneModule);
        ItemStackHandler updatedInventory = RedstoneModuleItem.getRedstoneInventory(updatedRedstoneModule,
                helper.getLevel().registryAccess());
        updatedInventory.setStackInSlot(internalSource, new ItemStack(Items.REDSTONE_BLOCK));
        updatedInventory.setStackInSlot(edgeWire, new ItemStack(Items.REPEATER));
        RedstoneModuleItem.saveRedstoneInventory(updatedRedstoneModule, updatedInventory,
                helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, updatedRedstoneModule);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        helper.runAfterDelay(3, () -> {
            if (machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST)) != 15 ||
                    machine.getRedstoneOutputSignal(Direction.SOUTH) != 15 ||
                    machine.getRedstoneOutputSignal(RelativeSide.LEFT.toWorldDirection(Direction.NORTH)) != 15 ||
                    machine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
                helper.fail("A directional repeater must intentionally emit through the OPEN input face and sibling " +
                        "output faces; edge=" + machine.getModuleData(0,
                        RedstoneCircuit.getBoundarySideIndex(Direction.EAST)) + ", north=" +
                        machine.getRedstoneOutputSignal(Direction.NORTH) + ", south=" +
                        machine.getRedstoneOutputSignal(Direction.SOUTH) + ", left=" +
                        machine.getRedstoneOutputSignal(RelativeSide.LEFT.toWorldDirection(Direction.NORTH)));
                return;
            }
            helper.succeed();
        });
    }

    /** Checks strong input suppresses output on its own OPEN face without suppressing a sibling OPEN output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void strongInputSuppressesOutputOnlyOnItsOwnOpenFace(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int edgeLever = RedstoneCircuit.GRID_WIDTH - 1 + RedstoneCircuit.GRID_WIDTH * 2;
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(edgeLever, RedstoneComponent.LEVER);
        circuit.getSlotData(edgeLever).leverRotation = 1;
        circuit.setLeverState(edgeLever, true);
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        inventory.setStackInSlot(edgeLever, new ItemStack(Items.LEVER));
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory,
                helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        IoModuleItem.setFaceMode(ioModule, RelativeSide.BACK, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioModule);

        Direction siblingFace = RelativeSide.BACK.toWorldDirection(Direction.NORTH);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int internalEdgeSignal = machine.getModuleData(0,
                RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        int outputWithoutInput = machine.getRedstoneOutputSignal(siblingFace);
        if (internalEdgeSignal != 15 || outputWithoutInput != 15) {
            helper.fail("The internal strength-15 source should reach the sibling OPEN face before external input; " +
                    "edge=" + internalEdgeSignal + ", output=" + outputWithoutInput);
            return;
        }

        BlockPos inputPos = machinePos.north();
        helper.getLevel().setBlock(inputPos,
                Blocks.LEVER.defaultBlockState()
                        .setValue(LeverBlock.FACE, AttachFace.WALL)
                        .setValue(LeverBlock.FACING, Direction.NORTH)
                        .setValue(LeverBlock.POWERED, true), 3);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);

        int strongInput = machine.getStrongRedstoneInputSignal(1);
        internalEdgeSignal = machine.getModuleData(0,
                RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        int outputWithInput = machine.getRedstoneOutputSignal(siblingFace);
        int outputBackThroughInputFace = machine.getRedstoneOutputSignal(Direction.NORTH);
        if (strongInput != 15 || internalEdgeSignal != 15 || outputWithInput != 15 ||
                outputBackThroughInputFace != 0) {
            helper.fail("Strength 15 entering one OPEN face must not suppress the sibling OPEN output or echo " +
                    "back through the input face; input=" + strongInput + ", edge=" + internalEdgeSignal +
                    ", sibling output=" + outputWithInput + ", input-face output=" + outputBackThroughInputFace);
            return;
        }
        helper.succeed();
    }

    /** Checks an attached stone button powers the circuit through an INPUT I/O face.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void attachedButtonPowersInputIoFace(GameTestHelper helper) {
        assertAttachedSourceFeedsIo(helper, true, IoModuleItem.FaceMode.INPUT);
    }

    /** Checks an attached stone button powers the circuit through an OPEN I/O face.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void attachedButtonPowersOpenIoFace(GameTestHelper helper) {
        assertAttachedSourceFeedsIo(helper, true, IoModuleItem.FaceMode.OPEN);
    }

    /** Checks an attached lever powers the circuit through an INPUT I/O face.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void attachedLeverPowersInputIoFace(GameTestHelper helper) {
        assertAttachedSourceFeedsIo(helper, false, IoModuleItem.FaceMode.INPUT);
    }

    /** Checks an attached lever powers the circuit through an OPEN I/O face.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "ruined_outpost", templateNamespace = "praeteritum_futurum",
            batch = "redstonePortIsolation", timeoutTicks = 20)
    public static void attachedLeverPowersOpenIoFace(GameTestHelper helper) {
        assertAttachedSourceFeedsIo(helper, false, IoModuleItem.FaceMode.OPEN);
    }

    /** Configures a boundary wire and checks a wall-mounted button or lever enters without output feedback.
     *
     * @param helper GameTest fixture and assertion context
     * @param button whether to use a button instead of a lever
     * @param faceMode I/O face mode used for the input route
     */
    private static void assertAttachedSourceFeedsIo(GameTestHelper helper, boolean button,
                                                    IoModuleItem.FaceMode faceMode) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos,
                ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                        .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework did not create its block entity");
            return;
        }

        int edgeWire = RedstoneCircuit.GRID_WIDTH - 1 + RedstoneCircuit.GRID_WIDTH * 2;
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(edgeWire, RedstoneComponent.WIRE);
        ItemStack redstoneModule = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(redstoneModule,
                helper.getLevel().registryAccess());
        inventory.setStackInSlot(edgeWire, new ItemStack(Items.REDSTONE));
        circuit.toStack(redstoneModule);
        RedstoneModuleItem.saveRedstoneInventory(redstoneModule, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, redstoneModule);

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioModule, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, faceMode);
        IoModuleItem.setFaceMode(ioModule, RelativeSide.BACK, IoModuleItem.FaceMode.OUTPUT);
        IoModuleItem.setFaceMode(ioModule, RelativeSide.LEFT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioModule);

        BlockPos sourcePos = machinePos.north();
        helper.getLevel().setBlock(sourcePos, button
                ? Blocks.STONE_BUTTON.defaultBlockState()
                .setValue(ButtonBlock.FACE, AttachFace.WALL)
                .setValue(ButtonBlock.FACING, Direction.NORTH)
                .setValue(ButtonBlock.POWERED, true)
                : Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.WALL)
                .setValue(LeverBlock.FACING, Direction.NORTH)
                .setValue(LeverBlock.POWERED, true), 3);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        int inputSignal = machine.getStrongRedstoneInputSignal(1);
        int edgeSignal = machine.getModuleData(0, RedstoneCircuit.getBoundarySideIndex(Direction.EAST));
        int backOutput = machine.getRedstoneOutputSignal(Direction.SOUTH);
        int leftOutput = machine.getRedstoneOutputSignal(RelativeSide.LEFT.toWorldDirection(Direction.NORTH));
        int directSignalNorth = helper.getLevel().getDirectSignal(sourcePos, Direction.NORTH);
        int directSignalSouth = helper.getLevel().getDirectSignal(sourcePos, Direction.SOUTH);
        if (inputSignal != 15 || edgeSignal != 15) {
            String sourceName = button ? "Button" : "Lever";
            helper.fail(sourceName + " attached to the machine's " + faceMode + " I/O face should strongly power " +
                    "the matching circuit edge; input=" + inputSignal + ", edge=" + edgeSignal +
                    ", direct north/south=" + directSignalNorth + "/" + directSignalSouth);
            return;
        }
        int inputFaceOutput = machine.getRedstoneOutputSignal(Direction.NORTH);
        if (backOutput != 0 || leftOutput != 0 || inputFaceOutput != 0) {
            helper.fail("A " + (button ? "button" : "lever") + " input powering boundary dust must not propagate " +
                    "through output-enabled faces; back=" + backOutput + ", left=" + leftOutput +
                    ", input face=" + inputFaceOutput);
            return;
        }
        helper.succeed();
    }
}