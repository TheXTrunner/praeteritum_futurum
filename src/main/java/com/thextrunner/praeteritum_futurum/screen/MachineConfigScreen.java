package com.thextrunner.praeteritum_futurum.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

/**
 * GUI screen for configuring the Machine Framework.
 * <p>
 * Renders the 27-slot module grid with module overlays, inventory slots,
 * and the player's inventory. Handles mouse clicks for module configuration,
 * IO face toggling, and opening module-specific config screens.
 */
public class MachineConfigScreen extends AbstractContainerScreen<MachineConfigMenu> {
    /** GUI texture for the configuration screen. */
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(
                    "praeteritum_futurum", "textures/gui/container/machine_framework_config.png");

    private MachineAccessLockButton lockToggleButton;

    public MachineConfigScreen(MachineConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.translatable("screen.praeteritum_futurum.machine_config.title"));
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 92;
    }

    @Override
    protected void init() {
        super.init();

        int btnX = this.leftPos + this.imageWidth - 19;
        int btnY = this.topPos + 4;
        lockToggleButton = new MachineAccessLockButton(menu, this.minecraft, btnX, btnY);
        this.addRenderableWidget(lockToggleButton.button());
    }

    private MachineFrameworkBlockEntity getMenuBlockEntity() {
        if (menu.getBlockPos() == null || this.minecraft == null || this.minecraft.level == null) return null;
        Object be = this.minecraft.level.getBlockEntity(menu.getBlockPos());
        if (be instanceof MachineFrameworkBlockEntity machine) {
            return machine;
        }
        return null;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;

        guiGraphics.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseReleased(mouseX, mouseY, button);
        if (lockToggleButton != null && this.getFocused() == lockToggleButton.button()) {
            this.clearFocus();
        }
        return handled;
    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (lockToggleButton != null) {
            lockToggleButton.update(true);
        }
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);

        if (lockToggleButton != null) {
            lockToggleButton.renderTooltip(guiGraphics, this.font, mouseX, mouseY, getMenuBlockEntity());
        }
    }
}