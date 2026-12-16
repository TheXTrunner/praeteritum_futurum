package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Provides module-owned setting definitions for the shared serverbound update path. */
public interface IModuleSettingProvider {
    /**
     * Returns the setting identified by {@code id}, or {@code null} when this module does not expose it.
     *
     * @param id namespaced setting identity from the update request
     * @return the matching descriptor, or {@code null} if unsupported
     */
    @Nullable ModuleSetting<?> getModuleSetting(ResourceLocation id);
}