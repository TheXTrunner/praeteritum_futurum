package com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorPlacementEngine;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for special, stateful Block Manipulator placement behavior. */
@PrefixGameTestTemplate(false)
public class BlockManipulatorSpecialPlacementGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int INVENTORY_SLOT = GridDirection.DOWN.getAdjacentSlotIndex(13);

    /** Creates the stateless GameTest suite instance. */
    public BlockManipulatorSpecialPlacementGameTests() {
    }

    /** Verifies a blocked double-block placement leaves neither half behind.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorRejectsBlockedDoubleBlockWithoutLeavingHalf(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), Blocks.OBSIDIAN.defaultBlockState(), 3);
        setInventory(machine, Blocks.OAK_DOOR, 1);

        place(machine, targetPos, Direction.NORTH);

        if (!helper.getLevel().getBlockState(targetPos).isAir()
                || !helper.getLevel().getBlockState(targetPos.above()).is(Blocks.OBSIDIAN)
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("A blocked upper half must reject the entire door placement without consuming its item");
            return;
        }
        helper.succeed();
    }

    /** Verifies a bed is placed as an oriented foot-and-head pair without support beneath it.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesFloatingBedAsOrientedPair(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        BlockPos headPos = targetPos.north();
        helper.getLevel().setBlock(targetPos.below(), Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(headPos.below(), Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(headPos, Blocks.AIR.defaultBlockState(), 3);
        setInventory(machine, Blocks.RED_BED, 1);

        place(machine, targetPos, Direction.NORTH);

        BlockState foot = helper.getLevel().getBlockState(targetPos);
        BlockState head = helper.getLevel().getBlockState(headPos);
        if (!foot.is(Blocks.RED_BED) || foot.getValue(BedBlock.PART) != net.minecraft.world.level.block.state.properties.BedPart.FOOT
                || !head.is(Blocks.RED_BED) || head.getValue(BedBlock.PART) != net.minecraft.world.level.block.state.properties.BedPart.HEAD
                || foot.getValue(BedBlock.FACING) != Direction.NORTH
                || head.getValue(BedBlock.FACING) != Direction.NORTH
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("Bed placement should preserve vanilla's unsupported placement and create both correctly oriented parts");
            return;
        }
        helper.succeed();
    }

    /** Verifies bell placement prefers floor support when both floor and ceiling are available.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPrioritizesFloorForBellPlacement(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        setInventory(machine, Blocks.BELL, 1);

        place(machine, targetPos, Direction.NORTH);

        BlockState bell = helper.getLevel().getBlockState(targetPos);
        Direction machineFacing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        if (!bell.is(Blocks.BELL)
                || bell.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.BELL_ATTACHMENT)
                != net.minecraft.world.level.block.state.properties.BellAttachType.FLOOR
                || bell.getValue(net.minecraft.world.level.block.BellBlock.FACING) != machineFacing
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("When floor and ceiling supports both exist, bell placement should prefer the floor and machine-facing orientation");
            return;
        }
        helper.succeed();
    }

    /** Verifies supported stackable blocks reach their limits without consuming extra items.
     *
     * @param helper active GameTest helper
     */
    /** Verifies supported blocks stack to their limits without consuming extra items.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorRespectsStackablePlacementLimits(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);

        setInventory(machine, Blocks.CANDLE, 5);
        placeRepeatedly(machine, targetPos, Direction.NORTH, 4);
        BlockState candles = helper.getLevel().getBlockState(targetPos);
        if (!candles.is(Blocks.CANDLE) || integerProperty(candles, "candles") != 4
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Candles should stack to four and consume exactly four items; state=" + candles
                    + ", remaining=" + machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT));
            return;
        }
        place(machine, targetPos, Direction.NORTH);
        candles = helper.getLevel().getBlockState(targetPos);
        if (!candles.is(Blocks.CANDLE) || integerProperty(candles, "candles") != 4
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("A fifth candle should be rejected without changing the block or inventory");
            return;
        }

        helper.getLevel().setBlock(targetPos, Blocks.WATER.defaultBlockState(), 3);
        setInventory(machine, Blocks.SEA_PICKLE, 5);
        placeRepeatedly(machine, targetPos, Direction.NORTH, 4);
        BlockState pickles = helper.getLevel().getBlockState(targetPos);
        if (!pickles.is(Blocks.SEA_PICKLE) || integerProperty(pickles, "pickles") != 4
                || !pickles.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Sea pickles should stack to four and remain waterlogged in source water");
            return;
        }
        place(machine, targetPos, Direction.NORTH);
        pickles = helper.getLevel().getBlockState(targetPos);
        if (!pickles.is(Blocks.SEA_PICKLE) || integerProperty(pickles, "pickles") != 4
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("A fifth sea pickle should be rejected without consuming its item; state=" + pickles
                    + ", remaining=" + machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT));
            return;
        }

        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        setInventory(machine, Blocks.SNOW, 9);
        placeRepeatedly(machine, targetPos, Direction.NORTH, 8);
        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.SNOW)
                || helper.getLevel().getBlockState(targetPos).getValue(SnowLayerBlock.LAYERS) != 8
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Snow should stack to eight layers and consume one item per layer");
            return;
        }
        place(machine, targetPos, Direction.NORTH);
        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.SNOW)
                || helper.getLevel().getBlockState(targetPos).getValue(SnowLayerBlock.LAYERS) != 8
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("A ninth snow layer should be rejected without consuming its item");
            return;
        }

        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        setInventory(machine, Blocks.PINK_PETALS, 5);
        placeRepeatedly(machine, targetPos, Direction.NORTH, 4);
        BlockState petals = helper.getLevel().getBlockState(targetPos);
        if (!petals.is(Blocks.PINK_PETALS) || integerProperty(petals, "flower_amount") != 4
                || directionProperty(petals, "facing") != Direction.SOUTH
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Pink petals should stack to four, face opposite the placement direction, and consume four items");
            return;
        }
        place(machine, targetPos, Direction.NORTH);
        petals = helper.getLevel().getBlockState(targetPos);
        if (!petals.is(Blocks.PINK_PETALS) || integerProperty(petals, "flower_amount") != 4
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("A fifth pink petal should be rejected without consuming its item");
            return;
        }

        helper.getLevel().setBlock(targetPos, Blocks.TURTLE_EGG.defaultBlockState()
                .setValue(TurtleEggBlock.EGGS, 1)
                .setValue(TurtleEggBlock.HATCH, 1), 3);
        setInventory(machine, Blocks.TURTLE_EGG, 4);
        placeRepeatedly(machine, targetPos, Direction.NORTH, 3);
        BlockState eggs = helper.getLevel().getBlockState(targetPos);
        if (!eggs.is(Blocks.TURTLE_EGG) || eggs.getValue(TurtleEggBlock.EGGS) != 4
                || eggs.getValue(TurtleEggBlock.HATCH) != 1
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Adding turtle eggs should preserve hatch progress while stacking up to four");
            return;
        }
        place(machine, targetPos, Direction.NORTH);
        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.TURTLE_EGG)
                || helper.getLevel().getBlockState(targetPos).getValue(TurtleEggBlock.EGGS) != 4
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("A fifth turtle egg should be rejected without consuming its item");
            return;
        }

        helper.succeed();
    }

    /** Verifies external support is used for an amethyst cluster before the machine face.
     *
     * @param helper active GameTest helper
     */
    /** Verifies an amethyst cluster uses an external support before the machine face.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorUsesNonMachineSupportForAmethystFirst(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        clearAdjacentPositions(helper, targetPos, Direction.SOUTH, Direction.EAST);
        helper.getLevel().setBlock(targetPos.east(), Blocks.STONE.defaultBlockState(), 3);
        setInventory(machine, Blocks.AMETHYST_CLUSTER, 1);

        place(machine, targetPos, Direction.NORTH);

        BlockState cluster = helper.getLevel().getBlockState(targetPos);
        if (!cluster.is(Blocks.AMETHYST_CLUSTER)
                || cluster.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING) != Direction.WEST) {
            helper.fail("Amethyst should use a valid external support before falling back to the machine face; state="
                    + cluster + ", remaining=" + machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT));
            return;
        }
        helper.succeed();
    }

    /** Verifies attached blocks use the intended external faces as support.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesAttachedBlocksOnExternalFaces(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        Block[] blocks = {Blocks.GLOW_LICHEN, Blocks.VINE, Blocks.SCULK_VEIN};
        for (Block block : blocks) {
            clearAdjacentPositions(helper, targetPos, Direction.SOUTH, Direction.EAST);
            helper.getLevel().setBlock(targetPos.east(), Blocks.STONE.defaultBlockState(), 3);
            helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
            setInventory(machine, block, 1);
            place(machine, targetPos, Direction.NORTH);

            BlockState placed = helper.getLevel().getBlockState(targetPos);
            if (!placed.is(block) || !booleanProperty(placed, "east") || booleanProperty(placed, "south")
                    || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
                helper.fail(block.getDescriptionId() + " should attach to the external east support, not the machine");
                return;
            }
        }
        helper.succeed();
    }

    /** Verifies pointed dripstone can be placed from floor or ceiling support.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesDripstoneFromEitherSupportDirection(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.below(), Blocks.AIR.defaultBlockState(), 3);
        setInventory(machine, Blocks.POINTED_DRIPSTONE, 1);
        place(machine, targetPos, Direction.NORTH);
        BlockState stalactite = helper.getLevel().getBlockState(targetPos);
        if (!stalactite.is(Blocks.POINTED_DRIPSTONE)
                || !propertyValue(stalactite, "vertical_direction").equalsIgnoreCase("down")
                || !propertyValue(stalactite, "thickness").equalsIgnoreCase("tip")) {
            helper.fail("Pointed dripstone beneath a ceiling should start as a downward-facing tip");
            return;
        }

        helper.getLevel().setBlock(targetPos, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        setInventory(machine, Blocks.POINTED_DRIPSTONE, 2);
        placeRepeatedly(machine, targetPos, Direction.NORTH, 2);
        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.POINTED_DRIPSTONE)
                || !helper.getLevel().getBlockState(targetPos.above()).is(Blocks.POINTED_DRIPSTONE)
                || !propertyValue(helper.getLevel().getBlockState(targetPos), "vertical_direction").equalsIgnoreCase("up")
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("Pointed dripstone should grow upward from a floor and extend through water-free space");
            return;
        }
        helper.succeed();
    }

    /** Verifies kelp placement is rejected in horizontal flowing water.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorRejectsKelpInHorizontalFlow(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos.below(), Blocks.SAND.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1), 2);
        if (helper.getLevel().getFluidState(targetPos).isSource()) {
            helper.fail("The test setup must use flowing rather than source water");
            return;
        }
        setInventory(machine, Blocks.KELP, 1);

        place(machine, targetPos, Direction.NORTH);

        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.WATER)
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Kelp should reject lateral flowing water and retain its placement item");
            return;
        }
        helper.succeed();
    }

    /** Verifies kelp can extend through a vertical column of water.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorExtendsKelpColumnThroughWater(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos.below(), Blocks.SAND.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.WATER.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), Blocks.WATER.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(2), Blocks.WATER.defaultBlockState(), 3);
        setInventory(machine, Blocks.KELP, 3);

        placeRepeatedly(machine, targetPos, Direction.NORTH, 3);

        if (!isKelpColumnBlock(helper.getLevel().getBlockState(targetPos))
                || !isKelpColumnBlock(helper.getLevel().getBlockState(targetPos.above()))
                || !isKelpColumnBlock(helper.getLevel().getBlockState(targetPos.above(2)))
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("Kelp column mismatch: base=" + helper.getLevel().getBlockState(targetPos)
                    + ", above=" + helper.getLevel().getBlockState(targetPos.above())
                    + ", top=" + helper.getLevel().getBlockState(targetPos.above(2))
                    + ", remaining=" + machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT));
            return;
        }
        helper.succeed();
    }

    /** Verifies kelp can be placed in downward-flowing water.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorPlacesKelpInDownwardFlow(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        helper.getLevel().setBlock(targetPos.below(), Blocks.SAND.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8), 2);
        FluidState water = helper.getLevel().getFluidState(targetPos);
        Vec3 flow = water.getFlow(helper.getLevel(), targetPos);
        if (water.isSource() || flow.y >= 0.0) {
            helper.fail("The test setup must use downward-flowing water");
            return;
        }
        setInventory(machine, Blocks.KELP, 1);

        place(machine, targetPos, Direction.NORTH);

        if (!isKelpColumnBlock(helper.getLevel().getBlockState(targetPos))
                || !machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).isEmpty()) {
            helper.fail("Kelp should be placeable in downward-flowing water");
            return;
        }
        helper.succeed();
    }

    /** Verifies kelp placement does not replace waterlogged blocks.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorDoesNotReplaceWaterloggedBlocksWithKelp(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        BlockState waterloggedStairs = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true);
        helper.getLevel().setBlock(targetPos.below(), Blocks.SAND.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, waterloggedStairs, 3);
        if (!helper.getLevel().getFluidState(targetPos).is(net.minecraft.world.level.material.Fluids.WATER)) {
            helper.fail("The test target must contain water while remaining a waterlogged stair block");
            return;
        }
        setInventory(machine, Blocks.KELP, 1);

        place(machine, targetPos, Direction.NORTH);

        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.OAK_STAIRS)
                || !helper.getLevel().getBlockState(targetPos).getValue(BlockStateProperties.WATERLOGGED)
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Kelp placement must not replace a waterlogged block at its base position");
            return;
        }

        helper.getLevel().setBlock(targetPos, Blocks.KELP.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos.above(), waterloggedStairs, 3);
        setInventory(machine, Blocks.KELP, 1);

        place(machine, targetPos, Direction.NORTH);

        if (!isKelpColumnBlock(helper.getLevel().getBlockState(targetPos))
                || !helper.getLevel().getBlockState(targetPos.above()).is(Blocks.OAK_STAIRS)
                || !helper.getLevel().getBlockState(targetPos.above()).getValue(BlockStateProperties.WATERLOGGED)
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 1) {
            helper.fail("Kelp column extension must not replace a waterlogged block above the column");
            return;
        }
        helper.succeed();
    }

    /** Verifies new scaffolding extends an existing scaffolding chain.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorExtendsExistingScaffoldingChain(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos targetPos = targetPos(machine);
        BlockState baseScaffolding = Blocks.SCAFFOLDING.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ScaffoldingBlock.DISTANCE, 0)
                .setValue(net.minecraft.world.level.block.ScaffoldingBlock.BOTTOM, true);
        BlockState chainScaffolding = baseScaffolding.setValue(net.minecraft.world.level.block.ScaffoldingBlock.BOTTOM, false);
        helper.getLevel().setBlock(targetPos.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(targetPos, baseScaffolding, 3);
        helper.getLevel().setBlock(targetPos.north(), chainScaffolding, 3);
        setInventory(machine, Blocks.SCAFFOLDING, 1);

        place(machine, targetPos, Direction.NORTH);

        BlockPos extensionPos = targetPos.north(2);
        if (!helper.getLevel().getBlockState(targetPos).is(Blocks.SCAFFOLDING)
                || !helper.getLevel().getBlockState(targetPos.north()).is(Blocks.SCAFFOLDING)
                || !helper.getLevel().getBlockState(extensionPos).is(Blocks.SCAFFOLDING)
                || machine.getInventoryHandler().getStackInSlot(INVENTORY_SLOT).getCount() != 0) {
            helper.fail("Scaffolding placement should extend the existing chain rather than replace its target");
            return;
        }
        helper.succeed();
    }

    /** Places the machine used by these placement fixtures at a stable template-relative position.
     *
     * @param helper active GameTest helper
     * @return created machine, or {@code null} after recording a failure when its block entity is absent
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

    /** Returns the north-facing target block adjacent to the fixture machine.
     *
     * @param machine machine whose front-side placement position is used
     * @return block position immediately north of the machine
     */
    private static BlockPos targetPos(MachineFrameworkBlockEntity machine) {
        return machine.getBlockPos().relative(Direction.NORTH);
    }

    /** Loads the tested block item into the placement inventory slot.
     *
     * @param machine machine whose inventory is configured
     * @param block block whose item form will be placed
     * @param count number of items supplied
     */
    private static void setInventory(MachineFrameworkBlockEntity machine, Block block, int count) {
        machine.getInventoryHandler().setStackInSlot(INVENTORY_SLOT, new ItemStack(block.asItem(), count));
    }

    /** Recognizes either the kelp base or its upper plant segment.
     *
     * @param state block state to inspect
     * @return whether the state is part of a kelp column
     */
    private static boolean isKelpColumnBlock(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.KelpBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.KelpPlantBlock;
    }

    /** Attempts one placement from the machine inventory in the requested direction.
     *
     * <p>The placement engine derives the world target from the machine and direction; {@code targetPos}
     * identifies the expected fixture target for call-site clarity.
     *
     * @param machine machine supplying the placement item
     * @param targetPos expected placement target in the fixture
     * @param direction direction passed to the placement engine
     */
    private static void place(MachineFrameworkBlockEntity machine, BlockPos targetPos, Direction direction) {
        BlockManipulatorPlacementEngine.placeBlockFromSlot(
                machine.getLevel(), machine.getBlockPos(), machine, machine.getInventoryHandler(), INVENTORY_SLOT, direction);
    }

    /** Repeats one placement attempt while preserving the same machine and direction.
     *
     * @param machine machine supplying each placement attempt
     * @param targetPos expected target used to identify the fixture location
     * @param direction direction passed to every placement attempt
     * @param count number of attempts to make
     */
    private static void placeRepeatedly(MachineFrameworkBlockEntity machine, BlockPos targetPos,
                                        Direction direction, int count) {
        for (int i = 0; i < count; i++) {
            place(machine, targetPos, direction);
        }
    }

    /** Clears all six neighboring positions except the two retained for a placement scenario.
     *
     * @param helper active GameTest helper
     * @param targetPos center position whose neighbors are prepared
     * @param retainedFirst first adjacent direction to leave unchanged
     * @param retainedSecond second adjacent direction to leave unchanged
     */
    private static void clearAdjacentPositions(GameTestHelper helper, BlockPos targetPos,
                                               Direction retainedFirst, Direction retainedSecond) {
        for (Direction direction : Direction.values()) {
            if (direction != retainedFirst && direction != retainedSecond) {
                helper.getLevel().setBlock(targetPos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** Reads a named integer-valued property from a block state.
     *
     * @param state block state to inspect
     * @param name property name
     * @return current integer property value
     * @throws IllegalStateException if the state has no integer property with that name
     */
    private static int integerProperty(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty integerProperty && property.getName().equals(name)) {
                return state.getValue(integerProperty);
            }
        }
        throw new IllegalStateException("Missing integer block state property " + name);
    }

    /** Reads a named direction-valued property from a block state.
     *
     * @param state block state to inspect
     * @param name property name
     * @return current direction property value
     * @throws IllegalStateException if the state has no direction property with that name
     */
    private static Direction directionProperty(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty directionProperty && property.getName().equals(name)) {
                return state.getValue(directionProperty);
            }
        }
        throw new IllegalStateException("Missing direction block state property " + name);
    }

    /** Reads a named boolean-valued property from a block state.
     *
     * @param state block state to inspect
     * @param name property name
     * @return current boolean property value
     * @throws IllegalStateException if the state has no boolean property with that name
     */
    private static boolean booleanProperty(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof BooleanProperty booleanProperty && property.getName().equals(name)) {
                return state.getValue(booleanProperty);
            }
        }
        throw new IllegalStateException("Missing boolean block state property " + name);
    }

    /** Reads any named block-state property and returns its display value.
     *
     * @param state block state to inspect
     * @param name property name
     * @return property's value converted to text
     * @throws IllegalStateException if the state has no property with that name
     */
    private static String propertyValue(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) {
                return state.getValue(property).toString();
            }
        }
        throw new IllegalStateException("Missing block state property " + name);
    }
}