package com.thextrunner.praeteritum_futurum.api.fluid;

import net.neoforged.neoforge.fluids.FluidStack;

/** Durable module-owned storage for fluid that an external handler cannot accept after execution. */
public interface IFluidTransferRecovery {
    /** Returns whether the complete fluid stack can be retained if a transfer needs rollback recovery.
     *
     * @param fluid complete stack that may need durable storage
     * @return whether {@link #store(FluidStack)} can retain this entire stack
     */
    boolean canStore(FluidStack fluid);

    /** Stores the complete fluid stack and returns whether it was retained.
     *
     * @param fluid complete stack that could not be delivered or restored to its source
     * @return whether the full stack was retained
     */
    boolean store(FluidStack fluid);
}