package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.AnvilModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BrewingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ComposterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrindstoneModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

@PrefixGameTestTemplate(false)
public class ProcessingModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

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
                || !allPotionsAre(machine, potionSlots, Potions.WATER)) {
            helper.fail("Brewing without fuel must not progress, consume the ingredient, or change the potions");
            return;
        }

        machine.setModuleData(brewingSlot, 0, 1);
        machine.setModuleData(brewingSlot, 2, 199);
        brewing.tickModule(helper.getLevel(), machinePos, machine, brewingSlot, brewingStack);

        if (machine.getModuleData(brewingSlot, 0) != 0
                || machine.getModuleData(brewingSlot, 2) != 0
                || !machine.getInventoryHandler().getStackInSlot(ingredientSlot).isEmpty()
                || !allPotionsAre(machine, potionSlots, Potions.AWKWARD)) {
            helper.fail("A fueled brewing batch should consume one ingredient and transform all valid potions");
            return;
        }
        helper.succeed();
    }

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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void anvilUsesVanillaRecipesAndMassRenaming(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createRepairTestMachine(helper);
        if (machine == null) return;

        int moduleSlot = 13;
        AnvilModuleItem anvil = ModItems.ANVIL_MODULE.get();
        ItemStack moduleStack = new ItemStack(anvil);
        int[] slots = configureProcessingModule(machine, moduleSlot, anvil, moduleStack);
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

    private static ItemStack createWaterPotion() {
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.of(Potions.WATER), Optional.empty(), List.of()));
        return potion;
    }

    private static MachineFrameworkBlockEntity createRepairTestMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        helper.fail("Machine framework block must create its block entity");
        return null;
    }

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

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processingOverlayDoesNotCoverSlotBelowDownButton(GameTestHelper helper) {
        ProcessingModuleItem module = ModItems.SMELTING_MODULE.get();
        if (module.doesOverlayCoverSlot(0, 0, 0, 36)) {
            helper.fail("The processing overlay must not cover the slot below its DOWN button");
            return;
        }

        helper.succeed();
    }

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