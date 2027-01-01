package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Optional machine-level redstone integration for modules that provide circuit behavior. */
public interface IModuleMachineRedstone {
    /** Called after module processing so circuit providers can settle as a machine-wide network.
     *
     * @param level world containing the machine
     * @param machinePos machine block position
     * @param machine machine whose module grid is being processed
     * @param moduleSlot grid slot occupied by this module
     * @param moduleStack installed module stack
     */
    default void tickMachineRedstone(Level level, BlockPos machinePos,
                                     MachineFrameworkBlockEntity machine, int moduleSlot, ItemStack moduleStack) {
    }

    /** Called when the machine receives a neighboring block update.
     *
     * @param level world containing the machine
     * @param machinePos machine block position
     * @param machine machine whose redstone inputs may have changed
     * @param moduleSlot grid slot occupied by this module
     * @param moduleStack installed module stack
     */
    default void onMachineRedstoneNeighborChanged(Level level, BlockPos machinePos,
                                                  MachineFrameworkBlockEntity machine,
                                                  int moduleSlot, ItemStack moduleStack) {
    }

    /** Called from the machine's scheduled block tick for timed circuit transitions.
     *
     * @param level server world containing the machine
     * @param machinePos machine block position
     * @param machine machine whose scheduled redstone state is being updated
     * @param moduleSlot grid slot occupied by this module
     * @param moduleStack installed module stack
     */
    default void onMachineRedstoneScheduledTick(ServerLevel level, BlockPos machinePos,
                                                MachineFrameworkBlockEntity machine,
                                                int moduleSlot, ItemStack moduleStack) {
    }
}