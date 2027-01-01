package com.thextrunner.praeteritum_futurum;

import com.thextrunner.praeteritum_futurum.block.entity.ModBlockEntities;
import com.thextrunner.praeteritum_futurum.client.ClientModSetup;
import com.thextrunner.praeteritum_futurum.client.FishingVisualBobberRenderer;
import com.thextrunner.praeteritum_futurum.client.MachineFrameworkRenderer;
import com.thextrunner.praeteritum_futurum.client.ModulePanelClientRegistry;
import com.thextrunner.praeteritum_futurum.client.OverlayModelLoader;
import com.thextrunner.praeteritum_futurum.entity.ModEntities;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.screen.CatcherModulePanel;
import com.thextrunner.praeteritum_futurum.screen.CatcherModulePanelView;
import com.thextrunner.praeteritum_futurum.screen.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.minecraft.resources.ResourceLocation;

/**
 * Client-side entry point for Praeteritum Futurum.
 * <p>
 * The @Mod(dist = Dist.CLIENT) annotation tells NeoForge this class runs only on the client.
 * It handles client-only setup: block entity renderers, screen registration, and the config
 * screen factory. All other client logic (like item property overrides) lives in
 * ClientModSetup, which is wired up in the main mod class via modEventBus.addListener().
 * <p>
 * Note: The config spec itself is registered in the main mod class (PraeteritumFuturumMod).
 * Registering it here as well would cause a "config file conflict" crash since both
 * ModContainer instances would try to manage the same praeteritum_futurum-common.toml file.
 */
@Mod(value = PraeteritumFuturumMod.MODID, dist = Dist.CLIENT)
public class PraeteritumFuturumModClient {

    /**
     * Client mod constructor — called by NeoForge during client-side mod loading.
     * <p>
     * Registers the config screen button, block entity renderers, and GUI screen factories.
     *
     * @param container metadata and extension-point access for this mod
     * @param modEventBus client mod lifecycle event bus
     */
    public PraeteritumFuturumModClient(ModContainer container, IEventBus modEventBus) {
        ModulePanelClientRegistry.register(CrafterModulePanel.INSTANCE.getId(), new CrafterModulePanelView());
        ModulePanelClientRegistry.register(CatcherModulePanel.INSTANCE.getId(), new CatcherModulePanelView());
        ModulePanelClientRegistry.register(FeederModulePanel.INSTANCE.getId(), new FeederModulePanelView());
        ModulePanelClientRegistry.register(GrinderModulePanel.INSTANCE.getId(), new GrinderModulePanelView());

        // Register the config screen factory so NeoForge shows a "Config..." button
        // in the mod list screen for this mod.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // Register custom block entity renderer for the Machine Framework
        modEventBus.addListener(this::registerBlockEntityRenderers);
        modEventBus.addListener(this::registerFluidTypeExtensions);

        // Register GUI screen factories (links MenuTypes to their visual Screen classes)
        modEventBus.addListener(ModMenuTypes::registerScreens);

        // Item property overrides use client-only types, so keep their listener
        // registration inside the client-only mod entry point.
        modEventBus.addListener(ClientModSetup::onClientSetup);

        // Register IO overlay model loader so the overlay models are baked
        modEventBus.register(OverlayModelLoader.class);
    }

    /**
     * Registers custom renderers for block entities.
     * <p>
     * Called by NeoForge during the RegisterRenderers event. The Machine Framework
     * uses a custom renderer to draw the 3D model with emissive layers and module overlays.
     *
     * @param event client renderer registration event
     */
    private void registerBlockEntityRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                ModBlockEntities.MACHINE_FRAMEWORK_BE.get(),
                MachineFrameworkRenderer::new
        );
        event.registerEntityRenderer(ModEntities.FISHING_VISUAL_BOBBER.get(),
                FishingVisualBobberRenderer::new);
    }

    /** Registers client textures and tint behavior for the Experience fluid type.
     *
     * @param event client fluid extension registration event
     */
    private void registerFluidTypeExtensions(RegisterClientExtensionsEvent event) {
        ResourceLocation stillTexture = ResourceLocation.fromNamespaceAndPath(
                PraeteritumFuturumMod.MODID, "block/experience_still");
        ResourceLocation flowingTexture = ResourceLocation.fromNamespaceAndPath(
                PraeteritumFuturumMod.MODID, "block/experience_flow");
        event.registerFluidType(new IClientFluidTypeExtensions() {
            /** Returns the still-texture resource used for the Experience fluid. */
            @Override
            public ResourceLocation getStillTexture() {
                return stillTexture;
            }

            /** Returns the flowing-texture resource used for the Experience fluid. */
            @Override
            public ResourceLocation getFlowingTexture() {
                return flowingTexture;
            }

            /** Returns opaque white so the Experience fluid texture receives no additional tint. */
            @Override
            public int getTintColor() {
                return 0xFFFFFFFF;
            }
        }, ModFluids.EXPERIENCE_TYPE.get());
    }
}
