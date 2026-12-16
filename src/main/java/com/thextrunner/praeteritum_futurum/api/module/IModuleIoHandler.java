package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Opt-in item-transfer callbacks for the Machine Framework's logical-server IO phases. When the
 * configured transfer cadence is due, the machine visits modules in grid order: all input
 * callbacks run before module input and processing callbacks, and all output callbacks run after
 * processing and redstone circuit evaluation. Implementations own transfer rules and must avoid
 * duplicating or losing items; the machine owns the phase order and cadence. The stack argument is
 * the currently installed module stack and is not automatically written back by these callbacks.
 * Do not retain it after a callback; explicitly persist mutations or use module data channels.
 */
public interface IModuleIoHandler {
    /**
     * Pulls items into this module or its connected inventories during the input phase.
     *
     * @param level server level containing the machine
     * @param pos machine world position
     * @param blockEntity machine services and inventories
     * @param slotIndex module grid slot
     * @param stack currently installed module stack
     */
    void tickInputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                    int slotIndex, ItemStack stack);

    /**
     * Pushes items out of this module or its connected inventories during the output phase.
     *
     * @param level server level containing the machine
     * @param pos machine world position
     * @param blockEntity machine services and inventories
     * @param slotIndex module grid slot
     * @param stack currently installed module stack
     */
    void tickOutputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                     int slotIndex, ItemStack stack);
}