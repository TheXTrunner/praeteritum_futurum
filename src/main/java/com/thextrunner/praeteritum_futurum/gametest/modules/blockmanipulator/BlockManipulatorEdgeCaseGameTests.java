package com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorBreakingEngine;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorPlacementEngine;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorPlacementTestFixture;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorProcessingEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.EnumMap;
import java.util.Map;

/** GameTests for Block Manipulator multi-block, inventory, and edge-of-world behavior. */
@PrefixGameTestTemplate(false)
public final class BlockManipulatorEdgeCaseGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the stateless GameTest suite instance. */
    private BlockManipulatorEdgeCaseGameTests() {
    }

    /** Verifies two manipulators can safely share an I/O route and scaffolding inventory.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void twoManipulatorsShareOneIoAndInventoryWithoutDuplicatingScaffolding(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 1, 1));
        if (machine == null) return;

        int firstManipulatorSlot = 13;
        int secondManipulatorSlot = 23;
        int sharedIoSlot = 14;
        int sharedInventorySlot = 22;
        machine.getModuleHandler().setStackInSlot(firstManipulatorSlot,
                new ItemStack(ModItems.BLOCK_MANIPULATOR_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondManipulatorSlot,
                new ItemStack(ModItems.BLOCK_MANIPULATOR_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(sharedIoSlot, createOutputIoModule());
        machine.getModuleHandler().setStackInSlot(sharedInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(sharedInventorySlot,
                new ItemStack(Blocks.SCAFFOLDING, 3));

        BlockPos targetPos = machine.getBlockPos().north();
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        for (int extension = 0; extension < 4; extension++) {
            helper.getLevel().setBlock(targetPos.north(extension), Blocks.AIR.defaultBlockState(), 3);
        }

        processManipulator(helper.getLevel(), machine, firstManipulatorSlot,
                Direction.EAST, Direction.DOWN);
        processManipulator(helper.getLevel(), machine, secondManipulatorSlot,
                Direction.UP, Direction.WEST);
        processManipulator(helper.getLevel(), machine, firstManipulatorSlot,
                Direction.EAST, Direction.DOWN);
        processManipulator(helper.getLevel(), machine, secondManipulatorSlot,
                Direction.UP, Direction.WEST);

        int placedScaffolding = 0;
        for (int extension = 0; extension < 4; extension++) {
            if (helper.getLevel().getBlockState(targetPos.north(extension)).is(Blocks.SCAFFOLDING)) {
                placedScaffolding++;
            }
        }
        if (placedScaffolding != 3
                || !machine.getInventoryHandler().getStackInSlot(sharedInventorySlot).isEmpty()) {
            helper.fail("Both manipulators should extend one shared scaffolding pool without duplicating its last item");
            return;
        }
        helper.succeed();
    }

    /** Verifies placement and breaking can target a block across a chunk boundary.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void placementAndBreakingWorkAcrossAChunkBoundary(GameTestHelper helper) {
        Level level = helper.getLevel();
        BlockPos templatePos = helper.absolutePos(new BlockPos(1, 1, 1));
        int eastChunkEdge = Math.floorDiv(templatePos.getX(), 16) * 16 + 15;
        BlockPos machinePos = new BlockPos(eastChunkEdge, templatePos.getY(), templatePos.getZ());
        BlockPos targetPos = machinePos.east();
        level.getChunk(targetPos.getX() >> 4, targetPos.getZ() >> 4);
        level.setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        BlockState machineState = ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.EAST);
        level.setBlock(machinePos, machineState, 3);

        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework should be available on the chunk edge");
            return;
        }
        if ((machinePos.getX() >> 4) == (targetPos.getX() >> 4)) {
            helper.fail("The test machine and operation target must occupy different chunks");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.STONE));
        BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machinePos, machine,
                machine.getInventoryHandler(), 0, Direction.EAST);
        if (!level.getBlockState(targetPos).is(Blocks.STONE)
                || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
            helper.fail("Chunk-edge placement failed: target=" + level.getBlockState(targetPos)
                    + ", remaining=" + machine.getInventoryHandler().getStackInSlot(0));
            return;
        }

        BlockManipulatorBreakingEngine.breakBlockInSlot(level, machinePos, machine,
                machine.getInventoryHandler(), 0, Direction.EAST);
        ItemStack storedDrop = machine.getInventoryHandler().getStackInSlot(0);
        if (!level.getBlockState(targetPos).isAir()
                || !storedDrop.is(Items.STONE)
                || storedDrop.getCount() != 1) {
            helper.fail("Block breaking should cross the chunk boundary and store exactly one Silk Touch drop");
            return;
        }
        helper.succeed();
    }

    /** Verifies a double block that exceeds build height leaves no partial placement.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void doubleBlockPlacementAtBuildHeightLeavesNoPartialBlock(GameTestHelper helper) {
        Level level = helper.getLevel();
        BlockPos templatePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos machinePos = new BlockPos(templatePos.getX(), level.getMaxBuildHeight() - 2,
                templatePos.getZ());
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);

        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework block entity should be created near the build-height limit");
            return;
        }
        BlockPos lowerHalfPos = machinePos.above();
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.OAK_DOOR));
        BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machinePos, machine,
                machine.getInventoryHandler(), 0, Direction.UP);

        if (!level.getBlockState(lowerHalfPos).isAir()
                || !machine.getInventoryHandler().getStackInSlot(0).is(Items.OAK_DOOR)
                || machine.getInventoryHandler().getStackInSlot(0).getCount() != 1) {
            helper.fail("A double block that cannot fit below the build-height limit must remain unplaced");
            return;
        }
        helper.succeed();
    }

    /** Verifies a failed upper-door-half write rolls back the lower half and preserves the item.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void doorPlacementRollsBackWhenSecondHalfWriteFails(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 1, 1));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos targetPos = machine.getBlockPos().east();
        BlockPos topPos = targetPos.above();
        level.setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(topPos, Blocks.AIR.defaultBlockState(), 3);
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.OAK_DOOR));
        BlockManipulatorPlacementTestFixture.failNextSetBlock(level, topPos, 10);

        BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);
        int forcedFailures = BlockManipulatorPlacementTestFixture.forcedFailureCount(level, topPos);
        BlockManipulatorPlacementTestFixture.clear(level, topPos);

        if (forcedFailures != 1
                || !level.getBlockState(targetPos).isAir()
                || !level.getBlockState(topPos).isAir()
                || !machine.getInventoryHandler().getStackInSlot(0).is(Items.OAK_DOOR)
                || machine.getInventoryHandler().getStackInSlot(0).getCount() != 1) {
            helper.fail("A failed door upper-half write must roll back the lower half and preserve the item");
            return;
        }
        helper.succeed();
    }

    /** Verifies a failed bed-half write rolls back the other half and preserves the bed item.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void bedPlacementRollsBackWhenSecondHalfWriteFails(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 1, 1));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos footPos = machine.getBlockPos().east();
        BlockPos headPos = footPos.east();
        level.setBlock(footPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(headPos, Blocks.AIR.defaultBlockState(), 3);
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.RED_BED));
        BlockManipulatorPlacementTestFixture.failNextSetBlock(level, footPos, 10);

        BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);
        int forcedFailures = BlockManipulatorPlacementTestFixture.forcedFailureCount(level, footPos);
        BlockManipulatorPlacementTestFixture.clear(level, footPos);

        if (forcedFailures != 1
                || !level.getBlockState(footPos).isAir()
                || !level.getBlockState(headPos).isAir()
                || !machine.getInventoryHandler().getStackInSlot(0).is(Items.RED_BED)
                || machine.getInventoryHandler().getStackInSlot(0).getCount() != 1) {
            helper.fail("A failed bed foot-half write must roll back the head half and preserve the item");
            return;
        }
        helper.succeed();
    }

    /** Verifies sand placed without support keeps its normal falling behavior.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 40)
    public static void genericSandPlacementKeepsVanillaFallingBehavior(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 2, 1));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos targetPos = machine.getBlockPos().east();
        level.setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(targetPos.below(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(targetPos.below(2), Blocks.STONE.defaultBlockState(), 3);
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.SAND));

        BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);
        if (!level.getBlockState(targetPos).is(Blocks.SAND)
                || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
            helper.fail("Generic sand placement should place the block and consume exactly one item");
            return;
        }

        helper.runAfterDelay(12, () -> {
            if (!level.getBlockState(targetPos).isAir()
                    || !level.getBlockState(targetPos.below()).is(Blocks.SAND)
                    || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
                helper.fail("Unsupported sand should fall and settle on the floor without returning to inventory");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies partial inventory capacity stores kelp loot and drops only the overflow.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void breakingKelpConservesLootWhenInventoryHasPartialCapacity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 1, 1));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos targetPos = machine.getBlockPos().east();
        int columnHeight = 10;
        for (int height = 0; height < columnHeight; height++) {
            level.setBlock(targetPos.above(height), Blocks.KELP.defaultBlockState(), 3);
        }
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.KELP, 60));

        BlockManipulatorBreakingEngine.breakBlockInSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);

        int droppedKelp = level.getEntitiesOfClass(ItemEntity.class, new AABB(targetPos).inflate(2))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(Items.KELP))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
        int remainingKelpSegments = 0;
        for (int height = 0; height < columnHeight; height++) {
            if (isKelpColumnBlock(level.getBlockState(targetPos.above(height)))) {
                remainingKelpSegments++;
            }
        }
        ItemStack storedKelp = machine.getInventoryHandler().getStackInSlot(0);
        if (remainingKelpSegments != 0
                || !storedKelp.is(Items.KELP)
                || storedKelp.getCount() != 64
                || droppedKelp != columnHeight - 4
                || storedKelp.getCount() + droppedKelp != 60 + columnHeight) {
            helper.fail("A partially full inventory must store what fits and drop the exact remainder; stored="
                    + storedKelp + ", dropped=" + droppedKelp + ", remainingSegments=" + remainingKelpSegments);
            return;
        }
        helper.succeed();
    }

    /** Verifies one OPEN I/O face supports placement followed by breaking the same target.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void openIoFacePlacesThenBreaksTheSameTarget(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 1, 1));
        if (machine == null) return;

        int manipulatorSlot = 13;
        int placeInventorySlot = 4;
        int ioModuleSlot = 14;
        int breakInventorySlot = 22;
        machine.getModuleHandler().setStackInSlot(manipulatorSlot,
                new ItemStack(ModItems.BLOCK_MANIPULATOR_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(placeInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(ioModuleSlot, createIoModule(IoModuleItem.FaceMode.OPEN));
        machine.getModuleHandler().setStackInSlot(breakInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(placeInventorySlot, new ItemStack(Items.STONE));
        machine.getInventoryHandler().setStackInSlot(breakInventorySlot, ItemStack.EMPTY);
        helper.getLevel().setBlock(machine.getBlockPos().north(), Blocks.AIR.defaultBlockState(), 3);

        EnumMap<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes =
                new EnumMap<>(Direction.class);
        for (Direction direction : Direction.values()) {
            modes.put(direction, BlockManipulatorModuleItem.ManipulatorMode.DISABLED);
        }
        modes.put(Direction.UP, BlockManipulatorModuleItem.ManipulatorMode.PLACE);
        modes.put(Direction.EAST, BlockManipulatorModuleItem.ManipulatorMode.PLACE);
        modes.put(Direction.DOWN, BlockManipulatorModuleItem.ManipulatorMode.BREAK);

        BlockManipulatorProcessingEngine.process(helper.getLevel(), machine.getBlockPos(), machine,
                manipulatorSlot, modes, true, false, () -> true);

        BlockPos targetPos = machine.getBlockPos().north();
        ItemStack placeStack = machine.getInventoryHandler().getStackInSlot(placeInventorySlot);
        ItemStack breakStack = machine.getInventoryHandler().getStackInSlot(breakInventorySlot);
        if (!helper.getLevel().getBlockState(targetPos).isAir()
                || !placeStack.isEmpty()
                || !breakStack.is(Items.STONE)
                || breakStack.getCount() != 1) {
            helper.fail("An OPEN face should place first, break that new block, and move one item from PLACE "
                    + "storage to BREAK storage; place=" + placeStack + ", break=" + breakStack,
                    targetPos);
            return;
        }
        helper.succeed();
    }

    /** Verifies a chiseled bookshelf and its contents preserve mixed loot with partial capacity.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void breakingChiseledBookshelfConservesMixedLootWithPartialCapacity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(1, 1, 1));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos targetPos = machine.getBlockPos().east();
        level.setBlock(targetPos, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), 3);
        if (!(level.getBlockEntity(targetPos) instanceof Container bookshelf)) {
            helper.fail("Chiseled bookshelf should create its book container", targetPos);
            return;
        }
        for (int slot = 0; slot < 3; slot++) {
            bookshelf.setItem(slot, new ItemStack(Items.BOOK));
        }
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.CHISELED_BOOKSHELF, 63));

        BlockManipulatorBreakingEngine.breakBlockInSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);

        int droppedBooks = level.getEntitiesOfClass(ItemEntity.class, new AABB(targetPos).inflate(3))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(Items.BOOK))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
        int droppedBookshelves = level.getEntitiesOfClass(ItemEntity.class, new AABB(targetPos).inflate(3))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(Items.CHISELED_BOOKSHELF))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
        ItemStack storedBookshelves = machine.getInventoryHandler().getStackInSlot(0);
        if (!level.getBlockState(targetPos).isAir()
                || !storedBookshelves.is(Items.CHISELED_BOOKSHELF)
                || storedBookshelves.getCount() != 64
                || droppedBooks != 3
                || droppedBookshelves != 0) {
            helper.fail("Partial storage should store the Silk Touch bookshelf and leave its books as normal "
                    + "world drops; stored=" + storedBookshelves + ", droppedBooks=" + droppedBooks
                    + ", droppedBookshelves=" + droppedBookshelves,
                    targetPos);
            return;
        }
        helper.succeed();
    }

    /** Verifies breaking an upper door half removes its pair without generating extra loot.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void breakingUpperDoorHalfUsesItsVanillaLootAndRemovesPair(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(4, 2, 4));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos upperPos = machine.getBlockPos().east();
        BlockPos lowerPos = upperPos.below();
        level.setBlock(lowerPos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(lowerPos, Blocks.OAK_DOOR.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), 3);
        level.setBlock(upperPos, Blocks.OAK_DOOR.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 3);

        BlockManipulatorBreakingEngine.breakBlockInSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);

        int droppedDoors = level.getEntitiesOfClass(ItemEntity.class, new AABB(lowerPos).inflate(3))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(Items.OAK_DOOR))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
        if (!level.getBlockState(lowerPos).isAir()
                || !level.getBlockState(upperPos).isAir()
                || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()
                || droppedDoors != 0) {
            helper.fail("Breaking an upper door half should remove its pair without producing vanilla upper-half loot; "
                            + "stored=" + machine.getInventoryHandler().getStackInSlot(0)
                            + ", droppedDoors=" + droppedDoors,
                    upperPos);
            return;
        }
        helper.succeed();
    }

    /** Verifies breaking either bed half removes the pair and uses the expected stored loot.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void breakingEitherBedHalfUsesItsVanillaLootAndRemovesPair(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(4, 1, 4));
        if (machine == null) return;

        Level level = helper.getLevel();
        BlockPos eastFoot = machine.getBlockPos().east();
        BlockPos eastHead = eastFoot.east();
        BlockPos westHead = machine.getBlockPos().west();
        BlockPos westFoot = westHead.west();
        for (BlockPos bedPos : new BlockPos[]{eastFoot, eastHead, westHead, westFoot}) {
            level.setBlock(bedPos.below(), Blocks.STONE.defaultBlockState(), 3);
        }

        BlockState footState = Blocks.RED_BED.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                .setValue(BlockStateProperties.BED_PART, BedPart.FOOT);
        BlockState headState = footState.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
        level.setBlock(eastFoot, footState, 3);
        level.setBlock(eastHead, headState, 3);
        level.setBlock(westFoot, footState, 3);
        level.setBlock(westHead, headState, 3);

        BlockManipulatorBreakingEngine.breakBlockInSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.EAST);
        int droppedBeds = level.getEntitiesOfClass(ItemEntity.class, new AABB(eastFoot).inflate(3))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(Items.RED_BED))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
        if (!level.getBlockState(eastFoot).isAir()
                || !level.getBlockState(eastHead).isAir()
                || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()
                || droppedBeds != 0) {
            helper.fail("Breaking the bed foot should remove both halves without producing vanilla foot-half loot; "
                            + "stored=" + machine.getInventoryHandler().getStackInSlot(0)
                            + ", droppedBeds=" + droppedBeds,
                    eastFoot);
            return;
        }

        BlockManipulatorBreakingEngine.breakBlockInSlot(level, machine.getBlockPos(), machine,
                machine.getInventoryHandler(), 0, Direction.WEST);
        ItemStack storedBed = machine.getInventoryHandler().getStackInSlot(0);
        droppedBeds = level.getEntitiesOfClass(ItemEntity.class, new AABB(westHead).inflate(3))
                .stream()
                .filter(itemEntity -> itemEntity.getItem().is(Items.RED_BED))
                .mapToInt(itemEntity -> itemEntity.getItem().getCount())
                .sum();
        if (!level.getBlockState(westFoot).isAir()
                || !level.getBlockState(westHead).isAir()
                || !storedBed.is(Items.RED_BED)
                || storedBed.getCount() != 1
                || droppedBeds != 0) {
            helper.fail("Breaking the bed head should remove both halves and store exactly one vanilla Silk Touch drop; "
                            + "stored=" + storedBed + ", droppedBeds=" + droppedBeds,
                    westHead);
            return;
        }
        helper.succeed();
    }

    /** Verifies wall torches face and remain supported for each horizontal output direction.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void wallTorchesUseSupportedOrientationForEachHorizontalOutput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(4, 2, 4));
        if (machine == null) return;

        Level level = helper.getLevel();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos targetPos = machine.getBlockPos().relative(direction);
            level.setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(targetPos.relative(direction), Blocks.STONE.defaultBlockState(), 3);
        }
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.TORCH, 4));

        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machine.getBlockPos(), machine,
                    machine.getInventoryHandler(), 0, direction);
        }

        helper.runAfterDelay(2, () -> {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos targetPos = machine.getBlockPos().relative(direction);
                BlockState state = level.getBlockState(targetPos);
                if (!state.is(Blocks.WALL_TORCH)
                        || state.getValue(BlockStateProperties.HORIZONTAL_FACING) != direction.getOpposite()
                        || !state.canSurvive(level, targetPos)) {
                    helper.fail("Wall torch should face back toward the machine and remain supported for output "
                            + direction + "; state=" + state, targetPos);
                    return;
                }
            }
            if (!machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
                helper.fail("One torch should be consumed for each supported horizontal output");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies waterlogged stairs keep their orientation and support on each horizontal output.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 20)
    public static void waterloggedStairsKeepFacingAndSupportForEachHorizontalOutput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(4, 2, 4));
        if (machine == null) return;

        Level level = helper.getLevel();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos targetPos = machine.getBlockPos().relative(direction);
            level.setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(targetPos, Blocks.WATER.defaultBlockState(), 3);
        }
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.OAK_STAIRS, 4));

        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockManipulatorPlacementEngine.placeBlockFromSlot(level, machine.getBlockPos(), machine,
                    machine.getInventoryHandler(), 0, direction);
        }

        helper.runAfterDelay(2, () -> {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos targetPos = machine.getBlockPos().relative(direction);
                BlockState state = level.getBlockState(targetPos);
                if (!state.is(Blocks.OAK_STAIRS)
                        || state.getValue(BlockStateProperties.HORIZONTAL_FACING) != direction
                        || !state.getValue(BlockStateProperties.WATERLOGGED)
                        || !state.canSurvive(level, targetPos)) {
                    helper.fail("Stairs should face each output, remain waterlogged, and stay supported; output="
                            + direction + ", state=" + state, targetPos);
                    return;
                }
            }
            if (!machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
                helper.fail("One stair should be consumed for each successful horizontal output");
                return;
            }
            helper.succeed();
        });
    }

    /** Creates a north-facing Machine Framework at a relative GameTest position.
     *
     * @param helper active GameTest helper
     * @param relativePos machine position relative to the template
     * @return created machine, or {@code null} if its block entity was unavailable
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper, BlockPos relativePos) {
        helper.setBlock(relativePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH));
        if (helper.getBlockEntity(relativePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine Framework block entity was not created", relativePos);
        return null;
    }

    /** Checks whether a state is either a kelp base or one of its plant segments.
     *
     * @param state block state to inspect
     * @return whether the state belongs to a kelp column
     */
    private static boolean isKelpColumnBlock(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.KelpBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.KelpPlantBlock;
    }

    /** Creates an I/O Module configured with only its front face set to OUTPUT.
     *
     * @return configured I/O Module stack
     */
    private static ItemStack createOutputIoModule() {
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        return ioStack;
    }

    /** Creates an I/O Module with the requested front-face mode and all other faces disabled.
     *
     * @param frontFaceMode mode for the I/O Module's front face
     * @return configured I/O Module stack
     */
    private static ItemStack createIoModule(IoModuleItem.FaceMode frontFaceMode) {
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(ioStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, frontFaceMode);
        return ioStack;
    }

    /** Builds a mode map with two enabled PLACE directions and every other direction disabled.
     *
     * @param ioDirection configured I/O route direction
     * @param inventoryDirection configured inventory route direction
     * @return complete mode map for the module
     */
    private static Map<Direction, BlockManipulatorModuleItem.ManipulatorMode> moduleModes(
            Direction ioDirection, Direction inventoryDirection) {
        EnumMap<Direction, BlockManipulatorModuleItem.ManipulatorMode> modes =
                new EnumMap<>(Direction.class);
        for (Direction direction : Direction.values()) {
            modes.put(direction, BlockManipulatorModuleItem.ManipulatorMode.DISABLED);
        }
        modes.put(ioDirection, BlockManipulatorModuleItem.ManipulatorMode.PLACE);
        modes.put(inventoryDirection, BlockManipulatorModuleItem.ManipulatorMode.PLACE);
        return modes;
    }

    /** Runs one placement pass for a configured test manipulator.
     *
     * @param level level containing the machine
     * @param machine machine whose manipulator is processed
     * @param moduleSlot grid slot containing the manipulator
     * @param ioDirection configured I/O route direction
     * @param inventoryDirection configured inventory route direction
     */
    private static void processManipulator(Level level, MachineFrameworkBlockEntity machine,
                                            int moduleSlot, Direction ioDirection,
                                            Direction inventoryDirection) {
        BlockManipulatorProcessingEngine.process(level, machine.getBlockPos(), machine, moduleSlot,
                moduleModes(ioDirection, inventoryDirection), true, false, () -> true);
    }
}