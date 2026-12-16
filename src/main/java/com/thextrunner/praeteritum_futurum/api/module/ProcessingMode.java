package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator.FlowDirection;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator.Shape;

/**
 * Display metadata and generic slot behavior for a processing module's locally defined mode.
 */
public interface ProcessingMode {
    /** Generic slot roles used by the shared processing framework. */
    enum Role {
        /** The adjacent slot is not used. */
        DISABLED,
        /** Items are pulled from the adjacent inventory for processing. */
        INPUT,
        /** Processed items are sent to the adjacent inventory. */
        OUTPUT,
        /** The mode has module-specific behavior outside generic input/output routing. */
        OTHER
    }

    /**
     * Returns the short label rendered on the mode button.
     *
     * @return button label, typically one character
     */
    String getLabelChar();

    /**
     * Returns the button's ARGB color.
     *
     * @return 32-bit ARGB button color
     */
    int getColor();

    /**
     * Returns fallback text for the module-specific tooltip description when no translation exists.
     *
     * @return human-readable fallback description
     */
    String getDescription();

    /**
     * Returns the generic input/output role used for shared slot handling.
     *
     * @return mode role; use {@link Role#OTHER} for module-specific actions
     */
    Role getRole();

    /**
     * Returns the visual item-flow direction for this mode, if any.
     *
     * @return flow toward, away from, or none relative to the owning module
     */
    default FlowDirection getFlowDirection() {
        return switch (getRole()) {
            case INPUT -> FlowDirection.INTO_MODULE;
            case OUTPUT -> FlowDirection.OUT_OF_MODULE;
            case DISABLED, OTHER -> FlowDirection.NONE;
        };
    }

    /**
     * Returns the visual shape used for this mode's flow indicator.
     *
     * @return flow indicator shape, defaulting to {@link Shape#ARROW}
     */
    default Shape getFlowShape() {
        return Shape.ARROW;
    }

    /**
     * Returns the ARGB color used for this mode's flow indicator.
     *
     * @return flow indicator color, defaulting to {@link #getColor()}
     */
    default int getFlowColor() {
        return getColor();
    }

    /**
     * Returns the persisted and displayed mode name. Enum implementations inherit their enum name;
     * non-enum implementations should return a stable value across saves and releases.
     *
     * @return stable mode name
     */
    default String getName() {
        if (this instanceof Enum<?> mode) {
            return mode.name();
        }
        return toString();
    }
}