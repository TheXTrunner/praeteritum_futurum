package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Shared helpers for resolving configured Inventory Modules around a machine-grid slot. */
public final class ModuleInventoryLinks {
    /** Prevents construction of this static inventory-link helper. */
    private ModuleInventoryLinks() {}

    /**
     * Inventory Module slots configured with the generic input and output roles.
     *
     * @param inputs module-grid indices configured as input
     * @param outputs module-grid indices configured as output
     */
    public record ResolvedIoSlots(List<Integer> inputs, List<Integer> outputs) {}

    /**
     * Resolves neighboring Inventory Modules whose configured modes have generic input or output roles.
     * Modes with {@link ProcessingMode.Role#OTHER} and non-inventory neighbors are ignored. Results
     * follow machine-grid reading order: ascending slot index, top-to-bottom and left-to-right.
     * The caller decides whether an operation uses one or multiple linked inventories.
     *
     * @param blockEntity machine containing the module grid
     * @param slotIndex module-grid slot containing the module
     * @param modes mode configured for each neighboring direction
     * @return input and output module-grid indices in machine-grid reading order
     */
    public static ResolvedIoSlots resolveAdjacentIoSlots(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                         Map<GridDirection, ? extends ProcessingMode> modes) {
        List<Integer> inputs = new ArrayList<>();
        List<Integer> outputs = new ArrayList<>();

        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;

            ItemStack adjacentModule = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (!adjacentModule.is(ModItems.INVENTORY_MODULE.get())) continue;

            ProcessingMode mode = modes.get(direction);
            if (mode == null) continue;
            if (mode.getRole() == ProcessingMode.Role.INPUT) {
                inputs.add(adjacentSlot);
            } else if (mode.getRole() == ProcessingMode.Role.OUTPUT) {
                outputs.add(adjacentSlot);
            }
        }

        return new ResolvedIoSlots(List.copyOf(inputs), List.copyOf(outputs));
    }
}