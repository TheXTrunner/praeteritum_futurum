package com.thextrunner.praeteritum_futurum.gametest;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public class BlockManipulatorGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int MANIPULATOR_SLOT = 13;

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorSupportsActionNeutralPulseControl(GameTestHelper helper) {
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack stack = new ItemStack(module);
        module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.PULSE);

        boolean supportsPulse = false;
        for (BaseModuleItem.RedstoneControlMode mode : module.getSupportedRedstoneControlModes()) {
            if (mode == BaseModuleItem.RedstoneControlMode.PULSE) {
                supportsPulse = true;
                break;
            }
        }
        boolean hasActionNeutralLabel = module.getRedstoneControlTooltip(stack).stream()
                .anyMatch(line -> line.getString().contains("Activate on pulse"));

        if (!supportsPulse || !hasActionNeutralLabel) {
            helper.fail("Block Manipulator pulse control should be available and action-neutral");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorBreaksThroughProcessingEngine(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || stored.getItem() != Items.STONE || stored.getCount() != 1) {
                helper.fail("The Block Manipulator should break the configured target and store its drop");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorUsesSilkTouchLoot(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.CAKE.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || !machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()) {
                helper.fail("Silk Touch should break cake without dropping a cake item");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorCanPickUpBuddingAmethyst(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.BUDDING_AMETHYST.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || stored.getItem() != Items.BUDDING_AMETHYST) {
                helper.fail("The Block Manipulator should preserve budding amethyst despite its vanilla no-drop rule");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPreservesSpawnerData(GameTestHelper helper) {
        blockManipulatorPreservesSpawnerData(helper, Blocks.SPAWNER);
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPreservesTrialSpawnerData(GameTestHelper helper) {
        blockManipulatorPreservesSpawnerData(helper, Blocks.TRIAL_SPAWNER);
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPreservesBeesInBeehive(GameTestHelper helper) {
        blockManipulatorPreservesBees(helper, Blocks.BEEHIVE);
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPreservesBeesInBeeNest(GameTestHelper helper) {
        blockManipulatorPreservesBees(helper, Blocks.BEE_NEST);
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesThroughProcessingEngine(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.COBBLESTONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.COBBLESTONE)
                    || !machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()) {
                helper.fail("The Block Manipulator should place the inventory block at the configured target");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesScaffolding(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Blocks.SCAFFOLDING));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.SCAFFOLDING)
                    || !machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()) {
                helper.fail("The Block Manipulator should place scaffolding and consume the stored item");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPulseRunsOncePerRisingEdge(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        module.setRedstoneControlMode(moduleStack, BaseModuleItem.RedstoneControlMode.PULSE);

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

    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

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

    private static boolean targetIsBroken(MachineFrameworkBlockEntity machine, GameTestHelper helper,
                                          BlockPos targetPos, int inventorySlot, int expectedCount) {
        ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
        return helper.getLevel().getBlockState(targetPos).isAir()
                && stored.getItem() == Items.STONE && stored.getCount() == expectedCount;
    }

    private static void blockManipulatorPreservesBees(GameTestHelper helper,
                                                        net.minecraft.world.level.block.Block beeBlock) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, beeBlock.defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(targetPos) instanceof BeehiveBlockEntity beehive)) {
            helper.fail("Beehive and bee nest blocks should create a BeehiveBlockEntity");
            return;
        }
        beehive.storeBee(BeehiveBlockEntity.Occupant.create(0));
        beehive.setChanged();

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            var storedBees = stored.get(DataComponents.BEES);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || stored.getItem() != beeBlock.asItem()
                    || storedBees == null
                    || storedBees.size() != 1) {
                helper.fail("The Block Manipulator should Silk Touch-break " + beeBlock.getDescriptionId()
                        + " and preserve its bee data in the stored block item");
                return;
            }
            helper.succeed();
        });
    }

    private static void blockManipulatorPreservesSpawnerData(GameTestHelper helper,
                                                               net.minecraft.world.level.block.Block spawnerBlock) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, spawnerBlock.defaultBlockState(), 3);

        BlockEntity originalBlockEntity = helper.getLevel().getBlockEntity(targetPos);
        if (originalBlockEntity == null) {
            helper.fail("Spawner blocks should create a block entity");
            return;
        }
        if (originalBlockEntity instanceof SpawnerBlockEntity spawner) {
            spawner.getSpawner().setEntityId(EntityType.PIG, helper.getLevel(), helper.getLevel().getRandom(), targetPos);
        }
        CompoundTag expectedData = originalBlockEntity.saveCustomOnly(helper.getLevel().registryAccess());

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            var storedData = stored.get(DataComponents.BLOCK_ENTITY_DATA);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || stored.getItem() != spawnerBlock.asItem()
                    || storedData == null) {
                helper.fail("The Block Manipulator should store " + spawnerBlock.getDescriptionId()
                        + " with its block-entity data");
                return;
            }

            CompoundTag actualData = storedData.copyTag();
            for (String key : expectedData.getAllKeys()) {
                if (!expectedData.get(key).equals(actualData.get(key))) {
                    helper.fail("The stored " + spawnerBlock.getDescriptionId()
                            + " should preserve block-entity field " + key);
                    return;
                }
            }
            helper.succeed();
        });
    }
}