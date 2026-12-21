package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import net.minecraft.resources.ResourceLocation;

public final class FeederModulePanel implements ModulePanel {
    public static final FeederModulePanel INSTANCE = new FeederModulePanel();
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "feeder_config");
    private static final Bounds BOUNDS = new Bounds(7, 17, 162, 67);

    private FeederModulePanel() {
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