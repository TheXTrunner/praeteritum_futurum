package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Owns the inline text editor shown over the Machine Info screen. */
final class MachineInfoTextInputPanel {
    private static final int PANEL_WIDTH = 200;
    private static final int PANEL_HEIGHT = 26;

    private EditBox textField;
    private Button saveButton;
    private Button clearButton;
    private int moduleSlotIndex = -1;
    private String existingText = "";

    /** @return whether the editor widgets are currently installed */
    boolean isOpen() {
        return textField != null;
    }

    /** @return whether a module slot is selected for editing, even if its widgets need rebuilding */
    boolean isActive() {
        return moduleSlotIndex >= 0;
    }

    /** Opens the editor for a module slot, closing it if the target is no longer configurable. */
    void open(MachineInfoScreen screen, int slotIndex) {
        moduleSlotIndex = slotIndex;
        MachineFrameworkBlockEntity blockEntity = screen.getTextInputMenu().getBlockEntity();
        if (blockEntity == null) {
            close(screen);
            return;
        }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlotIndex);
        if (!(moduleStack.getItem() instanceof ITextInputModule textModule)) {
            close(screen);
            return;
        }

        existingText = textModule.getExistingText(moduleStack);
        setup(screen);
    }

    /** Rebuilds the editor widgets after the host screen changes its layout. */
    void reinitialize(MachineInfoScreen screen) {
        if (isActive()) {
            setup(screen);
        }
    }

    /** Draws the editor panel and button tooltips while the selected module remains valid. */
    void render(MachineInfoScreen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        if (textField == null || moduleSlotIndex < 0 || moduleSlotIndex >= 27) return;

        MachineFrameworkBlockEntity blockEntity = screen.getTextInputMenu().getBlockEntity();
        if (blockEntity == null) {
            close(screen);
            return;
        }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlotIndex);
        if (!(moduleStack.getItem() instanceof ITextInputModule textModule)) {
            close(screen);
            return;
        }

        int panelX = panelX(screen);
        int panelY = panelY(screen);

        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xDD181818);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 1, 0xFF505050);
        graphics.fill(panelX, panelY + PANEL_HEIGHT - 1, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xFF505050);
        graphics.fill(panelX, panelY, panelX + 1, panelY + PANEL_HEIGHT, 0xFF505050);
        graphics.fill(panelX + PANEL_WIDTH - 1, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xFF505050);
        graphics.drawCenteredString(screen.getTextInputFont(), textModule.getTextInputLabel(),
                panelX + PANEL_WIDTH / 2, panelY - 9, 0xFFAAAAAA);

        if (clearButton != null && clearButton.isMouseOver(mouseX, mouseY)) {
            graphics.renderComponentTooltip(screen.getTextInputFont(), List.of(
                    Component.translatable("screen.praeteritum_futurum.text_input.clear_name")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("screen.praeteritum_futurum.text_input.clear_name.description")
                            .withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
        } else if (saveButton != null && saveButton.isMouseOver(mouseX, mouseY)) {
            graphics.renderComponentTooltip(screen.getTextInputFont(), List.of(
                    Component.translatable("screen.praeteritum_futurum.text_input.save_name")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("screen.praeteritum_futurum.text_input.save_name.description")
                            .withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
        }
    }

    /** Routes keyboard input to the editor and consumes Escape to close the panel. */
    boolean keyPressed(MachineInfoScreen screen, int keyCode, int scanCode, int modifiers) {
        if (!isOpen()) return false;
        if (keyCode == 256) {
            close(screen);
            return true;
        }
        textField.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    /** Routes typed characters to the editor and uses Enter as the Save action. */
    boolean charTyped(MachineInfoScreen screen, char character, int modifiers) {
        if (!isOpen()) return false;
        if ((character == '\n' || character == '\r') && saveButton != null && saveButton.active) {
            save(screen);
            return true;
        }
        textField.charTyped(character, modifiers);
        return true;
    }

    /**
     * Handles clicks inside the editor or closes it when the click is outside.
     *
     * @param screen host screen that owns the editor widgets
     * @param mouseX pointer x coordinate in GUI space
     * @param mouseY pointer y coordinate in GUI space
     * @param button mouse button index
     * @return {@code null} if the editor was not open; otherwise whether this panel consumed the click
     */
    @Nullable
    Boolean mouseClicked(MachineInfoScreen screen, double mouseX, double mouseY, int button) {
        if (!isOpen()) return null;

        int panelX = panelX(screen);
        int panelY = panelY(screen);
        if (mouseX >= panelX && mouseX < panelX + PANEL_WIDTH
                && mouseY >= panelY && mouseY < panelY + PANEL_HEIGHT) {
            return screen.clickTextInputWidgets(mouseX, mouseY, button);
        }

        close(screen);
        return true;
    }

    /** Removes editor widgets and clears the active module target without submitting a change. */
    void close(MachineInfoScreen screen) {
        removeWidgets(screen);
        moduleSlotIndex = -1;
        existingText = "";
    }

    /** Creates the field and buttons from the selected module's text-input contract. */
    private void setup(MachineInfoScreen screen) {
        removeWidgets(screen);

        MachineFrameworkBlockEntity blockEntity = screen.getTextInputMenu().getBlockEntity();
        if (blockEntity == null) {
            close(screen);
            return;
        }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlotIndex);
        if (!(moduleStack.getItem() instanceof ITextInputModule textModule)) {
            close(screen);
            return;
        }

        int panelX = panelX(screen);
        int panelY = panelY(screen);
        int buttonWidth = 36;
        int buttonHeight = 16;
        int buttonY = panelY + (PANEL_HEIGHT - buttonHeight) / 2;

        saveButton = Button.builder(Component.translatable("screen.praeteritum_futurum.text_input.save"),
                        button -> save(screen))
                .bounds(panelX + PANEL_WIDTH - buttonWidth - 4, buttonY, buttonWidth, buttonHeight)
                .build();
        screen.addTextInputWidget(saveButton);

        clearButton = Button.builder(Component.translatable("screen.praeteritum_futurum.text_input.clear"),
                        button -> clear(screen))
                .bounds(panelX + PANEL_WIDTH - buttonWidth * 2 - 8, buttonY, buttonWidth, buttonHeight)
                .build();
        screen.addTextInputWidget(clearButton);

        int fieldX = panelX + 4;
        int fieldY = panelY + (PANEL_HEIGHT - 16) / 2;
        int fieldWidth = PANEL_WIDTH - buttonWidth * 2 - 16;
        textField = new EditBox(screen.getTextInputFont(), fieldX, fieldY, fieldWidth, 16, Component.empty());
        Component hint = textModule.getTextInputHint();
        if (hint != null) {
            textField.setHint(hint);
        }
        textField.setFilter(value -> value.length() <= textModule.getMaxTextLength());
        textField.setBordered(true);
        textField.setValue(existingText);
        textField.setResponder(value -> updateSaveButtonState());
        screen.addTextInputWidget(textField);

        textField.setFocused(true);
        updateSaveButtonState();
    }

    /** Removes all editor widgets from the host screen and clears their references. */
    private void removeWidgets(MachineInfoScreen screen) {
        removeWidget(screen, textField);
        removeWidget(screen, saveButton);
        removeWidget(screen, clearButton);
        textField = null;
        saveButton = null;
        clearButton = null;
    }

    /** Removes one widget when present; null widgets are ignored during partial initialization. */
    private void removeWidget(MachineInfoScreen screen, @Nullable AbstractWidget widget) {
        if (widget != null) {
            screen.removeTextInputWidget(widget);
        }
    }

    /** Keeps Save disabled when the input contains only whitespace. */
    private void updateSaveButtonState() {
        if (saveButton == null || textField == null) return;
        saveButton.active = !textField.getValue().trim().isEmpty();
    }

    /** Trims and submits the current value, then closes the editor. */
    private void save(MachineInfoScreen screen) {
        if (textField == null || moduleSlotIndex < 0) return;
        sendUpdate(screen, textField.getValue().trim());
        screen.playTextInputClickSound();
        close(screen);
    }

    /** Submits an empty value to clear the module's text setting. */
    private void clear(MachineInfoScreen screen) {
        if (moduleSlotIndex < 0) return;
        sendUpdate(screen, "");
        screen.playTextInputClickSound();
        close(screen);
    }

    /** Encodes the value using the module's declared setting and sends it for server validation. */
    private void sendUpdate(MachineInfoScreen screen, String value) {
        MachineInfoMenu menu = screen.getTextInputMenu();
        MachineFrameworkBlockEntity blockEntity = menu.getBlockEntity();
        if (blockEntity == null) {
            close(screen);
            return;
        }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlotIndex);
        if (!(moduleStack.getItem() instanceof ITextInputModule textModule)) return;

        var registryAccess = screen.getTextInputRegistryAccess();
        if (registryAccess == null) return;
        var setting = textModule.getTextInputSetting();
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                blockEntity.getBlockPos(), moduleSlotIndex, setting.id(), setting.encodeValue(value, registryAccess)));
    }

    /** Returns the panel's left edge centered over the host screen image. */
    private int panelX(MachineInfoScreen screen) {
        return screen.getTextInputLeftPos() + (screen.getTextInputImageWidth() - PANEL_WIDTH) / 2;
    }

    /** Returns the panel's top edge above the host screen image. */
    private int panelY(MachineInfoScreen screen) {
        return screen.getTextInputTopPos() - PANEL_HEIGHT - 6;
    }
}