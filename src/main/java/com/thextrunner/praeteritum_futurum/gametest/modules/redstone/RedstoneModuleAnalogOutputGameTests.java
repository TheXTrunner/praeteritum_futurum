package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BlockManipulatorModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.EjectionModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FeederModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneSlotData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

/** GameTests for comparator-style outputs provided by modules and linked machine storage. */
@PrefixGameTestTemplate(false)
public class RedstoneModuleAnalogOutputGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int TEST_MODULE_SLOT = 12;

    /** Creates the Redstone Module analog output GameTest suite. */
    public RedstoneModuleAnalogOutputGameTests() {
    }

    /** Checks Inventory Module output maps empty, half-full, and full stacks to vanilla comparator levels.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void inventoryOutputMatchesVanillaStackFullness(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack moduleStack = new ItemStack(ModItems.INVENTORY_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, moduleStack);
        machine.getInventoryHandler().setStackInSlot(TEST_MODULE_SLOT, new ItemStack(Items.DIAMOND, 32));

        if (!assertOutput(helper, machine, moduleStack, TEST_MODULE_SLOT, 8,
                "A half-full Inventory Module stack should report strength 8")) return;
        machine.getInventoryHandler().setStackInSlot(TEST_MODULE_SLOT, new ItemStack(Items.DIAMOND, 64));
        if (!assertOutput(helper, machine, moduleStack, TEST_MODULE_SLOT, 15,
                "A full Inventory Module stack should report strength 15")) return;
        machine.getInventoryHandler().setStackInSlot(TEST_MODULE_SLOT, ItemStack.EMPTY);
        if (!assertOutput(helper, machine, moduleStack, TEST_MODULE_SLOT, 0,
                "An empty Inventory Module stack should report strength 0")) return;

        helper.succeed();
    }

    /** Checks Tank output maps empty, nonempty, half-full, and full fluid storage to comparator levels.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankOutputMatchesVanillaFluidBankFullness(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, tankStack);
        if (!assertOutput(helper, machine, tankStack, TEST_MODULE_SLOT, 0,
                "An empty Tank should report comparator strength 0")) return;

        IFluidHandler tank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine,
                TEST_MODULE_SLOT, tankStack);
        if (tank == null || tank.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE) != 1) {
            helper.fail("An isolated Tank should accept water for comparator testing");
            return;
        }
        if (!assertOutput(helper, machine, tankStack, TEST_MODULE_SLOT, 1,
                "A nonempty Tank should report at least comparator strength 1")) return;

        tank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2 - 1),
                IFluidHandler.FluidAction.EXECUTE);
        if (!assertOutput(helper, machine, tankStack, TEST_MODULE_SLOT, 8,
                "A half-full Tank should report comparator strength 8")) return;
        tank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        if (!assertOutput(helper, machine, tankStack, TEST_MODULE_SLOT, 15,
                "A full Tank should report comparator strength 15")) return;

        helper.succeed();
    }

    /** Checks every connected Tank reports comparator strength from pooled bank capacity and fullness.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void connectedTankOutputsUsePooledBankFullness(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstTankSlot = TEST_MODULE_SLOT;
        int secondTankSlot = GridDirection.RIGHT.getAdjacentSlotIndex(firstTankSlot);
        ItemStack firstTankStack = new ItemStack(ModItems.TANK_MODULE.get());
        ItemStack secondTankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(firstTankSlot, firstTankStack);
        machine.getModuleHandler().setStackInSlot(secondTankSlot, secondTankStack);

        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine,
                firstTankSlot, firstTankStack);
        int pooledCapacity = TankModuleItem.CAPACITY * 2;
        if (bank == null || bank.getTankCapacity(0) != pooledCapacity
                || bank.fill(new FluidStack(Fluids.WATER, pooledCapacity / 2),
                IFluidHandler.FluidAction.EXECUTE) != pooledCapacity / 2) {
            helper.fail("Adjacent Tanks should expose their pooled capacity and accept a half-bank fill");
            return;
        }

        if (!assertOutput(helper, machine, firstTankStack, firstTankSlot, 8,
                "A Tank should report its connected bank's half-full comparator level")) return;
        if (!assertOutput(helper, machine, secondTankStack, secondTankSlot, 8,
                "Every Tank in a connected bank should report the same pooled comparator level")) return;
        helper.succeed();
    }

    /** Checks separated Tanks and Tanks holding incompatible fluids report independent fullness signals.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void disconnectedAndIncompatibleTankBanksReportIndependentSignals(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstDisconnectedTankSlot = 0;
        int secondDisconnectedTankSlot = 2;
        int separatorSlot = 1;
        int firstConflictingTankSlot = 18;
        int secondConflictingTankSlot = 19;
        ItemStack firstDisconnectedTank = new ItemStack(ModItems.TANK_MODULE.get());
        ItemStack secondDisconnectedTank = new ItemStack(ModItems.TANK_MODULE.get());
        ItemStack firstConflictingTank = new ItemStack(ModItems.TANK_MODULE.get());
        ItemStack secondConflictingTank = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(firstDisconnectedTankSlot, firstDisconnectedTank);
        machine.getModuleHandler().setStackInSlot(separatorSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondDisconnectedTankSlot, secondDisconnectedTank);
        machine.getModuleHandler().setStackInSlot(firstConflictingTankSlot, firstConflictingTank);
        machine.getModuleHandler().setStackInSlot(secondConflictingTankSlot, secondConflictingTank);

        var firstTank = TankModuleItem.getTank(helper.getLevel(), machine,
                firstDisconnectedTankSlot, firstDisconnectedTank);
        var secondTank = TankModuleItem.getTank(helper.getLevel(), machine,
                secondDisconnectedTankSlot, secondDisconnectedTank);
        var waterTank = TankModuleItem.getTank(helper.getLevel(), machine,
                firstConflictingTankSlot, firstConflictingTank);
        var lavaTank = TankModuleItem.getTank(helper.getLevel(), machine,
                secondConflictingTankSlot, secondConflictingTank);
        if (firstTank == null || secondTank == null || waterTank == null || lavaTank == null) {
            helper.fail("All configured Tank Modules should expose their individual fluid handlers");
            return;
        }
        firstTank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2), IFluidHandler.FluidAction.EXECUTE);
        secondTank.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE);
        waterTank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2), IFluidHandler.FluidAction.EXECUTE);
        lavaTank.fill(new FluidStack(Fluids.LAVA, 1), IFluidHandler.FluidAction.EXECUTE);

        if (!assertOutput(helper, machine, firstDisconnectedTank, firstDisconnectedTankSlot, 8,
                "A disconnected half-full Tank should report its own fullness")) return;
        if (!assertOutput(helper, machine, secondDisconnectedTank, secondDisconnectedTankSlot, 1,
                "A separated Tank should not include fluid stored in another bank")) return;
        if (!assertOutput(helper, machine, firstConflictingTank, firstConflictingTankSlot, 8,
                "A Tank with one fluid should report fullness independently when an adjacent Tank conflicts")) return;
        if (!assertOutput(helper, machine, secondConflictingTank, secondConflictingTankSlot, 1,
                "A conflicting-fluid Tank should report only its own fullness")) return;
        helper.succeed();
    }

    /** Checks a Redstone Module comparator reads and clears the adjacent Tank's fullness signal.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void redstoneComparatorReadsAdjacentTankFullness(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int redstoneSlot = TEST_MODULE_SLOT;
        int tankSlot = GridDirection.LEFT.getAdjacentSlotIndex(redstoneSlot);
        ItemStack redstoneStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(redstoneSlot, redstoneStack);
        machine.getModuleHandler().setStackInSlot(tankSlot, tankStack);

        int comparatorSlot = RedstoneCircuit.slotIndex(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(comparatorSlot, RedstoneComponent.COMPARATOR);
        circuit.setRotation(comparatorSlot, 1);
        ItemStackHandler redstoneInventory = RedstoneModuleItem.getRedstoneInventory(redstoneStack,
                helper.getLevel().registryAccess());
        redstoneInventory.setStackInSlot(comparatorSlot, new ItemStack(Items.COMPARATOR));
        RedstoneModuleItem.saveRedstoneInventory(redstoneStack, redstoneInventory,
                helper.getLevel().registryAccess());
        circuit.toStack(redstoneStack);

        IFluidHandler tank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, tankSlot, tankStack);
        if (tank == null || tank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2),
                IFluidHandler.FluidAction.EXECUTE) != TankModuleItem.CAPACITY / 2) {
            helper.fail("The Tank should accept fluid before the Redstone comparator reads it");
            return;
        }

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machine.getBlockPos(), machine);
        helper.runAfterDelay(3, () -> {
            RedstoneCircuit updatedCircuit = RedstoneCircuit.fromStack(
                    machine.getModuleHandler().getStackInSlot(redstoneSlot), helper.getLevel().registryAccess());
            RedstoneSlotData comparator = updatedCircuit.getSlotData(comparatorSlot);
            if (comparator == null || comparator.outputSignal != 8) {
                helper.fail("A boundary comparator facing its adjacent half-full Tank should output strength 8; received="
                        + (comparator == null ? "no comparator" : comparator.outputSignal));
                return;
            }

            tank.drain(TankModuleItem.CAPACITY, IFluidHandler.FluidAction.EXECUTE);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machine.getBlockPos(), machine);
            helper.runAfterDelay(3, () -> {
                RedstoneCircuit drainedCircuit = RedstoneCircuit.fromStack(
                        machine.getModuleHandler().getStackInSlot(redstoneSlot), helper.getLevel().registryAccess());
                RedstoneSlotData drainedComparator = drainedCircuit.getSlotData(comparatorSlot);
                if (drainedComparator == null || drainedComparator.outputSignal != 0) {
                    helper.fail("The Redstone comparator should return to 0 after its adjacent Tank is drained; received="
                            + (drainedComparator == null ? "no comparator" : drainedComparator.outputSignal));
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** Checks Advanced Framework I/O output follows grid adjacency across the middle of its expanded rows.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void advancedFrameworkRedstoneOutputUsesContinuousGridAdjacency(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.ADVANCED_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Advanced Framework block should create its shared machine block entity");
            return;
        }

        int ioSlot = 28;
        int redstoneSlot = 37;
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        machine.setModuleData(ioSlot, IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT), 12);

        if (machine.getRedstoneOutputSignal(Direction.NORTH) != 12) {
            helper.fail("An I/O output linked vertically to a Redstone Module across tier-2 rows 3 and 4 "
                    + "must emit its stored circuit strength");
            return;
        }
        helper.succeed();
    }

    /** Checks processing-module output averages enabled inventory links and ignores disabled links.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingModulesAverageOnlyEnabledInventoryLinks(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(3, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(11, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(13, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(3, new ItemStack(Items.DIAMOND, 64));
        machine.getInventoryHandler().setStackInSlot(11, new ItemStack(Items.DIAMOND, 64));

        List<Item> processingItems = List.of(
                ModItems.ANVIL_MODULE.get(), ModItems.BLAST_MODULE.get(), ModItems.BREWING_MODULE.get(),
                ModItems.CARTOGRAPHY_MODULE.get(), ModItems.GRINDSTONE_MODULE.get(),
                ModItems.SMELTING_MODULE.get(), ModItems.SMOKER_MODULE.get(), ModItems.STONECUTTER_MODULE.get());
        for (Item item : processingItems) {
            if (!(item instanceof ProcessingModuleItem module)) {
                helper.fail("Every standard processing module must use ProcessingModuleItem analog output");
                return;
            }
            ItemStack moduleStack = new ItemStack(item);
            ProcessingMode activeMode = firstActiveMode(module);
            ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.LEFT, activeMode, module.getModuleConfigKey());
            ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.RIGHT, activeMode, module.getModuleConfigKey());
            machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, moduleStack);

            if (!assertOutput(helper, machine, moduleStack, TEST_MODULE_SLOT, 8,
                    item + " should average a full linked slot and an empty linked slot, ignoring the unlinked full slot")) {
                return;
            }
        }

        helper.succeed();
    }

    /** Checks Feeder output uses food-mode sources and includes empty enabled inventory slots in its average.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederOutputUsesFoodSourcesAndCountsEmptyLinkedSlots(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack feederStack = new ItemStack(ModItems.FEEDER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, feederStack);
        machine.getModuleHandler().setStackInSlot(3, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(11, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(13, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(3, ItemStack.EMPTY);
        machine.getInventoryHandler().setStackInSlot(11, new ItemStack(Items.WHEAT, 32));
        machine.getInventoryHandler().setStackInSlot(13, new ItemStack(Items.WHEAT, 64));
        ModItems.FEEDER_MODULE.get().setInventoryMode(feederStack, GridDirection.UP, FeederModuleItem.InventoryMode.FOOD);
        ModItems.FEEDER_MODULE.get().setInventoryMode(feederStack, GridDirection.LEFT, FeederModuleItem.InventoryMode.FOOD);

        if (!assertOutput(helper, machine, feederStack, TEST_MODULE_SLOT, 4,
                "The Feeder should average its half-full food source with its empty linked source, excluding disabled sources")) return;
        helper.succeed();
    }

    /** Checks Ejection output averages dispense/drop links while excluding catch and disabled links.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionOutputExcludesCatchAndDisabledInventories(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack ejectionStack = new ItemStack(ModItems.EJECTION_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, ejectionStack);
        machine.getModuleHandler().setStackInSlot(3, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(11, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(13, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(3, new ItemStack(Items.DIAMOND, 64));
        machine.getInventoryHandler().setStackInSlot(11, new ItemStack(Items.DIAMOND, 32));
        machine.getInventoryHandler().setStackInSlot(13, ItemStack.EMPTY);
        ModItems.EJECTION_MODULE.get().setInventoryMode(ejectionStack, GridDirection.UP,
                EjectionModuleItem.InventoryMode.CATCH);
        ModItems.EJECTION_MODULE.get().setInventoryMode(ejectionStack, GridDirection.LEFT,
                EjectionModuleItem.InventoryMode.DISPENSE);
        ModItems.EJECTION_MODULE.get().setInventoryMode(ejectionStack, GridDirection.RIGHT,
                EjectionModuleItem.InventoryMode.DROP);

        if (!assertOutput(helper, machine, ejectionStack, TEST_MODULE_SLOT, 4,
                "Ejection should average DISPENSE/DROP inventories and ignore CATCH and disabled inventories")) return;
        helper.succeed();
    }

    /** Checks Block Manipulator comparator output averages only its configured inventory directions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockManipulatorOutputUsesConfiguredInventoryDirections(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack manipulatorStack = new ItemStack(ModItems.BLOCK_MANIPULATOR_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, manipulatorStack);
        machine.getModuleHandler().setStackInSlot(3, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(11, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(13, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(3, new ItemStack(Items.DIAMOND, 64));
        machine.getInventoryHandler().setStackInSlot(11, new ItemStack(Items.DIAMOND, 32));
        machine.getInventoryHandler().setStackInSlot(13, ItemStack.EMPTY);
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, Direction.WEST,
                BlockManipulatorModuleItem.ManipulatorMode.BREAK, ModItems.BLOCK_MANIPULATOR_MODULE.get().getModuleConfigKey());
        BlockManipulatorModuleItem.setManipulatorMode(manipulatorStack, Direction.EAST,
                BlockManipulatorModuleItem.ManipulatorMode.PLACE, ModItems.BLOCK_MANIPULATOR_MODULE.get().getModuleConfigKey());

        if (!assertOutput(helper, machine, manipulatorStack, TEST_MODULE_SLOT, 4,
                "The Block Manipulator should average configured inventory links and ignore disabled links")) return;
        helper.succeed();
    }

    /** Checks Filter output strength reflects configured ghost-slot occupancy.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void filterOutputMeasuresItsConfiguredGhostSlots(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filters = FilterModuleItem.getFilterInventory(filterStack, helper.getLevel().registryAccess());
        for (int slot = 0; slot < 14; slot++) {
            filters.setStackInSlot(slot, new ItemStack(Items.DIAMOND, 64));
        }
        FilterModuleItem.saveFilterInventory(filterStack, filters, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, filterStack);

        if (!assertOutput(helper, machine, filterStack, TEST_MODULE_SLOT, 8,
                "Fourteen full filter entries out of 27 should report strength 8")) return;
        helper.succeed();
    }

    /** Checks Crafter and Grinder analog output use their respective internal buffers.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterAndGrinderOutputMeasureTheirInternalBuffers(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack crafterStack = new ItemStack(ModItems.CRAFTER_MODULE.get());
        ItemStackHandler crafterInventory = CrafterModuleItem.loadInventory(crafterStack,
                helper.getLevel().registryAccess());
        for (int slot = 0; slot < CrafterModuleItem.INVENTORY_SIZE / 2; slot++) {
            crafterInventory.setStackInSlot(slot, new ItemStack(Items.DIAMOND, 64));
        }
        CrafterModuleItem.saveInventory(crafterStack, crafterInventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, crafterStack);
        if (!assertOutput(helper, machine, crafterStack, TEST_MODULE_SLOT, 8,
                "A half-full Crafter internal inventory should report strength 8")) return;

        ItemStack grinderStack = new ItemStack(ModItems.GRINDER_MODULE.get());
        ItemStackHandler grinderBuffer = GrinderModuleItem.loadOutputBuffer(grinderStack,
                helper.getLevel().registryAccess());
        for (int slot = 0; slot < 14; slot++) {
            grinderBuffer.setStackInSlot(slot, new ItemStack(Items.ROTTEN_FLESH, 64));
        }
        GrinderModuleItem.saveOutputBuffer(grinderStack, grinderBuffer, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, grinderStack);
        if (!assertOutput(helper, machine, grinderStack, TEST_MODULE_SLOT, 8,
                "Fourteen full Grinder output slots out of 27 should report strength 8")) return;

        helper.succeed();
    }

    /** Checks Composter level/readiness and Jukebox disc comparator output use their vanilla signal rules.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void composterAndJukeboxOutputUseTheirVanillaSignals(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack composterStack = new ItemStack(ModItems.COMPOSTER_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, composterStack);
        machine.setModuleData(TEST_MODULE_SLOT, 0, 6);
        if (!assertOutput(helper, machine, composterStack, TEST_MODULE_SLOT, 6,
                "Composter level 6 should report 6")) return;
        machine.setModuleData(TEST_MODULE_SLOT, 0, 7);
        machine.setModuleData(TEST_MODULE_SLOT, 1, 20);
        if (!assertOutput(helper, machine, composterStack, TEST_MODULE_SLOT, 7,
                "A full Composter should report 7 while its compost is maturing")) return;
        machine.setModuleData(TEST_MODULE_SLOT, 1, 0);
        if (!assertOutput(helper, machine, composterStack, TEST_MODULE_SLOT, 8,
                "A ready Composter should report 8, matching vanilla")) return;

        ItemStack jukeboxStack = new ItemStack(ModItems.JUKEBOX_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, jukeboxStack);
        machine.getInventoryHandler().setStackInSlot(TEST_MODULE_SLOT, ItemStack.EMPTY);
        if (!assertOutput(helper, machine, jukeboxStack, TEST_MODULE_SLOT, 0,
                "An empty Jukebox should report 0")) return;

        ItemStack disc = new ItemStack(Items.MUSIC_DISC_13);
        machine.getInventoryHandler().setStackInSlot(TEST_MODULE_SLOT, disc);
        int expectedSignal = JukeboxSong.fromStack(helper.getLevel().registryAccess(), disc)
                .map(song -> song.value().comparatorOutput())
                .orElse(0);
        if (expectedSignal <= 0 || !assertOutput(helper, machine, jukeboxStack, TEST_MODULE_SLOT, expectedSignal,
                "The Jukebox should report the comparator value defined by its inserted disc")) return;

        helper.succeed();
    }

    /** Checks I/O and Redstone Modules report the strongest applicable channel rather than unrelated data.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioAndRedstoneModulesReportTheirStrongestOutputChannels(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, ioStack);
        machine.setModuleData(TEST_MODULE_SLOT, IoModuleItem.getRedstoneSignalChannel(RelativeSide.FRONT), 5);
        machine.setModuleData(TEST_MODULE_SLOT, IoModuleItem.getRedstoneSignalChannel(RelativeSide.BACK), 13);
        machine.setModuleData(TEST_MODULE_SLOT, IoModuleItem.getRedstoneSignalChannel(RelativeSide.UP), 8);
        if (!assertOutput(helper, machine, ioStack, TEST_MODULE_SLOT, 13,
                "I/O should report the strongest of its six face channels")) return;

        ItemStack redstoneStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TEST_MODULE_SLOT, redstoneStack);
        machine.setModuleData(TEST_MODULE_SLOT, 0, 6);
        machine.setModuleData(TEST_MODULE_SLOT, 1, 12);
        machine.setModuleData(TEST_MODULE_SLOT, 2, 3);
        machine.setModuleData(TEST_MODULE_SLOT, 3, 9);
        machine.setModuleData(TEST_MODULE_SLOT, 4, 15);
        machine.setModuleData(TEST_MODULE_SLOT, 5, 14);
        if (!assertOutput(helper, machine, redstoneStack, TEST_MODULE_SLOT, 12,
                "Redstone should report the strongest of its four circuit edges, not unrelated data channels")) return;

        helper.succeed();
    }

    /** Checks a comparator uses the stronger rear or adjacent-module input instead of adding them.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void comparatorUsesTheStrongerRearInputInsteadOfAddingSources(GameTestHelper helper) {
        int comparatorSlot = RedstoneCircuit.slotIndex(0, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(comparatorSlot, RedstoneComponent.COMPARATOR);
        circuit.setRotation(comparatorSlot, 1);

        int[] rearWorldInput = new int[4];
        rearWorldInput[RedstoneCircuit.getBoundarySideIndex(Direction.WEST)] = 12;
        circuit.setModuleComparatorInputSignal(comparatorSlot, 8);
        circuit.propagateSignals(rearWorldInput);
        RedstoneSlotData comparator = circuit.getSlotData(comparatorSlot);
        if (comparator.inputStrength != 12 || comparator.comparatorTargetSignal != 12) {
            helper.fail("A comparator rear input of 12 and adjacent-module input of 8 should resolve to 12, not their sum");
            return;
        }

        circuit.setModuleComparatorInputSignal(comparatorSlot, 14);
        circuit.propagateSignals(rearWorldInput);
        if (comparator.inputStrength != 14 || comparator.comparatorTargetSignal != 14) {
            helper.fail("The module signal should win when it is stronger than the ordinary rear input");
            return;
        }
        circuit.clearModuleComparatorInputSignals();
        circuit.propagateSignals(rearWorldInput);
        if (comparator.inputStrength != 12) {
            helper.fail("Clearing the adjacent module input should preserve the ordinary rear input");
            return;
        }
        helper.succeed();
    }

    /** Checks the Machine Mode connector marker follows comparator input direction and adjacent output strength.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void machineModeConnectorTracksConfiguredComparatorInput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int redstoneSlot = TEST_MODULE_SLOT;
        int inventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(redstoneSlot);
        ItemStack redstoneStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        machine.getModuleHandler().setStackInSlot(redstoneSlot, redstoneStack);
        machine.getModuleHandler().setStackInSlot(inventorySlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIAMOND, 64));

        RedstoneCircuit circuit = new RedstoneCircuit();
        int comparatorSlot = RedstoneCircuit.slotIndex(0, 2);
        circuit.setComponent(comparatorSlot, RedstoneComponent.COMPARATOR);
        circuit.setRotation(comparatorSlot, 1);
        circuit.toStack(redstoneStack);

        RedstoneModuleItem redstoneModule = (RedstoneModuleItem) ModItems.REDSTONE_MODULE.get();
        int signal = redstoneModule.getAdjacentComparatorInputSignal(helper.getLevel(), machine.getBlockPos(),
                machine, redstoneSlot, GridDirection.LEFT);
        if (signal != 15) {
            helper.fail("The Machine Mode connector should report a configured comparator's nonzero adjacent-module input");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(inventorySlot, ItemStack.EMPTY);
        if (redstoneModule.getAdjacentComparatorInputSignal(helper.getLevel(), machine.getBlockPos(),
                machine, redstoneSlot, GridDirection.LEFT) != 0) {
            helper.fail("An empty analog-output module should not activate the Machine Mode connector marker");
            return;
        }

        circuit.setRotation(comparatorSlot, 3);
        circuit.toStack(redstoneStack);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIAMOND, 64));
        if (redstoneModule.getAdjacentComparatorInputSignal(helper.getLevel(), machine.getBlockPos(),
                machine, redstoneSlot, GridDirection.LEFT) != 0) {
            helper.fail("A comparator facing away from the adjacent module should not activate its connector marker");
            return;
        }
        helper.succeed();
    }

    /** Returns the first supported processing mode that is not disabled.
     *
     * @param module processing module whose mode list is inspected
     * @return first active mode
     * @throws IllegalStateException if the module has no active mode
     */
    private static ProcessingMode firstActiveMode(ProcessingModuleItem module) {
        for (ProcessingMode mode : module.getSupportedModes()) {
            if (mode.getRole() != ProcessingMode.Role.DISABLED) return mode;
        }
        throw new IllegalStateException(module.getClass().getSimpleName() + " has no active processing mode");
    }

    /** Checks a module's analog output against an expected signal strength.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine containing the module
     * @param moduleStack installed module stack under test
     * @param slot module grid slot
     * @param expected expected comparator strength
     * @param message failure message when the output differs
     * @return whether the actual output matches the expected value
     */
    private static boolean assertOutput(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                        ItemStack moduleStack, int slot, int expected, String message) {
        Item item = moduleStack.getItem();
        if (!(item instanceof IModuleAnalogOutput analogOutput)) {
            helper.fail(item + " must implement IModuleAnalogOutput");
            return false;
        }
        int actual = analogOutput.getComparatorOutputSignal(helper.getLevel(), machine.getBlockPos(),
                machine, slot, moduleStack);
        if (actual != expected) {
            helper.fail(message + "; expected " + expected + ", got " + actual);
            return false;
        }
        return true;
    }

    /** Places the standard Machine Framework fixture used by analog output tests.
     *
     * @param helper GameTest fixture and assertion context
     * @return placed machine, or {@code null} if its block entity was not created
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
    }
}