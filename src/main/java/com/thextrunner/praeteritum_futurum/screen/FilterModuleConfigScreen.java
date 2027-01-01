package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.client.GhostItemRenderer;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

/** Configuration screen for item and fluid whitelist/blacklist behavior. */
public class FilterModuleConfigScreen extends GenericModuleConfigScreen<GenericModuleConfigMenu> {
    private Button filterModeButton;

    /** Creates the Filter Module screen for the supplied configuration menu.
     *
     * @param menu menu supplying the configured module and its machine context
     * @param playerInventory inventory displayed by the base screen
     * @param title screen title
     */
    public FilterModuleConfigScreen(GenericModuleConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    /** Adds the filter-mode toggle and persists changes to the server.
     */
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

    /** Renders the filter screen and context-sensitive mode or fluid-sample tooltips.
     *
     * @param guiGraphics screen drawing context
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param partialTick interpolation fraction for this frame
     */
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
                            .withStyle(ChatFormatting.GOLD),
                    Component.translatable("screen.praeteritum_futurum.filter.item_filter_hint")
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("screen.praeteritum_futurum.filter.fluid_sample_hint")
                            .withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
        } else {
            Slot hoveredSlot = getSlotUnderMouse();
            int slotIndex = hoveredSlot == null ? -1 : menu.slots.indexOf(hoveredSlot);
            if (slotIndex >= 0 && slotIndex < FilterModuleItem.FILTER_SLOTS
                    && minecraft != null && minecraft.player != null) {
                FluidStack sample = FilterModuleItem.getFluidFilterSample(
                        menu.getModuleStack(), slotIndex, minecraft.player.registryAccess());
                if (!sample.isEmpty()) {
                    guiGraphics.renderTooltip(font,
                            FilterModuleItem.getFluidFilterTooltip(sample), mouseX, mouseY);
                }
            }
        }
    }

    /** Renders sampled fluid as a slot overlay, falling back to ghost items or normal contents.
     *
     * @param guiGraphics screen drawing context
     * @param stack item stack displayed in the slot
     * @param slot menu slot being rendered
     * @param countString optional item-count text
     */
    @Override
    protected void renderSlotContents(GuiGraphics guiGraphics, ItemStack stack, Slot slot, String countString) {
        int menuSlot = menu.slots.indexOf(slot);
        if (menuSlot >= 0 && menuSlot < FilterModuleItem.FILTER_SLOTS) {
            if (minecraft != null && minecraft.player != null) {
                FluidStack sample = FilterModuleItem.getFluidFilterSample(
                        menu.getModuleStack(), menuSlot, minecraft.player.registryAccess());
                if (!sample.isEmpty()) {
                    renderFluidSample(guiGraphics, sample, slot);
                    return;
                }
            }
            GhostItemRenderer.renderWithOpacity(guiGraphics,
                    () -> super.renderSlotContents(guiGraphics, stack, slot, countString));
            return;
        }
        super.renderSlotContents(guiGraphics, stack, slot, countString);
    }

    /** Draws the fluid's still sprite with its registered tint in the supplied filter slot.
     *
     * @param graphics screen drawing context
     * @param sample sampled fluid and its components
     * @param slot slot whose coordinates anchor the sample icon
     */
    private static void renderFluidSample(GuiGraphics graphics, FluidStack sample, Slot slot) {
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(sample.getFluid());
        var texture = extensions.getStillTexture(sample);
        if (texture == null) return;
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
        int tint = extensions.getTintColor(sample);
        GhostItemRenderer.renderWithOpacity(graphics, () -> graphics.blit(
                slot.x, slot.y, 0, 16, 16, sprite,
                ((tint >> 16) & 0xFF) / 255.0F,
                ((tint >> 8) & 0xFF) / 255.0F,
                (tint & 0xFF) / 255.0F,
                ((tint >> 24) & 0xFF) / 255.0F));
    }
}