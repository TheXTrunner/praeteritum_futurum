package com.thextrunner.praeteritum_futurum.fluid;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Combines module fluid handlers while enforcing the machine face's fill/drain permissions. */
public final class MachineFluidHandler implements IFluidHandler {
    private final List<IFluidHandler> handlers;
    private final BooleanSupplier isValid;
    private final BooleanSupplier allowFill;
    private final BooleanSupplier allowDrain;

    /** Combines handlers with fixed fill and drain permissions.
     *
     * @param handlers fluid handlers exposed by the machine face
     * @param allowFill whether external automation may fill the aggregate
     * @param allowDrain whether external automation may drain the aggregate
     */
    public MachineFluidHandler(List<IFluidHandler> handlers, boolean allowFill, boolean allowDrain) {
        this(handlers, () -> true, () -> allowFill, () -> allowDrain);
    }

    /** Combines handlers with live validity and fill/drain permission checks.
     *
     * @param handlers fluid handlers exposed by the machine face
     * @param isValid supplies whether the exposed handler view is still valid
     * @param allowFill supplies whether external automation may currently fill the aggregate
     * @param allowDrain supplies whether external automation may currently drain the aggregate
     */
    public MachineFluidHandler(List<IFluidHandler> handlers, BooleanSupplier isValid,
                               BooleanSupplier allowFill, BooleanSupplier allowDrain) {
        this.handlers = List.copyOf(handlers);
        this.isValid = isValid;
        this.allowFill = allowFill;
        this.allowDrain = allowDrain;
    }

    /** Returns the combined tank count while this aggregate view remains valid.
     *
     * @return total exposed tanks, or zero when the view is invalid
     */
    @Override
    public int getTanks() {
        if (!isValid.getAsBoolean()) return 0;
        return handlers.stream().mapToInt(IFluidHandler::getTanks).sum();
    }

    /** Reads fluid from the combined tank index.
     *
     * @param tank aggregate tank index
     * @return fluid in that tank, or empty for an invalid view or index
     */
    @Override
    public FluidStack getFluidInTank(int tank) {
        IFluidHandler handler = getHandler(tank);
        return handler == null ? FluidStack.EMPTY : handler.getFluidInTank(getLocalTankIndex(tank));
    }

    /** Returns the capacity of a tank addressed through the combined index.
     *
     * @param tank aggregate tank index
     * @return tank capacity, or zero for an invalid view or index
     */
    @Override
    public int getTankCapacity(int tank) {
        IFluidHandler handler = getHandler(tank);
        return handler == null ? 0 : handler.getTankCapacity(getLocalTankIndex(tank));
    }

    /** Checks whether the addressed child tank accepts the supplied fluid.
     *
     * @param tank aggregate tank index
     * @param stack fluid to validate
     * @return whether the child tank exists and accepts the fluid through a valid view
     */
    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        if (!isValid.getAsBoolean()) return false;
        IFluidHandler handler = getHandler(tank);
        return handler != null && handler.isFluidValid(getLocalTankIndex(tank), stack);
    }

    /** Fills child handlers in order until the resource is accepted or all handlers are tried.
     *
     * @param resource fluid offered to the aggregate
     * @param action simulation or execution mode
     * @return total amount accepted, or zero when the view or face permission disallows filling
     */
    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (!isValid.getAsBoolean() || !allowFill.getAsBoolean() || resource.isEmpty()) return 0;

        int filled = 0;
        for (IFluidHandler handler : handlers) {
            if (filled >= resource.getAmount()) break;
            FluidStack remaining = resource.copyWithAmount(resource.getAmount() - filled);
            filled += handler.fill(remaining, action);
        }
        return filled;
    }

    /** Drains matching fluid across child handlers in order until the requested amount is met.
     *
     * @param resource requested fluid identity and maximum amount
     * @param action simulation or execution mode
     * @return combined drained stack, or empty when draining is disallowed or unavailable
     */
    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (!isValid.getAsBoolean() || !allowDrain.getAsBoolean() || resource.isEmpty()) return FluidStack.EMPTY;

        FluidStack drained = FluidStack.EMPTY;
        for (IFluidHandler handler : handlers) {
            if (drained.getAmount() >= resource.getAmount()) break;
            FluidStack remaining = resource.copyWithAmount(resource.getAmount() - drained.getAmount());
            FluidStack part = handler.drain(remaining, action);
            if (part.isEmpty()) continue;

            if (drained.isEmpty()) {
                drained = part.copy();
            } else {
                drained.grow(part.getAmount());
            }
        }
        return drained;
    }

    /** Drains up to the requested amount using the first non-empty child tank's fluid identity.
     *
     * @param maxDrain maximum amount to drain
     * @param action simulation or execution mode
     * @return drained fluid, or empty when draining is disallowed or no child tank contains fluid
     */
    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (!isValid.getAsBoolean() || !allowDrain.getAsBoolean() || maxDrain <= 0) return FluidStack.EMPTY;

        for (IFluidHandler handler : handlers) {
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                FluidStack current = handler.getFluidInTank(tank);
                if (!current.isEmpty()) {
                    return drain(current.copyWithAmount(maxDrain), action);
                }
            }
        }
        return FluidStack.EMPTY;
    }

    /** Resolves a combined tank index to the child handler that owns it.
     *
     * @param tank aggregate tank index
     * @return owning handler, or {@code null} for an invalid view or index
     */
    private IFluidHandler getHandler(int tank) {
        if (!isValid.getAsBoolean() || tank < 0) return null;
        int remaining = tank;
        for (IFluidHandler handler : handlers) {
            if (remaining < handler.getTanks()) return handler;
            remaining -= handler.getTanks();
        }
        return null;
    }

    /** Converts a combined tank index to its index within the owning child handler.
     *
     * @param tank aggregate tank index
     * @return child-local index, or {@code -1} when the index is outside all handlers
     */
    private int getLocalTankIndex(int tank) {
        int remaining = tank;
        for (IFluidHandler handler : handlers) {
            if (remaining < handler.getTanks()) return remaining;
            remaining -= handler.getTanks();
        }
        return -1;
    }
}