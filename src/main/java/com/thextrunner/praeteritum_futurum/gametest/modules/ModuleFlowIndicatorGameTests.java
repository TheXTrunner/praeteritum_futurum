package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.api.module.IModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.CatcherModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.EjectionModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ForesterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GridModuleBase;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.JukeboxModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.LogisticsModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** GameTests for module flow, filter, effect, and redstone connection indicators. */
@PrefixGameTestTemplate(false)
public class ModuleFlowIndicatorGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the module flow indicator GameTest suite. */
    public ModuleFlowIndicatorGameTests() {
    }

    /** Checks I/O face modes determine the displayed item-flow direction and two-way links.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioFlowIndicatorsFollowWorldFaceModes(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int ioSlot = 13;
        int inventorySlot = GridDirection.RIGHT.getAdjacentSlotIndex(ioSlot);
        IoModuleItem io = ModItems.IO_MODULE.get();
        ItemStack ioStack = new ItemStack(io);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(inventorySlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        ModuleFlowIndicator input = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), GridDirection.RIGHT);
        if (input == null || input.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE
                || input.shape() != ModuleFlowIndicator.Shape.ARROW) {
            helper.fail("An I/O INPUT face should show items flowing from the I/O module into its adjacent inventory");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.BACK, IoModuleItem.FaceMode.OUTPUT);
        ModuleFlowIndicator mixed = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), GridDirection.RIGHT);
        if (mixed == null || mixed.shape() != ModuleFlowIndicator.Shape.DOUBLE_ARROW) {
            helper.fail("Separate I/O INPUT and OUTPUT faces should show a two-way grid connection");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
        ModuleFlowIndicator output = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), GridDirection.RIGHT);
        if (output == null || output.flowDirection() != ModuleFlowIndicator.FlowDirection.INTO_MODULE) {
            helper.fail("An I/O OUTPUT face should show items flowing from the adjacent inventory into the I/O module");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.BACK, IoModuleItem.FaceMode.DISABLED);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        ModuleFlowIndicator open = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), GridDirection.RIGHT);
        if (open == null || open.shape() != ModuleFlowIndicator.Shape.DOUBLE_ARROW) {
            helper.fail("An I/O OPEN face should show a two-way connection");
            return;
        }

        helper.succeed();
    }

    /** Checks an I/O input face links visually to a neighboring processor with redstone control enabled.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioRedstoneIndicatorsLinkInputFacesToAdjacentControlledProcessors(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int ioSlot = 13;
        GridDirection direction = GridDirection.RIGHT;
        int processingSlot = direction.getAdjacentSlotIndex(ioSlot);
        IoModuleItem io = ModItems.IO_MODULE.get();
        BaseModuleItem processing = ModItems.SMELTING_MODULE.get();
        ItemStack ioStack = new ItemStack(io);
        ItemStack processingStack = new ItemStack(processing);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(processingSlot, processingStack);
        processing.setRedstoneControlMode(processingStack, RedstoneControlMode.HIGH);

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        ModuleFlowIndicator inputLink = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction);
        if (inputLink == null || inputLink.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                || inputLink.shape() != ModuleFlowIndicator.Shape.SIGNAL_LINK
                || !ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/redstone/control_bolt.png").equals(inputLink.linkIconTexture())) {
            helper.fail("An I/O INPUT face should show a signal link to an adjacent processing module with redstone control enabled");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        ModuleFlowIndicator openLink = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction);
        if (openLink == null || openLink.shape() != ModuleFlowIndicator.Shape.SIGNAL_LINK) {
            helper.fail("An I/O OPEN face should show a signal link to an adjacent controlled processing module");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        if (findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction) != null) {
            helper.fail("An I/O OUTPUT face should not show a redstone input link to a processing module");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        processing.setRedstoneControlMode(processingStack, RedstoneControlMode.IGNORE);
        if (findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction) != null) {
            helper.fail("An I/O module should not link to a processing module whose redstone mode is IGNORE");
            return;
        }
        helper.succeed();
    }

    /** Checks an I/O input face shows a signal link to an adjacent Ejection Module.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioRedstoneIndicatorsLinkToAdjacentEjectionModule(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int ioSlot = 13;
        GridDirection direction = GridDirection.RIGHT;
        int ejectionSlot = direction.getAdjacentSlotIndex(ioSlot);
        IoModuleItem io = ModItems.IO_MODULE.get();
        EjectionModuleItem ejection = ModItems.EJECTION_MODULE.get();
        ItemStack ioStack = new ItemStack(io);
        ItemStack ejectionStack = new ItemStack(ejection);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        ejection.setRedstoneControlMode(ejectionStack, RedstoneControlMode.HIGH);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);

        ModuleFlowIndicator inputLink = findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction);
        if (inputLink == null || inputLink.shape() != ModuleFlowIndicator.Shape.SIGNAL_LINK) {
            helper.fail("An I/O INPUT face should show a redstone link to an adjacent Ejection Module");
            return;
        }

        ejection.toggleRedstoneControlSource(ejectionStack, machine, ejectionSlot, GridDirection.LEFT);
        if (findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction) != null) {
            helper.fail("An I/O module excluded as a redstone source should not show a signal link");
            return;
        }

        ejection.toggleRedstoneControlSource(ejectionStack, machine, ejectionSlot, GridDirection.LEFT);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        if (findIndicator(io.getModuleFlowIndicators(ioStack, machine, ioSlot), direction) != null) {
            helper.fail("An I/O OUTPUT face should not show a redstone link to an Ejection Module");
            return;
        }
        helper.succeed();
    }

    /** Checks Redstone Modules show links to adjacent modules with active control settings.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void redstoneFlowIndicatorsPointToAdjacentModulesWithActiveControl(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        ResourceLocation redstoneLinkIcon = ResourceLocation.fromNamespaceAndPath(
                PraeteritumFuturumMod.MODID, "textures/gui/redstone/control_bolt.png");
        int redstoneSlot = 13;
        int controlledSlot = GridDirection.RIGHT.getAdjacentSlotIndex(redstoneSlot);
        RedstoneModuleItem redstone = ModItems.REDSTONE_MODULE.get();
        EjectionModuleItem ejection = ModItems.EJECTION_MODULE.get();
        ItemStack redstoneStack = new ItemStack(redstone);
        ItemStack ejectionStack = new ItemStack(ejection);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, redstoneStack);
        machine.getModuleHandler().setStackInSlot(controlledSlot, ejectionStack);

        ejection.setRedstoneControlMode(ejectionStack, RedstoneControlMode.HIGH);
        ModuleFlowIndicator active = findIndicator(
                redstone.getModuleFlowIndicators(redstoneStack, machine, redstoneSlot), GridDirection.RIGHT);
        if (active == null || active.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE
                || active.shape() != ModuleFlowIndicator.Shape.CHEVRON) {
            helper.fail("A Redstone Module should point to an adjacent module using a redstone policy");
            return;
        }

        ejection.setRedstoneControlMode(ejectionStack, RedstoneControlMode.IGNORE);
        if (findIndicator(redstone.getModuleFlowIndicators(redstoneStack, machine, redstoneSlot),
                GridDirection.RIGHT) != null) {
            helper.fail("A Redstone Module should not point to an adjacent module whose policy is IGNORE");
            return;
        }

        IoModuleItem io = ModItems.IO_MODULE.get();
        ItemStack ioStack = new ItemStack(io);
        machine.getModuleHandler().setStackInSlot(controlledSlot, ioStack);
        if (findIndicator(redstone.getModuleFlowIndicators(redstoneStack, machine, redstoneSlot),
                GridDirection.RIGHT) != null) {
            helper.fail("A Redstone Module should not link to an I/O Module with all faces disabled");
            return;
        }

        for (IoModuleItem.FaceMode mode : List.of(
                IoModuleItem.FaceMode.INPUT, IoModuleItem.FaceMode.OUTPUT, IoModuleItem.FaceMode.OPEN)) {
            IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, mode);
            ModuleFlowIndicator ioLink = findIndicator(
                    redstone.getModuleFlowIndicators(redstoneStack, machine, redstoneSlot), GridDirection.RIGHT);
            if (ioLink == null || ioLink.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                    || ioLink.shape() != ModuleFlowIndicator.Shape.SIGNAL_LINK
                    || !redstoneLinkIcon.equals(ioLink.linkIconTexture())) {
                helper.fail("A Redstone Module should show a non-directional signal link to an enabled I/O bridge");
                return;
            }
            IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
        }

        machine.getModuleHandler().setStackInSlot(controlledSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        ModuleFlowIndicator circuitLink = findIndicator(
                redstone.getModuleFlowIndicators(redstoneStack, machine, redstoneSlot), GridDirection.RIGHT);
        if (circuitLink == null || circuitLink.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                || circuitLink.shape() != ModuleFlowIndicator.Shape.SIGNAL_LINK
                || !redstoneLinkIcon.equals(circuitLink.linkIconTexture())) {
            helper.fail("Adjacent Redstone Modules should show a non-directional shared-circuit link");
            return;
        }
        helper.succeed();
    }

    /** Checks Filter Modules show effect links to adjacent modules whose transfers they affect.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterFlowIndicatorsShowAffectedAdjacentModules(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int filterSlot = 13;
        FilterModuleItem filter = ModItems.FILTER_MODULE.get();
        ItemStack filterStack = new ItemStack(filter);
        machine.getModuleHandler().setStackInSlot(filterSlot, filterStack);
        machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(filterSlot),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.DOWN.getAdjacentSlotIndex(filterSlot),
                new ItemStack(ModItems.EJECTION_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.UP.getAdjacentSlotIndex(filterSlot),
                new ItemStack(ModItems.BLOCK_MANIPULATOR_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(filterSlot),
                new ItemStack(ModItems.JUKEBOX_MODULE.get()));

        List<ModuleFlowIndicator> indicators = filter.getModuleFlowIndicators(filterStack, machine, filterSlot);
        for (GridDirection direction : List.of(
                GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT, GridDirection.RIGHT)) {
            ModuleFlowIndicator affected = findIndicator(indicators, direction);
            if (affected == null || affected.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                    || affected.shape() != ModuleFlowIndicator.Shape.FILTER_LINK) {
                helper.fail("A Filter Module should mark each affected adjacent route without implying item flow");
                return;
            }
        }

        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(filterSlot),
                new ItemStack(ModItems.REDSTONE_MODULE.get()));
        if (findIndicator(filter.getModuleFlowIndicators(filterStack, machine, filterSlot), GridDirection.LEFT) != null) {
            helper.fail("A Filter Module should not point to a Redstone Module, which is not an item-filter target");
            return;
        }

        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(filterSlot),
                new ItemStack(ModItems.IO_MODULE.get()));
        if (findIndicator(filter.getModuleFlowIndicators(filterStack, machine, filterSlot), GridDirection.LEFT) == null) {
            helper.fail("A Filter Module should point to an adjacent I/O Module");
            return;
        }
        helper.succeed();
    }

    /** Checks Ejection indicators follow configured source and catch routes.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionFlowIndicatorsFollowConfiguredSourceAndCatchRoutes(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int sourceSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        EjectionModuleItem ejection = ModItems.EJECTION_MODULE.get();
        ItemStack ejectionStack = new ItemStack(ejection);
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        machine.getModuleHandler().setStackInSlot(sourceSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(catchSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ejection.setInventoryMode(ejectionStack, GridDirection.UP, EjectionModuleItem.InventoryMode.DISPENSE);
        ejection.setInventoryMode(ejectionStack, GridDirection.DOWN, EjectionModuleItem.InventoryMode.CATCH);

        List<ModuleFlowIndicator> indicators = ejection.getModuleFlowIndicators(ejectionStack, machine, ejectionSlot);
        ModuleFlowIndicator source = findIndicator(indicators, GridDirection.UP);
        ModuleFlowIndicator destination = findIndicator(indicators, GridDirection.DOWN);
        if (source == null || destination == null) {
            helper.fail("Configured Ejection inventory routes should remain visible without an adjacent I/O Module");
            return;
        }
        if (findIndicator(indicators, GridDirection.LEFT) != null) {
            helper.fail("An Ejection Module should not mark an I/O connection when no I/O Module is installed");
            return;
        }

        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        ejection.setIoMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.IoMode.ENABLED);
        indicators = ejection.getModuleFlowIndicators(ejectionStack, machine, ejectionSlot);
        source = findIndicator(indicators, GridDirection.UP);
        destination = findIndicator(indicators, GridDirection.DOWN);
        ModuleFlowIndicator ioConnection = findIndicator(indicators, GridDirection.LEFT);
        if (ioConnection == null || ioConnection.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                || ioConnection.shape() != ModuleFlowIndicator.Shape.EFFECT_LINK) {
            helper.fail("An active Ejection Module should mark the adjacent I/O module that sets its world faces");
            return;
        }
        if (source == null || source.flowDirection() != ModuleFlowIndicator.FlowDirection.INTO_MODULE
                || destination == null || destination.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE) {
            helper.fail("Ejection sources should point into the module and configured catch inventories away from it");
            return;
        }
        helper.succeed();
    }

    /** Checks Forester indicators show its I/O and Inventory Module connections.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void foresterFlowIndicatorsShowIoAndInventoryConnections(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int foresterSlot = 13;
        GridDirection ioDirection = GridDirection.LEFT;
        GridDirection outputDirection = GridDirection.DOWN;
        int ioSlot = ioDirection.getAdjacentSlotIndex(foresterSlot);
        int outputSlot = outputDirection.getAdjacentSlotIndex(foresterSlot);
        ForesterModuleItem forester = ModItems.FORESTER_MODULE.get();
        ItemStack foresterStack = new ItemStack(forester);
        machine.getModuleHandler().setStackInSlot(foresterSlot, foresterStack);
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ProcessingModuleItem.setSlotMode(foresterStack, ioDirection, ForesterModuleItem.SlotMode.INPUT,
                forester.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(foresterStack, outputDirection, ForesterModuleItem.SlotMode.OUTPUT,
                forester.getModuleConfigKey());

        List<ModuleFlowIndicator> indicators = forester.getModuleFlowIndicators(foresterStack, machine, foresterSlot);
        ModuleFlowIndicator ioLink = findIndicator(indicators, ioDirection);
        ModuleFlowIndicator output = findIndicator(indicators, outputDirection);
        if (ioLink == null || ioLink.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                || ioLink.shape() != ModuleFlowIndicator.Shape.EFFECT_LINK) {
            helper.fail("A configured Forester input should show a link to its adjacent I/O Module");
            return;
        }
        if (output == null || output.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE) {
            helper.fail("A configured Forester output should retain its inventory flow indicator");
            return;
        }

        ProcessingModuleItem.setSlotMode(foresterStack, ioDirection, ForesterModuleItem.SlotMode.DISABLED,
                forester.getModuleConfigKey());
        if (findIndicator(forester.getModuleFlowIndicators(foresterStack, machine, foresterSlot), ioDirection) != null) {
            helper.fail("A disabled Forester direction should not show an I/O connection");
            return;
        }
        helper.succeed();
    }

    /** Checks Catcher indicators distinguish its input link from storage links.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catcherFlowIndicatorsShowInputAndStorageLinks(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int catcherSlot = 13;
        GridDirection ioDirection = GridDirection.LEFT;
        GridDirection inventoryDirection = GridDirection.RIGHT;
        GridDirection tankDirection = GridDirection.DOWN;
        ItemStack catcherStack = new ItemStack(ModItems.CATCHER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(catcherSlot, catcherStack);
        machine.getModuleHandler().setStackInSlot(ioDirection.getAdjacentSlotIndex(catcherSlot),
                new ItemStack(ModItems.IO_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(inventoryDirection.getAdjacentSlotIndex(catcherSlot),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(tankDirection.getAdjacentSlotIndex(catcherSlot),
                new ItemStack(ModItems.TANK_MODULE.get()));

        CatcherModuleItem catcher = ModItems.CATCHER_MODULE.get();
        ProcessingModuleItem.setSlotMode(catcherStack, ioDirection, CatcherModuleItem.SlotMode.INPUT,
                catcher.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(catcherStack, inventoryDirection, CatcherModuleItem.SlotMode.OUTPUT,
                catcher.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(catcherStack, tankDirection, CatcherModuleItem.SlotMode.OUTPUT,
                catcher.getModuleConfigKey());

        List<ModuleFlowIndicator> indicators = catcher.getModuleFlowIndicators(
                catcherStack, machine, catcherSlot);
        ModuleFlowIndicator input = findIndicator(indicators, ioDirection);
        ModuleFlowIndicator itemOutput = findIndicator(indicators, inventoryDirection);
        ModuleFlowIndicator xpOutput = findIndicator(indicators, tankDirection);
        if (input == null || input.shape() != ModuleFlowIndicator.Shape.EFFECT_LINK
                || input.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                || itemOutput == null || itemOutput.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE
                || xpOutput == null || xpOutput.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE) {
            helper.fail("Catcher should show its configured I/O input and Inventory/Tank output links");
            return;
        }
        helper.succeed();
    }

    /** Checks Ejection indicators include every enabled output I/O route.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionFlowIndicatorsShowEveryEnabledOutputIoRoute(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        EjectionModuleItem ejection = ModItems.EJECTION_MODULE.get();
        ItemStack ejectionStack = new ItemStack(ejection);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);

        int leftSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        ItemStack leftIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(leftIoStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(leftSlot, leftIoStack);
        ejection.setIoMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.IoMode.ENABLED);

        int rightSlot = GridDirection.RIGHT.getAdjacentSlotIndex(ejectionSlot);
        ItemStack rightIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(rightIoStack, RelativeSide.BACK, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(rightSlot, rightIoStack);
        ejection.setIoMode(ejectionStack, GridDirection.RIGHT, EjectionModuleItem.IoMode.ENABLED);

        int inputOnlySlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        ItemStack inputOnlyIoStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(inputOnlyIoStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(inputOnlySlot, inputOnlyIoStack);
        ejection.setIoMode(ejectionStack, GridDirection.UP, EjectionModuleItem.IoMode.ENABLED);

        List<ModuleFlowIndicator> indicators = ejection.getModuleFlowIndicators(ejectionStack, machine, ejectionSlot);
        for (GridDirection direction : List.of(GridDirection.LEFT, GridDirection.RIGHT)) {
            ModuleFlowIndicator route = findIndicator(indicators, direction);
            if (route == null || route.shape() != ModuleFlowIndicator.Shape.EFFECT_LINK) {
                helper.fail("Every enabled I/O module with OUTPUT or OPEN faces should show a blue route link");
                return;
            }
        }
        if (findIndicator(indicators, GridDirection.UP) != null) {
            helper.fail("An input-only I/O module should not show an Ejection route link");
            return;
        }

        ejection.setIoMode(ejectionStack, GridDirection.RIGHT, EjectionModuleItem.IoMode.DISABLED);
        indicators = ejection.getModuleFlowIndicators(ejectionStack, machine, ejectionSlot);
        if (findIndicator(indicators, GridDirection.RIGHT) != null
                || findIndicator(indicators, GridDirection.LEFT) == null) {
            helper.fail("Only enabled I/O routes should be marked, without hiding other active routes");
            return;
        }
        helper.succeed();
    }

    /** Checks Block Manipulator indicators show both linked Inventory and I/O connections.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorFlowIndicatorsShowInventoryAndIoConnections(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int manipulatorSlot = 13;
        int ioSlot = GridDirection.LEFT.getAdjacentSlotIndex(manipulatorSlot);
        int placeSlot = GridDirection.UP.getAdjacentSlotIndex(manipulatorSlot);
        int breakSlot = GridDirection.DOWN.getAdjacentSlotIndex(manipulatorSlot);
        BlockManipulatorModuleItem manipulator = ModItems.BLOCK_MANIPULATOR_MODULE.get();
        ItemStack manipulatorStack = new ItemStack(manipulator);
        machine.getModuleHandler().setStackInSlot(manipulatorSlot, manipulatorStack);
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(placeSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(breakSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));

        manipulator.toggleDirectionMode(manipulatorStack, GridDirection.LEFT, machine, manipulatorSlot, false);
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, Direction.UP,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, manipulator.getModuleConfigKey());
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, Direction.DOWN,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, manipulator.getModuleConfigKey());

        List<ModuleFlowIndicator> indicators =
                manipulator.getModuleFlowIndicators(manipulatorStack, machine, manipulatorSlot);
        ModuleFlowIndicator ioConnection = findIndicator(indicators, GridDirection.LEFT);
        ModuleFlowIndicator placementSource = findIndicator(indicators, GridDirection.UP);
        ModuleFlowIndicator breakDestination = findIndicator(indicators, GridDirection.DOWN);
        if (ioConnection == null || ioConnection.flowDirection() != ModuleFlowIndicator.FlowDirection.NONE
                || ioConnection.shape() != ModuleFlowIndicator.Shape.EFFECT_LINK) {
            helper.fail("A Block Manipulator should mark its selected I/O module");
            return;
        }
        if (placementSource == null
                || placementSource.flowDirection() != ModuleFlowIndicator.FlowDirection.INTO_MODULE
                || placementSource.shape() != ModuleFlowIndicator.Shape.ARROW) {
            helper.fail("PLACE inventories should show items flowing into the Block Manipulator");
            return;
        }
        if (breakDestination == null
                || breakDestination.flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE
                || breakDestination.shape() != ModuleFlowIndicator.Shape.ARROW) {
            helper.fail("BREAK inventories should show drops flowing out of the Block Manipulator");
            return;
        }
        helper.succeed();
    }

    /** Checks a Jukebox connection starts in playback mode and displays bidirectional item flow.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void jukeboxConnectionStartsInPlaybackModeAndShowsBidirectionalFlow(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = placeMachine(helper);
        if (machine == null) return;

        int jukeboxSlot = 13;
        GridDirection direction = GridDirection.LEFT;
        int ioSlot = direction.getAdjacentSlotIndex(jukeboxSlot);
        JukeboxModuleItem jukebox = ModItems.JUKEBOX_MODULE.get();
        ItemStack jukeboxStack = new ItemStack(jukebox);
        machine.getModuleHandler().setStackInSlot(jukeboxSlot, jukeboxStack);
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));

        jukebox.toggleDirectionMode(jukeboxStack, direction, machine, jukeboxSlot, false);
        ModuleFlowIndicator queue = findIndicator(
                jukebox.getModuleFlowIndicators(jukeboxStack, machine, jukeboxSlot), direction);
        if (!jukebox.isDirectionConfigured(jukeboxStack, direction)
                || queue == null || queue.shape() != ModuleFlowIndicator.Shape.DOUBLE_ARROW) {
            helper.fail("Selecting a Jukebox I/O connection should start its playlist and show a two-way route");
            return;
        }

        jukebox.toggleDirectionMode(jukeboxStack, direction, machine, jukeboxSlot, false);
        ModuleFlowIndicator shuffle = findIndicator(
                jukebox.getModuleFlowIndicators(jukeboxStack, machine, jukeboxSlot), direction);
        if (shuffle == null || shuffle.color() == queue.color()) {
            helper.fail("The active Jukebox connection should cycle from Queue to Shuffle");
            return;
        }

        jukebox.toggleDirectionMode(jukeboxStack, direction, machine, jukeboxSlot, false);
        if (jukebox.isDirectionConfigured(jukeboxStack, direction)
                || !jukebox.getModuleFlowIndicators(jukeboxStack, machine, jukeboxSlot).isEmpty()) {
            helper.fail("Cycling past Shuffle should disable and clear the Jukebox connection");
            return;
        }

        jukebox.toggleDirectionMode(jukeboxStack, direction, machine, jukeboxSlot, true);
        ModuleFlowIndicator shiftStartedShuffle = findIndicator(
                jukebox.getModuleFlowIndicators(jukeboxStack, machine, jukeboxSlot), direction);
        if (!jukebox.isDirectionConfigured(jukeboxStack, direction)
                || shiftStartedShuffle == null || shiftStartedShuffle.color() != shuffle.color()) {
            helper.fail("Shift-clicking an unconfigured Jukebox connection should start Shuffle directly");
            return;
        }
        helper.succeed();
    }

    /** Checks built-in module family tags agree with adjacent-module family detection.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleFamiliesMatchBuiltInTagsAndAdjacentTypes(GameTestHelper helper) {
        Item[] processingModules = {
                ModItems.SMELTING_MODULE.get(), ModItems.APIARY_MODULE.get(), ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get(), ModItems.STONECUTTER_MODULE.get(), ModItems.CRAFTER_MODULE.get(),
                ModItems.COMPOSTER_MODULE.get(), ModItems.GRINDSTONE_MODULE.get(), ModItems.CARTOGRAPHY_MODULE.get(),
                ModItems.ANVIL_MODULE.get(), ModItems.BREWING_MODULE.get(), ModItems.JUKEBOX_MODULE.get()
        };
        for (Item item : processingModules) {
            ItemStack stack = new ItemStack(item);
            if (!(item instanceof IModuleFamily module)
                    || module.getModuleFamily() != ModuleFamily.PROCESSING
                    || !stack.is(ModTags.Items.PROCESSING_MODULES)
                    || stack.is(ModTags.Items.LOGISTICS_MODULES)
                    || BaseModuleItem.getModuleType(stack) != BaseModuleItem.AdjacentModuleType.PROCESSING) {
                helper.fail("Processing module family, tag, or adjacent classification is inconsistent for " + item);
                return;
            }
        }

        Item[] logisticsModules = {
                ModItems.INVENTORY_MODULE.get(), ModItems.TANK_MODULE.get(), ModItems.CATCHER_MODULE.get(),
                ModItems.IO_MODULE.get(), ModItems.FILTER_MODULE.get(),
                ModItems.EJECTION_MODULE.get(), ModItems.BLOCK_MANIPULATOR_MODULE.get(),
                ModItems.GRINDER_MODULE.get(), ModItems.FORESTER_MODULE.get(), ModItems.FEEDER_MODULE.get(),
                ModItems.REDSTONE_MODULE.get()
        };
        for (Item item : logisticsModules) {
            ItemStack stack = new ItemStack(item);
            BaseModuleItem.AdjacentModuleType expectedType = item == ModItems.INVENTORY_MODULE.get()
                    ? BaseModuleItem.AdjacentModuleType.INVENTORY
                    : item == ModItems.TANK_MODULE.get()
                    ? BaseModuleItem.AdjacentModuleType.TANK
                    : item == ModItems.IO_MODULE.get()
                    ? BaseModuleItem.AdjacentModuleType.IO
                    : item == ModItems.FILTER_MODULE.get()
                    ? BaseModuleItem.AdjacentModuleType.FILTER
                    : BaseModuleItem.AdjacentModuleType.LOGISTICS;
            if (!(item instanceof IModuleFamily module)
                    || module.getModuleFamily() != ModuleFamily.LOGISTICS
                    || !stack.is(ModTags.Items.LOGISTICS_MODULES)
                    || stack.is(ModTags.Items.PROCESSING_MODULES)
                    || BaseModuleItem.getModuleType(stack) != expectedType) {
                helper.fail("Logistics module family, tag, or adjacent classification is inconsistent for " + item);
                return;
            }
        }

        Item[] gridLogisticsModules = {
                ModItems.BLOCK_MANIPULATOR_MODULE.get(), ModItems.FORESTER_MODULE.get()
        };
        for (Item item : gridLogisticsModules) {
            if (!(item instanceof LogisticsModuleItem)
                    || !(item instanceof GridModuleBase)
                    || item instanceof ProcessingModuleItem) {
                helper.fail("World-interaction logistics modules should reuse grid behavior without inheriting processing: "
                        + item);
                return;
            }
        }

        var addonModule = ModItems.GAMETEST_LIFECYCLE_MODULE.get();
        IModuleFamily addonFamily = addonModule;
        for (ModuleFamily family : ModuleFamily.values()) {
            addonModule.setDeclaredFamilyForTest(family);
            ItemStack addonStack = new ItemStack(addonModule);
            BaseModuleItem.AdjacentModuleType expectedType = family == ModuleFamily.PROCESSING
                    ? BaseModuleItem.AdjacentModuleType.PROCESSING
                    : BaseModuleItem.AdjacentModuleType.LOGISTICS;
            if (addonFamily.getModuleFamily() != family
                    || BaseModuleItem.getModuleType(addonStack) != expectedType) {
                helper.fail("Direct-item add-on family declaration was not recognized for " + family);
                return;
            }
        }
        addonModule.setDeclaredFamilyForTest(null);
        helper.succeed();
    }

    /** Places a standard Machine Framework and returns its block entity.
     *
     * @param helper GameTest fixture and assertion context
     * @return placed machine, or {@code null} if the block did not create its entity
     */
    private static MachineFrameworkBlockEntity placeMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
    }

    /** Finds the first indicator registered for a neighboring grid direction.
     *
     * @param indicators indicators provided by a module
     * @param direction adjacent grid direction to find
     * @return matching indicator, or {@code null} when no indicator uses that direction
     */
    private static ModuleFlowIndicator findIndicator(List<ModuleFlowIndicator> indicators, GridDirection direction) {
        return indicators.stream()
                .filter(indicator -> indicator.gridDirection() == direction)
                .findFirst()
                .orElse(null);
    }
}