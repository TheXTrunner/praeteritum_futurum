package com.thextrunner.praeteritum_futurum.api.module;

/**
 * Player-facing family used to classify Machine Framework modules.
 * <p>
 * A family describes a module's purpose, not the implementation behavior it inherits. Processing
 * modules perform timed operations on inputs, which may change an item or produce another effect.
 * Logistics modules provide utility through item, block, entity, signal, or other world interaction;
 * they do not share one required workflow.
 */
public enum ModuleFamily {
    /** Performs a timed operation on supplied or selected inputs. */
    PROCESSING,
    /** Provides utility through item, block, entity, signal, or other world interaction. */
    LOGISTICS
}