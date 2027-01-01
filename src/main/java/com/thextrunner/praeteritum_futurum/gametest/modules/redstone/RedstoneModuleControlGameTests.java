package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.JukeboxModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.SmeltingModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for module redstone-control policies, indicators, pulse tracking, and overlay bounds. */
@PrefixGameTestTemplate(false)
public class RedstoneModuleControlGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the Redstone Module control GameTest suite. */
    public RedstoneModuleControlGameTests() {
    }

    /** Checks Redstone Module tags and signal indicators agree with the configured control mode.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void redstoneControlTagAndSignalIndicatorMatchModuleMode(GameTestHelper helper) {
        Item[] modules = {
                ModItems.INVENTORY_MODULE.get(), ModItems.IO_MODULE.get(), ModItems.FILTER_MODULE.get(),
                ModItems.SMELTING_MODULE.get(), ModItems.BLAST_MODULE.get(), ModItems.SMOKER_MODULE.get(),
                ModItems.STONECUTTER_MODULE.get(), ModItems.CRAFTER_MODULE.get(), ModItems.COMPOSTER_MODULE.get(), ModItems.GRINDSTONE_MODULE.get(),
                ModItems.CARTOGRAPHY_MODULE.get(), ModItems.ANVIL_MODULE.get(), ModItems.BREWING_MODULE.get(),
                ModItems.EJECTION_MODULE.get(), ModItems.BLOCK_MANIPULATOR_MODULE.get(),
                ModItems.FEEDER_MODULE.get(), ModItems.APIARY_MODULE.get(), ModItems.FORESTER_MODULE.get(),
                ModItems.GRINDER_MODULE.get(),
                ModItems.JUKEBOX_MODULE.get(), ModItems.REDSTONE_MODULE.get()
        };

        for (Item item : modules) {
            if (!(item instanceof BaseModuleItem module)) {
                helper.fail("Every registered module should use the shared module item base");
                return;
            }

            ItemStack stack = new ItemStack(item);
            boolean hasCapability = item instanceof IModuleRedstoneControl;
            if (module.supportsRedstoneControl() != hasCapability
                    || stack.is(ModTags.Items.REDSTONE_CONTROL_MODULES) != hasCapability) {
                helper.fail(item + " should be tagged exactly when it implements redstone control");
                return;
            }
            if (module.supportsRedstoneControl() != module.supportsRedstoneControlSourceSelection()) {
                helper.fail(item + " should expose redstone source badges exactly when it supports redstone control");
                return;
            }
            if (module.shouldRenderRedstoneSignalIndicator(stack)) {
                helper.fail(item + " should hide its signal dot while redstone control is IGNORE");
                return;
            }

            if (module.supportsRedstoneControl()) {
                module.setRedstoneControlMode(stack, RedstoneControlMode.HIGH);
                if (!module.shouldRenderRedstoneSignalIndicator(stack)) {
                    helper.fail(item + " should show its signal dot when redstone control is enabled");
                    return;
                }
                module.setRedstoneControlMode(stack, RedstoneControlMode.IGNORE);
                if (module.shouldRenderRedstoneSignalIndicator(stack)) {
                    helper.fail(item + " should hide its signal dot again when redstone control returns to IGNORE");
                    return;
                }
            }
        }

        helper.succeed();
    }

    /** Checks optional third-party redstone control defaults and custom implementations are respected.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void addonRedstoneCapabilityProvidesDefaultsAndOverrides(GameTestHelper helper) {
        IModuleRedstoneControl defaults = new IModuleRedstoneControl() {};
        if (!defaults.canSelectRedstoneControlSources()
                || defaults.getRedstoneControlModes().length != 3
                || defaults.getRedstoneControlModes()[0] != RedstoneControlMode.IGNORE
                || defaults.getRedstoneControlModes()[1] != RedstoneControlMode.HIGH
                || defaults.getRedstoneControlModes()[2] != RedstoneControlMode.LOW) {
            helper.fail("The redstone capability should provide the documented default modes and source badges");
            return;
        }

        IModuleRedstoneControl custom = new IModuleRedstoneControl() {
            /** Supplies a custom set of control modes for the test add-on implementation.
             *
             * @return the test's IGNORE and PULSE modes
             */
            @Override
            public RedstoneControlMode[] getRedstoneControlModes() {
                return new RedstoneControlMode[]{RedstoneControlMode.IGNORE, RedstoneControlMode.PULSE};
            }

            /** Disables world-source selection for the test add-on implementation.
             *
             * @return {@code false}
             */
            @Override
            public boolean canSelectRedstoneControlSources() {
                return false;
            }
        };
        if (custom.canSelectRedstoneControlSources()
                || custom.getRedstoneControlModes().length != 2
                || custom.getRedstoneControlModes()[1] != RedstoneControlMode.PULSE) {
            helper.fail("An add-on should be able to customize its modes and disable source selection");
            return;
        }

        helper.succeed();
    }

    /** Checks module control reads the adjacent I/O boundary facing and supports IGNORE, HIGH, and LOW policies.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleRedstoneControlUsesAdjacentFacingBordersAndThreePolicies(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int controlledSlot = 13;
        int leftRedstoneSlot = 12;
        int rightRedstoneSlot = 14;
        int upperRedstoneSlot = 4;
        int lowerRedstoneSlot = 22;
        int remoteRedstoneSlot = 0;
        BaseModuleItem controlledModule = (BaseModuleItem) ModItems.INVENTORY_MODULE.get();
        machine.getModuleHandler().setStackInSlot(controlledSlot, new ItemStack(controlledModule));
        machine.getModuleHandler().setStackInSlot(leftRedstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(rightRedstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(upperRedstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(lowerRedstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(remoteRedstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        // The controlled slot is between these modules. Only each neighboring module's
        // edge facing the controlled slot should contribute to the signal.
        machine.setModuleData(leftRedstoneSlot, 3, 7);
        machine.setModuleData(leftRedstoneSlot, 2, 15);
        machine.setModuleData(rightRedstoneSlot, 2, 11);
        machine.setModuleData(rightRedstoneSlot, 3, 15);
        machine.setModuleData(upperRedstoneSlot, 1, 9);
        machine.setModuleData(upperRedstoneSlot, 0, 15);
        machine.setModuleData(lowerRedstoneSlot, 0, 8);
        machine.setModuleData(lowerRedstoneSlot, 1, 15);
        machine.setModuleData(remoteRedstoneSlot, 3, 15);

        if (controlledModule.getRedstoneControlSignal(machine, controlledSlot) != 11) {
            helper.fail("Control should use the strongest facing edge from adjacent redstone modules only");
            return;
        }

        if (controlledModule.supportsRedstoneControl() ||
                !controlledModule.isRedstoneControlSatisfied(new ItemStack(controlledModule), machine, controlledSlot)) {
            helper.fail("Modules that have not opted in must remain unaffected by redstone control");
            return;
        }

        if (!RedstoneControlMode.IGNORE.allowsSignal(0) ||
                !RedstoneControlMode.IGNORE.allowsSignal(15) ||
                !RedstoneControlMode.HIGH.allowsSignal(11) ||
                RedstoneControlMode.HIGH.allowsSignal(0) ||
                RedstoneControlMode.LOW.allowsSignal(11) ||
                !RedstoneControlMode.LOW.allowsSignal(0)) {
            helper.fail("IGNORE, HIGH, and LOW must implement their expected powered/unpowered policies");
            return;
        }

        helper.succeed();
    }

    /** Checks the processing-module signal indicator reflects whether its control policy permits running.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingModuleRedstoneIndicatorReflectsRunPermission(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int processingSlot = 13;
        int redstoneSlot = 12;
        ProcessingModuleItem processingModule = (ProcessingModuleItem) ModItems.SMELTING_MODULE.get();
        ItemStack processingStack = new ItemStack(processingModule);
        machine.getModuleHandler().setStackInSlot(processingSlot, processingStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.HIGH);
        if (processingModule.isRedstoneControlIndicatorActive(processingStack, machine, processingSlot)) {
            helper.fail("HIGH mode should show inactive while its control signal is absent");
            return;
        }

        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.LOW);
        if (!processingModule.isRedstoneControlIndicatorActive(processingStack, machine, processingSlot)) {
            helper.fail("LOW mode should show active while its control signal is absent");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 15);
        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.HIGH);
        if (!processingModule.isRedstoneControlIndicatorActive(processingStack, machine, processingSlot)) {
            helper.fail("HIGH mode should show active while its control signal is present");
            return;
        }

        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.LOW);
        if (processingModule.isRedstoneControlIndicatorActive(processingStack, machine, processingSlot)) {
            helper.fail("LOW mode should show inactive while its control signal is present");
            return;
        }

        helper.succeed();
    }

    /** Checks processing control reads world signals only through enabled adjacent I/O faces.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingModuleRedstoneControlReadsEnabledIoWorldInputs(GameTestHelper helper) {
        // Keep the lever's support block away from the framework's adjacent rerun command block.
        BlockPos machinePos = helper.absolutePos(new BlockPos(4, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int processingSlot = 13;
        ProcessingModuleItem processingModule = (ProcessingModuleItem) ModItems.SMELTING_MODULE.get();
        ItemStack processingStack = new ItemStack(processingModule);
        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.HIGH);
        machine.getModuleHandler().setStackInSlot(processingSlot, processingStack);

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos leverPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(leverPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var poweredLever = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, true);
        helper.getLevel().setBlock(leverPos, poweredLever, 3);

        if (helper.getLevel().getSignal(leverPos, machineFacing.getOpposite()) <= 0) {
            helper.fail("The powered external lever must emit a signal toward the machine");
            return;
        }
        if (!processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("An INPUT face should let world redstone directly enable the processing module");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(1, ioStack);
        if (!processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("An OPEN face should let world redstone directly enable the processing module");
            return;
        }

        for (IoModuleItem.FaceMode mode : new IoModuleItem.FaceMode[]{
                IoModuleItem.FaceMode.OUTPUT, IoModuleItem.FaceMode.DISABLED}) {
            IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, mode);
            machine.getModuleHandler().setStackInSlot(1, ioStack);
            if (processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
                helper.fail(mode + " faces must not supply world redstone to module controls");
                return;
            }
        }

        helper.succeed();
    }

    /** Checks control-mode cycling and the run permission of each processing policy.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingModuleRedstoneControlCyclesAndChecksPolicies(GameTestHelper helper) {
        Item[] processingModules = {
                ModItems.SMELTING_MODULE.get(), ModItems.BLAST_MODULE.get(), ModItems.SMOKER_MODULE.get(),
                ModItems.STONECUTTER_MODULE.get(), ModItems.CRAFTER_MODULE.get(), ModItems.COMPOSTER_MODULE.get(), ModItems.GRINDSTONE_MODULE.get(),
                ModItems.CARTOGRAPHY_MODULE.get(), ModItems.ANVIL_MODULE.get(), ModItems.BREWING_MODULE.get(),
                ModItems.JUKEBOX_MODULE.get()
        };
        for (Item item : processingModules) {
            if (!(item instanceof ProcessingModuleItem module) || !module.supportsRedstoneControl()) {
                helper.fail("Regular processing modules should support optional redstone control");
                return;
            }
        }
        BaseModuleItem filter = (BaseModuleItem) ModItems.FILTER_MODULE.get();
        if (filter.supportsRedstoneControl() || filter.isRedstoneControlButton(18, 18, 0, 0)) {
            helper.fail("The basic Filter Module should not expose redstone control");
            return;
        }

        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int processingSlot = 13;
        int redstoneSlot = 12;
        ProcessingModuleItem processingModule = (ProcessingModuleItem) ModItems.SMELTING_MODULE.get();
        ItemStack processingStack = new ItemStack(processingModule);
        machine.getModuleHandler().setStackInSlot(processingSlot, processingStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        if (!processingModule.isRedstoneControlButton(18, 18, 0, 0)
                || !processingModule.isPointInOverlay(18, 18, 0, 0)
                || !processingModule.doesOverlayCoverSlot(0, 0, 18, 18)
                || processingModule.isRedstoneControlButton(18, -18, 0, 0)) {
            helper.fail("The redstone-control button should be at bottom-right and cover only its own slot");
            return;
        }

        IoModuleItem ioModule = ModItems.IO_MODULE.get();
        if (!ioModule.isPointInOverlay(36, 0, 0, 0)
                || !ioModule.doesOverlayCoverSlot(0, 0, 36, 0)
                || ioModule.isPointInOverlay(18, 18, 0, 0)
                || ioModule.doesOverlayCoverSlot(0, 0, 18, 18)) {
            helper.fail("The I/O overlay should cover its actual controls without capturing the gaps around them");
            return;
        }

        if (processingModule.getRedstoneControlMode(processingStack) != RedstoneControlMode.IGNORE) {
            helper.fail("Processing modules should default to IGNORE so existing behavior is unchanged");
            return;
        }
        processingModule.cycleRedstoneControlMode(processingStack, false);
        if (processingModule.getRedstoneControlMode(processingStack) != RedstoneControlMode.HIGH) {
            helper.fail("Normal click should cycle IGNORE to HIGH");
            return;
        }
        processingModule.cycleRedstoneControlMode(processingStack, false);
        if (processingModule.getRedstoneControlMode(processingStack) != RedstoneControlMode.LOW) {
            helper.fail("Normal click should cycle HIGH to LOW");
            return;
        }
        processingModule.cycleRedstoneControlMode(processingStack, true);
        if (processingModule.getRedstoneControlMode(processingStack) != RedstoneControlMode.HIGH) {
            helper.fail("Shift-click should cycle the policy backward");
            return;
        }

        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.HIGH);
        machine.setModuleData(redstoneSlot, 3, 15);
        if (!processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("HIGH mode should allow a processing module while its adjacent border is powered");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 0);
        if (processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("HIGH mode should block a processing module while its adjacent border is unpowered");
            return;
        }

        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.LOW);
        if (!processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("LOW mode should allow a processing module while its adjacent border is unpowered");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 15);
        if (processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("LOW mode should block a processing module while its adjacent border is powered");
            return;
        }

        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.IGNORE);
        if (!processingModule.isRedstoneControlSatisfied(processingStack, machine, processingSlot)) {
            helper.fail("IGNORE mode should allow normal processing while powered");
            return;
        }

        helper.succeed();
    }

    /** Checks Jukebox PULSE mode starts one disc per rising edge and does not replay while signal stays high.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void jukeboxPulseModePlaysOneDiscPerRisingEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int jukeboxSlot = 13;
        int ioSlot = GridDirection.LEFT.getAdjacentSlotIndex(jukeboxSlot);
        int redstoneSlot = GridDirection.RIGHT.getAdjacentSlotIndex(jukeboxSlot);
        JukeboxModuleItem jukebox = ModItems.JUKEBOX_MODULE.get();
        ItemStack jukeboxStack = new ItemStack(jukebox);
        machine.getModuleHandler().setStackInSlot(jukeboxSlot, jukeboxStack);
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        jukebox.toggleDirectionMode(jukeboxStack, GridDirection.LEFT, machine, jukeboxSlot, false);
        Direction machineFacing = helper.getLevel().getBlockState(machinePos).getValue(MachineFrameworkBlock.FACING);
        BlockPos chestPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(chestPos) instanceof Container chest)) {
            helper.fail("A chest on the configured open I/O face should expose its inventory");
            return;
        }
        chest.setItem(0, new ItemStack(Items.MUSIC_DISC_13));
        chest.setItem(1, new ItemStack(Items.MUSIC_DISC_CAT));

        if (!jukebox.supportsRedstoneControl()
                || !java.util.Arrays.asList(jukebox.getSupportedRedstoneControlModes()).contains(RedstoneControlMode.PULSE)) {
            helper.fail("The Jukebox should expose shared redstone control with PULSE mode");
            return;
        }

        jukebox.setRedstoneControlMode(jukeboxStack, RedstoneControlMode.PULSE);
        machine.setModuleData(redstoneSlot, 2, 0);
        if (jukebox.isRedstoneControlSatisfied(jukeboxStack, machine, jukeboxSlot)) {
            helper.fail("An unpowered signal should not queue a Jukebox pulse");
            return;
        }

        machine.setModuleData(redstoneSlot, 2, 15);
        if (!jukebox.isRedstoneControlSatisfied(jukeboxStack, machine, jukeboxSlot)) {
            helper.fail("A rising redstone edge should permit the Jukebox to load one disc");
            return;
        }
        jukebox.tickModule(helper.getLevel(), machinePos, machine, jukeboxSlot, jukeboxStack);
        ItemStack loadedDisc = machine.getInventoryHandler().getStackInSlot(jukeboxSlot);
        if (!loadedDisc.is(Items.MUSIC_DISC_13)) {
            helper.fail("The first pulse should load the first disc in Queue order");
            return;
        }
        jukebox.tickModule(helper.getLevel(), machinePos, machine, jukeboxSlot, jukeboxStack);
        if (machine.getModuleData(jukeboxSlot, 0) <= 0) {
            helper.fail("The queued pulse should start playback of the loaded disc");
            return;
        }

        machine.setModuleData(redstoneSlot, 2, 0);
        if (!jukebox.isRedstoneControlSatisfied(jukeboxStack, machine, jukeboxSlot)) {
            helper.fail("Playback should continue after the control signal falls");
            return;
        }
        machine.setModuleData(jukeboxSlot, 0, 1);
        jukebox.tickModule(helper.getLevel(), machinePos, machine, jukeboxSlot, jukeboxStack);
        if (machine.getModuleData(jukeboxSlot, 0) != 0
                || !machine.getInventoryHandler().getStackInSlot(jukeboxSlot).isEmpty()) {
            helper.fail("The playing disc should finish and return without loading the next queued disc");
            return;
        }
        if (chest.getItem(0).getCount() != 1 || !chest.getItem(0).is(Items.MUSIC_DISC_13)
                || !chest.getItem(1).is(Items.MUSIC_DISC_CAT)) {
            helper.fail("The completed disc should return to its source while the next disc stays queued");
            return;
        }
        if (jukebox.isRedstoneControlSatisfied(jukeboxStack, machine, jukeboxSlot)) {
            helper.fail("The playlist should wait for another rising edge after the current disc finishes");
            return;
        }

        machine.setModuleData(redstoneSlot, 2, 15);
        if (!jukebox.isRedstoneControlSatisfied(jukeboxStack, machine, jukeboxSlot)) {
            helper.fail("A second rising edge should permit loading the next queued disc");
            return;
        }
        jukebox.tickModule(helper.getLevel(), machinePos, machine, jukeboxSlot, jukeboxStack);
        loadedDisc = machine.getInventoryHandler().getStackInSlot(jukeboxSlot);
        if (!loadedDisc.is(Items.MUSIC_DISC_CAT)) {
            helper.fail("The next pulse should load the next disc in Queue order");
            return;
        }
        jukebox.tickModule(helper.getLevel(), machinePos, machine, jukeboxSlot, jukeboxStack);
        if (machine.getModuleData(jukeboxSlot, 0) <= 0) {
            helper.fail("The second pulse should start playback of the next disc");
            return;
        }
        helper.succeed();
    }

    /** Checks overlay hit testing includes top/left edges and excludes bottom/right edges.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleOverlayHitTestsUseHalfOpenBounds(GameTestHelper helper) {
        BaseModuleItem processing = (BaseModuleItem) ModItems.SMELTING_MODULE.get();
        BaseModuleItem ejection = (BaseModuleItem) ModItems.EJECTION_MODULE.get();
        BaseModuleItem io = ModItems.IO_MODULE.get();
        BaseModuleItem jukebox = (BaseModuleItem) ModItems.JUKEBOX_MODULE.get();

        if (!processing.isInsideOverlay(0, 0, 0, 0)
                || processing.isInsideOverlay(16, 8, 0, 0)
                || !processing.isInsideOverlay(8, -18, 0, 0)
                || processing.isInsideOverlay(8, -2, 0, 0)) {
            helper.fail("Processing overlay hit boxes should include their top/left edges and exclude their right/bottom edges");
            return;
        }

        if (!ejection.isInsideOverlay(0, 0, 0, 0)
                || ejection.isInsideOverlay(16, 8, 0, 0)
                || !ejection.isInsideOverlay(8, -18, 0, 0)
                || ejection.isInsideOverlay(8, -2, 0, 0)) {
            helper.fail("Ejection overlay hit boxes should use the same half-open edge convention");
            return;
        }

        if (!io.isInsideOverlay(0, 0, 0, 0)
                || io.isInsideOverlay(16, 8, 0, 0)
                || !io.isInsideOverlay(36, 0, 0, 0)
                || io.isInsideOverlay(52, 8, 0, 0)) {
            helper.fail("I/O overlay buttons should use half-open 16x16 bounds");
            return;
        }

        if (!io.doesOverlayCoverSlot(0, 0, 0, 30)
                || io.doesOverlayCoverSlot(0, 0, 0, 34)) {
            helper.fail("The I/O DOWN button should cover only the four-pixel overlap with the player inventory slot");
            return;
        }

        if (jukebox.isInsideOverlay(8, 8, 0, 0)
                || !jukebox.isInsideOverlay(0, -18, 0, 0)
                || jukebox.isInsideOverlay(16, -10, 0, 0)) {
            helper.fail("Jukebox should leave its disc slot interactive and use half-open button bounds");
            return;
        }

        if (!processing.isCloseButton(-18, -18, 0, 0)
                || processing.isCloseButton(-2, -10, 0, 0)
                || processing.isCloseButton(-10, -2, 0, 0)) {
            helper.fail("Close-button hit testing should include its top/left edges and exclude its right/bottom edges");
            return;
        }

        if (processing.isInsideOverlay(18, 18, 0, 0)
                || !processing.isPointInOverlay(18, 18, 0, 0)
                || processing.isPointInOverlay(34, 18, 0, 0)
                || processing.isPointInOverlay(18, 34, 0, 0)) {
            helper.fail("Shared redstone-button hit testing should be handled once with half-open bounds");
            return;
        }

        helper.succeed();
    }

    /** Checks a processing module pauses while its I/O-linked redstone policy denies running and resumes when allowed.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingModulePausesAndResumesWithIoRedstoneControl(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int processingSlot = 13;
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(processingSlot);
        int fuelSlot = GridDirection.LEFT.getAdjacentSlotIndex(processingSlot);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(processingSlot);
        SmeltingModuleItem processingModule = (SmeltingModuleItem) ModItems.SMELTING_MODULE.get();
        ItemStack processingStack = new ItemStack(processingModule);
        processingModule.setRedstoneControlMode(processingStack, RedstoneControlMode.HIGH);
        ProcessingModuleItem.setSlotMode(processingStack, GridDirection.UP, SmeltingModuleItem.SlotMode.INPUT,
                processingModule.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(processingStack, GridDirection.LEFT, SmeltingModuleItem.SlotMode.FUEL,
                processingModule.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(processingStack, GridDirection.RIGHT, SmeltingModuleItem.SlotMode.OUTPUT,
                processingModule.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(processingSlot, processingStack);
        machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(fuelSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.IRON_ORE));
        machine.getInventoryHandler().setStackInSlot(fuelSlot, new ItemStack(Items.COAL));

        ItemStack ioStack = createConfiguredIoModule();
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(1, ioStack);

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos leverPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(leverPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var poweredLever = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, true);
        helper.getLevel().setBlock(leverPos, poweredLever, 3);

        if (helper.getLevel().getSignal(leverPos, machineFacing.getOpposite()) <= 0) {
            helper.fail("The powered lever must provide a world signal to the machine");
            return;
        }

        helper.runAfterDelay(5, () -> {
            int poweredCookTime = machine.getModuleData(processingSlot, 2);
            int poweredBurnTime = machine.getModuleData(processingSlot, 0);
            if (poweredCookTime <= 0 || poweredBurnTime <= 0) {
                helper.fail("A powered HIGH-controlled smelting module must start cooking and burning fuel; cook="
                        + poweredCookTime + ", burn=" + poweredBurnTime);
                return;
            }

            helper.getLevel().setBlock(leverPos, poweredLever.setValue(LeverBlock.POWERED, false), 3);
            helper.runAfterDelay(5, () -> {
                if (machine.getModuleData(processingSlot, 2) != poweredCookTime
                        || machine.getModuleData(processingSlot, 0) != poweredBurnTime) {
                    helper.fail("HIGH mode must preserve cooking progress and burn time while its input is off");
                    return;
                }

                ItemStack updatedProcessingStack = machine.getModuleHandler().getStackInSlot(processingSlot).copy();
                processingModule.setRedstoneControlMode(updatedProcessingStack,
                        RedstoneControlMode.LOW);
                machine.getModuleHandler().setStackInSlot(processingSlot, updatedProcessingStack);
                helper.runAfterDelay(5, () -> {
                    int lowModeCookTime = machine.getModuleData(processingSlot, 2);
                    int lowModeBurnTime = machine.getModuleData(processingSlot, 0);
                    if (lowModeCookTime <= poweredCookTime || lowModeBurnTime >= poweredBurnTime) {
                        helper.fail("LOW mode must resume smelting while its input is off");
                        return;
                    }

                    helper.getLevel().setBlock(leverPos, poweredLever, 3);
                    helper.runAfterDelay(5, () -> {
                        if (machine.getModuleData(processingSlot, 2) != lowModeCookTime
                                || machine.getModuleData(processingSlot, 0) != lowModeBurnTime) {
                            helper.fail("LOW mode must pause and preserve progress while its input is on");
                            return;
                        }
                        helper.succeed();
                    });
                });
            });
        });
    }

    /** Creates an I/O Module with all faces disabled before a test configures its active side.
     *
     * @return configured module stack
     */
    private static ItemStack createConfiguredIoModule() {
        ItemStack moduleStack = new ItemStack(ModItems.IO_MODULE.get());
        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.setFaceMode(moduleStack, side, IoModuleItem.FaceMode.DISABLED);
        }
        return moduleStack;
    }

}