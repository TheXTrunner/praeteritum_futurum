package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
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

import java.util.function.IntConsumer;

@PrefixGameTestTemplate(false)
public class RedstoneModuleObserverGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsEjectionCatchQueueTransitions(GameTestHelper helper) {
        ItemStack moduleStack = new ItemStack(ModItems.EJECTION_MODULE.get());
        verifyQueueObserverTransitions(helper, moduleStack,
                queuedItems -> setEjectionQueue(moduleStack, helper.getLevel().registryAccess(), queuedItems));
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverDetectsGrinderOutputQueueTransitions(GameTestHelper helper) {
        ItemStack moduleStack = new ItemStack(ModItems.GRINDER_MODULE.get());
        verifyQueueObserverTransitions(helper, moduleStack,
                queuedItems -> setGrinderQueue(moduleStack, helper.getLevel().registryAccess(), queuedItems));
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryObserverIgnoresModulesWithoutObserverOutput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, new BlockPos(2, 1, 2));
        if (machine == null) return;

        int redstoneSlot = 1;
        RedstoneCircuit circuit = new RedstoneCircuit();
        int observerSlot = slot(0, 2);
        circuit.setComponent(observerSlot, RedstoneComponent.OBSERVER);
        circuit.setRotation(observerSlot, 3);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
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

    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper, BlockPos localPos) {
        BlockPos machinePos = helper.absolutePos(localPos);
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
    }

    private static RedstoneCircuit getCircuit(MachineFrameworkBlockEntity machine, int moduleSlot,
                                               GameTestHelper helper) {
        return RedstoneCircuit.fromStack(machine.getModuleHandler().getStackInSlot(moduleSlot),
                helper.getLevel().registryAccess());
    }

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

    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }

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

    private static void setEjectionQueue(ItemStack moduleStack, HolderLookup.Provider registries, int itemCount) {
        ItemStackHandler queue = new ItemStackHandler(27);
        if (itemCount > 0) queue.setStackInSlot(0, new ItemStack(Items.BONE, itemCount));
        CompoundTag serializedQueue = queue.serializeNBT(registries);
        CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, tag -> {
            if (itemCount > 0) tag.put("EjectionCatchBuffer", serializedQueue);
            else tag.remove("EjectionCatchBuffer");
        });
    }

    private static void setGrinderQueue(ItemStack moduleStack, HolderLookup.Provider registries, int itemCount) {
        ItemStackHandler queue = new ItemStackHandler(GrinderModuleItem.OUTPUT_BUFFER_SIZE);
        if (itemCount > 0) queue.setStackInSlot(0, new ItemStack(Items.BEEF, itemCount));
        GrinderModuleItem.saveOutputBuffer(moduleStack, queue, registries);
    }
}