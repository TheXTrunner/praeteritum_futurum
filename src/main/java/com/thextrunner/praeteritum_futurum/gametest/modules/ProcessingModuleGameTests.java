package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.AnvilModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BrewingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ComposterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrindstoneModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.SmeltingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.StonecutterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.List;
import java.util.Optional;

/** GameTests for processing modes, recipe outputs, Observer events, and linked Tank XP. */
@PrefixGameTestTemplate(false)
public class ProcessingModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the processing module GameTest suite. */
    public ProcessingModuleGameTests() {
    }

    /** Checks furnace-family fuel modes remain module-specific and limited to one direction.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void furnaceFuelModeIsLimitedToOneDirection(GameTestHelper helper) {
        Item[] furnaceModules = {
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get()
        };

        for (Item item : furnaceModules) {
            if (!(item instanceof ProcessingModuleItem module)) {
                helper.fail("Furnace modules should use the shared processing module behavior");
                return;
            }

            ProcessingMode[] modes = module.getSupportedModes();
            if (modes.length != 4 || modes[2].getRole() != ProcessingMode.Role.OTHER
                    || !modes[2].getName().equals("FUEL")) {
                helper.fail("Furnace fuel modes should remain module-specific rather than use a shared role");
                return;
            }

            ItemStack stack = new ItemStack(item);
            String configKey = module.getModuleConfigKey();
            ProcessingModuleItem.setSlotMode(stack, GridDirection.UP, modes[1], configKey);
            ProcessingModuleItem.setSlotMode(stack, GridDirection.LEFT, modes[2], configKey);

            ProcessingMode nextMode = module.getCycledMode(stack, GridDirection.RIGHT, false);
            if (nextMode != modes[3]) {
                helper.fail("Each furnace module should enforce its own one-slot fuel limit");
                return;
            }
        }

        ProcessingModuleItem brewingModule = ModItems.BREWING_MODULE.get();
        ProcessingMode[] brewingModes = brewingModule.getSupportedModes();
        if (brewingModes.length != 3 || brewingModes[2].getRole() != ProcessingMode.Role.OTHER
                || !brewingModes[2].getName().equals("INGREDIENT")) {
            helper.fail("Brewing ingredient mode should remain defined by the Brewing Module");
            return;
        }

        ItemStack brewingStack = new ItemStack(ModItems.BREWING_MODULE.get());
        String brewingConfigKey = brewingModule.getModuleConfigKey();
        ProcessingModuleItem.setSlotMode(brewingStack, GridDirection.UP, brewingModes[1], brewingConfigKey);
        ProcessingModuleItem.setSlotMode(brewingStack, GridDirection.LEFT, brewingModes[2], brewingConfigKey);
        if (brewingModule.getCycledMode(brewingStack, GridDirection.UP, false) != brewingModes[0]) {
            helper.fail("Brewing should enforce its own one-slot ingredient limit during cycling");
            return;
        }

        helper.succeed();
    }

    /** Checks a furnace module may link one Tank in addition to its item-output Inventory.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void smeltingCanLinkOneTankBesidesItsItemOutput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        SmeltingModuleItem smelting = ModItems.SMELTING_MODULE.get();
        ItemStack stack = new ItemStack(smelting);
        String configKey = smelting.getModuleConfigKey();
        ProcessingModuleItem.setSlotMode(stack, GridDirection.UP, SmeltingModuleItem.SlotMode.INPUT, configKey);
        ProcessingModuleItem.setSlotMode(stack, GridDirection.LEFT, SmeltingModuleItem.SlotMode.FUEL, configKey);
        ProcessingModuleItem.setSlotMode(stack, GridDirection.DOWN, SmeltingModuleItem.SlotMode.OUTPUT, configKey);

        machine.getModuleHandler().setStackInSlot(moduleSlot, stack);
        machine.getModuleHandler().setStackInSlot(GridDirection.UP.getAdjacentSlotIndex(moduleSlot),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(moduleSlot),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.DOWN.getAdjacentSlotIndex(moduleSlot),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(moduleSlot),
                new ItemStack(ModItems.TANK_MODULE.get()));

        if (smelting.getCycledMode(stack, GridDirection.RIGHT, false, machine, moduleSlot)
                != SmeltingModuleItem.SlotMode.OUTPUT) {
            helper.fail("A furnace module should allow one Tank output in addition to its Inventory output");
            return;
        }
        helper.succeed();
    }

    /** Checks completed smelting recipes route their XP reward into a linked Tank.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void smeltingRoutesRecipeExperienceToLinkedTank(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        GridDirection inputDirection = GridDirection.UP;
        GridDirection fuelDirection = GridDirection.LEFT;
        GridDirection itemOutputDirection = GridDirection.DOWN;
        GridDirection tankOutputDirection = GridDirection.RIGHT;
        var smelting = ModItems.SMELTING_MODULE.get();
        ItemStack smeltingStack = new ItemStack(smelting);
        String configKey = smelting.getModuleConfigKey();
        ProcessingModuleItem.setSlotMode(smeltingStack, inputDirection, SmeltingModuleItem.SlotMode.INPUT, configKey);
        ProcessingModuleItem.setSlotMode(smeltingStack, fuelDirection, SmeltingModuleItem.SlotMode.FUEL, configKey);
        ProcessingModuleItem.setSlotMode(smeltingStack, itemOutputDirection, SmeltingModuleItem.SlotMode.OUTPUT, configKey);
        ProcessingModuleItem.setSlotMode(smeltingStack, tankOutputDirection, SmeltingModuleItem.SlotMode.OUTPUT, configKey);
        machine.getModuleHandler().setStackInSlot(moduleSlot, smeltingStack);

        int inputSlot = inputDirection.getAdjacentSlotIndex(moduleSlot);
        int fuelSlot = fuelDirection.getAdjacentSlotIndex(moduleSlot);
        int outputSlot = itemOutputDirection.getAdjacentSlotIndex(moduleSlot);
        int tankSlot = tankOutputDirection.getAdjacentSlotIndex(moduleSlot);
        machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(fuelSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.RAW_IRON));
        machine.setModuleData(moduleSlot, 0, 10);
        machine.setModuleData(moduleSlot, 2, 199);
        machine.setModuleData(moduleSlot, 3, 200);

        ItemStack liveTankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), machine, tankSlot, liveTankStack);
        smelting.tickModule(helper.getLevel(), machine.getBlockPos(), machine, moduleSlot,
                machine.getModuleHandler().getStackInSlot(moduleSlot));

        if (!machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(outputSlot).is(Items.IRON_INGOT)
                || machine.getInventoryHandler().getStackInSlot(outputSlot).getCount() != 1
                || tank.getFluidAmount() != 14
                || !tank.getFluid().is(ModFluids.EXPERIENCE.get())
                || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(moduleSlot)) != 1L) {
            helper.fail("One raw iron smelt should yield one ingot and route its 0.7 XP reward as 14 mB");
            return;
        }
        helper.succeed();
    }

    /** Checks furnace-family modules preserve fuel when recipe output is blocked.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void furnaceModulesDoNotConsumeFuelWhenOutputIsBlocked(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        ProcessingModuleItem[] modules = {
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get()
        };
        Item[] inputs = {Items.RAW_IRON, Items.RAW_IRON, Items.BEEF};
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));

        for (int i = 0; i < modules.length; i++) {
            int[] slots = configureFurnaceModule(machine, modules[i], new ItemStack(inputs[i]),
                    new ItemStack(Items.COAL), new ItemStack(Items.COBBLESTONE, 64));
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(13);
            modules[i].tickModule(helper.getLevel(), machinePos, machine, 13, moduleStack);

            if (machine.getInventoryHandler().getStackInSlot(slots[1]).getCount() != 1
                    || machine.getModuleData(13, 0) != 0
                    || !machine.getInventoryHandler().getStackInSlot(slots[2]).is(Items.COBBLESTONE)
                    || machine.getInventoryHandler().getStackInSlot(slots[2]).getCount() != 64
                    || ModuleObserverEvents.getCount(moduleStack) != 0L) {
                helper.fail("Furnace-family modules must not start burning fuel when the output cannot accept the recipe result: "
                        + modules[i].getDescriptionId());
                return;
            }
        }

        helper.succeed();
    }

    /** Checks lava-bucket fuel returns its empty Bucket remainder after processing.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void furnaceModulesReturnLavaBucketRemainder(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        ProcessingModuleItem[] modules = {
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get()
        };
        Item[] inputs = {Items.RAW_IRON, Items.RAW_IRON, Items.BEEF};
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));

        for (int i = 0; i < modules.length; i++) {
            int[] slots = configureFurnaceModule(machine, modules[i], new ItemStack(inputs[i]),
                    new ItemStack(Items.LAVA_BUCKET), ItemStack.EMPTY);
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(13);
            modules[i].tickModule(helper.getLevel(), machinePos, machine, 13, moduleStack);

            ItemStack fuelRemainder = machine.getInventoryHandler().getStackInSlot(slots[1]);
            if (!fuelRemainder.is(Items.BUCKET)
                    || machine.getModuleData(13, 0) <= 0
                    || machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()) {
                helper.fail("Furnace-family modules must return the empty Bucket when consuming a Lava Bucket: "
                        + modules[i].getDescriptionId());
                return;
            }
        }

        helper.succeed();
    }

    /** Checks furnace-family recipe completion increments the module's Observer event counter.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void furnaceModulesEmitObserverEventsForCompletedRecipes(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        ProcessingModuleItem[] modules = {
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get()
        };
        Item[] inputs = {Items.RAW_IRON, Items.RAW_IRON, Items.BEEF};
        Item[] expectedOutputs = {Items.IRON_INGOT, Items.IRON_INGOT, Items.COOKED_BEEF};
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));

        for (int i = 0; i < modules.length; i++) {
            int[] slots = configureFurnaceModule(machine, modules[i], new ItemStack(inputs[i]),
                    ItemStack.EMPTY, ItemStack.EMPTY);
            int cookTimeTotal = i == 0 ? 200 : 100;
            machine.setModuleData(13, 0, 1);
            machine.setModuleData(13, 2, cookTimeTotal - 1);
            machine.setModuleData(13, 3, cookTimeTotal);
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(13);
            modules[i].tickModule(helper.getLevel(), machinePos, machine, 13, moduleStack);

            ItemStack output = machine.getInventoryHandler().getStackInSlot(slots[2]);
            if (!machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()
                    || !output.is(expectedOutputs[i]) || output.getCount() != 1
                    || ModuleObserverEvents.getCount(moduleStack) != 1L) {
                helper.fail("A completed furnace-family recipe should emit one Observer action event: "
                        + modules[i].getDescriptionId());
                return;
            }
        }

        helper.succeed();
    }

    /** Installs a furnace-family module and links its input, fuel, and output inventories.
     *
     * @param machine machine receiving the module and linked inventories
     * @param module Smelting, Blast, or Smoker implementation to configure
     * @param input initial recipe input stack
     * @param fuel initial fuel stack
     * @param output initial output stack
     * @return linked inventory slots ordered as input, fuel, and output
     */
    private static int[] configureFurnaceModule(MachineFrameworkBlockEntity machine, ProcessingModuleItem module,
                                                 ItemStack input, ItemStack fuel, ItemStack output) {
        int moduleSlot = 13;
        GridDirection[] directions = {GridDirection.UP, GridDirection.LEFT, GridDirection.DOWN};
        ProcessingMode[] modes = module.getSupportedModes();
        ItemStack moduleStack = new ItemStack(module);
        int[] slots = new int[directions.length];

        for (int i = 0; i < directions.length; i++) {
            int adjacentSlot = directions[i].getAdjacentSlotIndex(moduleSlot);
            slots[i] = adjacentSlot;
            machine.getModuleHandler().setStackInSlot(adjacentSlot,
                    new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(moduleStack, directions[i], modes[i + 1], module.getModuleConfigKey());
        }

        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);
        machine.getInventoryHandler().setStackInSlot(slots[0], input);
        machine.getInventoryHandler().setStackInSlot(slots[1], fuel);
        machine.getInventoryHandler().setStackInSlot(slots[2], output);
        machine.setModuleData(moduleSlot, 0, 0);
        machine.setModuleData(moduleSlot, 2, 0);
        machine.setModuleData(moduleSlot, 3, 0);
        return slots;
    }

    /** Checks the Composter waits for maturation before placing Bone Meal in its output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(batch = "zzComposterMaturation", template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void composterWaitsBeforeProducingBoneMeal(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        ComposterModuleItem composter = ModItems.COMPOSTER_MODULE.get();
        ItemStack moduleStack = new ItemStack(composter);
        int[] inventorySlots = configureProcessingModule(machine, moduleSlot, composter, moduleStack);
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);
        machine.setModuleData(moduleSlot, 0, 6);
        machine.getInventoryHandler().setStackInSlot(inventorySlots[0], new ItemStack(Items.CAKE));

        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        composter.tickModule(helper.getLevel(), machinePos, machine, moduleSlot, moduleStack);
        if (machine.getModuleData(moduleSlot, 0) != 7
                || machine.getModuleData(moduleSlot, 1) != 20
                || !machine.getInventoryHandler().getStackInSlot(inventorySlots[3]).isEmpty()) {
            helper.fail("Reaching compost level 7 should start maturation instead of immediately producing bone meal");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(inventorySlots[1], new ItemStack(Items.CAKE));
        machine.getInventoryHandler().setStackInSlot(inventorySlots[3], new ItemStack(Items.COBBLESTONE, 64));
        for (int tick = 0; tick < 19; tick++) {
            composter.tickModule(helper.getLevel(), machinePos, machine, moduleSlot, moduleStack);
        }
        ItemStack blockedOutput = machine.getInventoryHandler().getStackInSlot(inventorySlots[3]);
        if (!blockedOutput.is(Items.COBBLESTONE) || blockedOutput.getCount() != 64
                || machine.getModuleData(moduleSlot, 0) != 7
                || machine.getModuleData(moduleSlot, 1) != 1
                || machine.getInventoryHandler().getStackInSlot(inventorySlots[1]).getCount() != 1) {
            helper.fail("The Composter should stay full and preserve new inputs during the 20-tick maturation delay");
            return;
        }

        composter.tickModule(helper.getLevel(), machinePos, machine, moduleSlot, moduleStack);
        if (machine.getModuleData(moduleSlot, 0) != 7 || machine.getModuleData(moduleSlot, 1) != 0
                || !machine.getInventoryHandler().getStackInSlot(inventorySlots[3]).is(Items.COBBLESTONE)
                || machine.getInventoryHandler().getStackInSlot(inventorySlots[1]).getCount() != 1) {
            helper.fail("A blocked output should leave the mature compost ready without consuming more inputs");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(inventorySlots[3], ItemStack.EMPTY);
        composter.tickModule(helper.getLevel(), machinePos, machine, moduleSlot, moduleStack);
        ItemStack output = machine.getInventoryHandler().getStackInSlot(inventorySlots[3]);
        if (!output.is(Items.BONE_MEAL) || output.getCount() != 1
                || machine.getModuleData(moduleSlot, 0) != 0
                || machine.getInventoryHandler().getStackInSlot(inventorySlots[1]).getCount() != 1) {
            helper.fail("The Composter should produce bone meal after 20 ticks without consuming another input");
            return;
        }
        helper.succeed();
    }

    /** Checks Brewing requires fuel and completes a recipe after fuel is supplied.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void brewingRequiresFuelAndBrewsWhenFueled(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int brewingSlot = 13;
        BrewingModuleItem brewing = ModItems.BREWING_MODULE.get();
        ItemStack brewingStack = new ItemStack(brewing);
        ProcessingMode[] modes = brewing.getSupportedModes();
        GridDirection[] potionDirections = {GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT};
        int[] potionSlots = new int[potionDirections.length];
        for (int i = 0; i < potionDirections.length; i++) {
            GridDirection direction = potionDirections[i];
            int inventorySlot = direction.getAdjacentSlotIndex(brewingSlot);
            potionSlots[i] = inventorySlot;
            machine.getModuleHandler().setStackInSlot(inventorySlot,
                    new ItemStack(ModItems.INVENTORY_MODULE.get()));
            machine.getInventoryHandler().setStackInSlot(inventorySlot, createWaterPotion());
            ProcessingModuleItem.setSlotMode(brewingStack, direction, modes[1], brewing.getModuleConfigKey());
        }

        int ingredientSlot = GridDirection.RIGHT.getAdjacentSlotIndex(brewingSlot);
        machine.getModuleHandler().setStackInSlot(ingredientSlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(ingredientSlot, new ItemStack(Items.NETHER_WART));
        ProcessingModuleItem.setSlotMode(brewingStack, GridDirection.RIGHT, modes[2], brewing.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(brewingSlot, brewingStack);
        machine.setModuleData(brewingSlot, 0, 0);
        machine.setModuleData(brewingSlot, 2, 199);
        machine.setModuleData(brewingSlot, 3, 200);

        brewing.tickModule(helper.getLevel(), machinePos, machine, brewingSlot, brewingStack);

        if (machine.getModuleData(brewingSlot, 0) != 0
                || machine.getModuleData(brewingSlot, 2) != 199
                || machine.getInventoryHandler().getStackInSlot(ingredientSlot).getCount() != 1
                || !allPotionsAre(machine, potionSlots, Potions.WATER)
                || ModuleObserverEvents.getCount(brewingStack) != 0L) {
            helper.fail("Brewing without fuel must not progress, consume the ingredient, or change the potions");
            return;
        }

        machine.setModuleData(brewingSlot, 0, 1);
        machine.setModuleData(brewingSlot, 2, 199);
        brewing.tickModule(helper.getLevel(), machinePos, machine, brewingSlot, brewingStack);

        if (machine.getModuleData(brewingSlot, 0) != 0
                || machine.getModuleData(brewingSlot, 2) != 0
                || !machine.getInventoryHandler().getStackInSlot(ingredientSlot).isEmpty()
                || !allPotionsAre(machine, potionSlots, Potions.AWKWARD)
                || ModuleObserverEvents.getCount(brewingStack) != 1L) {
            helper.fail("A fueled brewing batch should consume one ingredient and transform all valid potions");
            return;
        }
        helper.succeed();
    }

    /** Checks Stonecutter Observer events are emitted only after its output is committed.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void stonecutterEmitsObserverEventOnlyAfterOutputCommit(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        GridDirection inputDirection = GridDirection.UP;
        GridDirection outputDirection = GridDirection.DOWN;
        int inputSlot = inputDirection.getAdjacentSlotIndex(moduleSlot);
        int outputSlot = outputDirection.getAdjacentSlotIndex(moduleSlot);
        StonecutterModuleItem stonecutter = ModItems.STONECUTTER_MODULE.get();
        ItemStack moduleStack = new ItemStack(stonecutter);
        stonecutter.setConfigSlotItem(moduleStack, new ItemStack(Items.STONE_BRICK_SLAB),
                helper.getLevel().registryAccess());
        ProcessingModuleItem.setSlotMode(moduleStack, inputDirection, StonecutterModuleItem.SlotMode.INPUT,
                stonecutter.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, outputDirection, StonecutterModuleItem.SlotMode.OUTPUT,
                stonecutter.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.STONE_BRICKS));
        machine.getInventoryHandler().setStackInSlot(outputSlot, new ItemStack(Items.COBBLESTONE, 64));

        stonecutter.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine,
                moduleSlot, moduleStack);
        if (ModuleObserverEvents.getCount(moduleStack) != 0L
                || !machine.getInventoryHandler().getStackInSlot(inputSlot).is(Items.STONE_BRICKS)
                || !machine.getInventoryHandler().getStackInSlot(outputSlot).is(Items.COBBLESTONE)) {
            helper.fail("A blocked Stonecutter output must not emit an Observer event or consume input");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(outputSlot, ItemStack.EMPTY);
        stonecutter.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine,
                moduleSlot, moduleStack);
        ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
        if (!machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                || !output.is(Items.STONE_BRICK_SLAB) || output.getCount() != 2
                || ModuleObserverEvents.getCount(moduleStack) != 1L) {
            helper.fail("A committed Stonecutter batch should emit one Observer action event");
            return;
        }
        helper.succeed();
    }

    /** Checks Brewing flow indicators represent the transformed Potion leaving the module.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void brewingPotionFlowIndicatorShowsTransformedPotionLeavingModule(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int brewingSlot = 13;
        GridDirection direction = GridDirection.UP;
        int inventorySlot = direction.getAdjacentSlotIndex(brewingSlot);
        BrewingModuleItem brewing = ModItems.BREWING_MODULE.get();
        ItemStack brewingStack = new ItemStack(brewing);
        machine.getModuleHandler().setStackInSlot(inventorySlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(brewingSlot, brewingStack);
        ProcessingModuleItem.setSlotMode(brewingStack, direction,
                brewing.getSupportedModes()[1], brewing.getModuleConfigKey());

        List<ModuleFlowIndicator> indicators = brewing.getModuleFlowIndicators(brewingStack, machine, brewingSlot);
        if (indicators.size() != 1
                || indicators.get(0).flowDirection() != ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE) {
            helper.fail("Potion flow should point out of the Brewing Module to show the transformed result");
            return;
        }
        helper.succeed();
    }

    /** Checks Grindstone routes its vanilla XP reward into a linked Tank without spawning an orb.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void grindstoneRoutesVanillaExperienceToTankWithoutWorldOrbs(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(moduleSlot);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(moduleSlot);
        int tankSlot = GridDirection.DOWN.getAdjacentSlotIndex(moduleSlot);
        int extraTankSlot = GridDirection.LEFT.getAdjacentSlotIndex(moduleSlot);
        GrindstoneModuleItem grindstone = ModItems.GRINDSTONE_MODULE.get();
        ItemStack moduleStack = new ItemStack(grindstone);
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.UP, GrindstoneModuleItem.SlotMode.INPUT,
                grindstone.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.RIGHT, GrindstoneModuleItem.SlotMode.OUTPUT,
                grindstone.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(extraTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        if (grindstone.getCycledMode(moduleStack, GridDirection.DOWN, false, machine, moduleSlot)
                != GrindstoneModuleItem.SlotMode.OUTPUT) {
            helper.fail("Grindstone should allow one adjacent Tank as an XP OUTPUT alongside its item OUTPUT");
            return;
        }
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.DOWN, GrindstoneModuleItem.SlotMode.OUTPUT,
                grindstone.getModuleConfigKey());
        if (grindstone.getCycledMode(moduleStack, GridDirection.LEFT, false, machine, moduleSlot)
                != GrindstoneModuleItem.SlotMode.DISABLED) {
            helper.fail("Grindstone should limit XP routing to one adjacent Tank OUTPUT");
            return;
        }
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);

        ItemStack enchantedSword = new ItemStack(Items.IRON_SWORD);
        enchantedSword.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SHARPNESS).orElseThrow(), 1);
        machine.getInventoryHandler().setStackInSlot(inputSlot, enchantedSword);

        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), machine, tankSlot, tankStack);
        if (tank == null) {
            helper.fail("The linked Tank Module should expose its stored fluid handler");
            return;
        }
        ExperienceOrb existingOrb = new ExperienceOrb(helper.getLevel(), machine.getBlockPos().getX() + 0.5D,
                machine.getBlockPos().getY() + 0.5D, machine.getBlockPos().getZ() + 0.5D, 1);
        helper.getLevel().addFreshEntity(existingOrb);

        grindstone.tickModule(helper.getLevel(), machine.getBlockPos(), machine, moduleSlot,
                machine.getModuleHandler().getStackInSlot(moduleSlot));

        FluidStack storedExperience = tank.getFluid();
        List<ExperienceOrb> nearbyOrbs = helper.getLevel().getEntitiesOfClass(ExperienceOrb.class,
                new AABB(machine.getBlockPos()).inflate(2.0D));
        if (!storedExperience.is(ModFluids.EXPERIENCE.get()) || storedExperience.getAmount() <= 0
                || storedExperience.getAmount() % 20 != 0 || nearbyOrbs.size() != 1
                || !nearbyOrbs.getFirst().getUUID().equals(existingOrb.getUUID())
                || existingOrb.getValue() != 1
                || !machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(outputSlot).is(Items.IRON_SWORD)
                || EnchantmentHelper.hasAnyEnchantments(machine.getInventoryHandler().getStackInSlot(outputSlot))
                || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(moduleSlot)) != 1L) {
            helper.fail("The vanilla Grindstone XP reward should be routed once into its Tank without leaving a world orb");
            return;
        }
        helper.succeed();
    }

    /** Checks Grindstone uses the vanilla XP orb reward when its linked Tank cannot accept XP.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void grindstoneKeepsVanillaXpOrbWhenOutputTankIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(moduleSlot);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(moduleSlot);
        int tankSlot = GridDirection.DOWN.getAdjacentSlotIndex(moduleSlot);
        GrindstoneModuleItem grindstone = ModItems.GRINDSTONE_MODULE.get();
        ItemStack moduleStack = new ItemStack(grindstone);
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.UP, GrindstoneModuleItem.SlotMode.INPUT,
                grindstone.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.RIGHT, GrindstoneModuleItem.SlotMode.OUTPUT,
                grindstone.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.DOWN, GrindstoneModuleItem.SlotMode.OUTPUT,
                grindstone.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);

        ItemStack enchantedSword = new ItemStack(Items.IRON_SWORD);
        enchantedSword.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SHARPNESS).orElseThrow(), 1);
        machine.getInventoryHandler().setStackInSlot(inputSlot, enchantedSword);

        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), machine, tankSlot, tankStack);
        if (tank == null) {
            helper.fail("The linked Tank Module should expose its stored fluid handler");
            return;
        }
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), TankModuleItem.CAPACITY),
                IFluidHandler.FluidAction.EXECUTE);

        grindstone.tickModule(helper.getLevel(), machine.getBlockPos(), machine, moduleSlot,
                machine.getModuleHandler().getStackInSlot(moduleSlot));

        boolean spawnedOrb = !helper.getLevel().getEntitiesOfClass(ExperienceOrb.class,
                new AABB(machine.getBlockPos()).inflate(2.0D)).isEmpty();
        if (tank.getFluidAmount() != TankModuleItem.CAPACITY || !spawnedOrb
                || !machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(outputSlot).is(Items.IRON_SWORD)
                || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(moduleSlot)) != 1L) {
            helper.fail("A full Tank should retain its fluid and let the vanilla Grindstone reward orb spawn");
            return;
        }
        helper.succeed();
    }

    /** Checks Grindstone input validity and two-input recipes match vanilla menu behavior.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void grindstoneUsesVanillaInputRulesAndTwoSlotRecipe(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        GrindstoneModuleItem grindstone = ModItems.GRINDSTONE_MODULE.get();
        ItemStack moduleStack = new ItemStack(grindstone);
        int[] slots = configureProcessingModule(machine, moduleSlot, grindstone, moduleStack);
        Item[] invalidItems = {Items.MELON, Items.DIRT, Items.IRON_INGOT, Items.APPLE};
        for (Item invalidItem : invalidItems) {
            machine.getInventoryHandler().setStackInSlot(slots[0], new ItemStack(invalidItem));
            machine.getInventoryHandler().setStackInSlot(slots[1], ItemStack.EMPTY);
            grindstone.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);
            if (!machine.getInventoryHandler().getStackInSlot(slots[0]).is(invalidItem)
                    || !machine.getInventoryHandler().getStackInSlot(slots[3]).isEmpty()) {
                helper.fail("The Grindstone Module must leave non-damageable, unenchanted items untouched");
                return;
            }

            machine.getInventoryHandler().setStackInSlot(slots[1], new ItemStack(invalidItem));
            grindstone.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);
            if (!machine.getInventoryHandler().getStackInSlot(slots[0]).is(invalidItem)
                    || !machine.getInventoryHandler().getStackInSlot(slots[1]).is(invalidItem)
                    || !machine.getInventoryHandler().getStackInSlot(slots[3]).isEmpty()) {
                helper.fail("The Grindstone Module must not combine unrelated stackable items");
                return;
            }
        }

        ItemStack enchantedSword = new ItemStack(Items.IRON_SWORD);
        enchantedSword.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SHARPNESS).orElseThrow(), 1);
        machine.getInventoryHandler().setStackInSlot(slots[0], enchantedSword);
        machine.getInventoryHandler().setStackInSlot(slots[1], ItemStack.EMPTY);
        grindstone.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);
        if (!machine.getInventoryHandler().getStackInSlot(slots[3]).is(Items.IRON_SWORD)
                || EnchantmentHelper.hasAnyEnchantments(machine.getInventoryHandler().getStackInSlot(slots[3]))
                || !machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()) {
            helper.fail("The Grindstone Module should disenchant a single valid item");
            return;
        }
        machine.getInventoryHandler().setStackInSlot(slots[3], ItemStack.EMPTY);

        ItemStack firstTool = new ItemStack(Items.IRON_PICKAXE);
        firstTool.setDamageValue(100);
        ItemStack secondTool = new ItemStack(Items.IRON_PICKAXE);
        secondTool.setDamageValue(200);
        ItemStack thirdTool = new ItemStack(Items.IRON_PICKAXE);
        thirdTool.setDamageValue(50);
        machine.getInventoryHandler().setStackInSlot(slots[0], firstTool);
        machine.getInventoryHandler().setStackInSlot(slots[1], secondTool);
        machine.getInventoryHandler().setStackInSlot(slots[2], thirdTool);

        grindstone.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        ItemStack repairedPickaxe = machine.getInventoryHandler().getStackInSlot(slots[3]);
        if (!repairedPickaxe.is(Items.IRON_PICKAXE)
                || repairedPickaxe.getDamageValue() >= firstTool.getDamageValue()
                || !machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(slots[1]).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(slots[2]).is(Items.IRON_PICKAXE)) {
            helper.fail("The Grindstone Module should use two recipe inputs and leave additional inputs untouched");
            return;
        }
        helper.succeed();
    }

    /** Checks Anvil processing follows vanilla repair recipes and supports mass renaming.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilUsesVanillaRecipesAndMassRenaming(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        AnvilModuleItem anvil = ModItems.ANVIL_MODULE.get();
        ItemStack moduleStack = new ItemStack(anvil);
        int[] slots = configureProcessingModule(machine, moduleSlot, anvil, moduleStack);
        machine.getModuleHandler().setStackInSlot(slots[2], new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank xpTank = TankModuleItem.getTank(helper.getLevel(), machine, slots[2],
                machine.getModuleHandler().getStackInSlot(slots[2]));
        xpTank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), TankModuleItem.CAPACITY),
                IFluidHandler.FluidAction.EXECUTE);
        machine.getInventoryHandler().setStackInSlot(slots[0], new ItemStack(Items.MELON));
        machine.getInventoryHandler().setStackInSlot(slots[1], new ItemStack(Items.MELON));

        anvil.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        if (!machine.getInventoryHandler().getStackInSlot(slots[0]).is(Items.MELON)
                || !machine.getInventoryHandler().getStackInSlot(slots[1]).is(Items.MELON)
                || !machine.getInventoryHandler().getStackInSlot(slots[3]).isEmpty()) {
            helper.fail("The Anvil Module must not combine unrelated stackable items");
            return;
        }

        ItemStack enchantedSword = new ItemStack(Items.DIAMOND_SWORD);
        enchantedSword.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SHARPNESS).orElseThrow(), 1);
        machine.getInventoryHandler().setStackInSlot(slots[0], new ItemStack(Items.MELON));
        machine.getInventoryHandler().setStackInSlot(slots[1], enchantedSword);
        anvil.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        if (!machine.getInventoryHandler().getStackInSlot(slots[0]).is(Items.MELON)
                || !machine.getInventoryHandler().getStackInSlot(slots[1]).is(Items.DIAMOND_SWORD)
                || !machine.getInventoryHandler().getStackInSlot(slots[3]).isEmpty()) {
            helper.fail("The Anvil Module must reject enchantments unsupported by ordinary input items");
            return;
        }

        var sharpness = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SHARPNESS).orElseThrow();
        ItemStack enchantedBook = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable bookEnchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        bookEnchantments.set(sharpness, 1);
        enchantedBook.set(DataComponents.STORED_ENCHANTMENTS, bookEnchantments.toImmutable());
        machine.getInventoryHandler().setStackInSlot(slots[0], new ItemStack(Items.DIAMOND_SWORD));
        machine.getInventoryHandler().setStackInSlot(slots[1], enchantedBook);
        anvil.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        ItemStack enchantedResult = machine.getInventoryHandler().getStackInSlot(slots[3]);
        if (!enchantedResult.is(Items.DIAMOND_SWORD)
                || !EnchantmentHelper.hasAnyEnchantments(enchantedResult)
                || !machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(slots[1]).isEmpty()) {
            helper.fail("The Anvil Module should apply compatible enchanted-book recipes");
            return;
        }
        machine.getInventoryHandler().setStackInSlot(slots[3], ItemStack.EMPTY);

        ItemStack firstTool = new ItemStack(Items.IRON_PICKAXE);
        firstTool.setDamageValue(100);
        ItemStack secondTool = new ItemStack(Items.IRON_PICKAXE);
        secondTool.setDamageValue(200);
        machine.getInventoryHandler().setStackInSlot(slots[0], firstTool);
        machine.getInventoryHandler().setStackInSlot(slots[1], secondTool);

        anvil.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        ItemStack combinedPickaxe = machine.getInventoryHandler().getStackInSlot(slots[3]);
        if (!combinedPickaxe.is(Items.IRON_PICKAXE)
                || combinedPickaxe.getDamageValue() >= firstTool.getDamageValue()
                || !machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(slots[1]).isEmpty()) {
            helper.fail("The Anvil Module should still combine matching damageable items");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(slots[3], ItemStack.EMPTY);
        ItemStack damagedSword = new ItemStack(Items.IRON_SWORD);
        damagedSword.setDamageValue(200);
        machine.getInventoryHandler().setStackInSlot(slots[0], damagedSword);
        machine.getInventoryHandler().setStackInSlot(slots[1], new ItemStack(Items.IRON_INGOT, 4));

        anvil.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        ItemStack repairedSword = machine.getInventoryHandler().getStackInSlot(slots[3]);
        if (!repairedSword.is(Items.IRON_SWORD)
                || repairedSword.getDamageValue() != 0
                || !machine.getInventoryHandler().getStackInSlot(slots[0]).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(slots[1]).isEmpty()) {
            helper.fail("The Anvil Module should use vanilla repair materials and consume the required amount");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(slots[3], ItemStack.EMPTY);
        machine.getInventoryHandler().setStackInSlot(slots[0], new ItemStack(Items.MELON, 4));
        anvil.setText(machine.getModuleHandler().getStackInSlot(moduleSlot), "Named Melon");

        anvil.tickModule(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), machine, moduleSlot, moduleStack);

        ItemStack renamedMelon = machine.getInventoryHandler().getStackInSlot(slots[3]);
        ItemStack remainingMelons = machine.getInventoryHandler().getStackInSlot(slots[0]);
        if (!renamedMelon.is(Items.MELON)
                || renamedMelon.get(DataComponents.CUSTOM_NAME) == null
                || !renamedMelon.get(DataComponents.CUSTOM_NAME).getString().equals("Named Melon")
                || renamedMelon.getCount() != 4
                || !remainingMelons.isEmpty()) {
            helper.fail("Anvil rename operations should rename the whole stack without duplicating items");
            return;
        }
        helper.succeed();
    }

    /** Checks an Anvil Module can link an adjacent Tank as an experience input.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilCanConfigureAdjacentTankAsXpInput(GameTestHelper helper) {
        AnvilTankSetup setup = createAnvilTankSetup(helper);
        if (setup == null) return;

        ProcessingMode nextMode = setup.anvil().getCycledMode(new ItemStack(setup.anvil()), GridDirection.UP, false,
                setup.machine(), setup.moduleSlot());
        if (nextMode != AnvilModuleItem.SlotMode.INPUT) {
            helper.fail("Anvil should allow an adjacent Tank Module as a configured XP input");
            return;
        }
        helper.succeed();
    }

    /** Checks an Anvil rename consumes the exact XP-fluid amount charged by vanilla.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilConsumesExactXpFluidForVanillaRenameCost(GameTestHelper helper) {
        AnvilTankSetup setup = createAnvilTankSetup(helper);
        if (setup == null) return;

        setup.anvil().setText(setup.moduleStack(), "Paid Name");
        setup.machine().getModuleHandler().setStackInSlot(setup.moduleSlot(), setup.moduleStack());
        setup.machine().getInventoryHandler().setStackInSlot(setup.inputSlot(), new ItemStack(Items.MELON));
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), setup.machine(), setup.bankTankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.bankTankSlot()));
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 40), IFluidHandler.FluidAction.EXECUTE);

        setup.anvil().tickModule(helper.getLevel(), setup.machine().getBlockPos(), setup.machine(),
                setup.moduleSlot(), setup.machine().getModuleHandler().getStackInSlot(setup.moduleSlot()));

        ItemStack result = setup.machine().getInventoryHandler().getStackInSlot(setup.outputSlot());
        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(helper.getLevel(),
                setup.machine().getBlockPos(), setup.machine(), setup.tankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.tankSlot()));
        if (!result.is(Items.MELON) || result.get(DataComponents.CUSTOM_NAME) == null
                || !result.get(DataComponents.CUSTOM_NAME).getString().equals("Paid Name")
                || !setup.machine().getInventoryHandler().getStackInSlot(setup.inputSlot()).isEmpty()
                || bank == null || bank.getFluidInTank(0).getAmount() != 20
                || ModuleObserverEvents.getCount(setup.machine().getModuleHandler()
                .getStackInSlot(setup.moduleSlot())) != 1L) {
            helper.fail("A one-level rename should consume exactly 20 mB from its linked XP Tank bank; result="
                    + result + ", stored fluid=" + (bank == null ? "missing" : bank.getFluidInTank(0)));
            return;
        }
        helper.succeed();
    }

    /** Checks an Anvil leaves its inputs untouched when a linked Tank cannot pay the XP cost.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilDoesNotConsumeInputsWhenLinkedTankCannotPay(GameTestHelper helper) {
        AnvilTankSetup setup = createAnvilTankSetup(helper);
        if (setup == null) return;

        setup.anvil().setText(setup.moduleStack(), "Unpaid Name");
        setup.machine().getModuleHandler().setStackInSlot(setup.moduleSlot(), setup.moduleStack());
        ItemStack input = new ItemStack(Items.MELON);
        setup.machine().getInventoryHandler().setStackInSlot(setup.inputSlot(), input.copy());
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), setup.machine(), setup.bankTankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.bankTankSlot()));
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 19), IFluidHandler.FluidAction.EXECUTE);

        setup.anvil().tickModule(helper.getLevel(), setup.machine().getBlockPos(), setup.machine(),
                setup.moduleSlot(), setup.machine().getModuleHandler().getStackInSlot(setup.moduleSlot()));

        if (!ItemStack.isSameItemSameComponents(input,
                setup.machine().getInventoryHandler().getStackInSlot(setup.inputSlot()))
                || !setup.machine().getInventoryHandler().getStackInSlot(setup.outputSlot()).isEmpty()
                || tank.getFluidAmount() != 19
                || ModuleObserverEvents.getCount(setup.machine().getModuleHandler()
                .getStackInSlot(setup.moduleSlot())) != 0L) {
            helper.fail("Anvil must leave its inputs and a partial XP balance untouched when the full cost is unavailable");
            return;
        }
        helper.succeed();
    }

    /** Checks an Anvil does not drain its XP Tank when result output is blocked.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilDoesNotDrainTankWhenResultOutputIsBlocked(GameTestHelper helper) {
        AnvilTankSetup setup = createAnvilTankSetup(helper);
        if (setup == null) return;

        setup.anvil().setText(setup.moduleStack(), "Blocked Name");
        setup.machine().getModuleHandler().setStackInSlot(setup.moduleSlot(), setup.moduleStack());
        ItemStack input = new ItemStack(Items.MELON);
        setup.machine().getInventoryHandler().setStackInSlot(setup.inputSlot(), input.copy());
        ItemStack blockedOutput = new ItemStack(Items.DIRT);
        setup.machine().getInventoryHandler().setStackInSlot(setup.outputSlot(), blockedOutput.copy());
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), setup.machine(), setup.bankTankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.bankTankSlot()));
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 40), IFluidHandler.FluidAction.EXECUTE);

        setup.anvil().tickModule(helper.getLevel(), setup.machine().getBlockPos(), setup.machine(),
                setup.moduleSlot(), setup.machine().getModuleHandler().getStackInSlot(setup.moduleSlot()));

        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(helper.getLevel(),
                setup.machine().getBlockPos(), setup.machine(), setup.tankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.tankSlot()));
        if (!ItemStack.isSameItemSameComponents(input,
                setup.machine().getInventoryHandler().getStackInSlot(setup.inputSlot()))
                || !ItemStack.isSameItemSameComponents(blockedOutput,
                setup.machine().getInventoryHandler().getStackInSlot(setup.outputSlot()))
                || bank == null || bank.getFluidInTank(0).getAmount() != 40
                || ModuleObserverEvents.getCount(setup.machine().getModuleHandler()
                .getStackInSlot(setup.moduleSlot())) != 0L) {
            helper.fail("Blocked Anvil output must preserve input items and the full linked Tank balance");
            return;
        }
        helper.succeed();
    }

    /** Checks high-cost Anvil operations charge their exact XP-fluid price above the usual level ceiling.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilChargesTankForOperationsAboveVanillaCostCeiling(GameTestHelper helper) {
        AnvilTankSetup setup = createAnvilTankSetup(helper);
        if (setup == null) return;

        ItemStack input = new ItemStack(Items.DIAMOND_SWORD);
        input.setDamageValue(300);
        input.set(DataComponents.REPAIR_COST, 39);
        ItemStack repairMaterial = new ItemStack(Items.DIAMOND);
        Player referencePlayer = helper.makeMockPlayer(GameType.CREATIVE);
        AnvilMenu referenceMenu = new AnvilMenu(0, referencePlayer.getInventory(),
                ContainerLevelAccess.create(helper.getLevel(), setup.machine().getBlockPos()));
        referencePlayer.getAbilities().instabuild = true;
        referenceMenu.getSlot(AnvilMenu.INPUT_SLOT).set(input.copy());
        referenceMenu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(repairMaterial.copy());
        int expectedCost = referenceMenu.getCost();
        if (expectedCost < 40 || referenceMenu.getSlot(AnvilMenu.RESULT_SLOT).getItem().isEmpty()) {
            helper.fail("Regression setup must produce a valid Anvil repair costing at least 40 levels; cost="
                    + expectedCost + ", result=" + referenceMenu.getSlot(AnvilMenu.RESULT_SLOT).getItem());
            return;
        }

        setup.machine().getModuleHandler().setStackInSlot(setup.moduleSlot(), setup.moduleStack());
        setup.machine().getInventoryHandler().setStackInSlot(setup.inputSlot(), input.copy());
        setup.machine().getInventoryHandler().setStackInSlot(setup.secondInputSlot(), repairMaterial.copy());
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), setup.machine(), setup.bankTankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.bankTankSlot()));
        int requiredFluid = expectedCost * 20;
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), requiredFluid), IFluidHandler.FluidAction.EXECUTE);

        setup.anvil().tickModule(helper.getLevel(), setup.machine().getBlockPos(), setup.machine(),
                setup.moduleSlot(), setup.machine().getModuleHandler().getStackInSlot(setup.moduleSlot()));

        ItemStack result = setup.machine().getInventoryHandler().getStackInSlot(setup.outputSlot());
        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(helper.getLevel(),
                setup.machine().getBlockPos(), setup.machine(), setup.tankSlot(),
                setup.machine().getModuleHandler().getStackInSlot(setup.tankSlot()));
        if (!result.is(Items.DIAMOND_SWORD)
                || !setup.machine().getInventoryHandler().getStackInSlot(setup.inputSlot()).isEmpty()
                || !setup.machine().getInventoryHandler().getStackInSlot(setup.secondInputSlot()).isEmpty()
                || bank == null || !bank.getFluidInTank(0).isEmpty()) {
            helper.fail("Above-ceiling Anvil operations should complete only after draining their exact XP-fluid price");
            return;
        }
        helper.succeed();
    }

    /** Machine and slot references shared by the Anvil Tank XP tests.
     *
     * @param machine machine containing the Anvil and linked storage
     * @param anvil Anvil Module implementation under test
     * @param moduleStack configured Anvil Module stack
     * @param moduleSlot Anvil module grid slot
     * @param inputSlot first input Inventory Module slot
     * @param secondInputSlot second input Inventory Module slot
     * @param tankSlot XP input Tank Module slot
     * @param bankTankSlot adjacent Tank Module slot sharing the XP bank
     * @param outputSlot result Inventory Module slot
     */
    private record AnvilTankSetup(MachineFrameworkBlockEntity machine, AnvilModuleItem anvil,
                                  ItemStack moduleStack, int moduleSlot, int inputSlot, int secondInputSlot,
                                  int tankSlot, int bankTankSlot, int outputSlot) {}

    /** Creates the configured Anvil, input/output inventories, and connected Tank bank.
     *
     * @param helper GameTest fixture and assertion context
     * @return configured setup, or {@code null} if the machine block entity could not be created
     */
    private static AnvilTankSetup createAnvilTankSetup(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return null;

        int moduleSlot = 13;
        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(moduleSlot);
        int secondInputSlot = GridDirection.DOWN.getAdjacentSlotIndex(moduleSlot);
        int tankSlot = GridDirection.UP.getAdjacentSlotIndex(moduleSlot);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(moduleSlot);
        int bankTankSlot = GridDirection.LEFT.getAdjacentSlotIndex(tankSlot);
        AnvilModuleItem anvil = ModItems.ANVIL_MODULE.get();
        ItemStack moduleStack = new ItemStack(anvil);
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.LEFT, AnvilModuleItem.SlotMode.INPUT,
                anvil.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.UP, AnvilModuleItem.SlotMode.INPUT,
                anvil.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.DOWN, AnvilModuleItem.SlotMode.INPUT,
                anvil.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.RIGHT, AnvilModuleItem.SlotMode.OUTPUT,
                anvil.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondInputSlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(bankTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);
        return new AnvilTankSetup(machine, anvil, moduleStack, moduleSlot, inputSlot, secondInputSlot, tankSlot,
                bankTankSlot, outputSlot);
    }

    /** Creates a plain water Potion stack for Brewing input fixtures.
     *
     * @return water Potion item stack
     */
    private static ItemStack createWaterPotion() {
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.of(Potions.WATER), Optional.empty(), List.of()));
        return potion;
    }

    /** Places the standard machine fixture used by processing and repair tests.
     *
     * @param helper GameTest fixture and assertion context
     * @return placed machine, or {@code null} after recording a fixture failure
     */
    private static MachineFrameworkBlockEntity createRepairTestMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
    }

    /** Installs adjacent input/output inventories and configures a processing module's directions.
     *
     * @param machine machine containing the module grid
     * @param moduleSlot processing module grid slot
     * @param module processing module implementation
     * @param moduleStack processing module stack to configure and install
     * @return input slot indices followed by the output slot index
     */
    private static int[] configureProcessingModule(MachineFrameworkBlockEntity machine, int moduleSlot,
                                                   ProcessingModuleItem module, ItemStack moduleStack) {
        GridDirection[] inputDirections = {GridDirection.UP, GridDirection.RIGHT, GridDirection.DOWN};
        int[] slots = new int[4];
        ProcessingMode[] modes = module.getSupportedModes();
        for (int i = 0; i < inputDirections.length; i++) {
            GridDirection direction = inputDirections[i];
            int inputSlot = direction.getAdjacentSlotIndex(moduleSlot);
            slots[i] = inputSlot;
            machine.getModuleHandler().setStackInSlot(inputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(moduleStack, direction, modes[1], module.getModuleConfigKey());
        }

        GridDirection outputDirection = GridDirection.LEFT;
        int outputSlot = outputDirection.getAdjacentSlotIndex(moduleSlot);
        slots[3] = outputSlot;
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ProcessingModuleItem.setSlotMode(moduleStack, outputDirection, modes[2], module.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);
        return slots;
    }

    /** Checks whether every supplied inventory slot contains the expected Potion contents.
     *
     * @param machine machine whose inventory is checked
     * @param potionSlots inventory slot indices to inspect
     * @param expected expected Potion holder
     * @return whether all slots contain the expected Potion
     */
    private static boolean allPotionsAre(MachineFrameworkBlockEntity machine, int[] potionSlots,
                                         net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> expected) {
        for (int potionSlot : potionSlots) {
            PotionContents contents = machine.getInventoryHandler().getStackInSlot(potionSlot)
                    .get(DataComponents.POTION_CONTENTS);
            if (contents == null || !contents.potion().filter(expected::equals).isPresent()) {
                return false;
            }
        }
        return true;
    }

    /** Checks a processing overlay's down-direction button does not cover the inventory slot below it.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingOverlayDoesNotCoverSlotBelowDownButton(GameTestHelper helper) {
        ProcessingModuleItem module = ModItems.SMELTING_MODULE.get();
        if (module.doesOverlayCoverSlot(0, 0, 0, 36)) {
            helper.fail("The processing overlay must not cover the slot below its DOWN button");
            return;
        }

        helper.succeed();
    }

    /** Checks adjacent-module overlay buttons beyond a machine grid border are ignored.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void adjacentModuleOverlaysIgnoreButtonsBeyondGridBorders(GameTestHelper helper) {
        BaseModuleItem[] modules = {
                ModItems.SMELTING_MODULE.get(),
                ModItems.EJECTION_MODULE.get(),
                ModItems.JUKEBOX_MODULE.get(),
                ModItems.BLOCK_MANIPULATOR_MODULE.get()
        };

        for (BaseModuleItem module : modules) {
            module.setOverlaySlotIndex(18);
            boolean downButtonHit = module.isInsideOverlay(8, 80, 0, 54);
            boolean leftButtonHit = module.isInsideOverlay(-10, 62, 0, 54);
            boolean validUpButtonHit = module.isInsideOverlay(8, 44, 0, 54);
            boolean hidesPlayerInventory = module.doesOverlayCoverSlot(0, 54, 0, 84);
            module.setOverlaySlotIndex(-1);

            if (downButtonHit || leftButtonHit || !validUpButtonHit || hidesPlayerInventory) {
                helper.fail("Configurable module overlays should ignore out-of-grid buttons without hiding player inventory");
                return;
            }
        }

        helper.succeed();
    }
}