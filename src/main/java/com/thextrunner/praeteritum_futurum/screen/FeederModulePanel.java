package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import net.minecraft.resources.ResourceLocation;

/** Defines the layout bounds and identifier for the Feeder configuration panel. */
public final class FeederModulePanel implements ModulePanel {
    /** Shared panel descriptor registered for Feeder configuration. */
    public static final FeederModulePanel INSTANCE = new FeederModulePanel();
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "feeder_config");
    private static final Bounds BOUNDS = new Bounds(7, 17, 162, 80);

    /** Creates the shared descriptor for the Feeder configuration panel. */
    private FeederModulePanel() {
    }

    /** Returns the identifier used to pair this panel with its client view.
     *
     * @return Feeder configuration panel identifier
     */
    @Override
    public ResourceLocation getId() {
        return ID;
    }

    /** Returns the panel's position and dimensions within the machine screen.
     *
     * @return Feeder configuration panel bounds
     */
    @Override
    public Bounds getBounds() {
        return BOUNDS;
    }
}