package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.accessor.PistonBlockEntityPatch;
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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTests for Redstone Module output driving pistons and preserving moving machine contents. */
@PrefixGameTestTemplate(false)
public final class RedstonePistonGameTests {
    private static final BlockPos SELF_POWERED_PISTON_POS = new BlockPos(1, 2, 2);
    private static final BlockPos SELF_POWERED_MACHINE_POS = SELF_POWERED_PISTON_POS.east();
    private static final BlockPos SELF_POWERED_DESTINATION_POS = SELF_POWERED_MACHINE_POS.east();

    /** Prevents instantiation of this static GameTest suite. */
    private RedstonePistonGameTests() {
    }

    /** Checks a circuit Button pulse extends a piston and retracts it after the pulse expires.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "redstonePiston", timeoutTicks = 60)
    public static void circuitButtonPulseExtendsAndRetractsAdjacentPiston(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(1, 2, 1);
        BlockPos pistonPos = machinePos.east();
        MachineFrameworkBlockEntity machine = placeMachine(helper, machinePos, Direction.NORTH);
        if (machine == null) return;

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        RedstoneCircuit circuit = new RedstoneCircuit();
        int button = slot(RedstoneCircuit.GRID_WIDTH - 1, 3);
        circuit.setComponent(button, RedstoneComponent.BUTTON);
        circuit.getSlotData(button).buttonRotation = 1;
        circuit.pressButton(button, helper.getLevel().getGameTime());
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper, circuit));
        ItemStack ioStack = createIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.LEFT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(machinePos), machine);
        if (machine.getRedstoneOutputSignal(Direction.EAST) != 15) {
            helper.fail("The pressed circuit button must publish a full-strength signal toward the piston", machinePos);
            return;
        }

        helper.runAfterDelay(5, () -> {
            if (!helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)) {
                helper.fail("A short Redstone Module output pulse must extend the adjacent piston", pistonPos);
                return;
            }
            helper.runAfterDelay(RedstoneCircuit.STONE_BUTTON_DURATION_GAME_TICKS + 6, () -> {
                if (machine.getRedstoneOutputSignal(Direction.EAST) != 0
                        || helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                        || !helper.getBlockState(pistonPos.east()).isAir()) {
                    helper.fail("The piston must retract after the circuit button pulse expires", pistonPos);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks a held circuit Lever keeps an adjacent piston extended with its head in place.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "redstonePiston", timeoutTicks = 40)
    public static void heldCircuitSignalKeepsAdjacentPistonExtended(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(1, 2, 1);
        BlockPos pistonPos = machinePos.east();
        MachineFrameworkBlockEntity machine = placeMachine(helper, machinePos, Direction.NORTH);
        if (machine == null) return;

        helper.setBlock(pistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        RedstoneCircuit circuit = new RedstoneCircuit();
        int lever = slot(RedstoneCircuit.GRID_WIDTH - 1, 3);
        circuit.setComponent(lever, RedstoneComponent.LEVER);
        circuit.getSlotData(lever).leverRotation = 1;
        circuit.setLeverState(lever, true);
        machine.getModuleHandler().setStackInSlot(0,
                createRedstoneModule(helper, circuit));
        ItemStack ioStack = createIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.LEFT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(machinePos), machine);
        helper.runAfterDelay(20, () -> {
            if (machine.getRedstoneOutputSignal(Direction.EAST) != 15
                    || !helper.getBlockState(pistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(pistonPos.east()).is(Blocks.PISTON_HEAD)) {
                helper.fail("A held circuit signal must keep the piston powered without dropping its output",
                        pistonPos);
                return;
            }
            helper.succeed();
        });
    }


    /** Checks a moved machine's held output does not trigger repeated piston movement.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "redstonePiston", timeoutTicks = 80)
    public static void heldMachineOutputKeepsThePistonMovingItExtended(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = configureSelfPoweredPistonMachine(helper, false);
        if (machine == null) return;
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
            helper.fail("The machine must power the feedback wire before the piston moves it", SELF_POWERED_MACHINE_POS);
            return;
        }

        helper.runAfterDelay(8, () -> {
            if (!helper.getBlockState(SELF_POWERED_PISTON_POS).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(SELF_POWERED_DESTINATION_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || helper.getBlockState(SELF_POWERED_MACHINE_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("A held machine output should move the machine one block and keep the piston extended; "
                                + feedbackCircuitState(helper), SELF_POWERED_MACHINE_POS);
                return;
            }
            if (!(helper.getBlockEntity(SELF_POWERED_DESTINATION_POS)
                    instanceof MachineFrameworkBlockEntity movedMachine)
                    || movedMachine.getRedstoneOutputSignal(Direction.NORTH) != 15
                    || helper.getBlockState(SELF_POWERED_DESTINATION_POS.north())
                    .getValue(RedStoneWireBlock.POWER) <= 0
                    || !movedMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                    || movedMachine.getInventoryHandler().getStackInSlot(0).getCount() != 7) {
                helper.fail("The moved machine must retain its output, power the destination wire, and keep its inventory; "
                                + feedbackCircuitState(helper), SELF_POWERED_DESTINATION_POS);
                return;
            }

            helper.runAfterDelay(20, () -> {
                if (!helper.getBlockState(SELF_POWERED_PISTON_POS).getValue(PistonBaseBlock.EXTENDED)
                        || !helper.getBlockState(SELF_POWERED_DESTINATION_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())
                        || helper.getBlockState(SELF_POWERED_MACHINE_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                    helper.fail("The machine output feedback must not cause repeated movement or duplication",
                            SELF_POWERED_PISTON_POS);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks a short machine output pulse moves the machine once and returns it after pulse expiry.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "redstonePiston", timeoutTicks = 90)
    public static void machineOutputPulseMovesAndReturnsTheMachineOnce(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = configureSelfPoweredPistonMachine(helper, true);
        if (machine == null) return;
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
            helper.fail("The machine must emit the short pulse into its piston feedback wire", SELF_POWERED_MACHINE_POS);
            return;
        }

        helper.runAfterDelay(8, () -> {
            if (!helper.getBlockState(SELF_POWERED_PISTON_POS).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(SELF_POWERED_DESTINATION_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
                helper.fail("The machine's pulse should initially extend the piston and move the machine; "
                                + feedbackCircuitState(helper), SELF_POWERED_DESTINATION_POS);
                return;
            }

            helper.runAfterDelay(RedstoneCircuit.STONE_BUTTON_DURATION_GAME_TICKS + 25, () -> {
                if (helper.getBlockState(SELF_POWERED_PISTON_POS).getValue(PistonBaseBlock.EXTENDED)
                        || !helper.getBlockState(SELF_POWERED_MACHINE_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())
                        || helper.getBlockState(SELF_POWERED_DESTINATION_POS).is(ModBlocks.MACHINE_FRAMEWORK.get())
                        || !(helper.getBlockEntity(SELF_POWERED_MACHINE_POS)
                        instanceof MachineFrameworkBlockEntity returnedMachine)
                        || returnedMachine.getRedstoneOutputSignal(Direction.NORTH) != 0
                        || !returnedMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                        || returnedMachine.getInventoryHandler().getStackInSlot(0).getCount() != 7) {
                    helper.fail("After its pulse expires, the piston should return exactly one intact machine",
                            SELF_POWERED_MACHINE_POS);
                    return;
                }
                helper.succeed();
            });
        });
    }


    /** Checks one circuit output activates pistons connected to multiple configured I/O faces.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "redstonePiston", timeoutTicks = 30)
    public static void circuitOutputFansOutToMultipleConfiguredPistonFaces(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(2, 2, 2);
        BlockPos northPistonPos = machinePos.north();
        BlockPos eastPistonPos = machinePos.east();
        MachineFrameworkBlockEntity machine = placeMachine(helper, machinePos, Direction.NORTH);
        if (machine == null) return;

        helper.setBlock(northPistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.NORTH));
        helper.setBlock(eastPistonPos, Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));

        RedstoneCircuit circuit = new RedstoneCircuit();
        int source = slot(RedstoneCircuit.GRID_WIDTH - 2, 3);
        int outputRepeater = slot(RedstoneCircuit.GRID_WIDTH - 1, 3);
        circuit.setComponent(source, RedstoneComponent.REDSTONE_BLOCK);
        circuit.setComponent(outputRepeater, RedstoneComponent.REPEATER);
        circuit.setRotation(outputRepeater, 1);
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(helper, circuit));
        ItemStack ioStack = createIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.LEFT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(machinePos), machine);
        helper.runAfterDelay(5, () -> {
            if (machine.getRedstoneOutputSignal(Direction.NORTH) != 15
                    || machine.getRedstoneOutputSignal(Direction.EAST) != 15
                    || !helper.getBlockState(northPistonPos).getValue(PistonBaseBlock.EXTENDED)
                    || !helper.getBlockState(eastPistonPos).getValue(PistonBaseBlock.EXTENDED)) {
                helper.fail("The same circuit output must activate pistons on both OPEN and OUTPUT faces",
                        machinePos);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a moving machine retains its circuit, configuration, and inventory and resumes output after restoration.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "redstonePiston", timeoutTicks = 50)
    public static void movingMachinePreservesRedstoneModuleAndRestoresOutput(GameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 2, 2);
        BlockPos sourcePos = pistonPos.east();
        BlockPos destinationPos = sourcePos.east();
        BlockPos powerPos = pistonPos.below();
        MachineFrameworkBlockEntity machine = placeMachine(helper, sourcePos, Direction.NORTH);
        if (machine == null) return;

        helper.getLevel().setBlock(helper.absolutePos(pistonPos), Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST), 3);
        RedstoneCircuit circuit = new RedstoneCircuit();
        int source = slot(RedstoneCircuit.GRID_WIDTH - 1, 3);
        circuit.setComponent(source, RedstoneComponent.LEVER);
        circuit.getSlotData(source).leverRotation = 1;
        circuit.setLeverState(source, true);
        machine.getModuleHandler().setStackInSlot(0, createRedstoneModule(helper, circuit));
        ItemStack ioStack = createIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        machine.getModuleHandler().setStackInSlot(2, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(sourcePos), machine);
        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 15) {
            helper.fail("The configured machine must emit before the piston moves it", sourcePos);
            return;
        }
        CompoundTag expectedHeldData = machine.saveCustomOnly(helper.getLevel().registryAccess());
        helper.setBlock(powerPos, Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(1, () -> findMovingMachinePayload(helper, sourcePos, destinationPos,
                expectedHeldData, 0));
    }

    /** Waits for piston transit, then checks the moving block entity retains serialized machine data.
     *
     * @param helper GameTest fixture and assertion context
     * @param sourcePos machine's original position
     * @param destinationPos moving machine destination
     * @param expectedHeldData serialized machine contents expected during transit
     * @param waitedTicks elapsed checks while waiting for the moving block entity
     */
    private static void findMovingMachinePayload(GameTestHelper helper, BlockPos sourcePos, BlockPos destinationPos,
                                                 CompoundTag expectedHeldData, int waitedTicks) {
        BlockPos absoluteDestinationPos = helper.absolutePos(destinationPos);
        if (helper.getLevel().getBlockEntity(absoluteDestinationPos) instanceof PistonMovingBlockEntity moving
                && moving instanceof PistonBlockEntityPatch patch) {
            CompoundTag heldData = patch.mte_getHeldBlockEntityData();
            if (heldData == null || !expectedHeldData.equals(heldData)) {
                helper.fail("The moving piston must retain the complete Redstone Module machine payload",
                        destinationPos);
                return;
            }
            if (helper.getLevel().getSignal(absoluteDestinationPos, Direction.SOUTH) != 0) {
                helper.fail("A moving machine must not emit its saved redstone output during transit",
                        destinationPos);
                return;
            }
            CompoundTag movingBlockEntityData = moving.saveWithFullMetadata(helper.getLevel().registryAccess());
            BlockEntity reloadedBlockEntity = BlockEntity.loadStatic(absoluteDestinationPos,
                    helper.getLevel().getBlockState(absoluteDestinationPos), movingBlockEntityData,
                    helper.getLevel().registryAccess());
            if (!(reloadedBlockEntity instanceof PistonMovingBlockEntity reloadedMoving)
                    || !(reloadedMoving instanceof PistonBlockEntityPatch reloadedPatch)
                    || !heldData.equals(reloadedPatch.mte_getHeldBlockEntityData())) {
                helper.fail("A saved and reloaded moving piston must retain the machine payload", destinationPos);
                return;
            }
            helper.getLevel().setBlockEntity(reloadedMoving);
            helper.runAfterDelay(6, () -> verifyRestoredMachineOutput(helper, sourcePos, destinationPos));
            return;
        }

        if (waitedTicks >= 5) {
            helper.fail("The sticky piston did not expose a moving-piston state carrying the machine data",
                    destinationPos);
            return;
        }
        helper.runAfterDelay(1, () -> findMovingMachinePayload(helper, sourcePos, destinationPos,
                expectedHeldData, waitedTicks + 1));
    }

    /** Checks the moved machine is restored with its configuration, inventory, and redstone output.
     *
     * @param helper GameTest fixture and assertion context
     * @param sourcePos original machine position, which must no longer contain a machine
     * @param destinationPos restored machine position
     */
    private static void verifyRestoredMachineOutput(GameTestHelper helper, BlockPos sourcePos,
                                                    BlockPos destinationPos) {
        if (!helper.getBlockState(new BlockPos(1, 2, 2)).getValue(PistonBaseBlock.EXTENDED)
                || !helper.getBlockState(destinationPos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
            helper.fail("The sticky piston must finish extending with the Machine Framework intact", destinationPos);
            return;
        }
        if (!(helper.getBlockEntity(destinationPos) instanceof MachineFrameworkBlockEntity restoredMachine)) {
            helper.fail("The moved machine block entity must be restored", destinationPos);
            return;
        }

        ItemStack redstoneModule = restoredMachine.getModuleHandler().getStackInSlot(0);
        ItemStack ioModule = restoredMachine.getModuleHandler().getStackInSlot(1);
        RedstoneCircuit restoredCircuit = RedstoneCircuit.fromStack(redstoneModule,
                helper.getLevel().registryAccess());
        if (!redstoneModule.is(ModItems.REDSTONE_MODULE.get())
                || restoredCircuit.getComponent(slot(RedstoneCircuit.GRID_WIDTH - 1, 3))
                != RedstoneComponent.LEVER
                || !ioModule.is(ModItems.IO_MODULE.get())
                || !(ioModule.getItem() instanceof IoModuleItem io)
                || io.getFaceModes(ioModule).get(RelativeSide.FRONT) != IoModuleItem.FaceMode.OUTPUT
                || !restoredMachine.getModuleHandler().getStackInSlot(2).is(ModItems.INVENTORY_MODULE.get())
                || !restoredMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                || restoredMachine.getInventoryHandler().getStackInSlot(0).getCount() != 7) {
            helper.fail("The moved machine must retain its circuit, IO configuration, module, and inventory",
                    destinationPos);
            return;
        }
        if (restoredMachine.getRedstoneOutputSignal(Direction.NORTH) != 15
                || helper.getLevel().getSignal(helper.absolutePos(destinationPos), Direction.SOUTH) != 15) {
            helper.fail("The restored machine must resume its north-facing redstone output", destinationPos);
            return;
        }
        if (helper.getBlockState(sourcePos).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
            helper.fail("The original machine position must not contain a duplicate after movement", sourcePos);
            return;
        }
        helper.succeed();
    }

    /** Builds a sticky-piston feedback loop around a machine using either a held Lever or a pulsed Button.
     *
     * @param helper GameTest fixture and assertion context
     * @param pulse whether the circuit source should be a Button pulse instead of a held Lever
     * @return configured machine, or {@code null} if its block entity could not be created
     */
    private static MachineFrameworkBlockEntity configureSelfPoweredPistonMachine(GameTestHelper helper,
                                                                                  boolean pulse) {
        MachineFrameworkBlockEntity machine = placeMachine(helper, SELF_POWERED_MACHINE_POS, Direction.NORTH);
        if (machine == null) return null;

        helper.setBlock(SELF_POWERED_PISTON_POS, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(SELF_POWERED_PISTON_POS.below(), Blocks.STONE);
        helper.setBlock(SELF_POWERED_DESTINATION_POS.below(), Blocks.STONE);
        BlockPos repeaterPos = SELF_POWERED_PISTON_POS.north();
        helper.setBlock(repeaterPos.below(), Blocks.STONE);
        helper.setBlock(repeaterPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH));
        BlockPos[] wirePositions = {
                SELF_POWERED_MACHINE_POS.north(),
                SELF_POWERED_MACHINE_POS.north(2),
                SELF_POWERED_MACHINE_POS.north(2).west(),
                SELF_POWERED_DESTINATION_POS.north(),
                SELF_POWERED_DESTINATION_POS.north(2)
        };
        for (BlockPos wirePos : wirePositions) {
            helper.setBlock(wirePos.below(), Blocks.STONE);
            helper.setBlock(wirePos, Blocks.REDSTONE_WIRE);
        }

        RedstoneCircuit circuit = new RedstoneCircuit();
        int source = slot(RedstoneCircuit.GRID_WIDTH - 1, 3);
        circuit.setComponent(source, pulse ? RedstoneComponent.BUTTON : RedstoneComponent.LEVER);
        if (pulse) {
            circuit.getSlotData(source).buttonRotation = 1;
        } else {
            circuit.getSlotData(source).leverRotation = 1;
            circuit.setLeverState(source, true);
        }
        ItemStack redstoneModuleStack = createRedstoneModule(helper, circuit);
        machine.getModuleHandler().setStackInSlot(0, redstoneModuleStack);
        ItemStack ioStack = createIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        machine.getModuleHandler().setStackInSlot(2, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(SELF_POWERED_MACHINE_POS),
                machine);

        RedstoneCircuit activeCircuit = RedstoneCircuit.fromStack(redstoneModuleStack,
                helper.getLevel().registryAccess());
        if (pulse) {
            activeCircuit.pressButton(source, helper.getLevel().getGameTime());
        } else {
            activeCircuit.setLeverState(source, true);
        }
        activeCircuit.toStack(redstoneModuleStack);
        machine.getModuleHandler().setStackInSlot(0, redstoneModuleStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(SELF_POWERED_MACHINE_POS),
                machine);
        return machine;
    }

    /** Formats the world and redstone states used when a self-powered piston assertion fails.
     *
     * @param helper GameTest fixture and assertion context
     * @return diagnostic summary of machine, wire, repeater, and piston states
     */
    private static String feedbackCircuitState(GameTestHelper helper) {
        BlockPos machineWirePos = SELF_POWERED_MACHINE_POS.north();
        BlockPos destinationWirePos = SELF_POWERED_DESTINATION_POS.north();
        BlockPos repeaterInputPos = SELF_POWERED_MACHINE_POS.north(2).west();
        int sourceOutput = helper.getLevel().getSignal(helper.absolutePos(SELF_POWERED_MACHINE_POS), Direction.SOUTH);
        int destinationOutput = helper.getLevel().getSignal(
                helper.absolutePos(SELF_POWERED_DESTINATION_POS), Direction.SOUTH);
        return "source=" + helper.getBlockState(SELF_POWERED_MACHINE_POS)
                + ", destination=" + helper.getBlockState(SELF_POWERED_DESTINATION_POS)
                + ", sourceOutput=" + sourceOutput
                + ", destinationOutput=" + destinationOutput
                + ", machineWire=" + helper.getBlockState(machineWirePos)
                + ", destinationWire=" + helper.getBlockState(destinationWirePos)
                + ", repeaterInput=" + helper.getBlockState(repeaterInputPos)
                + ", repeater=" + helper.getBlockState(SELF_POWERED_PISTON_POS.north())
                + ", piston=" + helper.getBlockState(SELF_POWERED_PISTON_POS);
    }


    /** Places a Machine Framework at a relative test position and resolves its block entity.
     *
     * @param helper GameTest fixture and assertion context
     * @param pos machine position relative to the test structure
     * @param facing initial machine facing
     * @return placed machine, or {@code null} after recording a fixture failure
     */
    private static MachineFrameworkBlockEntity placeMachine(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, facing));
        if (helper.getBlockEntity(pos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine Framework block entity was not created", pos);
        return null;
    }

    /** Creates an I/O Module stack with all faces initially disabled.
     *
     * @return initialized I/O Module stack
     */
    private static ItemStack createIoModule() {
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        return ioStack;
    }

    /** Creates a Redstone Module stack populated from the supplied circuit design.
     *
     * @param helper GameTest fixture and registry access
     * @param circuit circuit whose components are installed into the module
     * @return configured Redstone Module stack
     */
    private static ItemStack createRedstoneModule(GameTestHelper helper, RedstoneCircuit circuit) {
        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(moduleStack,
                helper.getLevel().registryAccess());
        for (int slot = 0; slot < RedstoneCircuit.GRID_SIZE; slot++) {
            RedstoneComponent component = circuit.getComponent(slot);
            if (component != null) {
                inventory.setStackInSlot(slot, new ItemStack(componentItem(component)));
            }
        }
        circuit.toStack(moduleStack);
        RedstoneModuleItem.saveRedstoneInventory(moduleStack, inventory, helper.getLevel().registryAccess());
        return moduleStack;
    }

    /** Resolves the item representation used to place one circuit component.
     *
     * @param component component to represent
     * @return vanilla or mod item corresponding to the component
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

}