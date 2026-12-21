package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.resources.ResourceLocation;

/**
 * Provides a custom graphical user interface screen for a module configuration menu.
 * <p>
 * This common-side contract exposes only a stable screen ID, so module items can implement it
 * without linking to client-only GUI classes. Register the corresponding screen factory through
 * {@link com.thextrunner.praeteritum_futurum.api.module.client.ModuleConfigScreenRegistry} on the
 * client.
 */
public interface ICustomScreenProvider {
    /**
     * Returns the ID used to find this module's client-side configuration screen factory.
     *
     * @return the client-side screen factory ID
     */
    ResourceLocation getConfigScreenId();
}