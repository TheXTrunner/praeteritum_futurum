package com.thextrunner.praeteritum_futurum.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.client.ModulePanelClientRegistry;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundOpenModuleConfigPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModulePanelStatePacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingTargetPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundCycleRedstoneControlPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleMachinePublicPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleRedstoneControlSourcePacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.ChatFormatting;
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

    // Lock toggle button
    private Button lockToggleButton;

    // Inline text input panel state (for ITextInputModule implementations)
    private EditBox textInputField = null;
    private Button textInputSaveButton = null;
    private Button textInputClearButton = null;
    private int textInputSlotIndex = -1;
    private String textInputExistingText = "";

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

        // Add the public/private lock toggle button in the top-right area of the GUI
        int btnX = this.leftPos + this.imageWidth - 19;
        int btnY = this.topPos + 4;

        boolean isPublic = this.menu.isPublicForDisplay();

        lockToggleButton = Button.builder(
                Component.literal(isPublic ? "\uD83D\uDD13" : "\uD83D\uDD12"),  // Open padlock (public) / Closed padlock (private)
                btn -> onLockToggle()
        ).bounds(btnX, btnY, 12, 12)
         .build();
        lockToggleButton.active = this.menu.canChangeAccessForDisplay();
        this.addRenderableWidget(lockToggleButton);

        // If text input panel was active, re-create the widgets after screen resize/reinit
        if (textInputSlotIndex >= 0) {
            setupTextInputPanel();
        }
    }

    private void onLockToggle() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }

        PacketDistributor.sendToServer(new ServerboundToggleMachinePublicPacket(menu.getBlockPos()));

    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (lockToggleButton != null) {
            lockToggleButton.setMessage(Component.literal(menu.isPublicForDisplay() ? "\uD83D\uDD13" : "\uD83D\uDD12"));
            lockToggleButton.visible = configuringSlotIndex < 0 && !isModulePanelOpen() && textInputSlotIndex < 0;
            lockToggleButton.active = lockToggleButton.visible && menu.canChangeAccessForDisplay();
        }
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity != null) {
            if (configuringSlotIndex < 0 && !isModulePanelOpen() && textInputSlotIndex < 0) {
                com.thextrunner.praeteritum_futurum.client.ModuleScreenRenderer.renderModuleFlowIndicators(
                        guiGraphics, this.menu.slots, blockEntity, this.leftPos, this.topPos);
            }
            com.thextrunner.praeteritum_futurum.client.ModuleScreenRenderer.renderModuleStatusIndicators(
                    guiGraphics, this.menu.slots, blockEntity, this.leftPos, this.topPos);
        }
        java.util.List<Component> overlayTooltip = java.util.List.of();

        // Render tooltip for the lock toggle button
        if (configuringSlotIndex < 0 && !isModulePanelOpen() && textInputSlotIndex < 0
                && lockToggleButton != null && lockToggleButton.isMouseOver(mouseX, mouseY)) {
            if (blockEntity != null) {
                boolean isPublic = menu.isPublicForDisplay();
                guiGraphics.renderComponentTooltip(this.font, java.util.List.of(
                        Component.translatable("tooltip.praeteritum_futurum.machine_access.title")
                                .withStyle(ChatFormatting.AQUA),
                        Component.translatable("tooltip.praeteritum_futurum.machine_owner",
                                blockEntity.getOwnerName().isBlank()
                                        ? Component.translatable("tooltip.praeteritum_futurum.unknown_owner")
                                        : Component.literal(blockEntity.getOwnerName()))
                                .withStyle(ChatFormatting.GRAY),
                        Component.translatable(isPublic
                                ? "tooltip.praeteritum_futurum.machine_public"
                                : "tooltip.praeteritum_futurum.machine_private")
                                .withStyle(isPublic ? ChatFormatting.GREEN : ChatFormatting.RED),
                        Component.translatable("tooltip.praeteritum_futurum.machine_access.change_permission")
                                .withStyle(ChatFormatting.GOLD)
                ), mouseX, mouseY);
            }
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
                java.util.List<Component> panelTooltip = view.getTooltip(context);
                if (!panelTooltip.isEmpty()) {
                    guiGraphics.renderComponentTooltip(this.font, panelTooltip, mouseX, mouseY);
                }
            }
        } else if (!isMouseOverActiveOverlay(mouseX, mouseY)) {
            this.renderTooltip(guiGraphics, mouseX, mouseY);
        }

        // Render the inline text input panel overlay ON TOP of everything else
        if (textInputField != null && textInputSlotIndex >= 0 && textInputSlotIndex < 27) {
            renderTextInputPanel(guiGraphics);
            if (textInputClearButton != null && textInputClearButton.isMouseOver(mouseX, mouseY)) {
                guiGraphics.renderComponentTooltip(this.font, java.util.List.of(
                        Component.translatable("screen.praeteritum_futurum.text_input.clear_name")
                                .withStyle(ChatFormatting.AQUA),
                        Component.translatable("screen.praeteritum_futurum.text_input.clear_name.description")
                                .withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
            } else if (textInputSaveButton != null && textInputSaveButton.isMouseOver(mouseX, mouseY)) {
                guiGraphics.renderComponentTooltip(this.font, java.util.List.of(
                        Component.translatable("screen.praeteritum_futurum.text_input.save_name")
                                .withStyle(ChatFormatting.AQUA),
                        Component.translatable("screen.praeteritum_futurum.text_input.save_name.description")
                                .withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
            }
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
        super.renderTooltip(guiGraphics, mouseX, mouseY);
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
                && baseModule.isPointInOverlay(mouseX, mouseY, slot.x + this.leftPos, slot.y + this.topPos);
    }

    /**
     * Sets up the inline text input panel widgets (EditBox, Save, Clear buttons).
     * Positioned above the machine GUI menu so it doesn't intersect the module grid.
     */
    private void setupTextInputPanel() {
        // Remove any existing text input widgets first (but keep other widgets)
        removeTextInputWidgets();

        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) { closeTextInputPanel(); return; }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(textInputSlotIndex);
        if (!(moduleStack.getItem() instanceof ITextInputModule textModule)) { closeTextInputPanel(); return; }

        // Panel positioned above the machine GUI
        // The machine GUI is centered: leftPos = (width - 176) / 2, topPos = (height - 166) / 2
        int panelWidth = 200;
        int panelHeight = 26;
        int panelX = this.leftPos + (this.imageWidth - panelWidth) / 2; // centered on the GUI
        int panelY = this.topPos - panelHeight - 6; // 6px above the GUI

        // Save and Clear buttons — compact, positioned to the right
        int btnWidth = 36;
        int btnHeight = 16;
        int btnY = panelY + (panelHeight - btnHeight) / 2; // vertically centered in panel

        textInputSaveButton = Button.builder(
                        Component.translatable("screen.praeteritum_futurum.text_input.save"),
                        btn -> saveTextInput())
                .bounds(panelX + panelWidth - btnWidth - 4, btnY, btnWidth, btnHeight)
                .build();
        this.addRenderableWidget(textInputSaveButton);

        textInputClearButton = Button.builder(
                        Component.translatable("screen.praeteritum_futurum.text_input.clear"),
                        btn -> clearTextInput())
                .bounds(panelX + panelWidth - btnWidth * 2 - 8, btnY, btnWidth, btnHeight)
                .build();
        this.addRenderableWidget(textInputClearButton);

        // Text input field — fills the remaining space to the left of the buttons
        int fieldX = panelX + 4;
        int fieldY = panelY + (panelHeight - 16) / 2; // vertically centered
        int fieldWidth = panelWidth - btnWidth * 2 - 16; // space between buttons and field

        textInputField = new EditBox(this.font, fieldX, fieldY, fieldWidth, 16, Component.empty());
        Component hint = textModule.getTextInputHint();
        if (hint != null) {
            textInputField.setHint(hint);
        }
        textInputField.setFilter(s -> s.length() <= textModule.getMaxTextLength());
        textInputField.setBordered(true);
        textInputField.setValue(textInputExistingText);
        textInputField.setResponder(this::onTextInputChanged);
        this.addRenderableWidget(textInputField);

        // Set focus AFTER adding to renderables so the EditBox can receive keyboard input
        textInputField.setFocused(true);
        updateTextInputSaveButtonState();
    }

    /**
     * Removes only the text input panel widgets from the renderables list.
     */
    private void removeTextInputWidgets() {
        if (textInputField != null) {
            this.renderables.remove(textInputField);
            textInputField = null;
        }
        if (textInputSaveButton != null) {
            this.renderables.remove(textInputSaveButton);
            textInputSaveButton = null;
        }
        if (textInputClearButton != null) {
            this.renderables.remove(textInputClearButton);
            textInputClearButton = null;
        }
    }

    /**
     * Renders the text input panel overlay (dark background + label).
     * Positioned above the machine GUI menu.
     */
    private void renderTextInputPanel(GuiGraphics guiGraphics) {
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) { closeTextInputPanel(); return; }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(textInputSlotIndex);
        if (!(moduleStack.getItem() instanceof ITextInputModule textModule)) { closeTextInputPanel(); return; }

        int panelWidth = 200;
        int panelHeight = 26;
        int panelX = this.leftPos + (this.imageWidth - panelWidth) / 2;
        int panelY = this.topPos - panelHeight - 6;

        // Dark semi-transparent background
        guiGraphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xDD181818);
        // Border
        guiGraphics.fill(panelX, panelY, panelX + panelWidth, panelY + 1, 0xFF505050);
        guiGraphics.fill(panelX, panelY + panelHeight - 1, panelX + panelWidth, panelY + panelHeight, 0xFF505050);
        guiGraphics.fill(panelX, panelY, panelX + 1, panelY + panelHeight, 0xFF505050);
        guiGraphics.fill(panelX + panelWidth - 1, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF505050);

        // Label above the panel
        guiGraphics.drawCenteredString(this.font, textModule.getTextInputLabel(),
                panelX + panelWidth / 2, panelY - 9, 0xFFAAAAAA);
    }

    private void onTextInputChanged(String newText) {
        updateTextInputSaveButtonState();
    }

    private void updateTextInputSaveButtonState() {
        if (textInputSaveButton == null || textInputField == null) return;
        // Save button is active when there's any text to save
        String text = textInputField.getValue().trim();
        textInputSaveButton.active = !text.isEmpty();
    }

    private void saveTextInput() {
        if (textInputField == null || textInputSlotIndex < 0) return;
        String text = textInputField.getValue().trim();
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) { closeTextInputPanel(); return; }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(textInputSlotIndex);
        if (moduleStack.getItem() instanceof ITextInputModule textModule) {
            if (this.minecraft != null && this.minecraft.player != null) {
                var setting = textModule.getTextInputSetting();
                PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                        blockEntity.getBlockPos(), textInputSlotIndex, setting.id(),
                        setting.encodeValue(text, this.minecraft.player.registryAccess())));
            }
        }
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        // Close the panel after saving so it can be reopened by clicking the config slot again
        closeTextInputPanel();
    }

    private void clearTextInput() {
        if (textInputSlotIndex < 0) return;
        MachineFrameworkBlockEntity blockEntity = this.menu.getBlockEntity();
        if (blockEntity == null) { closeTextInputPanel(); return; }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(textInputSlotIndex);
        if (moduleStack.getItem() instanceof ITextInputModule textModule) {
            if (this.minecraft != null && this.minecraft.player != null) {
                var setting = textModule.getTextInputSetting();
                PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                        blockEntity.getBlockPos(), textInputSlotIndex, setting.id(),
                        setting.encodeValue("", this.minecraft.player.registryAccess())));
            }
        }
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        closeTextInputPanel();
    }

    /**
     * Closes the inline text input panel and returns to the normal config overlay.
     */
    private void closeTextInputPanel() {
        // Remove widgets from the renderables list
        removeTextInputWidgets();
        textInputSlotIndex = -1;
        textInputExistingText = "";
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (configuringSlotIndex >= 0 || isModulePanelOpen() || lastClickWasOverlay || textInputField != null) {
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
        // When text input panel is active, let the EditBox handle all keyboard input first
        if (textInputField != null) {
            // Escape — close the text input panel
            if (keyCode == 256) {
                closeTextInputPanel();
                return true;
            }
            // Let the EditBox handle the key press — it consumes what it needs (letters, numbers, backspace, etc.)
            // and returns false for keys it doesn't care about
            if (textInputField.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            // If the EditBox didn't consume it, still don't let the parent handle it
            // to prevent keys like 'E' (inventory toggle) from closing the screen
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (isModulePanelOpen()) return true;
        // When text input panel is active, let the EditBox handle all character input
        if (textInputField != null) {
            // Handle Enter key to save text input
            if (chr == '\n' || chr == '\r') {
                if (textInputSaveButton != null && textInputSaveButton.active) {
                    saveTextInput();
                    return true;
                }
            }
            // Let the EditBox handle the character
            textInputField.charTyped(chr, modifiers);
            return true;
        }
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

        // If text input panel is active, handle clicks
        if (textInputField != null) {
            // Check if click is inside the panel bounds (positioned above the GUI)
            int panelWidth = 200;
            int panelHeight = 26;
            int panelX = this.leftPos + (this.imageWidth - panelWidth) / 2;
            int panelY = this.topPos - panelHeight - 6;

            if (mouseX >= panelX && mouseX < panelX + panelWidth && mouseY >= panelY && mouseY < panelY + panelHeight) {
                // Click inside panel — let widgets handle it
                lastClickWasOverlay = true;
                return super.mouseClicked(mouseX, mouseY, button);
            } else {
                // Click outside panel — close it
                closeTextInputPanel();
                lastClickWasOverlay = true;
                return true;
            }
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
                                PacketDistributor.sendToServer(new ServerboundCycleRedstoneControlPacket(
                                        slot.index, blockEntity.getBlockPos(), reverse));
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
                        if (moduleStack.getItem() instanceof ITextInputModule textModule &&
                                mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                this.minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                        net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                            }
                            // Open inline text input panel
                            textInputSlotIndex = slot.index;
                            textInputExistingText = textModule.getExistingText(moduleStack);
                            setupTextInputPanel();
                            return true;
                        }

                        ModulePanel panel = menu.getModulePanel(slot.index);
                        if (panel != null && ModulePanelClientRegistry.getView(panel) != null
                                && mouseX >= slotX && mouseX < slotX + 16
                                && mouseY >= slotY && mouseY < slotY + 16) {
                            openModulePanel(slot.index, panel.getInitialState());
                            return true;
                        }

                        if (baseModule instanceof ProcessingModuleItem procModule && procModule.hasConfigSlot() &&
                                procModule.useDefaultConfigSlotClick() &&
                                mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                ItemStack carried = this.minecraft.player.containerMenu.getCarried();
                                ItemStack ghostCopy = carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1);

                                procModule.sendConfigItemSettingUpdate(ghostCopy, blockEntity, slot.index);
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
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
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

        if (lockToggleButton != null && this.getFocused() == lockToggleButton) {
            this.clearFocus();
        }
        return handled;
    }

    @SuppressWarnings("DataFlowIssue")//that of nullable warning for "slot" is annoying and nothing to worry about
    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int mouseButton, @NotNull ClickType type) {
        // Block all slot interactions when text input panel is active
        if (textInputField != null) {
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