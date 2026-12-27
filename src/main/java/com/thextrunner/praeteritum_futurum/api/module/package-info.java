/**
 * Public extension contracts for modules integrated with the Machine Framework.
 * <p>
 * Types in this package describe supported module configuration, UI, item-handler, and mode
 * contracts. Built-in implementation details and examples are maintained in
 * {@code docs/MODULE-API-GUIDE.md}.
 * </p>
 *
 * <h2>Extension points</h2>
 * <ul>
 *   <li>{@link IConfigurableModule}, {@link IModuleMenuProvider}, and {@link ICustomScreenProvider}
 *       define module configuration entry points and screens.</li>
 *   <li>{@link ITextInputModule} provides the contract for modules with inline text configuration.</li>
 *   <li>{@link IModuleSettingProvider}, {@link ModuleSetting}, and {@link IModuleSettingMenu} define typed,
 *       server-validated setting updates and the menu ownership check for custom settings screens.</li>
 *   <li>{@link IModulePanelProvider}, {@link ModulePanel}, and
 *       {@link com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView} define reusable inline
 *       module panels with common-side slot declarations and client-side rendering.</li>
 *   <li>{@link IItemHandlerModule} exposes a module's item handler to compatible automation.</li>
 *   <li>{@link IModuleTickHandler}, {@link IModuleAmbientSound}, and {@link IModuleIoHandler} define opt-in
 *       server tick, client ambient sound, and IO transfer participation.</li>
 *   <li>{@link IModuleFamily} and {@link ModuleFamily} let modules declare their purpose independently
 *       from inherited implementation behavior.</li>
 *   <li>{@link RedstonePulseTracker} provides saved rising-edge tracking for modules that queue work on pulses.</li>
 *   <li>{@link ModuleFlowIndicator} describes visual-only item-flow, module-effect, and signal connections reported through
 *       {@link com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem#getModuleFlowIndicators}.</li>
 *   <li>{@link CyclingMode} defines forward and reverse mode cycling for reusable mode types.</li>
 *   <li>{@link ProcessingMode} supplies display metadata and shared slot roles for processing modes
 *       defined by each module, including default flow-indicator metadata.</li>
 * </ul>
 */
package com.thextrunner.praeteritum_futurum.api.module;
