package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetCrafterRecipeFilterPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;

public final class CrafterModulePanelView implements ModulePanelClientView {
    private static final int PANEL_WIDTH = 140;
    private static final int PANEL_HEIGHT = 80;
    private static final int GRID_SIZE = CrafterModuleItem.GRID_SIZE;
    private static final int RESULT_SLOT = CrafterModuleItem.RESULT_SLOT;
    private static final int INVENTORY_SIZE = CrafterModuleItem.INVENTORY_SIZE;

    @Override
    public void render(Context context) {
        if (context.graphics() == null) return;
        GuiGraphics graphics = context.graphics();
        int popupX = context.panelX();
        int popupY = context.panelY();
        drawPopupFrame(graphics, popupX, popupY);
        for (int cell = 0; cell < GRID_SIZE; cell++) {
            drawPopupSlot(graphics, popupX + 12 + cell % 3 * 18, popupY + 20 + cell / 3 * 18);
        }
        drawPopupSlot(graphics, popupX + 102, popupY + 38);

        if (context.state() == CrafterModulePanel.RECIPE_STATE) {
            renderRecipe(context);
        } else {
            renderContents(context);
        }

        Component modeLabel = Component.translatable(context.state() == CrafterModulePanel.RECIPE_STATE
                ? "screen.praeteritum_futurum.crafter.mode.recipe"
                : "screen.praeteritum_futurum.crafter.mode.contents");
        drawPopupButton(graphics, popupX + 4, popupY + 2, 94, 16,
                isModeButtonAt(context.mouseX(), context.mouseY(), popupX, popupY));
        graphics.drawCenteredString(context.font(), modeLabel, popupX + 51, popupY + 6, 0xFFFFFFFF);
        drawPopupButton(graphics, popupX + 120, popupY + 2, 16, 16,
                isCloseButtonAt(context.mouseX(), context.mouseY(), popupX, popupY));
        graphics.drawCenteredString(context.font(), Component.literal("X"), popupX + 128, popupY + 5, 0xFFFFFFFF);
        graphics.drawCenteredString(context.font(), Component.literal("→"), popupX + 85, popupY + 43, 0xFF555555);

        if (CrafterModulePanel.INSTANCE.getBounds().contains(
                context.mouseX(), context.mouseY(), context.leftPos(), context.topPos())) {
            ItemStack carried = context.carriedStack();
            if (!carried.isEmpty()) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 400);
                graphics.renderItem(carried, (int) context.mouseX() - 8, (int) context.mouseY() - 8);
                graphics.renderItemDecorations(context.font(), carried,
                        (int) context.mouseX() - 8, (int) context.mouseY() - 8);
                graphics.pose().popPose();
            }
        }
    }

    private void renderRecipe(Context context) {
        GuiGraphics graphics = Objects.requireNonNull(context.graphics());
        if (context.minecraft() == null || context.minecraft().player == null) return;
        ItemStack[] displayStacks = new ItemStack[INVENTORY_SIZE];
        for (int cell = 0; cell < INVENTORY_SIZE; cell++) {
            Slot slot = getMenuSlot(context, cell);
            ItemStack displayStack;
            if (cell == RESULT_SLOT) {
                displayStack = context.minecraft().level == null
                        ? ItemStack.EMPTY
                        : CrafterModuleItem.getRecipePreview(context.moduleStack(), context.minecraft().level);
            } else {
                displayStack = CrafterModuleItem.getRecipeFilters(context.moduleStack(),
                        context.minecraft().player.registryAccess()).getStackInSlot(cell).copyWithCount(1);
            }
            displayStacks[cell] = displayStack;
            if (!displayStack.isEmpty()) {
                graphics.renderItem(displayStack, context.leftPos() + slot.x, context.topPos() + slot.y);
            }
        }
        for (int cell = 0; cell < INVENTORY_SIZE; cell++) {
            if (cell != RESULT_SLOT || displayStacks[cell].isEmpty()) continue;
            Slot slot = getMenuSlot(context, cell);
            graphics.renderItemDecorations(context.font(), displayStacks[cell],
                    context.leftPos() + slot.x, context.topPos() + slot.y);
        }
    }

    private void renderContents(Context context) {
        for (int cell = 0; cell < INVENTORY_SIZE; cell++) {
            context.renderMenuSlot(getMenuSlot(context, cell));
        }
    }

    @Override
    public boolean mouseClicked(Context context) {
        int popupX = context.panelX();
        int popupY = context.panelY();
        if (isCloseButtonAt(context.mouseX(), context.mouseY(), popupX, popupY)) {
            playClickSound(context);
            context.close();
            return true;
        }
        if (isModeButtonAt(context.mouseX(), context.mouseY(), popupX, popupY)) {
            playClickSound(context);
            context.setState(context.state() == CrafterModulePanel.RECIPE_STATE
                    ? CrafterModulePanel.CONTENTS_STATE
                    : CrafterModulePanel.RECIPE_STATE);
            return true;
        }

        if (!CrafterModulePanel.INSTANCE.getBounds().contains(
                context.mouseX(), context.mouseY(), context.leftPos(), context.topPos())) {
            return false;
        }
        if (context.state() == CrafterModulePanel.RECIPE_STATE) {
            int cell = getRecipeCellAt(context.mouseX(), context.mouseY(), popupX, popupY);
            if (cell >= 0 && (context.button() == 0 || context.button() == 1)) {
                setRecipeFilter(context, cell);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean allowsMenuSlotTooltip(Context context, int panelSlot) {
        return context.state() == CrafterModulePanel.CONTENTS_STATE
                && panelSlot >= 0 && panelSlot < INVENTORY_SIZE;
    }

    private static void setRecipeFilter(Context context, int cell) {
        if (context.minecraft() == null || context.minecraft().player == null) return;
        ItemStack carried = context.carriedStack();
        boolean clear = context.button() == 1 || carried.isEmpty();
        ItemStack filter = clear ? ItemStack.EMPTY : carried.copyWithCount(1);
        CrafterModuleItem.setRecipeFilter(context.moduleStack(), cell, filter,
                context.minecraft().player.registryAccess());
        PacketDistributor.sendToServer(new ServerboundSetCrafterRecipeFilterPacket(
                context.machinePos(), context.moduleSlot(), cell, clear));
    }

    private static Slot getMenuSlot(Context context, int panelSlot) {
        return context.getMenuSlot(panelSlot);
    }

    private static int getRecipeCellAt(double mouseX, double mouseY, int popupX, int popupY) {
        int gridX = popupX + 12;
        int gridY = popupY + 20;
        for (int cell = 0; cell < GRID_SIZE; cell++) {
            int x = gridX + cell % 3 * 18;
            int y = gridY + cell / 3 * 18;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) return cell;
        }
        return -1;
    }

    private static boolean isCloseButtonAt(double mouseX, double mouseY, int popupX, int popupY) {
        return mouseX >= popupX + 120 && mouseX < popupX + 136
                && mouseY >= popupY + 2 && mouseY < popupY + 18;
    }

    private static boolean isModeButtonAt(double mouseX, double mouseY, int popupX, int popupY) {
        return mouseX >= popupX + 4 && mouseX < popupX + 98
                && mouseY >= popupY + 2 && mouseY < popupY + 18;
    }

    private static void playClickSound(Context context) {
        if (context.minecraft() != null && context.minecraft().player != null) {
            context.minecraft().player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    private static void drawPopupSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
        graphics.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        graphics.fill(x - 1, y - 1, x + 17, y, 0xFFE3E3E3);
        graphics.fill(x - 1, y - 1, x, y + 17, 0xFFE3E3E3);
        graphics.fill(x + 16, y, x + 17, y + 17, 0xFF555555);
        graphics.fill(x, y + 16, x + 17, y + 17, 0xFF555555);
    }

    private static void drawPopupFrame(GuiGraphics graphics, int x, int y) {
        fillRoundedRect(graphics, x + 2, y + 2, PANEL_WIDTH, PANEL_HEIGHT, 3, 0x80000000);
        fillRoundedRect(graphics, x, y, PANEL_WIDTH, PANEL_HEIGHT, 3, 0xFF373737);
        fillRoundedRect(graphics, x + 1, y + 1, PANEL_WIDTH - 2, PANEL_HEIGHT - 2, 2, 0xFFE3E3E3);
        fillRoundedRect(graphics, x + 2, y + 2, PANEL_WIDTH - 4, PANEL_HEIGHT - 4, 2, 0xFFC6C6C6);
        graphics.fill(x + 4, y + 1, x + PANEL_WIDTH - 4, y + 2, 0xFFF7F7F7);
        graphics.fill(x + 1, y + 4, x + 2, y + PANEL_HEIGHT - 4, 0xFFF7F7F7);
        graphics.fill(x + 4, y + PANEL_HEIGHT - 2, x + PANEL_WIDTH - 4, y + PANEL_HEIGHT - 1, 0xFF777777);
        graphics.fill(x + PANEL_WIDTH - 2, y + 4, x + PANEL_WIDTH - 1, y + PANEL_HEIGHT - 4, 0xFF777777);
    }

    private static void drawPopupButton(GuiGraphics graphics, int x, int y,
                                        int width, int height, boolean hovered) {
        fillRoundedRect(graphics, x + 1, y + 1, width, height, 2, 0x80000000);
        fillRoundedRect(graphics, x, y, width, height, 2, 0xFF373737);
        fillRoundedRect(graphics, x + 1, y + 1, width - 2, height - 2, 2,
                hovered ? 0xFF777777 : 0xFF606060);
        graphics.fill(x + 3, y + 1, x + width - 3, y + 2, hovered ? 0xFFEFEFEF : 0xFFB8B8B8);
        graphics.fill(x + 1, y + 3, x + 2, y + height - 3, hovered ? 0xFFEFEFEF : 0xFFB8B8B8);
        graphics.fill(x + 3, y + height - 2, x + width - 3, y + height - 1, 0xFF444444);
        graphics.fill(x + width - 2, y + 3, x + width - 1, y + height - 3, 0xFF444444);
    }

    private static void fillRoundedRect(GuiGraphics graphics, int x, int y,
                                        int width, int height, int radius, int color) {
        for (int row = 0; row < radius; row++) {
            int inset = radius - row - 1;
            graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            graphics.fill(x + inset, y + height - row - 1, x + width - inset, y + height - row, color);
        }
        graphics.fill(x, y + radius, x + width, y + height - radius, color);
    }
}