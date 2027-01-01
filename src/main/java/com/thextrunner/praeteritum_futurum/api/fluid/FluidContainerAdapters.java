package com.thextrunner.praeteritum_futurum.api.fluid;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.concurrent.ConcurrentSkipListMap;

/**
 * Shared lookup for item fluid containers. NeoForge item capabilities take precedence; adapters cover
 * containers that cannot expose {@link IFluidHandlerItem} directly.
 */
public final class FluidContainerAdapters {
    private static final ConcurrentSkipListMap<ResourceLocation, IFluidContainerAdapter> ADAPTERS =
            new ConcurrentSkipListMap<>(Comparator.comparing(ResourceLocation::toString));

    /** Prevents instances of this static fluid-container adapter registry. */
    private FluidContainerAdapters() {
    }

    /** Registers an adapter under a stable, globally unique identifier.
     *
     * @param id unique identifier used to order and identify this fallback adapter
     * @param adapter implementation that creates handlers for supported containers
     * @throws IllegalArgumentException if either argument is {@code null} or the identifier is already registered
     */
    public static void register(ResourceLocation id, IFluidContainerAdapter adapter) {
        if (id == null || adapter == null) throw new IllegalArgumentException("Adapter id and implementation are required");
        if (ADAPTERS.putIfAbsent(id, adapter) != null) {
            throw new IllegalArgumentException("Fluid container adapter already registered: " + id);
        }
    }

    /**
     * Returns a handler for a defensive one-item copy. Capability-backed containers are checked first;
     * registered adapters are only asked when the standard capability is unavailable. Fallback adapters
     * are checked in lexical order by their full resource ID, so the first matching ID wins consistently.
     *
     * @param container item stack to inspect
     * @return a handler for a copied single container, or {@code null} when no handler supports it
     */
    @Nullable
    public static IFluidHandlerItem getHandler(ItemStack container) {
        if (container.isEmpty()) return null;

        ItemStack singleContainer = container.copyWithCount(1);
        IFluidHandlerItem capability = singleContainer.getCapability(Capabilities.FluidHandler.ITEM);
        if (capability != null) return capability;

        for (IFluidContainerAdapter adapter : ADAPTERS.values()) {
            IFluidHandlerItem handler = adapter.createHandler(singleContainer.copy());
            if (handler != null) return handler;
        }
        return null;
    }

    /** Returns the first non-empty fluid sample exposed by a container, without changing the caller's stack.
     *
     * @param container item stack to inspect
     * @return a copy of the first exposed fluid, or {@link FluidStack#EMPTY} when none is present
     */
    public static FluidStack getFirstFluid(ItemStack container) {
        IFluidHandlerItem handler = getHandler(container);
        if (handler == null) return FluidStack.EMPTY;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (!fluid.isEmpty()) return fluid.copy();
        }
        return FluidStack.EMPTY;
    }
}