package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.EjectionModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@PrefixGameTestTemplate(false)
public class EjectionInventoryRoutingGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionModuleFilterBlocksDisallowedDropItems(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot),
                createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIRT, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 64) {
                helper.fail("A filter beside the Ejection Module should block disallowed DROP items");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioFilterBlocksDisallowedEjectionItems(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(ioSlot),
                createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.ARROW, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 64) {
                helper.fail("A filter beside the selected IO Module should block disallowed DISPENSE items");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void inventoryFilterOnlyBlocksItsEjectionRoute(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int filteredInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        int allowedInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        module.setInventoryMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.DROP);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, filteredInventorySlot);
        installInventoryModule(machine, allowedInventorySlot);
        machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(filteredInventorySlot),
                createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(filteredInventorySlot, new ItemStack(Items.DIRT, 64));
        machine.getInventoryHandler().setStackInSlot(allowedInventorySlot, new ItemStack(Items.STONE, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack filtered = machine.getInventoryHandler().getStackInSlot(filteredInventorySlot);
            ItemStack allowed = machine.getInventoryHandler().getStackInSlot(allowedInventorySlot);
            if (filtered.getCount() != 64 || allowed.getCount() >= 64) {
                helper.fail("An inventory-adjacent filter should block only its own ejection source route");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catchInventoryFilterLeavesRejectedItemsInWorld(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int sourceSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        ModItems.EJECTION_MODULE.get().setInventoryMode(
                ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.CATCH);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, catchSlot);
        installInventoryModule(machine, sourceSlot);
        machine.getModuleHandler().setStackInSlot(
                GridDirection.LEFT.getAdjacentSlotIndex(catchSlot), createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(sourceSlot, new ItemStack(Items.DIRT, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack source = machine.getInventoryHandler().getStackInSlot(sourceSlot);
            ItemStack caught = machine.getInventoryHandler().getStackInSlot(catchSlot);
            BlockPos machinePos = machine.getBlockPos();
            boolean dirtDropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(machinePos).inflate(16.0))
                    .stream()
                    .anyMatch(itemEntity -> itemEntity.getItem().is(Items.DIRT));
            if (source.getCount() >= 64 || !caught.isEmpty() || !dirtDropped) {
                helper.fail("A catch-slot filter should reject the item without swallowing its world drop");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 200)
    public static void dispenserCatchBuffersReturnsUntilCatchInventoryCanAcceptThem(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int sourceSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        configureAnimalEjection(machine, Items.BUCKET);
        machine.getInventoryHandler().setStackInSlot(sourceSlot, new ItemStack(Items.BUCKET, 2));
        machine.getInventoryHandler().setStackInSlot(catchSlot, new ItemStack(Items.DIRT, 64));

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos cowPos = machine.getBlockPos().relative(outputDirection);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for catch-buffer test");
            return;
        }
        cow.moveTo(cowPos.getX() + 0.5, cowPos.getY(), cowPos.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (machine.getInventoryHandler().getStackInSlot(sourceSlot).getCount() != 1
                    || countDroppedItems(helper, machine.getBlockPos(), Items.MILK_BUCKET) != 0) {
                helper.fail("A full catch inventory should retain the returned milk bucket in the module queue");
                return;
            }

            helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                if (machine.getInventoryHandler().getStackInSlot(sourceSlot).getCount() != 1) {
                    helper.fail("The Ejector should pause while its catch queue is waiting for output space");
                    return;
                }

                machine.getInventoryHandler().setStackInSlot(catchSlot, ItemStack.EMPTY);
                waitForCatchBufferDrain(helper, machine, sourceSlot, catchSlot, 0);
            });
        });
    }

    private static void waitForCatchBufferDrain(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                                int sourceSlot, int catchSlot, int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            ItemStack caught = machine.getInventoryHandler().getStackInSlot(catchSlot);
            ItemStack remainingSource = machine.getInventoryHandler().getStackInSlot(sourceSlot);
            if (remainingSource.getCount() != 1) {
                helper.fail("Ejector dispensed again before the catch backlog drained; caught=" + caught
                        + ", source=" + remainingSource);
                return;
            }
            if (caught.is(Items.MILK_BUCKET)) {
                helper.succeed();
                return;
            }
            if (ticksWaited >= Config.getIoTransferTickRate() + 1) {
                helper.fail("The queued milk bucket did not drain into the catch inventory; caught=" + caught);
                return;
            }
            waitForCatchBufferDrain(helper, machine, sourceSlot, catchSlot, ticksWaited + 1);
        });
    }

    private static MachineFrameworkBlockEntity createEjectionMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

    private static ItemStack createEjectionStack(GridDirection inventoryDirection,
                                                  EjectionModuleItem.InventoryMode mode) {
        ItemStack stack = new ItemStack(ModItems.EJECTION_MODULE.get());
        ModItems.EJECTION_MODULE.get().setInventoryMode(stack, inventoryDirection, mode);
        return stack;
    }

    private static void installIoModule(MachineFrameworkBlockEntity machine, int slot) {
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(slot, ioStack);

        for (int ejectionSlot = 0; ejectionSlot < MachineFrameworkBlockEntity.GRID_SIZE; ejectionSlot++) {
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

    private static void installInventoryModule(MachineFrameworkBlockEntity machine, int slot) {
        machine.getModuleHandler().setStackInSlot(slot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
    }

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

    private static int countDroppedItems(GameTestHelper helper, BlockPos center, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(6.0))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(item))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
    }

    private static ItemStack createWhitelistFilter(GameTestHelper helper, Item allowedItem) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterInventory = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterInventory.setStackInSlot(0, new ItemStack(allowedItem));
        FilterModuleItem.saveFilterInventory(filterStack, filterInventory, helper.getLevel().registryAccess());
        return filterStack;
    }
}