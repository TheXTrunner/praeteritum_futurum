package com.thextrunner.praeteritum_futurum.api.module;

/**
 * Opt-in capability for modules that use the Machine Framework's shared redstone run control.
 *
 * <p>When implemented by a {@code BaseModuleItem}, the base module provides the persisted control
 * mode, common control button, source-selection badges, and the default run gate. Modules may
 * override the supported modes or disable per-direction source selection.</p>
 */
public interface IModuleRedstoneControl {
    /**
     * Redstone policies exposed by the shared configuration button, in cycling order.
     *
     * <p>{@link RedstoneControlMode#IGNORE}, {@link RedstoneControlMode#HIGH}, and
     * {@link RedstoneControlMode#LOW} are the default set. Add {@link RedstoneControlMode#PULSE}
     * only when the module implements rising-edge tracking and consumes a pending pulse when its
     * operation actually starts.</p>
     *
     * @return supported policies in cycle order
     */
    default RedstoneControlMode[] getRedstoneControlModes() {
        return new RedstoneControlMode[]{
                RedstoneControlMode.IGNORE,
                RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW
        };
    }

    /**
     * Whether this module exposes independent include/ignore badges for adjacent signal sources.
     *
     * @return {@code true} by default for redstone-controlled modules
     */
    default boolean canSelectRedstoneControlSources() {
        return true;
    }
}