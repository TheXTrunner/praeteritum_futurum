package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.IModuleOverviewTooltip;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.AnvilModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.EjectionModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FeederModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ForesterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.JukeboxModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.SmeltingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.StonecutterModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** GameTests for module overview, inline-control, live-status, and item tooltips. */
@PrefixGameTestTemplate(false)
public class ModuleSummaryTooltipGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the module summary tooltip GameTest suite. */
    public ModuleSummaryTooltipGameTests() {
    }

    /** Checks module summaries show configuration and center controls explain their actions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void overviewSummariesShowConfigurationAndCenterTooltipsDescribeActions(GameTestHelper helper) {
        FeederModuleItem feeder = ModItems.FEEDER_MODULE.get();
        ItemStack feederStack = new ItemStack(feeder);
        feeder.setSpeciesMask(feederStack,
                FeederModuleItem.Species.COW.getMask() | FeederModuleItem.Species.PIG.getMask());
        List<Component> feederSummary = feeder.getMachineOverviewTooltip(feederStack);
        List<Component> feederCenter = feeder.getCustomOverlayTooltip(
                8, 8, 0, 0, feederStack, null, 0);
        if (feederSummary.size() != 1
                || !hasTranslation(feederSummary.getFirst(),
                "module.praeteritum_futurum.feeder_module.species.enabled_count", 2)
                || feederCenter.size() != 1
                || !hasTranslation(feederCenter.getFirst(),
                "module.praeteritum_futurum.feeder_module.species.click_hint")) {
            helper.fail("The Feeder overview should summarize selected species, and its center control should explain configuration");
            return;
        }

        GrinderModuleItem grinder = ModItems.GRINDER_MODULE.get();
        ItemStack grinderStack = new ItemStack(grinder);
        grinder.setSpeciesMask(grinderStack,
                GrinderModuleItem.Species.COW.getMask() | GrinderModuleItem.Species.PIG.getMask());
        grinder.setHostileTargetMask(grinderStack, 1L);
        List<Component> grinderSummary = grinder.getMachineOverviewTooltip(grinderStack);
        List<Component> grinderCenter = grinder.getCustomOverlayTooltip(
                8, 8, 0, 0, grinderStack, null, 0);
        if (grinderSummary.size() != 2
                || !hasTranslation(grinderSummary.get(0),
                "module.praeteritum_futurum.grinder_module.species.enabled_count", 2)
                || !hasTranslation(grinderSummary.get(1),
                "module.praeteritum_futurum.grinder_module.hostile.enabled_count", 1)
                || grinderCenter.size() != 1
                || !hasTranslation(grinderCenter.getFirst(),
                "module.praeteritum_futurum.grinder_module.species.click_hint")) {
            helper.fail("The Grinder overview should show configured target counts without live status, and its center control should explain configuration");
            return;
        }

        AnvilModuleItem anvil = ModItems.ANVIL_MODULE.get();
        ItemStack anvilStack = new ItemStack(anvil);
        anvil.setText(anvilStack, "Apiary");
        List<Component> anvilSummary = anvil.getMachineOverviewTooltip(anvilStack);
        List<Component> anvilCenter = anvil.getCustomOverlayTooltip(
                8, 8, 0, 0, anvilStack, null, 0);
        if (anvilSummary.size() != 1
                || !hasTranslation(anvilSummary.getFirst(), "tooltip.praeteritum_futurum.label.rename_items_to")
                || anvilCenter.size() != 1
                || !hasTranslation(anvilCenter.getFirst(), "tooltip.praeteritum_futurum.edit_anvil_name")) {
            helper.fail("The Anvil overview should summarize its configured name and its center control should explain editing");
            return;
        }

        SmeltingModuleItem smelting = ModItems.SMELTING_MODULE.get();
        ItemStack smeltingStack = new ItemStack(smelting);
        ProcessingModuleItem.setSlotMode(smeltingStack, GridDirection.LEFT,
                SmeltingModuleItem.SlotMode.INPUT, smelting.getModuleConfigKey());
        List<Component> smeltingSummary = smelting.getMachineOverviewTooltip(smeltingStack);
        if (!smeltingSummary.isEmpty()) {
            helper.fail("Smelting should not repeat configured directions already shown by connection indicators");
            return;
        }

        EjectionModuleItem ejector = ModItems.EJECTION_MODULE.get();
        ItemStack ejectorStack = new ItemStack(ejector);
        ejector.setInventoryMode(ejectorStack, GridDirection.RIGHT, EjectionModuleItem.InventoryMode.DISPENSE);
        List<Component> ejectorSummary = ejector.getMachineOverviewTooltip(ejectorStack);
        if (!ejectorSummary.isEmpty()) {
            helper.fail("Ejection should not repeat configured directions already shown by connection indicators");
            return;
        }

        IoModuleItem io = ModItems.IO_MODULE.get();
        ItemStack ioStack = new ItemStack(io);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        List<Component> ioSummary = io.getMachineOverviewTooltip(ioStack);
        if (ioSummary.size() != 7
                || !hasTranslation(ioSummary.getFirst(), "tooltip.praeteritum_futurum.face_configurations")
                || !hasTranslation(ioSummary.get(1), "tooltip.praeteritum_futurum.face_configuration_entry")) {
            helper.fail("I/O overview should reuse its detailed face-by-face item tooltip");
            return;
        }

        List<Component> ioItemTooltip = new java.util.ArrayList<>();
        io.appendHoverText(ioStack, Item.TooltipContext.of(helper.getLevel().registryAccess()),
                ioItemTooltip, TooltipFlag.NORMAL);
        if (ioItemTooltip.size() != 1
                || !hasTranslation(ioItemTooltip.getFirst(), "tooltip.praeteritum_futurum.configured")) {
            helper.fail("A configured I/O item should show only the shared Configured status");
            return;
        }

        ItemStack unconfiguredIoStack = new ItemStack(io);
        List<Component> unconfiguredIoTooltip = new java.util.ArrayList<>();
        io.appendHoverText(unconfiguredIoStack, Item.TooltipContext.of(helper.getLevel().registryAccess()),
                unconfiguredIoTooltip, TooltipFlag.NORMAL);
        if (!unconfiguredIoTooltip.isEmpty()) {
            helper.fail("An unconfigured I/O item should not show face details or a configuration status");
            return;
        }

        if (!ModItems.APIARY_MODULE.get().getMachineOverviewTooltip(
                new ItemStack(ModItems.APIARY_MODULE.get())).isEmpty()) {
            helper.fail("An unconfigured Apiary should explicitly choose an empty summary");
            return;
        }

        IModuleOverviewTooltip addonModule = ModItems.GAMETEST_LIFECYCLE_MODULE.get();
        ItemStack addonStack = new ItemStack(ModItems.GAMETEST_LIFECYCLE_MODULE.get());
        List<Component> addonSummary = addonModule.getMachineOverviewTooltip(addonStack);
        List<Component> contextualAddonSummary = addonModule.getMachineOverviewTooltip(addonStack, null, 0);
        if (addonSummary.size() != 1 || !addonSummary.getFirst().getString().equals("Addon setting")) {
            helper.fail("Add-on items should be able to provide custom overview lines through the API");
            return;
        }
        if (contextualAddonSummary.size() != 1
                || !contextualAddonSummary.getFirst().getString().equals("Addon setting")) {
            helper.fail("The context-aware API should retain an add-on's configuration-only summary by default");
            return;
        }

        helper.succeed();
    }

    /** Checks Jukebox overlay hit areas suppress covered slot tooltips without making button edges clickable.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void jukeboxOverlaySuppressesHiddenSlotTooltipsAtButtonEdges(GameTestHelper helper) {
        JukeboxModuleItem jukebox = ModItems.JUKEBOX_MODULE.get();
        jukebox.setOverlaySlotIndex(13);

        boolean buttonEdgeSuppressesItemTooltip = jukebox.isPointInOverlayForTooltip(34, 8, 0, 0);
        boolean buttonEdgeRemainsUnclickable = jukebox.getClickedDirection(0, 0, 34, 8, 13) == null;
        boolean outsideToleranceRemainsClear = !jukebox.isPointInOverlayForTooltip(35, 8, 0, 0);
        boolean adjacentSlotIsHidden = jukebox.shouldHideSlot(13, 14);
        boolean centerDiscSlotRemainsVisible = !jukebox.shouldHideSlot(13, 13);
        jukebox.setOverlaySlotIndex(-1);

        if (!buttonEdgeSuppressesItemTooltip || !buttonEdgeRemainsUnclickable || !outsideToleranceRemainsClear
                || !adjacentSlotIsHidden || !centerDiscSlotRemainsVisible) {
            helper.fail("Jukebox should suppress item tooltips on slots hidden by its overlay while preserving the disc slot and button bounds");
            return;
        }
        helper.succeed();
    }

    /** Checks overview tooltips can include live fuel, progress, queued-item, and Apiary details.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void overviewTooltipsCanShowLiveModuleStatus(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack smeltingStack = new ItemStack(ModItems.SMELTING_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, smeltingStack);
        machine.setModuleData(0, 0, 50);
        machine.setModuleData(0, 1, 100);
        machine.setModuleData(0, 2, 50);
        machine.setModuleData(0, 3, 200);
        List<Component> smeltingSummary = ModItems.SMELTING_MODULE.get()
                .getMachineOverviewTooltip(smeltingStack, machine, 0);
        if (!containsTranslation(smeltingSummary, "tooltip.praeteritum_futurum.module_status.fuel", 50)
                || !containsTranslation(smeltingSummary, "tooltip.praeteritum_futurum.module_status.progress", 25)) {
            helper.fail("Furnace-family modules should report active fuel and operation percentages");
            return;
        }

        ItemStack brewingStack = new ItemStack(ModItems.BREWING_MODULE.get());
        machine.getModuleHandler().setStackInSlot(5, brewingStack);
        machine.setModuleData(5, 0, 10);
        machine.setModuleData(5, 1, 20);
        machine.setModuleData(5, 2, 25);
        machine.setModuleData(5, 3, 100);
        List<Component> brewingSummary = ModItems.BREWING_MODULE.get()
                .getMachineOverviewTooltip(brewingStack, machine, 5);
        if (!containsTranslation(brewingSummary, "tooltip.praeteritum_futurum.module_status.fuel", 50)
                || !containsTranslation(brewingSummary, "tooltip.praeteritum_futurum.module_status.progress", 25)) {
            helper.fail("Brewing should report its active fuel and brew progress");
            return;
        }

        ItemStack composterStack = new ItemStack(ModItems.COMPOSTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(1, composterStack);
        machine.setModuleData(1, 0, 3);
        List<Component> composterSummary = ModItems.COMPOSTER_MODULE.get()
                .getMachineOverviewTooltip(composterStack, machine, 1);
        if (!containsTranslation(composterSummary, "tooltip.praeteritum_futurum.module_status.progress", 43)) {
            helper.fail("Processing modules should be able to expose their progress percentage");
            return;
        }

        ItemStack foresterStack = new ItemStack(ModItems.FORESTER_MODULE.get());
        ItemStackHandler foresterQueue = new ItemStackHandler(ForesterModuleItem.OUTPUT_BUFFER_SIZE);
        foresterQueue.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 3));
        ForesterModuleItem.saveOutputBuffer(foresterStack, foresterQueue, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(2, foresterStack);
        List<Component> foresterSummary = ModItems.FORESTER_MODULE.get()
                .getMachineOverviewTooltip(foresterStack, machine, 2);
        if (!containsTranslation(foresterSummary, "tooltip.praeteritum_futurum.module_status.queued_items", 3)) {
            helper.fail("Forester should report the number of items waiting in its output queue");
            return;
        }

        ItemStack ejectionStack = new ItemStack(ModItems.EJECTION_MODULE.get());
        ItemStackHandler ejectionQueue = new ItemStackHandler(27);
        ejectionQueue.setStackInSlot(0, new ItemStack(Items.BONE, 4));
        CompoundTag serializedQueue = ejectionQueue.serializeNBT(helper.getLevel().registryAccess());
        CompoundTag ejectionData = new CompoundTag();
        ejectionData.put("EjectionCatchBuffer", serializedQueue);
        ejectionStack.set(DataComponents.CUSTOM_DATA, CustomData.of(ejectionData));
        machine.getModuleHandler().setStackInSlot(3, ejectionStack);
        List<Component> ejectionSummary = ModItems.EJECTION_MODULE.get()
                .getMachineOverviewTooltip(ejectionStack, machine, 3);
        if (!containsTranslation(ejectionSummary, "tooltip.praeteritum_futurum.module_status.queued_items", 4)) {
            helper.fail("Ejection should report eligible returns waiting in its catch queue");
            return;
        }

        ItemStack apiaryStack = new ItemStack(ModItems.APIARY_MODULE.get());
        ListTag bees = new ListTag();
        bees.add(new CompoundTag());
        bees.add(new CompoundTag());
        ApiaryModuleItem.importLegacyData(apiaryStack, bees, 4);
        machine.getModuleHandler().setStackInSlot(4, apiaryStack);
        List<Component> apiarySummary = ModItems.APIARY_MODULE.get()
                .getMachineOverviewTooltip(apiaryStack, machine, 4);
        if (!containsTranslation(apiarySummary,
                "tooltip.praeteritum_futurum.module_status.apiary_bees", 2, 3)
                || !containsTranslation(apiarySummary,
                "tooltip.praeteritum_futurum.module_status.apiary_honey", 4, 5)) {
            helper.fail("Apiary should report its stored bee count and honey level");
            return;
        }

        helper.succeed();
    }

    /** Checks whether any tooltip line has the requested translation key and leading arguments.
     *
     * @param components tooltip lines to inspect
     * @param key expected translation key
     * @param args expected leading translation arguments
     * @return whether a line matches the key and supplied argument prefix
     */
    private static boolean containsTranslation(List<Component> components, String key, Object... args) {
        return components.stream().anyMatch(component -> hasTranslation(component, key, args));
    }

    /** Checks machine-mode summaries report configured state and useful module-specific details.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void overviewTooltipsReportConfigurationAndUsefulModuleDetails(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        SmeltingModuleItem smelting = ModItems.SMELTING_MODULE.get();
        ItemStack smeltingStack = new ItemStack(smelting);
        if (smelting.isMachineOverviewConfigured(smeltingStack, machine, 0)) {
            helper.fail("An unconfigured processing module should report no saved setup");
            return;
        }
        ProcessingModuleItem.setSlotMode(smeltingStack, GridDirection.LEFT,
                SmeltingModuleItem.SlotMode.INPUT, smelting.getModuleConfigKey());
        if (!smelting.isMachineOverviewConfigured(smeltingStack, machine, 0)) {
            helper.fail("A processing module with a configured direction should report setup");
            return;
        }

        AnvilModuleItem anvil = ModItems.ANVIL_MODULE.get();
        ItemStack anvilStack = new ItemStack(anvil);
        anvil.setText(anvilStack, "Named");
        if (!anvil.isMachineOverviewConfigured(anvilStack, machine, 0)) {
            helper.fail("An Anvil custom name should count as module configuration");
            return;
        }

        RedstoneModuleItem redstone = ModItems.REDSTONE_MODULE.get();
        ItemStack redstoneStack = new ItemStack(redstone);
        if (redstone.isMachineOverviewConfigured(redstoneStack, machine, 0)) {
            helper.fail("An empty Redstone circuit should report as not configured");
            return;
        }
        ItemStackHandler circuit = RedstoneModuleItem.getRedstoneInventory(
                redstoneStack, helper.getLevel().registryAccess());
        circuit.setStackInSlot(0, new ItemStack(Items.REDSTONE));
        RedstoneModuleItem.saveRedstoneInventory(redstoneStack, circuit, helper.getLevel().registryAccess());
        List<Component> redstoneSummary = redstone.getMachineOverviewTooltip(redstoneStack, machine, 0);
        if (!redstone.isMachineOverviewConfigured(redstoneStack, machine, 0)
                || !containsTranslation(redstoneSummary, "tooltip.praeteritum_futurum.redstone.circuit_slots",
                1, RedstoneModuleItem.GRID_SIZE)) {
            helper.fail("Redstone overview should report circuit occupancy and configured state");
            return;
        }
        List<Component> redstoneItemTooltip = new java.util.ArrayList<>();
        redstone.appendHoverText(redstoneStack, Item.TooltipContext.of(helper.getLevel().registryAccess()),
                redstoneItemTooltip, TooltipFlag.NORMAL);
        if (redstoneItemTooltip.size() != 1
                || !hasTranslation(redstoneItemTooltip.getFirst(), "tooltip.praeteritum_futurum.configured")) {
            helper.fail("A configured Redstone item should show only the shared Configured status");
            return;
        }

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack crafterStack = new ItemStack(crafter);
        CrafterModuleItem.setRecipeFilter(crafterStack, 0, new ItemStack(Items.OAK_LOG),
                helper.getLevel().registryAccess());
        List<Component> crafterSummary = crafter.getMachineOverviewTooltip(crafterStack, machine, 0);
        if (!crafter.isMachineOverviewConfigured(crafterStack, machine, 0)
                || !containsTranslation(crafterSummary,
                "tooltip.praeteritum_futurum.module_status.crafter_output")) {
            helper.fail("Crafter overview should identify the configured recipe output");
            return;
        }

        StonecutterModuleItem stonecutter = ModItems.STONECUTTER_MODULE.get();
        ItemStack stonecutterStack = new ItemStack(stonecutter);
        stonecutter.setConfigSlotItem(stonecutterStack, new ItemStack(Items.STONE_BRICKS),
                helper.getLevel().registryAccess());
        List<Component> stonecutterSummary = stonecutter.getMachineOverviewTooltip(stonecutterStack, machine, 0);
        if (!stonecutter.isMachineOverviewConfigured(stonecutterStack, machine, 0)
                || !containsTranslation(stonecutterSummary,
                "tooltip.praeteritum_futurum.module_status.stonecutter_output")) {
            helper.fail("Stonecutter overview should show its selected output item");
            return;
        }

        ItemStack inventoryStack = new ItemStack(ModItems.INVENTORY_MODULE.get());
        machine.getInventoryHandler().setStackInSlot(7, new ItemStack(Items.OAK_LOG, 12));
        machine.getModuleHandler().setStackInSlot(7, inventoryStack);
        if (ModItems.INVENTORY_MODULE.get().shouldShowMachineOverviewTooltip(inventoryStack, machine, 7)) {
            helper.fail("Inventory modules should keep their normal item tooltip in Machine Mode");
            return;
        }

        JukeboxModuleItem jukebox = ModItems.JUKEBOX_MODULE.get();
        ItemStack jukeboxStack = new ItemStack(jukebox);
        if (!jukebox.shouldShowMachineOverviewTooltip(jukeboxStack, machine, 9)) {
            helper.fail("Modules should show their overview tooltip by default");
            return;
        }
        machine.getModuleHandler().setStackInSlot(9, jukeboxStack);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.IO_MODULE.get()));
        jukebox.toggleDirectionMode(jukeboxStack, GridDirection.UP, machine, 9, false);
        ItemStack disc = new ItemStack(Items.MUSIC_DISC_13);
        machine.getInventoryHandler().setStackInSlot(9, disc);
        machine.setModuleData(9, 0, 96);
        machine.setModuleData(9, 1, 100);
        Component songDescription = JukeboxSong.fromStack(helper.getLevel().registryAccess(), disc)
                .orElseThrow().value().description();
        List<Component> jukeboxSummary = jukebox.getMachineOverviewTooltip(jukeboxStack, machine, 9);
        if (!containsTranslation(jukeboxSummary,
                "tooltip.praeteritum_futurum.module_status.jukebox_playing", songDescription)) {
            helper.fail("Jukebox overview should show the current song title instead of the generic disc name");
            return;
        }
        if (!containsTranslation(jukeboxSummary,
                "tooltip.praeteritum_futurum.module_status.jukebox_mode_queue")) {
            helper.fail("Jukebox overview should identify Queue playback mode");
            return;
        }

        jukebox.toggleDirectionMode(jukeboxStack, GridDirection.UP, machine, 9, false);
        List<Component> shuffleSummary = jukebox.getMachineOverviewTooltip(jukeboxStack, machine, 9);
        if (!containsTranslation(shuffleSummary,
                "tooltip.praeteritum_futurum.module_status.jukebox_mode_shuffle")) {
            helper.fail("Jukebox overview should identify Shuffle playback mode");
            return;
        }

        helper.succeed();
    }

    /** Checks Filter machine tooltips show mode/count details while item tooltips use shared configured status.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterTooltipShowsDetailsInMachineModeAndConfiguredOnItem(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        FilterModuleItem filter = ModItems.FILTER_MODULE.get();
        ItemStack filterStack = new ItemStack(filter);
        ItemStackHandler filters = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filters.setStackInSlot(0, new ItemStack(Items.OAK_LOG));
        FilterModuleItem.saveFilterInventory(filterStack, filters, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, filterStack);

        List<Component> machineTooltip = filter.getMachineOverviewTooltip(filterStack, machine, 0);
        if (machineTooltip.size() != 2
                || !hasTranslation(machineTooltip.get(0), "tooltip.praeteritum_futurum.filter_mode")
                || !hasTranslation(machineTooltip.get(1), "tooltip.praeteritum_futurum.filter_items", 1, 27)) {
            helper.fail("Filter machine tooltip should show its mode and configured filter-slot count");
            return;
        }
        if (!filter.isMachineOverviewConfigured(filterStack, machine, 0)) {
            helper.fail("A Filter with an item should be marked as configured in Machine Mode");
            return;
        }

        List<Component> itemTooltip = new java.util.ArrayList<>();
        filter.appendHoverText(filterStack, Item.TooltipContext.of(helper.getLevel().registryAccess()),
                itemTooltip, TooltipFlag.NORMAL);
        if (itemTooltip.size() != 1
                || !hasTranslation(itemTooltip.getFirst(), "tooltip.praeteritum_futurum.configured")) {
            helper.fail("Configured Filter item tooltip should show only the shared Configured status");
            return;
        }

        ItemStack unconfiguredFilter = new ItemStack(filter);
        List<Component> unconfiguredTooltip = new java.util.ArrayList<>();
        filter.appendHoverText(unconfiguredFilter, Item.TooltipContext.of(helper.getLevel().registryAccess()),
                unconfiguredTooltip, TooltipFlag.NORMAL);
        if (!unconfiguredTooltip.isEmpty()) {
            helper.fail("Unconfigured Filter item should not show a configuration status");
            return;
        }

        List<Component> emptyMachineTooltip = filter.getMachineOverviewTooltip(unconfiguredFilter, machine, 0);
        if (emptyMachineTooltip.size() != 2
                || !hasTranslation(emptyMachineTooltip.get(1), "tooltip.praeteritum_futurum.filter_items", 0, 27)
                || filter.isMachineOverviewConfigured(unconfiguredFilter, machine, 0)) {
            helper.fail("An empty whitelist should be reported as unconfigured with no active filter items");
            return;
        }

        ItemStack emptyBlacklist = new ItemStack(filter);
        FilterModuleItem.setFilterMode(emptyBlacklist, FilterModuleItem.FilterMode.BLACKLIST);
        List<Component> blacklistTooltip = new java.util.ArrayList<>();
        filter.appendHoverText(emptyBlacklist, Item.TooltipContext.of(helper.getLevel().registryAccess()),
                blacklistTooltip, TooltipFlag.NORMAL);
        if (blacklistTooltip.size() != 1
                || !hasTranslation(blacklistTooltip.getFirst(), "tooltip.praeteritum_futurum.configured")) {
            helper.fail("An empty blacklist is still a configured Filter item");
            return;
        }
        if (!filter.isMachineOverviewConfigured(emptyBlacklist, machine, 0)) {
            helper.fail("A blacklist mode should count as Filter configuration even without listed items");
            return;
        }
        helper.succeed();
    }

    /** Checks configurable module items show the shared status only when saved data marks them configured.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void configurableModuleItemsUseConfiguredTooltipForSavedData(GameTestHelper helper) {
        List<Item> configurableItems = List.of(
                ModItems.IO_MODULE.get(),
                ModItems.FILTER_MODULE.get(),
                ModItems.APIARY_MODULE.get(),
                ModItems.FORESTER_MODULE.get(),
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get(),
                ModItems.STONECUTTER_MODULE.get(),
                ModItems.CRAFTER_MODULE.get(),
                ModItems.COMPOSTER_MODULE.get(),
                ModItems.GRINDSTONE_MODULE.get(),
                ModItems.CARTOGRAPHY_MODULE.get(),
                ModItems.ANVIL_MODULE.get(),
                ModItems.BREWING_MODULE.get(),
                ModItems.EJECTION_MODULE.get(),
                ModItems.GRINDER_MODULE.get(),
                ModItems.BLOCK_MANIPULATOR_MODULE.get(),
                ModItems.JUKEBOX_MODULE.get(),
                ModItems.REDSTONE_MODULE.get()
        );
        CompoundTag savedData = new CompoundTag();
        savedData.putString("TestConfiguration", "saved");
        Item.TooltipContext context = Item.TooltipContext.of(helper.getLevel().registryAccess());

        for (Item item : configurableItems) {
            if (!(item instanceof BaseModuleItem module)) {
                helper.fail("Every configurable module should use the shared module item tooltip: " + item);
                return;
            }
            ItemStack stack = new ItemStack(item);
            List<Component> emptyTooltip = new java.util.ArrayList<>();
            module.appendHoverText(stack, context, emptyTooltip, TooltipFlag.NORMAL);
            if (!emptyTooltip.isEmpty()) {
                helper.fail("An unconfigured module item should not show a configuration status: " + item);
                return;
            }
            if (!stack.is(ModTags.Items.CONFIGURABLE_MODULES)) {
                helper.fail("Module is missing the configurable item tag: " + item);
                return;
            }
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(savedData.copy()));
            if (item == ModItems.FILTER_MODULE.get()) {
                FilterModuleItem.setFilterMode(stack, FilterModuleItem.FilterMode.BLACKLIST);
            }
            List<Component> tooltip = new java.util.ArrayList<>();
            module.appendHoverText(stack, context, tooltip, TooltipFlag.NORMAL);
            if (tooltip.size() != 1
                    || !hasTranslation(tooltip.getFirst(), "tooltip.praeteritum_futurum.configured")) {
                helper.fail("Configurable module item should show only the shared Configured status: " + item);
                return;
            }
        }

        helper.succeed();
    }

    /** Checks a component's translation key and leading arguments.
     *
     * @param component component to inspect
     * @param key expected translation key
     * @param args expected leading translation arguments
     * @return whether the component matches the key and supplied argument prefix
     */
    private static boolean hasTranslation(Component component, String key, Object... args) {
        if (!(component.getContents() instanceof TranslatableContents contents)
                || !contents.getKey().equals(key)) {
            return false;
        }
        Object[] actualArgs = contents.getArgs();
        if (actualArgs.length < args.length) return false;
        for (int index = 0; index < args.length; index++) {
            if (!args[index].equals(actualArgs[index])) return false;
        }
        return true;
    }

}