package com.thextrunner.praeteritum_futurum.api.module;

/**
 * Provides an inline configuration panel hosted by the Machine Framework screen.
 * <p>
 * The machine screen owns panel activation and modal input routing. The returned stable panel
 * definition owns its ID, bounds, transient states, and menu-slot declarations. Client rendering
 * and input handling are registered separately through
 * {@link com.thextrunner.praeteritum_futurum.client.ModulePanelClientRegistry} using the same ID.
 * Register the common definition with {@link ModulePanelRegistry} during mod initialization.
 */
public interface IModulePanelProvider {
    /**
     * Returns the registered common-side definition for this module's inline panel.
     * Implementations should return the same stable definition whenever the panel is queried.
     *
     * @return the panel definition registered with {@link ModulePanelRegistry}
     */
    ModulePanel getModulePanel();
}