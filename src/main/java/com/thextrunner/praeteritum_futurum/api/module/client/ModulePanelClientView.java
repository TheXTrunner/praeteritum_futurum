package com.thextrunner.praeteritum_futurum.api.module.client;

import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Client-side rendering and input behavior for a common module-panel definition. Register the
 * view on the client with the same panel ID used by the common-side definition.
 */
public interface ModulePanelClientView {
    /**
     * Renders the active panel for the current frame.
     *
     * @param context render context with drawing graphics available
     */
    void render(Context context);

    /**
     * Handles a click before the host routes it to menu slots or other screen controls.
     * Return {@code true} to consume the click; return {@code false} to let the host continue
     * its normal routing, including interactive panel menu slots.
     *
     * @param context pointer and panel context; its graphics value is {@code null}
     * @return whether the panel consumed the click
     */
    boolean mouseClicked(Context context);

    /**
     * Handles pointer movement while a mouse button is held. The host calls this before routing
     * the drag to container slots.
     *
     * @param context current pointer and panel context; its graphics value is {@code null}
     * @return whether the panel handled the drag
     */
    default boolean mouseDragged(Context context) {
        return false;
    }

    /**
     * Handles release of a mouse button after a panel interaction.
     *
     * @param context current pointer and panel context; its graphics value is {@code null}
     * @return whether the panel handled the release
     */
    default boolean mouseReleased(Context context) {
        return false;
    }

    /**
     * Determines whether the host may show its normal tooltip for a panel-owned menu slot.
     *
     * @param context current pointer and panel context; its graphics value is {@code null}
     * @param panelSlot panel-local slot ID
     * @return whether the host may show the normal menu slot tooltip
     */
    default boolean allowsMenuSlotTooltip(Context context, int panelSlot) {
        return false;
    }

    /**
     * Supplies tooltip lines for the panel at the current pointer position.
     *
     * @param context current pointer and panel context; its graphics value is {@code null}
     * @return panel-specific tooltip lines, or an empty list
     */
    default List<Component> getTooltip(Context context) {
        return List.of();
    }

    /** Maps a panel-local slot ID to its slot in the host menu. */
    @FunctionalInterface
    interface MenuSlotLookup {
        /**
         * Resolves the host menu slot for a panel-local slot ID.
         *
         * @param panelSlot panel-local slot ID
         * @return the associated host menu slot
         */
        @NotNull Slot get(int panelSlot);
    }

    /**
     * Client-only data and callbacks for one panel render, click, or tooltip query. Rendering
     * receives non-null graphics; input and tooltip queries receive {@code null} graphics. The
     * context exposes the carried stack, machine position, panel slots, and host actions without
     * exposing MachineInfoMenu or MachineFrameworkBlockEntity.
     *
     * @param graphics current drawing context, or {@code null} for input/tooltip queries
     * @param font UI font
     * @param minecraft client instance, or {@code null} when unavailable
     * @param machinePos machine world position
     * @param carriedStack current menu carried stack
     * @param menuSlotLookup maps a panel-local slot ID to a host menu slot
     * @param panel active panel definition
     * @param moduleStack active module stack
     * @param moduleSlot active module grid slot
     * @param state active transient panel state
     * @param leftPos machine GUI left coordinate
     * @param topPos machine GUI top coordinate
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param button mouse button, or {@code -1} when not handling a button event
     * @param hoveredSlot menu slot currently under the pointer, if any
     * @param menuSlotRenderer renders an ordinary host menu slot
     * @param stateSetter requests a transient state change through the host
     * @param closeAction closes the panel through the host
     */
    record Context(@Nullable GuiGraphics graphics, Font font, @Nullable Minecraft minecraft,
                   BlockPos machinePos, ItemStack carriedStack, MenuSlotLookup menuSlotLookup,
                   ModulePanel panel, ItemStack moduleStack, int moduleSlot, int state,
                   int leftPos, int topPos, double mouseX, double mouseY, int button,
                   @Nullable Slot hoveredSlot, Consumer<Slot> menuSlotRenderer,
                   IntConsumer stateSetter, Runnable closeAction) {
        /** Returns the panel's absolute left coordinate on screen.
         *
         * @return screen x coordinate of the panel's left edge
         */
        public int panelX() {
            return leftPos + panel.getBounds().x();
        }

        /** Returns the panel's absolute top coordinate on screen.
         *
         * @return screen y coordinate of the panel's top edge
         */
        public int panelY() {
            return topPos + panel.getBounds().y();
        }

        /** Requests a transient panel-state change; the host sends it to the server for validation.
         *
         * @param state requested transient panel state
         */
        public void setState(int state) {
            stateSetter.accept(state);
        }

        /** Closes the panel and returns to the module's connection overlay. */
        public void close() {
            closeAction.run();
        }

        /** Draws the host's normal rendering for a panel-owned menu slot.
         *
         * @param slot panel menu slot to render
         */
        public void renderMenuSlot(Slot slot) {
            menuSlotRenderer.accept(slot);
        }

        /** Resolves a panel-local slot ID to its host menu slot.
         *
         * @param panelSlot panel-local slot ID
         * @return associated host menu slot
         */
        public Slot getMenuSlot(int panelSlot) {
            return menuSlotLookup.get(panelSlot);
        }
    }
}