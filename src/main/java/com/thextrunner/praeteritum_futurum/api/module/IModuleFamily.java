package com.thextrunner.praeteritum_futurum.api.module;

import org.jetbrains.annotations.Nullable;

/**
 * Declares a module's semantic family independently of its implementation base class.
 * <p>
 * This classification does not grant behavior. Implement it when a module should be recognized
 * as Processing or Logistics by Machine Framework classification and adjacent-module helpers.
 */
public interface IModuleFamily {
    /**
     * Returns the family this module belongs to, or {@code null} when it has no family.
     *
     * @return semantic module family, or {@code null} when unclassified
     */
    @Nullable
    ModuleFamily getModuleFamily();
}