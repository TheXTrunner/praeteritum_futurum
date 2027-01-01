package com.thextrunner.praeteritum_futurum.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.NotNull;

/** Shared background, layout, and return navigation for module configuration screens.
 *
 * @param <M> container menu backing the module configuration screen
 */
public abstract class BaseModuleConfigScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    private static final ResourceLocation SHULKER_GUI_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/shulker_box.png");

    private final BlockPos machinePos;
    private ModuleConfigBackButton backButton;

    /** Creates a shared module configuration screen bound to its machine position.
     *
     * @param menu menu backing the screen
     * @param playerInventory player inventory shown by the base layout
     * @param title screen title
     * @param machinePos machine position used by return navigation
     */
    protected BaseModuleConfigScreen(M menu, Inventory playerInventory, Component title, BlockPos machinePos) {
        super(menu, playerInventory, title);
        this.machinePos = machinePos;
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    /** Initializes the shared return button after the screen has calculated its layout. */
    @Override
    protected void init() {
        super.init();
        backButton = new ModuleConfigBackButton(this.leftPos + 6, this.topPos - 22, machinePos);
        this.addRenderableWidget(backButton.getButton());
    }

    /** Renders the shared background, screen contents, tooltips, and return-button tooltip.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param partialTick progress through the current client tick
     */
    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        renderTooltip(guiGraphics, mouseX, mouseY);
        if (backButton != null) backButton.renderTooltip(guiGraphics, this.font, mouseX, mouseY);
    }

    /** Draws the shared shulker-box background centered behind the configuration menu.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param partialTick progress through the current client tick
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     */
    @Override
    protected void renderBg(@NotNull GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;
        guiGraphics.blit(SHULKER_GUI_TEXTURE, x, y, 0, 0, imageWidth, imageHeight);
    }
}