package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.BrewingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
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

    private static ItemStack createWaterPotion() {
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.of(Potions.WATER), Optional.empty(), List.of()));
        return potion;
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