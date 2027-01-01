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
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTests for item and fluid filters on logistics and Block Manipulator routes. */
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

    /** Creates the logistics filter GameTest suite. */
    public LogisticsFilterGameTests() {
    }

    /** Checks item filters compare item identity without requiring matching components.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks fluid samples persist without consuming the sampling container or occupying an item-filter slot.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidContainerSamplesPersistWithoutFillingFilterSlot(GameTestHelper helper) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStack waterBuckets = new ItemStack(Items.WATER_BUCKET, 2);
        FluidStack sample = FilterModuleItem.sampleFluidFromContainer(waterBuckets);
        if (sample.isEmpty() || !sample.is(Fluids.WATER) || waterBuckets.getCount() != 2) {
            helper.fail("Sampling a filled fluid container should read its fluid without changing the container stack");
            return;
        }

        FilterModuleItem.setFluidFilterSample(filterStack, 4, sample, helper.getLevel().registryAccess());
        ItemStack restored = ItemStack.parseOptional(helper.getLevel().registryAccess(),
                (CompoundTag) filterStack.save(helper.getLevel().registryAccess()));
        FluidStack savedSample = FilterModuleItem.getFluidFilterSample(
                restored, 4, helper.getLevel().registryAccess());
        if (!FilterModuleItem.getFilterInventory(restored, helper.getLevel().registryAccess())
                    .getStackInSlot(4).isEmpty()
                || !FluidStack.isSameFluidSameComponents(sample, savedSample)
                || FilterModuleItem.getFluidFilterCount(restored, helper.getLevel().registryAccess()) != 1) {
            helper.fail("A sampled fluid should persist as a fluid entry, not as the item used to sample it");
            return;
        }
        helper.succeed();
    }

    /** Checks sampled fluids are allowed by whitelist mode and rejected by blacklist mode.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidFilterHonorsWhitelistAndBlacklist(GameTestHelper helper) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        FilterModuleItem.setFluidFilterSample(filterStack, 0, new FluidStack(Fluids.WATER, 1000),
                helper.getLevel().registryAccess());

        FluidStack water = new FluidStack(Fluids.WATER, 250);
        FluidStack lava = new FluidStack(Fluids.LAVA, 1000);
        if (!FilterModuleItem.testFluid(filterStack, water, helper.getLevel().registryAccess())
                || FilterModuleItem.testFluid(filterStack, lava, helper.getLevel().registryAccess())) {
            helper.fail("A fluid whitelist should accept sampled water and reject unsampled lava");
            return;
        }

        FilterModuleItem.setFilterMode(filterStack, FilterModuleItem.FilterMode.BLACKLIST);
        if (FilterModuleItem.testFluid(filterStack, water, helper.getLevel().registryAccess())
                || !FilterModuleItem.testFluid(filterStack, lava, helper.getLevel().registryAccess())) {
            helper.fail("A fluid blacklist should reject sampled water and allow unsampled lava");
            return;
        }
        helper.succeed();
    }

    /** Checks a fluid filter beside a connected Tank bank gates fills while allowing drains.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankBankFluidFilterAppliesAcrossConnectedTankModulesAndAllowsDrains(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstTankSlot = 13;
        int secondTankSlot = GridDirection.RIGHT.getAdjacentSlotIndex(firstTankSlot, machine.getGridRows());
        int filterSlot = GridDirection.UP.getAdjacentSlotIndex(secondTankSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(firstTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        FilterModuleItem.setFluidFilterSample(filterStack, 0, new FluidStack(Fluids.WATER, 1000),
                helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(filterSlot, filterStack);

        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(firstTankSlot);
        IFluidHandler bank = TankModuleItem.getTankBankHandler(
                helper.getLevel(), machine, firstTankSlot, tankStack);
        FluidStack water = new FluidStack(Fluids.WATER, 1000);
        FluidStack lava = new FluidStack(Fluids.LAVA, 1000);
        if (bank == null || bank.getTankCapacity(0) != TankModuleItem.CAPACITY * 2
                || bank.fill(lava, IFluidHandler.FluidAction.EXECUTE) != 0
                || bank.fill(water, IFluidHandler.FluidAction.EXECUTE) != water.getAmount()
                || bank.drain(water, IFluidHandler.FluidAction.EXECUTE).getAmount() != water.getAmount()) {
            helper.fail("A fluid filter beside any Tank in a connected bank should gate fills but not drains");
            return;
        }
        helper.succeed();
    }

    /** Checks Block Manipulator placement skips a filtered inventory stack and uses an allowed one.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks a filter adjacent to the Block Manipulator applies across its placement routes.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks an inventory-adjacent filter constrains only the route through that inventory.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks a Block Manipulator break filter compares the target block type before breaking it.
     *
     * @param helper GameTest fixture and assertion context
     */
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
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos neighborPos = targetPos.offset(dx, dy, dz);
                    if (!neighborPos.equals(machine.getBlockPos())) {
                        helper.getLevel().setBlock(neighborPos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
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
                    ItemStack filter = machine.getModuleHandler().getStackInSlot(BREAK_FILTER_SLOT);
                    helper.fail("Matching block result not stored; target="
                            + helper.getLevel().getBlockState(targetPos) + ", stored=" + stored
                            + ", directAllows=" + FilterModuleItem.test(filter, new ItemStack(Items.STONE),
                            helper.getLevel().registryAccess())
                            + ", routeBlocks=" + FilterModuleItem.isItemBlockedByFilters(machine,
                            new ItemStack(Items.STONE), MANIPULATOR_SLOT, IO_SLOT, DOWN_INVENTORY_SLOT));
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Places the standard machine fixture used by logistics filter scenarios.
     *
     * @param helper GameTest fixture and assertion context
     * @return placed machine, or {@code null} if its block entity was not created
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

    /** Installs a Block Manipulator, its destination inventory, and a configured I/O Module.
     *
     * @param machine machine being configured
     * @param direction direction controlled by the Block Manipulator
     * @param action manipulator action assigned to that direction
     * @param faceMode I/O face mode used for the transfer route
     */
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

    /** Creates a Filter Module whose first item entry is a whitelist sample.
     *
     * @param helper GameTest fixture and registry access
     * @param item item type to sample
     * @return configured Filter Module stack
     */
    private static ItemStack createWhitelistFilter(GameTestHelper helper, net.minecraft.world.item.Item item) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterInventory = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterInventory.setStackInSlot(0, new ItemStack(item));
        FilterModuleItem.saveFilterInventory(filterStack, filterInventory, helper.getLevel().registryAccess());
        return filterStack;
    }
}