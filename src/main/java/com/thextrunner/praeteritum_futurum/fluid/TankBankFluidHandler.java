package com.thextrunner.praeteritum_futurum.fluid;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** Exposes several same-fluid storage tanks as one fluid-handler tank. */
public final class TankBankFluidHandler implements IFluidHandler {
    private final List<List<FluidTank>> horizontalRuns;
    private final List<FluidTank> tanks;
    private final Predicate<FluidStack> fillPredicate;

    /** Creates a handler whose run order controls how contents are distributed across its tanks.
     *
     * @param horizontalRuns tank runs in fill order, each ordered from left to right
     * @param fillPredicate additional condition that a fluid must satisfy before filling
     */
    public TankBankFluidHandler(List<List<FluidTank>> horizontalRuns, Predicate<FluidStack> fillPredicate) {
        this.horizontalRuns = horizontalRuns.stream().map(List::copyOf).toList();
        this.tanks = this.horizontalRuns.stream().flatMap(List::stream).toList();
        this.fillPredicate = Objects.requireNonNull(fillPredicate);
    }

    /** Returns one virtual tank when the bank contains any physical tanks. */
    @Override
    public int getTanks() {
        return tanks.isEmpty() ? 0 : 1;
    }

    /** Returns the aggregate fluid and amount, or empty for an invalid index or conflicting contents. */
    @Override
    public FluidStack getFluidInTank(int tank) {
        if (tank != 0 || tanks.isEmpty()) return FluidStack.EMPTY;

        FluidStack fluid = FluidStack.EMPTY;
        int amount = 0;
        for (FluidTank storedTank : tanks) {
            FluidStack stored = storedTank.getFluid();
            if (stored.isEmpty()) continue;
            if (!fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid, stored)) {
                return FluidStack.EMPTY;
            }
            if (fluid.isEmpty()) fluid = stored.copy();
            amount += stored.getAmount();
        }
        return fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(amount);
    }

    /** Returns the sum of member capacities for the virtual tank. */
    @Override
    public int getTankCapacity(int tank) {
        if (tank != 0) return 0;
        return tanks.stream().mapToInt(FluidTank::getCapacity).sum();
    }

    /** Checks the virtual tank index, fill predicate, existing fluid identity, and member tank validators. */
    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        if (tank != 0 || stack.isEmpty() || !fillPredicate.test(stack)) return false;
        FluidStack stored = getFluidInTank(0);
        if (!stored.isEmpty() && !FluidStack.isSameFluidSameComponents(stored, stack)) return false;
        return tanks.stream().allMatch(candidate -> candidate.isFluidValid(0, stack));
    }

    /** Fills up to the bank's remaining capacity and redistributes contents only for an executing action. */
    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !isFluidValid(0, resource)) return 0;

        FluidStack stored = getFluidInTank(0);
        int currentAmount = stored.isEmpty() ? 0 : stored.getAmount();
        int accepted = Math.min(resource.getAmount(), getTankCapacity(0) - currentAmount);
        if (accepted > 0 && action.execute()) {
            FluidStack bankFluid = stored.isEmpty() ? resource : stored;
            distribute(bankFluid, currentAmount + accepted);
        }
        return accepted;
    }

    /** Drains matching fluid up to the requested amount and redistributes contents only when executing. */
    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || tanks.isEmpty()) return FluidStack.EMPTY;
        FluidStack stored = getFluidInTank(0);
        if (stored.isEmpty() || !FluidStack.isSameFluidSameComponents(stored, resource)) return FluidStack.EMPTY;

        int drained = Math.min(resource.getAmount(), stored.getAmount());
        if (drained <= 0) return FluidStack.EMPTY;
        if (action.execute()) distribute(stored, stored.getAmount() - drained);
        return stored.copyWithAmount(drained);
    }

    /** Drains up to the requested amount of the bank's current fluid. */
    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) return FluidStack.EMPTY;
        FluidStack stored = getFluidInTank(0);
        if (stored.isEmpty()) return FluidStack.EMPTY;
        return drain(stored.copyWithAmount(maxDrain), action);
    }

    /** Rebalances existing aggregate contents using the configured run and tank order. */
    public void normalizeStorage() {
        FluidStack stored = getFluidInTank(0);
        if (!stored.isEmpty()) distribute(stored, stored.getAmount());
    }

    /** Processes runs in configured order, balancing each run and assigning remainders left to right. */
    private void distribute(FluidStack fluid, int amount) {
        int remainingAmount = amount;
        for (List<FluidTank> run : horizontalRuns) {
            if (run.isEmpty()) continue;
            int runCapacity = run.stream().mapToInt(FluidTank::getCapacity).sum();
            int amountInRun = Math.min(runCapacity, remainingAmount);
            remainingAmount -= amountInRun;

            int baseAmount = amountInRun / run.size();
            int remainder = amountInRun % run.size();
            for (int index = 0; index < run.size(); index++) {
                FluidTank tank = run.get(index);
                int tankAmount = Math.min(tank.getCapacity(), baseAmount + (index < remainder ? 1 : 0));
                FluidStack current = tank.getFluid();
                boolean sameStoredContents = current.getAmount() == tankAmount
                        && (tankAmount == 0 || FluidStack.isSameFluidSameComponents(current, fluid));
                if (!sameStoredContents) {
                    if (!current.isEmpty()) tank.drain(current.getAmount(), FluidAction.EXECUTE);
                    if (tankAmount > 0) tank.fill(fluid.copyWithAmount(tankAmount), FluidAction.EXECUTE);
                }
            }
        }
    }
}