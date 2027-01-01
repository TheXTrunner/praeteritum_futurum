package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Common-side registry of panel definitions used to construct stable Machine Framework menu layouts.
 * Register definitions during mod initialization, before machine menus are constructed. Panel IDs
 * must be unique; a client view is registered separately under the same ID.
 */
public final class ModulePanelRegistry {
    private static final Map<ResourceLocation, ModulePanel> PANELS = new LinkedHashMap<>();

    /** Prevents instances of this static registry. */
    private ModulePanelRegistry() {
    }

    /**
     * Registers a common-side panel definition. Registering the same instance again is harmless;
     * registering a different definition with an already-used ID is an error.
     *
     * @param panel stable panel definition to register
     * @throws IllegalStateException if a different definition already uses this panel ID
     */
    public static void register(ModulePanel panel) {
        ModulePanel existing = PANELS.putIfAbsent(panel.getId(), panel);
        if (existing != null && existing != panel) {
            throw new IllegalStateException("A module panel is already registered for " + panel.getId());
        }
    }

    /**
     * Returns an immutable snapshot of the registered definitions in registration order.
     *
     * @return immutable list of registered panel definitions
     */
    public static List<ModulePanel> getPanels() {
        return List.copyOf(PANELS.values());
    }

    /**
     * Looks up a registered common-side panel definition.
     *
     * @param panelId stable panel ID
     * @return the registered definition, or {@code null} if the ID is unknown
     */
    @Nullable
    public static ModulePanel get(ResourceLocation panelId) {
        return PANELS.get(panelId);
    }
}