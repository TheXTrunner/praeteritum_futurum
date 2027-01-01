package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.EjectionModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for Ejection Module redstone control, item routes, and dispenser interactions. */
@PrefixGameTestTemplate(false)
public class EjectionModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the GameTest suite instance. */
    public EjectionModuleGameTests() {
    }

    /** Checks the default redstone mode and forward and reverse cycling behavior.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionModuleRedstoneModesCycleAndDefaultToIgnore(GameTestHelper helper) {
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = new ItemStack(module);

        if (!module.supportsRedstoneControl()
                || module.getRedstoneControlMode(stack) != RedstoneControlMode.IGNORE) {
            helper.fail("Ejection should support redstone control and default to IGNORE");
            return;
        }

        module.cycleRedstoneControlMode(stack, false);
        if (module.getRedstoneControlMode(stack) != RedstoneControlMode.HIGH) {
            helper.fail("Normal cycling should advance IGNORE to repeated ejection while powered");
            return;
        }
        module.cycleRedstoneControlMode(stack, false);
        if (module.getRedstoneControlMode(stack) != RedstoneControlMode.LOW) {
            helper.fail("Normal cycling should advance HIGH to repeated ejection while unpowered");
            return;
        }
        module.cycleRedstoneControlMode(stack, false);
        if (module.getRedstoneControlMode(stack) != RedstoneControlMode.PULSE) {
            helper.fail("Normal cycling should advance LOW to pulse-triggered ejection");
            return;
        }
        module.cycleRedstoneControlMode(stack, true);
        if (module.getRedstoneControlMode(stack) != RedstoneControlMode.LOW) {
            helper.fail("Shift-cycling should move backward through ejection control modes");
            return;
        }
        module.cycleRedstoneControlMode(stack, true);
        module.cycleRedstoneControlMode(stack, true);
        if (module.getRedstoneControlMode(stack) != RedstoneControlMode.IGNORE) {
            helper.fail("Reverse cycling should wrap from HIGH back to IGNORE");
            return;
        }
        module.cycleRedstoneControlMode(stack, true);
        if (module.getRedstoneControlMode(stack) != RedstoneControlMode.PULSE) {
            helper.fail("Reverse cycling from IGNORE should wrap to PULSE");
            return;
        }

        helper.succeed();
    }

    /** Verifies that the redstone indicator reflects whether the selected control mode permits ejection.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionRedstoneIndicatorReflectsRunPermission(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int ejectionSlot = 13;
        int redstoneSlot = 12;
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = new ItemStack(module);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, stack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        module.setRedstoneControlMode(stack, RedstoneControlMode.LOW);
        if (!module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("LOW mode should show active while its control signal is absent");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 15);
        module.setRedstoneControlMode(stack, RedstoneControlMode.HIGH);
        if (!module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("HIGH mode should show active while its control signal is present");
            return;
        }

        module.setRedstoneControlMode(stack, RedstoneControlMode.LOW);
        if (module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("LOW mode should show inactive while its control signal is present");
            return;
        }

        module.setRedstoneControlMode(stack, RedstoneControlMode.PULSE);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        if (module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("PULSE mode should show inactive when no rising edge is queued");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 0);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        machine.setModuleData(redstoneSlot, 3, 15);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        machine.setModuleData(redstoneSlot, 3, 0);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        if (!module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("PULSE mode should show active while an ejection pass is queued");
            return;
        }

        helper.succeed();
    }

    /** Ensures toggling redstone sources does not alter the independent I/O route configuration.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionRedstoneSourcesToggleIndependentlyFromIoRoutes(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int ejectionSlot = 13;
        int redstoneSlot = 12;
        int ioSlot = 14;
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = new ItemStack(module);
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        Direction machineFacing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        helper.getLevel().setBlock(machinePos.relative(machineFacing), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, stack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.setModuleData(redstoneSlot, 3, 15);
        module.setIoMode(stack, GridDirection.RIGHT, EjectionModuleItem.IoMode.ENABLED);

        if (!module.isRedstoneControlSourceEnabled(stack, GridDirection.LEFT)
                || module.getRedstoneControlSignal(stack, machine, ejectionSlot) != 15) {
            helper.fail("Adjacent redstone sources should remain enabled by default");
            return;
        }

        module.toggleRedstoneControlSource(stack, machine, ejectionSlot, GridDirection.LEFT);
        if (module.isRedstoneControlSourceEnabled(stack, GridDirection.LEFT)
                || module.getRedstoneControlSignal(stack, machine, ejectionSlot) != 15) {
            helper.fail("Disabling one adjacent source should leave the other source active");
            return;
        }
        if (module.getIoMode(stack, GridDirection.RIGHT) != EjectionModuleItem.IoMode.ENABLED) {
            helper.fail("Changing the control-source role must not change the Ejection IO route");
            return;
        }

        module.toggleRedstoneControlSource(stack, machine, ejectionSlot, GridDirection.RIGHT);
        if (module.getRedstoneControlSignal(stack, machine, ejectionSlot) != 0) {
            helper.fail("Ignoring every adjacent source should remove their signal");
            return;
        }

        module.toggleRedstoneControlSource(stack, machine, ejectionSlot, GridDirection.LEFT);
        if (module.getRedstoneControlSignal(stack, machine, ejectionSlot) != 15) {
            helper.fail("Re-enabling the Redstone Module source should restore its signal");
            return;
        }
        module.toggleRedstoneControlSource(stack, machine, ejectionSlot, GridDirection.RIGHT);

        helper.succeed();
    }

    /** Checks that a distinct enabled I/O route still ejects while another I/O module supplies control power.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionUsesEnabledIoRouteWhenAnotherIoIsRedstoneControl(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int controlIoSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int outputIoSlot = GridDirection.RIGHT.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        module.setRedstoneControlMode(ejectionStack, RedstoneControlMode.HIGH);
        module.setIoMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.IoMode.ENABLED);
        module.setIoMode(ejectionStack, GridDirection.RIGHT, EjectionModuleItem.IoMode.ENABLED);

        ItemStack controlIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(controlIoStack, RelativeSide.BACK, IoModuleItem.FaceMode.INPUT);
        ItemStack outputIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(outputIoStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        machine.getModuleHandler().setStackInSlot(controlIoSlot, controlIoStack);
        machine.getModuleHandler().setStackInSlot(outputIoSlot, outputIoStack);
        installInventoryModule(machine, inventorySlot);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIAMOND));

        Direction machineFacing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        helper.getLevel().setBlock(machine.getBlockPos().relative(machineFacing.getOpposite()),
                Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        module.toggleRedstoneControlSource(ejectionStack, machine, ejectionSlot, GridDirection.RIGHT);

        if (machine.getRedstoneInputSignal(controlIoSlot) != 15
                || module.getRedstoneControlSignal(ejectionStack, machine, ejectionSlot) != 15) {
            helper.fail("The input-only control IO should provide redstone independently of the output IO route");
            return;
        }

        waitForSeparateIoRoute(helper, machine, module, ejectionStack, ejectionSlot, inventorySlot, 0);
    }

    /** Verifies that one pulse processes items from each distinct enabled I/O route.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionCombinesDistinctEnabledIoRoutesForOnePulse(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = configurePulseEjectionRoutes(
                helper, machine, RelativeSide.FRONT, RelativeSide.BACK, 2);
        if (ejectionStack == null) return;

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            int droppedItems = countDroppedItems(helper, machine.getBlockPos(), Items.DIAMOND);
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!remaining.isEmpty() || droppedItems != 2) {
                helper.fail("One pulse should use both distinct enabled IO routes; remaining="
                        + remaining + ", dropped=" + droppedItems);
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures overlapping enabled I/O faces do not process the same route twice in one pulse.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionProcessesOverlappingIoFacesOnlyOncePerPulse(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = configurePulseEjectionRoutes(
                helper, machine, RelativeSide.FRONT, RelativeSide.FRONT, 2);
        if (ejectionStack == null) return;

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            int droppedItems = countDroppedItems(helper, machine.getBlockPos(), Items.DIAMOND);
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (remaining.getCount() != 1 || droppedItems != 1) {
                helper.fail("Overlapping IO faces should eject once in a single pulse; remaining="
                        + remaining + ", dropped=" + droppedItems);
                return;
            }
            helper.succeed();
        });
    }

    /** Checks that DROP items spawn at the center of the machine's output face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionDropSpawnsAtMachineFaceCenter(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        module.setRedstoneControlMode(stack, RedstoneControlMode.HIGH);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, stack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIAMOND));

        waitForDropPosition(helper, machine, module, stack, ejectionSlot, 0);
    }

    /** Verifies that the Ejection overlay does not cover the slot below its downward control.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionOverlayDoesNotCoverSlotBelowDownButton(GameTestHelper helper) {
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        if (module.doesOverlayCoverSlot(0, 0, 0, 36)) {
            helper.fail("The Ejection overlay must not cover the slot below its DOWN button");
            return;
        }

        helper.succeed();
    }

    /** Checks that pulse mode queues one pass per rising redstone edge and does not repeat while held.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionPulseModeQueuesOnePassPerRisingEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int ejectionSlot = 13;
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int dropSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);

        EjectionModuleItem ejectionModule = ModItems.EJECTION_MODULE.get();
        ItemStack ejectionStack = new ItemStack(ejectionModule);
        ejectionModule.setRedstoneControlMode(ejectionStack, RedstoneControlMode.PULSE);
        ejectionModule.setInventoryMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.CATCH);
        ejectionModule.setInventoryMode(ejectionStack, GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        machine.getModuleHandler().setStackInSlot(catchSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(dropSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        ejectionModule.setIoMode(ejectionStack, GridDirection.UP, EjectionModuleItem.IoMode.ENABLED);
        machine.getInventoryHandler().setStackInSlot(dropSlot, new ItemStack(Items.COBBLESTONE, 64));

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos leverPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(leverPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var unpoweredLever = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, false);
        helper.getLevel().setBlock(leverPos, unpoweredLever, 3);

        if (machine.getRedstoneInputSignal() != 0) {
            helper.fail("The OPEN I/O face should read the initially unpowered external lever as zero");
            return;
        }

        helper.runAfterDelay(2, () -> {
            helper.getLevel().setBlock(leverPos, unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
            helper.runAfterDelay(1, () -> {
                helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
                helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                    if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 1)) {
                        helper.fail("A short rising-edge pulse should queue one ejection pass");
                        return;
                    }

                    helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                        if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 1)) {
                            helper.fail("A single pulse must not eject repeatedly after its pending pass is consumed");
                            return;
                        }

                        helper.getLevel().setBlock(leverPos,
                                unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
                        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                            if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 2)) {
                                helper.fail("A new rising edge should queue exactly one more ejection pass");
                                return;
                            }

                            helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                                if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 2)) {
                                    helper.fail("Holding the signal on must not retrigger pulse-mode ejection");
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

    /** Verifies that a water bucket returns its empty bucket to machine inventory after dispensing.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBucketRemainderReturnsToMachineInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        machine.getModuleHandler().setStackInSlot(ejectionSlot,
                createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE));
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos waterPos = machine.getBlockPos().relative(outputDirection);
        helper.getLevel().setBlock(waterPos, Blocks.WATER.defaultBlockState(), 3);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.BUCKET, 2));

        waitForBucketDispense(helper, machine, inventorySlot, waterPos, ejectionSlot, 0);
    }

    /** Verifies that a bucket filled by a dispenser interaction is routed to the configured CATCH inventory.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBucketRemainderUsesConfiguredCatchInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        configureAnimalEjection(machine, Items.BUCKET);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos waterPos = machine.getBlockPos().relative(outputDirection);
        helper.getLevel().setBlock(waterPos, Blocks.WATER.defaultBlockState(), 3);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.BUCKET, 2));

        waitForBucketDispenseIntoCatch(helper, machine, inventorySlot, catchSlot, waterPos, ejectionSlot, 0);
    }

    /** Verifies that emptying a water bucket returns its empty bucket to the configured CATCH inventory.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseFilledWaterBucketReturnsEmptyBucketToCatchInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        configureAnimalEjection(machine, Items.WATER_BUCKET);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos waterPos = machine.getBlockPos().relative(outputDirection);
        helper.getLevel().setBlock(waterPos, Blocks.AIR.defaultBlockState(), 3);
        waitForPlacedBucketRemainder(helper, machine, inventorySlot, catchSlot, waterPos, ejectionSlot, 0);
    }

    /** Verifies that an empty-bucket result stays in its source slot when no CATCH inventory is configured.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseFilledWaterBucketKeepsEmptyBucketInSourceWithoutCatch(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        machine.getModuleHandler().setStackInSlot(ejectionSlot,
                createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE));
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.WATER_BUCKET));

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos waterPos = machine.getBlockPos().relative(outputDirection);
        helper.getLevel().setBlock(waterPos, Blocks.AIR.defaultBlockState(), 3);
        waitForPlacedBucketRemainder(helper, machine, inventorySlot, -1, waterPos, ejectionSlot, 0);
    }

    /** Checks that a bucket milks a cow and routes the resulting milk bucket to CATCH storage.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBucketMilksCowAndCatchesMilkBucket(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(13);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(13);
        configureAnimalEjection(machine, Items.BUCKET);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos cowPos = machine.getBlockPos().relative(outputDirection);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for bucket dispensing test");
            return;
        }
        cow.moveTo(cowPos.getX() + 0.5, cowPos.getY(), cowPos.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        waitForAnimalProduct(helper, machine, inventorySlot, catchSlot, Items.MILK_BUCKET, false, 0);
    }

    /** Checks that a bucket milks a goat and routes the resulting milk bucket to CATCH storage.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBucketMilksGoatAndCatchesMilkBucket(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(13);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(13);
        configureAnimalEjection(machine, Items.BUCKET);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos goatPos = machine.getBlockPos().relative(outputDirection);
        Goat goat = EntityType.GOAT.create(helper.getLevel());
        if (goat == null) {
            helper.fail("Could not create goat for bucket dispensing test");
            return;
        }
        goat.moveTo(goatPos.getX() + 0.5, goatPos.getY(), goatPos.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(goat);

        waitForAnimalProduct(helper, machine, inventorySlot, catchSlot, Items.MILK_BUCKET, false, 0);
    }

    /** Checks that a bowl collects stew from a mooshroom and routes the result to CATCH storage.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBowlCollectsMooshroomStew(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(13);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(13);
        configureAnimalEjection(machine, Items.BOWL);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos mooshroomPos = machine.getBlockPos().relative(outputDirection);
        MushroomCow mooshroom = EntityType.MOOSHROOM.create(helper.getLevel());
        if (mooshroom == null) {
            helper.fail("Could not create mooshroom for bowl dispensing test");
            return;
        }
        mooshroom.moveTo(mooshroomPos.getX() + 0.5, mooshroomPos.getY(),
                mooshroomPos.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(mooshroom);

        waitForAnimalProduct(helper, machine, inventorySlot, catchSlot, Items.MUSHROOM_STEW, false, 0);
    }

    /** Verifies that dispensing a bowl preserves suspicious stew effects from a brown mooshroom.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBowlPreservesBrownMooshroomSuspiciousStewEffects(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(13);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(13);
        configureAnimalEjection(machine, Items.BOWL);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos mooshroomPos = machine.getBlockPos().relative(outputDirection);
        MushroomCow mooshroom = EntityType.MOOSHROOM.create(helper.getLevel());
        if (mooshroom == null) {
            helper.fail("Could not create brown mooshroom for suspicious stew test");
            return;
        }
        mooshroom.setVariant(MushroomCow.MushroomType.BROWN);
        mooshroom.moveTo(mooshroomPos.getX() + 0.5, mooshroomPos.getY(),
                mooshroomPos.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(mooshroom);

        var fakePlayer = FakePlayerFactory.getMinecraft(helper.getLevel());
        fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DANDELION));
        mooshroom.mobInteract(fakePlayer, InteractionHand.MAIN_HAND);

        waitForAnimalProduct(helper, machine, inventorySlot, catchSlot,
                Items.SUSPICIOUS_STEW, true, 0);
    }

    /** Checks that a flower is used on a brown mooshroom before a bowl collects its suspicious stew.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseFlowerFeedsBrownMooshroomForSuspiciousStew(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(13);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(13);
        configureAnimalEjection(machine, Items.DANDELION);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos mooshroomPos = machine.getBlockPos().relative(outputDirection);
        MushroomCow mooshroom = EntityType.MOOSHROOM.create(helper.getLevel());
        if (mooshroom == null) {
            helper.fail("Could not create brown mooshroom for flower dispensing test");
            return;
        }
        mooshroom.setVariant(MushroomCow.MushroomType.BROWN);
        mooshroom.moveTo(mooshroomPos.getX() + 0.5, mooshroomPos.getY(),
                mooshroomPos.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(mooshroom);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (!machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()
                    || !machine.getInventoryHandler().getStackInSlot(catchSlot).isEmpty()) {
                helper.fail("Ejector should feed the flower to the brown mooshroom instead of routing it as an item");
                return;
            }

            machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.BOWL));
            waitForAnimalProduct(helper, machine, inventorySlot, catchSlot,
                    Items.SUSPICIOUS_STEW, true, 0);
        });
    }

    /** Places an unconfigured machine for Ejection behavior tests.
     *
     * @param helper active GameTest helper
     * @return placed machine, or {@code null} after recording a failure if its block entity is absent
     */
    private static MachineFrameworkBlockEntity createEjectionMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

    /** Creates an Ejection Module stack with one configured inventory route.
     *
     * @param inventoryDirection adjacent direction of the source inventory
     * @param mode behavior assigned to that inventory route
     * @return configured Ejection Module stack
     */
    private static ItemStack createEjectionStack(GridDirection inventoryDirection,
                                                  EjectionModuleItem.InventoryMode mode) {
        ItemStack stack = new ItemStack(ModItems.EJECTION_MODULE.get());
        ModItems.EJECTION_MODULE.get().setInventoryMode(stack, inventoryDirection, mode);
        return stack;
    }

    /** Installs an I/O Module with its front face open to output and enables the adjacent Ejection route.
     *
     * @param machine machine receiving the I/O Module
     * @param slot module-grid slot for the I/O Module
     */
    private static void installIoModule(MachineFrameworkBlockEntity machine, int slot) {
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(slot, ioStack);

        for (int ejectionSlot = 0; ejectionSlot < MachineGridLayout.MACHINE_FRAMEWORK.slotCount(); ejectionSlot++) {
            ItemStack ejectionStack = machine.getModuleHandler().getStackInSlot(ejectionSlot);
            if (!(ejectionStack.getItem() instanceof EjectionModuleItem ejectionModule)) continue;
            for (GridDirection direction : GridDirection.VALUES) {
                if (direction.getAdjacentSlotIndex(ejectionSlot) == slot) {
                    ejectionModule.setIoMode(ejectionStack, direction, EjectionModuleItem.IoMode.ENABLED);
                    return;
                }
            }
        }
    }

    /** Installs an Inventory Module at the specified machine-grid slot.
     *
     * @param machine machine receiving the Inventory Module
     * @param slot module-grid slot to populate
     */
    private static void installInventoryModule(MachineFrameworkBlockEntity machine, int slot) {
        machine.getModuleHandler().setStackInSlot(slot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
    }

    /** Configures dispense and catch routes for an animal product supplied through an inventory.
     *
     * @param machine machine receiving the Ejection, I/O, and Inventory Modules
     * @param sourceItem animal-use item placed in the dispense source inventory
     */
    private static void configureAnimalEjection(MachineFrameworkBlockEntity machine, Item sourceItem) {
        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(
                GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE);
        ModItems.EJECTION_MODULE.get().setInventoryMode(
                ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.CATCH);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, catchSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(sourceItem));
    }

    /** Installs a pulse-controlled Ejection route with two configured I/O faces and a stocked source inventory.
     *
     * @param helper active GameTest helper for reporting fixture setup failure
     * @param machine machine receiving the modules and source items
     * @param leftFace face mode for the I/O Module left of Ejection
     * @param rightFace face mode for the I/O Module right of Ejection
     * @param inputCount number of diamonds stocked for the route
     * @return configured Ejection stack after creating one rising-edge pulse, or {@code null} on failure
     */
    private static ItemStack configurePulseEjectionRoutes(GameTestHelper helper,
                                                          MachineFrameworkBlockEntity machine,
                                                          RelativeSide leftFace,
                                                          RelativeSide rightFace,
                                                          int inputCount) {
        int ejectionSlot = 13;
        int controlSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int leftIoSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int rightIoSlot = GridDirection.RIGHT.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack ejectionStack = new ItemStack(module);
        module.setRedstoneControlMode(ejectionStack, RedstoneControlMode.PULSE);
        module.setInventoryMode(ejectionStack, GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        module.setIoMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.IoMode.ENABLED);
        module.setIoMode(ejectionStack, GridDirection.RIGHT, EjectionModuleItem.IoMode.ENABLED);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        machine.getModuleHandler().setStackInSlot(controlSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        ItemStack leftIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(leftIoStack, leftFace, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(leftIoSlot, leftIoStack);
        ItemStack rightIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(rightIoStack, rightFace, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(rightIoSlot, rightIoStack);
        installInventoryModule(machine, inventorySlot);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIAMOND, inputCount));

        machine.setModuleData(controlSlot, 1, 0);
        module.isRedstoneControlSatisfied(ejectionStack, machine, ejectionSlot);
        machine.setModuleData(controlSlot, 1, 15);
        if (!module.isRedstoneControlSatisfied(ejectionStack, machine, ejectionSlot)) {
            helper.fail("The test redstone source should queue one rising-edge pulse");
            return null;
        }
        return ejectionStack;
    }

    /** Counts matching dropped item entities within six blocks of the test position.
     *
     * @param helper active GameTest helper
     * @param center center position for the search bounds
     * @param item item type to count
     * @return total item count across matching entities
     */
    private static int countDroppedItems(GameTestHelper helper, BlockPos center, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(6.0))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(item))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
    }

    /** Polls until the dispense input is consumed and the requested animal product reaches the catch slot.
     *
     * @param helper active GameTest helper
     * @param machine machine whose source and catch inventories are checked
     * @param inventorySlot source slot expected to be emptied by use
     * @param catchSlot destination slot for the returned product
     * @param expectedItem expected returned item
     * @param requiresStewEffects whether a suspicious stew must carry effect data
     * @param ticksWaited elapsed ticks used to bound the asynchronous assertion
     */
    private static void waitForAnimalProduct(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                             int inventorySlot, int catchSlot, Item expectedItem,
                                             boolean requiresStewEffects, int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            ItemStack remainingInput = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            ItemStack caughtProduct = machine.getInventoryHandler().getStackInSlot(catchSlot);
            if (remainingInput.isEmpty() && caughtProduct.is(expectedItem)
                    && (!requiresStewEffects
                    || caughtProduct.get(DataComponents.SUSPICIOUS_STEW_EFFECTS) != null)) {
                helper.succeed();
                return;
            }
            if (ticksWaited >= Config.getIoTransferTickRate() + 2) {
                helper.fail("Expected " + expectedItem + " in the catch slot; remaining="
                        + remainingInput + ", caught=" + caughtProduct);
                return;
            }
            waitForAnimalProduct(helper, machine, inventorySlot, catchSlot, expectedItem,
                    requiresStewEffects, ticksWaited + 1);
        });
    }

    /** Checks that the expected count split remains between catch and drop destination slots.
     *
     * @param machine machine whose inventory is checked
     * @param catchSlot slot receiving returned items
     * @param dropSlot source slot expected to retain the remaining stack
     * @param expectedCount expected count in the catch slot
     * @return whether both slot counts match the expected transfer
     */
    private static boolean hasExpectedTransfer(MachineFrameworkBlockEntity machine,
                                               int catchSlot, int dropSlot, int expectedCount) {
        return machine.getInventoryHandler().getStackInSlot(catchSlot).getCount() == expectedCount
                && machine.getInventoryHandler().getStackInSlot(dropSlot).getCount() == 64 - expectedCount;
    }

    /** Waits for the next configured Ejection tick and verifies the enabled I/O face ejects its inventory item.
     *
     * @param helper active GameTest helper
     * @param machine machine whose Ejection and source inventory are checked
     * @param module Ejection implementation to tick
     * @param ejectionStack configured Ejection stack
     * @param ejectionSlot installed Ejection module slot
     * @param inventorySlot source inventory slot expected to empty
     * @param ticksWaited elapsed ticks used to bound waiting for a tick boundary
     */
    private static void waitForSeparateIoRoute(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                               EjectionModuleItem module, ItemStack ejectionStack,
                                               int ejectionSlot, int inventorySlot, int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            int tickRate = Config.getIoTransferTickRate();
            if (helper.getLevel().getGameTime() % tickRate != 0) {
                if (ticksWaited >= tickRate + 1) {
                    helper.fail("Could not reach an Ejection tick for the separate IO route check");
                    return;
                }
                waitForSeparateIoRoute(helper, machine, module, ejectionStack,
                        ejectionSlot, inventorySlot, ticksWaited + 1);
                return;
            }

            module.tickModule(helper.getLevel(), machine.getBlockPos(), machine, ejectionSlot, ejectionStack);
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            boolean droppedDiamond = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(machine.getBlockPos()).inflate(4.0))
                    .stream()
                    .anyMatch(itemEntity -> itemEntity.getItem().is(Items.DIAMOND));
            if (!remaining.isEmpty() || !droppedDiamond) {
                helper.fail("The enabled right-side OUTPUT IO should eject from its inventory source; remaining="
                        + remaining + ", droppedDiamond=" + droppedDiamond);
                return;
            }
            helper.succeed();
        });
    }

    /** Waits for an Ejection tick, temporarily bypasses redstone gating, and verifies dropped-item launch position and speed.
     *
     * @param helper active GameTest helper
     * @param machine machine defining the drop origin and facing
     * @param module Ejection implementation to tick
     * @param stack configured Ejection stack whose control mode is temporarily changed
     * @param ejectionSlot installed Ejection module slot
     * @param ticksWaited elapsed ticks used to bound waiting for a tick boundary
     */
    private static void waitForDropPosition(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                            EjectionModuleItem module, ItemStack stack, int ejectionSlot,
                                            int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            int tickRate = Config.getIoTransferTickRate();
            if (helper.getLevel().getGameTime() % tickRate != 0) {
                if (ticksWaited >= tickRate + 1) {
                    helper.fail("Could not reach an Ejection tick for the DROP position check");
                    return;
                }
                waitForDropPosition(helper, machine, module, stack, ejectionSlot, ticksWaited + 1);
                return;
            }

            module.setRedstoneControlMode(stack, RedstoneControlMode.IGNORE);
            module.tickModule(helper.getLevel(), machine.getBlockPos(), machine, ejectionSlot, stack);
            module.setRedstoneControlMode(stack, RedstoneControlMode.HIGH);

            ItemEntity droppedItem = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(machine.getBlockPos()).inflate(3.0))
                    .stream()
                    .filter(itemEntity -> itemEntity.getItem().is(Items.DIAMOND))
                    .findFirst()
                    .orElse(null);
            if (droppedItem == null) {
                helper.fail("The Ejection DROP path should create an item entity");
                return;
            }

            Direction direction = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
            double expectedX = machine.getBlockPos().getX() + 0.5 + direction.getStepX() * 0.5;
            double expectedY = machine.getBlockPos().getY() + 0.5 + direction.getStepY() * 0.5;
            double expectedZ = machine.getBlockPos().getZ() + 0.5 + direction.getStepZ() * 0.5;
            if (Math.abs(droppedItem.getX() - expectedX) > 1.0E-6
                    || Math.abs(droppedItem.getY() - expectedY) > 1.0E-6
                    || Math.abs(droppedItem.getZ() - expectedZ) > 1.0E-6) {
                helper.fail("Ejection DROP should spawn at " + expectedX + ", " + expectedY + ", " + expectedZ
                        + " but spawned at " + droppedItem.position());
                return;
            }

            double forwardSpeed = droppedItem.getDeltaMovement().x * direction.getStepX()
                    + droppedItem.getDeltaMovement().z * direction.getStepZ();
            double vanillaSpread = 0.0172275 * 6;
            if (forwardSpeed < 0.2 - vanillaSpread || forwardSpeed > 0.3 + vanillaSpread) {
                helper.fail("Ejection DROP forward velocity should use vanilla-style launch motion, got "
                        + forwardSpeed);
                return;
            }

            helper.succeed();
        });
    }

    /** Polls for water pickup and the filled bucket remainder, then removes the tested Ejection module.
     *
     * @param helper active GameTest helper
     * @param machine machine whose inventory and target block are checked
     * @param inventorySlot source slot that should retain the next empty bucket
     * @param waterPos block position expected to be drained by bucket use
     * @param ejectionSlot installed Ejection module slot removed when the assertion succeeds
     * @param ticksWaited elapsed ticks used to bound the asynchronous assertion
     */
    private static void waitForBucketDispense(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                              int inventorySlot, BlockPos waterPos, int ejectionSlot,
                                              int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            int waterBuckets = 0;
            for (int slot = 0; slot < machine.getInventoryHandler().getSlots(); slot++) {
                ItemStack stack = machine.getInventoryHandler().getStackInSlot(slot);
                if (stack.is(Items.WATER_BUCKET)) {
                    waterBuckets += stack.getCount();
                }
            }

            ItemStack remainingBuckets = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (remainingBuckets.getCount() == 1 && waterBuckets == 1
                    && helper.getLevel().getBlockState(waterPos).isAir()) {
                machine.getModuleHandler().setStackInSlot(ejectionSlot, ItemStack.EMPTY);
                helper.succeed();
                return;
            }

            if (ticksWaited >= Config.getIoTransferTickRate() + 2) {
                helper.fail("Dispensing a bucket stack should pick up water and retain the filled bucket; remaining="
                        + remainingBuckets + ", waterBuckets=" + waterBuckets + ", target="
                        + helper.getLevel().getBlockState(waterPos) + ", fluid="
                        + helper.getLevel().getFluidState(waterPos));
                return;
            }

            waitForBucketDispense(helper, machine, inventorySlot, waterPos, ejectionSlot, ticksWaited + 1);
        });
    }

    /** Polls for water pickup and verifies the filled bucket reaches CATCH rather than an unconfigured slot.
     *
     * @param helper active GameTest helper
     * @param machine machine whose inventory and target block are checked
     * @param inventorySlot source slot that should retain the next empty bucket
     * @param catchSlot configured destination for the filled bucket
     * @param waterPos block position expected to be drained by bucket use
     * @param ejectionSlot installed Ejection module slot removed when the assertion succeeds
     * @param ticksWaited elapsed ticks used to bound the asynchronous assertion
     */
    private static void waitForBucketDispenseIntoCatch(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                        int inventorySlot, int catchSlot, BlockPos waterPos,
                                                        int ejectionSlot, int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            ItemStack caught = machine.getInventoryHandler().getStackInSlot(catchSlot);
            ItemStack remainingBuckets = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            int misplacedWaterBuckets = 0;
            for (int slot = 0; slot < machine.getInventoryHandler().getSlots(); slot++) {
                if (slot != catchSlot && machine.getInventoryHandler().getStackInSlot(slot).is(Items.WATER_BUCKET)) {
                    misplacedWaterBuckets += machine.getInventoryHandler().getStackInSlot(slot).getCount();
                }
            }

            if (caught.is(Items.WATER_BUCKET) && caught.getCount() == 1
                    && remainingBuckets.is(Items.BUCKET) && remainingBuckets.getCount() == 1
                    && misplacedWaterBuckets == 0 && helper.getLevel().getBlockState(waterPos).isAir()) {
                machine.getModuleHandler().setStackInSlot(ejectionSlot, ItemStack.EMPTY);
                helper.succeed();
                return;
            }

            if (ticksWaited >= Config.getIoTransferTickRate() + 2) {
                helper.fail("Dispensed filled bucket should be routed to CATCH; caught=" + caught
                        + ", remaining=" + remainingBuckets + ", misplacedWaterBuckets=" + misplacedWaterBuckets
                        + ", target=" + helper.getLevel().getBlockState(waterPos)
                        + ", fluid=" + helper.getLevel().getFluidState(waterPos));
                return;
            }

            waitForBucketDispenseIntoCatch(helper, machine, inventorySlot, catchSlot, waterPos,
                    ejectionSlot, ticksWaited + 1);
        });
    }

    /** Polls for water placement and verifies the returned empty bucket reaches CATCH.
     *
     * @param helper active GameTest helper
     * @param machine machine whose source and catch inventories are checked
     * @param inventorySlot source slot that should be emptied by the dispense action
     * @param catchSlot configured destination for the returned empty bucket
     * @param waterPos block position expected to contain the placed water
     * @param ejectionSlot installed Ejection module slot removed when the assertion succeeds
     * @param ticksWaited elapsed ticks used to bound the asynchronous assertion
     */
    private static void waitForPlacedBucketRemainder(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                      int inventorySlot, int catchSlot, BlockPos waterPos,
                                                      int ejectionSlot, int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            ItemStack source = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            ItemStack caught = catchSlot >= 0
                    ? machine.getInventoryHandler().getStackInSlot(catchSlot)
                    : ItemStack.EMPTY;
            boolean returnedToExpectedInventory = catchSlot >= 0
                    ? source.isEmpty() && caught.is(Items.BUCKET) && caught.getCount() == 1
                    : source.is(Items.BUCKET) && source.getCount() == 1 && caught.isEmpty();
            if (returnedToExpectedInventory
                    && helper.getLevel().getBlockState(waterPos).is(Blocks.WATER)) {
                machine.getModuleHandler().setStackInSlot(ejectionSlot, ItemStack.EMPTY);
                helper.succeed();
                return;
            }

            if (ticksWaited >= Config.getIoTransferTickRate() + 2) {
                helper.fail("Dispensed water bucket should route its empty bucket according to CATCH configuration; source=" + source
                        + ", caught=" + caught + ", target=" + helper.getLevel().getBlockState(waterPos));
                return;
            }

            waitForPlacedBucketRemainder(helper, machine, inventorySlot, catchSlot, waterPos,
                    ejectionSlot, ticksWaited + 1);
        });
    }
}