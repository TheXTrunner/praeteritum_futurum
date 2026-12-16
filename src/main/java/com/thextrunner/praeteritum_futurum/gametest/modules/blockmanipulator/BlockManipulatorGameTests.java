package com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorBreakingEngine;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorPlacementEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.MachineFrameworkItemTooltip;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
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

        if (!supportsPulse || !hasActionNeutralLabel || !module.supportsRedstoneControlSourceSelection()) {
            helper.fail("Block Manipulator pulse control should be available and action-neutral");
            return;
        }
        helper.succeed();
    }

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
    public static void blockManipulatorSavesMachineDataInBlockEntityComponent(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        configureModule(machine, ModItems.BLOCK_MANIPULATOR_MODULE.get(), inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.SOUTH), 3);
        if (!(helper.getLevel().getBlockEntity(targetPos) instanceof MachineFrameworkBlockEntity targetMachine)) {
            helper.fail("The target Machine Framework should create its block entity", targetPos);
            return;
        }
        targetMachine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.IO_MODULE.get()));
        targetMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 8));
        CompoundTag expectedData = targetMachine.saveCustomOnly(helper.getLevel().registryAccess());
        ItemStack expectedMachineItem = new ItemStack(ModBlocks.MACHINE_FRAMEWORK.get());
        targetMachine.saveToItem(expectedMachineItem, helper.getLevel().registryAccess());
        CompoundTag expectedItemData = expectedMachineItem.get(DataComponents.BLOCK_ENTITY_DATA).copyTag();

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            var storedData = stored.get(DataComponents.BLOCK_ENTITY_DATA);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || !stored.is(ModBlocks.MACHINE_FRAMEWORK.get().asItem())
                    || storedData == null
                    || !MachineFrameworkItemTooltip.hasSavedContents(stored)) {
                helper.fail("The Block Manipulator should save the target machine with the shared data component",
                        targetPos);
                return;
            }

            CompoundTag actualData = storedData.copyTag();
            if (!actualData.equals(expectedItemData)) {
                helper.fail("The Block Manipulator should save exactly the same block-entity data as saveToItem",
                        targetPos);
                return;
            }
            var customData = stored.get(DataComponents.CUSTOM_DATA);
            if (customData != null && customData.copyTag().contains("BlockState")) {
                helper.fail("The Block Manipulator should not store the original block state separately", targetPos);
                return;
            }
            for (String key : expectedData.getAllKeys()) {
                if (!expectedData.get(key).equals(actualData.get(key))) {
                    helper.fail("The stored Machine Framework item should preserve its " + key + " data", targetPos);
                    return;
                }
            }

            BlockPos placedMachinePos = machine.getBlockPos().relative(Direction.EAST);
            helper.getLevel().setBlock(placedMachinePos, Blocks.AIR.defaultBlockState(), 3);
            BlockManipulatorPlacementEngine.placeBlockFromSlot(helper.getLevel(), machine.getBlockPos(), machine,
                    machine.getInventoryHandler(), inventorySlot, Direction.EAST);
            if (!(helper.getLevel().getBlockEntity(placedMachinePos) instanceof MachineFrameworkBlockEntity placedMachine)
                    || helper.getLevel().getBlockState(placedMachinePos).getValue(MachineFrameworkBlock.FACING)
                    != Direction.EAST) {
                helper.fail("A placed Machine Framework should face the Block Manipulator's output direction",
                        placedMachinePos);
                return;
            }
            ItemStack restoredModule = placedMachine.getModuleHandler().getStackInSlot(0);
            ItemStack restoredInventory = placedMachine.getInventoryHandler().getStackInSlot(0);
            if (!restoredModule.is(ModItems.IO_MODULE.get())
                    || !restoredInventory.is(Items.COBBLESTONE)
                    || restoredInventory.getCount() != 8) {
                helper.fail("Reorienting a placed Machine Framework should preserve its saved contents",
                        placedMachinePos);
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorCannotPickUpPrivateMachineFrameworks(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        configureModule(machine, ModItems.BLOCK_MANIPULATOR_MODULE.get(), inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(targetPos) instanceof MachineFrameworkBlockEntity targetMachine)) {
            helper.fail("Target Machine Framework should create its block entity", targetPos);
            return;
        }
        targetMachine.setOwnerUUID("private-owner");
        targetMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 8));
        targetMachine.togglePublic();

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack breakInventory = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            ItemStack targetInventory = targetMachine.getInventoryHandler().getStackInSlot(0);
            if (!helper.getLevel().getBlockState(targetPos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                    || helper.getLevel().getBlockEntity(targetPos) != targetMachine
                    || !breakInventory.isEmpty()
                    || !targetInventory.is(Items.COBBLESTONE)
                    || targetInventory.getCount() != 8) {
                helper.fail("The Block Manipulator must leave private machines and their contents untouched",
                        targetPos);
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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void blockManipulatorRestoresSpawnerDataAfterBreakingAndPlacing(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.SPAWNER.defaultBlockState(), 3);

        if (!(helper.getLevel().getBlockEntity(targetPos) instanceof SpawnerBlockEntity spawner)) {
            helper.fail("Spawner block should create a SpawnerBlockEntity", targetPos);
            return;
        }
        spawner.getSpawner().setEntityId(EntityType.ZOMBIE, helper.getLevel(), helper.getLevel().getRandom(), targetPos);
        CompoundTag expectedSpawnData = spawner.saveCustomOnly(helper.getLevel().registryAccess())
                .getCompound("SpawnData");

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack storedSpawner = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || !storedSpawner.is(Items.SPAWNER)
                    || storedSpawner.get(DataComponents.BLOCK_ENTITY_DATA) == null) {
                helper.fail("The Block Manipulator should break the spawner and store its block-entity data",
                        targetPos);
                return;
            }

            ItemStack ioStack = machine.getModuleHandler().getStackInSlot(
                    GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT));
            IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
            BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.DOWN,
                    BlockManipulatorModuleItem.ManipulatorMode.PLACE, module.getModuleConfigKey());
            machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, moduleStack);

            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                if (!helper.getLevel().getBlockState(targetPos).is(Blocks.SPAWNER)
                        || !(helper.getLevel().getBlockEntity(targetPos) instanceof SpawnerBlockEntity placedSpawner)) {
                    helper.fail("The Block Manipulator should place the stored spawner", targetPos);
                    return;
                }

                CompoundTag actualSpawnData = placedSpawner.saveCustomOnly(helper.getLevel().registryAccess())
                        .getCompound("SpawnData");
                if (!expectedSpawnData.equals(actualSpawnData)) {
                    helper.fail("The Block Manipulator should restore spawner data; expected "
                            + expectedSpawnData + " but found " + actualSpawnData, targetPos);
                    return;
                }
                helper.succeed();
            });
        });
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
    public static void blockManipulatorUsesConfiguredPlacementInventoryPool(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int secondInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int thirdInventorySlot = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, firstInventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(secondInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(thirdInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.WEST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, module.getModuleConfigKey());
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, module.getModuleConfigKey());
        machine.getInventoryHandler().setStackInSlot(secondInventorySlot, new ItemStack(Items.COBBLESTONE));
        machine.getInventoryHandler().setStackInSlot(thirdInventorySlot, new ItemStack(Items.COBBLESTONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.COBBLESTONE)
                    || !machine.getInventoryHandler().getStackInSlot(secondInventorySlot).isEmpty()
                    || machine.getInventoryHandler().getStackInSlot(thirdInventorySlot).getCount() != 1) {
                helper.fail("The Block Manipulator should use a later configured inventory without processing multiple blocks per pass");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorStoresBreakLootAcrossConfiguredInventories(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int secondInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int thirdInventorySlot = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, firstInventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(secondInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(thirdInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.WEST,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, module.getModuleConfigKey());
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, module.getModuleConfigKey());
        machine.getInventoryHandler().setStackInSlot(firstInventorySlot, new ItemStack(Items.DIRT, 64));
        machine.getInventoryHandler().setStackInSlot(secondInventorySlot, new ItemStack(Items.STONE, 64));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(thirdInventorySlot);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || stored.getItem() != Items.STONE || stored.getCount() != 1) {
                helper.fail("Break loot should spill into the next configured inventory with available capacity");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorUsesSelectedIoModule(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int selectedIoSlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        ItemStack selectedIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(selectedIoStack, RelativeSide.RIGHT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(selectedIoSlot, selectedIoStack);
        module.toggleDirectionMode(moduleStack, GridDirection.LEFT, machine, MANIPULATOR_SLOT, false);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.COBBLESTONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos unselectedTarget = machine.getBlockPos().relative(machineFacing);
        BlockPos selectedTarget = machine.getBlockPos().relative(RelativeSide.RIGHT.toWorldDirection(machineFacing));
        helper.getLevel().setBlock(unselectedTarget, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(selectedTarget, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(selectedTarget).is(Blocks.COBBLESTONE)
                    || !helper.getLevel().getBlockState(unselectedTarget).isAir()) {
                helper.fail("The Block Manipulator should use the configured adjacent IO module instead of the first one found");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorDoesNotConsumePlacementStackWhenTargetIsBlocked(GameTestHelper helper) {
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
        helper.getLevel().setBlock(targetPos, Blocks.OBSIDIAN.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.OBSIDIAN)
                    || remaining.getItem() != Items.COBBLESTONE || remaining.getCount() != 1) {
                helper.fail("A rejected placement must leave both the occupied target and source item unchanged");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorSkipsNonBlockItemsInPlacementPool(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int secondInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int thirdInventorySlot = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, firstInventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(secondInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(thirdInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.WEST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, module.getModuleConfigKey());
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, module.getModuleConfigKey());
        machine.getInventoryHandler().setStackInSlot(firstInventorySlot, new ItemStack(Items.STICK));
        machine.getInventoryHandler().setStackInSlot(secondInventorySlot, new ItemStack(Items.COBBLESTONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack ignoredStack = machine.getInventoryHandler().getStackInSlot(firstInventorySlot);
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.COBBLESTONE)
                    || ignoredStack.getItem() != Items.STICK || ignoredStack.getCount() != 1
                    || !machine.getInventoryHandler().getStackInSlot(secondInventorySlot).isEmpty()) {
                helper.fail("The placement pool should skip non-block items and use the next configured block stack");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorDropsBreakLootWhenStoragePoolIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int secondInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int thirdInventorySlot = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, firstInventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(secondInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(thirdInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.WEST,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, module.getModuleConfigKey());
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, module.getModuleConfigKey());
        machine.getInventoryHandler().setStackInSlot(firstInventorySlot, new ItemStack(Items.DIRT, 64));
        machine.getInventoryHandler().setStackInSlot(secondInventorySlot, new ItemStack(Items.DIRT, 64));
        machine.getInventoryHandler().setStackInSlot(thirdInventorySlot, new ItemStack(Items.DIRT, 64));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            int droppedStoneCount = helper.getLevel()
                    .getEntitiesOfClass(ItemEntity.class, new AABB(targetPos).inflate(4))
                    .stream()
                    .filter(itemEntity -> itemEntity.getItem().is(Items.STONE))
                    .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                    .sum();
            boolean poolUnchanged = machine.getInventoryHandler().getStackInSlot(firstInventorySlot).getCount() == 64
                    && machine.getInventoryHandler().getStackInSlot(secondInventorySlot).getCount() == 64
                    && machine.getInventoryHandler().getStackInSlot(thirdInventorySlot).getCount() == 64;
            if (!helper.getLevel().getBlockState(targetPos).isAir() || droppedStoneCount != 1 || !poolUnchanged) {
                helper.fail("When every configured break slot is full, loot should drop once instead of being lost");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPreservesShulkerContents(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.WHITE_SHULKER_BOX.defaultBlockState(), 3);

        var shulkerInventory = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, targetPos, null);
        if (shulkerInventory == null || !shulkerInventory.insertItem(0, new ItemStack(Items.DIAMOND, 3), false).isEmpty()) {
            helper.fail("The test shulker box should accept its contents before breaking");
            return;
        }

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            var container = stored.get(DataComponents.CONTAINER);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || stored.getItem() != Items.WHITE_SHULKER_BOX || container == null
                    || !container.getStackInSlot(0).is(Items.DIAMOND)
                    || container.getStackInSlot(0).getCount() != 3) {
                helper.fail("Breaking a filled shulker box should preserve its inventory in the stored block item");
                return;
            }

            BlockManipulatorPlacementEngine.placeBlockFromSlot(helper.getLevel(), machine.getBlockPos(), machine,
                    machine.getInventoryHandler(), inventorySlot, machineFacing);
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            var restoredInventory = helper.getLevel().getCapability(
                    Capabilities.ItemHandler.BLOCK, targetPos, null);
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.WHITE_SHULKER_BOX)
                    || !remaining.isEmpty()
                    || restoredInventory == null
                    || !restoredInventory.getStackInSlot(0).is(Items.DIAMOND)
                    || restoredInventory.getStackInSlot(0).getCount() != 3) {
                helper.fail("Placing the saved shulker box should restore its contents exactly once; state="
                                + helper.getBlockState(targetPos) + ", blockEntity="
                                + helper.getLevel().getBlockEntity(targetPos) + ", remaining=" + remaining
                                + ", restoredSlot=" + (restoredInventory == null
                                ? "no item handler" : restoredInventory.getStackInSlot(0)),
                        targetPos);
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorLeavesRedstoneLeversUnbroken(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.LEVER)
                    || !machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()) {
                helper.fail("The Block Manipulator should leave redstone levers to the Redstone Module");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorDoesNotFallbackFromMissingSelectedIo(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        int selectedIoSlot = GridDirection.LEFT.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        ItemStack selectedIo = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(selectedIo, RelativeSide.RIGHT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(selectedIoSlot, selectedIo);
        module.toggleDirectionMode(moduleStack, GridDirection.LEFT, machine, MANIPULATOR_SLOT, false);
        machine.getModuleHandler().setStackInSlot(selectedIoSlot, ItemStack.EMPTY);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.COBBLESTONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos unselectedTarget = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(unselectedTarget, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!helper.getLevel().getBlockState(unselectedTarget).isAir()
                    || remaining.getItem() != Items.COBBLESTONE || remaining.getCount() != 1) {
                helper.fail("Removing the selected IO module must not silently switch processing to another IO");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesAndBreaksDoorAsPair(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.OAK_DOOR));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.OAK_DOOR)
                    || helper.getLevel().getBlockState(targetPos).getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER
                    || !helper.getLevel().getBlockState(targetPos.above()).is(Blocks.OAK_DOOR)
                    || helper.getLevel().getBlockState(targetPos.above()).getValue(DoorBlock.HALF) != DoubleBlockHalf.UPPER
                    || !machine.getInventoryHandler().getStackInSlot(inventorySlot).isEmpty()) {
                helper.fail("Door placement should create both correctly paired halves and consume one door item");
                return;
            }

            ItemStack ioStack = machine.getModuleHandler().getStackInSlot(
                    GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT));
            IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
            BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.DOWN,
                    BlockManipulatorModuleItem.ManipulatorMode.BREAK, module.getModuleConfigKey());
            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                ItemStack collectedDoor = machine.getInventoryHandler().getStackInSlot(inventorySlot);
                if (!helper.getLevel().getBlockState(targetPos).isAir()
                        || !helper.getLevel().getBlockState(targetPos.above()).isAir()
                        || collectedDoor.getItem() != Items.OAK_DOOR || collectedDoor.getCount() != 1) {
                    helper.fail("Breaking either door half should remove the pair and store exactly one door item");
                    return;
                }
                helper.succeed();
            });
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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 360)
    public static void blockedPlacementPulseIsConsumedAndRequiresAnotherRisingEdge(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, IoModuleItem.FaceMode.OUTPUT);
        module.setRedstoneControlMode(moduleStack, BaseModuleItem.RedstoneControlMode.PULSE);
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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 400)
    public static void pendingPulseQueueCapsAt64AndSurvivesItemSerialization(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem module = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack moduleStack = configureModule(machine, module, inventorySlot,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, IoModuleItem.FaceMode.INPUT);
        module.setRedstoneControlMode(moduleStack, BaseModuleItem.RedstoneControlMode.PULSE);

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
                || module.getRedstoneControlMode(restoredStack) != BaseModuleItem.RedstoneControlMode.PULSE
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

    private static int getPendingManipulatorPulses(ItemStack stack) {
        var customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null
                ? 0
                : customData.copyTag().getCompound("ManipulatorRedstonePulse").getInt("PendingPulses");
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
        machine.getInventoryHandler().setStackInSlot(inventorySlot, ItemStack.EMPTY);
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
        } else if (originalBlockEntity instanceof TrialSpawnerBlockEntity trialSpawner) {
            trialSpawner.setEntityId(EntityType.ZOMBIE, helper.getLevel().getRandom());
        }
        CompoundTag expectedData = originalBlockEntity.saveCustomOnly(helper.getLevel().registryAccess());
        ItemStack expectedSpawnerItem = new ItemStack(spawnerBlock.asItem());
        originalBlockEntity.saveToItem(expectedSpawnerItem, helper.getLevel().registryAccess());
        var expectedItemData = expectedSpawnerItem.get(DataComponents.BLOCK_ENTITY_DATA);
        if (expectedItemData == null) {
            helper.fail("The configured " + spawnerBlock.getDescriptionId()
                    + " should produce block-entity item data before the Block Manipulator processes it; data="
                    + expectedData);
            return;
        }

        BlockManipulatorBreakingEngine.breakBlockInSlot(helper.getLevel(), machine.getBlockPos(), machine,
                machine.getInventoryHandler(), inventorySlot, machineFacing);
        ItemStack stored = machine.getInventoryHandler().getStackInSlot(inventorySlot);
        var storedData = stored.get(DataComponents.BLOCK_ENTITY_DATA);
        if (!helper.getLevel().getBlockState(targetPos).isAir()
                || stored.getItem() != spawnerBlock.asItem()
                || storedData == null) {
            helper.fail("The Block Manipulator should store " + spawnerBlock.getDescriptionId()
                    + " with its block-entity data (remaining="
                    + helper.getLevel().getBlockState(targetPos) + ", item=" + stored
                    + ", expectedData=" + expectedItemData.copyTag() + ", data=" + storedData + ")");
            return;
        }

        CompoundTag actualData = storedData.copyTag();
        if (!expectedItemData.copyTag().equals(actualData)) {
            helper.fail("The stored " + spawnerBlock.getDescriptionId()
                    + " should match the result of vanilla saveToItem; expected="
                    + expectedItemData.copyTag() + ", actual=" + actualData);
            return;
        }
        helper.succeed();
    }
}