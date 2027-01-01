package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.api.fluid.IFluidTransferRecovery;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Interface for modules that own fluid storage on a Machine Framework.
 * <p>
 * The machine uses the module handler for configured module-to-module transfers and
 * exposes side-filtered handlers through its standard block fluid capability.
 */
public interface IFluidHandlerModule {
    /** Returns the module's live handler for internal machine transfers.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine that owns the installed module
     * @param slotIndex module grid slot
     * @param stack installed module stack
     * @return live fluid handler, or {@code null} when the module has no fluid storage
     */
    @Nullable
    IFluidHandler getFluidHandlerForModule(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack
    );

    /**
     * Returns the handler exposed to external automation from the specified world side.
     * The machine applies its configured I/O face permissions before calling this method.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine that owns the installed module
     * @param slotIndex module grid slot
     * @param stack installed module stack
     * @param side world side through which automation accesses the machine
     * @return side-specific handler, or {@code null} when the module exposes none
     */
    default @Nullable IFluidHandler getFluidHandlerForSide(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side
    ) {
        return getFluidHandlerForModule(level, pos, blockEntity, slotIndex, stack);
    }

    /**
     * Returns an identity shared by side handlers that expose the same underlying fluid storage.
     * Returning {@code null} keeps each module slot as a separate external handler.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine that owns the installed module
     * @param slotIndex module grid slot
     * @param stack installed module stack
     * @param side world side through which automation accesses the machine
     * @return shared storage identity, or {@code null} to keep this slot independent
     */
    default @Nullable Object getFluidHandlerExposureIdentity(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side
    ) {
        return null;
    }

    /** Checks whether a previously exposed view still points at this installed module's storage.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine that owns the installed module
     * @param slotIndex module grid slot
     * @param stack installed module stack
     * @param side world side through which the handler was exposed
     * @param exposureIdentity identity returned when the view was created, if any
     * @return whether the previously exposed handler remains valid
     */
    default boolean isFluidHandlerExposureValid(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side,
            @Nullable Object exposureIdentity
    ) {
        return slotIndex >= 0 && slotIndex < blockEntity.getModuleHandler().getSlots()
                && blockEntity.getModuleHandler().getStackInSlot(slotIndex) == stack;
    }

    /**
     * Returns durable storage for unexpected fluid left over by an external transfer.
     * Modules without such storage return {@code null}; machine-side I/O will not transfer through them.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine that owns the installed module
     * @param slotIndex module grid slot
     * @param stack installed module stack
     * @return recovery store, or {@code null} when the module cannot recover transfer leftovers
     */
    default @Nullable IFluidTransferRecovery getFluidTransferRecoveryHandler(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack
    ) {
        return null;
    }
}