package com.thextrunner.praeteritum_futurum.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thextrunner.praeteritum_futurum.api.module.IModuleOverviewTooltip;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.client.ModulePanelClientRegistry;
import com.thextrunner.praeteritum_futurum.item.custom.GridModuleBase;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.network.ServerboundOpenModuleConfigPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModulePanelStatePacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingTargetPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleRedstoneControlSourcePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
 * Renders the 27-slot module grid with module overlays, player inventory slots, machine access
 * controls, and module tooltips. Overlay controls capture clicks in their bounds; uncovered slots
 * remain interactive when their slot handlers allow it.
 */
public class MachineInfoScreen extends AbstractContainerScreen<MachineInfoMenu> {
    /** GUI texture — uses the vanilla shulker box texture as the base. */
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/shulker_box.png");
    private int configuringSlotIndex = -1;
    private boolean lastClickWasOverlay = false;
    private boolean modulePanelClosedOnClick;

    private MachineAccessLockButton lockToggleButton;

    private final MachineInfoTextInputPanel textInputPanel = new MachineInfoTextInputPanel();

    public MachineInfoScreen(MachineInfoMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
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

    private void updateModuleSettingTarget(int moduleSlot) {
        int target = moduleSlot;
        if (!menu.setActiveModuleSettingTarget(moduleSlot)) {
            target = -1;
            menu.setActiveModuleSettingTarget(-1);
        }
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingTargetPacket(menu.getBlockPos(), target));
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;

        guiGraphics.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight);
    }

    private boolean isSlotInActiveOverlay(int slotIndex) {
        if (isModulePanelCoveringSlot(slotIndex)) return true;
        if (configuringSlotIndex < 0 || configuringSlotIndex >= 27) return false;
        Slot slot = this.menu.slots.get(configuringSlotIndex);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return false;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot.index);
        if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
            if (baseModule.shouldHideSlot(configuringSlotIndex, slotIndex)) return true;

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

    @Override
    protected void renderSlot(@NotNull GuiGraphics graphics, @NotNull Slot slot) {
        int menuSlotIndex = menu.slots.indexOf(slot);
        if (menu.isModulePanelSlot(menuSlotIndex) || isModulePanelCoveringSlot(menuSlotIndex)) return;
        if (menuSlotIndex < 27 && isSlotInActiveOverlay(menuSlotIndex)) {
            return;
        }

        // Keep player inventory items from rendering over any active module overlay controls.
        boolean hideItem = isPlayerSlotUnderActiveOverlay(slot);
        if (menuSlotIndex < 27) {
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(menuSlotIndex);
                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    hideItem = baseModule.hidesSlotItemInMachineScreen(moduleStack, blockEntity, menuSlotIndex);
                }
            }
        }

        if (hideItem) {
            // Temporarily clear the slot item so super.renderSlot() only draws the background
            ItemStack saved = slot.getItem();
            slot.set(ItemStack.EMPTY);
            super.renderSlot(graphics, slot);
            slot.set(saved); // Restore the item
        } else {
            super.renderSlot(graphics, slot);
        }

        // Skip rendering the module overlay for the slot that currently has the config overlay open
        if (menuSlotIndex < 27 && menuSlotIndex != configuringSlotIndex) {
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(menuSlotIndex);
                com.thextrunner.praeteritum_futurum.client.ModuleScreenRenderer.renderModuleOverlay(graphics, slot, moduleStack, blockEntity);
            }
        }
    }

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

    private boolean isModulePanelAt(double mouseX, double mouseY) {
        return menu.isModulePanelOpen()
                && menu.getActiveModulePanel().getBounds().contains(mouseX, mouseY, leftPos, topPos);
    }

    private boolean isModulePanelOpen() {
        return menu.isModulePanelOpen();
    }

    private boolean isModulePanelSlotAt(double mouseX, double mouseY) {
        for (int slotIndex = MachineInfoMenu.PLAYER_INVENTORY_SLOT_END;
             slotIndex < menu.slots.size(); slotIndex++) {
            Slot slot = menu.slots.get(slotIndex);
            if (!menu.isModulePanelSlot(slotIndex) || !slot.isActive()) continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) return true;
        }
        return false;
    }

    private boolean isPlayerInventorySlotAt(double mouseX, double mouseY) {
        for (int slotIndex = MachineInfoMenu.PLAYER_INVENTORY_SLOT_START;
             slotIndex < MachineInfoMenu.PLAYER_INVENTORY_SLOT_END; slotIndex++) {
            Slot slot = menu.slots.get(slotIndex);
            if (!slot.isActive()) continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) return true;
        }
        return false;
    }

    private boolean isPlayerInventorySlot(@Nullable Slot slot) {
        return slot != null && menu.isPlayerInventoryMenuSlot(menu.slots.indexOf(slot));
    }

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

    private void setModulePanelState(int moduleSlot, int state) {
        menu.setModulePanelState(moduleSlot, true, state);
        PacketDistributor.sendToServer(new ServerboundSetModulePanelStatePacket(
                menu.getBlockPos(), moduleSlot, true, state));
    }

    private void closeModulePanel(int moduleSlot) {
        int state = menu.getActiveModulePanelState();
        menu.setModulePanelState(moduleSlot, false, state);
        PacketDistributor.sendToServer(new ServerboundSetModulePanelStatePacket(
                menu.getBlockPos(), moduleSlot, false, state));
    }

    private void openModulePanel(int moduleSlot, int state) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        menu.setModulePanelState(moduleSlot, true, state);
        PacketDistributor.sendToServer(new ServerboundSetModulePanelStatePacket(
                menu.getBlockPos(), moduleSlot, true, state));
    }

    @Override
    protected void init() {
        super.init();

        int btnX = this.leftPos + this.imageWidth - 19;
        int btnY = this.topPos + 4;
        lockToggleButton = new MachineAccessLockButton(this.menu, this.minecraft, btnX, btnY);
        this.addRenderableWidget(lockToggleButton.button());

        textInputPanel.reinitialize(this);
    }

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

        if (configuringSlotIndex >= 0 && configuringSlotIndex < 27) {
            Slot slot = this.menu.slots.get(configuringSlotIndex);

            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot.index);
                int renderX = slot.x + this.leftPos;
                int renderY = slot.y + this.topPos;

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    // Set overlay slot index so border-aware rendering and adjacent-module detection work
                    baseModule.setOverlaySlotIndex(configuringSlotIndex);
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
                            mouseX, mouseY, configuringSlotIndex);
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

    private int getHoveredModuleSlotIndex() {
        Slot hoveredSlot = getSlotUnderMouse();
        if (hoveredSlot == null) return -1;

        int slotIndex = menu.slots.indexOf(hoveredSlot);
        int moduleSlotCount = Math.min(MachineFrameworkBlockEntity.GRID_SIZE, menu.slots.size());
        return slotIndex >= 0 && slotIndex < moduleSlotCount ? slotIndex : -1;
    }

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

    private void renderPlayerInventoryItemsOverActiveOverlay(GuiGraphics graphics) {
        if (configuringSlotIndex < 0 || configuringSlotIndex >= 27) return;

        Slot overlaySlot = this.menu.slots.get(configuringSlotIndex);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(overlaySlot.index);
        if (!(moduleStack.getItem() instanceof BaseModuleItem baseModule)) return;

        int overlayX = overlaySlot.x + this.leftPos;
        int overlayY = overlaySlot.y + this.topPos;
        for (int slotIndex = MachineInfoMenu.PLAYER_INVENTORY_SLOT_START;
             slotIndex < MachineInfoMenu.PLAYER_INVENTORY_SLOT_END; slotIndex++) {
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

    private void renderPlayerInventoryItem(GuiGraphics graphics, ItemStack itemStack, int x, int y) {
        graphics.renderItem(itemStack, x, y);
        graphics.renderItemDecorations(this.font, itemStack, x, y);
    }

    private void renderPlayerInventoryItemInClip(GuiGraphics graphics, ItemStack itemStack, int itemX, int itemY,
                                                 int clipLeft, int clipTop, int clipRight, int clipBottom) {
        if (clipLeft >= clipRight || clipTop >= clipBottom) return;

        graphics.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        renderPlayerInventoryItem(graphics, itemStack, itemX, itemY);
        graphics.disableScissor();
    }

    private boolean isPlayerSlotUnderActiveOverlay(Slot targetSlot) {
        int menuSlotIndex = this.menu.slots.indexOf(targetSlot);
        if (!menu.isPlayerInventoryMenuSlot(menuSlotIndex)
                || configuringSlotIndex < 0 || configuringSlotIndex >= 27) return false;

        Slot overlaySlot = this.menu.slots.get(configuringSlotIndex);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return false;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(overlaySlot.index);
        if (!(moduleStack.getItem() instanceof BaseModuleItem baseModule)) return false;

        return baseModule.doesOverlayCoverSlot(overlaySlot.x, overlaySlot.y, targetSlot.x, targetSlot.y);
    }

    private boolean isMouseOverActiveOverlay(double mouseX, double mouseY) {
        if (isModulePanelAt(mouseX, mouseY)) return true;
        if (configuringSlotIndex < 0 || configuringSlotIndex >= 27) return false;

        Slot slot = this.menu.slots.get(configuringSlotIndex);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) return false;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot.index);
        return moduleStack.getItem() instanceof BaseModuleItem baseModule
                && baseModule.isPointInOverlayForTooltip(
                        mouseX, mouseY, slot.x + this.leftPos, slot.y + this.topPos);
    }

    MachineInfoMenu getTextInputMenu() {
        return menu;
    }

    Font getTextInputFont() {
        return font;
    }

    int getTextInputLeftPos() {
        return leftPos;
    }

    int getTextInputTopPos() {
        return topPos;
    }

    int getTextInputImageWidth() {
        return imageWidth;
    }

    void addTextInputWidget(AbstractWidget widget) {
        addRenderableWidget(widget);
    }

    void removeTextInputWidget(AbstractWidget widget) {
        renderables.remove(widget);
    }

    boolean clickTextInputWidgets(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Nullable
    RegistryAccess getTextInputRegistryAccess() {
        return minecraft == null || minecraft.player == null ? null : minecraft.player.registryAccess();
    }

    void playTextInputClickSound() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (configuringSlotIndex >= 0 || isModulePanelOpen() || lastClickWasOverlay || textInputPanel.isOpen()) {
            return false;
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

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

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (isModulePanelOpen()) return true;
        if (textInputPanel.charTyped(this, chr, modifiers)) return true;
        return super.charTyped(chr, modifiers);
    }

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

        if (configuringSlotIndex >= 0 && configuringSlotIndex < 27) {
            Slot slot = this.menu.slots.get(configuringSlotIndex);
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();

            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot.index);
                int slotX = slot.x + this.leftPos;
                int slotY = slot.y + this.topPos;

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    boolean insideOverlay = baseModule.isPointInOverlay(mouseX, mouseY, slotX, slotY);

                    if (insideOverlay) {
                        lastClickWasOverlay = true;
                        this.setDragging(false);

                        if (baseModule.isRedstoneControlButton(mouseX, mouseY, slotX, slotY)) {
                            if (button == 0 && this.minecraft != null && this.minecraft.player != null) {
                                boolean reverse = baseModule.isShiftHeld();
                                this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                        net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                                baseModule.cycleRedstoneControlMode(moduleStack, reverse);
                                var setting = baseModule.getRedstoneControlModeSetting();
                                PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                                        blockEntity.getBlockPos(), slot.index, setting.id(),
                                        setting.encodeValue(baseModule.getRedstoneControlMode(moduleStack).getId(),
                                                this.minecraft.player.registryAccess())));
                            }
                            return true;
                        }

                        if (button == 1 && baseModule.supportsRedstoneControlSourceSelection()) {
                            GridDirection sourceDirection = baseModule.getClickedRedstoneControlSourceBadge(
                                    slotX, slotY, mouseX, mouseY, blockEntity, slot.index);
                            if (sourceDirection != null && baseModule.isRedstoneControlSource(
                                    blockEntity, slot.index, sourceDirection)) {
                                if (this.minecraft != null && this.minecraft.player != null) {
                                    this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                            net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                                }
                                baseModule.toggleRedstoneControlSource(moduleStack, blockEntity,
                                        slot.index, sourceDirection);
                                PacketDistributor.sendToServer(new ServerboundToggleRedstoneControlSourcePacket(
                                        slot.index, sourceDirection, blockEntity.getBlockPos()));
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
                            textInputPanel.open(this, slot.index);
                            return true;
                        }

                        ModulePanel panel = menu.getModulePanel(slot.index);
                        if (panel != null && ModulePanelClientRegistry.getView(panel) != null
                                && mouseX >= slotX && mouseX < slotX + 16
                                && mouseY >= slotY && mouseY < slotY + 16) {
                            openModulePanel(slot.index, panel.getInitialState());
                            return true;
                        }

                        if (baseModule instanceof GridModuleBase gridModule && gridModule.hasConfigSlot() &&
                                gridModule.useDefaultConfigSlotClick() &&
                                mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                ItemStack carried = this.minecraft.player.containerMenu.getCarried();
                                ItemStack ghostCopy = carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1);

                                gridModule.sendConfigItemSettingUpdate(ghostCopy, blockEntity, slot.index);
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

                        baseModule.handleCustomClick(mouseX, mouseY, slotX, slotY, moduleStack, blockEntity, slot.index, this.minecraft);
                        return true;
                    }
                }
            }
        }

        lastClickWasOverlay = false;
        return super.mouseClicked(mouseX, mouseY, button);
    }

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
        if (configuringSlotIndex >= 0 && configuringSlotIndex < 27 && lastClickWasOverlay) {
            Slot slot = this.menu.slots.get(configuringSlotIndex);
            MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot.index);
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

    @SuppressWarnings("DataFlowIssue")//that of nullable warning for "slot" is annoying and nothing to worry about
    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int mouseButton, @NotNull ClickType type) {
        // Block all slot interactions when text input panel is active
        if (textInputPanel.isOpen()) {
            return;
        }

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
            if (configuringSlotIndex >= 0 && slotId >= 0 && slotId < 27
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
        if (configuringSlotIndex >= 0 && slotId == configuringSlotIndex) {
            MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity == null) {
                return;
            }
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slotId);
            if (!(moduleStack.getItem() instanceof BaseModuleItem baseModule)
                    || !baseModule.allowsCenterSlotInteraction()) {
                return;
            }
        }

        if (slot != null && slotId >= 0 && slotId < 27) {
            MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity != null) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slotId);

                if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
                    if (baseModule.opensInlineOverlay()) {
                        if (configuringSlotIndex != slotId) {
                            // If the module has an interactable inventory slot and the player is
                            // holding a valid item for it, place the item directly instead of
                            // opening the config overlay — this makes the behavior consistent
                            // regardless of whether the overlay was already open.
                            if (baseModule.hasInteractableInventorySlot() && this.minecraft != null && this.minecraft.player != null) {
                                ItemStack carried = this.minecraft.player.containerMenu.getCarried();
                                if (!baseModule.isItemValidForSlot(carried, blockEntity, slotId)) {
                                    this.minecraft.player.playNotifySound(
                                            SoundEvents.UI_BUTTON_CLICK.value(),
                                            net.minecraft.sounds.SoundSource.PLAYERS,
                                            0.5F,
                                            1.0F
                                    );
                                    configuringSlotIndex = slotId;
                                    updateModuleSettingTarget(slotId);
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
                                configuringSlotIndex = slotId;
                                updateModuleSettingTarget(slotId);
                                return;
                            }
                        }
                        // Overlay already open — if the module allows center slot interaction,
                        // let the click through so the player can interact with the module's inventory slot
                        if (!baseModule.allowsCenterSlotInteraction()) {
                            return;
                        }
                        // Otherwise, fall through to super.slotClicked() below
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
                    PacketDistributor.sendToServer(new ServerboundOpenModuleConfigPacket(slotId, blockEntity.getBlockPos()));
                    return;
                }
            }
        }

        configuringSlotIndex = -1;
        updateModuleSettingTarget(-1);

        super.slotClicked(slot, slotId, mouseButton, type);
    }
}