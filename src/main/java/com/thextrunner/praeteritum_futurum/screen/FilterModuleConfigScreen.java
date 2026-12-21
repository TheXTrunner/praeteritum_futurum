package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.client.GhostItemRenderer;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

public class FilterModuleConfigScreen extends GenericModuleConfigScreen<GenericModuleConfigMenu> {
    private Button filterModeButton;

    public FilterModuleConfigScreen(GenericModuleConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        FilterModuleItem.FilterMode currentMode = FilterModuleItem.getFilterMode(menu.getModuleStack());

        filterModeButton = Button.builder(
                        Component.translatable("screen.praeteritum_futurum.filter.mode",
                                Component.translatable("module.praeteritum_futurum.filter_module.mode."
                                        + currentMode.name().toLowerCase(java.util.Locale.ROOT))), button -> {
                            FilterModuleItem.FilterMode nextMode = FilterModuleItem.getFilterMode(menu.getModuleStack()).next();
                            if (this.minecraft != null && this.minecraft.player != null) {
                                this.minecraft.player.playNotifySound(
                                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                                        net.minecraft.sounds.SoundSource.PLAYERS,
                                        0.5F,
                                        1.0F);

                                FilterModuleItem filterModule = (FilterModuleItem) menu.getModuleStack().getItem();
                                var setting = filterModule.getFilterModeSetting();
                                PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                                        menu.getBlockPos(), menu.getSlotIndexInMachine(), setting.id(),
                                        setting.encodeValue(nextMode.ordinal(), this.minecraft.player.registryAccess())));
                            }

                            FilterModuleItem.setFilterMode(menu.getModuleStack(), nextMode);
                            button.setMessage(Component.translatable("screen.praeteritum_futurum.filter.mode",
                                    Component.translatable("module.praeteritum_futurum.filter_module.mode."
                                            + nextMode.name().toLowerCase(java.util.Locale.ROOT))));
                        })
                .bounds(this.leftPos + 60, this.topPos - 22, 110, 20)
                .build();
        this.addRenderableWidget(filterModeButton);
    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        if (filterModeButton != null && filterModeButton.isMouseOver(mouseX, mouseY)) {
            FilterModuleItem.FilterMode mode = FilterModuleItem.getFilterMode(menu.getModuleStack());
            ChatFormatting color = mode == FilterModuleItem.FilterMode.WHITELIST
                    ? ChatFormatting.GREEN : ChatFormatting.RED;
            var explanation = mode == FilterModuleItem.FilterMode.WHITELIST
                    ? Component.translatable("module.praeteritum_futurum.filter_module.mode.whitelist.description")
                    : Component.translatable("module.praeteritum_futurum.filter_module.mode.blacklist.description");
            guiGraphics.renderComponentTooltip(this.font, java.util.List.of(
                    Component.translatable("screen.praeteritum_futurum.filter.title").withStyle(ChatFormatting.AQUA),
                    Component.translatable("module.praeteritum_futurum.filter_module.mode."
                            + mode.name().toLowerCase(java.util.Locale.ROOT)).withStyle(color),
                    explanation.withStyle(ChatFormatting.GRAY),
                    Component.translatable("screen.praeteritum_futurum.filter.toggle_hint")
                            .withStyle(ChatFormatting.GOLD)
            ), mouseX, mouseY);
        }
    }

    @Override
    protected void renderSlotContents(GuiGraphics guiGraphics, ItemStack stack, Slot slot, String countString) {
        int menuSlot = menu.slots.indexOf(slot);
        if (menuSlot >= 0 && menuSlot < FilterModuleItem.FILTER_SLOTS) {
            GhostItemRenderer.renderWithOpacity(guiGraphics,
                    () -> super.renderSlotContents(guiGraphics, stack, slot, countString));
            return;
        }
        super.renderSlotContents(guiGraphics, stack, slot, countString);
    }
}