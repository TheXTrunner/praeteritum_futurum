package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAmbientSound;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.inventory.ModuleAwareSlotItemHandler;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ModuleInventoryLinks;
import com.thextrunner.praeteritum_futurum.screen.MachineConfigMenu;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

@PrefixGameTestTemplate(false)
public class MachineFrameworkBlockEntityGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void adjacentInventoriesFollowMachineGridReadingOrder(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int centerSlot = 13;
        ItemStack apiaryStack = new ItemStack(ModItems.APIARY_MODULE.get());
        machine.getModuleHandler().setStackInSlot(centerSlot, apiaryStack);
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(centerSlot);
            machine.getModuleHandler().setStackInSlot(adjacentSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(apiaryStack, direction, ApiaryModuleItem.SlotMode.INPUT,
                    ModItems.APIARY_MODULE.get().getModuleConfigKey());
        }

        List<Integer> expectedOrder = List.of(4, 12, 14, 22);
        int[] adjacentSlots = machine.getAdjacentSlots(centerSlot);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                machine, centerSlot, ModItems.APIARY_MODULE.get().getSlotModes(apiaryStack));
        if (!Arrays.stream(adjacentSlots).boxed().toList().equals(expectedOrder)
                || !resolved.inputs().equals(expectedOrder)) {
            helper.fail("Adjacent inventories should resolve top-to-bottom, then left-to-right; machine slots="
                    + Arrays.toString(adjacentSlots) + ", processing inputs=" + resolved.inputs());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ownerNameIsSavedForDisplayAndSynced(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(level, machinePos, level.getBlockState(machinePos), owner,
                ItemStack.EMPTY);
        var updateTag = machine.getUpdateTag(level.registryAccess());
        if (!machine.isOwnedBy(owner)
                || !owner.getGameProfile().getName().equals(machine.getOwnerName())
                || !owner.getGameProfile().getName().equals(updateTag.getString("OwnerName"))) {
            helper.fail("The owner's name should be recorded and included in synchronized machine data");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void privateMachineAllowsOperationalItemsButBlocksConfiguration(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(level, machinePos, level.getBlockState(machinePos), owner,
                ItemStack.EMPTY);
        visitor.getInventory().setItem(0, new ItemStack(ModItems.YOOL.get()));
        visitor.getInventory().setItem(1, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        visitor.getInventory().setItem(2, new ItemStack(Items.EMERALD));
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.togglePublic();

        Player creativeVisitor = helper.makeMockPlayer(GameType.CREATIVE);
        if (!machine.canEditConfiguration(owner)
                || machine.canEditConfiguration(visitor)
                || machine.canEditConfiguration(creativeVisitor)
                || !machine.canChangeAccess(owner)
                || machine.canChangeAccess(visitor)) {
            helper.fail("Private configuration should be owner-only, and Creative mode should not grant access");
            return;
        }

        var playerList = level.getServer().getPlayerList();
        playerList.op(visitor.getGameProfile());
        boolean operatorCanEdit = machine.canEditConfiguration(visitor) && machine.canChangeAccess(visitor);
        playerList.deop(visitor.getGameProfile());
        if (!operatorCanEdit) {
            helper.fail("Server operators should be able to override private-machine restrictions");
            return;
        }

        MachineConfigMenu configMenu = new MachineConfigMenu(0, visitor.getInventory(), machine);
        ItemStack installed = configMenu.quickMoveStack(visitor, 55);
        if (!installed.isEmpty() || !machine.getModuleHandler().getStackInSlot(1).isEmpty()) {
            helper.fail("A non-owner should not be able to install a module in a private machine");
            return;
        }

        configMenu.clicked(55, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        configMenu.clicked(1, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        if (!machine.getModuleHandler().getStackInSlot(1).isEmpty()) {
            helper.fail("A non-owner should not be able to install a module with a normal slot click");
            return;
        }

        configMenu.clicked(55, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        configMenu.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        if (machine.getModuleHandler().getStackInSlot(0).isEmpty()) {
            helper.fail("A non-owner should not be able to remove a module with a normal slot click");
            return;
        }

        ItemStack removed = configMenu.quickMoveStack(visitor, 0);
        if (!removed.isEmpty() || machine.getModuleHandler().getStackInSlot(0).isEmpty()) {
            helper.fail("A non-owner should not be able to remove a module from a private machine");
            return;
        }

        ModuleAwareSlotItemHandler inventorySlot = new ModuleAwareSlotItemHandler(machine, 0, 0, 0);
        if (!inventorySlot.mayPickup(visitor) || !inventorySlot.mayPlace(new ItemStack(Items.DIAMOND))) {
            helper.fail("A non-owner should be able to use operational item slots on a private machine");
            return;
        }

        MachineInfoMenu infoMenu = new MachineInfoMenu(1, visitor.getInventory(), machine);
        infoMenu.clicked(56, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        infoMenu.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        if (!infoMenu.getCarried().isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(0).is(Items.EMERALD)) {
            helper.fail("A non-owner should be able to insert items into a private machine slot");
            return;
        }
        infoMenu.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);
        if (!infoMenu.getCarried().is(Items.EMERALD)
                || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
            helper.fail("A non-owner should be able to take operational items out of a private machine");
            return;
        }
        infoMenu.clicked(56, 0, net.minecraft.world.inventory.ClickType.PICKUP, visitor);

        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND));
        ItemStack movedInventoryItem = infoMenu.quickMoveStack(visitor, 0);
        if (!movedInventoryItem.is(Items.DIAMOND)
                || !machine.getInventoryHandler().getStackInSlot(0).isEmpty()) {
            helper.fail("A non-owner should be able to quick-move operational items out of a private machine");
            return;
        }

        visitor.getInventory().setItem(3, new ItemStack(Items.GOLD_INGOT));
        ItemStack insertedInventoryItem = infoMenu.quickMoveStack(visitor, 57);
        if (!insertedInventoryItem.is(Items.GOLD_INGOT)
                || !machine.getInventoryHandler().getStackInSlot(0).is(Items.GOLD_INGOT)) {
            helper.fail("A non-owner should be able to quick-move items into a private machine");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void failedModuleCleanupDoesNotPreventOtherCleanups(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int[] laterCleanupRuns = {0};
        machine.registerModuleCleanup(0, () -> {
            throw new IllegalStateException("Expected cleanup failure for regression test");
        });
        machine.registerModuleCleanup(1, () -> laterCleanupRuns[0]++);

        machine.runAllModuleCleanups();
        machine.runAllModuleCleanups();
        if (laterCleanupRuns[0] != 1) {
            helper.fail("All cleanups should run despite failures, then be cleared so they do not run again");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleObjectStorageChecksRequestedType(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        machine.setModuleObject(0, "stored value");
        if (!"stored value".equals(machine.getModuleObject(0, String.class))) {
            helper.fail("Module object storage should return a value of the requested type");
            return;
        }

        boolean rejectedWrongType = false;
        try {
            machine.getModuleObject(0, Integer.class);
        } catch (ClassCastException expected) {
            rejectedWrongType = true;
        }
        if (!rejectedWrongType) {
            helper.fail("Module object storage should reject a value with the wrong requested type");
            return;
        }

        machine.setModuleObject(0, null);
        if (machine.getModuleObject(0, String.class) != null) {
            helper.fail("Setting a module object to null should clear its storage entry");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void builtInModulesDeclareLifecycleParticipation(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        if (!(ModItems.CRAFTER_MODULE.get() instanceof IModuleTickHandler)
                || !(ModItems.IO_MODULE.get() instanceof IModuleIoHandler)
                || !(ModItems.SMELTING_MODULE.get() instanceof IModuleAmbientSound)
                || !(ModItems.BLAST_MODULE.get() instanceof IModuleAmbientSound)
                || !(ModItems.SMOKER_MODULE.get() instanceof IModuleAmbientSound)) {
            helper.fail("Built-in modules should declare their public tick, IO, and ambient sound roles");
            return;
        }

        IModuleTickHandler redstoneModule = ModItems.REDSTONE_MODULE.get();
        if (redstoneModule.shouldParticipateInModuleTick(helper.getLevel(), machinePos, machine,
                0, new ItemStack(ModItems.REDSTONE_MODULE.get()))) {
            helper.fail("Redstone modules should remain in their grouped circuit phase");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void effectiveFaceModeMergesExplicitly(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack firstIo = new ItemStack(ModItems.IO_MODULE.get());
        ItemStack secondIo = new ItemStack(ModItems.IO_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, firstIo);
        machine.getModuleHandler().setStackInSlot(1, secondIo);

        if (machine.getEffectiveFaceMode(RelativeSide.FRONT) != IoModuleItem.FaceMode.DISABLED) {
            helper.fail("Unconfigured I/O faces should resolve to DISABLED");
            return;
        }

        IoModuleItem.setFaceMode(firstIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        IoModuleItem.setFaceMode(secondIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        if (machine.getEffectiveFaceMode(RelativeSide.FRONT) != IoModuleItem.FaceMode.INPUT) {
            helper.fail("Matching INPUT modes should remain INPUT");
            return;
        }

        IoModuleItem.setFaceMode(secondIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        if (machine.getEffectiveFaceMode(RelativeSide.FRONT) != IoModuleItem.FaceMode.OPEN) {
            helper.fail("Conflicting INPUT and OUTPUT modes should resolve to OPEN");
            return;
        }

        IoModuleItem.setFaceMode(firstIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        IoModuleItem.setFaceMode(secondIo, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        if (machine.getEffectiveFaceMode(RelativeSide.FRONT) != IoModuleItem.FaceMode.OPEN) {
            helper.fail("Conflicting modes should resolve to OPEN regardless of module order");
            return;
        }

        IoModuleItem.setFaceMode(firstIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        IoModuleItem.setFaceMode(secondIo, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        if (machine.getEffectiveFaceMode(RelativeSide.FRONT) != IoModuleItem.FaceMode.OPEN) {
            helper.fail("An OPEN mode should remain OPEN when combined with another active mode");
            return;
        }

        helper.succeed();
    }

}