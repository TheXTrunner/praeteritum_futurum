package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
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

/** GameTests for Ejection Module filters and returned-item routing. */
@PrefixGameTestTemplate(false)
public class EjectionInventoryRoutingGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the GameTest suite instance. */
    public EjectionInventoryRoutingGameTests() {
    }

    /** Verifies that a filter adjacent to the Ejection Module blocks disallowed DROP items.
     *
     * @param helper GameTest access and assertions
     */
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
        if (!FilterModuleItem.isItemBlockedByFilters(machine, new ItemStack(Items.DIRT),
                ejectionSlot, ioSlot, inventorySlot)) {
            helper.fail("Test setup should configure a filter that rejects Dirt for this Ejection route");
            return;
        }

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack remaining = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (remaining.getCount() != 64) {
                ItemStack filter = machine.getModuleHandler().getStackInSlot(
                        GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot));
                ItemStack ejection = machine.getModuleHandler().getStackInSlot(ejectionSlot);
                helper.fail("A filter beside the Ejection Module should block disallowed DROP items; remaining="
                        + remaining + ", filterBlocks=" + FilterModuleItem.isItemBlockedByFilters(
                        machine, new ItemStack(Items.DIRT), ejectionSlot, ioSlot, inventorySlot)
                        + ", filter=" + filter + ", filterMode=" + FilterModuleItem.getFilterMode(filter)
                        + ", filterItem=" + FilterModuleItem.getFilterInventory(filter,
                        helper.getLevel().registryAccess()).getStackInSlot(0) + ", ejection=" + ejection);
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies that a filter adjacent to an I/O Module blocks disallowed DISPENSE items.
     *
     * @param helper GameTest access and assertions
     */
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

    /** Checks that an inventory filter blocks only the ejection route linked to its inventory.
     *
     * @param helper GameTest access and assertions
     */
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

    /** Ensures a filter-rejected catch item is dropped rather than silently consumed.
     *
     * @param helper GameTest access and assertions
     */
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

    /** Ensures CATCH does not collect items that were already present before dispenser execution.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 40)
    public static void dispenserCatchDoesNotCollectPreExistingItemsInScanArea(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int sourceSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE);
        ModItems.EJECTION_MODULE.get().setInventoryMode(
                ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.CATCH);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, catchSlot);
        installInventoryModule(machine, sourceSlot);
        machine.getInventoryHandler().setStackInSlot(sourceSlot, new ItemStack(Items.SHEEP_SPAWN_EGG));

        BlockPos machinePos = machine.getBlockPos();
        ItemEntity existingItem = new ItemEntity(helper.getLevel(), machinePos.getX() + 2.0,
                machinePos.getY() + 0.2, machinePos.getZ() + 0.5, new ItemStack(Items.DIAMOND));
        helper.getLevel().addFreshEntity(existingItem);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (!machine.getInventoryHandler().getStackInSlot(sourceSlot).isEmpty()) {
                helper.fail("The spawn egg should have executed through the configured dispenser route");
                return;
            }
            if (!machine.getInventoryHandler().getStackInSlot(catchSlot).isEmpty() || !existingItem.isAlive()) {
                helper.fail("CATCH must not absorb a pre-existing item in its post-dispense scan area");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies returned items stay queued until the configured catch inventory has space.
     *
     * @param helper GameTest access and assertions
     */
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

    /** Waits for the queued milk bucket to reach the catch inventory without triggering another dispense.
     *
     * @param helper active GameTest helper
     * @param machine machine whose catch and source inventories are observed
     * @param sourceSlot animal-product input slot, expected to retain its next item
     * @param catchSlot destination slot for the buffered milk bucket
     * @param ticksWaited elapsed ticks used to bound the asynchronous assertion
     */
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

    /** Places an unconfigured machine for Ejection routing tests.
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

    /** Creates a Filter Module stack containing one whitelisted item.
     *
     * @param helper GameTest registry access used to serialize filter contents
     * @param allowedItem item placed in the whitelist slot
     * @return saved Filter Module stack
     */
    private static ItemStack createWhitelistFilter(GameTestHelper helper, Item allowedItem) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterInventory = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterInventory.setStackInSlot(0, new ItemStack(allowedItem));
        FilterModuleItem.saveFilterInventory(filterStack, filterInventory, helper.getLevel().registryAccess());
        return filterStack;
    }
}