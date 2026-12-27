package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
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
public class InventoryModuleItem extends BaseModuleItem implements IModuleAnalogOutput {
    @Override
    public ModuleFamily getModuleFamily() {
        return ModuleFamily.LOGISTICS;
    }

    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return List.of();
    }

    @Override
    public boolean shouldShowMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return false;
    }

    public InventoryModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getInventoryHandler().getSlots()) {
            return 0;
        }
        return IModuleAnalogOutput.getItemStackSignal(blockEntity.getInventoryHandler().getStackInSlot(slotIndex));
    }
}