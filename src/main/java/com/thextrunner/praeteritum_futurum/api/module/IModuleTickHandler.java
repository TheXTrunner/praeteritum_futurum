package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Opt-in callbacks for the Machine Framework's per-module processing phase. On the logical
 * server, the machine visits module slots in grid order after IO pulls. For each participating
 * module it calls {@link #tickModuleInput} first, checks {@link #isRedstoneControlSatisfied},
 * then calls {@link #tickModule} only when allowed. Modules own their work policy; the machine
 * owns this ordering and the shared redstone-circuit schedule. The stack argument is the installed
 * module stack and should not be retained after a callback. The machine writes it back after
 * {@code tickModule}; if an earlier callback mutates it and processing is skipped, the module must
 * persist that change itself.
 */
public interface IModuleTickHandler {
    /**
     * Return false to skip both input and processing callbacks; this should be a side-effect-free check.
     *
     * @param level server level containing the machine
     * @param pos machine world position
     * @param blockEntity machine services and module inventories
     * @param slotIndex module grid slot
     * @param stack currently installed module stack
     * @return whether the module participates in this tick phase
     */
    default boolean shouldParticipateInModuleTick(Level level, BlockPos pos,
                                                   MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex, ItemStack stack) {
        return true;
    }

    /**
     * Runs every participating module tick before redstone gating, including while work is paused.
     *
     * @param level server level containing the machine
     * @param pos machine world position
     * @param blockEntity machine services and module inventories
     * @param slotIndex module grid slot
     * @param stack currently installed module stack
     */
    default void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack stack) {
    }

    /**
     * Returns whether ordinary processing should run after the input callback.
     *
     * @param stack currently installed module stack
     * @param blockEntity machine services and module inventories
     * @param slotIndex module grid slot
     * @return whether the module's normal processing callback should run
     */
    default boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        return true;
    }

    /**
     * Runs for each installed module that participates and passes its redstone gate.
     *
     * @param level server level containing the machine
     * @param pos machine world position
     * @param blockEntity machine services and module inventories
     * @param slotIndex module grid slot
     * @param stack currently installed module stack
     */
    default void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                            int slotIndex, ItemStack stack) {
    }
}