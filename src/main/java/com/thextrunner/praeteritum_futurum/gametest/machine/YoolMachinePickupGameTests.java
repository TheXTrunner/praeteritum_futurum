package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.event.YoolInteractHandler;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.MachineFrameworkItemTooltip;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** GameTests for Yool rotation safety and pickup persistence for both machine tiers. */
@PrefixGameTestTemplate(false)
public class YoolMachinePickupGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the Yool machine pickup GameTest suite. */
    public YoolMachinePickupGameTests() {
    }

    /** Checks Yool leaves a wall torch unchanged when rotating it would remove its support.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolDoesNotRotateWallTorchAwayFromSupport(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos torchPos = helper.absolutePos(new BlockPos(3, 1, 3));
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(torchPos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }
        level.setBlock(torchPos.west(), Blocks.STONE.defaultBlockState(), 3);
        BlockState torchState = Blocks.WALL_TORCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        if (!torchState.canSurvive(level, torchPos)) {
            helper.fail("Wall torch fixture should start with valid support", torchPos);
            return;
        }
        level.setBlock(torchPos, torchState, 3);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(torchPos), Direction.NORTH, torchPos, false);
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, torchPos, hit);
        YoolInteractHandler.onRightClickBlock(event);

        if (!event.isCanceled() || !level.getBlockState(torchPos).equals(torchState)) {
            helper.fail("Yool should leave a wall torch unchanged when its rotated state loses support",
                    torchPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool skips invalid wall-torch orientations and selects the next supported rotation.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolSkipsUnsupportedWallTorchOrientations(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos torchPos = helper.absolutePos(new BlockPos(5, 1, 3));
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(torchPos.relative(direction), Blocks.AIR.defaultBlockState(), 3);
        }

        BlockState torchState = Blocks.WALL_TORCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        BlockState unsupportedNext = torchState.rotate(Rotation.COUNTERCLOCKWISE_90);
        BlockState supportedLater = unsupportedNext.rotate(Rotation.COUNTERCLOCKWISE_90);
        level.setBlock(torchPos.west(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(torchPos.relative(supportedLater.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()),
                Blocks.STONE.defaultBlockState(), 3);
        if (!torchState.canSurvive(level, torchPos) || unsupportedNext.canSurvive(level, torchPos)
                || !supportedLater.canSurvive(level, torchPos)) {
            helper.fail("Wall torch fixture should have a supported starting and later orientation, but not the next one",
                    torchPos);
            return;
        }
        level.setBlock(torchPos, torchState, 3);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(torchPos), Direction.NORTH, torchPos, false);
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, torchPos, hit);
        YoolInteractHandler.onRightClickBlock(event);

        if (!event.isCanceled() || !level.getBlockState(torchPos).equals(supportedLater)) {
            helper.fail("Yool should skip unsupported orientations and rotate to the next supported one", torchPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool still rotates a directional block when the resulting state is supported.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolStillRotatesSupportedDirectionalBlocks(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos furnacePos = helper.absolutePos(new BlockPos(5, 1, 3));
        level.setBlock(furnacePos.below(), Blocks.STONE.defaultBlockState(), 3);
        BlockState furnaceState = Blocks.FURNACE.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        level.setBlock(furnacePos, furnaceState, 3);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(furnacePos), Direction.NORTH, furnacePos, false);
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, furnacePos, hit);
        YoolInteractHandler.onRightClickBlock(event);

        BlockState expectedState = furnaceState.rotate(Rotation.COUNTERCLOCKWISE_90);
        if (!event.isCanceled() || !level.getBlockState(furnacePos).equals(expectedState)) {
            helper.fail("Yool should continue rotating directional blocks whose new state is supported",
                    furnacePos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool does not rotate only one half of a double chest.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolDoesNotRotateOneHalfOfDoubleChest(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos leftPos = helper.absolutePos(new BlockPos(3, 1, 5));
        BlockPos rightPos = leftPos.east();
        BlockState leftState = Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockState rightState = leftState.setValue(ChestBlock.TYPE, ChestType.RIGHT);
        level.setBlock(leftPos, leftState, 2);
        level.setBlock(rightPos, rightState, 2);
        if (level.getBlockState(leftPos).getValue(ChestBlock.TYPE) == ChestType.SINGLE
                || level.getBlockState(rightPos).getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            helper.fail("Double-chest fixture should start with both paired halves", leftPos);
            return;
        }

        PlayerInteractEvent.RightClickBlock event = useYoolOn(helper, leftPos);
        if (!event.isCanceled() || !level.getBlockState(leftPos).equals(leftState)
                || !level.getBlockState(rightPos).equals(rightState)) {
            helper.fail("Yool should leave both halves of a double chest unchanged", leftPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool does not rotate only one half of a bed.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolDoesNotRotateOneHalfOfBed(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos footPos = helper.absolutePos(new BlockPos(5, 1, 5));
        BlockPos headPos = footPos.north();
        level.setBlock(footPos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(headPos.below(), Blocks.STONE.defaultBlockState(), 3);
        BlockState footState = Blocks.RED_BED.defaultBlockState()
                .setValue(BedBlock.FACING, Direction.NORTH)
                .setValue(BedBlock.PART, BedPart.FOOT);
        BlockState headState = footState.setValue(BedBlock.PART, BedPart.HEAD);
        level.setBlock(footPos, footState, 2);
        level.setBlock(headPos, headState, 2);

        PlayerInteractEvent.RightClickBlock event = useYoolOn(helper, footPos);
        if (!event.isCanceled() || !level.getBlockState(footPos).equals(footState)
                || !level.getBlockState(headPos).equals(headState)) {
            helper.fail("Yool should not rotate only one half of a bed", footPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool does not rotate only one half of a door.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolDoesNotRotateOneHalfOfDoor(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos lowerPos = helper.absolutePos(new BlockPos(7, 1, 5));
        level.setBlock(lowerPos.below(), Blocks.STONE.defaultBlockState(), 3);
        BlockState lowerState = Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.NORTH)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState upperState = lowerState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        level.setBlock(lowerPos, lowerState, 2);
        level.setBlock(lowerPos.above(), upperState, 2);

        PlayerInteractEvent.RightClickBlock event = useYoolOn(helper, lowerPos);
        if (!event.isCanceled() || !level.getBlockState(lowerPos).equals(lowerState)
                || !level.getBlockState(lowerPos.above()).equals(upperState)) {
            helper.fail("Yool should not rotate only one half of a door", lowerPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool leaves an extended piston base unchanged rather than corrupting its head state.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolDoesNotRotateAnExtendedPistonBase(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pistonPos = helper.absolutePos(new BlockPos(3, 1, 7));
        BlockPos headPos = pistonPos.north();
        BlockState pistonState = Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.NORTH)
                .setValue(PistonBaseBlock.EXTENDED, true);
        BlockState headState = Blocks.PISTON_HEAD.defaultBlockState()
                .setValue(PistonHeadBlock.FACING, Direction.NORTH);
        level.setBlock(pistonPos, pistonState, 2);
        level.setBlock(headPos, headState, 2);

        PlayerInteractEvent.RightClickBlock event = useYoolOn(helper, pistonPos);
        if (!event.isCanceled() || !level.getBlockState(pistonPos).equals(pistonState)
                || !level.getBlockState(headPos).equals(headState)) {
            helper.fail("Yool should not rotate an extended piston away from its attached head", pistonPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool does not rotate a moving piston block entity.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolDoesNotRotateMovingPistonBlocks(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos movingPos = helper.absolutePos(new BlockPos(5, 1, 7));
        BlockState movingState = Blocks.MOVING_PISTON.defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH);
        level.setBlock(movingPos, movingState, 2);

        PlayerInteractEvent.RightClickBlock event = useYoolOn(helper, movingPos);
        if (!event.isCanceled() || !level.getBlockState(movingPos).equals(movingState)) {
            helper.fail("Yool should leave temporary moving-piston state untouched", movingPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool continues to rotate a chest that is not paired with another chest.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolStillRotatesSingleChest(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos chestPos = helper.absolutePos(new BlockPos(7, 1, 7));
        BlockState chestState = Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.SINGLE);
        level.setBlock(chestPos, chestState, 3);

        PlayerInteractEvent.RightClickBlock event = useYoolOn(helper, chestPos);
        BlockState expectedState = chestState.rotate(Rotation.COUNTERCLOCKWISE_90);
        if (!event.isCanceled() || !level.getBlockState(chestPos).equals(expectedState)) {
            helper.fail("Yool should continue rotating a single chest", chestPos);
            return;
        }
        helper.succeed();
    }

    /** Checks Yool pickup preserves standard Machine Framework modules, inventory, and saved settings.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolPickupPreservesMachineContents(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework should create its block entity", machinePos);
            return;
        }

        ItemStack ioModule = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(0, ioModule);
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 12));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        machine.setOwnerUUID(player.getUUID().toString());
        machine.togglePublic();
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult pickupHit = new BlockHitResult(Vec3.atCenterOf(machinePos), Direction.UP, machinePos, false);
        InteractionResult pickupResult = ModItems.YOOL.get().useOn(
                new UseOnContext(player, InteractionHand.MAIN_HAND, pickupHit));

        if (!pickupResult.consumesAction() || !level.getBlockState(machinePos).isAir()) {
            helper.fail("Sneaking with the Yool should pick up the Machine Framework", machinePos);
            return;
        }

        List<ItemEntity> droppedItems = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(machinePos).inflate(3));
        List<ItemEntity> machineDrops = droppedItems.stream()
                .filter(itemEntity -> itemEntity.getItem().is(ModBlocks.MACHINE_FRAMEWORK.get().asItem()))
                .toList();
        if (machineDrops.size() != 1) {
            helper.fail("Yool pickup should drop exactly one Machine Framework item, found " + machineDrops.size(),
                    machinePos);
            return;
        }
        if (droppedItems.stream().anyMatch(itemEntity -> itemEntity.getItem().is(ModItems.IO_MODULE.get())
                || itemEntity.getItem().is(Items.COBBLESTONE))) {
            helper.fail("Machine contents should be stored in its item instead of dropped separately", machinePos);
            return;
        }

        ItemStack machineItem = machineDrops.getFirst().getItem().copy();
        if (machineItem.get(DataComponents.BLOCK_ENTITY_DATA) == null
                || !MachineFrameworkItemTooltip.hasSavedContents(machineItem)) {
            helper.fail("Yool-picked Machine Framework items should show the saved-contents tooltip", machinePos);
            return;
        }

        BlockPos supportPos = helper.absolutePos(new BlockPos(4, 1, 1));
        BlockPos placementPos = supportPos.above();
        level.setBlock(supportPos, Blocks.STONE.defaultBlockState(), 3);
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, machineItem);
        BlockHitResult placementHit = new BlockHitResult(Vec3.atCenterOf(supportPos), Direction.UP, supportPos, false);
        InteractionResult placementResult = ((BlockItem) ModBlocks.MACHINE_FRAMEWORK.get().asItem()).useOn(
                new UseOnContext(player, InteractionHand.MAIN_HAND, placementHit));

        if (!placementResult.consumesAction()
                || !(level.getBlockEntity(placementPos) instanceof MachineFrameworkBlockEntity restoredMachine)) {
            helper.fail("The stored Machine Framework item should be placeable", placementPos);
            return;
        }

        ItemStack restoredModule = restoredMachine.getModuleHandler().getStackInSlot(0);
        ItemStack restoredInventory = restoredMachine.getInventoryHandler().getStackInSlot(0);
        if (!restoredModule.is(ModItems.IO_MODULE.get())
                || ModItems.IO_MODULE.get().getFaceModes(restoredModule).get(RelativeSide.FRONT)
                != IoModuleItem.FaceMode.INPUT
                || !restoredInventory.is(Items.COBBLESTONE)
                || restoredInventory.getCount() != 12) {
            helper.fail("Machine item placement should restore configured modules and inventory", placementPos);
            return;
        }

        helper.succeed();
    }

    /** Checks Yool pickup preserves the Advanced Framework item tier and its expanded machine contents.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolPickupPreservesAdvancedFrameworkTierAndContents(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(machinePos, ModBlocks.ADVANCED_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Advanced Framework should create its block entity", machinePos);
            return;
        }

        machine.getModuleHandler().setStackInSlot(53, new ItemStack(ModItems.IO_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(53, new ItemStack(Items.COBBLESTONE, 12));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        machine.setOwnerUUID(player.getUUID().toString());
        machine.togglePublic();
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult pickupHit = new BlockHitResult(Vec3.atCenterOf(machinePos), Direction.UP, machinePos, false);
        InteractionResult pickupResult = ModItems.YOOL.get().useOn(
                new UseOnContext(player, InteractionHand.MAIN_HAND, pickupHit));

        if (!pickupResult.consumesAction() || !level.getBlockState(machinePos).isAir()) {
            helper.fail("Sneaking with the Yool should pick up the Advanced Framework", machinePos);
            return;
        }

        List<ItemEntity> droppedItems = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(machinePos).inflate(3));
        List<ItemEntity> advancedDrops = droppedItems.stream()
                .filter(itemEntity -> itemEntity.getItem().is(ModBlocks.ADVANCED_FRAMEWORK.get().asItem()))
                .toList();
        if (advancedDrops.size() != 1) {
            helper.fail("Yool pickup should drop exactly one Advanced Framework item, found " + advancedDrops.size(),
                    machinePos);
            return;
        }
        if (droppedItems.stream().anyMatch(itemEntity ->
                itemEntity.getItem().is(ModBlocks.MACHINE_FRAMEWORK.get().asItem()))) {
            helper.fail("Yool pickup must not downgrade the Advanced Framework to a Machine Framework", machinePos);
            return;
        }

        ItemStack advancedItem = advancedDrops.getFirst().getItem().copy();
        if (advancedItem.get(DataComponents.BLOCK_ENTITY_DATA) == null
                || !MachineFrameworkItemTooltip.hasSavedContents(advancedItem)) {
            helper.fail("Yool-picked Advanced Framework should retain its saved-contents data", machinePos);
            return;
        }

        BlockPos supportPos = helper.absolutePos(new BlockPos(4, 1, 1));
        BlockPos placementPos = supportPos.above();
        level.setBlock(supportPos, Blocks.STONE.defaultBlockState(), 3);
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, advancedItem);
        BlockHitResult placementHit = new BlockHitResult(Vec3.atCenterOf(supportPos), Direction.UP, supportPos, false);
        InteractionResult placementResult = ((BlockItem) ModBlocks.ADVANCED_FRAMEWORK.get().asItem()).useOn(
                new UseOnContext(player, InteractionHand.MAIN_HAND, placementHit));

        if (!placementResult.consumesAction()
                || !(level.getBlockEntity(placementPos) instanceof MachineFrameworkBlockEntity restoredMachine)
                || restoredMachine.getModuleHandler().getSlots() != MachineGridLayout.ADVANCED_FRAMEWORK.slotCount()
                || !restoredMachine.getModuleHandler().getStackInSlot(53).is(ModItems.IO_MODULE.get())
                || !restoredMachine.getInventoryHandler().getStackInSlot(53).is(Items.COBBLESTONE)
                || restoredMachine.getInventoryHandler().getStackInSlot(53).getCount() != 12) {
            helper.fail("Re-placed Advanced Framework should restore its slot-53 module and inventory", placementPos);
            return;
        }

        helper.succeed();
    }

    /** Checks Yool cannot pick up another player's private Machine Framework.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void yoolCannotPickUpAnotherPlayersPrivateMachine(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework should create its block entity", machinePos);
            return;
        }

        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        machine.setOwnerUUID(owner.getUUID().toString());
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.IO_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 12));
        machine.togglePublic();

        visitor.setShiftKeyDown(true);
        visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult pickupHit = new BlockHitResult(Vec3.atCenterOf(machinePos), Direction.UP, machinePos, false);
        InteractionResult pickupResult = ModItems.YOOL.get().useOn(
                new UseOnContext(visitor, InteractionHand.MAIN_HAND, pickupHit));

        List<ItemEntity> nearbyItems = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(machinePos).inflate(3));
        boolean machineDropped = nearbyItems.stream()
                .anyMatch(itemEntity -> itemEntity.getItem().is(ModBlocks.MACHINE_FRAMEWORK.get().asItem()));
        if (pickupResult != InteractionResult.FAIL
                || !level.getBlockState(machinePos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                || level.getBlockEntity(machinePos) != machine
                || !machine.getInventoryHandler().getStackInSlot(0).is(Items.COBBLESTONE)
                || machine.getInventoryHandler().getStackInSlot(0).getCount() != 12
                || machineDropped) {
            helper.fail("A non-owner must not pick up or alter a private machine", machinePos);
            return;
        }

        helper.succeed();
    }

    /** Creates and dispatches a Yool right-click event for the target block.
     *
     * @param helper active GameTest fixture
     * @param pos target block position
     * @return dispatched right-click event and its resulting cancellation state
     */
    private static PlayerInteractEvent.RightClickBlock useYoolOn(GameTestHelper helper, BlockPos pos) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOOL.get()));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, pos, hit);
        YoolInteractHandler.onRightClickBlock(event);
        return event;
    }
}