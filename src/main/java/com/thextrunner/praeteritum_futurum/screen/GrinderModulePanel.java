package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import net.minecraft.resources.ResourceLocation;

public final class GrinderModulePanel implements ModulePanel {
    public static final GrinderModulePanel INSTANCE = new GrinderModulePanel();
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "grinder_config");
    private static final Bounds BOUNDS = new Bounds(7, 17, 162, 67);

    private GrinderModulePanel() {
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public Bounds getBounds() {
        return BOUNDS;
    }
}