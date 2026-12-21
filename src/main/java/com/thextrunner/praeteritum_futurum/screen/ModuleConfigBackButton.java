package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.network.ServerboundReturnToMachineMenuPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

final class ModuleConfigBackButton {
    private static final int WIDTH = 50;
    private static final int HEIGHT = 20;

    private final Button button;

    ModuleConfigBackButton(int x, int y, BlockPos blockPos) {
        button = Button.builder(Component.translatable("screen.praeteritum_futurum.back"), ignored -> {
                    Minecraft minecraft = Minecraft.getInstance();
                    if (minecraft.player != null) {
                        minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                                SoundSource.PLAYERS, 0.5F, 1.0F);
                    }
                    PacketDistributor.sendToServer(new ServerboundReturnToMachineMenuPacket(blockPos));
                })
                .bounds(x, y, WIDTH, HEIGHT)
                .build();
    }

    Button getButton() {
        return button;
    }

    void renderTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (!button.isMouseOver(mouseX, mouseY)) return;
        graphics.renderComponentTooltip(font, List.of(
                Component.translatable("screen.praeteritum_futurum.return_to_machine")
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("screen.praeteritum_futurum.return_to_machine.description")
                        .withStyle(ChatFormatting.GRAY)
        ), mouseX, mouseY);
    }
}