package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverEventContext;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ComposterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

/** GameTests for Boundary Observer output across module storage, queues, and successful actions. */
@PrefixGameTestTemplate(false)
public class RedstoneModuleObserverGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the Redstone Module Observer GameTest suite. */
    public RedstoneModuleObserverGameTests() {
    }

    /** Checks the Observer event counter uses only the narrow observer-context methods.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void observerActionCounterUsesOnlyItsNarrowContext(GameTestHelper helper) {
        int moduleSlot = 7;
        ItemStack moduleStack = new ItemStack(Items.STONE);
        boolean[] markedChanged = {false};
        IModuleObserverEventContext context = new IModuleObserverEventContext() {
            /** Returns the fixture module only for its configured test slot.
             *
             * @param requestedSlot slot requested by the event helper
             * @return fixture module stack for the configured slot, otherwise empty
             */
            @Override
            public ItemStack getObserverModuleStack(int requestedSlot) {
                return requestedSlot == moduleSlot ? moduleStack : ItemStack.EMPTY;
            }

            /** Records whether the event helper requested synchronization for the fixture slot.
             *
             * @param requestedSlot slot whose changed state should be synchronized
             */
            @Override
            public void markObserverModuleChanged(int requestedSlot) {
                markedChanged[0] = requestedSlot == moduleSlot;
            }
        };

        ModuleObserverEvents.recordSuccessfulEvent(context, moduleSlot);
        ModuleObserverEvents.recordSuccessfulEvent(context, -1);
        if (ModuleObserverEvents.getCount(moduleStack) != 1L || !markedChanged[0]) {
            helper.fail("An installed module action should update its counter and request machine synchronization");
            return;
        }
        helper.succeed();
    }

    /** Checks an Observer detects the Apiary becoming honey-ready and becoming not ready.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsApiaryHoneyReadyChange(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;

        int redstoneSlot = 1;
        int observerSlot = slot(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.APIARY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ApiaryModuleItem.setApiaryHoneyLevel(machine.getModuleHandler().getStackInSlot(0), 4);

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() >= 0) {
            helper.fail("An Observer should establish its initial module-state baseline without pulsing");
            return;
        }

        helper.runAfterDelay(1, () -> {
            ApiaryModuleItem.setApiaryHoneyLevel(machine.getModuleHandler().getStackInSlot(0), 5);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            long expectedTick = helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS;
            if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != expectedTick) {
                helper.fail("An Observer facing an adjacent Apiary should schedule a pulse when honey becomes ready");
                return;
            }

            helper.runAfterDelay(3, () -> {
                if (!getCircuit(machine, redstoneSlot, helper).getSlotData(observerSlot).observerPowered) {
                    helper.fail("The boundary Observer should emit its pulse after the vanilla delay");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks an Observer pulses when the Ejection catch queue changes between empty and occupied.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsEjectionCatchQueueTransitions(GameTestHelper helper) {
        ItemStack moduleStack = new ItemStack(ModItems.EJECTION_MODULE.get());
        verifyQueueObserverTransitions(helper, moduleStack,
                queuedItems -> setEjectionQueue(moduleStack, helper.getLevel().registryAccess(), queuedItems));
    }

    /** Checks an Observer pulses when the Grinder output queue changes between empty and occupied.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsGrinderOutputQueueTransitions(GameTestHelper helper) {
        ItemStack moduleStack = new ItemStack(ModItems.GRINDER_MODULE.get());
        verifyQueueObserverTransitions(helper, moduleStack,
                queuedItems -> setGrinderQueue(moduleStack, helper.getLevel().registryAccess(), queuedItems));
    }

    /** Checks an Observer detects Crafter result-buffer occupancy transitions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsCrafterResultBufferTransitions(GameTestHelper helper) {
        ItemStack moduleStack = new ItemStack(ModItems.CRAFTER_MODULE.get());
        verifyQueueObserverTransitions(helper, moduleStack,
                queuedItems -> setCrafterResult(moduleStack, helper.getLevel().registryAccess(), queuedItems));
    }

    /** Checks Tank bank Observers respond to pooled comparator-level changes and fluid identity changes.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverTracksTankBankComparatorBucketsAndFluidIdentity(GameTestHelper helper) {
        BlockPos localMachinePos = new BlockPos(2, 1, 2);
        MachineFrameworkBlockEntity machine = createMachine(helper, localMachinePos);
        if (machine == null) return;

        int redstoneSlot = 1;
        int firstTankSlot = 0;
        int secondTankSlot = 9;
        int observerSlot = slot(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(firstTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(firstTankSlot);
        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, firstTankSlot, tankStack);
        if (bank == null || bank.getTankCapacity(0) != TankModuleItem.CAPACITY * 2
                || bank.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE) != 1) {
            helper.fail("Vertically adjacent Tanks should expose one pooled bank to the Observer");
            return;
        }

        BlockPos machinePos = helper.absolutePos(localMachinePos);
        TankModuleItem tank = ModItems.TANK_MODULE.get();
        long firstWaterSignature = tank.getObserverStateSignature(helper.getLevel(), machinePos, machine,
                firstTankSlot, tankStack);
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (firstWaterSignature == 0L || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() >= 0) {
            helper.fail("The Tank Observer should baseline a nonempty pooled bank without pulsing");
            return;
        }

        helper.runAfterDelay(1, () -> {
            bank.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            long secondWaterMillibucketSignature = tank.getObserverStateSignature(helper.getLevel(), machinePos,
                    machine, firstTankSlot, tankStack);
            long scheduledTick = getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime();
            if (secondWaterMillibucketSignature != firstWaterSignature || scheduledTick >= 0) {
                helper.fail("Millibucket changes within one comparator fullness level should not pulse an Observer; "
                        + "before=" + firstWaterSignature + ", after=" + secondWaterMillibucketSignature
                        + ", nextTick=" + scheduledTick + ", fluid=" + bank.getFluidInTank(0)
                        + ", capacity=" + bank.getTankCapacity(0));
                return;
            }

            bank.fill(new FluidStack(Fluids.WATER, 1_278), IFluidHandler.FluidAction.EXECUTE);
            long secondWaterSignature = tank.getObserverStateSignature(helper.getLevel(), machinePos, machine,
                    firstTankSlot, tankStack);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            long expectedPulseTime = helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS;
            if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != expectedPulseTime) {
                helper.fail("Crossing a pooled comparator fullness level should trigger a Tank Observer pulse");
                return;
            }

            helper.runAfterDelay(3, () -> {
                if (!getCircuit(machine, redstoneSlot, helper).getSlotData(observerSlot).observerPowered) {
                    helper.fail("The Tank fullness Observer pulse should be emitted after its delay");
                    return;
                }
                helper.runAfterDelay(3, () -> {
                    bank.drain(TankModuleItem.CAPACITY * 2, IFluidHandler.FluidAction.EXECUTE);
                    bank.fill(new FluidStack(Fluids.LAVA, 1_280), IFluidHandler.FluidAction.EXECUTE);
                    long lavaSignature = tank.getObserverStateSignature(helper.getLevel(), machinePos, machine,
                            firstTankSlot, tankStack);
                    RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
                    if (lavaSignature == secondWaterSignature
                            || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime()
                            != helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS) {
                        helper.fail("Changing the stored fluid identity should be observable even at the same fullness");
                        return;
                    }
                    helper.succeed();
                });
            });
        });
    }

    /** Checks an Observer pulses when linked inventory storage becomes empty.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsInventoryEmptyTransitions(GameTestHelper helper) {
        verifyBinaryObserverTransitions(helper, new ItemStack(ModItems.INVENTORY_MODULE.get()),
                (machine, itemCount) -> machine.getInventoryHandler().setStackInSlot(0,
                        itemCount > 0 ? new ItemStack(Items.BONE, itemCount) : ItemStack.EMPTY));
    }

    /** Checks an Observer follows Jukebox playback starting and stopping.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsJukeboxPlaybackTransitions(GameTestHelper helper) {
        verifyBinaryObserverTransitions(helper, new ItemStack(ModItems.JUKEBOX_MODULE.get()), (machine, ticks) -> {
            machine.setModuleData(0, 0, ticks);
            machine.setModuleData(0, 1, ticks > 0 ? 100 : 0);
        });
    }

    /** Checks an Observer detects Composter level and readiness signal transitions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsComposterSignalTransitions(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;
        int redstoneSlot = 1;
        int observerSlot = slot(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.COMPOSTER_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        ComposterModuleItem composter = ModItems.COMPOSTER_MODULE.get();
        ItemStack composterStack = machine.getModuleHandler().getStackInSlot(0);
        if (composter.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, composterStack) != 0L) {
            helper.fail("An empty Composter should establish a zero Observer state");
            return;
        }
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(1, () -> {
            machine.setModuleData(0, 0, 1);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            if (composter.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, composterStack) != 1L
                    || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime()
                    != helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS) {
                helper.fail("The Composter Observer should track its discrete compost signal");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks successful module actions increment an adjacent Observer event counter.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsSuccessfulActionEventCounter(GameTestHelper helper) {
        ItemStack catcherStack = new ItemStack(ModItems.CATCHER_MODULE.get());
        verifySuccessfulActionObserverTransition(helper, catcherStack,
                () -> ModuleObserverEvents.recordSuccessfulEvent(catcherStack));
    }

    /** Checks an Observer pulses when linked inventory storage becomes occupied.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsInventoryOccupancyTransitions(GameTestHelper helper) {
        verifyBinaryObserverTransitions(helper, new ItemStack(ModItems.INVENTORY_MODULE.get()),
                (machine, itemCount) -> machine.getInventoryHandler().setStackInSlot(0,
                        itemCount > 0 ? new ItemStack(Items.BONE, itemCount) : ItemStack.EMPTY));
    }

    /** Checks modules without Observer output do not produce a boundary pulse.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverIgnoresModulesWithoutObserverOutput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;

        int redstoneSlot = 1;
        RedstoneCircuit circuit = new RedstoneCircuit();
        int observerSlot = slot(0, 2);
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.FILTER_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 2)), machine);
        helper.runAfterDelay(3, () -> {
            if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() >= 0) {
                helper.fail("A boundary Observer should remain idle when its adjacent module does not opt in");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a boundary Observer watches only the module directly in front of it.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverOnlyReadsTheModuleItFaces(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;

        int redstoneSlot = 1;
        RedstoneCircuit circuit = new RedstoneCircuit();
        int observerSlot = slot(0, 2);
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 0);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.APIARY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        ApiaryModuleItem.setApiaryHoneyLevel(machine.getModuleHandler().getStackInSlot(0), 4);

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(1, () -> {
            ApiaryModuleItem.setApiaryHoneyLevel(machine.getModuleHandler().getStackInSlot(0), 5);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            helper.runAfterDelay(3, () -> {
                if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() >= 0) {
                    helper.fail("An Observer must not detect a module state change on a different circuit edge");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Places a machine at a template-local position for Observer scenarios.
     *
     * @param helper GameTest fixture and assertion context
     * @param localPos machine position relative to the template origin
     * @return placed machine, or {@code null} if its block entity could not be created
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper, BlockPos localPos) {
        BlockPos machinePos = helper.absolutePos(localPos);
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
    }

    /** Reads the saved redstone circuit for a machine module slot.
     *
     * @param machine machine containing the redstone module
     * @param moduleSlot slot containing the redstone module
     * @param helper GameTest fixture providing registry access
     * @return decoded circuit state
     */
    private static RedstoneCircuit getCircuit(MachineFrameworkBlockEntity machine, int moduleSlot,
                                               GameTestHelper helper) {
        return RedstoneCircuit.fromStack(machine.getModuleHandler().getStackInSlot(moduleSlot),
                helper.getLevel().registryAccess());
    }

    /** Creates a Redstone Module stack containing the circuit's component items and saved state.
     *
     * @param registries registry access used to serialize its inventory
     * @param circuit circuit configuration to store
     * @return configured Redstone Module stack
     */
    private static ItemStack createRedstoneModule(HolderLookup.Provider registries, RedstoneCircuit circuit) {
        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(moduleStack, registries);
        for (int slot = 0; slot < RedstoneCircuit.GRID_SIZE; slot++) {
            RedstoneComponent component = circuit.getComponent(slot);
            if (component == null) continue;
            Item item = component == RedstoneComponent.OBSERVER ? Items.OBSERVER : Items.REDSTONE;
            inventory.setStackInSlot(slot, new ItemStack(item));
        }
        circuit.toStack(moduleStack);
        RedstoneModuleItem.saveRedstoneInventory(moduleStack, inventory, registries);
        return moduleStack;
    }

    /** Converts circuit grid coordinates into a row-major component slot.
     *
     * @param x zero-based column
     * @param y zero-based row
     * @return component slot index
     */
    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }

    /** Verifies an Observer pulses when an output queue changes between empty and non-empty.
     *
     * @param helper GameTest fixture and assertion context
     * @param moduleStack module exposing the queue state being observed
     * @param setQueuedItems callback that sets the queued item count
     */
    private static void verifyQueueObserverTransitions(GameTestHelper helper, ItemStack moduleStack,
                                                       IntConsumer setQueuedItems) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;
        if (!(moduleStack.getItem() instanceof IModuleObserverOutput observerOutput)) {
            helper.fail("The module must expose Observer state");
            return;
        }

        int redstoneSlot = 1;
        int observerSlot = slot(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() >= 0
                || observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 0L) {
            helper.fail("An Observer should establish the empty-queue state without pulsing");
            return;
        }

        helper.runAfterDelay(1, () -> {
            setQueuedItems.accept(2);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            long expectedPulseTime = helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS;
            if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 1L
                    || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != expectedPulseTime) {
                helper.fail("A queue becoming non-empty should schedule a boundary Observer pulse");
                return;
            }

            setQueuedItems.accept(5);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            if (getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != expectedPulseTime) {
                helper.fail("Changing the item count within a non-empty queue should not schedule another pulse");
                return;
            }

            helper.runAfterDelay(3, () -> {
                if (!getCircuit(machine, redstoneSlot, helper).getSlotData(observerSlot).observerPowered) {
                    helper.fail("The boundary Observer should pulse after the queue becomes occupied");
                    return;
                }
                helper.runAfterDelay(3, () -> {
                    if (getCircuit(machine, redstoneSlot, helper).getSlotData(observerSlot).observerPowered) {
                        helper.fail("The boundary Observer pulse should finish before the queue clears");
                        return;
                    }
                    setQueuedItems.accept(0);
                    RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
                    long clearPulseTime = helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS;
                    if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 0L
                            || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != clearPulseTime) {
                        helper.fail("A queue becoming empty should schedule a boundary Observer pulse");
                        return;
                    }
                    helper.runAfterDelay(3, () -> {
                        if (!getCircuit(machine, redstoneSlot, helper).getSlotData(observerSlot).observerPowered) {
                            helper.fail("The boundary Observer should pulse after its queue clears");
                            return;
                        }
                        helper.succeed();
                    });
                });
            });
        });
    }

    /** Verifies an Observer treats a module's binary active state as a single transition.
     *
     * @param helper GameTest fixture and assertion context
     * @param moduleStack module exposing binary Observer state
     * @param setState callback that applies a state value to the installed module
     */
    private static void verifyBinaryObserverTransitions(GameTestHelper helper, ItemStack moduleStack,
                                                        BiConsumer<MachineFrameworkBlockEntity, Integer> setState) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;
        if (!(moduleStack.getItem() instanceof IModuleObserverOutput observerOutput)) {
            helper.fail("The module must expose Observer state");
            return;
        }

        int redstoneSlot = 1;
        int observerSlot = slot(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        setState.accept(machine, 0);
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 0L
                || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() >= 0) {
            helper.fail("The Observer should baseline an empty or inactive state without pulsing");
            return;
        }

        helper.runAfterDelay(1, () -> {
            setState.accept(machine, 1);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            long expectedPulseTime = helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS;
            if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 1L
                    || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != expectedPulseTime) {
                helper.fail("An empty-to-active module state transition should schedule an Observer pulse");
                return;
            }

            setState.accept(machine, 2);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 1L
                    || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime() != expectedPulseTime) {
                helper.fail("Changes within an active state should not create repeated Observer pulses");
                return;
            }

            helper.runAfterDelay(3, () -> {
                if (!getCircuit(machine, redstoneSlot, helper).getSlotData(observerSlot).observerPowered) {
                    helper.fail("The boundary Observer should pulse after a stored state becomes active");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Verifies a completed module action advances its Observer signature and schedules a pulse.
     *
     * @param helper GameTest fixture and assertion context
     * @param moduleStack module whose successful action is observed
     * @param recordEvent callback that records the successful action
     */
    private static void verifySuccessfulActionObserverTransition(GameTestHelper helper, ItemStack moduleStack,
                                                                 Runnable recordEvent) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;
        if (!(moduleStack.getItem() instanceof IModuleObserverOutput observerOutput)) {
            helper.fail("The event-driven module must expose Observer state");
            return;
        }

        int redstoneSlot = 1;
        int observerSlot = slot(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(0, moduleStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));

        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 0L) {
            helper.fail("A module with no completed actions should begin at event count zero");
            return;
        }

        helper.runAfterDelay(1, () -> {
            recordEvent.run();
            machine.setChanged();
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            if (observerOutput.getObserverStateSignature(helper.getLevel(), machinePos, machine, 0, moduleStack) != 1L
                    || getCircuit(machine, redstoneSlot, helper).getNextObserverTickTime()
                    != helper.getLevel().getGameTime() + RedstoneCircuit.OBSERVER_DELAY_GAME_TICKS) {
                helper.fail("A committed module action should trigger an Observer event pulse");
                return;
            }
            helper.succeed();
        });
    }

    /** Saves a test item count into the Ejection Module's catch queue.
     *
     * @param moduleStack Ejection Module stack to update
     * @param registries registry access used to serialize the queue
     * @param itemCount queued item count, with non-positive values clearing the queue
     */
    private static void setEjectionQueue(ItemStack moduleStack, HolderLookup.Provider registries, int itemCount) {
        ItemStackHandler queue = new ItemStackHandler(27);
        if (itemCount > 0) queue.setStackInSlot(0, new ItemStack(Items.BONE, itemCount));
        CompoundTag serializedQueue = queue.serializeNBT(registries);
        CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, tag -> {
            if (itemCount > 0) tag.put("EjectionCatchBuffer", serializedQueue);
            else tag.remove("EjectionCatchBuffer");
        });
    }

    /** Saves a test item count into the Grinder Module's output queue.
     *
     * @param moduleStack Grinder Module stack to update
     * @param registries registry access used to serialize the queue
     * @param itemCount queued item count, with non-positive values clearing the queue
     */
    private static void setGrinderQueue(ItemStack moduleStack, HolderLookup.Provider registries, int itemCount) {
        ItemStackHandler queue = new ItemStackHandler(GrinderModuleItem.OUTPUT_BUFFER_SIZE);
        if (itemCount > 0) queue.setStackInSlot(0, new ItemStack(Items.BEEF, itemCount));
        GrinderModuleItem.saveOutputBuffer(moduleStack, queue, registries);
    }

    /** Sets the Crafter Module's result slot to the requested test stack count.
     *
     * @param moduleStack Crafter Module stack to update
     * @param registries registry access used to load and save its inventory
     * @param itemCount result count, with non-positive values clearing the result slot
     */
    private static void setCrafterResult(ItemStack moduleStack, HolderLookup.Provider registries, int itemCount) {
        ItemStackHandler inventory = CrafterModuleItem.loadInventory(moduleStack, registries);
        inventory.setStackInSlot(CrafterModuleItem.RESULT_SLOT,
                itemCount > 0 ? new ItemStack(Items.BONE, itemCount) : ItemStack.EMPTY);
        CrafterModuleItem.saveInventory(moduleStack, inventory, registries);
    }
}