package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Objects;
import java.util.function.Consumer;

/** Shared saved-state helpers for modules that queue work on redstone rising edges. */
public final class RedstonePulseTracker {
    /** Prevents instances of this static pulse-state helper. */
    private RedstonePulseTracker() {
    }

    /**
     * Records the current signal level and queues a pulse on a low-to-high transition when enabled.
     * Signal strengths above zero are treated as powered. The first call initializes the remembered
     * level without queuing a pulse. State is stored below the module-provided CustomData key, and
     * field names remain module-provided so existing saved formats can be retained.
     *
     * @param stack module stack whose saved pulse state is updated
     * @param stateKey module-owned CustomData key containing the pulse state compound
     * @param lastSignalKey module-owned field recording whether the previous signal was powered
     * @param pendingPulsesKey module-owned field recording queued pulses
     * @param signalStrength current signal strength; zero is unpowered and positive values are powered
     * @param queueRisingEdge whether a detected rising edge should add a queued pulse
     * @param maxPendingPulses non-negative upper bound for the queued pulse count
     * @return whether at least one pulse is pending after the update
     */
    public static boolean update(ItemStack stack, String stateKey, String lastSignalKey, String pendingPulsesKey,
                                 int signalStrength, boolean queueRisingEdge, int maxPendingPulses) {
        CompoundTag state = getState(stack, stateKey);
        boolean signalPowered = signalStrength > 0;
        boolean initialized = state.contains(lastSignalKey);
        boolean lastSignalPowered = state.getBoolean(lastSignalKey);
        int pendingPulses = state.getInt(pendingPulsesKey);

        if (!initialized || signalPowered != lastSignalPowered) {
            boolean risingEdge = initialized && signalPowered && !lastSignalPowered;
            int updatedPendingPulses = risingEdge && queueRisingEdge
                    ? Math.min(maxPendingPulses, pendingPulses + 1)
                    : pendingPulses;
            updateState(stack, stateKey, updated -> {
                updated.putBoolean(lastSignalKey, signalPowered);
                updated.putInt(pendingPulsesKey, updatedPendingPulses);
            });
            pendingPulses = updatedPendingPulses;
        }

        return pendingPulses > 0;
    }

    /**
     * Returns the number of unconsumed pulses stored under the module's state key.
     *
     * @param stack module stack containing the saved pulse state
     * @param stateKey module-owned CustomData key containing the pulse state compound
     * @param pendingPulsesKey module-owned field recording queued pulses
     * @return current queued pulse count
     */
    public static int getPendingPulses(ItemStack stack, String stateKey, String pendingPulsesKey) {
        return getState(stack, stateKey).getInt(pendingPulsesKey);
    }

    /**
     * Clears queued pulses without resetting the remembered signal level.
     *
     * @param stack module stack whose saved pulse state is updated
     * @param stateKey module-owned CustomData key containing the pulse state compound
     * @param pendingPulsesKey module-owned field recording queued pulses
     */
    public static void clearPendingPulses(ItemStack stack, String stateKey, String pendingPulsesKey) {
        updateState(stack, stateKey, state -> state.putInt(pendingPulsesKey, 0));
    }

    /**
     * Consumes one queued pulse when available.
     *
     * @param stack module stack whose saved pulse state is updated
     * @param stateKey module-owned CustomData key containing the pulse state compound
     * @param pendingPulsesKey module-owned field recording queued pulses
     * @return {@code true} if a pulse was consumed, or {@code false} if none was pending
     */
    public static boolean consumePendingPulse(ItemStack stack, String stateKey, String pendingPulsesKey) {
        int pendingPulses = getPendingPulses(stack, stateKey, pendingPulsesKey);
        if (pendingPulses <= 0) {
            return false;
        }

        updateState(stack, stateKey, state -> state.putInt(pendingPulsesKey, pendingPulses - 1));
        return true;
    }

    /**
     * Returns a detached copy of the module-owned pulse state, or an empty tag when it is absent.
     *
     * @param stack stack containing module CustomData
     * @param stateKey key of the module-owned pulse-state compound
     * @return detached state tag safe to inspect without mutating the stack
     */
    private static CompoundTag getState(ItemStack stack, String stateKey) {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(stateKey, "stateKey");
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return new CompoundTag();
        }
        return customData.copyTag().getCompound(stateKey);
    }

    /**
     * Applies a state mutation and writes the compound back while preserving unrelated CustomData entries.
     *
     * @param stack stack whose pulse state is updated
     * @param stateKey key of the module-owned pulse-state compound
     * @param update mutation applied to that compound
     */
    private static void updateState(ItemStack stack, String stateKey, Consumer<CompoundTag> update) {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(stateKey, "stateKey");
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag root = customData == null ? new CompoundTag() : customData.copyTag();
        CompoundTag state = root.contains(stateKey) ? root.getCompound(stateKey) : new CompoundTag();
        update.accept(state);
        root.put(stateKey, state);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }
}