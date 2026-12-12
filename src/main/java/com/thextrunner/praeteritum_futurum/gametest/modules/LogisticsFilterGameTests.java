package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@PrefixGameTestTemplate(false)
public class LogisticsFilterGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int MANIPULATOR_SLOT = 13;
    private static final int IO_SLOT = GridDirection.UP.getAdjacentSlotIndex(MANIPULATOR_SLOT);
    private static final int FILTER_SLOT = 3;
    private static final int MANIPULATOR_FILTER_SLOT = 12;
    private static final int INVENTORY_FILTER_SLOT = 15;
    private static final int BREAK_FILTER_SLOT = MANIPULATOR_FILTER_SLOT;
    private static final int DOWN_INVENTORY_SLOT = GridDirection.DOWN.getAdjacentSlotIndex(MANIPULATOR_SLOT);
    private static final int RIGHT_INVENTORY_SLOT = GridDirection.RIGHT.getAdjacentSlotIndex(MANIPULATOR_SLOT);

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void basicFilterMatchesItemTypeAndIgnoresComponents(GameTestHelper helper) {
        ItemStack filterStack = createWhitelistFilter(helper, Items.STONE);
        ItemStack namedStone = new ItemStack(Items.STONE);
        namedStone.set(DataComponents.CUSTOM_NAME, Component.literal("Named stone"));

        if (!FilterModuleItem.test(filterStack, namedStone, helper.getLevel().registryAccess())) {
            helper.fail("The basic filter should match item identity without requiring matching components");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacementSkipsFilteredInventoryStack(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        configureManipulator(machine, Direction.DOWN, BlockManipulatorModuleItem.ManipulatorMode.PLACE,
                IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(RIGHT_INVENTORY_SLOT,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem.setManipulatorMode(moduleStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE,
                ModItems.BLOCK_MANIPULATOR_MODULE.get().getModuleConfigKey());
        machine.getInventoryHandler().setStackInSlot(DOWN_INVENTORY_SLOT, new ItemStack(Items.DIRT));
        machine.getInventoryHandler().setStackInSlot(RIGHT_INVENTORY_SLOT, new ItemStack(Items.STONE));
        machine.getModuleHandler().setStackInSlot(FILTER_SLOT, createWhitelistFilter(helper, Items.STONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack rejectedStack = machine.getInventoryHandler().getStackInSlot(DOWN_INVENTORY_SLOT);
            ItemStack acceptedStack = machine.getInventoryHandler().getStackInSlot(RIGHT_INVENTORY_SLOT);
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.STONE)
                    || rejectedStack.getItem() != Items.DIRT
                    || acceptedStack.getItem() != Items.AIR) {
                helper.fail("The Block Manipulator should skip filtered dirt and place the allowed stone stack");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorFilterAppliesToAllPlacementRoutes(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        configureManipulator(machine, Direction.DOWN, BlockManipulatorModuleItem.ManipulatorMode.PLACE,
                IoModuleItem.FaceMode.OUTPUT);
        machine.getInventoryHandler().setStackInSlot(DOWN_INVENTORY_SLOT, new ItemStack(Items.DIRT));
        machine.getModuleHandler().setStackInSlot(MANIPULATOR_FILTER_SLOT,
                createWhitelistFilter(helper, Items.STONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || machine.getInventoryHandler().getStackInSlot(DOWN_INVENTORY_SLOT).getItem() != Items.DIRT) {
                helper.fail("A filter beside the Block Manipulator should reject disallowed placement items");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void inventoryFilterAppliesOnlyToItsPlacementRoute(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        configureManipulator(machine, Direction.DOWN, BlockManipulatorModuleItem.ManipulatorMode.DISABLED,
                IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(RIGHT_INVENTORY_SLOT,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ItemStack manipulatorStack = machine.getModuleHandler().getStackInSlot(MANIPULATOR_SLOT);
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE,
                ModItems.BLOCK_MANIPULATOR_MODULE.get().getModuleConfigKey());
        machine.getInventoryHandler().setStackInSlot(RIGHT_INVENTORY_SLOT, new ItemStack(Items.DIRT));
        machine.getModuleHandler().setStackInSlot(INVENTORY_FILTER_SLOT,
                createWhitelistFilter(helper, Items.STONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            ItemStack filteredInventoryStack = machine.getInventoryHandler().getStackInSlot(RIGHT_INVENTORY_SLOT);
            if (!helper.getLevel().getBlockState(targetPos).isAir()
                    || filteredInventoryStack.getItem() != Items.DIRT) {
                helper.fail("An inventory-adjacent filter should reject items from that inventory route");
                return;
            }

            filteredInventoryStack = new ItemStack(Items.STONE);
            machine.getInventoryHandler().setStackInSlot(RIGHT_INVENTORY_SLOT, filteredInventoryStack);
            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                ItemStack remaining = machine.getInventoryHandler().getStackInSlot(RIGHT_INVENTORY_SLOT);
                if (!helper.getLevel().getBlockState(targetPos).is(Blocks.STONE) || !remaining.isEmpty()) {
                    helper.fail("The inventory-adjacent filter should allow a matching item on its route");
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorBreakFiltersByTargetBlockType(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        configureManipulator(machine, Direction.DOWN, BlockManipulatorModuleItem.ManipulatorMode.BREAK,
                IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(BREAK_FILTER_SLOT, createWhitelistFilter(helper, Items.STONE));

        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos targetPos = machine.getBlockPos().relative(machineFacing);
        helper.getLevel().setBlock(targetPos, Blocks.DIRT.defaultBlockState(), 3);

        helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
            if (!helper.getLevel().getBlockState(targetPos).is(Blocks.DIRT)
                    || !machine.getInventoryHandler().getStackInSlot(DOWN_INVENTORY_SLOT).isEmpty()) {
                helper.fail("A whitelist filter for stone must prevent breaking dirt");
                return;
            }

            helper.getLevel().setBlock(targetPos, Blocks.STONE.defaultBlockState(), 3);
            helper.runAfterDelay(Config.getBlockModuleTickRate() + 2, () -> {
                ItemStack stored = machine.getInventoryHandler().getStackInSlot(DOWN_INVENTORY_SLOT);
                if (!helper.getLevel().getBlockState(targetPos).isAir()
                        || stored.getItem() != Items.STONE || stored.getCount() != 1) {
                    helper.fail("The same whitelist filter should allow breaking its matching block type");
                    return;
                }
                helper.succeed();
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

    private static void configureManipulator(MachineFrameworkBlockEntity machine, Direction direction,
                                             BlockManipulatorModuleItem.ManipulatorMode action,
                                             IoModuleItem.FaceMode faceMode) {
        BlockManipulatorModuleItem manipulator = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack manipulatorStack = new ItemStack(manipulator);
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, direction, action,
                manipulator.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(MANIPULATOR_SLOT, manipulatorStack);
        machine.getModuleHandler().setStackInSlot(DOWN_INVENTORY_SLOT,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, faceMode);
        machine.getModuleHandler().setStackInSlot(IO_SLOT, ioStack);
    }

    private static ItemStack createWhitelistFilter(GameTestHelper helper, net.minecraft.world.item.Item item) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterInventory = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterInventory.setStackInSlot(0, new ItemStack(item));
        FilterModuleItem.saveFilterInventory(filterStack, filterInventory, helper.getLevel().registryAccess());
        return filterStack;
    }
}