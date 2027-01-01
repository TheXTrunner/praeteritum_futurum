package com.thextrunner.praeteritum_futurum.gametest.modules.redstone;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** GameTest for routing adjacent Inventory Module fullness into a circuit comparator. */
@PrefixGameTestTemplate(false)
public class RedstoneComparatorIntegrationGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the comparator integration GameTest suite. */
    public RedstoneComparatorIntegrationGameTests() {
    }

    /** Checks an edge comparator reads inventory fullness and clears after its source inventory becomes empty.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void boundaryComparatorReadsAndClearsInventoryFullness(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int redstoneSlot = 1;
        int comparatorSlot = slot(0, 2);
        int outputRepeaterSlot = slot(RedstoneCircuit.GRID_WIDTH - 1, 2);
        RedstoneCircuit circuit = new RedstoneCircuit();
        circuit.setComponent(comparatorSlot, RedstoneComponent.COMPARATOR);
        circuit.setRotation(comparatorSlot, 1);
        for (int x = 1; x < RedstoneCircuit.GRID_WIDTH - 1; x++) {
            circuit.setComponent(slot(x, 2), RedstoneComponent.WIRE);
        }
        circuit.setComponent(outputRepeaterSlot, RedstoneComponent.REPEATER);
        circuit.setRotation(outputRepeaterSlot, 1);
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(redstoneSlot,
                createRedstoneModule(helper.getLevel().registryAccess(), circuit));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 32));

        RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
        helper.runAfterDelay(5, () -> {
            if (!assertEdgeSignal(helper, machine, redstoneSlot, Direction.EAST, 15,
                    "A boundary comparator should route the adjacent Inventory Module signal through its circuit")) {
                return;
            }

            machine.getInventoryHandler().setStackInSlot(0, ItemStack.EMPTY);
            RedstoneModuleItem.recomputeMachineCircuits(helper.getLevel(), machinePos, machine);
            helper.runAfterDelay(5, () -> {
                if (!assertEdgeSignal(helper, machine, redstoneSlot, Direction.EAST, 0,
                        "An empty Inventory Module slot should clear the comparator circuit output")) return;
                helper.succeed();
            });
        });
    }

    /** Checks a machine's stored circuit-edge strength against the expected value.
     *
     * @param helper GameTest fixture and assertion context
     * @param machine machine containing the Redstone Module
     * @param redstoneModuleSlot Redstone Module grid slot
     * @param direction circuit boundary direction
     * @param expected expected edge signal strength
     * @param message failure message when the signal differs
     * @return whether the stored strength matches the expected value
     */
    private static boolean assertEdgeSignal(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                            int redstoneModuleSlot, Direction direction, int expected, String message) {
        int actual = machine.getModuleData(redstoneModuleSlot, RedstoneCircuit.getBoundarySideIndex(direction));
        if (actual != expected) {
            helper.fail(message + "; expected " + expected + ", got " + actual);
            return false;
        }
        return true;
    }

    /** Creates a Redstone Module stack populated from the supplied circuit design.
     *
     * @param registries registry access used to serialize component items
     * @param circuit circuit whose components are installed into the module
     * @return configured Redstone Module stack
     */
    private static ItemStack createRedstoneModule(HolderLookup.Provider registries, RedstoneCircuit circuit) {
        ItemStack moduleStack = new ItemStack(ModItems.REDSTONE_MODULE.get());
        ItemStackHandler inventory = RedstoneModuleItem.getRedstoneInventory(moduleStack, registries);
        for (int slot = 0; slot < RedstoneCircuit.GRID_SIZE; slot++) {
            RedstoneComponent component = circuit.getComponent(slot);
            if (component != null) {
                inventory.setStackInSlot(slot, new ItemStack(componentItem(component)));
            }
        }
        circuit.toStack(moduleStack);
        RedstoneModuleItem.saveRedstoneInventory(moduleStack, inventory, registries);
        return moduleStack;
    }

    /** Resolves the vanilla item representing a circuit component used by this test.
     *
     * @param component component to represent
     * @return matching vanilla component item
     * @throws IllegalArgumentException if the component has no representation in this fixture
     */
    private static Item componentItem(RedstoneComponent component) {
        return switch (component) {
            case WIRE -> Items.REDSTONE;
            case REPEATER -> Items.REPEATER;
            case COMPARATOR -> Items.COMPARATOR;
            default -> throw new IllegalArgumentException("Unexpected component for comparator integration test: " + component);
        };
    }

    /** Converts circuit grid coordinates into a row-major slot index.
     *
     * @param x zero-based circuit column
     * @param y zero-based circuit row
     * @return row-major component slot index
     */
    private static int slot(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }
}