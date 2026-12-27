package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Optional client-side callback for module ambient sounds. The machine calls this once per client
 * tick for each installed module that implements the interface. Implementations should check
 * client-visible module state and play sounds only while the module is active.
 */
public interface IModuleAmbientSound {
    /**
     * Called on the logical client while this module is installed in a ticking machine.
     * Use {@link ModuleSoundHelper#playRandomly(Level, BlockPos, net.minecraft.sounds.SoundEvent, int)}
     * or {@link Level#playLocalSound(double, double, double, net.minecraft.sounds.SoundEvent,
     * net.minecraft.sounds.SoundSource, float, float, boolean)} to play local ambient sounds.
     *
     * @param level client level containing the machine
     * @param pos machine world position
     * @param blockEntity machine state synchronized to this client
     * @param slotIndex module grid slot
     * @param stack currently installed module stack
     */
    default void tickAmbientSound(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {
    }
}