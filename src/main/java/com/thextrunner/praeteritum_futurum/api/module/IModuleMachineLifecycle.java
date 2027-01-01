package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Optional callbacks for module behavior tied to machine-level server lifecycle phases. */
public interface IModuleMachineLifecycle {
    /** Runs once for this installed module on each server tick, independent of its redstone gate.
     *
     * @param level server level containing the machine
     * @param machinePos machine block position
     * @param machine machine block entity
     * @param moduleSlot module-grid slot containing the module
     * @param moduleStack installed module stack
     */
    default void onMachineServerTick(ServerLevel level, BlockPos machinePos,
                                     MachineFrameworkBlockEntity machine, int moduleSlot, ItemStack moduleStack) {
    }

    /** Runs before an un-stored machine is removed and its module and inventory contents are dropped.
     *
     * @param level server level containing the machine
     * @param machinePos machine block position
     * @param machine machine block entity being removed
     * @param moduleSlot module-grid slot containing the module
     * @param moduleStack installed module stack
     */
    default void onBeforeMachineRemoval(ServerLevel level, BlockPos machinePos,
                                        MachineFrameworkBlockEntity machine, int moduleSlot, ItemStack moduleStack) {
    }

    /**
     * Migrates module-owned data from the old machine-level save tag after module stacks have loaded.
     * Implementations may remove only the legacy keys they own from {@code legacyMachineData}.
     *
     * @param legacyMachineData old machine-level save data being migrated
     * @param moduleStack loaded module stack that receives the migrated data
     */
    default void migrateLegacyMachineData(CompoundTag legacyMachineData, ItemStack moduleStack) {
    }
}