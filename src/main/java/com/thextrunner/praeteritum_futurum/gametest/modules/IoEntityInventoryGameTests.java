package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTests for I/O item transfers with adjacent inventories and inventory-bearing entities. */
@PrefixGameTestTemplate(false)
public class IoEntityInventoryGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int INVENTORY_SLOT = 13;
    private static final int IO_SLOT = GridDirection.UP.getAdjacentSlotIndex(INVENTORY_SLOT);

    /** Creates the I/O entity inventory GameTest suite. */
    public IoEntityInventoryGameTests() {
    }

    /** Verifies an I/O Module pulls one item per transfer from a chest minecart.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioPullsFromChestMinecart(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = machine.getBlockPos().relative(Direction.EAST);
        Entity minecart = createMinecart(helper, EntityType.CHEST_MINECART, targetPos);
        if (minecart == null) return;
        IItemHandler minecartInventory = minecart.getCapability(
                Capabilities.ItemHandler.ENTITY_AUTOMATION, Direction.WEST);
        if (minecartInventory == null) {
            helper.fail("A chest minecart should expose its automation item handler");
            return;
        }
        minecartInventory.insertItem(0, new ItemStack(Items.DIAMOND, 3), false);

        machine.pullItemsFromSide(IO_SLOT, Direction.EAST);

        ItemStack stored = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT);
        if (stored.getItem() != Items.DIAMOND || stored.getCount() != 1
                || minecartInventory.getStackInSlot(0).getCount() != 2) {
            helper.fail("IO should pull one item from an adjacent chest minecart per transfer");
            return;
        }
        helper.succeed();
    }

    /** Verifies input transfers apply the adjacent Filter Module's item policy.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioTransferUsesGenericAdjacentFilterPolicy(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int filterSlot = GridDirection.LEFT.getAdjacentSlotIndex(INVENTORY_SLOT);
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterEntries = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterEntries.setStackInSlot(0, new ItemStack(Items.STONE));
        FilterModuleItem.saveFilterInventory(filterStack, filterEntries, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(filterSlot, filterStack);

        BlockPos sourcePos = machine.getBlockPos().relative(Direction.EAST);
        helper.getLevel().setBlock(sourcePos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        IItemHandler source = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, sourcePos, Direction.WEST);
        if (source == null) {
            helper.fail("The input chest should expose its block item handler");
            return;
        }

        source.insertItem(0, new ItemStack(Items.DIAMOND), false);
        machine.pullItemsFromSide(IO_SLOT, Direction.EAST);
        if (!source.getStackInSlot(0).is(Items.DIAMOND)
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("The module-policy resolver should block items rejected by an adjacent Filter module");
            return;
        }

        source.extractItem(0, 1, false);
        source.insertItem(0, new ItemStack(Items.STONE), false);
        machine.pullItemsFromSide(IO_SLOT, Direction.EAST);
        ItemStack accepted = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT);
        if (!accepted.is(Items.STONE) || accepted.getCount() != 1 || !source.getStackInSlot(0).isEmpty()) {
            helper.fail("The module-policy resolver should allow items accepted by the adjacent Filter module");
            return;
        }
        helper.succeed();
    }

    /** Verifies external item access follows the I/O face's insertion and extraction permissions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioItemCapabilityRespectsFaceMode(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(IO_SLOT);
        BlockPos machinePos = machine.getBlockPos();
        Direction externalSide = Direction.EAST;
        RelativeSide relativeSide = RelativeSide.LEFT;

        IoModuleItem.setFaceMode(ioStack, relativeSide, IoModuleItem.FaceMode.INPUT);
        machine.getInventoryHandler().setStackInSlot(INVENTORY_SLOT, new ItemStack(Items.DIAMOND));
        IItemHandler inputHandler = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, machinePos, externalSide);
        if (inputHandler == null || !inputHandler.extractItem(0, 1, false).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).is(Items.DIAMOND)) {
            helper.fail("An INPUT face must not expose its linked inventory for extraction");
            return;
        }
        machine.getInventoryHandler().setStackInSlot(INVENTORY_SLOT, ItemStack.EMPTY);
        ItemStack inputRemainder = inputHandler.insertItem(0, new ItemStack(Items.EMERALD), false);
        if (!inputRemainder.isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).is(Items.EMERALD)) {
            helper.fail("An INPUT face should allow insertion into its linked inventory");
            return;
        }
        ((IItemHandlerModifiable) inputHandler).setStackInSlot(0, ItemStack.EMPTY);
        if (!machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).is(Items.EMERALD)) {
            helper.fail("An INPUT face must not allow direct mutable-handler writes to extract items");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, relativeSide, IoModuleItem.FaceMode.OUTPUT);
        machine.getInventoryHandler().setStackInSlot(INVENTORY_SLOT, new ItemStack(Items.DIAMOND));
        IItemHandler outputHandler = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, machinePos, externalSide);
        ItemStack rejectedOutput = outputHandler == null
                ? ItemStack.EMPTY
                : outputHandler.insertItem(0, new ItemStack(Items.EMERALD), false);
        if (outputHandler == null || !rejectedOutput.is(Items.EMERALD)
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).is(Items.DIAMOND)) {
            helper.fail("An OUTPUT face must not expose its linked inventory for insertion");
            return;
        }
        if (!outputHandler.extractItem(0, 1, false).is(Items.DIAMOND)
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("An OUTPUT face should allow extraction from its linked inventory");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, relativeSide, IoModuleItem.FaceMode.OPEN);
        machine.getInventoryHandler().setStackInSlot(INVENTORY_SLOT, new ItemStack(Items.DIAMOND));
        IItemHandler openHandler = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, machinePos, externalSide);
        if (openHandler == null || !openHandler.extractItem(0, 1, false).is(Items.DIAMOND)) {
            helper.fail("An OPEN face should allow extraction from its linked inventory");
            return;
        }
        ItemStack openRemainder = openHandler.insertItem(0, new ItemStack(Items.EMERALD), false);
        if (!openRemainder.isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).is(Items.EMERALD)) {
            helper.fail("An OPEN face should allow insertion into its linked inventory");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, relativeSide, IoModuleItem.FaceMode.DISABLED);
        if (!openHandler.extractItem(0, 1, false).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).is(Items.EMERALD)) {
            helper.fail("A cached handler must stop extracting after its face is disabled");
            return;
        }
        IoModuleItem.setFaceMode(ioStack, relativeSide, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(INVENTORY_SLOT, ItemStack.EMPTY);
        ItemStack staleRemainder = openHandler.insertItem(0, new ItemStack(Items.DIAMOND), false);
        if (!staleRemainder.is(Items.DIAMOND)) {
            helper.fail("A cached handler must stop inserting after its linked Inventory Module is removed");
            return;
        }

        helper.succeed();
    }

    /** Verifies two I/O Modules share a source fairly when pulling from it over multiple ticks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void sharedInputSourceIsPulledFairlyAcrossIoModules(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int secondIoSlot = 10;
        int secondInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(secondIoSlot);
        ItemStack firstIo = machine.getModuleHandler().getStackInSlot(IO_SLOT);
        ItemStack secondIo = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(firstIo, RelativeSide.LEFT, IoModuleItem.FaceMode.INPUT);
        IoModuleItem.setFaceMode(secondIo, RelativeSide.LEFT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(secondIoSlot, secondIo);
        machine.getModuleHandler().setStackInSlot(secondInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));

        BlockPos sourcePos = machine.getBlockPos().relative(Direction.EAST);
        helper.getLevel().setBlock(sourcePos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        IItemHandler source = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, sourcePos, Direction.WEST);
        if (source == null) {
            helper.fail("The shared input chest should expose its block item handler");
            return;
        }
        source.insertItem(0, new ItemStack(Items.IRON_INGOT), false);

        waitForFairIoPulls(helper, machine, source, secondInventorySlot, 0);
    }

    /** Verifies scarce input items round-robin across adjacent inventory destinations.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void inputPullRoundRobinsAcrossAdjacentInventories(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int secondInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(IO_SLOT);
        machine.getModuleHandler().setStackInSlot(secondInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));

        BlockPos sourcePos = machine.getBlockPos().relative(Direction.EAST);
        helper.getLevel().setBlock(sourcePos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        IItemHandler source = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, sourcePos, Direction.WEST);
        if (source == null) {
            helper.fail("The input chest should expose its block item handler");
            return;
        }

        for (int pull = 0; pull < 4; pull++) {
            ItemStack remainder = source.insertItem(0, new ItemStack(Items.IRON_INGOT), false);
            if (!remainder.isEmpty()) {
                helper.fail("The input chest should accept one item before each pull");
                return;
            }
            machine.pullItemsFromSide(IO_SLOT, Direction.EAST);
        }

        int firstCount = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount();
        int secondCount = machine.getInventoryHandler().getStackInSlot(secondInventorySlot).getCount();
        if (firstCount != 2 || secondCount != 2) {
            helper.fail("Four scarce items should alternate between adjacent inventory destinations; got "
                    + firstCount + " and " + secondCount);
            return;
        }
        helper.succeed();
    }

    /** Verifies input routing skips a full destination and uses the next available inventory.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void inputPullRoundRobinSkipsFullDestination(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int fullInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(IO_SLOT);
        machine.getModuleHandler().setStackInSlot(fullInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(fullInventorySlot, new ItemStack(Items.COBBLESTONE, 64));

        BlockPos sourcePos = machine.getBlockPos().relative(Direction.EAST);
        helper.getLevel().setBlock(sourcePos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        IItemHandler source = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, sourcePos, Direction.WEST);
        if (source == null) {
            helper.fail("The input chest should expose its block item handler");
            return;
        }
        source.insertItem(0, new ItemStack(Items.IRON_INGOT), false);

        machine.pullItemsFromSide(IO_SLOT, Direction.EAST);

        ItemStack received = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT);
        if (!received.is(Items.IRON_INGOT) || received.getCount() != 1
                || !source.getStackInSlot(0).isEmpty()) {
            helper.fail("A full first destination should be skipped so the next inventory receives the item");
            return;
        }
        helper.succeed();
    }

    /** Verifies an I/O Module can pull from a chest boat's entity inventory.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioPullsFromChestBoat(GameTestHelper helper) {
        assertPullsFromEntity(helper, EntityType.CHEST_BOAT, "chest boat");
    }

    /** Verifies an I/O Module pushes one item per transfer to a hopper minecart.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioPushesToHopperMinecart(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = machine.getBlockPos().relative(Direction.EAST);
        Entity minecart = createMinecart(helper, EntityType.HOPPER_MINECART, targetPos);
        if (minecart == null) return;
        IItemHandler minecartInventory = minecart.getCapability(
                Capabilities.ItemHandler.ENTITY_AUTOMATION, Direction.WEST);
        if (minecartInventory == null) {
            helper.fail("A hopper minecart should expose its automation item handler");
            return;
        }
        machine.getInventoryHandler().setStackInSlot(INVENTORY_SLOT, new ItemStack(Items.IRON_INGOT, 3));

        machine.pushItemsToSide(IO_SLOT, Direction.EAST);

        ItemStack stored = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT);
        if (minecartInventory.getStackInSlot(0).getItem() != Items.IRON_INGOT
                || minecartInventory.getStackInSlot(0).getCount() != 1
                || stored.getItem() != Items.IRON_INGOT || stored.getCount() != 2) {
            helper.fail("IO should push one item to an adjacent hopper minecart per transfer");
            return;
        }
        helper.succeed();
    }

    /** Verifies a block inventory is preferred over an overlapping entity inventory.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioPrefersBlockInventoryOverEntityInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = machine.getBlockPos().relative(Direction.EAST);
        helper.getLevel().setBlock(targetPos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        IItemHandler chestInventory = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, targetPos, Direction.WEST);
        if (chestInventory == null) {
            helper.fail("The adjacent chest should expose its block item handler");
            return;
        }
        chestInventory.insertItem(0, new ItemStack(Items.EMERALD), false);

        Entity minecart = createMinecart(helper, EntityType.CHEST_MINECART, targetPos);
        if (minecart == null) return;
        IItemHandler minecartInventory = minecart.getCapability(
                Capabilities.ItemHandler.ENTITY_AUTOMATION, Direction.WEST);
        if (minecartInventory == null) {
            helper.fail("A chest minecart should expose its automation item handler");
            return;
        }
        minecartInventory.insertItem(0, new ItemStack(Items.DIAMOND), false);

        machine.pullItemsFromSide(IO_SLOT, Direction.EAST);

        ItemStack stored = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT);
        if (stored.getItem() != Items.EMERALD
                || !minecartInventory.getStackInSlot(0).is(Items.DIAMOND)) {
            helper.fail("IO should use the adjacent block inventory before an overlapping entity inventory");
            return;
        }
        helper.succeed();
    }

    /** Places a machine with an I/O Module and a linked Inventory Module for these scenarios.
     *
     * @param helper GameTest fixture and assertion context
     * @return configured machine, or {@code null} if its block entity could not be created
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        machine.getModuleHandler().setStackInSlot(IO_SLOT, new ItemStack(ModItems.IO_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(INVENTORY_SLOT,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        return machine;
    }

    /** Spawns an inventory-bearing entity at the adjacent I/O target position.
     *
     * @param helper GameTest fixture and assertion context
     * @param type entity type to create
     * @param targetPos position adjacent to the machine
     * @return spawned entity, or {@code null} when it could not be created
     */
    private static Entity createMinecart(GameTestHelper helper, EntityType<? extends Entity> type,
                                         BlockPos targetPos) {
        Entity minecart = type.create(helper.getLevel());
        if (minecart == null) {
            helper.fail("Could not create minecart entity " + type);
            return null;
        }
        minecart.setPos(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(minecart);
        return minecart;
    }

    /** Checks that one item is pulled from the first available slot of an entity inventory.
     *
     * @param helper GameTest fixture and assertion context
     * @param type inventory-bearing entity type to test
     * @param entityName readable entity name used in failure messages
     */
    private static void assertPullsFromEntity(GameTestHelper helper, EntityType<? extends Entity> type,
                                              String entityName) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = machine.getBlockPos().relative(Direction.EAST);
        Entity entity = type.create(helper.getLevel());
        if (entity == null) {
            helper.fail("Could not create " + entityName);
            return;
        }
        entity.setPos(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(entity);

        IItemHandler entityInventory = entity.getCapability(
                Capabilities.ItemHandler.ENTITY_AUTOMATION, Direction.WEST);
        if (entityInventory == null) {
            helper.fail("A " + entityName + " should expose its inventory to automation");
            return;
        }

        int sourceSlot = insertFirstAvailable(entityInventory, new ItemStack(Items.DIAMOND, 3));
        if (sourceSlot < 0) {
            helper.fail("Could not insert a test item into the " + entityName + " automation inventory");
            return;
        }

        machine.pullItemsFromSide(IO_SLOT, Direction.EAST);

        ItemStack stored = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT);
        if (stored.getItem() != Items.DIAMOND || stored.getCount() != 1
                || entityInventory.getStackInSlot(sourceSlot).getCount() != 2) {
            helper.fail("IO should pull one item from an adjacent " + entityName + " per transfer");
            return;
        }
        helper.succeed();
    }

    /** Waits for two I/O Modules to split four replenished source items evenly or times out.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine being observed
     * @param source shared external item handler
     * @param secondInventorySlot destination slot for the second I/O Module
     * @param ticksWaited number of scheduled checks already performed
     */
    private static void waitForFairIoPulls(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                          IItemHandler source, int secondInventorySlot, int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            int firstCount = machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount();
            int secondCount = machine.getInventoryHandler().getStackInSlot(secondInventorySlot).getCount();
            int totalCount = firstCount + secondCount;
            if (totalCount >= 4) {
                if (firstCount != 2 || secondCount != 2) {
                    helper.fail("Four items from a shared source should be divided evenly between I/O destinations; got "
                            + firstCount + " and " + secondCount);
                } else {
                    helper.succeed();
                }
                return;
            }

            if (source.getStackInSlot(0).isEmpty()) {
                ItemStack remainder = source.insertItem(0, new ItemStack(Items.IRON_INGOT), false);
                if (!remainder.isEmpty()) {
                    helper.fail("The test chest should accept its next replenished item");
                    return;
                }
            }

            if (ticksWaited >= 80) {
                helper.fail("The shared input source did not transfer four items in time; received "
                        + firstCount + " and " + secondCount);
                return;
            }
            waitForFairIoPulls(helper, machine, source, secondInventorySlot, ticksWaited + 1);
        });
    }

    /** Inserts a copy into the first accepting slot of an item handler.
     *
     * @param itemHandler destination inventory
     * @param stack stack to insert
     * @return slot receiving some items, or {@code -1} if every slot rejects the stack
     */
    private static int insertFirstAvailable(IItemHandler itemHandler, ItemStack stack) {
        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            ItemStack remainder = itemHandler.insertItem(slot, stack.copy(), false);
            if (remainder.getCount() < stack.getCount()) {
                return slot;
            }
        }
        return -1;
    }
}