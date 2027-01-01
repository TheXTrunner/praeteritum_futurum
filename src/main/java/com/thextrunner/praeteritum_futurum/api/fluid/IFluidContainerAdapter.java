package com.thextrunner.praeteritum_futurum.api.fluid;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import org.jetbrains.annotations.Nullable;

/**
 * Creates a fluid handler for an item container that does not expose NeoForge's item fluid capability.
 * <p>
 * The supplied stack is a one-item copy and may be mutated by the returned handler. Return {@code null}
 * when this adapter does not support the item.
 */
@FunctionalInterface
public interface IFluidContainerAdapter {
    /** Creates a handler when this adapter recognizes the supplied container.
     *
     * @param container defensive one-item copy of the item stack being inspected
     * @return handler for the supported container, or {@code null} when it is unsupported
     */
    @Nullable
    IFluidHandlerItem createHandler(ItemStack container);
}