package com.thextrunner.praeteritum_futurum.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thextrunner.praeteritum_futurum.api.module.IModuleOverviewTooltip;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.client.ModulePanelClientRegistry;
import com.thextrunner.praeteritum_futurum.item.custom.GridModuleBase;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.network.ServerboundOpenModuleConfigPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModulePanelStatePacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingTargetPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundTankModuleActionPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleRedstoneControlSourcePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * GUI screen for viewing and interacting with the Machine Framework's modules and inventory.
 * <p>
 * Renders the machine's module grid with module overlays, player inventory slots, machine access
 * controls, and module tooltips. Overlay controls capture clicks in their bounds; uncovered slots
 * remain interactive when their slot handlers allow it.
 */
public class MachineInfoScreen extends AbstractContainerScreen<MachineInfoMenu> {
    /** GUI texture — uses the vanilla shulker box texture as the base. */
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/shulker_box.png");
    private static final ResourceLocation FULL_CHEST_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private int configuringSlotIndex = -1;
    private boolean lastClickWasOverlay = false;
    private boolean modulePanelClosedOnClick;

    private MachineAccessLockButton lockToggleButton;

    private final MachineInfoTextInputPanel textInputPanel = new MachineInfoTextInputPanel();

    /** Creates the machine information screen and restores any initial inline module overlay.
     *
     * @param menu read-only machine menu supplying grid and overlay state
     * @param playerInventory inventory displayed by the screen
     * @param title screen title
     */
    public MachineInfoScreen(MachineInfoMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        boolean fullGrid = menu.getGridLayout().rows() > MachineGridLayout.MACHINE_FRAMEWORK.rows();
        this.imageHeight = fullGrid ? 222 : 166;
        this.inventoryLabelY = this.imageHeight - 94;

        int initialSlot = menu.getInitialConfiguringSlotIndex();
        MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
        if (blockEntity != null && initialSlot >= 0 && initialSlot < blockEntity.getModuleHandler().getSlots()) {
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(initialSlot);
            if (moduleStack.getItem() instanceof BaseModuleItem module && module.opensInlineOverlay()) {
                configuringSlotIndex = initialSlot;
                updateModuleSettingTarget(initialSlot);
            }
        }
    }

    /** Updates the menu and server with the module selected for inline settings.
     *
     * @param moduleSlot grid slot selected for configuration, or {@code -1} to clear the target
     */
    private void updateModuleSettingTarget(int moduleSlot) {
        int target = moduleSlot;
        if (!menu.setActiveModuleSettingTarget(moduleSlot)) {
            target = -1;
            menu.setActiveModuleSettingTarget(-1);
        }
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingTargetPacket(menu.getBlockPos(), target));
    }

    /** Draws the background texture selected for the machine's grid tier.
     *
     * @param guiGraphics screen rendering context
     * @param partialTick interpolation fraction for the current frame
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     */
    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;

        ResourceLocation texture = menu.getGridLayout().rows() > MachineGridLayout.MACHINE_FRAMEWORK.rows()
                ? FULL_CHEST_TEXTURE : TEXTURE;
        guiGraphics.blit(texture, x, y, 0, 0, this.imageWidth, this.imageHeight);
    }

    /** Checks whether a menu slot is hidden or covered by the active module overlay.
     *
     * @param slotIndex menu slot index to test
     * @return whether the slot is covered by a module panel or inline overlay
     */
    private boolean isSlotInActiveOverlay(int slotIndex) {
        if (isModulePanelCoveringSlot(slotIndex)) return true;
        int overlayMenuSlot = menu.getGridMenuSlotIndex(configuringSlotIndex);
        if (overlayMenuSlot < 0) return false;
        Slot slot = this.menu.slots.get(overlayMenuSlot);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return false;

        int overlayMachineSlot = menu.getGridMenuSlotIndex(slot.index);
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(overlayMachineSlot);
        if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
            if (slotIndex < menu.getGridSize()
                    && baseModule.shouldHideSlot(configuringSlotIndex, menu.getGridMenuSlotIndex(slotIndex),
                    blockEntity.getGridLayout())) return true;

            if (slotIndex >= 0 && slotIndex < this.menu.slots.size()) {
                Slot targetSlot = this.menu.slots.get(slotIndex);
                int overlayX = slot.x + this.leftPos;
                int overlayY = slot.y + this.topPos;
                int targetX = targetSlot.x + this.leftPos;
                int targetY = targetSlot.y + this.topPos;
                return baseModule.doesOverlayCoverSlot(overlayX, overlayY, targetX, targetY);
            }
        }
        return false;
    }

    /** Renders a menu slot unless it is covered by an overlay, then draws its module overlay when applicable.
     *
     * @param graphics screen rendering context
     * @param slot menu slot to render
     */
    @Override
    protected void renderSlot(@NotNull GuiGraphics graphics, @NotNull Slot slot) {
        int menuSlotIndex = menu.slots.indexOf(slot);
        int overlayMenuSlot = menu.getGridMenuSlotIndex(configuringSlotIndex);
        if (menu.isModulePanelSlot(menuSlotIndex) || isModulePanelCoveringSlot(menuSlotIndex)) return;
        if (menuSlotIndex < menu.getGridSize() && isSlotInActiveOverlay(menuSlotIndex)) {
            return;
        }

        // Keep player inventory items from rendering over any active module overlay controls.
        boolean hideItem = isPlayerSlotUnderActiveOverlay(slot);
        if (menuSlotIndex < menu.getGridSize()) {
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
            if (blockEntity != null) {
                int globalSlot = menu.getGridMenuSlotIndex(menuSlotIndex);
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlot);
                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    hideItem = baseModule.hidesSlotItemInMachineScreen(moduleStack, blockEntity, globalSlot);
                }
            }
        }

        // Hidden items are already covered by the GUI texture; never clear a real handler slot while rendering.
        if (!hideItem) {
            super.renderSlot(graphics, slot);
        }

        // Skip rendering the module overlay for the slot that currently has the config overlay open
        if (menuSlotIndex < menu.getGridSize() && menuSlotIndex != overlayMenuSlot) {
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
            if (blockEntity != null) {
                int globalSlot = menu.getGridMenuSlotIndex(menuSlotIndex);
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlot);
                com.thextrunner.praeteritum_futurum.client.ModuleScreenRenderer.renderModuleOverlay(
                        graphics, slot, moduleStack, blockEntity, globalSlot);
            }
        }
    }

    /** Checks whether an open module panel overlaps the given menu slot.
     *
     * @param menuSlotIndex menu slot index to test
     * @return whether the panel covers the slot, excluding the panel's own slots
     */
    private boolean isModulePanelCoveringSlot(int menuSlotIndex) {
        if (!menu.isModulePanelOpen() || menu.isModulePanelSlot(menuSlotIndex)
                || menuSlotIndex < 0 || menuSlotIndex >= menu.slots.size()) return false;
        Slot slot = menu.slots.get(menuSlotIndex);
        ModulePanel.Bounds bounds = menu.getActiveModulePanel().getBounds();
        return slot.x < bounds.x() + bounds.width()
                && slot.x + 16 > bounds.x()
                && slot.y < bounds.y() + bounds.height()
                && slot.y + 16 > bounds.y();
    }

    /** Checks whether the pointer is inside the active module panel's bounds.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @return whether a panel is open and contains the pointer
     */
    private boolean isModulePanelAt(double mouseX, double mouseY) {
        return menu.isModulePanelOpen()
                && menu.getActiveModulePanel().getBounds().contains(mouseX, mouseY, leftPos, topPos);
    }

    /** Reports whether a module panel is open in the menu. */
    private boolean isModulePanelOpen() {
        return menu.isModulePanelOpen();
    }

    /** Checks whether the pointer is over one of the active panel's menu slots.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @return whether the pointer is over an active panel slot
     */
    private boolean isModulePanelSlotAt(double mouseX, double mouseY) {
        for (int slotIndex = menu.getPlayerInventorySlotEnd();
             slotIndex < menu.slots.size(); slotIndex++) {
            Slot slot = menu.slots.get(slotIndex);
            if (!menu.isModulePanelSlot(slotIndex) || !slot.isActive()) continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) return true;
        }
        return false;
    }

    /** Checks whether the pointer is over an active player inventory or hotbar slot.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @return whether the pointer is over an active player slot
     */
    private boolean isPlayerInventorySlotAt(double mouseX, double mouseY) {
        for (int slotIndex = menu.getPlayerInventorySlotStart();
             slotIndex < menu.getPlayerInventorySlotEnd(); slotIndex++) {
            Slot slot = menu.slots.get(slotIndex);
            if (!slot.isActive()) continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) return true;
        }
        return false;
    }

    /** Checks whether a hovered menu slot belongs to the player's inventory or hotbar.
     *
     * @param slot hovered menu slot, if any
     * @return whether the slot is in the player inventory range
     */
    private boolean isPlayerInventorySlot(@Nullable Slot slot) {
        return slot != null && menu.isPlayerInventoryMenuSlot(menu.slots.indexOf(slot));
    }

    /** Creates the client context used to render and interact with the active module panel.
     *
     * @param graphics rendering context, or {@code null} when the caller only handles input
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param button mouse button index, or {@code -1} when no button is being pressed
     * @return panel context, or {@code null} if there is no valid active panel target
     */
    @Nullable
    private ModulePanelClientView.Context createModulePanelContext(@Nullable GuiGraphics graphics,
                                                                   double mouseX, double mouseY, int button) {
        int moduleSlot = menu.getActiveModulePanelSlot();
        MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
        ModulePanel panel = menu.getActiveModulePanel();
        if (blockEntity == null || panel == null || moduleSlot < 0) return null;
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        return new ModulePanelClientView.Context(graphics, font, minecraft, menu.getBlockPos(), menu.getCarried(),
                panelSlot -> {
                    int menuSlot = menu.getModulePanelMenuSlot(moduleSlot, panelSlot);
                    if (menuSlot < 0 || menuSlot >= menu.slots.size()) {
                        throw new IllegalArgumentException("Unknown module panel slot " + panelSlot);
                    }
                    return menu.slots.get(menuSlot);
                },
                panel, moduleStack, moduleSlot, menu.getActiveModulePanelState(), leftPos, topPos, mouseX, mouseY, button,
                getSlotUnderMouse(), slot -> renderModulePanelSlot(graphics, slot, mouseX, mouseY),
                state -> setModulePanelState(moduleSlot, state), () -> closeModulePanel(moduleSlot));
    }

    /** Renders a panel-owned menu slot in screen coordinates and highlights it when hovered.
     *
     * @param graphics rendering context, or {@code null} when no slot rendering is requested
     * @param slot panel menu slot to render
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     */
    private void renderModulePanelSlot(@Nullable GuiGraphics graphics, Slot slot,
                                       double mouseX, double mouseY) {
        if (graphics == null) return;
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos, topPos, 0);
        super.renderSlot(graphics, slot);
        if (slot == getSlotUnderMouse()) {
            renderSlotHighlight(graphics, slot, (int) mouseX, (int) mouseY, 0);
        }
        graphics.pose().popPose();
    }

    /** Updates the active panel state locally and sends the selection to the server.
     *
     * @param moduleSlot grid slot owning the panel
     * @param state panel-specific state value
     */
    private void setModulePanelState(int moduleSlot, int state) {
        menu.setModulePanelState(moduleSlot, true, state);
        PacketDistributor.sendToServer(new ServerboundSetModulePanelStatePacket(
                menu.getBlockPos(), moduleSlot, true, state));
    }

    /** Closes the panel locally and sends its final state to the server.
     *
     * @param moduleSlot grid slot owning the panel
     */
    private void closeModulePanel(int moduleSlot) {
        int state = menu.getActiveModulePanelState();
        menu.setModulePanelState(moduleSlot, false, state);
        PacketDistributor.sendToServer(new ServerboundSetModulePanelStatePacket(
                menu.getBlockPos(), moduleSlot, false, state));
    }

    /** Opens the requested panel and synchronizes its initial state with the server.
     *
     * @param moduleSlot grid slot owning the panel
     * @param state initial panel-specific state value
     */
    private void openModulePanel(int moduleSlot, int state) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        menu.setModulePanelState(moduleSlot, true, state);
        PacketDistributor.sendToServer(new ServerboundSetModulePanelStatePacket(
                menu.getBlockPos(), moduleSlot, true, state));
    }

    /** Installs the access control and rebuilds inline text-input widgets for the current screen bounds. */
    @Override
    protected void init() {
        super.init();

        int btnX = this.leftPos + this.imageWidth - 19;
        int btnY = this.topPos + 4;
        lockToggleButton = new MachineAccessLockButton(this.menu, this.minecraft, btnX, btnY);
        this.addRenderableWidget(lockToggleButton.button());

        textInputPanel.reinitialize(this);
    }

    /** Renders the machine, module overlays, panel contents, status indicators, and relevant tooltips.
     *
     * @param guiGraphics screen rendering context
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param partialTick interpolation fraction for the current frame
     */
    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (lockToggleButton != null) {
            lockToggleButton.update(configuringSlotIndex < 0 && !isModulePanelOpen() && !textInputPanel.isActive());
        }
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity != null) {
            if (configuringSlotIndex < 0 && !isModulePanelOpen() && !textInputPanel.isActive()) {
                com.thextrunner.praeteritum_futurum.client.ModuleScreenRenderer.renderModuleFlowIndicators(
                        guiGraphics, this.menu.slots, blockEntity, this.leftPos, this.topPos);
            }
            com.thextrunner.praeteritum_futurum.client.ModuleScreenRenderer.renderModuleStatusIndicators(
                    guiGraphics, this.menu.slots, blockEntity, this.leftPos, this.topPos);
        }
        java.util.List<Component> overlayTooltip = java.util.List.of();

        if (lockToggleButton != null && blockEntity != null) {
            lockToggleButton.renderTooltip(guiGraphics, this.font, mouseX, mouseY, blockEntity);
        }

        int overlayMenuSlot = menu.getGridMenuSlotIndex(configuringSlotIndex);
        if (overlayMenuSlot >= 0) {
            Slot slot = this.menu.slots.get(overlayMenuSlot);

            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(
                        menu.getGridMenuSlotIndex(slot.index));
                int renderX = slot.x + this.leftPos;
                int renderY = slot.y + this.topPos;

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    // Set overlay slot index so border-aware rendering and adjacent-module detection work
                    baseModule.setOverlaySlotIndex(configuringSlotIndex);
                    baseModule.setOverlayGridLayout(blockEntity.getGridLayout());
                    renderPlayerInventoryItemsOverActiveOverlay(guiGraphics);
                    baseModule.renderCustomOverlay(guiGraphics, renderX, renderY, moduleStack, blockEntity, this.font);
                    baseModule.renderRedstoneControlSourceBadges(guiGraphics, renderX, renderY, moduleStack,
                            blockEntity, configuringSlotIndex);
                    baseModule.renderRedstoneControlButton(guiGraphics, renderX, renderY, moduleStack,
                            blockEntity, configuringSlotIndex);
                    java.util.List<Component> moduleTooltip = new java.util.ArrayList<>(
                            baseModule.isRedstoneControlButton(mouseX, mouseY, renderX, renderY)
                                    ? baseModule.getRedstoneControlTooltip(moduleStack)
                                    : baseModule.getCustomOverlayTooltip(mouseX, mouseY, renderX, renderY,
                                            moduleStack, blockEntity, configuringSlotIndex));
                    GridDirection hoveredDirection = baseModule.getClickedDirection(renderX, renderY,
                            mouseX, mouseY, configuringSlotIndex, blockEntity.getGridRows());
                    if (hoveredDirection != null) {
                        baseModule.appendRedstoneControlSourceTooltip(moduleTooltip, moduleStack,
                                blockEntity, configuringSlotIndex, hoveredDirection);
                    }
                    overlayTooltip = moduleTooltip;
                } else {
                    configuringSlotIndex = -1;
                    updateModuleSettingTarget(-1);
                }
            }
        }

        renderActiveModulePanelForeground(guiGraphics, mouseX, mouseY);

        // Draw ordinary item tooltips after overlay redraws so inventory items cannot paint over them.
        if (isModulePanelOpen()) {
            ModulePanelClientView.Context context = createModulePanelContext(guiGraphics, mouseX, mouseY, -1);
            ModulePanel panel = menu.getActiveModulePanel();
            ModulePanelClientView view = panel == null ? null : ModulePanelClientRegistry.getView(panel);
            Slot hoveredSlot = getSlotUnderMouse();
            int hoveredMenuSlot = hoveredSlot == null ? -1 : menu.slots.indexOf(hoveredSlot);
            int panelSlot = menu.getModulePanelSlotIndex(hoveredMenuSlot);
            if (context != null && view != null && panelSlot >= 0
                    && view.allowsMenuSlotTooltip(context, panelSlot)) {
                this.renderTooltip(guiGraphics, mouseX, mouseY);
            }
            if (context != null && view != null) {
                List<Component> panelTooltip = view.getTooltip(context);
                if (!panelTooltip.isEmpty()) {
                    guiGraphics.renderComponentTooltip(this.font, panelTooltip, mouseX, mouseY);
                }
            }
        } else if (!isMouseOverActiveOverlay(mouseX, mouseY)) {
            this.renderTooltip(guiGraphics, mouseX, mouseY);
        }

        // Render the inline text input panel overlay ON TOP of everything else
        if (textInputPanel.isOpen()) {
            textInputPanel.render(this, guiGraphics, mouseX, mouseY);
        } else if (!isModulePanelOpen() && !overlayTooltip.isEmpty()) {
            guiGraphics.renderComponentTooltip(this.font, overlayTooltip, mouseX, mouseY);
        }
    }

    /** Selects the tooltip appropriate to the active panel, inline overlay, or hovered module.
     *
     * @param guiGraphics screen rendering context
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     */
    @Override
    protected void renderTooltip(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (isModulePanelOpen()) {
            Slot hoveredSlot = getSlotUnderMouse();
            int panelSlot = hoveredSlot == null ? -1
                    : menu.getModulePanelSlotIndex(menu.slots.indexOf(hoveredSlot));
            ModulePanel panel = menu.getActiveModulePanel();
            ModulePanelClientView.Context context = createModulePanelContext(guiGraphics, mouseX, mouseY, -1);
            ModulePanelClientView view = panel == null ? null : ModulePanelClientRegistry.getView(panel);
            if (panel == null || context == null || view == null || panelSlot < 0
                    || !view.allowsMenuSlotTooltip(context, panelSlot)) {
                return;
            }
        }

        if (configuringSlotIndex >= 0 && !isModulePanelOpen()
                && isMouseOverActiveOverlay(mouseX, mouseY)) {
            return;
        }

        if (configuringSlotIndex >= 0 && !isModulePanelOpen()) {
            Slot hoveredSlot = getSlotUnderMouse();
            int hoveredMenuSlot = hoveredSlot == null ? -1 : menu.slots.indexOf(hoveredSlot);
            if (hoveredMenuSlot >= 0 && isSlotInActiveOverlay(hoveredMenuSlot)) {
                return;
            }
        }

        if (configuringSlotIndex < 0 && !isModulePanelOpen() && !textInputPanel.isActive()) {
            int hoveredModuleSlot = getHoveredModuleSlotIndex();
            MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity != null && hoveredModuleSlot >= 0) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(hoveredModuleSlot);
                if (moduleStack.getItem() instanceof IModuleOverviewTooltip module
                        && module.shouldShowMachineOverviewTooltip(moduleStack, blockEntity, hoveredModuleSlot)) {
                    List<Component> details = module.getMachineOverviewTooltip(
                            moduleStack, blockEntity, hoveredModuleSlot);
                    List<Component> tooltip = new ArrayList<>(details.size() + 2);
                    tooltip.add(moduleStack.getHoverName());
                    tooltip.add(Component.translatable(module.isMachineOverviewConfigured(
                                    moduleStack, blockEntity, hoveredModuleSlot)
                            ? "tooltip.praeteritum_futurum.configured"
                            : "tooltip.praeteritum_futurum.not_configured").withStyle(ChatFormatting.GRAY));
                    tooltip.addAll(details);
                    guiGraphics.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
                    return;
                }
            }
        }
        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    /** Resolves the hovered menu slot to its machine-wide module grid index.
     *
     * @return global module slot index, or {@code -1} when no machine slot is hovered
     */
    private int getHoveredModuleSlotIndex() {
        Slot hoveredSlot = getSlotUnderMouse();
        if (hoveredSlot == null) return -1;

        int menuSlotIndex = menu.slots.indexOf(hoveredSlot);
        return menuSlotIndex >= 0 && menuSlotIndex < menu.getGridSize()
                ? menu.getGlobalGridSlot(menuSlotIndex) : -1;
    }

    /** Renders the active registered panel above the normal menu contents.
     *
     * @param graphics screen rendering context
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     */
    private void renderActiveModulePanelForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!isModulePanelOpen()) return;
        ModulePanel panel = menu.getActiveModulePanel();
        if (panel == null) return;
        ModulePanelClientView view = ModulePanelClientRegistry.getView(panel);
        ModulePanelClientView.Context context = createModulePanelContext(graphics, mouseX, mouseY, -1);
        if (context == null || view == null) return;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        try {
            view.render(context);
        } finally {
            graphics.pose().popPose();
        }
    }

    /** Redraws player inventory stacks that would otherwise be hidden under the inline overlay.
     *
     * @param graphics screen rendering context
     */
    private void renderPlayerInventoryItemsOverActiveOverlay(GuiGraphics graphics) {
        int overlayMenuSlot = menu.getVisibleGridSlotIndex(configuringSlotIndex);
        if (overlayMenuSlot < 0) return;

        Slot overlaySlot = this.menu.slots.get(overlayMenuSlot);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(
                menu.getGlobalGridSlot(overlaySlot.index));
        if (!(moduleStack.getItem() instanceof BaseModuleItem baseModule)) return;

        int overlayX = overlaySlot.x + this.leftPos;
        int overlayY = overlaySlot.y + this.topPos;
        for (int slotIndex = menu.getPlayerInventorySlotStart();
             slotIndex < menu.getPlayerInventorySlotEnd(); slotIndex++) {
            Slot inventorySlot = this.menu.slots.get(slotIndex);
            ItemStack itemStack = inventorySlot.getItem();
            if (itemStack.isEmpty()) continue;

            int slotX = inventorySlot.x + this.leftPos;
            int slotY = inventorySlot.y + this.topPos;
            if (baseModule.doesOverlayCoverSlot(overlayX, overlayY, slotX, slotY)) {
                renderPlayerInventoryItemBehindOverlay(graphics, itemStack, slotX, slotY,
                        overlayX, overlayY, baseModule);
            }
        }
    }

    /** Redraws an overlapped inventory item only in pixels not covered by the active overlay. */
    private void renderPlayerInventoryItemBehindOverlay(GuiGraphics graphics, ItemStack itemStack,
                                                        int slotX, int slotY, int overlayX, int overlayY,
                                                        BaseModuleItem baseModule) {
        for (int y = slotY; y < slotY + 16; y++) {
            int visibleRunStart = -1;
            for (int x = slotX; x <= slotX + 16; x++) {
                boolean visible = x < slotX + 16
                        && !baseModule.isPointInOverlay(x + 0.5, y + 0.5, overlayX, overlayY);
                if (visible && visibleRunStart < 0) {
                    visibleRunStart = x;
                } else if (!visible && visibleRunStart >= 0) {
                    renderPlayerInventoryItemInClip(graphics, itemStack, slotX, slotY,
                            visibleRunStart, y, x, y + 1);
                    visibleRunStart = -1;
                }
            }
        }
    }

    /** Draws an item stack and its count or durability decorations.
     *
     * @param graphics screen rendering context
     * @param itemStack stack to render
     * @param x screen x-coordinate
     * @param y screen y-coordinate
     */
    private void renderPlayerInventoryItem(GuiGraphics graphics, ItemStack itemStack, int x, int y) {
        graphics.renderItem(itemStack, x, y);
        graphics.renderItemDecorations(this.font, itemStack, x, y);
    }

    /** Draws an inventory item only inside the requested rectangular clip.
     *
     * @param graphics screen rendering context
     * @param itemStack stack to render
     * @param itemX item's screen x-coordinate
     * @param itemY item's screen y-coordinate
     * @param clipLeft clip rectangle left edge
     * @param clipTop clip rectangle top edge
     * @param clipRight clip rectangle right edge
     * @param clipBottom clip rectangle bottom edge
     */
    private void renderPlayerInventoryItemInClip(GuiGraphics graphics, ItemStack itemStack, int itemX, int itemY,
                                                 int clipLeft, int clipTop, int clipRight, int clipBottom) {
        if (clipLeft >= clipRight || clipTop >= clipBottom) return;

        graphics.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        renderPlayerInventoryItem(graphics, itemStack, itemX, itemY);
        graphics.disableScissor();
    }

    /** Checks whether a player inventory slot is partly obscured by the active inline module overlay.
     *
     * @param targetSlot player inventory slot to inspect
     * @return whether the slot is covered by the selected module's overlay
     */
    private boolean isPlayerSlotUnderActiveOverlay(Slot targetSlot) {
        int menuSlotIndex = this.menu.slots.indexOf(targetSlot);
        if (!menu.isPlayerInventoryMenuSlot(menuSlotIndex)
                || menu.getVisibleGridSlotIndex(configuringSlotIndex) < 0) return false;

        Slot overlaySlot = this.menu.slots.get(menu.getVisibleGridSlotIndex(configuringSlotIndex));
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return false;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(
                menu.getGlobalGridSlot(overlaySlot.index));
        if (!(moduleStack.getItem() instanceof BaseModuleItem baseModule)) return false;

        return baseModule.doesOverlayCoverSlot(overlaySlot.x, overlaySlot.y, targetSlot.x, targetSlot.y);
    }

    /** Checks whether the pointer is over the active panel or inline module overlay.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @return whether the pointer is within an active overlay
     */
    private boolean isMouseOverActiveOverlay(double mouseX, double mouseY) {
        if (isModulePanelAt(mouseX, mouseY)) return true;
        int overlayMenuSlot = menu.getVisibleGridSlotIndex(configuringSlotIndex);
        if (overlayMenuSlot < 0) return false;

        Slot slot = this.menu.slots.get(overlayMenuSlot);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return false;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(menu.getGlobalGridSlot(slot.index));
        return moduleStack.getItem() instanceof BaseModuleItem baseModule
                && baseModule.isPointInOverlayForTooltip(
                        mouseX, mouseY, slot.x + this.leftPos, slot.y + this.topPos);
    }

    /** Returns the menu supplying machine state to the inline text editor. */
    MachineInfoMenu getTextInputMenu() {
        return menu;
    }

    /** Returns the font used to draw inline text-input controls. */
    Font getTextInputFont() {
        return font;
    }

    /** Returns the left edge of the host screen for inline panel placement. */
    int getTextInputLeftPos() {
        return leftPos;
    }

    /** Returns the top edge of the host screen for inline panel placement. */
    int getTextInputTopPos() {
        return topPos;
    }

    /** Returns the width of the host screen image for inline panel placement. */
    int getTextInputImageWidth() {
        return imageWidth;
    }

    /** Adds a widget owned by the inline text editor to this screen.
     *
     * @param widget editor widget to add
     */
    void addTextInputWidget(AbstractWidget widget) {
        addRenderableWidget(widget);
    }

    /** Removes a widget owned by the inline text editor from this screen.
     *
     * @param widget editor widget to remove
     */
    void removeTextInputWidget(AbstractWidget widget) {
        renderables.remove(widget);
    }

    /** Forwards a click within the inline editor panel to the screen's widgets.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param button mouse button index
     * @return whether a screen widget handled the click
     */
    boolean clickTextInputWidgets(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Returns the local registry access needed to encode module setting values.
     *
     * @return client player's registry access, or {@code null} when no player is available
     */
    @Nullable
    RegistryAccess getTextInputRegistryAccess() {
        return minecraft == null || minecraft.player == null ? null : minecraft.player.registryAccess();
    }

    /** Plays the standard button sound for inline editor actions. */
    void playTextInputClickSound() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    /** Keeps the screen open while a module overlay or inline text editor is active.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param left screen left edge supplied by the base screen
     * @param top screen top edge supplied by the base screen
     * @param button mouse button index
     * @return whether the click should close the menu
     */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (configuringSlotIndex >= 0 || isModulePanelOpen() || lastClickWasOverlay || textInputPanel.isOpen()) {
            return false;
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    /** Routes keyboard input to the active panel or inline text editor before the base screen.
     *
     * @param keyCode keyboard key code
     * @param scanCode keyboard scan code
     * @param modifiers active keyboard modifiers
     * @return whether the key press was consumed
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isModulePanelOpen() && keyCode == 256) {
            closeModulePanel(menu.getActiveModulePanelSlot());
            return true;
        }
        if (isModulePanelOpen()) {
            Slot hoveredSlot = getSlotUnderMouse();
            int hoveredMenuSlot = hoveredSlot == null ? -1 : menu.slots.indexOf(hoveredSlot);
            if (isPlayerInventorySlot(hoveredSlot)
                    || (menu.isModulePanelSlot(hoveredMenuSlot) && hoveredSlot.isActive())) {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        if (textInputPanel.keyPressed(this, keyCode, scanCode, modifiers)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Routes typed characters to the active panel or inline text editor.
     *
     * @param chr typed character
     * @param modifiers active keyboard modifiers
     * @return whether the character input was consumed
     */
    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (isModulePanelOpen()) return true;
        if (textInputPanel.charTyped(this, chr, modifiers)) return true;
        return super.charTyped(chr, modifiers);
    }

    /** Dispatches pointer clicks to panel controls, inline overlays, or ordinary menu slots.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param button mouse button index
     * @return whether the click was consumed
     */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (configuringSlotIndex < 0 && this.isDragging()) {
            this.setDragging(false);
        }

        if (isModulePanelOpen()) {
            ModulePanel panel = menu.getActiveModulePanel();
            ModulePanelClientView view = panel == null ? null : ModulePanelClientRegistry.getView(panel);
            ModulePanelClientView.Context context = createModulePanelContext(null, mouseX, mouseY, button);
            if (view != null && context != null && view.mouseClicked(context)) {
                lastClickWasOverlay = true;
                modulePanelClosedOnClick = !isModulePanelOpen();
                return true;
            }
            if (isModulePanelAt(mouseX, mouseY)) {
                if (isModulePanelSlotAt(mouseX, mouseY)) {
                    lastClickWasOverlay = false;
                    return super.mouseClicked(mouseX, mouseY, button);
                }
                lastClickWasOverlay = true;
                return true;
            }
            if (isPlayerInventorySlotAt(mouseX, mouseY)) {
                lastClickWasOverlay = false;
                return super.mouseClicked(mouseX, mouseY, button);
            }
            lastClickWasOverlay = true;
            return true;
        }

        Boolean textInputClickHandled = textInputPanel.mouseClicked(this, mouseX, mouseY, button);
        if (textInputClickHandled != null) {
            lastClickWasOverlay = true;
            return textInputClickHandled;
        }

        int overlayMenuSlot = menu.getVisibleGridSlotIndex(configuringSlotIndex);
        if (overlayMenuSlot >= 0) {
            Slot slot = this.menu.slots.get(overlayMenuSlot);
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();

            if (blockEntity != null) {
                int globalSlotIndex = menu.getGlobalGridSlot(slot.index);
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlotIndex);
                int slotX = slot.x + this.leftPos;
                int slotY = slot.y + this.topPos;

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    boolean insideOverlay = baseModule.isPointInOverlay(mouseX, mouseY, slotX, slotY);

                    if (insideOverlay) {
                        lastClickWasOverlay = true;
                        this.setDragging(false);

                        if (baseModule instanceof TankModuleItem
                                && mouseX >= slotX && mouseX < slotX + 16
                                && mouseY >= slotY && mouseY < slotY + 16) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                ItemStack carried = menu.getCarried();
                                ServerboundTankModuleActionPacket.Action action =
                                        ServerboundTankModuleActionPacket.getCenterButtonAction(
                                                button, Screen.hasShiftDown(), carried);
                                if (action != null) {
                                    PacketDistributor.sendToServer(new ServerboundTankModuleActionPacket(
                                            blockEntity.getBlockPos(), globalSlotIndex, action.id()));
                                }
                            }
                            return true;
                        }

                        if (baseModule.isRedstoneControlButton(mouseX, mouseY, slotX, slotY)) {
                            if (button == 0 && this.minecraft != null && this.minecraft.player != null) {
                                boolean reverse = baseModule.isShiftHeld();
                                this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                        net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                                baseModule.cycleRedstoneControlMode(moduleStack, reverse);
                                var setting = baseModule.getRedstoneControlModeSetting();
                                PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                                        blockEntity.getBlockPos(), globalSlotIndex, setting.id(),
                                        setting.encodeValue(baseModule.getRedstoneControlMode(moduleStack).getId(),
                                                this.minecraft.player.registryAccess())));
                            }
                            return true;
                        }

                        if (button == 1 && baseModule.supportsRedstoneControlSourceSelection()) {
                            GridDirection sourceDirection = baseModule.getClickedRedstoneControlSourceBadge(
                                    slotX, slotY, mouseX, mouseY, blockEntity, globalSlotIndex);
                            if (sourceDirection != null && baseModule.isRedstoneControlSource(
                                    blockEntity, globalSlotIndex, sourceDirection)) {
                                if (this.minecraft != null && this.minecraft.player != null) {
                                    this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                            net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                                }
                                baseModule.toggleRedstoneControlSource(moduleStack, blockEntity,
                                        globalSlotIndex, sourceDirection);
                                PacketDistributor.sendToServer(new ServerboundToggleRedstoneControlSourcePacket(
                                        globalSlotIndex, sourceDirection, blockEntity.getBlockPos()));
                                return true;
                            }
                        }

                        // ITextInputModule: open inline text input panel on center slot click
                        if (moduleStack.getItem() instanceof ITextInputModule &&
                                mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                        net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                            }
                            textInputPanel.open(this, globalSlotIndex);
                            return true;
                        }

                        ModulePanel panel = menu.getModulePanel(globalSlotIndex);
                        if (panel != null && ModulePanelClientRegistry.getView(panel) != null
                                && mouseX >= slotX && mouseX < slotX + 16
                                && mouseY >= slotY && mouseY < slotY + 16) {
                            openModulePanel(globalSlotIndex, panel.getInitialState());
                            return true;
                        }

                        if (baseModule instanceof GridModuleBase gridModule && gridModule.hasConfigSlot() &&
                                gridModule.useDefaultConfigSlotClick() &&
                                mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                ItemStack carried = this.minecraft.player.containerMenu.getCarried();
                                ItemStack ghostCopy = carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1);

                                gridModule.sendConfigItemSettingUpdate(ghostCopy, blockEntity, globalSlotIndex);
                            }
                            return true;
                        }

                        // Consume the click on the close button and play sound, deferring close to mouseReleased
                        if (baseModule.isCloseButton(mouseX, mouseY, slotX, slotY)) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                this.minecraft.player.playNotifySound(
                                        SoundEvents.UI_BUTTON_CLICK.value(),
                                        net.minecraft.sounds.SoundSource.PLAYERS,
                                        0.5F,
                                        1.0F
                                );
                            }
                            return true;
                        }

                        baseModule.handleCustomClick(mouseX, mouseY, slotX, slotY, moduleStack, blockEntity,
                                globalSlotIndex, this.minecraft);
                        return true;
                    }
                }
            }
        }

        lastClickWasOverlay = false;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Routes pointer dragging to an open module panel before the base screen.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param button mouse button being dragged
     * @param dragX horizontal drag distance
     * @param dragY vertical drag distance
     * @return whether the drag was consumed
     */
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (isModulePanelOpen()) {
            ModulePanel panel = menu.getActiveModulePanel();
            ModulePanelClientView view = panel == null ? null : ModulePanelClientRegistry.getView(panel);
            ModulePanelClientView.Context context = createModulePanelContext(null, mouseX, mouseY, button);
            if (view != null && context != null && view.mouseDragged(context)) {
                lastClickWasOverlay = true;
                return true;
            }
            if (lastClickWasOverlay && isModulePanelAt(mouseX, mouseY)) return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    /** Completes panel interactions and closes the inline overlay when its close control is released.
     *
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param button released mouse button
     * @return whether the release was consumed
     */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (modulePanelClosedOnClick) {
            modulePanelClosedOnClick = false;
            lastClickWasOverlay = false;
            return true;
        }
        if (isModulePanelOpen()) {
            ModulePanel panel = menu.getActiveModulePanel();
            ModulePanelClientView view = panel == null ? null : ModulePanelClientRegistry.getView(panel);
            ModulePanelClientView.Context context = createModulePanelContext(null, mouseX, mouseY, button);
            boolean handled = view != null && context != null && view.mouseReleased(context);
            lastClickWasOverlay = false;
            if (handled) return true;
            return super.mouseReleased(mouseX, mouseY, button);
        }

        boolean handled;
        int overlayMenuSlot = menu.getVisibleGridSlotIndex(configuringSlotIndex);
        if (overlayMenuSlot >= 0 && lastClickWasOverlay) {
            Slot slot = this.menu.slots.get(overlayMenuSlot);
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(
                        menu.getGlobalGridSlot(slot.index));
                int slotX = slot.x + this.leftPos;
                int slotY = slot.y + this.topPos;

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    if (baseModule.isCloseButton(mouseX, mouseY, slotX, slotY)) {
                        configuringSlotIndex = -1;
                        updateModuleSettingTarget(-1);
                    }
                }
            }
            lastClickWasOverlay = false;
            handled = true; // Consumes the mouse release so vanilla never processes a slot click or drop!
        } else {
            lastClickWasOverlay = false;
            handled = super.mouseReleased(mouseX, mouseY, button);
        }

        if (lockToggleButton != null && this.getFocused() == lockToggleButton.button()) {
            this.clearFocus();
        }
        return handled;
    }

    /** Applies menu-slot input while preventing interactions with slots covered by active overlays.
     *
     * @param slot clicked slot, if any
     * @param slotId menu slot index
     * @param mouseButton mouse button or quick-craft state
     * @param type type of menu click
     */
    @SuppressWarnings("DataFlowIssue")//that of nullable warning for "slot" is annoying and nothing to worry about
    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int mouseButton, @NotNull ClickType type) {
        // Block all slot interactions when text input panel is active
        if (textInputPanel.isOpen()) {
            return;
        }
        int globalSlotId = slotId >= 0 && slotId < menu.getGridSize()
                ? menu.getGlobalGridSlot(slotId) : -1;

        if (isModulePanelOpen() && type == ClickType.QUICK_CRAFT) {
            int quickCraftHeader = AbstractContainerMenu.getQuickcraftHeader(mouseButton);
            if (quickCraftHeader != 1) {
                super.slotClicked(slot, slotId, mouseButton, type);
                return;
            }
            if (isPlayerInventorySlot(slot)
                    || (menu.isModulePanelSlot(slotId) && slot != null && slot.isActive())) {
                super.slotClicked(slot, slotId, mouseButton, type);
            }
            return;
        }

        if (isModulePanelOpen()) {
            if (isPlayerInventorySlot(slot)
                    || (menu.isModulePanelSlot(slotId) && slot != null && slot.isActive())) {
                super.slotClicked(slot, slotId, mouseButton, type);
            }
            return;
        }

        // Keep drag interactions out of slots occupied by the active overlay controls.
        if (type == ClickType.QUICK_CRAFT) {
            if (configuringSlotIndex >= 0 && slotId >= 0 && slotId < menu.getGridSize()
                    && isSlotInActiveOverlay(slotId)) {
                return;
            }
            super.slotClicked(slot, slotId, mouseButton, type);
            return;
        }

        // Ignore underlying inventory slot clicks if the click originated inside the overlay
        if (configuringSlotIndex >= 0 && lastClickWasOverlay) {
            return;
        }

        // Allow player inventory interactions while the module config overlay is open
        if (configuringSlotIndex >= 0 && isPlayerInventorySlot(slot)) {
            super.slotClicked(slot, slotId, mouseButton, type);
            return;
        }

        // Prevent container interaction if the slot is hidden under the active config overlay
        if (configuringSlotIndex >= 0 && slotId >= 0 && isSlotInActiveOverlay(slotId)) {
            return;
        }

        // Keep the active module slot reserved unless the module exposes an interactive inventory slot.
        if (configuringSlotIndex >= 0 && globalSlotId == configuringSlotIndex) {
            MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity == null) {
                return;
            }
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlotId);
            if (!(moduleStack.getItem() instanceof IModuleInventoryAccess inventoryAccess)
                    || inventoryAccess.getInventoryInteractionMode()
                    == IModuleInventoryAccess.InteractionMode.NONE) {
                return;
            }
        }

        if (slot != null && globalSlotId >= 0) {
            MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlotId);

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    if (baseModule.opensInlineOverlay()) {
                        if (configuringSlotIndex != globalSlotId) {
                            IModuleInventoryAccess inventoryAccess = moduleStack.getItem()
                                    instanceof IModuleInventoryAccess access ? access : null;
                            if (inventoryAccess != null
                                    && inventoryAccess.getInventoryInteractionMode()
                                    == IModuleInventoryAccess.InteractionMode.INLINE_AND_DIRECT
                                    && this.minecraft != null && this.minecraft.player != null) {
                                ItemStack carried = this.minecraft.player.containerMenu.getCarried();
                                if (!inventoryAccess.isItemValidForInventorySlot(carried, blockEntity, globalSlotId)) {
                                    this.minecraft.player.playNotifySound(
                                            SoundEvents.UI_BUTTON_CLICK.value(),
                                            net.minecraft.sounds.SoundSource.PLAYERS,
                                            0.5F,
                                            1.0F
                                    );
                                    configuringSlotIndex = globalSlotId;
                                    updateModuleSettingTarget(globalSlotId);
                                    return;
                                }
                            } else {
                                if (this.minecraft != null && this.minecraft.player != null) {
                                    this.minecraft.player.playNotifySound(
                                            SoundEvents.UI_BUTTON_CLICK.value(),
                                            net.minecraft.sounds.SoundSource.PLAYERS,
                                            0.5F,
                                            1.0F
                                    );
                                }
                                configuringSlotIndex = globalSlotId;
                                updateModuleSettingTarget(globalSlotId);
                                return;
                            }
                        } else {
                            IModuleInventoryAccess inventoryAccess = moduleStack.getItem()
                                    instanceof IModuleInventoryAccess access ? access : null;
                            if (inventoryAccess == null
                                    || inventoryAccess.getInventoryInteractionMode()
                                    == IModuleInventoryAccess.InteractionMode.NONE) {
                                return;
                            }
                            super.slotClicked(slot, slotId, mouseButton, type);
                            return;
                        }
                    }
                }

                if (moduleStack.getItem() instanceof IConfigurableModule) {
                    if (this.minecraft != null && this.minecraft.player != null) {
                        this.minecraft.player.playNotifySound(
                                SoundEvents.UI_BUTTON_CLICK.value(),
                                net.minecraft.sounds.SoundSource.PLAYERS,
                                0.5F,
                                1.0F
                        );
                    }
                    PacketDistributor.sendToServer(new ServerboundOpenModuleConfigPacket(
                            globalSlotId, blockEntity.getBlockPos()));
                    return;
                }
            }
        }

        configuringSlotIndex = -1;
        updateModuleSettingTarget(-1);

        super.slotClicked(slot, slotId, mouseButton, type);
    }
}