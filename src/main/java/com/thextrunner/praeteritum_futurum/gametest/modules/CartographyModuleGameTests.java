package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.CartographyModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for Cartography output blocking and successful Observer notifications. */
@PrefixGameTestTemplate(false)
public class CartographyModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the Cartography Module GameTest suite. */
    public CartographyModuleGameTests() {
    }

    /** Checks blocked map operations preserve inputs without allocating orphan map data or emitting events.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void blockedCartographyOutputDoesNotAllocateMapData(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int moduleSlot = 13;
        CartographyModuleItem cartography = ModItems.CARTOGRAPHY_MODULE.get();
        ItemStack moduleStack = new ItemStack(cartography);
        int mapInputSlot = GridDirection.UP.getAdjacentSlotIndex(moduleSlot);
        int secondaryInputSlot = GridDirection.LEFT.getAdjacentSlotIndex(moduleSlot);
        int outputSlot = GridDirection.DOWN.getAdjacentSlotIndex(moduleSlot);
        for (GridDirection direction : new GridDirection[]{GridDirection.UP, GridDirection.LEFT}) {
            int adjacentSlot = direction.getAdjacentSlotIndex(moduleSlot);
            machine.getModuleHandler().setStackInSlot(adjacentSlot,
                    new ItemStack(ModItems.INVENTORY_MODULE.get()));
            ProcessingModuleItem.setSlotMode(moduleStack, direction, CartographyModuleItem.SlotMode.INPUT,
                    cartography.getModuleConfigKey());
        }
        machine.getModuleHandler().setStackInSlot(outputSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.DOWN, CartographyModuleItem.SlotMode.OUTPUT,
                cartography.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(moduleSlot, moduleStack);

        MapId sourceMapId = helper.getLevel().getFreeMapId();
        MapItemSavedData sourceMapData = MapItemSavedData.createFresh(
                0.0D, 0.0D, (byte) 0, true, true, helper.getLevel().dimension());
        helper.getLevel().setMapData(sourceMapId, sourceMapData);
        ItemStack sourceMap = new ItemStack(Items.FILLED_MAP);
        sourceMap.set(DataComponents.MAP_ID, sourceMapId);
        machine.getInventoryHandler().setStackInSlot(mapInputSlot, sourceMap);

        ItemStack blockedOutput = new ItemStack(Items.COBBLESTONE, 64);
        machine.getInventoryHandler().setStackInSlot(outputSlot, blockedOutput.copy());
        MapId nextMapId = helper.getLevel().getFreeMapId();

        Item[] secondaryInputs = {Items.PAPER, Items.MAP, Items.GLASS_PANE};
        for (ItemStack secondaryInput : new ItemStack[]{
                new ItemStack(secondaryInputs[0]),
                new ItemStack(secondaryInputs[1]),
                new ItemStack(secondaryInputs[2])
        }) {
            machine.getInventoryHandler().setStackInSlot(secondaryInputSlot, secondaryInput);
            cartography.tickModule(helper.getLevel(), machinePos, machine, moduleSlot,
                    machine.getModuleHandler().getStackInSlot(moduleSlot));
        }

        MapId afterBlockedAttempts = helper.getLevel().getFreeMapId();
        if (afterBlockedAttempts.id() != nextMapId.id() + 1
                || !machine.getInventoryHandler().getStackInSlot(mapInputSlot).is(Items.FILLED_MAP)
                || machine.getInventoryHandler().getStackInSlot(secondaryInputSlot).isEmpty()
                || !ItemStack.matches(machine.getInventoryHandler().getStackInSlot(outputSlot), blockedOutput)
                || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(moduleSlot)) != 0L) {
            helper.fail("Blocked zoom, clone, or lock operations must preserve inputs and output without allocating orphan map data");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(outputSlot, ItemStack.EMPTY);
        machine.getInventoryHandler().setStackInSlot(secondaryInputSlot, new ItemStack(Items.MAP));
        cartography.tickModule(helper.getLevel(), machinePos, machine, moduleSlot,
                machine.getModuleHandler().getStackInSlot(moduleSlot));
        if (!machine.getInventoryHandler().getStackInSlot(secondaryInputSlot).isEmpty()
                || !machine.getInventoryHandler().getStackInSlot(outputSlot).is(Items.FILLED_MAP)
                || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(moduleSlot)) != 1L) {
            helper.fail("A committed map clone should emit one Observer action event");
            return;
        }

        helper.succeed();
    }
}