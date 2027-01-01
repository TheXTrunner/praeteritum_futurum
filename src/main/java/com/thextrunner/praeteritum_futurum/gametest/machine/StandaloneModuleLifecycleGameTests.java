package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.IItemHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMachineLifecycle;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMachineRedstone;
import com.thextrunner.praeteritum_futurum.api.module.IModuleOverviewTooltip;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.inventory.SingleSlotItemHandler;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.network.ModulePacketHandler;
import com.thextrunner.praeteritum_futurum.screen.TextInputModuleMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import java.util.ArrayList;
import java.util.List;

/** GameTests for standalone module implementations using shared lifecycle and extension APIs. */
@PrefixGameTestTemplate(false)
public class StandaloneModuleLifecycleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int MODULE_SLOT = 13;

    /** Creates the standalone module lifecycle GameTest suite. */
    public StandaloneModuleLifecycleGameTests() {
    }

    /** Checks unregistered standalone handlers receive machine lifecycle, I/O, tick, and redstone callbacks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void standaloneHandlersRunThroughMachineLifecycle(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        Level level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        Item lifecycleModule = ModItems.GAMETEST_LIFECYCLE_MODULE.get();
        if (!(lifecycleModule instanceof IModuleIoHandler)
                || !(lifecycleModule instanceof IModuleTickHandler)
                || !(lifecycleModule instanceof IModuleMachineRedstone)
                || lifecycleModule instanceof BaseModuleItem) {
            helper.fail("The test module should implement lifecycle hooks directly on Item");
            return;
        }

        LifecycleTrace trace = new LifecycleTrace(level, machinePos, machine, lifecycleModule, MODULE_SLOT);
        machine.getModuleHandler().setStackInSlot(MODULE_SLOT, new ItemStack(lifecycleModule));
        machine.setModuleObject(MODULE_SLOT, trace);

        runAtTransferTick(helper, () -> {
            trace.reset();
            MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
            if (!trace.contextIsValid()) {
                helper.fail("Standalone lifecycle handlers should receive their installed item, slot, and machine");
                return;
            }
            if (!trace.calls().equals(List.of("machine-lifecycle", "io-input", "participates", "tick-input",
                    "redstone-gate", "tick", "machine-redstone-tick", "io-output"))) {
                helper.fail("slot53 callbacks=" + trace.calls());
                return;
            }

            trace.setParticipating(false);
            trace.reset();
            MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
            if (!trace.calls().equals(List.of("machine-lifecycle", "io-input", "participates",
                    "machine-redstone-tick", "io-output"))) {
                helper.fail("A non-participating module should skip input, redstone, and processing callbacks; got "
                        + trace.calls());
                return;
            }

            trace.setParticipating(true);
            trace.setControlSatisfied(false);
            trace.reset();
            MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
            if (!trace.calls().equals(List.of("machine-lifecycle", "io-input", "participates", "tick-input",
                    "redstone-gate", "machine-redstone-tick", "io-output"))) {
                helper.fail("A denied redstone gate should skip processing but preserve IO and input callbacks; got "
                        + trace.calls());
                return;
            }
            trace.reset();
            machine.runModuleRemovalHooks((net.minecraft.server.level.ServerLevel) level);
            if (!trace.contextIsValid() || !trace.calls().equals(List.of("before-removal"))) {
                helper.fail("The machine should dispatch its pre-removal lifecycle hook to standalone modules; got "
                        + trace.calls());
                return;
            }
            trace.reset();
            machine.notifyModuleRedstoneNeighborChanged(level, machinePos);
            machine.tickScheduledModuleRedstoneCircuits((net.minecraft.server.level.ServerLevel) level, machinePos);
            if (!trace.contextIsValid()
                    || !trace.calls().equals(List.of("machine-redstone-neighbor", "machine-redstone-scheduled"))) {
                helper.fail("Machine redstone events should dispatch to standalone modules; got " + trace.calls());
                return;
            }
            helper.succeed();
        });
    }

    /** Checks standalone lifecycle dispatch works at the final Advanced Framework module slot.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void standaloneModuleLifecycleWorksAtAdvancedFrameworkSlot53(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        Level level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.ADVANCED_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Advanced Framework must create the shared machine block entity");
            return;
        }

        int moduleSlot = 53;
        Item lifecycleModule = ModItems.GAMETEST_LIFECYCLE_MODULE.get();
        if (machine.getModuleHandler().getSlots() != 54 || machine.getInventoryHandler().getSlots() != 54
                || !(lifecycleModule instanceof IModuleIoHandler)
                || !(lifecycleModule instanceof IModuleTickHandler)
                || !(lifecycleModule instanceof IModuleMachineRedstone)
                || lifecycleModule instanceof BaseModuleItem) {
            helper.fail("Advanced Framework slot 53 should accept standalone API modules in the paired 54-slot grid");
            return;
        }

        LifecycleTrace trace = new LifecycleTrace(level, machinePos, machine, lifecycleModule, moduleSlot);
        machine.getModuleHandler().setStackInSlot(moduleSlot, new ItemStack(lifecycleModule));
        machine.setModuleObject(moduleSlot, trace);

        runAtTransferTick(helper, () -> {
            trace.reset();
            MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
            if (!trace.contextIsValid() || !trace.calls().equals(List.of("machine-lifecycle", "io-input", "participates",
                    "tick-input", "redstone-gate", "tick", "machine-redstone-tick", "io-output"))) {
                helper.fail("slot53 callbacks=" + trace.calls());
                return;
            }
            helper.succeed();
        });
    }

    /** Checks standalone modules can use shared settings validation and item-handler hooks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void standaloneModuleUsesSharedSettingsAndItemHandlerHooks(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        Level level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        ModBlocks.MACHINE_FRAMEWORK.get().setPlacedBy(level, machinePos,
                level.getBlockState(machinePos), owner, ItemStack.EMPTY);
        machine.togglePublic();
        owner.moveTo(machinePos.getX() + 0.5, machinePos.getY() + 0.5, machinePos.getZ() + 0.5);

        Item moduleItem = ModItems.GAMETEST_LIFECYCLE_MODULE.get();
        if (!(moduleItem instanceof ITextInputModule textModule)
                || !(moduleItem instanceof IItemHandlerModule)
                || moduleItem instanceof BaseModuleItem) {
            helper.fail("The standalone example should expose settings and item handling without a module base class");
            return;
        }

        ItemStack moduleStack = new ItemStack(moduleItem);
        machine.getModuleHandler().setStackInSlot(MODULE_SLOT, moduleStack);
        machine.setModuleObject(MODULE_SLOT,
                new LifecycleTrace(level, machinePos, machine, moduleItem, MODULE_SLOT));
        owner.containerMenu = new TextInputModuleMenu(1, owner.getInventory(), moduleStack, MODULE_SLOT, machinePos);
        ModulePacketHandler.applySettingUpdate(owner, machinePos, MODULE_SLOT, ITextInputModule.TEXT_SETTING_ID,
                textModule.getTextInputSetting().encodeValue("Addon setting", owner.registryAccess()));
        if (!"Addon setting".equals(textModule.getExistingText(machine.getModuleHandler().getStackInSlot(MODULE_SLOT)))) {
            helper.fail("A direct Item module should update its setting through the shared packet path");
            return;
        }

        ModulePacketHandler.applySettingUpdate(owner, machinePos, MODULE_SLOT, ITextInputModule.TEXT_SETTING_ID,
                textModule.getTextInputSetting().encodeValue("x".repeat(textModule.getMaxTextLength() + 1),
                        owner.registryAccess()));
        if (!"Addon setting".equals(textModule.getExistingText(machine.getModuleHandler().getStackInSlot(MODULE_SLOT)))) {
            helper.fail("The shared setting path should reject values outside the module's validation limit");
            return;
        }

        IItemHandler handler = machine.getItemHandlerForSide(Direction.NORTH);
        if (handler == null || handler.getSlots() != 1) {
            helper.fail("The machine's external automation handler should discover the direct Item module");
            return;
        }
        handler.insertItem(0, new ItemStack(Items.APPLE, 3), false);
        if (machine.getInventoryHandler().getStackInSlot(MODULE_SLOT).getCount() != 3) {
            helper.fail("The module's exposed handler should delegate to its configured machine inventory slot");
            return;
        }

        helper.succeed();
    }

    /** Repeats the delayed check until the configured machine I/O transfer tick, then runs the action.
     *
     * @param helper active GameTest fixture and scheduler
     * @param action assertion or setup action to run at the transfer tick
     */
    private static void runAtTransferTick(GameTestHelper helper, Runnable action) {
        helper.runAfterDelay(1, () -> {
            if (helper.getLevel().getGameTime() % Config.getIoTransferTickRate() == 0) {
                action.run();
            } else {
                runAtTransferTick(helper, action);
            }
        });
    }

    /** Captures standalone-module callback order and validates each callback's supplied context. */
    private static final class LifecycleTrace {
        private final Level expectedLevel;
        private final BlockPos expectedPos;
        private final MachineFrameworkBlockEntity expectedMachine;
        private final Item expectedItem;
        private final int expectedSlot;
        private final List<String> calls = new ArrayList<>();
        private boolean contextIsValid = true;
        private boolean participating = true;
        private boolean controlSatisfied = true;

        /** Creates a callback trace bound to the expected machine, module item, and grid slot.
         *
         * @param expectedLevel level expected in lifecycle callbacks
         * @param expectedPos machine position expected in lifecycle callbacks
         * @param expectedMachine block entity expected in module callbacks
         * @param expectedItem installed module item expected in callbacks
         * @param expectedSlot installed module slot expected in callbacks
         */
        private LifecycleTrace(Level expectedLevel, BlockPos expectedPos, MachineFrameworkBlockEntity expectedMachine,
                               Item expectedItem, int expectedSlot) {
            this.expectedLevel = expectedLevel;
            this.expectedPos = expectedPos;
            this.expectedMachine = expectedMachine;
            this.expectedItem = expectedItem;
            this.expectedSlot = expectedSlot;
        }

        /** Records a callback and checks its level, position, machine, slot, and module stack.
         *
         * @param callback callback label appended to the ordered trace
         * @param level level supplied to the callback
         * @param pos machine position supplied to the callback
         * @param machine machine block entity supplied to the callback
         * @param slotIndex module slot supplied to the callback
         * @param stack module stack supplied to the callback
         */
        private void record(String callback, Level level, BlockPos pos, MachineFrameworkBlockEntity machine,
                            int slotIndex, ItemStack stack) {
            contextIsValid &= level == expectedLevel && expectedPos.equals(pos) && machine == expectedMachine
                    && slotIndex == expectedSlot && stack.getItem() == expectedItem;
            calls.add(callback);
        }

        /** Records a callback and checks the module, slot, and machine context it received.
         *
         * @param callback callback label appended to the ordered trace
         * @param machine machine block entity supplied to the callback
         * @param slotIndex module slot supplied to the callback
         * @param stack module stack supplied to the callback
         */
        private void record(String callback, MachineFrameworkBlockEntity machine, int slotIndex,
                            ItemStack stack) {
            contextIsValid &= machine == expectedMachine && slotIndex == expectedSlot
                    && stack.getItem() == expectedItem;
            calls.add(callback);
        }

        /** Clears recorded callback names and restores the context-valid flag. */
        private void reset() {
            calls.clear();
            contextIsValid = true;
        }

        /** Returns callback labels in the order they were observed.
         *
         * @return ordered callback labels
         */
        private List<String> calls() {
            return calls;
        }

        /** Reports whether callbacks received the expected machine, slot, and module stack.
         *
         * @return whether all recorded callback contexts matched
         */
        private boolean contextIsValid() {
            return contextIsValid;
        }

        /** Sets the test result returned by the module-tick participation callback.
         *
         * @param participating whether the module should participate in processing ticks
         */
        private void setParticipating(boolean participating) {
            this.participating = participating;
        }

        /** Sets the test result returned by the module's redstone-control callback.
         *
         * @param controlSatisfied whether the redstone gate should permit processing
         */
        private void setControlSatisfied(boolean controlSatisfied) {
            this.controlSatisfied = controlSatisfied;
        }
    }

    /** Test-only module that implements lifecycle hooks without being registered as mod content. */
    public static final class StandaloneLifecycleTestModuleItem extends Item
            implements IItemHandlerModule, IModuleFamily, IModuleIoHandler, IModuleOverviewTooltip,
            IModuleTickHandler, IModuleMachineLifecycle, IModuleMachineRedstone, ITextInputModule {
        private static final String TEXT_KEY = "AddonText";
        private ModuleFamily declaredFamily;

        /** Creates the test module with the supplied item properties.
         *
         * @param properties item properties supplied by the test fixture
         */
        public StandaloneLifecycleTestModuleItem(Properties properties) {
            super(properties);
        }

        /** Returns the module family configured by the test. */
        @Override
        public ModuleFamily getModuleFamily() {
            return declaredFamily;
        }

        /** Sets the test module's declared family for family-filtering assertions.
         *
         * @param family module family declared by this test fixture
         */
        public void setDeclaredFamilyForTest(ModuleFamily family) {
            declaredFamily = family;
        }

        /** Exposes the module's paired machine inventory slot through a single-slot wrapper. */
        @Override
        public IItemHandlerModifiable getItemHandlerForSide(Level level, BlockPos pos,
                                                             MachineFrameworkBlockEntity blockEntity,
                                                             int slotIndex, ItemStack stack, Direction side) {
            return new SingleSlotItemHandler(blockEntity.getInventoryHandler(), slotIndex);
        }

        /** Returns the label displayed for the test module's text setting. */
        @Override
        public Component getTextInputLabel() {
            return Component.literal("Addon setting");
        }

        /** Returns a compact tooltip identifying the test module's configured value. */
        @Override
        public List<Component> getMachineOverviewTooltip(ItemStack stack) {
            return List.of(Component.literal("Addon setting"));
        }

        /** Reads the text setting saved on the module stack.
         *
         * @param stack module stack containing the setting
         * @return saved text, or an empty string when no value is stored
         */
        @Override
        public String getExistingText(ItemStack stack) {
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            return customData == null ? "" : customData.copyTag().getString(TEXT_KEY);
        }

        /** Returns the maximum text length used by setting validation.
         *
         * @return maximum accepted character count
         */
        @Override
        public int getMaxTextLength() {
            return 24;
        }

        /** Saves the text setting, removing its key when the supplied value is empty.
         *
         * @param stack module stack to update
         * @param text text value to save
         */
        @Override
        public void setText(ItemStack stack, String text) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                if (text.isEmpty()) {
                    tag.remove(TEXT_KEY);
                } else {
                    tag.putString(TEXT_KEY, text);
                }
            });
        }

        /** Retrieves this module slot's callback trace, failing if the fixture was not installed.
         *
         * @param machine machine that owns the test module
         * @param slotIndex installed module slot
         * @return trace associated with that slot
         */
        private LifecycleTrace getTrace(MachineFrameworkBlockEntity machine, int slotIndex) {
            LifecycleTrace trace = machine.getModuleObject(slotIndex, LifecycleTrace.class);
            if (trace == null) {
                throw new IllegalStateException("Lifecycle GameTest trace is not installed");
            }
            return trace;
        }

        /** Records the machine-level server tick callback. */
        @Override
        public void onMachineServerTick(net.minecraft.server.level.ServerLevel level, BlockPos machinePos,
                                        MachineFrameworkBlockEntity machine, int moduleSlot, ItemStack moduleStack) {
            getTrace(machine, moduleSlot).record("machine-lifecycle", level, machinePos, machine, moduleSlot,
                    moduleStack);
        }

        /** Records the callback that runs immediately before the machine is removed. */
        @Override
        public void onBeforeMachineRemoval(net.minecraft.server.level.ServerLevel level, BlockPos machinePos,
                                           MachineFrameworkBlockEntity machine, int moduleSlot, ItemStack moduleStack) {
            getTrace(machine, moduleSlot).record("before-removal", level, machinePos, machine, moduleSlot,
                    moduleStack);
        }

        /** Records the machine redstone tick callback. */
        @Override
        public void tickMachineRedstone(Level level, BlockPos machinePos,
                                        MachineFrameworkBlockEntity machine, int moduleSlot, ItemStack moduleStack) {
            getTrace(machine, moduleSlot).record("machine-redstone-tick", level, machinePos, machine, moduleSlot,
                    moduleStack);
        }

        /** Records a neighbor-triggered machine redstone callback. */
        @Override
        public void onMachineRedstoneNeighborChanged(Level level, BlockPos machinePos,
                                                     MachineFrameworkBlockEntity machine, int moduleSlot,
                                                     ItemStack moduleStack) {
            getTrace(machine, moduleSlot).record("machine-redstone-neighbor", level, machinePos, machine,
                    moduleSlot, moduleStack);
        }

        /** Records a scheduled machine redstone callback. */
        @Override
        public void onMachineRedstoneScheduledTick(net.minecraft.server.level.ServerLevel level,
                                                   BlockPos machinePos, MachineFrameworkBlockEntity machine,
                                                   int moduleSlot, ItemStack moduleStack) {
            getTrace(machine, moduleSlot).record("machine-redstone-scheduled", level, machinePos, machine,
                    moduleSlot, moduleStack);
        }

        /** Records input-side automation for the installed module. */
        @Override
        public void tickInputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                               int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("io-input", level, pos, blockEntity, slotIndex, stack);
        }

        /** Records output-side automation for the installed module. */
        @Override
        public void tickOutputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("io-output", level, pos, blockEntity, slotIndex, stack);
        }

        /** Records the participation query and returns the fixture's configured result. */
        @Override
        public boolean shouldParticipateInModuleTick(Level level, BlockPos pos,
                                                     MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex, ItemStack stack) {
            LifecycleTrace trace = getTrace(blockEntity, slotIndex);
            trace.record("participates", level, pos, blockEntity, slotIndex, stack);
            return trace.participating;
        }

        /** Records the input-processing callback for the installed module. */
        @Override
        public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                    int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("tick-input", level, pos, blockEntity, slotIndex, stack);
        }

        /** Records the redstone gate query and returns the fixture's configured result. */
        @Override
        public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                  int slotIndex) {
            LifecycleTrace trace = getTrace(blockEntity, slotIndex);
            trace.record("redstone-gate", blockEntity, slotIndex, stack);
            return trace.controlSatisfied;
        }

        /** Records the module's main processing callback. */
        @Override
        public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                               int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("tick", level, pos, blockEntity, slotIndex, stack);
        }
    }
}