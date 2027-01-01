package com.thextrunner.praeteritum_futurum.fluid;

import com.mojang.logging.LogUtils;
import com.thextrunner.praeteritum_futurum.api.fluid.IFluidTransferRecovery;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;

/** Executes guarded fluid transfers between handlers and recovers fluid that cannot be delivered or restored. */
public final class FluidTransfer {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Prevents construction of this static transfer utility. */
    private FluidTransfer() {
    }

    /** Legacy nested name for the recovery contract shared through {@link IFluidTransferRecovery}. */
    public interface RecoveryHandler extends IFluidTransferRecovery {
    }

    private record TransferPlan(FluidStack available, int accepted, FluidStack reserved,
                                Integer sourceAmountBeforeDrain, IFluidTransferRecovery recovery, String context) {
    }

    private record DeliveryResult(int filled, FluidStack undelivered) {
    }

    /**
     * Moves fluid after simulating both handlers, then attempts to restore any fluid rejected during execution.
     * The recovery store must be able to retain the simulated destination acceptance before the source is drained.
     *
     * @param source handler to drain
     * @param destination handler to fill
     * @param maxAmount maximum amount to request from the source
     * @param recovery durable storage for fluid that cannot be returned to the source
     * @param context diagnostic label included in handler-failure logs
     * @return amount observed as accepted by the destination, or zero when no transfer could be completed
     */
    public static int transfer(IFluidHandler source, IFluidHandler destination, int maxAmount,
                               IFluidTransferRecovery recovery, String context) {
        if (source == null || destination == null || recovery == null || maxAmount <= 0) return 0;

        TransferPlan plan = prepareTransfer(source, destination, maxAmount, recovery, context);
        if (plan == null) return 0;

        FluidStack drained = executeSourceDrain(source, destination, plan);
        if (drained.isEmpty()) return 0;

        DeliveryResult delivery = deliverToDestination(source, destination, plan, drained);
        if (!delivery.undelivered().isEmpty()) {
            restoreUndelivered(source, destination, delivery.undelivered(), plan.recovery(), plan.context());
        }
        return delivery.filled();
    }

    /** Simulates both ends and reserves fallback capacity before any source fluid is removed.
     *
     * @param source handler to simulate draining
     * @param destination handler to simulate filling
     * @param maxAmount maximum amount requested from the source
     * @param recovery fallback store that must be able to accept the simulated transfer
     * @param context diagnostic label used when a handler behaves unexpectedly
     * @return prepared plan, or {@code null} when no safe transfer can be prepared
     */
    private static TransferPlan prepareTransfer(IFluidHandler source, IFluidHandler destination, int maxAmount,
                                                IFluidTransferRecovery recovery, String context) {
        FluidStack available;
        try {
            available = source.drain(maxAmount, IFluidHandler.FluidAction.SIMULATE);
        } catch (RuntimeException exception) {
            logHandlerFailure("source simulation threw", source, destination, FluidStack.EMPTY, context, exception);
            return null;
        }
        if (available == null || available.isEmpty()) return null;

        int accepted;
        try {
            accepted = destination.fill(available, IFluidHandler.FluidAction.SIMULATE);
        } catch (RuntimeException exception) {
            logHandlerFailure("destination simulation threw", source, destination, available, context, exception);
            return null;
        }
        accepted = clampHandlerAmount(accepted, available.getAmount(), "destination simulation", source,
                destination, available, context);
        if (accepted <= 0) return null;

        FluidStack reserved = available.copyWithAmount(accepted);
        try {
            if (!recovery.canStore(reserved.copy())) return null;
        } catch (RuntimeException exception) {
            logHandlerFailure("recovery capacity check threw", source, destination, reserved, context, exception);
            return null;
        }

        Integer sourceAmountBeforeDrain = getMatchingFluidAmount(source, available);
        return new TransferPlan(available, accepted, reserved, sourceAmountBeforeDrain, recovery, context);
    }

    /** Executes the planned source drain and reconciles its return value with observable stored fluid.
     *
     * @param source handler from which the fluid is removed
     * @param destination destination retained for diagnostics
     * @param plan validated transfer plan
     * @return actual drained stack, or empty when no drain occurred or the exception path could not continue
     */
    private static FluidStack executeSourceDrain(IFluidHandler source, IFluidHandler destination, TransferPlan plan) {
        FluidStack drained;
        try {
            drained = source.drain(plan.reserved().copy(), IFluidHandler.FluidAction.EXECUTE);
        } catch (RuntimeException exception) {
            recoverDrainAfterException(source, destination, plan.available(), plan.sourceAmountBeforeDrain(),
                    plan.recovery(), plan.context(), exception);
            return FluidStack.EMPTY;
        }
        Integer sourceAmountAfterDrain = getMatchingFluidAmount(source, plan.available());
        Integer sourceAmountBeforeDrain = plan.sourceAmountBeforeDrain();
        if (sourceAmountBeforeDrain != null && sourceAmountAfterDrain != null
                && sourceAmountAfterDrain <= sourceAmountBeforeDrain) {
            int observedDrain = sourceAmountBeforeDrain - sourceAmountAfterDrain;
            if (drained == null || drained.isEmpty()) {
                if (observedDrain <= 0) return FluidStack.EMPTY;
                drained = plan.available().copyWithAmount(observedDrain);
                LOGGER.error("Fluid source removed fluid but returned an empty stack; inferred amount from handler "
                                + "state. context={}, fluid={}, amount={}, source={}, destination={}",
                        plan.context(), drained, observedDrain, source.getClass().getName(),
                        destination.getClass().getName());
            } else if (FluidStack.isSameFluidSameComponents(plan.available(), drained)
                    && observedDrain != drained.getAmount()) {
                LOGGER.error("Fluid source return amount disagrees with its stored-fluid change; using observed "
                                + "amount. context={}, fluid={}, returned={}, observed={}, source={}, destination={}",
                        plan.context(), plan.available(), drained.getAmount(), observedDrain, source.getClass().getName(),
                        destination.getClass().getName());
                if (observedDrain <= 0) return FluidStack.EMPTY;
                drained = plan.available().copyWithAmount(observedDrain);
            }
        }
        if (drained == null || drained.isEmpty()) return FluidStack.EMPTY;
        if (drained.getAmount() != plan.accepted()) {
            LOGGER.error("Fluid source executed a different amount than destination simulation allowed. "
                            + "context={}, simulatedAccepted={}, drained={}, source={}, destination={}",
                    plan.context(), plan.accepted(), drained, source.getClass().getName(), destination.getClass().getName());
        }
        return drained;
    }

    /** Delivers compatible drained fluid and records every portion that still needs restoration.
     *
     * @param source handler from which fluid was drained
     * @param destination handler receiving the fluid
     * @param plan simulated acceptance and recovery context
     * @param drained stack actually removed from the source
     * @return accepted amount and any fluid that could not be offered successfully
     */
    private static DeliveryResult deliverToDestination(IFluidHandler source, IFluidHandler destination,
                                                       TransferPlan plan, FluidStack drained) {
        FluidStack undelivered = FluidStack.EMPTY;
        FluidStack toOffer = FluidStack.EMPTY;
        if (!FluidStack.isSameFluidSameComponents(plan.available(), drained)) {
            LOGGER.error("Fluid source changed identity during execution; retaining the drained fluid for recovery. "
                            + "context={}, fluid={}, amount={}, source={}, destination={}",
                    plan.context(), drained, drained.getAmount(), source.getClass().getName(),
                    destination.getClass().getName());
            undelivered = drained.copy();
        } else {
            int offerAmount = Math.min(drained.getAmount(), plan.accepted());
            toOffer = drained.copyWithAmount(offerAmount);
            if (drained.getAmount() > offerAmount) {
                undelivered = drained.copyWithAmount(drained.getAmount() - offerAmount);
            }
        }

        int filled = toOffer.isEmpty() ? 0 : executeDestinationFill(source, destination, toOffer, plan.context());
        if (!toOffer.isEmpty() && filled < toOffer.getAmount()) {
            FluidStack remainder = toOffer.copyWithAmount(toOffer.getAmount() - filled);
            undelivered = merge(undelivered, remainder);
        }

        int expectedFromSimulation = Math.min(plan.accepted(), drained.getAmount());
        if (filled != expectedFromSimulation) {
            LOGGER.error("Fluid destination executed a different amount than simulation predicted. "
                            + "context={}, simulatedAccepted={}, drained={}, filled={}, unaccepted={}, source={}, "
                            + "destination={}",
                    plan.context(), plan.accepted(), drained.getAmount(), filled, expectedFromSimulation - filled,
                    source.getClass().getName(), destination.getClass().getName());
        }
        return new DeliveryResult(filled, undelivered);
    }

    /** Executes a destination fill and uses observable stored fluid to reconcile inconsistent returns.
     *
     * @param source source handler retained for diagnostics
     * @param destination handler receiving the offered fluid
     * @param toOffer drained fluid offered to the destination
     * @param context diagnostic label for handler failures
     * @return amount observed as accepted, clamped to the offered amount
     */
    private static int executeDestinationFill(IFluidHandler source, IFluidHandler destination, FluidStack toOffer,
                                              String context) {
        Integer destinationAmountBeforeFill = getMatchingFluidAmount(destination, toOffer);
        int reportedFilled;
        try {
            reportedFilled = destination.fill(toOffer, IFluidHandler.FluidAction.EXECUTE);
        } catch (RuntimeException exception) {
            Integer destinationAmountAfterFill = getMatchingFluidAmount(destination, toOffer);
            if (destinationAmountBeforeFill != null && destinationAmountAfterFill != null) {
                reportedFilled = Math.max(0, destinationAmountAfterFill - destinationAmountBeforeFill);
                LOGGER.error("Fluid destination execution threw; inferred {} mB accepted from handler state. "
                                + "context={}, fluid={}, source={}, destination={}",
                        reportedFilled, context, toOffer, source.getClass().getName(),
                        destination.getClass().getName(), exception);
            } else {
                LOGGER.error("Fluid destination execution threw and its accepted amount could not be observed. "
                                + "Rollback will be attempted; context={}, fluid={}, source={}, destination={}",
                        context, toOffer, source.getClass().getName(), destination.getClass().getName(), exception);
                reportedFilled = 0;
            }
        }
        reportedFilled = clampHandlerAmount(reportedFilled, toOffer.getAmount(), "destination execution", source,
                destination, toOffer, context);
        Integer destinationAmountAfterFill = getMatchingFluidAmount(destination, toOffer);
        if (destinationAmountBeforeFill != null && destinationAmountAfterFill != null
                && destinationAmountAfterFill >= destinationAmountBeforeFill) {
            int observedFilled = destinationAmountAfterFill - destinationAmountBeforeFill;
            if (observedFilled != reportedFilled) {
                LOGGER.error("Fluid destination return amount disagrees with its stored-fluid change; using "
                                + "observed amount. context={}, fluid={}, returned={}, observed={}, source={}, "
                                + "destination={}",
                        context, toOffer, reportedFilled, observedFilled, source.getClass().getName(),
                        destination.getClass().getName());
            }
            return clampHandlerAmount(observedFilled, toOffer.getAmount(), "observed destination execution", source,
                    destination, toOffer, context);
        }
        return reportedFilled;
    }

    /** Attempts to return undelivered fluid to the source, then stores any remainder in recovery.
     *
     * @param source original source handler
     * @param destination destination handler retained for diagnostics
     * @param undelivered fluid not accepted by the destination
     * @param recovery fallback store for fluid the source cannot accept again
     * @param context diagnostic label for handler failures
     */
    private static void restoreUndelivered(IFluidHandler source, IFluidHandler destination, FluidStack undelivered,
                                           IFluidTransferRecovery recovery, String context) {
        int restored = 0;
        Integer sourceAmountBeforeRestore = getMatchingFluidAmount(source, undelivered);
        try {
            restored = source.fill(undelivered.copy(), IFluidHandler.FluidAction.EXECUTE);
        } catch (RuntimeException exception) {
            logHandlerFailure("source rollback threw", source, destination, undelivered, context, exception);
        }
        restored = clampHandlerAmount(restored, undelivered.getAmount(), "source rollback", source,
                destination, undelivered, context);
        Integer sourceAmountAfterRestore = getMatchingFluidAmount(source, undelivered);
        if (sourceAmountBeforeRestore != null && sourceAmountAfterRestore != null
                && sourceAmountAfterRestore >= sourceAmountBeforeRestore) {
            int observedRestore = sourceAmountAfterRestore - sourceAmountBeforeRestore;
            if (observedRestore != restored) {
                LOGGER.error("Fluid source rollback return amount disagrees with its stored-fluid change; using "
                                + "observed amount. context={}, fluid={}, returned={}, observed={}, source={}, "
                                + "destination={}",
                        context, undelivered, restored, observedRestore, source.getClass().getName(),
                        destination.getClass().getName());
            }
            restored = clampHandlerAmount(observedRestore, undelivered.getAmount(), "observed source rollback",
                    source, destination, undelivered, context);
        }
        if (restored < undelivered.getAmount()) {
            FluidStack recoveryFluid = undelivered.copyWithAmount(undelivered.getAmount() - restored);
            storeRecovery(recovery, recoveryFluid, source, destination, context);
        }
    }

    /** Recovers source fluid removed before an executing drain threw an exception, when measurable.
     *
     * @param source handler whose drain failed
     * @param destination destination retained for diagnostics
     * @param expected fluid identity requested by the transfer plan
     * @param amountBefore matching source amount observed before the drain, or {@code null} if unavailable
     * @param recovery fallback store for fluid inferred to have been removed
     * @param context diagnostic label for handler failures
     * @param exception exception thrown by the source handler
     */
    private static void recoverDrainAfterException(IFluidHandler source, IFluidHandler destination,
                                                   FluidStack expected, Integer amountBefore,
                                                   IFluidTransferRecovery recovery, String context,
                                                   RuntimeException exception) {
        Integer amountAfter = getMatchingFluidAmount(source, expected);
        if (amountBefore != null && amountAfter != null && amountAfter < amountBefore) {
            FluidStack removed = expected.copyWithAmount(amountBefore - amountAfter);
            LOGGER.error("Fluid source execution threw after removing fluid; inferred {} mB for recovery. "
                            + "context={}, fluid={}, source={}, destination={}",
                    removed.getAmount(), context, removed, source.getClass().getName(),
                    destination.getClass().getName(), exception);
            storeRecovery(recovery, removed, source, destination, context);
            return;
        }
        LOGGER.error("Fluid source execution threw and its drained amount could not be observed. "
                        + "context={}, fluid={}, source={}, destination={}",
                context, expected, source.getClass().getName(), destination.getClass().getName(), exception);
    }

    /** Logs and clamps a handler-reported amount that falls outside the operation's allowed range.
     *
     * @param amount amount reported by the handler
     * @param maximum maximum amount permitted by the request
     * @param operation operation being validated
     * @param source source handler for diagnostic context
     * @param destination destination handler for diagnostic context
     * @param fluid fluid involved in the operation
     * @param context diagnostic label associated with the transfer
     * @return amount clamped between zero and {@code maximum}
     */
    private static int clampHandlerAmount(int amount, int maximum, String operation, IFluidHandler source,
                                          IFluidHandler destination, FluidStack fluid, String context) {
        if (amount < 0 || amount > maximum) {
            LOGGER.error("Fluid handler returned invalid amount {} for {} (maximum {}). "
                            + "context={}, fluid={}, source={}, destination={}",
                    amount, operation, maximum, context, fluid, source.getClass().getName(),
                    destination.getClass().getName());
            return Math.clamp(amount, 0, maximum);
        }
        return amount;
    }

    /** Stores recovery fluid and logs when the fallback store rejects it or throws.
     *
     * @param recovery fallback store for fluid that could not be restored to the source
     * @param fluid fluid to retain
     * @param source source handler for diagnostic context
     * @param destination destination handler for diagnostic context
     * @param context diagnostic label associated with the transfer
     */
    private static void storeRecovery(IFluidTransferRecovery recovery, FluidStack fluid, IFluidHandler source,
                                      IFluidHandler destination, String context) {
        if (fluid.isEmpty()) return;
        try {
            if (recovery.store(fluid.copy())) return;
        } catch (RuntimeException exception) {
            LOGGER.error("Fluid recovery store threw; fluid remains unaccounted for. context={}, fluid={}, source={}, "
                            + "destination={}", context, fluid, source.getClass().getName(),
                    destination.getClass().getName(), exception);
            return;
        }
        LOGGER.error("Fluid recovery store rejected fluid after rollback failure. context={}, fluid={}, source={}, "
                        + "destination={}", context, fluid, source.getClass().getName(),
                destination.getClass().getName());
    }

    /** Sums matching fluid across a handler's tanks when their contents can be inspected safely.
     *
     * @param handler handler whose tanks are inspected
     * @param fluid fluid identity and components to match
     * @return total matching amount, or {@code null} when inspection fails or would overflow an integer
     */
    private static Integer getMatchingFluidAmount(IFluidHandler handler, FluidStack fluid) {
        try {
            long amount = 0;
            int tanks = handler.getTanks();
            if (tanks <= 0) return null;
            for (int tank = 0; tank < tanks; tank++) {
                FluidStack stored = handler.getFluidInTank(tank);
                if (stored != null && !stored.isEmpty()
                        && FluidStack.isSameFluidSameComponents(stored, fluid)) {
                    amount += stored.getAmount();
                    if (amount > Integer.MAX_VALUE) return null;
                }
            }
            return (int) amount;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    /** Combines rollback stacks while rejecting distinct fluids and amounts that overflow an integer.
     *
     * @param first first rollback stack
     * @param second second rollback stack
     * @return combined copy, or a copy of the non-empty stack when the other is empty
     * @throws IllegalStateException if the stacks identify different fluids or their sum is too large
     */
    private static FluidStack merge(FluidStack first, FluidStack second) {
        if (first.isEmpty()) return second.copy();
        if (second.isEmpty()) return first.copy();
        if (!FluidStack.isSameFluidSameComponents(first, second)
                || (long) first.getAmount() + second.getAmount() > Integer.MAX_VALUE) {
            throw new IllegalStateException("Cannot combine distinct or oversized fluid rollback stacks");
        }
        return first.copyWithAmount(first.getAmount() + second.getAmount());
    }

    /** Logs an exception raised by one of the source, destination, or recovery handlers.
     *
     * @param message operation-specific failure description
     * @param source source handler
     * @param destination destination handler
     * @param fluid fluid involved in the failed operation
     * @param context diagnostic transfer label
     * @param exception handler exception
     */
    private static void logHandlerFailure(String message, IFluidHandler source, IFluidHandler destination,
                                          FluidStack fluid, String context, RuntimeException exception) {
        LOGGER.error("{}; context={}, fluid={}, source={}, destination={}", message, context, fluid,
                source.getClass().getName(), destination.getClass().getName(), exception);
    }
}