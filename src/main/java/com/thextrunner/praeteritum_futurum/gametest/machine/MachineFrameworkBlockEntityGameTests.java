package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAmbientSound;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.inventory.ModuleAwareSlotItemHandler;
import com.thextrunner.praeteritum_futurum.item.MachineFrameworkItemTooltip;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.SmeltingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ModuleInventoryLinks;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.screen.MachineConfigMenu;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

/** GameTests for machine-grid behavior, access rules, lifecycle hooks, and Advanced Framework upgrades. */
@PrefixGameTestTemplate(false)
public class MachineFrameworkBlockEntityGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the Machine Framework block entity GameTest suite. */
    public MachineFrameworkBlockEntityGameTests() {
    }

    /** Checks adjacent inventory links follow row-major machine-grid reading order.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks owner name is stored for display and included in synchronized block-entity data.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks private machines permit operational item access while restricting configuration to owners and operators.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks a failing module cleanup does not stop later cleanups and registered callbacks run only once.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks module-owned objects are type-checked and cleared when stored as {@code null}.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks built-in modules declare their tick, I/O, and ambient-sound lifecycle roles.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks matching I/O face modes remain unchanged and conflicting modes resolve to open access.
     *
     * @param helper GameTest fixture and assertion context
     */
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

    /** Checks the Advanced Framework doubles paired machine slots and displays its full grid in both menus.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void advancedFrameworkHasDoubleMachineCapacity(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos advancedPos = helper.absolutePos(new BlockPos(2, 1, 1));
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        level.setBlock(advancedPos, ModBlocks.ADVANCED_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)
                || !(level.getBlockEntity(advancedPos) instanceof MachineFrameworkBlockEntity advanced)) {
            helper.fail("Both machine tiers must create the shared machine block entity");
            return;
        }

        if (machine.getModuleHandler().getSlots() != 27 || machine.getInventoryHandler().getSlots() != 27
                || advanced.getModuleHandler().getSlots() != 54 || advanced.getInventoryHandler().getSlots() != 54
                || !machine.getGridLayout().equals(MachineGridLayout.MACHINE_FRAMEWORK)
                || !advanced.getGridLayout().equals(MachineGridLayout.ADVANCED_FRAMEWORK)) {
            helper.fail("Machine Framework should have 27 paired slots and Advanced Framework should have 54; got "
                    + machine.getModuleHandler().getSlots() + "/" + machine.getInventoryHandler().getSlots()
                    + " and " + advanced.getModuleHandler().getSlots() + "/" + advanced.getInventoryHandler().getSlots());
            return;
        }

        if (!machine.getDisplayName().getString().equals(ModBlocks.MACHINE_FRAMEWORK.get().getName().getString())
                || !advanced.getDisplayName().getString().equals(ModBlocks.ADVANCED_FRAMEWORK.get().getName().getString())) {
            helper.fail("Each machine tier should use its own translated block name in opened menus");
            return;
        }

        ResourceLocation defaultFrame = ResourceLocation.fromNamespaceAndPath(
                "praeteritum_futurum", "block/frame");
        ResourceLocation advancedFrame = ResourceLocation.fromNamespaceAndPath(
                "praeteritum_futurum", "block/advanced_framework_frame");
        if (!IoModuleItem.getGuiFrameTextureLocation(machine).equals(defaultFrame)
                || !IoModuleItem.getGuiFrameTextureLocation(advanced).equals(advancedFrame)) {
            helper.fail("I/O face controls should use the frame texture belonging to their machine tier");
            return;
        }
        for (RelativeSide side : RelativeSide.values()) {
            String sideName = side.name().toLowerCase(java.util.Locale.ROOT);
            ResourceLocation expectedMachineFace = ResourceLocation.fromNamespaceAndPath(
                    "praeteritum_futurum", "block/" + sideName);
            ResourceLocation expectedAdvancedFace = ResourceLocation.fromNamespaceAndPath(
                    "praeteritum_futurum", "block/advanced_framework_" + sideName);
            if (!IoModuleItem.getGuiFaceTextureLocation(machine, side).equals(expectedMachineFace)
                    || !IoModuleItem.getGuiFaceTextureLocation(advanced, side).equals(expectedAdvancedFace)) {
                helper.fail("I/O " + sideName + " face control should use the texture belonging to its machine tier");
                return;
            }
        }

        advanced.getModuleHandler().setStackInSlot(53, new ItemStack(ModItems.IO_MODULE.get()));
        advanced.getInventoryHandler().setStackInSlot(53, new ItemStack(Items.EMERALD));
        if (!advanced.getModuleHandler().getStackInSlot(53).is(ModItems.IO_MODULE.get())
                || !advanced.getInventoryHandler().getStackInSlot(53).is(Items.EMERALD)) {
            helper.fail("The last module position and its paired item slot should be usable");
            return;
        }

        advanced.getModuleHandler().setStackInSlot(27, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        advanced.getInventoryHandler().setStackInSlot(27, new ItemStack(Items.DIAMOND));
        if (!Arrays.stream(advanced.getAdjacentSlots(18)).anyMatch(slot -> slot == 27)
                || !Arrays.stream(advanced.getAdjacentSlots(27)).anyMatch(slot -> slot == 18)
                || !Arrays.stream(advanced.getAdjacentSlots(26)).anyMatch(slot -> slot == 35)) {
            helper.fail("Matching columns in rows 2 and 3 should be adjacent in the full 6×9 grid");
            return;
        }

        advanced.getModuleHandler().setStackInSlot(18, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ItemStack smeltingStack = new ItemStack(ModItems.SMELTING_MODULE.get());
        ProcessingModuleItem.setSlotMode(smeltingStack, GridDirection.UP, SmeltingModuleItem.SlotMode.INPUT,
                ModItems.SMELTING_MODULE.get().getModuleConfigKey());
        advanced.getModuleHandler().setStackInSlot(27, smeltingStack);
        List<ModuleFlowIndicator> flowIndicators = ModItems.SMELTING_MODULE.get()
                .getModuleFlowIndicators(smeltingStack, advanced, 27);
        if (flowIndicators.stream().noneMatch(indicator -> indicator.gridDirection() == GridDirection.UP)) {
            helper.fail("A processing module should resolve its inventory link across the row boundary");
            return;
        }

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(0, new ItemStack(ModItems.YOOL.get()));
        MachineConfigMenu configMenu = new MachineConfigMenu(1, player.getInventory(), advanced);
        if (configMenu.getGridSize() != 54 || configMenu.slots.size() < 90
                || !configMenu.slots.get(53).getItem().is(ModItems.IO_MODULE.get())
                || configMenu.slots.get(53).x != 152 || configMenu.slots.get(53).y != 108
                || configMenu.slots.get(54).y != 140
                || configMenu.slots.get(80).x != 152 || configMenu.slots.get(80).y != 176
                || configMenu.slots.get(81).y != 198 || configMenu.slots.get(89).x != 152) {
            helper.fail("Configuration menu should show global slot 53 in the full 6×9 grid");
            return;
        }

        MachineInfoMenu infoMenu = new MachineInfoMenu(2, player.getInventory(), advanced);
        if (infoMenu.getGridSize() != 54 || infoMenu.getGridMenuSlotIndex(53) != 53
                || infoMenu.getPlayerInventorySlotStart() != 54 || infoMenu.getPlayerInventorySlotEnd() != 90
                || infoMenu.slots.size() < 90
                || !infoMenu.slots.get(27).getItem().is(Items.DIAMOND)
                || !infoMenu.slots.get(53).getItem().is(Items.EMERALD)
                || infoMenu.slots.get(53).x != 152 || infoMenu.slots.get(53).y != 108
                || infoMenu.slots.get(54).y != 140
                || infoMenu.slots.get(80).x != 152 || infoMenu.slots.get(80).y != 176
                || infoMenu.slots.get(81).y != 198 || infoMenu.slots.get(89).x != 152) {
            helper.fail("Info menu should show all paired item slots together in the full 6×9 grid");
            return;
        }

        MachineConfigMenu tierOneConfigMenu = new MachineConfigMenu(3, player.getInventory(), machine);
        if (tierOneConfigMenu.getGridSize() != 27 || tierOneConfigMenu.slots.get(27).y != 84
                || tierOneConfigMenu.slots.get(53).y != 120 || tierOneConfigMenu.slots.get(54).y != 142) {
            helper.fail("Machine Framework configuration menu should retain its original player-inventory layout");
            return;
        }

        MachineInfoMenu tierOneInfoMenu = new MachineInfoMenu(3, player.getInventory(), machine);
        if (tierOneInfoMenu.getGridSize() != 27 || tierOneInfoMenu.getPlayerInventorySlotStart() != 27
                || tierOneInfoMenu.slots.get(26).y != 54 || tierOneInfoMenu.slots.get(27).y != 84
                || tierOneInfoMenu.slots.get(53).y != 120 || tierOneInfoMenu.slots.get(54).y != 142) {
            helper.fail("Machine Framework should retain its original 3×9 menu layout");
            return;
        }

        BlockEntity savedMachine = BlockEntity.loadStatic(advancedPos, level.getBlockState(advancedPos),
                advanced.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        if (!(savedMachine instanceof MachineFrameworkBlockEntity restoredAdvanced)
                || restoredAdvanced.getGridSize() != 54
                || !restoredAdvanced.getModuleHandler().getStackInSlot(53).is(ModItems.IO_MODULE.get())
                || !restoredAdvanced.getInventoryHandler().getStackInSlot(53).is(Items.EMERALD)
                || !restoredAdvanced.getModuleHandler().getStackInSlot(27).is(ModItems.SMELTING_MODULE.get())
                || !restoredAdvanced.getInventoryHandler().getStackInSlot(27).is(Items.DIAMOND)) {
            helper.fail("Saving and reloading Advanced Framework should preserve tier, modules, and paired items");
            return;
        }

        helper.succeed();
    }

    /** Checks upgrading a saved Machine Framework preserves its configuration and inventory after placement.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void advancedFrameworkRecipePreservesMachineContents(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos sourcePos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(sourcePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(sourcePos) instanceof MachineFrameworkBlockEntity sourceMachine)) {
            helper.fail("Machine Framework should create its block entity before crafting");
            return;
        }

        ItemStack configuredModule = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(configuredModule, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        sourceMachine.getModuleHandler().setStackInSlot(0, configuredModule);
        sourceMachine.getModuleHandler().setStackInSlot(26, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        sourceMachine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        sourceMachine.getInventoryHandler().setStackInSlot(26, new ItemStack(Items.COBBLESTONE, 12));

        ItemStack machineItem = new ItemStack(ModItems.MACHINE_FRAMEWORK_ITEM.get());
        sourceMachine.saveToItem(machineItem, level.registryAccess());
        CustomData expectedData = machineItem.get(DataComponents.BLOCK_ENTITY_DATA);
        if (expectedData == null) {
            helper.fail("A saved Machine Framework item should contain its block-entity data");
            return;
        }

        CraftingInput input = CraftingInput.of(3, 3, List.of(
                machineItem, new ItemStack(ModItems.STRANGE_ARTIFACT.get()), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        ItemStack advancedItem = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
        CustomData craftedData = advancedItem.get(DataComponents.BLOCK_ENTITY_DATA);
        if (!advancedItem.is(ModItems.ADVANCED_FRAMEWORK_ITEM.get())
                || craftedData == null || !craftedData.copyTag().equals(expectedData.copyTag())) {
            helper.fail("Crafting the Advanced Framework should preserve the source machine's saved data");
            return;
        }
        if (!MachineFrameworkItemTooltip.hasSavedContents(advancedItem)) {
            helper.fail("An Advanced Framework item with saved machine data should show the contents-saved tooltip");
            return;
        }

        BlockPos supportPos = helper.absolutePos(new BlockPos(4, 1, 1));
        BlockPos placementPos = supportPos.above();
        level.setBlock(supportPos, Blocks.STONE.defaultBlockState(), 3);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, advancedItem);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(supportPos), Direction.UP, supportPos, false);
        InteractionResult placementResult = ((BlockItem) ModBlocks.ADVANCED_FRAMEWORK.get().asItem()).useOn(
                new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        if (!placementResult.consumesAction()
                || !(level.getBlockEntity(placementPos) instanceof MachineFrameworkBlockEntity restoredMachine)
                || restoredMachine.getGridSize() != MachineGridLayout.ADVANCED_FRAMEWORK.slotCount()) {
            helper.fail("The crafted Advanced Framework item should place as a 54-slot machine", placementPos);
            return;
        }

        if (restoredMachine.getModuleHandler().getSlots() != MachineGridLayout.ADVANCED_FRAMEWORK.slotCount()
                || restoredMachine.getInventoryHandler().getSlots() != MachineGridLayout.ADVANCED_FRAMEWORK.slotCount()) {
            helper.fail("Crafting from a tier-1 machine item should preserve all 54 Advanced Framework handler slots",
                    placementPos);
            return;
        }

        MachineInfoMenu restoredInfoMenu = new MachineInfoMenu(4, player.getInventory(), restoredMachine);
        if (restoredInfoMenu.getGridSize() != MachineGridLayout.ADVANCED_FRAMEWORK.slotCount()
                || restoredInfoMenu.slots.size() < 90
                || !restoredInfoMenu.slots.get(53).getItem().isEmpty()) {
            helper.fail("The restored Advanced Framework info menu should expose the final grid slot", placementPos);
            return;
        }

        ItemStack restoredConfiguredModule = restoredMachine.getModuleHandler().getStackInSlot(0);
        if (!restoredConfiguredModule.is(ModItems.IO_MODULE.get())
                || ModItems.IO_MODULE.get().getFaceModes(restoredConfiguredModule).get(RelativeSide.FRONT)
                != IoModuleItem.FaceMode.INPUT
                || !restoredMachine.getModuleHandler().getStackInSlot(26).is(ModItems.INVENTORY_MODULE.get())
                || restoredMachine.getInventoryHandler().getStackInSlot(0).getCount() != 3
                || !restoredMachine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                || restoredMachine.getInventoryHandler().getStackInSlot(26).getCount() != 12
                || !restoredMachine.getInventoryHandler().getStackInSlot(26).is(Items.COBBLESTONE)) {
            helper.fail("The placed Advanced Framework should restore configured modules and paired items",
                    placementPos);
            return;
        }
        helper.succeed();
    }

}