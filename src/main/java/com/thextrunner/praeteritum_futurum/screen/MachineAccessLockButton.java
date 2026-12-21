package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleMachinePublicPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

final class MachineAccessLockButton {
    private static final String PUBLIC_ICON = "\uD83D\uDD13";
    private static final String PRIVATE_ICON = "\uD83D\uDD12";

    private final MachineAccessMenu menu;
    private final Minecraft minecraft;
    private final Button button;

    MachineAccessLockButton(MachineAccessMenu menu, Minecraft minecraft, int x, int y) {
        this.menu = menu;
        this.minecraft = minecraft;
        this.button = Button.builder(getIcon(), ignored -> toggleAccess())
                .bounds(x, y, 12, 12)
                .build();
        update(true);
    }

    Button button() {
        return button;
    }

    void update(boolean visible) {
        button.setMessage(getIcon());
        button.visible = visible;
        button.active = visible && menu.canChangeAccessForDisplay();
    }

    void renderTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY,
                       @Nullable MachineFrameworkBlockEntity blockEntity) {
        if (!button.visible || !button.isMouseOver(mouseX, mouseY)) return;

        boolean isPublic = menu.isPublicForDisplay();
        Component ownerName = blockEntity == null || blockEntity.getOwnerName().isBlank()
                ? Component.translatable("tooltip.praeteritum_futurum.unknown_owner")
                : Component.literal(blockEntity.getOwnerName());
        graphics.renderComponentTooltip(font, List.of(
                Component.translatable("tooltip.praeteritum_futurum.machine_access.title")
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("tooltip.praeteritum_futurum.machine_owner", ownerName)
                        .withStyle(ChatFormatting.GRAY),
                Component.translatable(isPublic
                        ? "tooltip.praeteritum_futurum.machine_public"
                        : "tooltip.praeteritum_futurum.machine_private")
                        .withStyle(isPublic ? ChatFormatting.GREEN : ChatFormatting.RED),
                Component.translatable("tooltip.praeteritum_futurum.machine_access.change_permission")
                        .withStyle(ChatFormatting.GOLD)
        ), mouseX, mouseY);
    }

    private Component getIcon() {
        return Component.literal(menu.isPublicForDisplay() ? PUBLIC_ICON : PRIVATE_ICON);
    }

    private void toggleAccess() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS,
                    0.5F, 1.0F);
        }
        PacketDistributor.sendToServer(new ServerboundToggleMachinePublicPacket(menu.getBlockPos()));
    }
}