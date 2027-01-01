package com.thextrunner.praeteritum_futurum.api.module;

/** Shared redstone policies available to modules that implement {@link IModuleRedstoneControl}. */
public enum RedstoneControlMode {
    /** Redstone has no effect; the module may run whenever it otherwise can. */
    IGNORE(0),
    /** The module may run only while its control signal is present. */
    HIGH(1),
    /** The module may run only while its control signal is absent. */
    LOW(2),
    /** Rising-edge policy; modules must implement their own pulse tracking and consumption. */
    PULSE(3);

    private final int id;

    /** Associates the control policy with its stable persistence ID.
     *
     * @param id serialized mode ID
     */
    RedstoneControlMode(int id) {
        this.id = id;
    }

    /**
     * Checks the current signal level against this mode. This is not sufficient to implement
     * {@link #PULSE}, which requires rising-edge tracking.
     *
     * @param signalStrength current redstone signal strength
     * @return whether the current signal level permits operation under this mode
     */
    public boolean allowsSignal(int signalStrength) {
        return switch (this) {
            case IGNORE -> true;
            case HIGH -> signalStrength > 0;
            case LOW -> signalStrength == 0;
            case PULSE -> signalStrength > 0;
        };
    }

    /** Returns the stable numeric ID used to persist this mode.
     *
     * @return persisted mode ID
     */
    public int getId() {
        return id;
    }

    /** Resolves a persisted mode ID, defaulting to {@link #IGNORE} for unknown values.
     *
     * @param id serialized mode ID
     * @return matching mode, or {@link #IGNORE} when the ID is unknown
     */
    public static RedstoneControlMode fromId(int id) {
        for (RedstoneControlMode mode : values()) {
            if (mode.id == id) return mode;
        }
        return IGNORE;
    }
}