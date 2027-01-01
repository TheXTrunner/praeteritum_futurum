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

/** Builds and updates the lock control shared by machine configuration and information screens. */
final class MachineAccessLockButton {
    private static final String PUBLIC_ICON = "\uD83D\uDD13";
    private static final String PRIVATE_ICON = "\uD83D\uDD12";

    private final MachineAccessMenu menu;
    private final Minecraft minecraft;
    private final Button button;

    /** Creates the lock button for the supplied machine menu.
     *
     * @param menu menu providing synchronized access state and machine position
     * @param minecraft client instance used for feedback
     * @param x button left coordinate
     * @param y button top coordinate
     */
    MachineAccessLockButton(MachineAccessMenu menu, Minecraft minecraft, int x, int y) {
        this.menu = menu;
        this.minecraft = minecraft;
        this.button = Button.builder(getIcon(), ignored -> toggleAccess())
                .bounds(x, y, 12, 12)
                .build();
        update(true);
    }

    /** Returns the widget to install in the host screen. */
    Button button() {
        return button;
    }

    /** Refreshes the button icon, visibility, and edit permission.
     *
     * @param visible whether the host screen currently allows the control to be shown
     */
    void update(boolean visible) {
        button.setMessage(getIcon());
        button.visible = visible;
        button.active = visible && menu.canChangeAccessForDisplay();
    }

    /** Draws the owner, access state, and permission hint while the pointer is over the button.
     *
     * @param graphics screen rendering context
     * @param font font used for tooltip rendering
     * @param mouseX pointer x-coordinate
     * @param mouseY pointer y-coordinate
     * @param blockEntity machine supplying its owner name, when available
     */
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

    /** Returns the icon corresponding to the synchronized public/private state. */
    private Component getIcon() {
        return Component.literal(menu.isPublicForDisplay() ? PUBLIC_ICON : PRIVATE_ICON);
    }

    /** Plays click feedback and asks the server to toggle machine access. */
    private void toggleAccess() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS,
                    0.5F, 1.0F);
        }
        PacketDistributor.sendToServer(new ServerboundToggleMachinePublicPacket(menu.getBlockPos()));
    }
}