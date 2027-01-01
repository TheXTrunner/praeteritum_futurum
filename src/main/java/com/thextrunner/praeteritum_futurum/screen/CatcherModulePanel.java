package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import net.minecraft.resources.ResourceLocation;

/** Server-safe layout definition for the Catcher configuration panel. */
public final class CatcherModulePanel implements ModulePanel {
    /** Shared panel definition used by Catcher modules. */
    public static final CatcherModulePanel INSTANCE = new CatcherModulePanel();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            PraeteritumFuturumMod.MODID, "catcher_config");
    private static final Bounds BOUNDS = new Bounds(7, 17, 162, 67);

    /** Keeps panel instances shared through {@link #INSTANCE}. */
    private CatcherModulePanel() {
    }

    /** Returns the stable registry ID used to associate this panel with a Catcher module.
     *
     * @return Catcher panel ID
     */
    @Override
    public ResourceLocation getId() {
        return ID;
    }

    /** Returns the panel rectangle relative to the machine configuration screen.
     *
     * @return Catcher panel bounds
     */
    @Override
    public Bounds getBounds() {
        return BOUNDS;
    }
}