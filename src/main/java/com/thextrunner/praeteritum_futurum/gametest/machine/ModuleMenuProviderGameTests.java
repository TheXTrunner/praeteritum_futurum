package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuContext;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuProvider;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSettingContext;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FeederModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.network.ModulePacketHandler;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.screen.GenericModuleConfigMenu;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import com.thextrunner.praeteritum_futurum.screen.ModMenuTypes;
import com.thextrunner.praeteritum_futurum.screen.RedstoneConfigMenu;
import com.thextrunner.praeteritum_futurum.screen.TextInputModuleMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** GameTests for module configuration contexts, menu validation, permissions, and persistence. */
@PrefixGameTestTemplate(false)
public class ModuleMenuProviderGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the module menu provider GameTest suite. */
    public ModuleMenuProviderGameTests() {
    }

    /** Checks a module setting context exposes only the configured machine position and module slot.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleSettingContextProvidesScopedTargetData(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        int moduleSlot = 7;
        ModuleSettingContext context = new ModuleSettingContext(
                player, machinePos, moduleSlot, helper.getLevel().registryAccess());
        AtomicReference<String> appliedValue = new AtomicReference<>();
        String expected = machinePos + ":" + moduleSlot;
        ModuleSetting<String> setting = new ModuleSetting<>(
                ResourceLocation.fromNamespaceAndPath(TEST_NAMESPACE, "context_test"), Codec.STRING,
                (stack, settingContext) -> settingContext.machinePos() + ":" + settingContext.moduleSlot(),
                (stack, value, settingContext) -> value.equals(
                        settingContext.machinePos() + ":" + settingContext.moduleSlot()),
                (stack, value, settingContext) -> appliedValue.set(value));

        ItemStack moduleStack = new ItemStack(Items.STICK);
        if (!expected.equals(setting.read(moduleStack, context))) {
            helper.fail("A setting reader should receive its machine position and module slot");
            return;
        }
        if (!setting.applyEncodedValue(moduleStack,
                setting.encodeValue(expected, helper.getLevel().registryAccess()), context)
                || !expected.equals(appliedValue.get())) {
            helper.fail("A valid setting should validate and write using the narrowed context");
            return;
        }
        helper.succeed();
    }

    /** Checks packet lookup accepts only the matching nearby Machine Info menu and interaction range.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void modulePacketMenuLookupRequiresMatchingNearbyMachineMenu(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        player.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        MachineInfoMenu machineMenu = new MachineInfoMenu(0, player.getInventory(), machine);
        player.containerMenu = machineMenu;
        if (ModulePacketHandler.getOpenMachineMenu(player, machinePos) != machineMenu) {
            helper.fail("A nearby player viewing the target machine should resolve its menu");
            return;
        }
        ModulePacketHandler.MachineMenuContext machineContext =
                ModulePacketHandler.getOpenMachineMenuContext(player, machinePos);
        if (machineContext == null || machineContext.menu() != machineMenu || machineContext.blockEntity() != machine) {
            helper.fail("Inline packet context should pair the matching menu with the live machine block entity");
            return;
        }
        player.moveTo(machinePos.getX() + 8.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        if (!ModulePacketHandler.isWithinMachineInteractionRange(player, machinePos)) {
            helper.fail("The exact eight-block interaction-range boundary should be accepted");
            return;
        }
        player.moveTo(machinePos.getX() + 8.6, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        if (ModulePacketHandler.isWithinMachineInteractionRange(player, machinePos)) {
            helper.fail("A position beyond the eight-block interaction range should be rejected");
            return;
        }
        player.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        if (ModulePacketHandler.getOpenMachineMenu(player, machinePos.above()) != null) {
            helper.fail("A menu for another machine position must not be accepted");
            return;
        }
        if (ModulePacketHandler.getOpenMachineMenuContext(player, machinePos.above()) != null) {
            helper.fail("Inline packet context must reject a different machine position");
            return;
        }

        player.moveTo(machinePos.getX() + 10.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        if (ModulePacketHandler.getOpenMachineMenu(player, machinePos) != null
                || ModulePacketHandler.getOpenMachineMenuContext(player, machinePos) != null) {
            helper.fail("A player outside the existing interaction range must not resolve the menu");
            return;
        }

        player.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        player.containerMenu = new TextInputModuleMenu(1, player.getInventory(),
                new ItemStack(ModItems.ANVIL_MODULE.get()), 0, machinePos);
        if (ModulePacketHandler.getOpenMachineMenu(player, machinePos) != null) {
            helper.fail("A different module menu must not resolve as a machine overview menu");
            return;
        }
        if (ModulePacketHandler.getOpenMachineMenuContext(player, machinePos) != null) {
            helper.fail("Inline packet context must reject a different menu type");
            return;
        }
        helper.succeed();
    }

    /** Checks shared setting validation enforces module-specific values and machine edit permissions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleSettingsUseSharedValidationAndMenuPermissions(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(helper.getLevel(), machinePos,
                helper.getLevel().getBlockState(machinePos), owner, ItemStack.EMPTY);
        machine.togglePublic();
        owner.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        MachineInfoMenu machineMenu = new MachineInfoMenu(0, owner.getInventory(), machine);
        owner.containerMenu = machineMenu;
        ItemStack anvilStack = new ItemStack(ModItems.ANVIL_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, anvilStack);
        machine.getModuleHandler().setStackInSlot(1, new ItemStack(ModItems.ANVIL_MODULE.get()));
        ITextInputModule textModule = (ITextInputModule) anvilStack.getItem();
        ModuleSetting<String> textSetting = textModule.getTextInputSetting();

        AtomicBoolean updateFactoryCalled = new AtomicBoolean();
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, (stack, registries) -> {
            updateFactoryCalled.set(true);
            return new ModulePacketHandler.SettingUpdate(
                    textSetting.id(), textSetting.encodeValue("Shared setting", registries));
        });
        if (updateFactoryCalled.get()
                || !textModule.getExistingText(machine.getModuleHandler().getStackInSlot(0)).isEmpty()) {
            helper.fail("A machine-menu setting update must be rejected before an inline target is selected");
            return;
        }
        if (!machineMenu.setActiveModuleSettingTarget(0)) {
            helper.fail("The active settings target should accept a module with an inline settings provider");
            return;
        }
        updateFactoryCalled.set(false);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 1, (stack, registries) -> {
            updateFactoryCalled.set(true);
            return new ModulePacketHandler.SettingUpdate(
                    textSetting.id(), textSetting.encodeValue("Inactive setting", registries));
        });
        if (updateFactoryCalled.get()
                || !textModule.getExistingText(machine.getModuleHandler().getStackInSlot(1)).isEmpty()) {
            helper.fail("An inactive duplicate module must not accept a setting update");
            return;
        }
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, (stack, registries) ->
                new ModulePacketHandler.SettingUpdate(
                        textSetting.id(), textSetting.encodeValue("Shared setting", registries)));
        if (!"Shared setting".equals(textModule.getExistingText(machine.getModuleHandler().getStackInSlot(0)))) {
            helper.fail("A valid text setting should be applied through the shared update path");
            return;
        }

        String originalText = textModule.getExistingText(machine.getModuleHandler().getStackInSlot(0));
        machineMenu.setActiveModuleSettingTarget(-1);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, textSetting.id(),
                textSetting.encodeValue("Closed overlay", owner.registryAccess()));
        if (!originalText.equals(textModule.getExistingText(machine.getModuleHandler().getStackInSlot(0)))) {
            helper.fail("Closing the inline configuration overlay should revoke its setting target");
            return;
        }
        machineMenu.setActiveModuleSettingTarget(0);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, textSetting.id(),
                textSetting.encodeValue("x".repeat(textModule.getMaxTextLength() + 1), owner.registryAccess()));
        CompoundTag malformedValue = new CompoundTag();
        malformedValue.putInt("value", 1);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, textSetting.id(), malformedValue);
        if (!originalText.equals(textModule.getExistingText(machine.getModuleHandler().getStackInSlot(0)))) {
            helper.fail("Invalid or malformed settings must not change the stored module value");
            return;
        }

        owner.containerMenu = new TextInputModuleMenu(1, owner.getInventory(),
                machine.getModuleHandler().getStackInSlot(0), 0, machinePos);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, textSetting.id(),
                textSetting.encodeValue("Dedicated text menu", owner.registryAccess()));
        if (!"Dedicated text menu".equals(textModule.getExistingText(machine.getModuleHandler().getStackInSlot(0)))) {
            helper.fail("The matching text-input menu should be allowed to update its module setting");
            return;
        }
        machineMenu = new MachineInfoMenu(2, owner.getInventory(), machine);
        owner.containerMenu = machineMenu;

        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.STONECUTTER_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(1, new ItemStack(ModItems.STONECUTTER_MODULE.get()));
        ProcessingModuleItem processingModule = ModItems.STONECUTTER_MODULE.get();
        ModuleSetting<ItemStack> itemSetting = processingModule.getConfigItemSetting();
        ItemStack target = new ItemStack(Items.STONE, 16);
        target.set(DataComponents.CUSTOM_NAME, Component.literal("Filter target"));
        machineMenu.setActiveModuleSettingTarget(0);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 1, itemSetting.id(),
                itemSetting.encodeValue(target, owner.registryAccess()));
        if (!processingModule.getConfigSlotItem(
                machine.getModuleHandler().getStackInSlot(1), owner.registryAccess()).isEmpty()) {
            helper.fail("An inactive duplicate processing module must not accept a config setting update");
            return;
        }
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, (stack, registries) ->
                new ModulePacketHandler.SettingUpdate(itemSetting.id(), itemSetting.encodeValue(target, registries)));
        ItemStack configured = processingModule.getConfigSlotItem(
                machine.getModuleHandler().getStackInSlot(0), owner.registryAccess());
        if (!configured.is(Items.STONE) || configured.getCount() != 1
                || !Component.literal("Filter target").equals(configured.get(DataComponents.CUSTOM_NAME))) {
            helper.fail("Item settings should preserve item components and normalize filter stacks to one");
            return;
        }

        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, itemSetting.id(),
                itemSetting.encodeValue(ItemStack.EMPTY, owner.registryAccess()));
        if (!processingModule.getConfigSlotItem(
                machine.getModuleHandler().getStackInSlot(0), owner.registryAccess()).isEmpty()) {
            helper.fail("An empty item setting should clear the stored config filter");
            return;
        }
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, itemSetting.id(),
                itemSetting.encodeValue(target, owner.registryAccess()));

        GenericModuleConfigMenu configMenu = new GenericModuleConfigMenu(3, owner.getInventory(),
                machine.getModuleHandler().getStackInSlot(0), 0, machinePos);
        owner.containerMenu = configMenu;
        ItemStack secondTarget = new ItemStack(Items.DIAMOND);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, itemSetting.id(),
                itemSetting.encodeValue(secondTarget, owner.registryAccess()));
        configured = processingModule.getConfigSlotItem(
                machine.getModuleHandler().getStackInSlot(0), owner.registryAccess());
        if (!configured.is(Items.DIAMOND)) {
            helper.fail("A matching generic module menu should be allowed to update its setting");
            return;
        }
        configMenu.removed(owner);

        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        visitor.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        visitor.containerMenu = new MachineInfoMenu(1, visitor.getInventory(), machine);
        owner.containerMenu = new MachineInfoMenu(4, owner.getInventory(), machine);
        ModulePacketHandler.applySettingUpdate(visitor, machinePos, 0, itemSetting.id(),
                itemSetting.encodeValue(new ItemStack(Items.STONE), visitor.registryAccess()));
        configured = processingModule.getConfigSlotItem(
                machine.getModuleHandler().getStackInSlot(0), owner.registryAccess());
        if (!configured.is(Items.DIAMOND)) {
            helper.fail("A visitor without machine edit permission must not update module settings");
            return;
        }

        ItemStack feederStack = new ItemStack(ModItems.FEEDER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, feederStack);
        owner.containerMenu = machineMenu;
        if (!machineMenu.setActiveModuleSettingTarget(0)) {
            helper.fail("The Feeder should be selectable for its range setting");
            return;
        }
        FeederModuleItem feederModule = (FeederModuleItem) feederStack.getItem();
        ModuleSetting<Integer> feederRangeSetting = feederModule.getAttractionRangeSetting();
        int maximumRange = Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get();
        int selectedRange = FeederModuleItem.MIN_ATTRACTION_RANGE;
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, feederRangeSetting.id(),
                feederRangeSetting.encodeValue(selectedRange, owner.registryAccess()));
        if (feederModule.getAttractionRange(machine.getModuleHandler().getStackInSlot(0)) != selectedRange) {
            helper.fail("A valid per-Feeder range setting should be applied through the shared packet path");
            return;
        }
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, feederRangeSetting.id(),
                feederRangeSetting.encodeValue(maximumRange + 1, owner.registryAccess()));
        if (feederModule.getAttractionRange(machine.getModuleHandler().getStackInSlot(0)) != selectedRange) {
            helper.fail("A Feeder range above the server maximum must be rejected");
            return;
        }
        helper.succeed();
    }

    /** Checks Filter mode changes use shared validation and reject out-of-range values.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterModeUsesSharedModuleSettingValidation(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(helper.getLevel(), machinePos,
                helper.getLevel().getBlockState(machinePos), owner, ItemStack.EMPTY);
        owner.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, filterStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, owner.getInventory(), filterStack, 0, machinePos);
        owner.containerMenu = menu;

        FilterModuleItem filterModule = (FilterModuleItem) filterStack.getItem();
        ModuleSetting<Integer> modeSetting = filterModule.getFilterModeSetting();
        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, modeSetting.id(),
                modeSetting.encodeValue(FilterModuleItem.FilterMode.BLACKLIST.ordinal(), owner.registryAccess()));
        if (FilterModuleItem.getFilterMode(machine.getModuleHandler().getStackInSlot(0))
                != FilterModuleItem.FilterMode.BLACKLIST) {
            helper.fail("A valid Filter mode should be applied through the shared setting path");
            return;
        }

        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, modeSetting.id(),
                modeSetting.encodeValue(FilterModuleItem.FilterMode.values().length, owner.registryAccess()));
        if (FilterModuleItem.getFilterMode(machine.getModuleHandler().getStackInSlot(0))
                != FilterModuleItem.FilterMode.BLACKLIST) {
            helper.fail("An out-of-range Filter mode must be rejected without changing the saved mode");
            return;
        }

        menu.removed(owner);
        helper.succeed();
    }

    /** Checks Redstone Control setting updates accept supported modes and reject unsupported ones.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void redstoneControlModeUsesSharedModuleSettingValidation(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(helper.getLevel(), machinePos,
                helper.getLevel().getBlockState(machinePos), owner, ItemStack.EMPTY);
        owner.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        BaseModuleItem module = (BaseModuleItem) ModItems.SMELTING_MODULE.get();
        ItemStack moduleStack = new ItemStack(module);
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        MachineInfoMenu menu = new MachineInfoMenu(0, owner.getInventory(), machine, 0);
        owner.containerMenu = menu;

        ModuleSetting<Integer> modeSetting = module.getRedstoneControlModeSetting();
        if (module.getModuleSetting(modeSetting.id()) != modeSetting) {
            helper.fail("Processing modules should expose the shared Redstone Control setting");
            return;
        }

        for (RedstoneControlMode mode : new RedstoneControlMode[]{
                RedstoneControlMode.IGNORE,
                RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW
        }) {
            ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, modeSetting.id(),
                    modeSetting.encodeValue(mode.getId(), owner.registryAccess()));
            if (module.getRedstoneControlMode(machine.getModuleHandler().getStackInSlot(0)) != mode) {
                helper.fail("A supported Redstone Control mode should apply through the shared setting path");
                return;
            }
        }

        ModulePacketHandler.applySettingUpdate(owner, machinePos, 0, modeSetting.id(),
                modeSetting.encodeValue(RedstoneControlMode.PULSE.getId(), owner.registryAccess()));
        if (module.getRedstoneControlMode(machine.getModuleHandler().getStackInSlot(0))
                != RedstoneControlMode.LOW) {
            helper.fail("A mode unsupported by this module must be rejected without changing its saved mode");
            return;
        }

        menu.removed(owner);
        helper.succeed();
    }

    /** Checks closing a generic module menu saves Filter inventory contents through its provider.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void genericMenuDelegatesFilterPersistenceToProvider(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.FILTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, player.getInventory(), moduleStack, 0, machinePos);
        menu.slots.get(0).set(new ItemStack(Items.DIAMOND));

        menu.removed(player);

        ItemStack savedModule = machine.getModuleHandler().getStackInSlot(0);
        ItemStackHandler savedInventory = FilterModuleItem.getFilterInventory(
                savedModule, helper.getLevel().registryAccess());
        if (!savedInventory.getStackInSlot(0).is(Items.DIAMOND)) {
            helper.fail("Closing the generic menu should let the Filter Module save its current slot contents");
            return;
        }

        helper.succeed();
    }

    /** Checks ordinary clicks and shift-clicks treat filled containers as item filters, while empty-cursor clicks clear entries.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterMenuDistinguishesItemFiltersFromFluidSamples(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.FILTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, player.getInventory(), moduleStack, 0, machinePos);
        player.containerMenu = menu;

        ItemStack waterBuckets = new ItemStack(Items.WATER_BUCKET);
        menu.setCarried(waterBuckets);

        FilterModuleItem filterModule = (FilterModuleItem) moduleStack.getItem();
        filterModule.handleMenuClick(menu, 0, 0, ClickType.PICKUP, player);
        if (!FilterModuleItem.getFluidFilterSample(menu.getModuleStack(), 0,
                        helper.getLevel().registryAccess()).isEmpty()
                || !menu.slots.get(0).getItem().is(Items.WATER_BUCKET)
                || menu.getCarried().getCount() != 1) {
            helper.fail("An ordinary click should add a filled container as an item filter and leave the cursor unchanged");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        filterModule.handleMenuClick(menu, 0, 0, ClickType.PICKUP, player);
        player.getInventory().setItem(9, waterBuckets.copy());
        menu.clicked(menu.getModuleSlotCount(), 0, ClickType.QUICK_MOVE, player);
        FluidStack sampled = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 0, helper.getLevel().registryAccess());
        if (!sampled.isEmpty()
                || !menu.slots.get(0).getItem().is(Items.WATER_BUCKET)
                || !player.getInventory().getItem(9).is(Items.WATER_BUCKET)) {
            helper.fail("Shift-clicking a filled container should add it as an item filter without sampling its fluid");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        filterModule.handleMenuClick(menu, 0, 0, ClickType.PICKUP, player);
        player.getInventory().setItem(10, new ItemStack(Items.STONE));
        filterModule.handleQuickMove(menu, player, menu.getModuleSlotCount() + 1);
        if (!menu.slots.get(0).getItem().is(Items.STONE)
                || !FilterModuleItem.getFluidFilterSample(menu.getModuleStack(), 0,
                helper.getLevel().registryAccess()).isEmpty()) {
            helper.fail("Shift-clicking a non-fluid item should continue to add an item filter");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        filterModule.handleMenuClick(menu, 0, 0, ClickType.PICKUP, player);
        if (!FilterModuleItem.getFluidFilterSample(menu.getModuleStack(), 0,
                helper.getLevel().registryAccess()).isEmpty()) {
            helper.fail("Clicking a filter slot with an empty cursor should clear its entry");
            return;
        }
        menu.removed(player);
        helper.succeed();
    }

    /** Checks drag actions across Filter slots apply filter clicks without consuming the carried stack.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterMenuDragAppliesClickActionsToFilterSlots(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.FILTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, player.getInventory(), moduleStack, 0, machinePos);
        player.containerMenu = menu;

        ItemStack carriedItems = new ItemStack(Items.STONE, 8);
        menu.setCarried(carriedItems);
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_START,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        quickCraft(menu, 0, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        quickCraft(menu, 1, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_END,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        if (!menu.slots.get(0).getItem().is(Items.STONE)
                || !menu.slots.get(1).getItem().is(Items.STONE)
                || menu.getCarried().getCount() != 8) {
            helper.fail("Left-click dragging across filter slots should apply the item-filter action without consuming the cursor stack");
            return;
        }

        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_START,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        quickCraft(menu, 0, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        quickCraft(menu, 1, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_END,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        FluidStack firstSample = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 0, helper.getLevel().registryAccess());
        FluidStack secondSample = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 1, helper.getLevel().registryAccess());
        if (firstSample.isEmpty() || secondSample.isEmpty()
                || !menu.slots.get(0).getItem().isEmpty() || !menu.slots.get(1).getItem().isEmpty()
                || !menu.getCarried().is(Items.WATER_BUCKET)) {
            helper.fail("Right-click dragging across filter slots should sample fluid like right-clicking without consuming the container");
            return;
        }
        helper.succeed();
    }

    /** Checks dragging over player inventory slots retains normal container-menu handling.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterMenuInventoryDragUsesVanillaHandling(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.FILTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, player.getInventory(), moduleStack, 0, machinePos);
        player.containerMenu = menu;

        menu.setCarried(new ItemStack(Items.STONE, 8));
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_START,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        quickCraft(menu, menu.getModuleSlotCount(), AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        quickCraft(menu, menu.getModuleSlotCount() + 1, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_END,
                AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE, player);
        if (menu.slots.get(menu.getModuleSlotCount()).getItem().getCount() != 4
                || menu.slots.get(menu.getModuleSlotCount() + 1).getItem().getCount() != 4
                || !menu.getCarried().isEmpty()) {
            helper.fail("Left-click dragging across player inventory slots should use vanilla even distribution");
            return;
        }

        menu.setCarried(new ItemStack(Items.STONE, 4));
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_START,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        quickCraft(menu, menu.getModuleSlotCount() + 2, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        quickCraft(menu, menu.getModuleSlotCount() + 3, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        quickCraft(menu, -1, AbstractContainerMenu.QUICKCRAFT_HEADER_END,
                AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY, player);
        if (menu.slots.get(menu.getModuleSlotCount() + 2).getItem().getCount() != 1
                || menu.slots.get(menu.getModuleSlotCount() + 3).getItem().getCount() != 1
                || menu.getCarried().getCount() != 2) {
            helper.fail("Right-click dragging across player inventory slots should use vanilla one-item distribution");
            return;
        }
        helper.succeed();
    }

    /** Checks right-click sampling records fluid from cursor-held containers without consuming them.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterMenuSamplesFluidFromCursorHeldContainers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.FILTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, player.getInventory(), moduleStack, 0, machinePos);
        player.containerMenu = menu;

        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        menu.clicked(0, 1, ClickType.PICKUP, player);
        FluidStack sampledWaterBucket = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 0, helper.getLevel().registryAccess());
        if (sampledWaterBucket.isEmpty() || sampledWaterBucket.getFluid() != Fluids.WATER
                || !menu.slots.get(0).getItem().isEmpty() || !menu.getCarried().is(Items.WATER_BUCKET)) {
            helper.fail("Right-clicking a cursor-held water bucket should sample water without consuming the bucket");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        menu.clicked(0, 1, ClickType.QUICK_MOVE, player);
        FluidStack sampledModifiedClick = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 0, helper.getLevel().registryAccess());
        if (sampledModifiedClick.isEmpty() || sampledModifiedClick.getFluid() != Fluids.WATER
                || !menu.slots.get(0).getItem().isEmpty() || !menu.getCarried().is(Items.WATER_BUCKET)) {
            helper.fail("A right-click dispatched as QUICK_MOVE should sample fluid instead of adding the container item");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        ItemStack waterBottle = new ItemStack(Items.POTION);
        waterBottle.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
        menu.setCarried(waterBottle.copy());
        menu.clicked(0, 1, ClickType.PICKUP, player);
        FluidStack sampledWaterBottle = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 0, helper.getLevel().registryAccess());
        if (sampledWaterBottle.isEmpty() || sampledWaterBottle.getFluid() != Fluids.WATER
                || sampledWaterBottle.getAmount() != 250 || !menu.slots.get(0).getItem().isEmpty()
                || !menu.getCarried().is(Items.POTION)) {
            helper.fail("Right-clicking a cursor-held Water Bottle should sample 250 mB of water without consuming it");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.setCarried(new ItemStack(Items.EXPERIENCE_BOTTLE));
        menu.clicked(0, 1, ClickType.PICKUP, player);
        FluidStack sampledExperienceBottle = FilterModuleItem.getFluidFilterSample(
                menu.getModuleStack(), 0, helper.getLevel().registryAccess());
        if (sampledExperienceBottle.isEmpty() || sampledExperienceBottle.getFluid() != ModFluids.EXPERIENCE.get()
                || sampledExperienceBottle.getAmount() != 140 || !menu.slots.get(0).getItem().isEmpty()
                || !menu.getCarried().is(Items.EXPERIENCE_BOTTLE)) {
            helper.fail("Right-clicking a cursor-held Bottle o' Enchanting should sample 140 mB of XP fluid without consuming it");
            return;
        }

        menu.removed(player);
        helper.succeed();
    }

    /** Checks module menu provider callbacks receive the configured target and context-based menu access.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleMenuContextCallbacksReceiveConfiguredTarget(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.FEEDER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(
                0, player.getInventory(), moduleStack, 0, machinePos);
        AtomicBoolean slotsReceivedIndex = new AtomicBoolean();
        AtomicBoolean saveCalled = new AtomicBoolean();
        AtomicBoolean clickCalled = new AtomicBoolean();
        IModuleMenuProvider provider = new IModuleMenuProvider() {
            /** Records whether slot construction receives the configured module index. */
            @Override
            public void addModuleSlots(Inventory playerInventory, ItemStack stack, BlockPos pos,
                                      Consumer<Slot> slotAdder, int moduleSlotIndex) {
                slotsReceivedIndex.set(moduleSlotIndex == 0);
            }

            /** Records whether menu persistence receives the active menu context. */
            @Override
            public void saveMenuData(IModuleMenuContext context, HolderLookup.Provider registries) {
                saveCalled.set(context == menu);
            }

            /** Records whether click handling receives the active menu context. */
            @Override
            public void handleMenuClick(IModuleMenuContext context, int slotId, int button,
                                        ClickType clickType, Player clicker) {
                clickCalled.set(context == menu);
            }

            /** Returns a marker item only when quick-move handling receives the active menu context. */
            @Override
            public ItemStack handleQuickMove(IModuleMenuContext context, Player clicker, int index) {
                return context == menu ? new ItemStack(Items.APPLE) : ItemStack.EMPTY;
            }
        };

        IModuleMenuContext context = menu;
        provider.addModuleSlots(player.getInventory(), moduleStack, machinePos, ignored -> {}, 0);
        provider.saveMenuData(context, player.registryAccess());
        provider.handleMenuClick(context, 0, 0, ClickType.PICKUP, player);
        ItemStack quickMoveResult = provider.handleQuickMove(context, player, 0);
        if (!slotsReceivedIndex.get() || !saveCalled.get() || !clickCalled.get()
                || !quickMoveResult.is(Items.APPLE)) {
            helper.fail("Module menu providers should receive the slot index and context-based callbacks");
            return;
        }
        if (!context.getBlockPos().equals(machinePos) || context.getSlotIndexInMachine() != 0
                || context.getModuleStack().getItem() != ModItems.FEEDER_MODULE.get()) {
            helper.fail("The generic menu context should expose its configured module target");
            return;
        }
        helper.succeed();
    }

    /** Checks multiple config viewers are tracked independently and removed when their module leaves the grid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void moduleConfigViewerTrackingSupportsMultiplePlayersAndClearsOnRemoval(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        Player firstViewer = helper.makeMockPlayer(GameType.SURVIVAL);
        Player secondViewer = helper.makeMockPlayer(GameType.SURVIVAL);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.FEEDER_MODULE.get()));
        if (!machine.addModuleConfigViewer(0, firstViewer)
                || !machine.addModuleConfigViewer(0, secondViewer)
                || !machine.addModuleConfigViewer(0, firstViewer)
                || !machine.hasModuleConfigViewer(0, firstViewer)
                || !machine.hasModuleConfigViewers(0)) {
            helper.fail("Each configured viewer should be tracked, and duplicate registration should be safe");
            return;
        }

        machine.removeModuleConfigViewer(0, firstViewer);
        if (machine.hasModuleConfigViewer(0, firstViewer)
                || !machine.hasModuleConfigViewer(0, secondViewer)
                || !machine.hasModuleConfigViewers(0)) {
            helper.fail("Removing one viewer should leave other viewers registered");
            return;
        }

        machine.getModuleHandler().setStackInSlot(0, ItemStack.EMPTY);
        if (machine.hasModuleConfigViewers(0)) {
            helper.fail("Removing the configured module should clear its viewer registrations");
            return;
        }
        helper.succeed();
    }

    /** Checks a generic menu with no module-owned slots leaves player inventory slots accessible.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void genericMenuWithoutModuleSlotsKeepsPlayerInventoryAccessible(GameTestHelper helper) {
        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        machine.togglePublic();
        ItemStack feederStack = new ItemStack(ModItems.FEEDER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, feederStack);
        visitor.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);
        visitor.getInventory().setItem(9, new ItemStack(Items.WHEAT));
        GenericModuleConfigMenu menu = new GenericModuleConfigMenu(0, visitor.getInventory(), feederStack, 0, machinePos);
        visitor.containerMenu = menu;

        menu.clicked(0, 0, ClickType.PICKUP, visitor);

        if (!menu.getCarried().is(Items.WHEAT)) {
            helper.fail("A menu with no module-owned slots must not treat player inventory as protected module slots");
            return;
        }
        helper.succeed();
    }

    /** Checks closing a generic Redstone menu persists its circuit inventory through the provider.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void genericMenuDelegatesRedstonePersistenceToProvider(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        RedstoneConfigMenu menu = new RedstoneConfigMenu(
                ModMenuTypes.REDSTONE_MODULE_CONFIG_MENU.get(),
                0, player.getInventory(), moduleStack, 0, machinePos);
        menu.slots.get(RedstoneCircuit.GRID_SIZE - 1).set(new ItemStack(Items.REDSTONE_TORCH));

        menu.removed(player);

        ItemStack savedModule = machine.getModuleHandler().getStackInSlot(0);
        ItemStackHandler savedInventory = RedstoneModuleItem.getRedstoneInventory(
                savedModule, helper.getLevel().registryAccess());
        if (!savedInventory.getStackInSlot(RedstoneCircuit.GRID_SIZE - 1).is(Items.REDSTONE_TORCH)) {
            helper.fail("Closing the generic menu should let the Redstone Module save its current grid contents");
            return;
        }

        helper.succeed();
    }

    /** Checks visitors can view private Redstone contents but cannot take or quick-move components.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void privateRedstoneMenuBlocksVisitorItemTransfers(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(helper.getLevel(), machinePos,
                helper.getLevel().getBlockState(machinePos), owner, ItemStack.EMPTY);
        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(
                moduleStack, helper.getLevel().registryAccess());
        inventory.setStackInSlot(0, new ItemStack(Items.REDSTONE_TORCH));
        RedstoneModuleItem.saveRedstoneInventory(moduleStack, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        machine.togglePublic();

        RedstoneConfigMenu menu = new RedstoneConfigMenu(
                ModMenuTypes.REDSTONE_MODULE_CONFIG_MENU.get(),
                0, visitor.getInventory(), moduleStack, 0, machinePos);
        if (!menu.slots.get(0).getItem().is(Items.REDSTONE_TORCH)) {
            helper.fail("A visitor should still be able to view private module item slots");
            return;
        }

        menu.clicked(0, 0, ClickType.PICKUP, visitor);
        if (!menu.getCarried().isEmpty() || !menu.slots.get(0).getItem().is(Items.REDSTONE_TORCH)) {
            helper.fail("A visitor should not be able to remove a Redstone component from a private module");
            return;
        }

        ItemStack moved = menu.quickMoveStack(visitor, 0);
        if (!moved.isEmpty() || !menu.slots.get(0).getItem().is(Items.REDSTONE_TORCH)) {
            helper.fail("A visitor should not be able to quick-move a Redstone component from a private module");
            return;
        }

        menu.removed(visitor);
        ItemStack savedModule = machine.getModuleHandler().getStackInSlot(0);
        ItemStackHandler savedInventory = RedstoneModuleItem.getRedstoneInventory(
                savedModule, helper.getLevel().registryAccess());
        if (!savedInventory.getStackInSlot(0).is(Items.REDSTONE_TORCH)) {
            helper.fail("Closing a read-only private module screen should not discard its contents");
            return;
        }

        helper.succeed();
    }

    /** Checks simultaneous Redstone menus share one live inventory rather than stale snapshots.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void simultaneousRedstoneMenusShareItemInventory(GameTestHelper helper) {
        Player playerA = helper.makeMockPlayer(GameType.SURVIVAL);
        Player playerB = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(
                moduleStack, helper.getLevel().registryAccess());
        inventory.setStackInSlot(0, new ItemStack(Items.REDSTONE_TORCH));
        RedstoneModuleItem.saveRedstoneInventory(moduleStack, inventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        RedstoneConfigMenu menuA = new RedstoneConfigMenu(
                ModMenuTypes.REDSTONE_MODULE_CONFIG_MENU.get(),
                0, playerA.getInventory(), moduleStack, 0, machinePos);
        RedstoneConfigMenu menuB = new RedstoneConfigMenu(
                ModMenuTypes.REDSTONE_MODULE_CONFIG_MENU.get(),
                1, playerB.getInventory(), moduleStack, 0, machinePos);

        menuA.clicked(0, 0, ClickType.PICKUP, playerA);

        if (!menuA.getCarried().is(Items.REDSTONE_TORCH)) {
            helper.fail("The first open menu should pick up the redstone component");
            return;
        }
        if (!menuB.slots.get(0).getItem().isEmpty()) {
            helper.fail("A second open menu must not retain a stale copy of an item already taken by another player");
            return;
        }
        menuB.clicked(0, 0, ClickType.PICKUP, playerB);
        menuA.removed(playerA);
        menuB.removed(playerB);
        ItemStackHandler savedInventory = RedstoneModuleItem.getRedstoneInventory(
                machine.getModuleHandler().getStackInSlot(0), helper.getLevel().registryAccess());
        if (!savedInventory.getStackInSlot(0).isEmpty()) {
            helper.fail("The shared server inventory should persist the component removal");
            return;
        }
        helper.succeed();
    }

    /** Sends one quick-craft stage through the menu's normal click handler.
     *
     * @param menu generic module configuration menu
     * @param slotId menu slot index, or a negative ID for the quick-craft header/finalization stage
     * @param header quick-craft phase mask
     * @param type quick-craft distribution type
     * @param player player performing the drag
     */
    private static void quickCraft(GenericModuleConfigMenu menu, int slotId, int header, int type, Player player) {
        int button = AbstractContainerMenu.getQuickcraftMask(header, type);
        menu.clicked(slotId, button, ClickType.QUICK_CRAFT, player);
    }
}