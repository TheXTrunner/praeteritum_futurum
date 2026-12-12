package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(PraeteritumFuturumMod.MODID)
@PrefixGameTestTemplate(false)
public class YoolMachinePickupGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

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
}