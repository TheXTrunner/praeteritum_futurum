package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import net.minecraft.resources.ResourceLocation;

/** Defines the layout bounds and identifier for the Grinder configuration panel. */
public final class GrinderModulePanel implements ModulePanel {
    /** Shared panel descriptor registered for Grinder configuration. */
    public static final GrinderModulePanel INSTANCE = new GrinderModulePanel();
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "grinder_config");
    private static final Bounds BOUNDS = new Bounds(7, 17, 162, 67);

    /** Creates the shared descriptor for the Grinder configuration panel. */
    private GrinderModulePanel() {
    }

    /** Returns the identifier used to pair this panel with its client view.
     *
     * @return Grinder configuration panel identifier
     */
    @Override
    public ResourceLocation getId() {
        return ID;
    }

    /** Returns the panel's position and dimensions within the machine screen.
     *
     * @return Grinder configuration panel bounds
     */
    @Override
    public Bounds getBounds() {
        return BOUNDS;
    }
}