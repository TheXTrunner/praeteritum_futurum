package com.thextrunner.praeteritum_futurum.gametest.machine;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.IItemHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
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

@PrefixGameTestTemplate(false)
public class StandaloneModuleLifecycleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int MODULE_SLOT = 0;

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
            if (!trace.calls().equals(List.of("io-input", "participates", "tick-input", "redstone-gate",
                    "tick", "io-output"))) {
                helper.fail("Expected IO pull, module input, redstone gate, module tick, and IO push in order; got "
                        + trace.calls());
                return;
            }

            trace.setParticipating(false);
            trace.reset();
            MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
            if (!trace.calls().equals(List.of("io-input", "participates", "io-output"))) {
                helper.fail("A non-participating module should skip input, redstone, and processing callbacks; got "
                        + trace.calls());
                return;
            }

            trace.setParticipating(true);
            trace.setControlSatisfied(false);
            trace.reset();
            MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
            if (!trace.calls().equals(List.of("io-input", "participates", "tick-input", "redstone-gate",
                    "io-output"))) {
                helper.fail("A denied redstone gate should skip processing but preserve IO and input callbacks; got "
                        + trace.calls());
                return;
            }
            helper.succeed();
        });
    }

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

    private static void runAtTransferTick(GameTestHelper helper, Runnable action) {
        helper.runAfterDelay(1, () -> {
            if (helper.getLevel().getGameTime() % Config.getIoTransferTickRate() == 0) {
                action.run();
            } else {
                runAtTransferTick(helper, action);
            }
        });
    }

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

        private LifecycleTrace(Level expectedLevel, BlockPos expectedPos, MachineFrameworkBlockEntity expectedMachine,
                               Item expectedItem, int expectedSlot) {
            this.expectedLevel = expectedLevel;
            this.expectedPos = expectedPos;
            this.expectedMachine = expectedMachine;
            this.expectedItem = expectedItem;
            this.expectedSlot = expectedSlot;
        }

        private void record(String callback, Level level, BlockPos pos, MachineFrameworkBlockEntity machine,
                            int slotIndex, ItemStack stack) {
            contextIsValid &= level == expectedLevel && expectedPos.equals(pos) && machine == expectedMachine
                    && slotIndex == expectedSlot && stack.getItem() == expectedItem;
            calls.add(callback);
        }

        private void record(String callback, MachineFrameworkBlockEntity machine, int slotIndex,
                            ItemStack stack) {
            contextIsValid &= machine == expectedMachine && slotIndex == expectedSlot
                    && stack.getItem() == expectedItem;
            calls.add(callback);
        }

        private void reset() {
            calls.clear();
            contextIsValid = true;
        }

        private List<String> calls() {
            return calls;
        }

        private boolean contextIsValid() {
            return contextIsValid;
        }

        private void setParticipating(boolean participating) {
            this.participating = participating;
        }

        private void setControlSatisfied(boolean controlSatisfied) {
            this.controlSatisfied = controlSatisfied;
        }
    }

    public static final class StandaloneLifecycleTestModuleItem extends Item
            implements IItemHandlerModule, IModuleFamily, IModuleIoHandler, IModuleOverviewTooltip,
            IModuleTickHandler, ITextInputModule {
        private static final String TEXT_KEY = "AddonText";
        private ModuleFamily declaredFamily;

        public StandaloneLifecycleTestModuleItem(Properties properties) {
            super(properties);
        }

        @Override
        public ModuleFamily getModuleFamily() {
            return declaredFamily;
        }

        public void setDeclaredFamilyForTest(ModuleFamily family) {
            declaredFamily = family;
        }

        @Override
        public IItemHandlerModifiable getItemHandlerForSide(Level level, BlockPos pos,
                                                             MachineFrameworkBlockEntity blockEntity,
                                                             int slotIndex, ItemStack stack, Direction side) {
            return new SingleSlotItemHandler(blockEntity.getInventoryHandler(), slotIndex);
        }

        @Override
        public Component getTextInputLabel() {
            return Component.literal("Addon setting");
        }

        @Override
        public List<Component> getMachineOverviewTooltip(ItemStack stack) {
            return List.of(Component.literal("Addon setting"));
        }

        @Override
        public String getExistingText(ItemStack stack) {
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            return customData == null ? "" : customData.copyTag().getString(TEXT_KEY);
        }

        @Override
        public int getMaxTextLength() {
            return 24;
        }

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

        private LifecycleTrace getTrace(MachineFrameworkBlockEntity machine, int slotIndex) {
            LifecycleTrace trace = machine.getModuleObject(slotIndex, LifecycleTrace.class);
            if (trace == null) {
                throw new IllegalStateException("Lifecycle GameTest trace is not installed");
            }
            return trace;
        }

        @Override
        public void tickInputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                               int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("io-input", level, pos, blockEntity, slotIndex, stack);
        }

        @Override
        public void tickOutputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("io-output", level, pos, blockEntity, slotIndex, stack);
        }

        @Override
        public boolean shouldParticipateInModuleTick(Level level, BlockPos pos,
                                                     MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex, ItemStack stack) {
            LifecycleTrace trace = getTrace(blockEntity, slotIndex);
            trace.record("participates", level, pos, blockEntity, slotIndex, stack);
            return trace.participating;
        }

        @Override
        public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                    int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("tick-input", level, pos, blockEntity, slotIndex, stack);
        }

        @Override
        public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                  int slotIndex) {
            LifecycleTrace trace = getTrace(blockEntity, slotIndex);
            trace.record("redstone-gate", blockEntity, slotIndex, stack);
            return trace.controlSatisfied;
        }

        @Override
        public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                               int slotIndex, ItemStack stack) {
            getTrace(blockEntity, slotIndex).record("tick", level, pos, blockEntity, slotIndex, stack);
        }
    }
}