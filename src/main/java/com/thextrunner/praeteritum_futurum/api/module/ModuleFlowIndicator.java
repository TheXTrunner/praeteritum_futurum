package com.thextrunner.praeteritum_futurum.api.module;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Describes a visual item-flow, module-effect, or signal connection between a module and one of its neighboring grid
 * slots. The indicator is a UI hint only; it does not change module behavior.
 *
 * @param gridDirection neighboring grid slot relative to the module providing the indicator
 * @param flowDirection item-flow direction, or {@link FlowDirection#NONE} for a link
 * @param shape visual treatment used by the shared renderer
 * @param color ARGB tint used by the renderer
 * @param linkIconTexture optional texture for an undirected effect or signal link; {@code null} uses the default marker
 */
public record ModuleFlowIndicator(
        GridDirection gridDirection, FlowDirection flowDirection, Shape shape, int color,
        @Nullable ResourceLocation linkIconTexture) {
    /** Creates a directional or undirected indicator without a custom link icon.
     *
     * @param gridDirection neighboring grid direction
     * @param flowDirection flow direction relative to the providing module
     * @param shape visual treatment
     * @param color ARGB tint used by the renderer
     */
    public ModuleFlowIndicator(GridDirection gridDirection, FlowDirection flowDirection, Shape shape, int color) {
        this(gridDirection, flowDirection, shape, color, null);
    }

    /** Validates required fields and restricts custom textures to undirected link shapes.
     *
     * @param gridDirection neighboring grid direction
     * @param flowDirection flow direction relative to the providing module
     * @param shape visual treatment
     * @param color ARGB tint used by the renderer
     * @param linkIconTexture optional custom link texture
     * @throws NullPointerException if a required direction or shape is {@code null}
     * @throws IllegalArgumentException if a custom icon is used for a directional or non-link shape
     */
    public ModuleFlowIndicator {
        Objects.requireNonNull(gridDirection);
        Objects.requireNonNull(flowDirection);
        Objects.requireNonNull(shape);
        if (linkIconTexture != null
                && (flowDirection != FlowDirection.NONE
                || (shape != Shape.EFFECT_LINK
                && shape != Shape.FILTER_LINK
                && shape != Shape.SIGNAL_LINK))) {
            throw new IllegalArgumentException("Link icon textures are only supported for undirected link indicators");
        }
    }

    /** Direction of the connection relative to the module that provides the indicator. */
    public enum FlowDirection {
        /** The connection points from the neighboring slot toward this module. */
        INTO_MODULE,
        /** The connection points from this module toward the neighboring slot. */
        OUT_OF_MODULE,
        /** The connection is an undirected effect or signal link. */
        NONE
    }

    /** Visual style used to distinguish item movement from module effects and redstone links. */
    public enum Shape {
        /** A directional arrow marker. */
        ARROW,
        /** A directional chevron marker. */
        CHEVRON,
        /** Two opposing directional arrows. */
        DOUBLE_ARROW,
        /** A centered, dark-outlined marker spanning the shared slot edge, showing that this module affects its neighbor. */
        EFFECT_LINK,
        /** A segmented, dark-outlined effect marker for Filter Module connections. */
        FILTER_LINK,
        /** A short, dark-outlined link along the shared slot border for a non-directional redstone connection. */
        SIGNAL_LINK
    }
}