package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.forester.ForesterTreeDefinition;
import com.thextrunner.praeteritum_futurum.api.forester.ForesterTreeRegistry;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.forester.ForesterHarvestEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ForesterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** GameTests for Forester links, tree recognition, harvesting limits, and output delivery. */
@PrefixGameTestTemplate(false)
public class ForesterModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int FORESTER_SLOT = 13;

    /** Creates the Forester Module GameTest suite. */
    public ForesterModuleGameTests() {
    }

    /** Checks Forester is a logistics module and advertises its supported redstone-control sources.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterIsLogisticsOnlyAndSupportsRedstoneSourceBadges(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack stack = new ItemStack(forester);
        machine.getModuleHandler().setStackInSlot(FORESTER_SLOT, stack);
        GridDirection sourceDirection = GridDirection.LEFT;
        int sourceSlot = sourceDirection.getAdjacentSlotIndex(FORESTER_SLOT);
        machine.getModuleHandler().setStackInSlot(sourceSlot, new ItemStack(ModItems.IO_MODULE.get()));

        if (!stack.is(ModTags.Items.LOGISTICS_MODULES)
                || stack.is(ModTags.Items.PROCESSING_MODULES)) {
            helper.fail("Forester should be categorized only as a logistics module");
            return;
        }
        if (!forester.supportsRedstoneControlSourceSelection()
                || !forester.isRedstoneControlSource(machine, FORESTER_SLOT, sourceDirection)) {
            helper.fail("Forester should show redstone source badges for adjacent I/O modules");
            return;
        }

        forester.toggleRedstoneControlSource(stack, machine, FORESTER_SLOT, sourceDirection);
        if (forester.isRedstoneControlSourceEnabled(stack, sourceDirection)) {
            helper.fail("The Forester redstone source badge should toggle its selected source");
            return;
        }
        helper.succeed();
    }

    /** Checks Forester module data round-trips through machine save and load without duplicate channels.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterChannelsAreSavedAndRestoredOnceAsLogisticsModule(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        machine.getModuleHandler().setStackInSlot(FORESTER_SLOT, new ItemStack(forester));
        machine.setModuleData(FORESTER_SLOT, 0, 20);
        machine.setModuleData(FORESTER_SLOT, 5, 7);
        ItemStack extracted = machine.getModuleHandler().extractItem(FORESTER_SLOT, 1, false);
        var savedData = extracted.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (savedData == null || !savedData.copyTag().contains("ModuleChannels")) {
            helper.fail("Forester grid channels should be saved when the Logistics module is extracted");
            return;
        }

        machine.getModuleHandler().setStackInSlot(FORESTER_SLOT, extracted);
        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, extracted);
        if (machine.getModuleData(FORESTER_SLOT, 0) != 20
                || machine.getModuleData(FORESTER_SLOT, 5) != 7) {
            helper.fail("Forester should restore every saved grid channel after installation");
            return;
        }

        var restoredData = extracted.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (restoredData != null && restoredData.copyTag().contains("ModuleChannels")) {
            helper.fail("Forester should consume the saved channel snapshot after restoring it");
            return;
        }

        machine.setModuleData(FORESTER_SLOT, 0, 0);
        machine.setModuleData(FORESTER_SLOT, 5, 11);
        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, extracted);
        if (machine.getModuleData(FORESTER_SLOT, 5) != 11) {
            helper.fail("A consumed channel snapshot must not overwrite live module state on later ticks");
            return;
        }
        helper.succeed();
    }

    /** Checks Forester exposes per-direction input and output link modes.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterExposesConfigurableInputAndOutputModes(GameTestHelper helper) {
        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ProcessingMode[] modes = forester.getSupportedModes();
        if (modes.length != 3 || modes[0] != ForesterModuleItem.SlotMode.DISABLED
                || modes[1].getRole() != ProcessingMode.Role.INPUT
                || modes[2] != ForesterModuleItem.SlotMode.OUTPUT
                || forester.getMaxInputs() != 2 || forester.getMaxOutputs() != 2
                || !forester.isAdjacentModuleAllowed(ForesterModuleItem.AdjacentModuleType.IO)
                || !forester.isAdjacentModuleAllowed(ForesterModuleItem.AdjacentModuleType.INVENTORY)) {
            helper.fail("Forester should expose disabled, input, and output modes with two input/output links");
            return;
        }

        ItemStack stack = new ItemStack(forester);
        ProcessingModuleItem.setSlotMode(stack, GridDirection.LEFT, ForesterModuleItem.SlotMode.INPUT,
                forester.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(stack, GridDirection.RIGHT, ForesterModuleItem.SlotMode.OUTPUT,
                forester.getModuleConfigKey());
        if (forester.getSlotModes(stack).get(GridDirection.LEFT) != ForesterModuleItem.SlotMode.INPUT
                || forester.getSlotModes(stack).get(GridDirection.RIGHT) != ForesterModuleItem.SlotMode.OUTPUT) {
            helper.fail("Forester should persist configured input and output directions");
            return;
        }
        helper.succeed();
    }

    /** Checks Forester link modes are cleared when the adjacent module type is incompatible.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterModesMatchAdjacentModuleTypes(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack stack = new ItemStack(forester);
        machine.getModuleHandler().setStackInSlot(FORESTER_SLOT, stack);
        int inventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(FORESTER_SLOT);
        int ioSlot = GridDirection.RIGHT.getAdjacentSlotIndex(FORESTER_SLOT);
        machine.getModuleHandler().setStackInSlot(inventorySlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));

        forester.toggleDirectionMode(stack, GridDirection.LEFT, machine, FORESTER_SLOT, false);
        if (forester.getSlotModes(stack).get(GridDirection.LEFT) != ForesterModuleItem.SlotMode.OUTPUT) {
            helper.fail("Forester should offer OUTPUT, not INPUT, for an adjacent Inventory Module");
            return;
        }
        forester.toggleDirectionMode(stack, GridDirection.LEFT, machine, FORESTER_SLOT, false);
        if (forester.getSlotModes(stack).get(GridDirection.LEFT) != ForesterModuleItem.SlotMode.DISABLED) {
            helper.fail("Forester should allow disabling an Inventory Module output link");
            return;
        }

        forester.toggleDirectionMode(stack, GridDirection.RIGHT, machine, FORESTER_SLOT, false);
        if (forester.getSlotModes(stack).get(GridDirection.RIGHT) != ForesterModuleItem.SlotMode.INPUT) {
            helper.fail("Forester should offer INPUT for an adjacent I/O Module");
            return;
        }

        ProcessingModuleItem.setSlotMode(stack, GridDirection.LEFT, ForesterModuleItem.SlotMode.INPUT,
                forester.getModuleConfigKey());
        forester.validateDirectionConfig(stack, machine, FORESTER_SLOT);
        if (forester.getSlotModes(stack).get(GridDirection.LEFT) != ForesterModuleItem.SlotMode.DISABLED) {
            helper.fail("Forester should clear a saved INPUT mode on an Inventory Module");
            return;
        }
        helper.succeed();
    }

    /** Checks Forester harvests through the configured open faces of an adjacent I/O Module.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterHarvestsThroughOpenIoFaces(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack stack = configureForester(machine, forester, true);
        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(
                GridDirection.UP.getAdjacentSlotIndex(FORESTER_SLOT));
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        BlockPos root = getInputTarget(machine, helper);
        placeSimpleOakTree(helper, root);

        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, stack);
        if (!helper.getLevel().getBlockState(root).isAir()) {
            helper.fail("Forester should harvest through an enabled OPEN IO face as well as an INPUT face");
            return;
        }
        helper.succeed();
    }

    /** Checks Forester does not pull candidate logs from unconfigured input directions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterUsesOnlyConfiguredInputDirections(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack stack = configureForester(machine, forester, true);
        BlockPos root = getInputTarget(machine, helper);
        placeSimpleOakTree(helper, root);

        ProcessingModuleItem.setSlotMode(stack, GridDirection.UP, ForesterModuleItem.SlotMode.DISABLED,
                forester.getModuleConfigKey());
        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, stack);
        if (!helper.getLevel().getBlockState(root).is(Blocks.OAK_LOG)) {
            helper.fail("Forester should ignore an IO module when its direction is disabled");
            return;
        }

        ProcessingModuleItem.setSlotMode(stack, GridDirection.UP, ForesterModuleItem.SlotMode.INPUT,
                forester.getModuleConfigKey());
        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, stack);
        if (!helper.getLevel().getBlockState(root).isAir()) {
            helper.fail("Forester should harvest through an enabled input IO direction");
            return;
        }
        helper.succeed();
    }

    /** Checks registered recognition handles the generated dark-oak tree shape variants.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 200)
    public static void foresterHarvestsGeneratedDarkOakVariants(GameTestHelper helper) {
        ServerLevel level = (ServerLevel) helper.getLevel();
        BlockPos root = helper.absolutePos(new BlockPos(8, 120, 8));
        var feature = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(TreeFeatures.DARK_OAK).value();
        var generator = level.getChunkSource().getGenerator();

        for (long seed = 0; seed < 64; seed++) {
            for (int x = 0; x < 2; x++) {
                for (int z = 0; z < 2; z++) {
                    level.setBlock(root.offset(x, -1, z), Blocks.DIRT.defaultBlockState(), 3);
                }
            }

            if (!feature.place(level, generator, RandomSource.create(seed), root)) {
                helper.fail("Vanilla dark oak feature should generate for seed " + seed);
                return;
            }
            ItemStackHandler outputBuffer = new ItemStackHandler(ForesterHarvestEngine.OUTPUT_BUFFER_SIZE);
            if (!ForesterHarvestEngine.harvestTree(level, root, outputBuffer)) {
                helper.fail("Forester should recognize generated vanilla dark oak variant for seed " + seed);
                return;
            }
        }
        helper.succeed();
    }

    /** Checks Forester recognizes a mangrove trunk supported by its root blocks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterHarvestsMangroveTrunkSupportedByRoots(GameTestHelper helper) {
        BlockPos root = helper.absolutePos(new BlockPos(8, 120, 8));
        BlockPos unrelatedMossCarpet = root.west();
        helper.getLevel().setBlock(unrelatedMossCarpet.below(), Blocks.DIRT.defaultBlockState(), 3);
        helper.getLevel().setBlock(unrelatedMossCarpet, Blocks.MOSS_CARPET.defaultBlockState(), 3);
        for (var rootSupport : List.of(Blocks.MANGROVE_ROOTS, Blocks.MUDDY_MANGROVE_ROOTS)) {
            helper.getLevel().setBlock(root.below(), rootSupport.defaultBlockState(), 3);
            helper.getLevel().setBlock(root.below(2), Blocks.MUD.defaultBlockState(), 3);
            helper.getLevel().setBlock(root.below().north(), Blocks.MANGROVE_ROOTS.defaultBlockState(), 3);
            helper.getLevel().setBlock(root.below().north().below(),
                    Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState(), 3);
            BlockPos mossCarpet = root.north();
            helper.getLevel().setBlock(mossCarpet, Blocks.MOSS_CARPET.defaultBlockState(), 3);
            for (int height = 0; height < 3; height++) {
                helper.getLevel().setBlock(root.above(height), Blocks.MANGROVE_LOG.defaultBlockState(), 3);
            }
            helper.getLevel().setBlock(root.above(4), Blocks.MANGROVE_LEAVES.defaultBlockState(), 3);
            helper.getLevel().setBlock(root.above(3), Blocks.MANGROVE_PROPAGULE.defaultBlockState()
                    .setValue(MangrovePropaguleBlock.HANGING, true)
                    .setValue(MangrovePropaguleBlock.AGE, MangrovePropaguleBlock.MAX_AGE), 3);
            for (Direction direction : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST)) {
                helper.getLevel().setBlock(root.above(2).relative(direction),
                        Blocks.MANGROVE_LEAVES.defaultBlockState(), 3);
            }

            ItemStackHandler outputBuffer = new ItemStackHandler(ForesterHarvestEngine.OUTPUT_BUFFER_SIZE);
            if (!ForesterHarvestEngine.harvestTree((ServerLevel) helper.getLevel(), root, outputBuffer)) {
                helper.fail("Forester should recognize a mangrove trunk supported by " + rootSupport);
                return;
            }
            int expectedMangroveRoots = 1 + (rootSupport == Blocks.MANGROVE_ROOTS ? 1 : 0);
            int expectedMuddyRoots = 1 + (rootSupport == Blocks.MUDDY_MANGROVE_ROOTS ? 1 : 0);
            if (!helper.getLevel().getBlockState(root.below()).isAir()
                    || !helper.getLevel().getBlockState(root.below().north()).isAir()
                    || !helper.getLevel().getBlockState(root.below().north().below()).isAir()
                    || !helper.getLevel().getBlockState(mossCarpet).isAir()
                    || !helper.getLevel().getBlockState(unrelatedMossCarpet).is(Blocks.MOSS_CARPET)
                    || countItem(outputBuffer, Blocks.MANGROVE_ROOTS.asItem()) != expectedMangroveRoots
                    || countItem(outputBuffer, Blocks.MUDDY_MANGROVE_ROOTS.asItem()) != expectedMuddyRoots
                    || countItem(outputBuffer, Items.MOSS_CARPET) != 1
                    || countItem(outputBuffer, Items.MANGROVE_PROPAGULE) != 1) {
                helper.fail("Forester should queue and remove mangrove roots, supported moss carpet, and a mature hanging propagule");
                return;
            }
            if (!helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(root).inflate(5)).isEmpty()) {
                helper.fail("Forester should queue the hanging propagule instead of dropping it into the world");
                return;
            }
        }
        helper.succeed();
    }

    /** Checks harvesting an azalea tree removes its leaves instead of leaving a canopy behind.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 200)
    public static void foresterHarvestsAzaleaCanopiesWithoutLeavingLeaves(GameTestHelper helper) {
        ServerLevel level = (ServerLevel) helper.getLevel();
        BlockPos root = helper.absolutePos(new BlockPos(8, 120, 8));
        var feature = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(TreeFeatures.AZALEA_TREE).value();
        var generator = level.getChunkSource().getGenerator();

        for (long seed = 0; seed < 16; seed++) {
            level.setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 3);
            if (!feature.place(level, generator, RandomSource.create(seed), root)) {
                helper.fail("Vanilla azalea tree feature should generate for seed " + seed);
                return;
            }

            ItemStackHandler outputBuffer = new ItemStackHandler(ForesterHarvestEngine.OUTPUT_BUFFER_SIZE);
            if (!ForesterHarvestEngine.harvestTree(level, root, outputBuffer)) {
                helper.fail("Forester should recognize generated vanilla azalea tree for seed " + seed);
                return;
            }

            for (int x = -12; x <= 12; x++) {
                for (int y = -1; y <= 32; y++) {
                    for (int z = -12; z <= 12; z++) {
                        BlockPos leafPos = root.offset(x, y, z);
                        BlockState leafState = level.getBlockState(leafPos);
                        if (leafState.is(BlockTags.LEAVES)) {
                            helper.fail("Forester left azalea leaves " + leafState + " at "
                                    + leafPos.subtract(root) + " for seed " + seed);
                            return;
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    /** Checks ordinary tree harvesting clears recognized logs and queues their drops for delivery.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterHarvestsAndQueuesOrdinaryTreeDrops(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack foresterStack = configureForester(machine, forester, true);
        int outputSlot = GridDirection.DOWN.getAdjacentSlotIndex(FORESTER_SLOT);
        BlockPos root = getInputTarget(machine, helper);
        BlockPos[] logs = {root, root.above(), root.above(2)};
        BlockPos[] leaves = {
                root.above(3), root.above(2).north(), root.above(2).south(),
                root.above(2).east(), root.above(2).west()
        };
        placeSimpleOakTree(helper, root);
        BlockPos unrelatedStone = root.relative(Direction.EAST, 3);
        helper.getLevel().setBlock(unrelatedStone, Blocks.STONE.defaultBlockState(), 3);

        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, foresterStack);

        ItemStack installedStack = machine.getModuleHandler().getStackInSlot(FORESTER_SLOT);
        ItemStackHandler queuedDrops = ForesterModuleItem.loadOutputBuffer(
                installedStack, helper.getLevel().registryAccess());
        int queuedLogs = countItem(queuedDrops, Items.OAK_LOG);
        boolean queuedLeafBlocks = containsItem(queuedDrops, Items.OAK_LEAVES);
        if (queuedLogs != logs.length || queuedLeafBlocks
                || !helper.getLevel().getBlockState(unrelatedStone).is(Blocks.STONE)) {
            helper.fail("Forester should remove the connected tree, queue log and ordinary leaf loot, and leave unrelated blocks alone");
            return;
        }
        for (BlockPos treeBlock : logs) {
            if (!helper.getLevel().getBlockState(treeBlock).isAir()) {
                helper.fail("Forester should harvest every connected log block");
                return;
            }
        }
        for (BlockPos treeBlock : leaves) {
            if (!helper.getLevel().getBlockState(treeBlock).isAir()) {
                helper.fail("Forester should harvest leaves connected to the selected tree");
                return;
            }
        }

        ItemStack serialized = ItemStack.parseOptional(helper.getLevel().registryAccess(),
                (net.minecraft.nbt.CompoundTag) installedStack.save(helper.getLevel().registryAccess()));
        if (serialized.isEmpty() || countItem(ForesterModuleItem.loadOutputBuffer(
                serialized, helper.getLevel().registryAccess()), Items.OAK_LOG) != logs.length) {
            helper.fail("Queued tree drops should persist when the Forester module stack is serialized");
            return;
        }
        var blueprintData = forester.getBlueprintData(installedStack);
        if (blueprintData != null && blueprintData.contains("ForesterOutputBuffer")) {
            helper.fail("Blueprint data should not copy a Forester's pending tree drops");
            return;
        }

        forester.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, installedStack);
        ItemStack outputStack = machine.getInventoryHandler().getStackInSlot(outputSlot);
        ItemStackHandler remainingBuffer = ForesterModuleItem.loadOutputBuffer(
                machine.getModuleHandler().getStackInSlot(FORESTER_SLOT), helper.getLevel().registryAccess());
        if (!outputStack.is(Items.OAK_LOG) || outputStack.getCount() != logs.length
                || countItem(remainingBuffer, Items.OAK_LOG) != 0) {
            helper.fail("Forester should deliver all queued logs and retain only other drops that do not fit");
            return;
        }
        helper.succeed();
    }

    /** Checks the Forester leaves a nearby player-built wooden structure untouched.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterLeavesPlayerPlacedWoodenBuildUntouched(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack foresterStack = configureForester(machine, forester, true);
        BlockPos root = getInputTarget(machine, helper);
        BlockPos[] logs = {root, root.above(), root.above(2)};
        BlockPos[] leaves = {
                root.above(3), root.above(2).north(), root.above(2).south(),
                root.above(2).east(), root.above(2).west()
        };
        helper.getLevel().setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 3);
        for (BlockPos log : logs) helper.getLevel().setBlock(log, Blocks.OAK_LOG.defaultBlockState(), 3);
        BlockState placedLeaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (BlockPos leaf : leaves) helper.getLevel().setBlock(leaf, placedLeaves, 3);

        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, foresterStack);

        for (BlockPos buildBlock : logs) {
            if (!helper.getLevel().getBlockState(buildBlock).is(Blocks.OAK_LOG)) {
                helper.fail("Forester must not harvest a build made from logs and player-placed leaves");
                return;
            }
        }
        for (BlockPos buildBlock : leaves) {
            if (!helper.getLevel().getBlockState(buildBlock).is(Blocks.OAK_LEAVES)) {
                helper.fail("Forester must not harvest player-placed leaves");
                return;
            }
        }
        helper.succeed();
    }

    /** Checks candidates exceeding configured vertical or horizontal scan bounds are rejected.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterRefusesTreeComponentsBeyondScanBounds(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack foresterStack = configureForester(machine, forester, true);
        BlockPos root = getInputTarget(machine, helper);
        helper.getLevel().setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 3);
        List<BlockPos> logs = new ArrayList<>();
        for (int height = 0; height < 3; height++) {
            BlockPos log = root.above(height);
            logs.add(log);
            helper.getLevel().setBlock(log, Blocks.OAK_LOG.defaultBlockState(), 3);
        }
        for (int distance = 1; distance <= 13; distance++) {
            BlockPos log = root.above(2).relative(Direction.EAST, distance);
            logs.add(log);
            helper.getLevel().setBlock(log, Blocks.OAK_LOG.defaultBlockState(), 3);
        }
        helper.getLevel().setBlock(root.above(3), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        for (Direction direction : List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST)) {
            helper.getLevel().setBlock(root.above(2).relative(direction), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        }

        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, foresterStack);

        for (BlockPos log : logs) {
            if (!helper.getLevel().getBlockState(log).is(Blocks.OAK_LOG)) {
                helper.fail("Forester must leave an oversized connected structure untouched instead of cutting part of it");
                return;
            }
        }
        helper.succeed();
    }

    /** Checks tree recognition follows an acacia trunk whose logs bend away from its base.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterHarvestsBentAcaciaTree(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack foresterStack = configureForester(machine, forester, true);
        BlockPos root = getInputTarget(machine, helper);
        helper.getLevel().setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 3);

        BlockPos[] logs = {
                root, root.above().east(), root.above(2).east(), root.above(3).east(), root.above(4).east()
        };
        BlockPos canopy = root.above(4).east();
        BlockPos[] leaves = {
                canopy.above(), canopy.north(), canopy.south(), canopy.east(), canopy.west()
        };
        for (BlockPos log : logs) helper.getLevel().setBlock(log, Blocks.ACACIA_LOG.defaultBlockState(), 3);
        for (BlockPos leaf : leaves) helper.getLevel().setBlock(leaf, Blocks.ACACIA_LEAVES.defaultBlockState(), 3);

        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, foresterStack);

        if (!helper.getLevel().getBlockState(root).isAir()) {
            helper.fail("Forester should recognize and harvest an acacia tree with a bent trunk");
            return;
        }
        for (BlockPos log : logs) {
            if (!helper.getLevel().getBlockState(log).isAir()) {
                helper.fail("Forester should harvest every log in a recognized bent acacia trunk");
                return;
            }
        }
        ItemStackHandler queuedDrops = ForesterModuleItem.loadOutputBuffer(
                machine.getModuleHandler().getStackInSlot(FORESTER_SLOT), helper.getLevel().registryAccess());
        if (countItem(queuedDrops, Items.ACACIA_LOG) != logs.length) {
            helper.fail("Forester should queue ordinary acacia log drops");
            return;
        }
        helper.succeed();
    }

    /** Checks an added tree definition is used for recognition and harvesting.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterUsesRegisteredTreeDefinition(GameTestHelper helper) {
        ResourceLocation definitionId = ResourceLocation.fromNamespaceAndPath(
                TEST_NAMESPACE, "gametest_custom_tree");
        ForesterTreeDefinition definition = new ForesterTreeDefinition() {
            /** Treats crimson stems as logs in this test-only tree definition. */
            @Override
            public boolean isLog(BlockState state) {
                return state.is(Blocks.CRIMSON_STEM);
            }

            /** Treats warped wart blocks as leaves for the registered-shape test. */
            @Override
            public boolean isLeaf(BlockState state) {
                return state.is(Blocks.WARPED_WART_BLOCK);
            }

            /** Treats crimson roots as additional harvestable parts of this fixture tree. */
            @Override
            public boolean isAdditionalTreePart(BlockState state) {
                return state.is(Blocks.CRIMSON_ROOTS);
            }

            /** Accepts only the fixture's single-log, single-leaf shape. */
            @Override
            public boolean matchesTree(ServerLevel level, BlockPos inputLog,
                                       Set<BlockPos> logs, Set<BlockPos> leaves) {
                return logs.size() == 1 && logs.contains(inputLog) && leaves.size() == 1;
            }
        };
        ForesterTreeRegistry.register(definitionId, definition);

        BlockPos root = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos leaf = root.east();
        BlockPos treePart = leaf.above();
        helper.getLevel().setBlock(root, Blocks.CRIMSON_STEM.defaultBlockState(), 3);
        helper.getLevel().setBlock(leaf, Blocks.WARPED_WART_BLOCK.defaultBlockState(), 3);
        helper.getLevel().setBlock(treePart, Blocks.CRIMSON_ROOTS.defaultBlockState(), 3);
        ItemStackHandler outputBuffer = new ItemStackHandler(ForesterHarvestEngine.OUTPUT_BUFFER_SIZE);

        boolean harvested = ForesterHarvestEngine.harvestTree(
                (ServerLevel) helper.getLevel(), root, outputBuffer);
        if (!harvested || !helper.getLevel().getBlockState(root).isAir()
                || !helper.getLevel().getBlockState(leaf).isAir()
                || !helper.getLevel().getBlockState(treePart).isAir()
                || countItem(outputBuffer, Blocks.CRIMSON_ROOTS.asItem()) != 1) {
            helper.fail("Forester should use registered definitions for modded tree shapes and parts");
            return;
        }
        helper.succeed();
    }

    /** Checks registered tree definitions cannot exceed the hard leaf-search radius limit.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterTreeDefinitionsEnforceLeafSearchRadiusLimit(GameTestHelper helper) {
        ForesterTreeDefinition definition = new ForesterTreeDefinition() {
            /** Uses crimson stem as the test log block. */
            @Override
            public boolean isLog(BlockState state) {
                return state.is(Blocks.CRIMSON_STEM);
            }

            /** Uses warped wart block as the test leaf block. */
            @Override
            public boolean isLeaf(BlockState state) {
                return state.is(Blocks.WARPED_WART_BLOCK);
            }

            /** Accepts any discovered shape so registration validation is the behavior under test. */
            @Override
            public boolean matchesTree(ServerLevel level, BlockPos inputLog,
                                       Set<BlockPos> logs, Set<BlockPos> leaves) {
                return true;
            }

            /** Requests a radius one above the registry's hard maximum to exercise rejection. */
            @Override
            public int maximumLeafSearchRadius() {
                return ForesterTreeRegistry.HARD_MAX_LEAF_SEARCH_RADIUS + 1;
            }
        };

        try {
            ForesterTreeRegistry.register(ResourceLocation.fromNamespaceAndPath(
                    TEST_NAMESPACE, "gametest_oversized_leaf_search"), definition);
            helper.fail("Forester should reject definitions whose leaf search radius exceeds its hard cap");
            return;
        } catch (IllegalArgumentException expected) {
            helper.succeed();
        }
    }

    /** Checks Forester does not harvest a tree until a compatible output inventory is linked.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterRequiresAnOutputInventoryBeforeHarvesting(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack foresterStack = configureForester(machine, forester, false);
        BlockPos root = getInputTarget(machine, helper);
        placeSimpleOakTree(helper, root);

        forester.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FORESTER_SLOT, foresterStack);

        if (!helper.getLevel().getBlockState(root).is(Blocks.OAK_LOG)) {
            helper.fail("Forester should leave a target tree untouched when no output inventory is configured");
            return;
        }
        helper.succeed();
    }

    /** Checks an occupied output queue prevents Forester from starting another harvest.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterDoesNotHarvestWhenItsQueueIsOccupied(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos root = getInputTarget(machine, helper);
        placeSimpleOakTree(helper, root);
        ItemStackHandler fullBuffer = new ItemStackHandler(ForesterModuleItem.OUTPUT_BUFFER_SIZE);
        for (int slot = 0; slot < fullBuffer.getSlots(); slot++) {
            fullBuffer.setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
        }

        boolean harvested = ForesterHarvestEngine.harvestTree(
                (net.minecraft.server.level.ServerLevel) helper.getLevel(), root, fullBuffer);
        if (harvested || !helper.getLevel().getBlockState(root).is(Blocks.OAK_LOG)) {
            helper.fail("Forester should not remove a tree while its output queue already contains items");
            return;
        }
        helper.succeed();
    }

    /** Places the Machine Framework fixture at a stable template-relative position.
     *
     * @param helper GameTest fixture and assertion context
     * @return created machine, or {@code null} after recording a failure if creation fails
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

    /** Installs a Forester, its front-side input I/O, and optionally its linked output inventory.
     *
     * @param machine machine receiving the module and links
     * @param forester Forester item implementation to configure
     * @param withOutputInventory whether to link an Inventory Module in the output direction
     * @return configured Forester stack installed in the machine
     */
    private static ItemStack configureForester(MachineFrameworkBlockEntity machine,
                                               ForesterModuleItem forester, boolean withOutputInventory) {
        ItemStack foresterStack = new ItemStack(forester);
        int outputSlot = GridDirection.DOWN.getAdjacentSlotIndex(FORESTER_SLOT);
        ProcessingModuleItem.setSlotMode(foresterStack, GridDirection.UP, ForesterModuleItem.SlotMode.INPUT,
                forester.getModuleConfigKey());
        if (withOutputInventory) {
            ProcessingModuleItem.setSlotMode(foresterStack, GridDirection.DOWN, ForesterModuleItem.SlotMode.OUTPUT,
                    forester.getModuleConfigKey());
            machine.getModuleHandler().setStackInSlot(outputSlot,
                    new ItemStack(ModItems.INVENTORY_MODULE.get()));
        }
        machine.getModuleHandler().setStackInSlot(FORESTER_SLOT, foresterStack);

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(GridDirection.UP.getAdjacentSlotIndex(FORESTER_SLOT), ioStack);
        return foresterStack;
    }

    /** Resolves the world block in front of the machine's current facing.
     *
     * @param machine machine whose facing determines the input target
     * @param helper GameTest access to the machine's placed block state
     * @return adjacent front-side block position
     */
    private static BlockPos getInputTarget(MachineFrameworkBlockEntity machine, GameTestHelper helper) {
        Direction facing = helper.getLevel().getBlockState(machine.getBlockPos())
                .getValue(MachineFrameworkBlock.FACING);
        return machine.getBlockPos().relative(facing);
    }

    /** Builds the compact oak-tree shape used by Forester harvest tests.
     *
     * @param helper GameTest access to the world
     * @param root base log position of the tree
     */
    private static void placeSimpleOakTree(GameTestHelper helper, BlockPos root) {
        helper.getLevel().setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 3);
        for (int height = 0; height < 3; height++) {
            helper.getLevel().setBlock(root.above(height), Blocks.OAK_LOG.defaultBlockState(), 3);
        }
        helper.getLevel().setBlock(root.above(3), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        for (Direction direction : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
            helper.getLevel().setBlock(root.above(2).relative(direction), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        }
    }

    /** Totals matching items across all slots in a handler.
     *
     * @param handler inventory to inspect
     * @param item item type to count
     * @return total matching stack count
     */
    private static int countItem(ItemStackHandler handler, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    /** Checks whether any handler slot contains the requested item.
     *
     * @param handler inventory to inspect
     * @param item item type to find
     * @return whether at least one slot contains the item
     */
    private static boolean containsItem(ItemStackHandler handler, net.minecraft.world.item.Item item) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (handler.getStackInSlot(slot).is(item)) return true;
        }
        return false;
    }

}