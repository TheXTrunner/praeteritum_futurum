package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Inventory Module — provides storage slots inside the Machine Framework.
 * <p>
 * This is the foundational module: without it, a machine has no internal storage.
 * Each Inventory module makes its corresponding grid position's inventory slot
 * accessible for item storage and IO transfer.
 */
public class InventoryModuleItem extends BaseModuleItem implements IModuleAnalogOutput, IModuleObserverOutput {
    /** Classifies the Inventory Module as logistics functionality in the module overview. */
    @Override
    public ModuleFamily getModuleFamily() {
        return ModuleFamily.LOGISTICS;
    }

    /** Provides no additional configuration tooltip for this storage module. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return List.of();
    }

    /** Suppresses the overview tooltip because the Inventory Module has no configurable state. */
    @Override
    public boolean shouldShowMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return false;
    }

    /** Creates an Inventory Module with the supplied item properties.
     *
     * @param properties item registration properties
     */
    public InventoryModuleItem(Properties properties) {
        super(properties);
    }

    /** Reports fullness of the inventory slot associated with this module.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed module stack
     * @return comparator signal from zero to fifteen, or zero for an invalid context
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getInventoryHandler().getSlots()) {
            return 0;
        }
        return IModuleAnalogOutput.getItemStackSignal(blockEntity.getInventoryHandler().getStackInSlot(slotIndex));
    }

    /** Reports whether the associated inventory slot is empty for Observer transition detection.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed module stack
     * @return zero for an empty or invalid slot, otherwise one
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getInventoryHandler().getSlots()) {
            return 0L;
        }
        return blockEntity.getInventoryHandler().getStackInSlot(slotIndex).isEmpty() ? 0L : 1L;
    }
}