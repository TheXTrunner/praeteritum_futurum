package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.api.module.IItemHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.IModuleOverviewTooltip;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.module.ui.ModuleOverlayGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared base for module items installed in the Machine Framework grid.
 * <p>
 * Provides common overlay and click handling, adjacent-module discovery, direction
 * configuration hooks, stack data helpers, and optional redstone run control. Subclasses
 * can override only the behaviors they need; processing and logistics modules build on
 * this class to provide their own runtime conventions.
 */
public abstract class BaseModuleItem extends Item implements IItemHandlerModule, IModuleTickHandler,
        IModuleSettingProvider, IModuleOverviewTooltip, IModuleFamily, IModuleInventoryAccess {
    /**
     * Creates a module item with shared overlay, inventory, and lifecycle hooks. Grid-specific
     * configuration is provided by {@link GridModuleBase}.
     *
     * @param properties item properties used to construct this module
     */
    public BaseModuleItem(Properties properties) {
        super(properties);
    }

    /**
     * Returns this module's semantic family, independent of the implementation base class it uses.
     */
    @Override
    @Nullable
    public ModuleFamily getModuleFamily() {
        return null;
    }

    /**
     * Stores the slot index during overlay rendering so border-aware button rendering works.
     * Set by the overlay renderer (e.g., MachineInfoScreen) before calling renderCustomOverlay.
     */
    private int overlaySlotIndex = -1;
    private MachineGridLayout overlayGridLayout = MachineGridLayout.MACHINE_FRAMEWORK;

    private static final String REDSTONE_CONTROL_SOURCES_KEY = "RedstoneControlSources";
    /** Stable setting ID used to expose this module's redstone-control mode. */
    public static final ResourceLocation REDSTONE_CONTROL_MODE_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "redstone_control_mode");
    private final ModuleSetting<Integer> redstoneControlModeSetting = new ModuleSetting<>(
            REDSTONE_CONTROL_MODE_SETTING_ID, Codec.INT,
            (stack, context) -> getRedstoneControlMode(stack).getId(),
            (stack, modeId, context) -> isRedstoneControlModeIdSupported(modeId),
            (stack, modeId, context) -> setRedstoneControlMode(stack, RedstoneControlMode.fromId(modeId)));

    /**
     * Returns the slot index for overlay rendering. Set by the overlay renderer before custom
     * controls are drawn or handled, and reset when that overlay is no longer active.
     *
     * @return the active module-grid slot, or {@code -1} when no overlay slot is set
     */
    protected int getOverlaySlotIndex() {
        return overlaySlotIndex;
    }

    /**
     * Sets the slot index for overlay rendering. Called by the overlay renderer before invoking
     * module-specific overlay methods.
     *
     * @param index active module-grid slot, or {@code -1} when clearing the overlay context
     */
    public void setOverlaySlotIndex(int index) {
        this.overlaySlotIndex = index;
    }

    /** Sets the layout used to render direction controls in the module overlay.
     *
     * @param gridRows number of rows in the active machine grid
     */
    public void setOverlayGridRows(int gridRows) {
        this.overlayGridLayout = MachineGridLayout.forRows(gridRows);
    }

    /** Sets the machine grid layout used by overlay direction controls.
     *
     * @param gridLayout active grid layout, or {@code null} to use the standard layout
     */
    public void setOverlayGridLayout(MachineGridLayout gridLayout) {
        this.overlayGridLayout = gridLayout == null ? MachineGridLayout.MACHINE_FRAMEWORK : gridLayout;
    }

    /**
     * Tests whether a point is inside this module's interactive overlay.
     * The default bounds cover the center slot; subclasses should expand them for controls they render.
     * Coordinates are absolute GUI screen coordinates, matching the slot position arguments.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX absolute x coordinate of the module slot
     * @param slotY absolute y coordinate of the module slot
     * @return whether the pointer is inside the module's interactive overlay
     */
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16);
    }

    /**
     * Shared hit test for overlay controls, including common buttons even when a subclass
     * supplies its own overlay bounds.
     * Coordinates are absolute GUI screen coordinates.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX absolute x coordinate of the module slot
     * @param slotY absolute y coordinate of the module slot
     * @return whether the pointer hits the module overlay or a shared control
     */
    public boolean isPointInOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isInsideOverlay(mouseX, mouseY, slotX, slotY)
                || isRedstoneControlButton(mouseX, mouseY, slotX, slotY);
    }

    /**
     * Tests whether the pointer should suppress an underlying item tooltip while over this overlay.
     * The default uses the same bounds as overlay interaction; modules may allow a small visual-edge
     * tolerance without widening their clickable area.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX absolute x coordinate of the module slot
     * @param slotY absolute y coordinate of the module slot
     * @return whether the underlying item tooltip should be suppressed
     */
    public boolean isPointInOverlayForTooltip(double mouseX, double mouseY, int slotX, int slotY) {
        return isPointInOverlay(mouseX, mouseY, slotX, slotY);
    }

    /**
     * Tests a point against a half-open rectangle, matching the GUI's rendered bounds.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param x rectangle's left coordinate
     * @param y rectangle's top coordinate
     * @param width rectangle width
     * @param height rectangle height
     * @return whether the point is within the rectangle, including its top and left edges only
     */
    protected static boolean isWithinBounds(double mouseX, double mouseY, int x, int y, int width, int height) {
        return ModuleOverlayGeometry.contains(mouseX, mouseY, x, y, width, height);
    }

    /**
     * Returns whether any part of an inventory slot is covered by this module's interactive
     * overlay. Covered slots can then be hidden and prevented from receiving underlying clicks.
     * Use the same coordinate origin for the overlay and target positions; screen code may pass
     * absolute screen coordinates or menu-relative coordinates as long as both use the same space.
     *
     * @param overlayX x coordinate of the configuring module slot
     * @param overlayY y coordinate of the configuring module slot
     * @param targetSlotX x coordinate of the inventory slot being tested
     * @param targetSlotY y coordinate of the inventory slot being tested
     * @return whether the overlay covers at least one pixel of the target slot
     */
    public boolean doesOverlayCoverSlot(int overlayX, int overlayY, int targetSlotX, int targetSlotY) {
        for (int x = targetSlotX; x < targetSlotX + 16; x++) {
            for (int y = targetSlotY; y < targetSlotY + 16; y++) {
                if (isPointInOverlay(x, y, overlayX, overlayY)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Returns whether configuration is rendered inline over the machine grid.
     * The default is {@code false}; such modules use a separate configuration menu.
     *
     * @return {@code true} when this module uses the machine screen's inline overlay
     */
    public boolean opensInlineOverlay() {
        return false; // Default modules open separate container menus via IConfigurableModule
    }

    /**
     * Handles a click on this module's inline overlay.
     * Subclasses override this to apply client-side UI feedback and send the corresponding server update.
     * Pointer and slot coordinates are absolute GUI screen coordinates. Server-side changes must be
     * validated through an appropriate serverbound action or setting handler.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX absolute x coordinate of the module slot
     * @param slotY absolute y coordinate of the module slot
     * @param stack currently installed module stack
     * @param blockEntity machine whose screen is being configured
     * @param slotIndex module-grid slot containing this module
     * @param minecraft client instance used for client-side feedback or screen actions
     */
    @SuppressWarnings("unused")
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
        // Default implementation does nothing
    }

    /**
     * Returns the tooltip for an inline module-configuration control under the cursor.
     * Pointer and slot coordinates are absolute GUI screen coordinates.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX absolute x coordinate of the module slot
     * @param slotY absolute y coordinate of the module slot
     * @param stack currently installed module stack
     * @param blockEntity machine whose screen is being configured
     * @param slotIndex module-grid slot containing this module
     * @return tooltip lines for the hovered control, or an empty list
     */
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (isRedstoneControlButton(mouseX, mouseY, slotX, slotY)) {
            return getRedstoneControlTooltip(stack);
        }
        if (isCloseButton(mouseX, mouseY, slotX, slotY)) {
            return List.of(Component.translatable("tooltip.praeteritum_futurum.close_configuration")
                    .withStyle(ChatFormatting.RED));
        }
        return List.of();
    }

    /**
     * Returns a concise summary of this module's saved configuration for the machine overview tooltip.
     * Every concrete module chooses which saved settings, if any, are useful to show.
     *
     * @param stack installed module stack
     * @return configuration lines, or an empty list when this module has no useful summary
     */
    @Override
    public abstract List<Component> getMachineOverviewTooltip(ItemStack stack);

    /** Checks whether the module has any configured grid link, I/O face, or non-empty config slot.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module, when available
     * @param slotIndex module-grid slot containing this module
     * @return whether the machine overview should mark this module as configured
     */
    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        for (GridDirection direction : GridDirection.VALUES) {
            if (isDirectionConfigured(stack, direction)) {
                return true;
            }
        }
        if (getFaceModes(stack).values().stream().anyMatch(mode -> mode != IoModuleItem.FaceMode.DISABLED)) {
            return true;
        }
        return this instanceof GridModuleBase gridModule && gridModule.hasConfigSlot()
                && blockEntity != null && blockEntity.getLevel() != null
                && !gridModule.getConfigSlotItem(stack, blockEntity.getLevel().registryAccess()).isEmpty();
    }

    /**
     * Returns whether this configurable module has saved item data to show in its standalone tooltip.
     * Modules can override this when empty or runtime-only custom data should not count as configuration.
     *
     * @param stack module item stack being inspected
     * @param context tooltip context provided by the item renderer
     * @return whether the stack should display the configured status marker
     */
    protected boolean hasItemTooltipConfiguration(ItemStack stack, Item.TooltipContext context) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (!stack.is(ModTags.Items.CONFIGURABLE_MODULES) || customData == null) return false;
        CompoundTag savedData = customData.copyTag();
        savedData.remove(com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents.EVENT_COUNT_KEY);
        return !savedData.isEmpty();
    }

    /** Adds the configured marker when saved module settings contain meaningful configuration.
     *
     * @param stack module stack whose saved data is inspected
     * @param context item tooltip context
     * @param tooltipComponents tooltip lines to append to
     * @param tooltipFlag tooltip display flags
     */
    @Override
    public void appendHoverText(@NotNull ItemStack stack, Item.@NotNull TooltipContext context,
                                @NotNull List<Component> tooltipComponents,
                                @NotNull net.minecraft.world.item.TooltipFlag tooltipFlag) {
        if (hasItemTooltipConfiguration(stack, context)) {
            tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.configured")
                    .withStyle(ChatFormatting.GRAY));
        }
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }

    /**
     * Kept as an empty summary for subclasses that previously delegated their overview tooltip here.
     * Connection indicators already show configured directions in the machine overview.
     *
     * @param stack installed module stack
     * @return no generic direction summary
     */
    protected List<Component> getConfiguredDirectionSummary(ItemStack stack) {
        return List.of();
    }

    /**
     * Creates a tooltip line with a gray label and colored value.
     *
     * @param labelKey translation key for the label
     * @param value value component to append
     * @param color RGB value color
     * @return formatted tooltip component
     */
    protected static Component tooltipValue(String labelKey, Component value, int color) {
        return Component.translatable(labelKey).withStyle(ChatFormatting.GRAY)
                .append(value.copy().withStyle(style ->
                        style.withColor(TextColor.fromRgb(color & 0xFFFFFF))));
    }

    /**
     * Creates a gold-styled tooltip hint from a translation key.
     *
     * @param translationKey hint translation key
     * @return formatted hint component
     */
    protected static Component tooltipHint(String translationKey) {
        return Component.translatable(translationKey).withStyle(ChatFormatting.GOLD);
    }

    /**
     * Creates the localized name for an internal module-grid direction.
     *
     * @param direction module-grid direction
     * @return translated direction component
     */
    protected static Component gridDirectionName(GridDirection direction) {
        return Component.translatable("tooltip.praeteritum_futurum.direction.grid." +
                direction.name().toLowerCase(Locale.ROOT));
    }

    /**
     * Creates the localized name for a world-facing relative side.
     *
     * @param side world-facing relative side
     * @return translated side component
     */
    protected static Component relativeSideName(RelativeSide side) {
        return Component.translatable("tooltip.praeteritum_futurum.direction.side." +
                side.name().toLowerCase(Locale.ROOT));
    }

    /**
     * Returns whether the player is holding the shift key during a GUI interaction.
     * Used by {@link #handleCustomClick} implementations to detect reverse mode cycling.
     * <p>
     * This wraps {@code Screen.hasShiftDown()} so all modules use the same reliable
     * GUI-context shift detection instead of {@code player.isShiftKeyDown()}, which
     * doesn't reflect keyboard state during mouse events in GUI screens.
     * </p>
     *
     * @return whether Shift is held during the current client GUI interaction
     */
    @SuppressWarnings("unused")
    public boolean isShiftHeld() {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }

    /**
     * Tests whether a GUI pointer is on the standard close button above the center slot.
     * Pointer and slot coordinates must use the same GUI coordinate space.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @return whether the pointer is inside the close button
     */
    public boolean isCloseButton(double mouseX, double mouseY, int slotX, int slotY) {
        return isWithinBounds(mouseX, mouseY, slotX - 18, slotY - 18, 16, 16);
    }

    /**
     * Tests whether a GUI pointer is on the shared redstone-control button.
     * Pointer and slot coordinates must use the same GUI coordinate space.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @return whether this module supports redstone control and the pointer hits its button
     */
    public boolean isRedstoneControlButton(double mouseX, double mouseY, int slotX, int slotY) {
        return supportsRedstoneControl()
                && isWithinBounds(mouseX, mouseY, slotX + 18, slotY + 18, 16, 16);
    }

    /**
     * Renders the shared redstone-control button and its current status indicator.
     * Slot coordinates must use the same GUI coordinate space as {@code graphics}.
     *
     * @param graphics GUI graphics context
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param stack module stack whose control mode is rendered
     * @param blockEntity machine providing redstone input and module signals
     * @param slotIndex module-grid slot containing this module
     */
    public void renderRedstoneControlButton(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                            MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (!supportsRedstoneControl()) return;

        RedstoneControlMode mode = getRedstoneControlMode(stack);
        int x = slotX + 18;
        int y = slotY + 18;
        boolean enabled = mode != RedstoneControlMode.IGNORE;
        boolean controlAllowsRun = enabled
                && mode.allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
        int faceColor = !enabled ? 0xFF666666
                : mode == RedstoneControlMode.PULSE ? 0xFFFFB6B6
                : controlAllowsRun ? 0xFFFF5555 : 0xFF180808;
        int highlightColor = !enabled ? 0xFF999999
                : mode == RedstoneControlMode.PULSE ? 0xFFFFE0E0
                : controlAllowsRun ? 0xFFFFAAAA : 0xFF301010;
        int shadowColor = !enabled ? 0xFF444444
                : mode == RedstoneControlMode.PULSE ? 0xFFE08080
                : controlAllowsRun ? 0xFFCC2020 : 0xFF100505;

        graphics.fill(x, y, x + 15, y + 15, faceColor);
        graphics.fill(x, y, x + 15, y + 1, highlightColor);
        graphics.fill(x, y, x + 1, y + 15, highlightColor);
        graphics.fill(x, y + 15, x + 16, y + 16, shadowColor);
        graphics.fill(x + 15, y, x + 16, y + 16, shadowColor);

        Item icon = enabled ? Items.REDSTONE : Items.GUNPOWDER;
        graphics.renderItem(new ItemStack(icon), x, y);
        renderRedstoneSignalIndicator(graphics, slotX, slotY, stack, blockEntity, slotIndex);
    }

    /**
     * Returns whether the redstone status dot should be shown for this module stack.
     *
     * @param stack module stack whose control mode is checked
     * @return whether the module uses a visible redstone-control mode
     */
    public boolean shouldRenderRedstoneSignalIndicator(ItemStack stack) {
        return supportsRedstoneControl()
                && getRedstoneControlMode(stack) != RedstoneControlMode.IGNORE;
    }

    /**
     * Returns whether the redstone status indicator should appear active for this module.
     *
     * @param stack module stack whose control state is checked
     * @param blockEntity machine providing redstone input and module signals
     * @param slotIndex module-grid slot containing this module
     * @return whether the module's current control condition is active
     */
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return getRedstoneControlSignal(stack, blockEntity, slotIndex) > 0;
    }

    /**
     * Renders a small status dot showing the module's current redstone status.
     *
     * @param graphics GUI graphics context
     * @param slotX x coordinate of the module slot in the GUI graphics coordinate space
     * @param slotY y coordinate of the module slot in the GUI graphics coordinate space
     * @param stack module stack whose control state is rendered
     * @param blockEntity machine providing redstone input and module signals
     * @param slotIndex module-grid slot containing this module
     */
    public void renderRedstoneSignalIndicator(GuiGraphics graphics, int slotX, int slotY,
                                              ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        if (!shouldRenderRedstoneSignalIndicator(stack)) return;

        boolean active = isRedstoneControlIndicatorActive(stack, blockEntity, slotIndex);
        int x = slotX + 10;
        int y = slotY + 1;
        int outlineColor = 0xFF171717;
        int indicatorColor = active ? 0xFF55EE55 : 0xFF555555;

        graphics.fill(x + 2, y, x + 3, y + 1, outlineColor);
        graphics.fill(x + 1, y + 1, x + 4, y + 2, outlineColor);
        graphics.fill(x, y + 2, x + 5, y + 3, outlineColor);
        graphics.fill(x + 1, y + 3, x + 4, y + 4, outlineColor);
        graphics.fill(x + 2, y + 4, x + 3, y + 5, outlineColor);

        graphics.fill(x + 2, y + 1, x + 3, y + 2, indicatorColor);
        graphics.fill(x + 1, y + 2, x + 4, y + 3, indicatorColor);
        graphics.fill(x + 2, y + 3, x + 3, y + 4, indicatorColor);
    }

    /**
     * Builds the shared tooltip for this module's redstone-control button.
     *
     * @param stack module stack whose control mode is described
     * @return tooltip lines describing the current control mode and source behavior
     */
    public List<Component> getRedstoneControlTooltip(ItemStack stack) {
        RedstoneControlMode mode = getRedstoneControlMode(stack);
        ChatFormatting color = switch (mode) {
            case IGNORE -> ChatFormatting.YELLOW;
            case HIGH -> ChatFormatting.GREEN;
            case LOW -> ChatFormatting.RED;
            case PULSE -> ChatFormatting.LIGHT_PURPLE;
        };
        List<Component> tooltip = new java.util.ArrayList<>(List.of(
                Component.translatable("tooltip.praeteritum_futurum.redstone_control.title")
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("tooltip.praeteritum_futurum.redstone_control.mode." +
                        mode.name().toLowerCase(Locale.ROOT)).withStyle(color),
                Component.translatable(mode == RedstoneControlMode.PULSE
                                ? "tooltip.praeteritum_futurum.redstone_control.pulse_description"
                                : "tooltip.praeteritum_futurum.redstone_control.signal_description")
                        .withStyle(ChatFormatting.GRAY),
                tooltipHint("tooltip.praeteritum_futurum.cycle_hint")
        ));
        if (supportsRedstoneControlSourceSelection()) {
            tooltip.add(Component.translatable("tooltip.praeteritum_futurum.redstone_control.source_hint")
                    .withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }


    /**
     * Controls whether the module's slot item should be hidden in the machine screen.
     * When {@code true}, the machine screen skips rendering the item in the slot,
     * allowing the module's overlay to fully cover the slot without the item showing through.
     * <p>
     * The default implementation returns {@code false}, meaning the item is rendered normally.
     * </p>
     * <p>
     * Example: JukeboxModuleItem returns {@code true} when a song is playing so the overlay
     * and progress bar are visible without the disc item showing through.
     * </p>
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the machine screen should hide this slot's item icon
     */
    @SuppressWarnings("unused")
    public boolean hidesSlotItemInMachineScreen(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return false;
    }

    /**
     * Renders the small overlay shown on this module's inventory slot.
     *
     * @param graphics GUI graphics context
     * @param slot module-grid slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {}

    /**
     * Renders this module's status indicators after machine connection indicators.
     * Coordinates are absolute GUI screen coordinates, matching the machine overview's overlay hooks.
     *
     * @param graphics GUI graphics context
     * @param slotX absolute x coordinate of the module slot
     * @param slotY absolute y coordinate of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    public void renderModuleStatusOverlay(
            GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
            MachineFrameworkBlockEntity blockEntity, int slotIndex) {}

    /**
     * Returns visual item-flow, module-effect, or signal connections for the machine overview screen.
     * Modules can override this to describe their configured connections without changing runtime behavior.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return indicators to draw from this module to neighboring module slots
     */
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return List.of();
    }

    /**
     * Returns whether the configuring overlay covers the target inventory slot.
     * The default hides the module's own slot and neighboring slots covered by its standard overlay.
     *
     * @param configuringSlotIndex module-grid slot whose overlay is open
     * @param targetSlotIndex module-grid slot being checked
     * @return whether the target slot should be hidden by this overlay
     */
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.MACHINE_FRAMEWORK);
    }

    /** Checks whether the module overlay covers a target slot in a grid with the supplied row count.
     *
     * @param configuringSlotIndex slot whose configuration overlay is open
     * @param targetSlotIndex slot being checked
     * @param gridRows number of rows in the machine grid
     * @return whether the target slot should be hidden
     */
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, int gridRows) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.forRows(gridRows));
    }

    /** Checks whether the module overlay covers a target slot in the supplied grid layout.
     *
     * @param configuringSlotIndex slot whose configuration overlay is open
     * @param targetSlotIndex slot being checked
     * @param gridLayout machine grid layout
     * @return whether the target slot should be hidden
     */
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, MachineGridLayout gridLayout) {
        if (gridLayout == null || !gridLayout.containsSlot(configuringSlotIndex)
                || !gridLayout.containsSlot(targetSlotIndex)) return false;

        if (targetSlotIndex == configuringSlotIndex) return true;
        for (GridDirection direction : GridDirection.VALUES) {
            if (gridLayout.getAdjacentSlotIndex(configuringSlotIndex, direction) == targetSlotIndex) return true;
        }
        int upperSlot = gridLayout.getAdjacentSlotIndex(configuringSlotIndex, GridDirection.UP);
        return upperSlot >= 0
                && gridLayout.getAdjacentSlotIndex(upperSlot, GridDirection.LEFT) == targetSlotIndex;
    }


    /**
     * Controls whether this module uses the center slot in its config overlay.
     * When {@code false}, the center slot is rendered as a dark hatch lid to indicate
     * it has no function for this module. When {@code true}, the module controls
     * how the center slot is rendered (ghost item, real inventory, custom rendering).
     * <p>
     * The default implementation returns {@code false}, meaning the center slot is
     * not used by this module.
     * </p>
     * <p>
     * Example: StonecutterModuleItem returns {@code true} for its ghost target item.
     * JukeboxModuleItem returns {@code true} for its real disc slot.
     * InventoryModuleItem returns {@code false} — the center slot does nothing.
     * </p>
     *
     * @return whether this module renders or uses its center configuration slot
     */
    @SuppressWarnings("unused")
    public boolean usesCenterSlot() {
        return false;
    }

    /**
     * Returns this module's exposed item handler for automation on a given side.
     * The default exposes no handler; modules that implement {@link IItemHandlerModule}
     * override this method to opt into IO transfers.
     * The returned handler should apply the module's own insertion/extraction rules. The framework
     * calls it for world-side IO; it does not infer a handler from the machine's internal inventory.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack
     * @param side world-facing side through which automation accesses the handler
     * @return the sided handler, or {@code null} when the module exposes no automation inventory
     */
    @SuppressWarnings("unused")
    @Override
    public @Nullable IItemHandlerModifiable getItemHandlerForSide(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side) {
        return null;
    }

    /**
     * Returns a copy of the module stack's saved CustomData, or {@code null} if none exists.
     *
     * @param stack module stack whose blueprint/configuration data is read
     * @return a detached copy of its CustomData compound, or {@code null} when absent
     */
    public CompoundTag getBlueprintData(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return null;
        return customData.copyTag();
    }

    /**
     * Renders the module-specific controls and center-slot contents in its inline overlay.
     * Slot coordinates use the GUI graphics coordinate space; the screen invokes this only while
     * the module's inline overlay is active.
     *
     * @param graphics GUI graphics context
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param font GUI font
     */
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, Font font) {}

    /** Returns whether this module implements and enables the shared redstone-control capability.
     *
     * @return whether shared redstone control is available for this module
     */
    public boolean supportsRedstoneControl() {
        return this instanceof IModuleRedstoneControl && getSupportedRedstoneControlModes().length > 0;
    }

    /**
     * Resolves a setting ID supported by this module, or returns {@code null} when it is unknown.
     * The base implementation exposes the shared redstone-control setting only for modules that opt in.
     *
     * @param id stable ID of the setting to resolve
     * @return the matching setting descriptor, or {@code null} when unsupported
     */
    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return supportsRedstoneControl() && REDSTONE_CONTROL_MODE_SETTING_ID.equals(id)
                ? redstoneControlModeSetting : null;
    }

    /** Returns the shared typed redstone-control setting descriptor.
     * It is exposed by {@link #getModuleSetting(ResourceLocation)} only when this module supports redstone control.
     *
     * @return the shared redstone-control setting descriptor
     */
    public ModuleSetting<Integer> getRedstoneControlModeSetting() {
        return redstoneControlModeSetting;
    }

    /**
     * Whether this module can independently select adjacent redstone control sources. Modules that
     * support redstone control expose source selection by default. When enabled, the shared
     * control-source setting is stored on the module stack and does not replace adjacent modules'
     * operational roles.
     *
     * @return whether the module supports per-direction signal-source selection
     */
    public boolean supportsRedstoneControlSourceSelection() {
        return this instanceof IModuleRedstoneControl capability
                && supportsRedstoneControl()
                && capability.canSelectRedstoneControlSources();
    }

    /**
     * Reads the strongest signal from enabled world-input faces and any adjacent redstone module's
     * border facing this module. The individual circuit-grid slot is intentionally not exposed.
     *
     * @param blockEntity machine providing world input and adjacent module signals
     * @param slotIndex module-grid slot containing this module
     * @return strongest signal strength clamped to the vanilla range of 0 through 15
     */
    public int getRedstoneControlSignal(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return 0;
        }

        int strongestSignal = blockEntity.getRedstoneInputSignal();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = getAdjacentSlotIndex(slotIndex, direction, blockEntity);
            if (adjacentSlot < 0) continue;

            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentStack.getItem() instanceof RedstoneModuleItem) {
                strongestSignal = Math.max(strongestSignal,
                        getAdjacentRedstoneModuleSignal(blockEntity, adjacentSlot, direction));
            }
        }

        return Math.clamp(strongestSignal, 0, 15);
    }

    /**
     * Reads the control signal using the module's source-selection policy when supported.
     * If no per-direction selection has been saved, falls back to the unfiltered signal lookup.
     *
     * @param stack installed module stack containing source-selection settings
     * @param blockEntity machine providing world input and adjacent module signals
     * @param slotIndex module-grid slot containing this module
     * @return strongest selected signal strength clamped to 0 through 15
     */
    public int getRedstoneControlSignal(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (!supportsRedstoneControlSourceSelection() || stack.isEmpty()) {
            return getRedstoneControlSignal(blockEntity, slotIndex);
        }
        CompoundTag selectedSources = getCustomTag(stack, REDSTONE_CONTROL_SOURCES_KEY);
        if (selectedSources.isEmpty()) return getRedstoneControlSignal(blockEntity, slotIndex);
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return 0;
        }

        int strongestSignal = 0;
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = getAdjacentSlotIndex(slotIndex, direction, blockEntity);
            if (adjacentSlot < 0 || !isRedstoneControlSourceEnabled(stack, direction)) continue;

            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentStack.getItem() instanceof IoModuleItem) {
                strongestSignal = Math.max(strongestSignal, blockEntity.getRedstoneInputSignal(adjacentSlot));
            } else if (adjacentStack.getItem() instanceof RedstoneModuleItem) {
                strongestSignal = Math.max(strongestSignal,
                        getAdjacentRedstoneModuleSignal(blockEntity, adjacentSlot, direction));
            }
        }
        return Math.clamp(strongestSignal, 0, 15);
    }

    /** Reads the adjacent Redstone Module edge facing the controlled module.
     *
     * @param blockEntity machine containing both modules
     * @param adjacentSlot grid slot occupied by the adjacent Redstone Module
     * @param direction direction from the controlled module toward the Redstone Module
     * @return signal strength emitted from the adjacent module's facing edge channel
     */
    private int getAdjacentRedstoneModuleSignal(MachineFrameworkBlockEntity blockEntity, int adjacentSlot,
                                                GridDirection direction) {
        // moduleData channels for a redstone module are [top, bottom, left, right].
        // Read only the neighboring module's edge facing the controlled module.
        int facingEdgeChannel = switch (direction) {
            case UP -> 1;
            case DOWN -> 0;
            case LEFT -> 3;
            case RIGHT -> 2;
        };
        return blockEntity.getModuleData(adjacentSlot, facingEdgeChannel);
    }

    /**
     * Checks whether a direction is included in this module's redstone control sources.
     * An unset direction defaults to enabled; operational connection settings are independent.
     *
     * @param stack installed module stack
     * @param direction adjacent module direction to check
     * @return whether the direction is included, or {@code true} when selection is unsupported
     */
    public boolean isRedstoneControlSourceEnabled(ItemStack stack, GridDirection direction) {
        if (!supportsRedstoneControlSourceSelection() || stack.isEmpty() || direction == null) return true;
        CompoundTag sources = getCustomTag(stack, REDSTONE_CONTROL_SOURCES_KEY);
        return !sources.contains(direction.nbtKey()) || sources.getBoolean(direction.nbtKey());
    }

    /**
     * Checks whether the module in a direction is an eligible adjacent control source.
     *
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param direction direction of the adjacent module
     * @return whether the adjacent module can provide a selectable control signal
     */
    public boolean isRedstoneControlSource(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                           GridDirection direction) {
        if (!supportsRedstoneControlSourceSelection() || blockEntity == null || direction == null
                || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return false;
        int adjacentSlot = getAdjacentSlotIndex(slotIndex, direction, blockEntity);
        if (adjacentSlot < 0 || adjacentSlot >= blockEntity.getModuleHandler().getSlots()) return false;
        ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
        return adjacentStack.getItem() instanceof IoModuleItem
                || adjacentStack.getItem() instanceof RedstoneModuleItem;
    }

    /**
     * Toggles a valid adjacent signal source in the module stack's saved settings.
     * The caller is responsible for invoking this only after the appropriate server-side
     * permission and active-menu checks.
     *
     * @param stack installed module stack to update
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param direction adjacent signal source to toggle
     */
    public void toggleRedstoneControlSource(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                            int slotIndex, GridDirection direction) {
        if (stack.isEmpty() || !isRedstoneControlSource(blockEntity, slotIndex, direction)) return;
        boolean enabled = !isRedstoneControlSourceEnabled(stack, direction);
        modifyCustomData(stack, REDSTONE_CONTROL_SOURCES_KEY, tag -> {
            if (enabled) {
                tag.remove(direction.nbtKey());
            } else {
                tag.putBoolean(direction.nbtKey(), false);
            }
        });
    }

    /**
     * Draws a compact status badge on each eligible direction button in the module overlay.
     *
     * @param graphics GUI graphics context
     * @param slotX x coordinate of the module slot in the GUI graphics coordinate space
     * @param slotY y coordinate of the module slot in the GUI graphics coordinate space
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    public void renderRedstoneControlSourceBadges(GuiGraphics graphics, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (!supportsRedstoneControlSourceSelection()) return;
        for (GridDirection direction : GridDirection.VALUES) {
            if (!isRedstoneControlSource(blockEntity, slotIndex, direction)) continue;
            int buttonX = switch (direction) {
                case UP, DOWN -> slotX;
                case LEFT -> slotX - 18;
                case RIGHT -> slotX + 18;
            };
            int buttonY = switch (direction) {
                case UP -> slotY - 18;
                case DOWN -> slotY + 18;
                case LEFT, RIGHT -> slotY;
            };
            boolean enabled = isRedstoneControlSourceEnabled(stack, direction);
            int fill = enabled ? 0xFFFF3333 : 0xFF666666;
            graphics.fill(buttonX + 10, buttonY + 1, buttonX + 15, buttonY + 6, 0xFF171717);
            graphics.fill(buttonX + 11, buttonY + 2, buttonX + 14, buttonY + 5, fill);
        }
    }

    /**
     * Finds the adjacent redstone-source badge hit by a pointer.
     *
     * @param slotX x coordinate of the module slot in the GUI coordinate space
     * @param slotY y coordinate of the module slot in the GUI coordinate space
     * @param mouseX pointer x coordinate in the same GUI space
     * @param mouseY pointer y coordinate in the same GUI space
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return matching adjacent direction, or {@code null} when no eligible badge was hit
     */
    @Nullable
    public GridDirection getClickedRedstoneControlSourceBadge(int slotX, int slotY, double mouseX, double mouseY,
                                                               MachineFrameworkBlockEntity blockEntity,
                                                               int slotIndex) {
        for (GridDirection direction : GridDirection.VALUES) {
            if (!isRedstoneControlSource(blockEntity, slotIndex, direction)) continue;
            int buttonX = switch (direction) {
                case UP, DOWN -> slotX;
                case LEFT -> slotX - 18;
                case RIGHT -> slotX + 18;
            };
            int buttonY = switch (direction) {
                case UP -> slotY - 18;
                case DOWN -> slotY + 18;
                case LEFT, RIGHT -> slotY;
            };
            if (isWithinBounds(mouseX, mouseY, buttonX + 10, buttonY + 1, 5, 5)) return direction;
        }
        return null;
    }

    /**
     * Adds right-click guidance for the independent control-source badge to a direction tooltip.
     *
     * @param lines tooltip lines to append to
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param direction adjacent module direction represented by the tooltip
     */
    public void appendRedstoneControlSourceTooltip(List<Component> lines, ItemStack stack,
                                                  MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                  GridDirection direction) {
        if (!isRedstoneControlSource(blockEntity, slotIndex, direction)) return;
        lines.add(Component.translatable("tooltip.praeteritum_futurum.redstone_control.source.toggle_hint")
                .withStyle(ChatFormatting.GRAY));
    }

    /**
     * Returns the supported redstone policy saved on the stack, defaulting to {@link RedstoneControlMode#IGNORE}.
     *
     * @param stack installed module stack
     * @return saved supported mode, or {@code IGNORE} when the module or stack has no valid mode
     */
    public RedstoneControlMode getRedstoneControlMode(ItemStack stack) {
        if (!supportsRedstoneControl() || stack.isEmpty()) return RedstoneControlMode.IGNORE;
        CompoundTag redstoneControl = getCustomTag(stack, "RedstoneControl");
        RedstoneControlMode mode = RedstoneControlMode.fromId(redstoneControl.getInt("Mode"));
        return isRedstoneControlModeSupported(mode) ? mode : RedstoneControlMode.IGNORE;
    }

    /**
     * Stores {@code mode} when redstone control is supported and the mode is valid for this module.
     *
     * @param stack installed module stack to update
     * @param mode supported redstone mode to store
     */
    public void setRedstoneControlMode(ItemStack stack, RedstoneControlMode mode) {
        if (!supportsRedstoneControl() || stack.isEmpty() || mode == null
                || !isRedstoneControlModeSupported(mode)) return;
        modifyCustomData(stack, "RedstoneControl", tag -> tag.putInt("Mode", mode.getId()));
    }

    /**
     * Redstone policies available to this module. Subclasses may expose specialized policies
     * without changing the controls available to other module types.
     * The returned array controls both the modes offered by the shared overlay and validation of saved modes.
     *
     * @return supported redstone modes in the order used for cycling
     */
    public RedstoneControlMode[] getSupportedRedstoneControlModes() {
        if (!(this instanceof IModuleRedstoneControl capability)) return new RedstoneControlMode[0];
        RedstoneControlMode[] modes = capability.getRedstoneControlModes();
        return modes == null ? new RedstoneControlMode[0] : modes.clone();
    }

    /** Checks whether a redstone control mode is among this module's advertised policies.
     *
     * @param mode mode to validate
     * @return whether the module supports the mode
     */
    private boolean isRedstoneControlModeSupported(RedstoneControlMode mode) {
        for (RedstoneControlMode supportedMode : getSupportedRedstoneControlModes()) {
            if (supportedMode == mode) return true;
        }
        return false;
    }

    /** Checks whether a saved mode ID belongs to one of this module's advertised policies.
     *
     * @param id serialized mode identifier to validate
     * @return whether a supported mode uses this identifier
     */
    private boolean isRedstoneControlModeIdSupported(int id) {
        for (RedstoneControlMode mode : getSupportedRedstoneControlModes()) {
            if (mode.getId() == id) return true;
        }
        return false;
    }

    /**
     * Cycles through the policies returned by {@link #getSupportedRedstoneControlModes()} and stores the result.
     *
     * @param stack installed module stack to update
     * @param reverse whether to cycle backward instead of forward
     */
    public void cycleRedstoneControlMode(ItemStack stack, boolean reverse) {
        if (!supportsRedstoneControl() || stack.isEmpty()) return;
        RedstoneControlMode[] modes = getSupportedRedstoneControlModes();
        if (modes.length == 0) return;

        int currentIndex = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == getRedstoneControlMode(stack)) {
                currentIndex = i;
                break;
            }
        }
        int step = reverse ? modes.length - 1 : 1;
        setRedstoneControlMode(stack, modes[(currentIndex + step) % modes.length]);
    }

    /**
     * Returns whether the module's normal processing tick is allowed under its configured
     * redstone policy. Implement {@link IModuleRedstoneControl} to opt in.
     */
    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        if (!supportsRedstoneControl()) return true;
        int signalStrength = getRedstoneControlSignal(stack, blockEntity, slotIndex);
        return getRedstoneControlMode(stack).allowsSignal(signalStrength);
    }

    /** Called before the redstone policy check for this installed module; the base implementation does nothing. */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
    }

    /** Called by the machine tick for this installed module; the base implementation does nothing. */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
    }

    /**
     * Draws the standard close (X) button with a raised border, positioned above the center slot.
     * Subclasses call this from {@link #renderCustomOverlay} instead of duplicating the fill calls.
     *
     * @param graphics GUI graphics context
     * @param font GUI font used for the button label
     * @param slotX x coordinate of the module slot in the GUI graphics coordinate space
     * @param slotY y coordinate of the module slot in the GUI graphics coordinate space
     */
    @SuppressWarnings("unused")
    protected void drawCloseButton(GuiGraphics graphics, Font font, int slotX, int slotY) {
        graphics.fill(slotX - 18, slotY - 18, slotX - 3, slotY - 3, 0xFF8B0000);
        graphics.fill(slotX - 18, slotY - 18, slotX - 3, slotY - 17, 0xFFAA4444);
        graphics.fill(slotX - 18, slotY - 18, slotX - 17, slotY - 3, 0xFFAA4444);
        graphics.fill(slotX - 18, slotY - 3, slotX - 2, slotY - 2, 0xFF660000);
        graphics.fill(slotX - 3, slotY - 18, slotX - 2, slotY - 2, 0xFF660000);
        graphics.drawCenteredString(font, "X", slotX - 10, slotY - 14, 0xFFFFFF);
    }


    /**
     * Draws a dark hatch lid over the center slot to indicate it has no function for this module.
     * Subclasses call this from {@link #renderCustomOverlay} when {@link #usesCenterSlot()} returns {@code false}.
     *
     * @param graphics GUI graphics context
     * @param slotX x coordinate of the module slot in the GUI graphics coordinate space
     * @param slotY y coordinate of the module slot in the GUI graphics coordinate space
     */
    @SuppressWarnings("unused")
    protected void drawDarkHatchLid(GuiGraphics graphics, int slotX, int slotY) {
        graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0xFF555555);
        graphics.fill(slotX, slotY, slotX + 16, slotY + 1, 0xFF777777);
        graphics.fill(slotX, slotY, slotX + 1, slotY + 16, 0xFF777777);
        graphics.fill(slotX, slotY + 15, slotX + 16, slotY + 16, 0xFF333333);
        graphics.fill(slotX + 15, slotY, slotX + 16, slotY + 16, 0xFF333333);
    }

    /**
     * Controls whether this module can be picked up (removed) from its slot via the wrench/config menu.
     * Override to return {@code false} while the module is in a state that should prevent removal,
     * e.g., while a song is playing or while an operation is in progress.
     * <p>
     * The default implementation returns {@code true}, allowing the module to be removed freely.
     * The {@link com.thextrunner.praeteritum_futurum.inventory.ModuleConfigSlotItemHandler} also checks
     * if the inventory slot is empty — both conditions must pass for the module to be removable.
     * </p>
     *
     * @param level the world
     * @param pos the machine framework block position
     * @param blockEntity the machine framework block entity
     * @param slotIndex the module's slot index in the grid
     * @param stack the module item stack
     * @return {@code true} if the module can be picked up; {@code false} to lock it in place
     */
    public boolean mayPickupModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        return true;
    }

    /**
     * Server-side handler for direction-button clicks on grid-adjacent configurable modules.
     * <p>
     * When a player clicks a U/D/L/R direction button on a module overlay, the client sends
     * a {@code ServerboundToggleModuleDirectionPacket} to the server. The server calls this
     * method on the module item to cycle the mode for that direction.
     * <p>
     * Subclasses that use direction-based configuration (ProcessingModuleItem, EjectionModuleItem,
     * etc.) override this method to perform their own mode cycling and NBT updates.
     * The default implementation does nothing.
     * <p>
     * The {@code shiftHeld} parameter indicates whether the player held shift, allowing
     * the mode to cycle in reverse order. This makes shift-click reverse cycling universal
     * for all modules — subclasses simply check {@code shiftHeld} and cycle accordingly.
     * <p>
     * This is the same pattern used by {@link #getFaceModes(ItemStack)} for IO-face configuration:
     * the packet handler checks {@code instanceof BaseModuleItem} and delegates to the subclass.
     *
     * @param stack       The module item stack
     * @param direction   The grid direction (UP/DOWN/LEFT/RIGHT) that was clicked
     * @param blockEntity The parent machine framework block entity
     * @param slotIndex   The grid slot index of this module
     * @param shiftHeld   Whether the player held shift (cycles mode in reverse)
     */
    public void toggleDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        // Default no-op — subclasses override to cycle their direction modes
    }

    /**
     * Server-side handler for auto-resetting a direction config when the adjacent module
     * is no longer valid (border or disallowed module type).
     * <p>
     * When the client detects a stale direction config during validation, it resets the
     * client-side NBT and sends a {@code ServerboundResetModuleDirectionPacket}. The server
     * calls this method to perform the same reset on its copy of the NBT.
     * <p>
     * Subclasses override this method to reset their specific NBT structure.
     * The default implementation does nothing.
     *
     * @param stack       The module item stack
     * @param direction   The grid direction (UP/DOWN/LEFT/RIGHT) to reset
     * @param blockEntity The parent machine framework block entity
     * @param slotIndex   The grid slot index of this module
     */
    public void resetDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        // Default no-op — subclasses override to reset their direction modes
    }

    /**
     * Returns configured world-facing IO modes when this module supplies them; empty by default.
     *
     * @param stack installed module stack
     * @return configured relative world-side modes
     */
    public Map<RelativeSide, IoModuleItem.FaceMode> getFaceModes(ItemStack stack) {
        return Map.of();
    }

    /**
     * Opens this module's dedicated configuration menu when called by the server.
     * The default implementation is a no-op; prefer an appropriate module-menu provider
     * when defining a new menu flow.
     *
     * @param player server player opening the configuration
     * @param moduleStack installed module stack
     * @param slotIndex module-grid slot containing this module
     * @param blockPos machine position
     */
    public void openConfiguration(ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos) {}

    /**
     * Returns the max stack limit for a specific inventory slot used by this module.
     * Override in subclasses to restrict slot capacity (e.g., ingredient slots limited to 1).
     *
     * @param blockEntity The parent machine framework
     * @param moduleSlotIndex The grid slot index where this module is placed
     * @param inventorySlotIndex The inventory slot index to check
     * @return The max stack limit for the slot, or 0 to use the default limit
     */
    public int getInventorySlotLimit(MachineFrameworkBlockEntity blockEntity, int moduleSlotIndex, int inventorySlotIndex) {
        return 0; // 0 means use default (no restriction)
    }

    // ========================================================================
    // Adjacent Module Detection Infrastructure
    // ========================================================================
    // These methods provide a shared way for configurable modules to detect
    // what type of module sits adjacent in each grid direction, and to declare
    // which adjacent types are relevant for their configuration.
    // ========================================================================

    /**
     * Types of modules that can sit adjacent to a configurable module.
     * Used by {@link #getAdjacentModuleType} and {@link #getAllowedAdjacentModuleTypes}.
     */
    public enum AdjacentModuleType {
        /** No module or an empty slot */
        NONE,
        /** Inventory module — provides item storage */
        INVENTORY,
        /** Tank module — provides fluid storage */
        TANK,
        /** IO module — determines world-facing directions */
        IO,
        /** Filter module — filters items flowing through IO */
        FILTER,
        /** Processing module — performs a timed operation on inputs. */
        PROCESSING,
        /** Logistics module — provides utility through items, blocks, entities, signals, or world interaction. */
        LOGISTICS
    }

    /**
     * Returns the grid slot index adjacent to the given slot in the specified direction.
     * Returns -1 if no adjacent slot exists in that direction (border of the grid).
     * Delegates to {@link GridDirection#getAdjacentSlotIndex(int)}.
     *
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @return adjacent slot index, or {@code -1} at a grid border
     */
    public static int getAdjacentSlotIndex(int slotIndex, GridDirection dir) {
        return dir.getAdjacentSlotIndex(slotIndex);
    }

    /** Returns the adjacent slot index using the machine's active grid layout.
     *
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @param blockEntity machine whose grid layout is used, or {@code null} for the standard layout
     * @return adjacent slot index, or {@code -1} at a grid border
     */
    public static int getAdjacentSlotIndex(int slotIndex, GridDirection dir,
                                           MachineFrameworkBlockEntity blockEntity) {
        return dir.getAdjacentSlotIndex(slotIndex, blockEntity == null
                ? MachineGridLayout.MACHINE_FRAMEWORK : blockEntity.getGridLayout());
    }

    /**
     * Checks if the given slot index has an adjacent slot in the specified direction.
     * Returns false for border positions where no adjacent slot exists.
     * Instance method — subclasses may override for custom behavior.
     *
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @return whether the adjacent module-grid slot exists
     */
    public boolean hasAdjacentSlot(int slotIndex, GridDirection dir) {
        return dir.hasAdjacentSlot(slotIndex);
    }

    /** Checks for an adjacent slot using the machine's active grid layout.
     *
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @param blockEntity machine whose grid layout is used, or {@code null} for the standard layout
     * @return whether the adjacent module-grid slot exists
     */
    public boolean hasAdjacentSlot(int slotIndex, GridDirection dir, MachineFrameworkBlockEntity blockEntity) {
        return dir.hasAdjacentSlot(slotIndex, blockEntity == null
                ? MachineGridLayout.MACHINE_FRAMEWORK : blockEntity.getGridLayout());
    }

    /**
     * Static version of {@link #hasAdjacentSlot(int, GridDirection)} for use in static contexts.
     *
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @return whether the adjacent module-grid slot exists
     */
    public static boolean hasAdjacentSlotStatic(int slotIndex, GridDirection dir) {
        return dir.hasAdjacentSlot(slotIndex);
    }

    /** Checks for an adjacent slot in a standard-width grid with the supplied row count.
     *
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @param gridRows number of grid rows
     * @return whether the adjacent module-grid slot exists
     */
    public static boolean hasAdjacentSlotStatic(int slotIndex, GridDirection dir, int gridRows) {
        return dir.hasAdjacentSlot(slotIndex, gridRows);
    }

    /**
     * Determines the type of module sitting adjacent to the given slot in the specified direction.
     * Returns {@link AdjacentModuleType#NONE} if no relevant module is found.
     *
     * @param blockEntity machine containing the module grid
     * @param slotIndex module-grid slot to start from
     * @param dir adjacent grid direction
     * @return adjacent module category, or {@link AdjacentModuleType#NONE}
     */
    public static AdjacentModuleType getAdjacentModuleType(MachineFrameworkBlockEntity blockEntity, int slotIndex, GridDirection dir) {
        int adjSlot = getAdjacentSlotIndex(slotIndex, dir, blockEntity);
        if (adjSlot < 0) {
            return AdjacentModuleType.NONE;
        }

        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        ItemStack adjStack = moduleHandler.getStackInSlot(adjSlot);
        if (adjStack.isEmpty()) return AdjacentModuleType.NONE;

        return getModuleType(adjStack);
    }

    /**
     * Determines the type of a module from its item stack.
     * Inventory, I/O, and Filter modules keep their specific adjacent types. Other modules
     * implementing {@link IModuleFamily} use their declared family; unclassified or non-module items return
     * {@link AdjacentModuleType#NONE}.
     *
     * @param stack adjacent module stack
     * @return recognized module category, or {@link AdjacentModuleType#NONE}
     */
    public static AdjacentModuleType getModuleType(ItemStack stack) {
        if (stack.isEmpty()) return AdjacentModuleType.NONE;

        if (stack.is(ModItems.INVENTORY_MODULE.get())) return AdjacentModuleType.INVENTORY;
        if (stack.is(ModItems.TANK_MODULE.get())) return AdjacentModuleType.TANK;
        if (stack.is(ModItems.IO_MODULE.get())) return AdjacentModuleType.IO;
        if (stack.is(ModItems.FILTER_MODULE.get())) return AdjacentModuleType.FILTER;
        Item item = stack.getItem();
        if (item instanceof IModuleFamily module) {
            ModuleFamily family = module.getModuleFamily();
            if (family == ModuleFamily.PROCESSING) return AdjacentModuleType.PROCESSING;
            if (family == ModuleFamily.LOGISTICS) return AdjacentModuleType.LOGISTICS;
        }

        return AdjacentModuleType.NONE;
    }

    /**
     * Returns the set of adjacent module types this module cares about for configuration.
     * Subclasses override this to declare which adjacent module types are relevant.
     * <p>
     * For example, a processing module returns only {@link AdjacentModuleType#INVENTORY},
     * while an ejection module returns both {@link AdjacentModuleType#INVENTORY} and
     * {@link AdjacentModuleType#IO}.
     *
     * @return List of adjacent module types that this module can configure directions for
     */
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of();
    }

    /**
     * Checks if the given adjacent module type is allowed for configuration by this module.
     * Delegates to {@link #getAllowedAdjacentModuleTypes()}.
     *
     * @param type The adjacent module type to check
     * @return true if this module can configure directions toward this type of adjacent module
     */
    public boolean isAdjacentModuleAllowed(AdjacentModuleType type) {
        return getAllowedAdjacentModuleTypes().contains(type);
    }

    /**
     * Checks if the adjacent slot in the given direction has a module type that this
     * module can configure for.
     *
     * @param blockEntity The parent machine framework
     * @param slotIndex The grid slot index of this module
     * @param dir The grid direction to check
     * @return true if there's an adjacent slot with an allowed module type
     */
    public boolean hasAllowedAdjacentModule(MachineFrameworkBlockEntity blockEntity, int slotIndex, GridDirection dir) {
        if (!hasAdjacentSlotStatic(slotIndex, dir, blockEntity.getGridRows())) return false;
        AdjacentModuleType type = getAdjacentModuleType(blockEntity, slotIndex, dir);
        return isAdjacentModuleAllowed(type);
    }

    /**
     * Shared helper to determine which direction button was clicked based on mouse position.
     * Only returns a direction if the adjacent slot exists (border awareness).
     *
     * @param slotX X coordinate of the module slot
     * @param slotY Y coordinate of the module slot
     * @param mx Mouse X coordinate
     * @param my Mouse Y coordinate
     * @param slotIndex The grid slot index of this module
     * @return The clicked grid direction, or null if no direction button was clicked
     */
    @Nullable
    public GridDirection getClickedDirection(int slotX, int slotY, double mx, double my, int slotIndex) {
        return getClickedDirection(slotX, slotY, mx, my, slotIndex, MachineGridLayout.MACHINE_FRAMEWORK.rows());
    }

    /** Resolves a clicked direction button in a standard-width grid with the supplied row count.
     *
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param mx pointer x coordinate
     * @param my pointer y coordinate
     * @param slotIndex module-grid slot containing this module
     * @param gridRows number of grid rows
     * @return clicked grid direction, or {@code null} when no available direction button was hit
     */
    @Nullable
    public GridDirection getClickedDirection(int slotX, int slotY, double mx, double my,
                                             int slotIndex, int gridRows) {
        return ModuleOverlayGeometry.getClickedDirection(slotX, slotY, mx, my, slotIndex,
                MachineGridLayout.forRows(gridRows));
    }

    /** Resolves a clicked direction button in the supplied machine grid layout.
     *
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param mx pointer x coordinate
     * @param my pointer y coordinate
     * @param slotIndex module-grid slot containing this module
     * @param gridLayout active machine grid layout
     * @return clicked grid direction, or {@code null} when no available direction button was hit
     */
    @Nullable
    public GridDirection getClickedDirection(int slotX, int slotY, double mx, double my,
                                             int slotIndex, MachineGridLayout gridLayout) {
        return ModuleOverlayGeometry.getClickedDirection(slotX, slotY, mx, my, slotIndex, gridLayout);
    }

    /**
     * Checks whether the mouse is over a direction button that can be drawn for the active module slot.
     * When the slot index is unknown, all directions remain available for custom overlay callers.
     * Coordinates must use the same GUI space as the overlay rendering methods.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param direction direction button to test
     * @return whether the pointer is over the available direction button
     */
    protected boolean isDirectionButtonAt(double mouseX, double mouseY, int slotX, int slotY,
                                          GridDirection direction) {
        return ModuleOverlayGeometry.isDirectionButtonAt(mouseX, mouseY, slotX, slotY,
                getOverlaySlotIndex(), overlayGridLayout, direction);
    }

    /**
     * Checks whether the mouse is over any direction button that belongs to the active grid slot.
     * Coordinates must use the same GUI space as the overlay rendering methods.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @return whether the pointer is over an available direction button
     */
    protected boolean isAnyDirectionButtonAt(double mouseX, double mouseY, int slotX, int slotY) {
        for (GridDirection direction : GridDirection.VALUES) {
            if (isDirectionButtonAt(mouseX, mouseY, slotX, slotY, direction)) return true;
        }
        return false;
    }

    /**
     * Checks if the mouse is inside a circular button at the given position.
     *
     * @param mx pointer x coordinate
     * @param my pointer y coordinate
     * @param x center x coordinate of the button
     * @param y center y coordinate of the button
     * @return whether the pointer lies within the 16-by-16-pixel hit area
     */
    public static boolean isInsideButton(double mx, double my, int x, int y) {
        return ModuleOverlayGeometry.containsButton(mx, my, x, y);
    }

    // ========================================================================
    // Direction Config Validation — auto-disable invalid directions
    // ========================================================================
    // When a module has a direction configured but the adjacent slot is a border
    // or holds a disallowed module type, the config should be reset to disabled.
    // This is called from handleCustomClick and renderCustomOverlay to keep
    // the config in sync with the actual machine layout.
    // ========================================================================

    /**
     * Validates all configured directions and resets any that are no longer valid.
     * A direction is invalid if it's a border (no adjacent slot) or the adjacent
     * module type is not allowed by this module.
     * <p>
     * Subclasses override {@link #resetDirection(ItemStack, GridDirection, MachineFrameworkBlockEntity, int)}
     * to perform the actual NBT reset for their config format.
     * After resetting the client-side NBT, the caller should send a
     * {@code ServerboundResetModuleDirectionPacket} for each reset direction so the
     * server syncs its copy of the NBT.
     *
     * @param stack       The module item stack
     * @param blockEntity The parent machine framework
     * @param slotIndex   The grid slot index of this module
     * @return true if any direction was reset, false if all configs were already valid
     */
    public boolean validateDirectionConfig(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        boolean changed = false;
        for (GridDirection dir : GridDirection.VALUES) {
            if (!dir.hasAdjacentSlot(slotIndex, blockEntity.getGridRows())) {
                // Border — reset if configured
                if (isDirectionConfigured(stack, dir)) {
                    resetDirection(stack, dir, blockEntity, slotIndex);
                    changed = true;
                }
                continue;
            }

            AdjacentModuleType adjType = getAdjacentModuleType(blockEntity, slotIndex, dir);
            if (!isAdjacentModuleAllowed(adjType)) {
                // Wrong module type — reset if configured
                if (isDirectionConfigured(stack, dir)) {
                    resetDirection(stack, dir, blockEntity, slotIndex);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /**
     * Returns the list of directions that have an active (non-disabled) configuration.
     * Used after validation to know which directions need server-side sync.
     *
     * @param stack The module item stack
     * @return List of grid directions that are currently configured
     */
    public java.util.List<GridDirection> getConfiguredDirections(ItemStack stack) {
        java.util.List<GridDirection> configured = new java.util.ArrayList<>();
        for (GridDirection dir : GridDirection.VALUES) {
            if (isDirectionConfigured(stack, dir)) {
                configured.add(dir);
            }
        }
        return configured;
    }

    /**
     * Checks if a direction has a non-default (non-disabled) configuration.
     * Override in subclasses to check their specific NBT structure.
     * The default implementation returns false (no direction is configured).
     *
     * @param stack   The module item stack
     * @param dir     The grid direction to check
     * @return true if this direction has an active (non-disabled) config
     */
    public boolean isDirectionConfigured(ItemStack stack, GridDirection dir) {
        return false;
    }

    /**
     * Resets the configuration for a specific direction to its default (disabled) state.
     * Override in subclasses to perform the actual NBT update for their config format.
     * The default implementation does nothing.
     *
     * @param stack       The module item stack to modify
     * @param dir         The grid direction to reset
     * @param blockEntity The parent machine framework
     * @param slotIndex   The grid slot index of this module
     */
    public void resetDirection(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        // Default no-op — subclasses override to reset their NBT
    }

    /**
     * Validates direction config and sends reset packets for any directions that were cleared.
     * Subclasses that use GridDirection-based config should call this at the start of
     * {@link #handleCustomClick(double, double, int, int, ItemStack, MachineFrameworkBlockEntity, int, net.minecraft.client.Minecraft)}.
     * <p>
     * This combines three steps into one call:
     * 1. Collects currently configured directions.
     * 2. Validates and resets any that are no longer valid (border or disallowed module type).
     * 3. Sends {@code ServerboundResetModuleDirectionPacket} for each reset direction.
     * <p>
     * Subclasses only need to override {@link #isDirectionConfigured(ItemStack, GridDirection)},
     * {@link #resetDirection(ItemStack, GridDirection, MachineFrameworkBlockEntity, int)}, and
     * {@link #resetDirectionMode(ItemStack, GridDirection, MachineFrameworkBlockEntity, int)}.
     *
     * @param stack installed module stack to validate
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    protected void validateAndSyncDirectionConfig(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        // Collect configured directions before validation so we can detect resets
        java.util.Set<GridDirection> configuredBefore = java.util.Set.copyOf(getConfiguredDirections(stack));

        // Validate config — auto-disable directions that are no longer valid
        validateDirectionConfig(stack, blockEntity, slotIndex);

        // Send reset packets for directions that were just reset
        for (GridDirection dir : configuredBefore) {
            if (!isDirectionConfigured(stack, dir)) {
                // This direction was reset — sync to server
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.thextrunner.praeteritum_futurum.network.ServerboundResetModuleDirectionPacket(
                                slotIndex, dir, blockEntity.getBlockPos()
                        )
                );
            }
        }
    }

    // ========================================================================
    // NBT / CustomData helpers — available to all module types
    // ========================================================================

    /**
     * Reads a sub-compound from the module's CustomData NBT.
     * Returns an empty CompoundTag if the key doesn't exist.
     *
     * @param stack module stack to read
     * @param key CustomData sub-compound key
     * @return a detached sub-compound, or an empty tag when absent
     */
    @SuppressWarnings("unused")
    protected static CompoundTag getCustomTag(ItemStack stack, String key) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains(key)) {
                return tag.getCompound(key);
            }
        }
        return new CompoundTag();
    }

    /**
     * Modifies a sub-compound in the module's CustomData NBT.
     * Uses direct component replacement so client-side UI updates immediately.
     *
     * @param stack module stack to modify
     * @param key CustomData sub-compound key
     * @param action mutation applied to the detached sub-compound before it is stored
     */
    @SuppressWarnings("unused")
    protected static void modifyCustomData(ItemStack stack, String key, java.util.function.Consumer<CompoundTag> action) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag subTag = tag.contains(key) ? tag.getCompound(key) : new CompoundTag();
        action.accept(subTag);
        tag.put(key, subTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /**
     * Sets or removes the max stack size component based on whether the module has configuration.
     * When configured, the module becomes stack-size 1 (like a tool).
     *
     * @param stack module stack to update
     * @param hasConfiguration whether configured state requires a one-item stack limit
     */
    @SuppressWarnings("unused")
    protected static void updateStackSize(ItemStack stack, boolean hasConfiguration) {
        if (hasConfiguration) {
            stack.set(DataComponents.MAX_STACK_SIZE, 1);
        } else {
            stack.remove(DataComponents.MAX_STACK_SIZE);
        }
    }
}