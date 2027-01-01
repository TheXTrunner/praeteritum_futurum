package com.thextrunner.praeteritum_futurum.client;

import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-only registry mapping common panel IDs to their rendering and input delegates.
 * Register views during client initialization before players can open the corresponding panel.
 */
public final class ModulePanelClientRegistry {
    private static final Map<ResourceLocation, ModulePanelClientView> VIEWS = new HashMap<>();

    /** Prevents construction of this static client-view registry. */
    private ModulePanelClientRegistry() {
    }

    /**
     * Registers the client view for a common-side panel ID. Each ID can have only one view.
     *
     * @param panelId ID returned by the corresponding {@code ModulePanel}
     * @param view renderer and input handler for that panel
     * @throws IllegalStateException if a view is already registered for this ID
     */
    public static void register(ResourceLocation panelId, ModulePanelClientView view) {
        if (VIEWS.putIfAbsent(panelId, view) != null) {
            throw new IllegalStateException("A module panel client view is already registered for " + panelId);
        }
    }

    /**
     * Looks up the client view associated with a common-side panel definition.
     *
     * @param panel common-side definition whose ID identifies the client view
     * @return the registered client view, or {@code null} if none is registered
     */
    @Nullable
    public static ModulePanelClientView getView(ModulePanel panel) {
        return VIEWS.get(panel.getId());
    }
}