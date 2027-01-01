package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Observer output for modules that pulse after committing successful actions. */
public interface IModuleObserverActionEvents extends IModuleObserverOutput {
    /** Uses the committed-action count as this module's Observer state signature.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine that owns the module
     * @param slotIndex installed module slot
     * @param moduleStack installed module stack whose action count is observed
     * @return the number of successfully committed module actions recorded on the stack
     */
    @Override
    default long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                           int slotIndex, ItemStack moduleStack) {
        return ModuleObserverEvents.getCount(moduleStack);
    }
}