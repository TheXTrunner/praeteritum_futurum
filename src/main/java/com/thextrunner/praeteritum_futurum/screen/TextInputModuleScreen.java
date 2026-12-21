package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleTextPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

/**
 * Generic text input screen for modules implementing {@link ITextInputModule}.
 * <p>
 * This screen provides a text input field with Save and Clear buttons, plus a
 * Back button to return to the machine menu. The module defines the label, hint,
 * and max length via the ITextInputModule interface.
 * <p>
 * Third-party modders can use this screen for any module implementing
 * {@link ITextInputModule} — no custom screen code is needed.
 */
public class TextInputModuleScreen extends BaseModuleConfigScreen<TextInputModuleMenu> {
    private EditBox textField;
    private Button saveButton;
    private final String existingText;

    public TextInputModuleScreen(TextInputModuleMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, menu.getBlockPos());
        this.existingText = menu.getTextInputModule().getExistingText(menu.getModuleStack());
    }

    @Override
    protected void init() {
        super.init();

        ITextInputModule textModule = menu.getTextInputModule();

        // Text input field
        int fieldWidth = 160;
        int fieldX = this.leftPos + (this.imageWidth - fieldWidth) / 2;
        int fieldY = this.topPos + 40;

        textField = new EditBox(this.font, fieldX, fieldY, fieldWidth, 20, Component.empty());
        textField.setResponder(this::onTextChanged);
        if (textModule.getTextInputHint() != null) {
            textField.setHint(textModule.getTextInputHint());
        }
        textField.setFilter(s -> s.length() <= textModule.getMaxTextLength());
        textField.setValue(existingText);
        textField.setBordered(true);
        this.addRenderableWidget(textField);

        // Save button
        int buttonWidth = 90;
        int buttonsY = this.topPos + 70;

        saveButton = Button.builder(Component.translatable("screen.praeteritum_futurum.text_input.save"),
                btn -> saveText())
                .bounds(this.leftPos + (this.imageWidth - buttonWidth * 2 - 10) / 2, buttonsY, buttonWidth, 20)
                .build();
        this.addRenderableWidget(saveButton);

        // Clear button
        Button clearButton = Button.builder(Component.translatable("screen.praeteritum_futurum.text_input.clear"),
                btn -> clearText())
                .bounds(this.leftPos + (this.imageWidth - buttonWidth * 2 - 10) / 2 + buttonWidth + 10, buttonsY, buttonWidth, 20)
                .build();
        this.addRenderableWidget(clearButton);

        // Focus the text field
        textField.setFocused(true);
        updateSaveButtonState();
    }

    private void onTextChanged(String newText) {
        updateSaveButtonState();
    }

    private void updateSaveButtonState() {
        boolean changed = !textField.getValue().equals(existingText);
        boolean clearing = !existingText.isEmpty() && textField.getValue().isEmpty();
        saveButton.active = changed || clearing;
    }

    private void saveText() {
        String text = textField.getValue().trim();
        PacketDistributor.sendToServer(
                new ServerboundSetModuleTextPacket(text, menu.getSlotIndexInMachine(), menu.getBlockPos())
        );
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    private void clearText() {
        if (!existingText.isEmpty()) {
            PacketDistributor.sendToServer(
                    new ServerboundSetModuleTextPacket("", menu.getSlotIndexInMachine(), menu.getBlockPos())
            );
            if (this.minecraft != null) {
                this.minecraft.setScreen(null);
            }
        }
    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        // Draw title (label from the module)
        ITextInputModule textModule = menu.getTextInputModule();
        guiGraphics.drawCenteredString(this.font, textModule.getTextInputLabel(),
                this.leftPos + this.imageWidth / 2, this.topPos + 20, 0xFFFFFFFF);
    }


    @Override
    public boolean charTyped(char chr, int modifiers) {
        // Allow Enter key to save
        if (chr == '\n' || chr == '\r') {
            if (saveButton.active) {
                saveText();
                return true;
            }
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
