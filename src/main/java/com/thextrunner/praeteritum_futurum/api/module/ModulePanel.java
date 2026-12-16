package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Server-safe inline module panel definition used by {@link IModulePanelProvider}.
 * <p>
 * Panel coordinates and slot coordinates are relative to the Machine Framework GUI origin.
 * Panel state is transient per-menu presentation state: the host sends changes to the server
 * for validation, but does not persist the state on the module or broadcast it to other menus.
 */
public interface ModulePanel {
    /** @return the stable ID shared with this panel's client view registration */
    ResourceLocation getId();

    /** @return the panel rectangle, in pixels relative to the machine GUI's top-left corner */
    Bounds getBounds();

    /** @return the initial transient state used when this panel opens */
    default int getInitialState() {
        return 0;
    }

    /** @param state transient state to validate
     *  @return whether the state is supported by this panel
     */
    default boolean isValidState(int state) {
        return state == getInitialState();
    }

    /**
     * Declares this panel's menu slots when a Machine Info menu is constructed. The method is
     * called on both logical sides, so return the same slot IDs, count, order, and layout on each.
     * Handlers may use the context dynamically because a module can be installed after the menu opens.
     *
     * @param context framework services for the menu being created
     * @return the panel's menu slot declarations
     */
    default List<SlotDefinition> createMenuSlots(MenuContext context) {
        return List.of();
    }

    /**
     * Returns whether a declared panel slot should be interactive in the specified transient
     * state. The framework still applies its menu and machine permission checks.
     *
     * @param panelSlot panel-local slot ID
     * @param state current transient panel state
     * @return whether the slot should be active
     */
    default boolean isMenuSlotActive(int panelSlot, int state) {
        return false;
    }

    /**
     * A panel rectangle in GUI pixels relative to the Machine Framework screen origin.
     *
     * @param x panel-relative left coordinate
     * @param y panel-relative top coordinate
     * @param width panel width in pixels
     * @param height panel height in pixels
     */
    record Bounds(int x, int y, int width, int height) {
        /**
         * Tests a screen-coordinate pointer against this rectangle.
         *
         * @param mouseX pointer x coordinate in screen pixels
         * @param mouseY pointer y coordinate in screen pixels
         * @param leftPos machine GUI left coordinate
         * @param topPos machine GUI top coordinate
         * @return whether the pointer is inside this rectangle
         */
        public boolean contains(double mouseX, double mouseY, int leftPos, int topPos) {
            int panelX = leftPos + x;
            int panelY = topPos + y;
            return mouseX >= panelX && mouseX < panelX + width
                    && mouseY >= panelY && mouseY < panelY + height;
        }

    }

    /**
     * A real menu slot owned by this panel. {@code panelSlot} must be unique within the panel;
     * {@code handlerSlot} indexes {@code itemHandler}; {@code x} and {@code y} are GUI-relative
     * pixel coordinates. Keep the definition and slot order stable across client and server.
     *
     * @param panelSlot panel-local slot ID
     * @param itemHandler item handler backing this menu slot
     * @param handlerSlot index within {@code itemHandler}
     * @param x GUI-relative left coordinate in pixels
     * @param y GUI-relative top coordinate in pixels
     */
    record SlotDefinition(int panelSlot, IItemHandler itemHandler, int handlerSlot, int x, int y) {
    }

    /**
     * Focused framework services available while creating and servicing panel-owned menu slots.
     * This deliberately does not expose the machine block entity or concrete menu implementation.
     */
    interface MenuContext {
        /** @return the player who opened this Machine Info menu */
        Player player();

        /** @return registry access for reading and writing registry-aware module data */
        HolderLookup.Provider registries();

        /** @return the selected module slot, or a negative value when none is active */
        int getActiveModuleSlot();

        /** @return the selected module stack, or an empty stack when none is active */
        ItemStack getActiveModuleStack();

        /**
         * @param moduleSlot module grid slot containing the panel provider
         * @param panelSlot panel-local slot ID
         * @return whether the panel slot is active for the current panel state
         */
        boolean isModulePanelSlotActive(int moduleSlot, int panelSlot);

        /** @return whether the current player may edit machine configuration */
        boolean canEditConfiguration();

        /**
         * Returns the machine-shared handler for a persistent module-owned inventory. The loader
         * restores the handler from the module stack; the saver writes its changes back. Menus for
         * the same machine and module slot share this handler to avoid independent snapshots.
         *
         * @param moduleSlot module grid slot containing the inventory owner
         * @param moduleStack owning module stack
         * @param slotCount number of inventory slots
         * @param loader restores the handler contents from an item stack
         * @param saver saves handler changes to an item stack
         * @return the shared persistent item handler
         */
        ItemStackHandler getOrCreateModuleInventoryHandler(int moduleSlot, ItemStack moduleStack, int slotCount,
                                                          Function<ItemStack, ItemStackHandler> loader,
                                                          BiConsumer<ItemStack, ItemStackHandler> saver);
    }
}