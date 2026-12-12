/**
 * Implementation of the Block Manipulator's world interaction.
 * <p>
 * {@code BlockManipulatorModuleItem} owns item configuration and processing cadence. It delegates
 * each eligible pass to {@link com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorProcessingEngine},
 * which resolves adjacent modules and dispatches to the placement and breaking engines. The
 * placement engine keeps block-specific behavior grouped by placement type, with scaffolding in
 * its own helper because it can extend existing structures.
 * <p>
 * {@link com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorDebugLogging} samples
 * optional diagnostics; {@link com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorPlacementTestFixture}
 * provides a development-only forced write failure for paired-placement tests.
 */
package com.thextrunner.praeteritum_futurum.blockmanipulator;