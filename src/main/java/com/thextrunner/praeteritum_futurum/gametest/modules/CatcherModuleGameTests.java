package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.CatcherModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.screen.CatcherModulePanel;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.UUID;

/** GameTests for Catcher configuration, collection, attraction, and linked output behavior. */
@PrefixGameTestTemplate(false)
public class CatcherModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int CATCHER_SLOT = 13;

    /** Creates the GameTest suite instance. */
    public CatcherModuleGameTests() {
    }

    /** Verifies that mode and range settings persist independently on each module stack.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherModesAndItemRangePersistPerModule(GameTestHelper helper) {
        ItemStack first = new ItemStack(ModItems.CATCHER_MODULE.get());
        ItemStack second = new ItemStack(ModItems.CATCHER_MODULE.get());
        CatcherModuleItem catcher = ModItems.CATCHER_MODULE.get();

        catcher.setCollectionMode(first, CatcherModuleItem.CollectionMode.BOTH);
        catcher.setItemRange(first, CatcherModuleItem.MIN_ITEM_RANGE + 2);
        if (catcher.getCollectionMode(first) != CatcherModuleItem.CollectionMode.BOTH
                || catcher.getItemRange(first) != CatcherModuleItem.MIN_ITEM_RANGE + 2
                || catcher.getCollectionMode(second) != CatcherModuleItem.CollectionMode.BOTH
                || catcher.getItemRange(second) != Config.Machine.CATCHER_MAX_ITEM_RANGE.get()) {
            helper.fail("New Catchers should default to BOTH while mode and range remain independent per stack");
            return;
        }
        catcher.setCollectionMode(second, CatcherModuleItem.CollectionMode.ITEMS);
        if (catcher.getCollectionMode(second) != CatcherModuleItem.CollectionMode.ITEMS) {
            helper.fail("An explicitly selected Catcher mode should persist instead of using the default");
            return;
        }
        helper.succeed();
    }

    /** Ensures the panel ends above the player's inventory slots.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherPanelDoesNotCoverPlayerInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine);
        int firstInventoryRowY = menu.slots.get(menu.getPlayerInventorySlotStart()).y;
        int panelBottom = CatcherModulePanel.INSTANCE.getBounds().y()
                + CatcherModulePanel.INSTANCE.getBounds().height();
        if (panelBottom > firstInventoryRowY) {
            helper.fail("Catcher panel should end before the player's inventory row; panelBottom=" + panelBottom
                    + ", inventoryRowY=" + firstInventoryRowY);
            return;
        }
        helper.succeed();
    }

    /** Checks that the Catcher center button exposes its configuration tooltip.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherCenterButtonShowsConfigurationTooltip(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        CatcherModuleItem catcher = ModItems.CATCHER_MODULE.get();
        ItemStack stack = new ItemStack(catcher);

        if (!catcher.usesCenterSlot()
                || catcher.getCustomOverlayTooltip(8, 8, 0, 0, stack, machine, CATCHER_SLOT).size() < 2
                || !catcher.getCustomOverlayTooltip(20, 20, 0, 0, stack, machine, CATCHER_SLOT).isEmpty()) {
            helper.fail("The Catcher center button should be active and explain its configuration action on hover");
            return;
        }
        helper.succeed();
    }

    /** Verifies that item filters, pickup restrictions, and observer events govern item collection.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherCollectsFilteredItemsAndRespectsPickupRestrictions(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        UUID owner = UUID.randomUUID();
        UUID otherOwner = UUID.randomUUID();
        machine.setOwnerUUID(owner.toString());
        ItemStack catcherStack = configureCatcher(machine, CatcherModuleItem.CollectionMode.ITEMS, true, false);
        catcherStack.setCount(1);
        machine.getModuleHandler().setStackInSlot(4, createWhitelistFilter(helper, Items.STONE));
        clearItemTestSpace(helper, machine);

        BlockPos anchor = getInputAnchor(machine);
        ItemEntity acceptedStone = spawnItem(helper, anchor, Items.STONE, 1, 0.15D, 0.0D);
        positionAtInputFace(acceptedStone, machine);
        acceptedStone.setDeltaMovement(Vec3.ZERO);
        acceptedStone.setNoGravity(true);
        acceptedStone.setTarget(owner);
        ItemEntity filteredDiamond = spawnItem(helper, anchor, Items.DIAMOND, 1, -0.15D, 0.0D);
        ItemEntity lockedStone = spawnItem(helper, anchor, Items.STONE, 1, 0.0D, 0.15D);
        lockedStone.setTarget(otherOwner);
        ItemEntity delayedStone = spawnItem(helper, anchor, Items.STONE, 1, 0.0D, -0.15D);
        delayedStone.setPickUpDelay(40);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);
        Vec3 acceptedTarget = getEntityFaceTarget(acceptedStone, machine);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 4, () -> {
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (output.getItem() != Items.STONE || output.getCount() != 1
                    || acceptedStone.isAlive() || !filteredDiamond.isAlive()
                    || !lockedStone.isAlive() || !delayedStone.isAlive()
                    || ModuleObserverEvents.getCount(catcherStack) != 1L) {
                helper.fail("Catcher should collect only filter-approved, unprotected items into linked storage; "
                        + "output=" + output + ", acceptedAlive=" + acceptedStone.isAlive()
                        + ", acceptedPos=" + acceptedStone.position() + ", filteredAlive=" + filteredDiamond.isAlive()
                        + ", acceptedTarget=" + acceptedTarget + ", distance="
                        + acceptedStone.position().distanceTo(acceptedTarget) + ", rejectedByFilters="
                        + FilterModuleItem.isItemBlockedByFilters(machine, acceptedStone.getItem(), CATCHER_SLOT,
                        outputSlot) + ", protected=" + acceptedStone.hasPickUpDelay() + ", owner="
                        + acceptedStone.getTarget() + ", machineOwner=" + machine.getOwnerUUID()
                        + ", lockedAlive=" + lockedStone.isAlive() + ", delayedAlive=" + delayedStone.isAlive());
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies that a nearby whole XP orb is attracted and stored in an adjacent Tank.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void catcherAttractsAndStoresWholeExperienceOrbs(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        ItemStack catcherStack = configureCatcher(machine, CatcherModuleItem.CollectionMode.XP, false, true);
        clearEntityApproach(helper, machine, 3);

        Vec3 target = getInputFaceTarget(machine);
        ExperienceOrb orb = spawnExperienceOrb(helper, target.x(), target.y(), target.z(), 3);
        positionAtDistanceFromInputFace(orb, machine, 3.0D);
        orb.setNoGravity(true);

        helper.runAfterDelay(60, () -> {
            FluidTank tank = getAdjacentTank(helper, machine);
            Vec3 attractionTarget = getEntityFaceTarget(orb, machine);
            if (orb.isAlive() || tank == null || tank.getFluidAmount() != 60
                    || !tank.getFluid().is(ModFluids.EXPERIENCE.get())
                    || ModuleObserverEvents.getCount(catcherStack) != 1L) {
                helper.fail("Catcher should attract a nearby orb from the enabled I/O face and store it as 60 mB; "
                        + "orbAlive=" + orb.isAlive() + ", orbPos=" + orb.position() + ", tankAmount="
                        + (tank == null ? -1 : tank.getFluidAmount()) + ", target=" + attractionTarget
                        + ", distance=" + orb.position().distanceTo(attractionTarget)
                        + ", orbValue=" + orb.getValue());
                return;
            }
            helper.succeed();
        });
    }

    /** Checks that an item is pulled toward an enabled I/O face before being stored.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void catcherPullsItemsTowardInputFaceBeforeStoringThem(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        configureCatcher(machine, CatcherModuleItem.CollectionMode.ITEMS, true, false);
        clearItemTestSpace(helper, machine);

        BlockPos anchor = getInputAnchor(machine);
        ItemEntity item = spawnItem(helper, anchor, Items.STONE, 1, 2.5D, 0.0D);
        item.setDeltaMovement(Vec3.ZERO);
        item.setNoGravity(true);
        Vec3 initialPosition = item.position();
        Vec3 target = getInputFaceTarget(machine);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (!item.isAlive() || !output.isEmpty()
                    || item.position().distanceToSqr(initialPosition) < 0.0001D
                    || item.getDeltaMovement().dot(target.subtract(item.position())) <= 0.0D) {
                helper.fail("Catcher should visibly pull a storable item toward its I/O face before inserting it; "
                        + "itemAlive=" + item.isAlive() + ", output=" + output + ", itemPos=" + item.position()
                        + ", velocity=" + item.getDeltaMovement() + ", target=" + target);
                return;
            }

            helper.runAfterDelay(100, () -> {
                ItemStack collected = machine.getInventoryHandler().getStackInSlot(outputSlot);
                if (item.isAlive() || !collected.is(Items.STONE) || collected.getCount() != 1) {
                    helper.fail("Catcher should finish absorbing the pulled item into its linked inventory");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks the visible attraction and storage of an item spawned near the I/O face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void catcherPullsNearbyItemsBeforeStoringThem(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        configureCatcher(machine, CatcherModuleItem.CollectionMode.ITEMS, true, false);
        clearItemTestSpace(helper, machine);

        ItemEntity item = spawnItem(helper, getInputAnchor(machine), Items.STONE, 1, 0.0D, 0.0D);
        item.setNoGravity(true);
        positionAtDistanceFromInputFace(item, machine, 0.65D);
        Vec3 start = item.position();
        Vec3 target = getEntityFaceTarget(item, machine);
        double initialDistance = start.distanceTo(target);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (!item.isAlive() || !output.isEmpty()
                    || item.position().distanceTo(target) >= initialDistance) {
                helper.fail("A nearby item should move visibly toward the I/O face before it enters storage; "
                        + "itemAlive=" + item.isAlive() + ", output=" + output + ", itemPos=" + item.position()
                        + ", target=" + target + ", initialDistance=" + initialDistance);
                return;
            }

            helper.runAfterDelay(100, () -> {
                ItemStack collected = machine.getInventoryHandler().getStackInSlot(outputSlot);
                if (item.isAlive() || !collected.is(Items.STONE) || collected.getCount() != 1) {
                    helper.fail("The Catcher should finish storing the attracted nearby item");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Verifies that an item drawn from outside the intake face survives the pull and reaches storage.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void catcherPullsItemsPastInputFaceIntoMachineBeforeStoringThem(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        configureCatcher(machine, CatcherModuleItem.CollectionMode.ITEMS, true, false);
        clearItemTestSpace(helper, machine);

        BlockPos anchor = getInputAnchor(machine);
        ItemEntity item = spawnItem(helper, anchor, Items.STONE, 1, 0.0D, 0.0D);
        item.setNoGravity(true);
        positionAtDistanceFromInputFace(item, machine, 0.65D);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);

        helper.runAfterDelay(7, () -> {
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (!item.isAlive() || !output.isEmpty()) {
                helper.fail("The item should remain in the world while being pulled from the outside I/O face "
                        + "toward the machine intake");
                return;
            }

            helper.runAfterDelay(100, () -> {
                ItemStack collected = machine.getInventoryHandler().getStackInSlot(outputSlot);
                if (item.isAlive() || !collected.is(Items.STONE) || collected.getCount() != 1) {
                    helper.fail("The item should finish entering the machine and reach linked storage; "
                            + "itemAlive=" + item.isAlive() + ", output=" + collected);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Verifies item collection from an enabled horizontal input face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void catcherCollectsItemsFromSideInputFaces(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        configureCatcher(machine, CatcherModuleItem.CollectionMode.ITEMS, true, false);
        clearItemTestSpace(helper, machine);
        configureInputFace(machine, RelativeSide.LEFT);

        Direction side = RelativeSide.LEFT.toWorldDirection(machine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING));
        ItemEntity item = spawnGroundItemBesideMachine(helper, machine, side);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);

        helper.runAfterDelay(100, () -> {
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (item.isAlive() || !output.is(Items.STONE) || output.getCount() != 1) {
                helper.fail("Catcher should collect a dropped item approaching an enabled horizontal face; "
                        + "itemAlive=" + item.isAlive() + ", itemPos=" + item.position() + ", output=" + output);
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies item collection from the enabled downward input face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 160)
    public static void catcherCollectsItemsFromDownInputFace(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        configureCatcher(machine, CatcherModuleItem.CollectionMode.ITEMS, true, false);
        clearItemTestSpace(helper, machine);
        configureInputFace(machine, RelativeSide.DOWN);

        ItemEntity item = spawnGroundItemBesideMachine(helper, machine, Direction.EAST);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);

        helper.runAfterDelay(100, () -> {
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (item.isAlive() || !output.is(Items.STONE) || output.getCount() != 1) {
                helper.fail("Catcher should collect a dropped item near its enabled downward face; "
                        + "itemAlive=" + item.isAlive() + ", itemPos=" + item.position() + ", output=" + output);
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies that BOTH mode routes items and XP through their explicit linked destinations.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherBothModeRoutesItemsAndExperienceThroughExplicitLinks(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        ItemStack catcherStack = configureCatcher(machine, CatcherModuleItem.CollectionMode.BOTH, true, true);
        clearItemTestSpace(helper, machine);

        BlockPos anchor = getInputAnchor(machine);
        ItemEntity item = spawnItem(helper, anchor, Items.STONE, 1, 0.1D, 0.1D);
        positionAtInputFace(item, machine);
        item.setDeltaMovement(Vec3.ZERO);
        item.setNoGravity(true);
        Vec3 target = getInputFaceTarget(machine);
        ExperienceOrb orb = spawnExperienceOrb(helper, target.x(), target.y(), target.z(), 2);
        positionAtDistanceFromInputFace(orb, machine, 3.0D);
        orb.setNoGravity(true);

        helper.runAfterDelay(60, () -> {
            int inventorySlot = GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT);
            ItemStack output = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            FluidTank tank = getAdjacentTank(helper, machine);
            if (item.isAlive() || !output.is(Items.STONE) || output.getCount() != 1
                    || orb.isAlive() || tank == null || tank.getFluidAmount() != 40
                    || ModuleObserverEvents.getCount(catcherStack) != 2L) {
                helper.fail("BOTH mode should route items and whole XP orbs through their linked destinations; "
                        + "itemAlive=" + item.isAlive() + ", itemOutput=" + output + ", orbAlive=" + orb.isAlive()
                        + ", itemPos=" + item.position() + ", itemVelocity=" + item.getDeltaMovement()
                        + ", orbPos=" + orb.position() + ", tankAmount="
                        + (tank == null ? -1 : tank.getFluidAmount()));
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures an XP orb remains in the world when the linked Tank has no available capacity.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherLeavesXpOrbWhenAdjacentTankIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        ItemStack catcherStack = configureCatcher(machine, CatcherModuleItem.CollectionMode.XP, false, true);

        FluidTank tank = getAdjacentTank(helper, machine);
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), TankModuleItem.CAPACITY),
                IFluidHandler.FluidAction.EXECUTE);
        Vec3 target = getInputFaceTarget(machine);
        ExperienceOrb orb = spawnExperienceOrb(helper, target.x(), target.y(), target.z(), 3);
        positionAtInputFace(orb, machine);

        helper.runAfterDelay(20, () -> {
            if (!orb.isAlive() || tank.getFluidAmount() != TankModuleItem.CAPACITY
                    || ModuleObserverEvents.getCount(catcherStack) != 0L) {
                helper.fail("Catcher must leave an XP orb intact when the linked Tank Module cannot accept it");
                return;
            }
            helper.succeed();
        });
    }

    /** Places the test machine at the template's local {@code (1, 1, 1)} position.
     *
     * @param helper GameTest access and failure reporting
     * @return created machine entity, or {@code null} after recording a test failure
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework should create its block entity");
            return null;
        }
        return machine;
    }

    /** Installs a Catcher and its left-side I/O source, with optional right-side Inventory and lower Tank links.
     *
     * @param machine machine receiving the module setup
     * @param mode item, XP, or combined collection mode
     * @param withInventory whether to install and link a right-side Inventory Module
     * @param withTank whether to install and link a lower Tank Module
     * @return configured Catcher stack installed in the machine
     */
    private static ItemStack configureCatcher(MachineFrameworkBlockEntity machine,
                                              CatcherModuleItem.CollectionMode mode,
                                              boolean withInventory, boolean withTank) {
        ItemStack catcherStack = new ItemStack(ModItems.CATCHER_MODULE.get());
        ModItems.CATCHER_MODULE.get().setCollectionMode(catcherStack, mode);
        ModItems.CATCHER_MODULE.get().setItemRange(catcherStack, 4);
        ProcessingModuleItem.setSlotMode(catcherStack, GridDirection.LEFT,
                CatcherModuleItem.SlotMode.INPUT, ModItems.CATCHER_MODULE.get().getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(catcherStack, GridDirection.RIGHT,
                CatcherModuleItem.SlotMode.OUTPUT, ModItems.CATCHER_MODULE.get().getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(CATCHER_SLOT, catcherStack);

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(
                com.thextrunner.praeteritum_futurum.block.GridDirection.LEFT
                        .getAdjacentSlotIndex(CATCHER_SLOT), ioStack);
        if (withInventory) {
            machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(CATCHER_SLOT),
                    new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(catcherStack, GridDirection.RIGHT, CatcherModuleItem.SlotMode.OUTPUT,
                    ModItems.CATCHER_MODULE.get().getModuleConfigKey());
        }
        if (withTank) {
            machine.getModuleHandler().setStackInSlot(GridDirection.DOWN.getAdjacentSlotIndex(CATCHER_SLOT),
                    new ItemStack(ModItems.TANK_MODULE.get()));
            ProcessingModuleItem.setSlotMode(catcherStack, GridDirection.DOWN, CatcherModuleItem.SlotMode.OUTPUT,
                    ModItems.CATCHER_MODULE.get().getModuleConfigKey());
        }
        machine.getModuleHandler().setStackInSlot(CATCHER_SLOT, catcherStack);
        return catcherStack;
    }

    /** Disables all faces on the Catcher's left-side I/O Module except the requested INPUT face.
     *
     * @param machine machine containing the configured Catcher and I/O Module
     * @param face relative I/O face to enable as input
     */
    private static void configureInputFace(MachineFrameworkBlockEntity machine, RelativeSide face) {
        int ioSlot = GridDirection.LEFT.getAdjacentSlotIndex(CATCHER_SLOT);
        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(ioSlot).copy();
        for (RelativeSide relativeSide : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioStack, relativeSide, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioStack, face, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
    }

    /** Creates a Filter Module whose first filter slot whitelists exactly the supplied item type.
     *
     * @param helper GameTest access for registry-aware filter serialization
     * @param item item type to whitelist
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

    /** Spawns an item entity at an anchor block center plus horizontal offsets, with no pickup delay.
     *
     * @param helper GameTest access and world
     * @param anchor block used as the entity-position origin
     * @param item item type to spawn
     * @param count stack count
     * @param offsetX additional world-space X offset from the block center
     * @param offsetZ additional world-space Z offset from the block center
     * @return spawned item entity
     */
    private static ItemEntity spawnItem(GameTestHelper helper, BlockPos anchor, net.minecraft.world.item.Item item,
                                        int count, double offsetX, double offsetZ) {
        ItemEntity entity = new ItemEntity(helper.getLevel(), anchor.getX() + 0.5D + offsetX,
                anchor.getY() + 0.5D, anchor.getZ() + 0.5D + offsetZ, new ItemStack(item, count));
        entity.setPickUpDelay(0);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    /** Spawns a stone item beside the machine and places a stone support block under it.
     *
     * @param helper GameTest access and world
     * @param machine machine used as the position origin
     * @param offsetDirection direction and side of the machine where the item is placed
     * @return spawned item entity with pickup delay cleared
     */
    private static ItemEntity spawnGroundItemBesideMachine(GameTestHelper helper,
                                                            MachineFrameworkBlockEntity machine,
                                                            Direction offsetDirection) {
        BlockPos machinePos = machine.getBlockPos();
        double x = machinePos.getX() + 0.5D + offsetDirection.getStepX() * 1.5D;
        double z = machinePos.getZ() + 0.5D + offsetDirection.getStepZ() * 1.5D;
        double y = machinePos.getY();
        BlockPos floorPos = BlockPos.containing(x, y - 1.0D, z);
        helper.getLevel().setBlock(floorPos, Blocks.STONE.defaultBlockState(), 3);

        ItemEntity item = new ItemEntity(helper.getLevel(), x, y, z, new ItemStack(Items.STONE));
        item.setPickUpDelay(0);
        helper.getLevel().addFreshEntity(item);
        return item;
    }

    /** Spawns an XP orb with the requested value at the exact world-space position.
     *
     * @param helper GameTest access and world
     * @param x orb world X coordinate
     * @param y orb world Y coordinate
     * @param z orb world Z coordinate
     * @param value XP value carried by the orb
     * @return spawned XP orb
     */
    private static ExperienceOrb spawnExperienceOrb(GameTestHelper helper, double x, double y, double z, int value) {
        ExperienceOrb orb = new ExperienceOrb((ServerLevel) helper.getLevel(), x, y, z, value);
        helper.getLevel().addFreshEntity(orb);
        return orb;
    }

    /** Returns the block position directly in front of the machine's facing direction.
     *
     * @param machine machine whose facing determines the input side
     * @return adjacent input-side block position
     */
    private static BlockPos getInputAnchor(MachineFrameworkBlockEntity machine) {
        Direction facing = machine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        return machine.getBlockPos().relative(facing);
    }

    /** Returns the center of the block immediately in front of the machine.
     *
     * @param machine machine whose facing determines the input side
     * @return world-space center of the input-side block
     */
    private static Vec3 getInputFaceTarget(MachineFrameworkBlockEntity machine) {
        Direction facing = machine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        return Vec3.atCenterOf(machine.getBlockPos().relative(facing));
    }

    /** Places an entity at the input-face target adjusted by half its bounding-box height.
     *
     * @param entity entity to position
     * @param machine machine whose facing determines the input face
     */
    private static void positionAtInputFace(Entity entity, MachineFrameworkBlockEntity machine) {
        Vec3 target = getEntityFaceTarget(entity, machine);
        entity.setPos(target.x(), target.y(), target.z());
    }

    /** Places an entity a signed distance along the facing axis from its height-adjusted input-face target.
     *
     * <p>The helper clears the entity's velocity after positioning it.
     *
     * @param entity entity to position
     * @param machine machine whose facing determines the input axis
     * @param distance signed world-space distance along that axis
     */
    private static void positionAtDistanceFromInputFace(Entity entity, MachineFrameworkBlockEntity machine,
                                                        double distance) {
        Vec3 target = getEntityFaceTarget(entity, machine);
        Direction facing = machine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        entity.setPos(target.x() + facing.getStepX() * distance,
                target.y() + facing.getStepY() * distance,
                target.z() + facing.getStepZ() * distance);
        entity.setDeltaMovement(Vec3.ZERO);
    }

    /** Computes the input-face target with half the entity height subtracted from its Y coordinate.
     *
     * @param entity entity whose bounding-box height is used
     * @param machine machine whose facing determines the input face
     * @return world-space entity position aligned to the input-face target
     */
    private static Vec3 getEntityFaceTarget(Entity entity, MachineFrameworkBlockEntity machine) {
        return getInputFaceTarget(machine).subtract(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
    }

    /** Computes the machine's facing-boundary position with half the entity height subtracted from Y.
     *
     * @param entity entity whose bounding-box height is used
     * @param machine machine whose facing determines the intake boundary
     * @return world-space entity position at the middle of the facing boundary
     */
    private static Vec3 getMachineIntakeTarget(Entity entity, MachineFrameworkBlockEntity machine) {
        Direction face = machine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        return Vec3.atCenterOf(machine.getBlockPos()).add(
                face.getStepX() * 0.5D,
                face.getStepY() * 0.5D,
                face.getStepZ() * 0.5D).subtract(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
    }

    /** Clears a bounded area around the machine while preserving the machine block itself.
     *
     * @param helper GameTest access and world
     * @param machine machine at the center of the cleared test area
     */
    private static void clearItemTestSpace(GameTestHelper helper, MachineFrameworkBlockEntity machine) {
        BlockPos machinePos = machine.getBlockPos();
        for (BlockPos pos : BlockPos.betweenClosed(machinePos.offset(-4, -1, -4),
                machinePos.offset(4, 2, 4))) {
            if (!pos.equals(machinePos)) helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** Clears two blocks of headroom and lays a floor along the machine-facing entity approach path.
     *
     * @param helper GameTest access and world
     * @param machine machine whose facing determines the approach path
     * @param distance number of forward blocks to prepare, plus the endpoint step
     */
    private static void clearEntityApproach(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                             int distance) {
        BlockPos machinePos = machine.getBlockPos();
        Direction facing = machine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        for (int step = 1; step <= distance + 1; step++) {
            BlockPos approachPos = machinePos.relative(facing, step);
            for (int height = 0; height <= 2; height++) {
                helper.getLevel().setBlock(approachPos.above(height), Blocks.AIR.defaultBlockState(), 3);
            }
            helper.getLevel().setBlock(approachPos.below(), Blocks.STONE.defaultBlockState(), 3);
        }
    }

    /** Resolves the Tank Module directly below the Catcher to its runtime fluid tank.
     *
     * @param helper GameTest access for world and registry data
     * @param machine machine containing the Catcher and linked Tank
     * @return fluid tank belonging to the adjacent Tank Module
     */
    private static FluidTank getAdjacentTank(GameTestHelper helper, MachineFrameworkBlockEntity machine) {
        int tankSlot = GridDirection.DOWN.getAdjacentSlotIndex(CATCHER_SLOT);
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        return TankModuleItem.getTank(helper.getLevel(), machine, tankSlot, tankStack);
    }

}