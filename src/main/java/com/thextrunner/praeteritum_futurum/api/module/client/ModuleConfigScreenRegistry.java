package com.thextrunner.praeteritum_futurum.api.module.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Client-side registry for configuration screens declared by modules through
 * {@link com.thextrunner.praeteritum_futurum.api.module.ICustomScreenProvider}.
 */
@OnlyIn(Dist.CLIENT)
public final class ModuleConfigScreenRegistry {
    private static final Map<ResourceLocation, ScreenFactory> FACTORIES = new HashMap<>();

    /** Prevents construction of this static client screen registry. */
    private ModuleConfigScreenRegistry() {
    }

    /**
     * Registers a client factory for a module-declared screen ID.
     * Registration is client-only and duplicate IDs are rejected to avoid nondeterministic screen ownership.
     *
     * @param id stable ID returned by the module's screen-provider contract
     * @param factory factory that creates the screen for the supplied menu and player inventory
     * @throws IllegalArgumentException if the ID is already registered
     */
    public static void register(ResourceLocation id, ScreenFactory factory) {
        if (FACTORIES.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(factory)) != null) {
            throw new IllegalArgumentException("Duplicate module config screen ID: " + id);
        }
    }

    /**
     * Creates the screen registered for an ID, or uses the supplied shared-screen fallback.
     * The returned screen must be bound to the supplied menu type.
     *
     * @param id stable screen ID declared by the module
     * @param menu menu instance created for this configuration session
     * @param playerInventory inventory displayed by the screen
     * @param title screen title
     * @param fallback factory used when no module-specific screen is registered
     * @return the registered screen, or the fallback screen if the ID is unknown
     */
    public static AbstractContainerScreen<?> createScreen(ResourceLocation id, AbstractContainerMenu menu,
                                                          Inventory playerInventory, Component title,
                                                          Supplier<? extends AbstractContainerScreen<?>> fallback) {
        ScreenFactory factory = FACTORIES.get(id);
        return factory == null
                ? fallback.get()
                : factory.create(menu, playerInventory, title);
    }

    /** Creates a module configuration screen from the menu and title supplied by the host. */
    @FunctionalInterface
    public interface ScreenFactory {
        /** Creates the client screen for the supplied module-config menu.
         *
         * @param menu module configuration menu
         * @param playerInventory inventory displayed by the screen
         * @param title screen title
         * @return screen bound to the supplied menu
         */
        AbstractContainerScreen<?> create(@NotNull AbstractContainerMenu menu,
                                          @NotNull Inventory playerInventory,
                                          @NotNull Component title);
    }
}