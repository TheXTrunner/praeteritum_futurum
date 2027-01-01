package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.screen.CrafterModulePanel;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTests for Crafter ingredient handling, recipe completion, and panel integration. */
@PrefixGameTestTemplate(false)
public class CrafterModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int CRAFTER_SLOT = 13;

    /** Creates the Crafter Module GameTest suite. */
    public CrafterModuleGameTests() {
    }

    /** Checks repeated ingredients are distributed across matching cells and crafted.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterHandlesRepeatedIngredientsAndCrafts(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafterWithIo(machine, crafter,
                new GridDirection[]{GridDirection.UP}, new GridDirection[]{GridDirection.RIGHT});
        setFilters(moduleStack, helper, new int[]{0, 1, 3, 4}, Items.OAK_PLANKS);
        machine.getInventoryHandler().setStackInSlot(GridDirection.UP.getAdjacentSlotIndex(CRAFTER_SLOT),
                new ItemStack(Items.OAK_PLANKS, 16));

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));

        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CRAFTER_SLOT);
        ItemStack result = machine.getInventoryHandler().getStackInSlot(outputSlot);
        ItemStackHandler crafterInventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        if (!result.is(Items.CRAFTING_TABLE) || result.getCount() != 1) {
            helper.fail("A 2×2 repeated-plank recipe should produce a crafting table");
            return;
        }
        for (int cell : new int[]{0, 1, 3, 4}) {
            if (crafterInventory.getStackInSlot(cell).getCount() != 3) {
                helper.fail("Matching input items should be distributed across repeated recipe cells before crafting");
                return;
            }
        }
        helper.succeed();
    }

    /** Checks items that match no configured cell remain in their source inventory.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterLeavesNonMatchingInputsInSourceInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafter(machine, crafter, GridDirection.UP);
        setFilters(moduleStack, helper, new int[]{0, 1, 3, 4}, Items.OAK_PLANKS);
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(CRAFTER_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.STONE, 7));

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);

        ItemStackHandler crafterInventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        if (machine.getInventoryHandler().getStackInSlot(inputSlot).getCount() != 7
                || !crafterInventory.getStackInSlot(0).isEmpty()) {
            helper.fail("Inputs that do not match any configured recipe cell must stay in their source inventory");
            return;
        }
        helper.succeed();
    }

    /** Checks blocked result storage prevents ingredient consumption.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterDoesNotConsumeWhenResultBufferIsBlocked(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafter(machine, crafter, GridDirection.UP);
        setFilters(moduleStack, helper, new int[]{0, 3}, Items.OAK_PLANKS);
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(CRAFTER_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.OAK_PLANKS, 2));
        crafter.getOrCreateInventoryHandler(machine, CRAFTER_SLOT, moduleStack, helper.getLevel().registryAccess())
                .setStackInSlot(CrafterModuleItem.RESULT_SLOT, new ItemStack(Items.DIAMOND));

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));

        ItemStackHandler inventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        if (inventory.getStackInSlot(CrafterModuleItem.RESULT_SLOT).getItem() != Items.DIAMOND
                || inventory.getStackInSlot(0).getCount() != 1
                || inventory.getStackInSlot(3).getCount() != 1) {
            helper.fail("A blocked result slot must leave all recipe ingredients unconsumed");
            return;
        }
        helper.succeed();
    }

    /** Checks cake recipe buckets are returned to their original ingredient cells.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterReturnsCakeRecipeRemaindersToGrid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafter(machine, crafter,
                GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT, GridDirection.RIGHT);
        setFilter(moduleStack, helper, 0, Items.MILK_BUCKET);
        setFilter(moduleStack, helper, 1, Items.MILK_BUCKET);
        setFilter(moduleStack, helper, 2, Items.MILK_BUCKET);
        setFilter(moduleStack, helper, 3, Items.SUGAR);
        setFilter(moduleStack, helper, 4, Items.EGG);
        setFilter(moduleStack, helper, 5, Items.SUGAR);
        setFilter(moduleStack, helper, 6, Items.WHEAT);
        setFilter(moduleStack, helper, 7, Items.WHEAT);
        setFilter(moduleStack, helper, 8, Items.WHEAT);

        machine.getInventoryHandler().setStackInSlot(GridDirection.UP.getAdjacentSlotIndex(CRAFTER_SLOT),
                new ItemStack(Items.MILK_BUCKET, 3));
        machine.getInventoryHandler().setStackInSlot(GridDirection.DOWN.getAdjacentSlotIndex(CRAFTER_SLOT),
                new ItemStack(Items.WHEAT, 3));
        machine.getInventoryHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(CRAFTER_SLOT),
                new ItemStack(Items.SUGAR, 2));
        machine.getInventoryHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(CRAFTER_SLOT),
                new ItemStack(Items.EGG));

        ItemStack preview = CrafterModuleItem.getRecipePreview(moduleStack, helper.getLevel());
        if (!preview.is(Items.CAKE)) {
            helper.fail("The configured vanilla 3×3 recipe should preview a cake before crafting");
            return;
        }

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));

        ItemStackHandler inventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        if (!inventory.getStackInSlot(CrafterModuleItem.RESULT_SLOT).is(Items.CAKE)) {
            helper.fail("A successful cake craft should retain its result in the module result buffer");
            return;
        }
        for (int cell = 0; cell < 3; cell++) {
            if (!inventory.getStackInSlot(cell).is(Items.BUCKET)) {
                helper.fail("Milk bucket remainders should be returned safely to their original grid cells");
                return;
            }
        }
        helper.succeed();
    }

    /** Checks a honey bottle recipe returns its glass bottle remainder to the grid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterReturnsHoneyBottleRemainderToGrid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafter(machine, crafter);
        setFilter(moduleStack, helper, 0, Items.HONEY_BOTTLE);
        crafter.getOrCreateInventoryHandler(machine, CRAFTER_SLOT, moduleStack, helper.getLevel().registryAccess())
                .setStackInSlot(0, new ItemStack(Items.HONEY_BOTTLE));

        ItemStack preview = CrafterModuleItem.getRecipePreview(moduleStack, helper.getLevel());
        if (!preview.is(Items.SUGAR) || preview.getCount() != 3) {
            helper.fail("The vanilla honey-bottle recipe should preview three sugar");
            return;
        }

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));

        ItemStackHandler inventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        ItemStack result = inventory.getStackInSlot(CrafterModuleItem.RESULT_SLOT);
        ItemStack bottle = inventory.getStackInSlot(0);
        if (!result.is(Items.SUGAR) || result.getCount() != 3
                || !bottle.is(Items.GLASS_BOTTLE) || bottle.getCount() != 1) {
            helper.fail("Crafting honey bottles should retain three sugar and return the glass bottle to its grid cell; result="
                    + result + ", remainder=" + bottle);
            return;
        }
        helper.succeed();
    }

    /** Checks a blocked glass-bottle remainder leaves the recipe ingredients untouched.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterDoesNotConsumeHoneyBottlesWhenRemainderCannotBeStored(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafter(machine, crafter);
        setFilter(moduleStack, helper, 0, Items.HONEY_BOTTLE);
        crafter.getOrCreateInventoryHandler(machine, CRAFTER_SLOT, moduleStack, helper.getLevel().registryAccess())
                .setStackInSlot(0, new ItemStack(Items.HONEY_BOTTLE, 2));

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));

        ItemStackHandler inventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        ItemStack ingredient = inventory.getStackInSlot(0);
        if (!ingredient.is(Items.HONEY_BOTTLE) || ingredient.getCount() != 2
                || !inventory.getStackInSlot(CrafterModuleItem.RESULT_SLOT).isEmpty()) {
            helper.fail("A glass-bottle remainder blocked by the remaining honey bottle must leave ingredients and result unchanged");
            return;
        }
        helper.succeed();
    }

    /** Checks pulse control crafts on rising edges only and respects ignored redstone sources.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterPulseModeCraftsOnlyOnRisingEdges(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafterWithIo(machine, crafter,
                new GridDirection[]{GridDirection.UP}, new GridDirection[]{GridDirection.LEFT});
        int redstoneSlot = GridDirection.RIGHT.getAdjacentSlotIndex(CRAFTER_SLOT);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));
        crafter.setRedstoneControlMode(moduleStack, RedstoneControlMode.PULSE);
        setFilters(moduleStack, helper, new int[]{0, 3}, Items.OAK_PLANKS);
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(CRAFTER_SLOT);
        int outputSlot = GridDirection.LEFT.getAdjacentSlotIndex(CRAFTER_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.OAK_PLANKS, 4));

        crafter.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT, moduleStack);
        machine.setModuleData(redstoneSlot, 2, 15);
        if (!crafter.isRedstoneControlSatisfied(moduleStack, machine, CRAFTER_SLOT)) {
            helper.fail("A low-to-high redstone transition should permit one Crafter operation");
            return;
        }
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));

        if (crafter.isRedstoneControlSatisfied(moduleStack, machine, CRAFTER_SLOT)) {
            helper.fail("A held-high signal must not trigger repeated Crafter operations");
            return;
        }
        if (machine.getInventoryHandler().getStackInSlot(outputSlot).getCount() != 4) {
            helper.fail("The first pulse should craft one stick recipe");
            return;
        }

        machine.setModuleData(redstoneSlot, 2, 0);
        if (crafter.isRedstoneControlSatisfied(moduleStack, machine, CRAFTER_SLOT)) {
            helper.fail("A falling edge should reset pulse tracking without crafting");
            return;
        }
        machine.setModuleData(redstoneSlot, 2, 15);
        if (!crafter.isRedstoneControlSatisfied(moduleStack, machine, CRAFTER_SLOT)) {
            helper.fail("A second low-to-high transition should permit another operation");
            return;
        }
        crafter.tickModule(helper.getLevel(), machine.getBlockPos(), machine, CRAFTER_SLOT,
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT));
        if (machine.getInventoryHandler().getStackInSlot(outputSlot).getCount() != 8) {
            helper.fail("Each distinct pulse should craft once, while a held signal crafts only once");
            return;
        }

        machine.setModuleData(redstoneSlot, 2, 0);
        if (crafter.isRedstoneControlSatisfied(moduleStack, machine, CRAFTER_SLOT)) {
            helper.fail("A falling edge should clear the Crafter's pulse state before source filtering");
            return;
        }
        crafter.toggleRedstoneControlSource(moduleStack, machine, CRAFTER_SLOT, GridDirection.RIGHT);
        machine.setModuleData(redstoneSlot, 2, 15);
        if (crafter.isRedstoneControlSatisfied(moduleStack, machine, CRAFTER_SLOT)) {
            helper.fail("An ignored adjacent Redstone Module must not trigger a Crafter pulse");
            return;
        }
        helper.succeed();
    }

    /** Checks input collection continues while redstone pauses crafting.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterCollectsIngredientsWhileRedstonePaused(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        CrafterModuleItem crafter = ModItems.CRAFTER_MODULE.get();
        ItemStack moduleStack = createCrafterWithIo(machine, crafter,
                new GridDirection[]{GridDirection.UP}, new GridDirection[]{GridDirection.RIGHT});
        crafter.setRedstoneControlMode(moduleStack, RedstoneControlMode.HIGH);
        setFilters(moduleStack, helper, new int[]{0, 3}, Items.OAK_PLANKS);
        int inputSlot = GridDirection.UP.getAdjacentSlotIndex(CRAFTER_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.OAK_PLANKS, 2));

        MachineFrameworkBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(),
                helper.getLevel().getBlockState(machine.getBlockPos()), machine);

        ItemStackHandler inventory = crafter.getOrCreateInventoryHandler(
                machine, CRAFTER_SLOT, moduleStack, helper.getLevel().registryAccess());
        if (!machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                || inventory.getStackInSlot(0).getCount() != 1
                || inventory.getStackInSlot(3).getCount() != 1
                || !inventory.getStackInSlot(CrafterModuleItem.RESULT_SLOT).isEmpty()) {
            helper.fail("The Crafter should collect matching inputs while redstone pauses crafting");
            return;
        }
        helper.succeed();
    }

    /** Checks recipe filters, grid contents, and result buffer persist on the module stack.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void crafterRecipeAndContentsPersistOnModuleStack(GameTestHelper helper) {
        ItemStack moduleStack = new ItemStack(ModItems.CRAFTER_MODULE.get());
        CrafterModuleItem.setRecipeFilter(moduleStack, 4, new ItemStack(Items.OAK_PLANKS),
                helper.getLevel().registryAccess());
        ItemStackHandler inventory = new ItemStackHandler(CrafterModuleItem.INVENTORY_SIZE);
        inventory.setStackInSlot(4, new ItemStack(Items.OAK_PLANKS, 12));
        inventory.setStackInSlot(CrafterModuleItem.RESULT_SLOT, new ItemStack(Items.CRAFTING_TABLE));
        CrafterModuleItem.saveInventory(moduleStack, inventory, helper.getLevel().registryAccess());

        ItemStackHandler restoredFilters = CrafterModuleItem.getRecipeFilters(moduleStack,
                helper.getLevel().registryAccess());
        ItemStackHandler restoredInventory = CrafterModuleItem.loadInventory(moduleStack,
                helper.getLevel().registryAccess());
        if (!restoredFilters.getStackInSlot(4).is(Items.OAK_PLANKS)
                || restoredInventory.getStackInSlot(4).getCount() != 12
                || !restoredInventory.getStackInSlot(CrafterModuleItem.RESULT_SLOT).is(Items.CRAFTING_TABLE)) {
            helper.fail("Recipe filters, grid contents, and result buffer should persist with the module item");
            return;
        }
        helper.succeed();
    }

    /** Checks the Crafter panel registers slots, validates states, and protects access.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void modulePanelProviderRegistersSlotsAndValidatesState(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.setOwnerUUID(player.getUUID().toString());

        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine);
        int menuSlot = menu.getModulePanelMenuSlot(CrafterModulePanel.INSTANCE.getId(), 0);
        if (menuSlot < 0) {
            helper.fail("Machine menu should reserve registered panel slots before a module is installed");
            return;
        }
        ItemStack crafterStack = new ItemStack(ModItems.CRAFTER_MODULE.get());
        CrafterModuleItem.setRecipeFilter(crafterStack, 0, new ItemStack(Items.OAK_PLANKS),
                helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(CRAFTER_SLOT, crafterStack);
        if (menu.getModulePanel(CRAFTER_SLOT) != CrafterModulePanel.INSTANCE) {
            helper.fail("Machine menu should resolve the selected module's panel provider");
            return;
        }
        menu.setModulePanelState(CRAFTER_SLOT, true, 99);
        if (menu.isModulePanelOpen()) {
            helper.fail("Machine menu should reject state values not declared by the module panel");
            return;
        }
        menu.setModulePanelState(CRAFTER_SLOT, true, CrafterModulePanel.RECIPE_STATE);
        if (!menu.isModulePanelOpen()
                || menu.getActiveModulePanelState() != CrafterModulePanel.RECIPE_STATE) {
            helper.fail("Machine menu should activate a provider panel in its valid initial state");
            return;
        }
        if (menuSlot < 0 || menu.slots.get(menuSlot).isActive()) {
            helper.fail("Recipe mode should keep the real Crafter inventory slots inactive");
            return;
        }
        menu.setModulePanelState(CRAFTER_SLOT, true, CrafterModulePanel.CONTENTS_STATE);
        if (!menu.slots.get(menuSlot).isActive()) {
            helper.fail("Contents mode should activate the module-provided Crafter inventory slot");
            return;
        }
        if (!menu.slots.get(menuSlot).mayPlace(new ItemStack(Items.OAK_PLANKS))) {
            helper.fail("The active panel context should permit its owner to insert a matching ingredient");
            return;
        }
        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        if (menu.slots.get(menuSlot).mayPickup(visitor)) {
            helper.fail("The framework should keep panel slots protected from unauthorized visitors");
            return;
        }
        menu.slots.get(menuSlot).set(new ItemStack(Items.OAK_PLANKS));

        ItemStackHandler inventory = CrafterModuleItem.loadInventory(
                machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT), helper.getLevel().registryAccess());
        if (!inventory.getStackInSlot(0).is(Items.OAK_PLANKS)) {
            helper.fail("Synchronized inline Crafter slots should write their content to the module inventory");
            return;
        }
        helper.succeed();
    }

    /** Places the machine fixture and reports failure if its block entity cannot be obtained.
     *
     * @param helper GameTest fixture and assertion context
     * @return created machine, or {@code null} after recording a failure
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(pos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (helper.getLevel().getBlockEntity(pos) instanceof MachineFrameworkBlockEntity machine) return machine;
        helper.fail("Machine Framework block should create its block entity");
        return null;
    }

    /** Installs a Crafter with only the requested ingredient-source Inventory Modules.
     *
     * @param machine machine receiving the Crafter and linked inventories
     * @param crafter Crafter implementation to install
     * @param inputDirections adjacent directions configured as ingredient inputs
     * @return installed Crafter stack
     */
    private static ItemStack createCrafter(MachineFrameworkBlockEntity machine, CrafterModuleItem crafter,
                                           GridDirection... inputDirections) {
        return createCrafterWithIo(machine, crafter, inputDirections, new GridDirection[0]);
    }

    /** Installs a Crafter and configures adjacent linked inventories as input or output routes.
     *
     * @param machine machine receiving the Crafter and linked inventories
     * @param crafter Crafter implementation to install
     * @param inputDirections adjacent directions configured as ingredient inputs
     * @param outputDirections adjacent directions configured as crafted-item outputs
     * @return installed Crafter stack
     */
    private static ItemStack createCrafterWithIo(MachineFrameworkBlockEntity machine, CrafterModuleItem crafter,
                                                 GridDirection[] inputDirections, GridDirection[] outputDirections) {
        ItemStack moduleStack = new ItemStack(crafter);
        for (GridDirection direction : inputDirections) {
            int adjacentSlot = direction.getAdjacentSlotIndex(CRAFTER_SLOT);
            machine.getModuleHandler().setStackInSlot(adjacentSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(moduleStack, direction, CrafterModuleItem.SlotMode.INPUT,
                    crafter.getModuleConfigKey());
        }
        for (GridDirection direction : outputDirections) {
            int adjacentSlot = direction.getAdjacentSlotIndex(CRAFTER_SLOT);
            machine.getModuleHandler().setStackInSlot(adjacentSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(moduleStack, direction, CrafterModuleItem.SlotMode.OUTPUT,
                    crafter.getModuleConfigKey());
        }
        machine.getModuleHandler().setStackInSlot(CRAFTER_SLOT, moduleStack);
        return machine.getModuleHandler().getStackInSlot(CRAFTER_SLOT);
    }

    /** Applies the same item filter to each requested recipe-grid cell.
     *
     * @param moduleStack Crafter stack whose recipe filters are changed
     * @param helper GameTest registry access for filter serialization
     * @param cells recipe-grid indices to configure
     * @param item item accepted by each selected cell
     */
    private static void setFilters(ItemStack moduleStack, GameTestHelper helper, int[] cells,
                                   net.minecraft.world.item.Item item) {
        for (int cell : cells) setFilter(moduleStack, helper, cell, item);
    }

    /** Sets one recipe-grid cell's item filter.
     *
     * @param moduleStack Crafter stack whose recipe filter is changed
     * @param helper GameTest registry access for filter serialization
     * @param cell recipe-grid index to configure
     * @param item item accepted by the selected cell
     */
    private static void setFilter(ItemStack moduleStack, GameTestHelper helper, int cell,
                                  net.minecraft.world.item.Item item) {
        CrafterModuleItem.setRecipeFilter(moduleStack, cell, new ItemStack(item),
                helper.getLevel().registryAccess());
    }
}