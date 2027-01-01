package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.item.custom.FeederModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;

/** Client view for the Feeder's species toggles and per-module attraction-range slider. */
public final class FeederModulePanelView implements ModulePanelClientView {
    private static final int PANEL_WIDTH = 162;
    private static final int PANEL_HEIGHT = 80;
    private static final int SPECIES_BUTTON_WIDTH = 64;
    private static final int SPECIES_BUTTON_HEIGHT = 11;
    private static final int SPECIES_BUTTON_GAP_X = 4;
    private static final int SPECIES_BUTTON_GAP_Y = 1;
    private static final int SPECIES_START_X = 15;
    private static final int SPECIES_START_Y = 30;
    private static final int RANGE_SLIDER_X = 74;
    private static final int RANGE_SLIDER_Y = 23;
    private static final int RANGE_SLIDER_WIDTH = PANEL_WIDTH - RANGE_SLIDER_X - 8;
    private static final int CLOSE_BUTTON_X = PANEL_WIDTH - 15;
    private static final int CLOSE_BUTTON_Y = 3;
    private static final int CLOSE_BUTTON_SIZE = 10;
    private boolean draggingRange;

    /** Creates the client view for Feeder configuration controls. */
    public FeederModulePanelView() {
    }

    /** Draws the species toggles, range control, and carried-item preview when applicable. */
    @Override
    public void render(Context context) {
        GuiGraphics graphics = context.graphics();
        if (graphics == null || !(context.moduleStack().getItem() instanceof FeederModuleItem feeder)) return;

        int panelX = context.panelX();
        int panelY = context.panelY();
        drawPanel(graphics, panelX, panelY);
        graphics.drawString(context.font(), Component.translatable(
                "screen.praeteritum_futurum.feeder.species.title"), panelX + 5, panelY + 4, 0xFFE9E2D0, false);
        drawCloseButton(graphics, context.font(), panelX, panelY,
                isCloseButtonAt(context.mouseX(), context.mouseY(), panelX, panelY));

        int maximumRange = Math.max(FeederModuleItem.MIN_ATTRACTION_RANGE,
                Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get());
        int attractionRange = feeder.getAttractionRange(context.moduleStack());
        graphics.drawString(context.font(), Component.translatable("screen.praeteritum_futurum.feeder.range",
                attractionRange, maximumRange), panelX + 5, panelY + 19, 0xFFE9E2D0, false);
        drawRangeSlider(graphics, panelX, panelY, attractionRange, maximumRange,
                isInside(context.mouseX(), context.mouseY(), panelX + RANGE_SLIDER_X - 4,
                        panelY + RANGE_SLIDER_Y - 5, RANGE_SLIDER_WIDTH + 8, 12));

        for (FeederModuleItem.Species species : FeederModuleItem.Species.values()) {
            int buttonX = speciesButtonX(panelX, species);
            int buttonY = speciesButtonY(panelY, species);
            boolean hovered = isSpeciesButtonAt(context.mouseX(), context.mouseY(), panelX, panelY, species);
            drawSpeciesButton(graphics, context.font(), feeder, context.moduleStack(), species,
                    buttonX, buttonY, hovered);
        }

        if (context.panel().getBounds().contains(context.mouseX(), context.mouseY(), context.leftPos(), context.topPos())
                && !context.carriedStack().isEmpty()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            graphics.renderItem(context.carriedStack(), (int) context.mouseX() - 8, (int) context.mouseY() - 8);
            graphics.renderItemDecorations(context.font(), context.carriedStack(),
                    (int) context.mouseX() - 8, (int) context.mouseY() - 8);
            graphics.pose().popPose();
        }
    }

    /** Applies species toggles and range changes, forwarding validated settings to the server. */
    @Override
    public boolean mouseClicked(Context context) {
        if (!(context.moduleStack().getItem() instanceof FeederModuleItem feeder)) return false;
        int panelX = context.panelX();
        int panelY = context.panelY();

        if (context.button() == 0 && isCloseButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            playClickSound(context);
            context.close();
            return true;
        }
        if (context.button() == 0 && isRangeSliderAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            draggingRange = true;
            playClickSound(context);
            updateRange(context, feeder, context.mouseX(), panelX);
            return true;
        }

        if (context.button() == 0) {
            for (FeederModuleItem.Species species : FeederModuleItem.Species.values()) {
                if (isSpeciesButtonAt(context.mouseX(), context.mouseY(), panelX, panelY, species)) {
                    int nextMask = feeder.getSpeciesMask(context.moduleStack()) ^ species.getMask();
                    feeder.setSpeciesMask(context.moduleStack(), nextMask);
                    sendSetting(context, feeder.getSpeciesMaskSetting(), nextMask);
                    playClickSound(context);
                    return true;
                }
            }
        }
        return context.panel().getBounds().contains(
                context.mouseX(), context.mouseY(), context.leftPos(), context.topPos());
    }

    /** Continues adjusting the range while the primary mouse button is held on the slider. */
    @Override
    public boolean mouseDragged(Context context) {
        if (!draggingRange || context.button() != 0
                || !(context.moduleStack().getItem() instanceof FeederModuleItem feeder)) return false;
        updateRange(context, feeder, context.mouseX(), context.panelX());
        return true;
    }

    /** Ends a range drag when the primary mouse button is released. */
    @Override
    public boolean mouseReleased(Context context) {
        if (context.button() == 0 && draggingRange) {
            draggingRange = false;
            return true;
        }
        return false;
    }

    /** Returns contextual tooltips for the range slider, close button, or hovered species toggle. */
    @Override
    public List<Component> getTooltip(Context context) {
        if (!(context.moduleStack().getItem() instanceof FeederModuleItem feeder)) return List.of();
        int panelX = context.panelX();
        int panelY = context.panelY();
        if (isRangeSliderAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(
                    Component.translatable("screen.praeteritum_futurum.feeder.range.tooltip",
                            feeder.getAttractionRange(context.moduleStack()),
                            Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get()).withStyle(ChatFormatting.AQUA),
                    Component.translatable("screen.praeteritum_futurum.feeder.range.hint")
                            .withStyle(ChatFormatting.GOLD));
        }
        if (isCloseButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.return_to_machine")
                    .withStyle(ChatFormatting.AQUA));
        }
        for (FeederModuleItem.Species species : FeederModuleItem.Species.values()) {
            if (isSpeciesButtonAt(context.mouseX(), context.mouseY(), panelX, panelY, species)) {
                boolean enabled = (feeder.getSpeciesMask(context.moduleStack()) & species.getMask()) != 0;
                return List.of(
                        species.getDisplayName().withStyle(ChatFormatting.AQUA),
                        Component.translatable("module.praeteritum_futurum.feeder_module.species."
                                + (enabled ? "enabled" : "disabled")).withStyle(
                                enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                        Component.translatable("module.praeteritum_futurum.feeder_module.species.click_hint")
                                .withStyle(ChatFormatting.GOLD));
            }
        }
        return List.of();
    }

    /** Draws the panel background and divider beneath its heading. */
    private static void drawPanel(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF171613);
        graphics.fill(x + 1, y + 1, x + PANEL_WIDTH - 1, y + PANEL_HEIGHT - 1, 0xFF6E6759);
        graphics.fill(x + 2, y + 2, x + PANEL_WIDTH - 2, y + PANEL_HEIGHT - 2, 0xFF292720);
        graphics.fill(x + 4, y + 15, x + PANEL_WIDTH - 4, y + 16, 0xFF514B40);
    }

    /** Draws the close control, using a distinct background while hovered. */
    private static void drawCloseButton(GuiGraphics graphics, Font font, int panelX, int panelY, boolean hovered) {
        int x = panelX + CLOSE_BUTTON_X;
        int y = panelY + CLOSE_BUTTON_Y;
        int background = hovered ? 0xFF777064 : 0xFF514B40;
        graphics.fill(x, y, x + CLOSE_BUTTON_SIZE, y + CLOSE_BUTTON_SIZE, 0xFF171613);
        graphics.fill(x + 1, y + 1, x + CLOSE_BUTTON_SIZE - 1,
                y + CLOSE_BUTTON_SIZE - 1, background);
        graphics.drawCenteredString(font, Component.literal("×"),
                x + CLOSE_BUTTON_SIZE / 2, y + 1, 0xFFE9E2D0);
    }

    /** Draws the attraction-range track and thumb for the current configured range. */
    private static void drawRangeSlider(GuiGraphics graphics, int panelX, int panelY,
                                        int range, int maximumRange, boolean hovered) {
        int sliderX = panelX + RANGE_SLIDER_X;
        int sliderY = panelY + RANGE_SLIDER_Y;
        int rangeSpan = maximumRange - FeederModuleItem.MIN_ATTRACTION_RANGE;
        float progress = rangeSpan <= 0 ? 0.0F
                : (float) (range - FeederModuleItem.MIN_ATTRACTION_RANGE) / rangeSpan;
        int thumbX = sliderX + Math.round((RANGE_SLIDER_WIDTH - 1) * progress);
        graphics.fill(sliderX, sliderY, sliderX + RANGE_SLIDER_WIDTH, sliderY + 2, 0xFF444444);
        graphics.fill(sliderX, sliderY, thumbX + 1, sliderY + 2, 0xFF55AAFF);
        int thumbColor = hovered ? 0xFFFFFFFF : 0xFFD8D8D8;
        graphics.fill(thumbX - 3, sliderY - 4, thumbX + 4, sliderY + 6, 0xFF171613);
        graphics.fill(thumbX - 2, sliderY - 3, thumbX + 3, sliderY + 5, thumbColor);
    }

    /** Draws one species toggle and marks whether that species is enabled. */
    private static void drawSpeciesButton(GuiGraphics graphics, Font font, FeederModuleItem feeder,
                                          ItemStack stack, FeederModuleItem.Species species,
                                          int x, int y, boolean hovered) {
        boolean enabled = (feeder.getSpeciesMask(stack) & species.getMask()) != 0;
        int rowColor = hovered ? 0xFF4A473C : enabled ? 0xFF37352D : 0xFF24231F;
        graphics.fill(x, y, x + SPECIES_BUTTON_WIDTH, y + SPECIES_BUTTON_HEIGHT, rowColor);

        Component label = Component.translatable("screen.praeteritum_futurum.feeder.species."
                + species.name().toLowerCase(Locale.ROOT));
        graphics.drawString(font, label, x + 5, y + 2, enabled ? 0xFFE9E2D0 : 0xFF9B9689, false);

        int markerSize = 7;
        int markerX = x + SPECIES_BUTTON_WIDTH - 9;
        int markerY = y + (SPECIES_BUTTON_HEIGHT - markerSize) / 2;
        graphics.fill(markerX, markerY, markerX + markerSize, markerY + markerSize, 0xFF171613);
        graphics.fill(markerX + 1, markerY + 1, markerX + markerSize - 1,
                markerY + markerSize - 1, enabled ? 0xFF4F9B50 : 0xFF625E54);
        if (enabled) {
            graphics.fill(markerX + 2, markerY + 4, markerX + 3, markerY + 5, 0xFFFFFFFF);
            graphics.fill(markerX + 3, markerY + 5, markerX + 4, markerY + 6, 0xFFFFFFFF);
            graphics.fill(markerX + 4, markerY + 4, markerX + 6, markerY + 5, 0xFFFFFFFF);
            graphics.fill(markerX + 5, markerY + 3, markerX + 6, markerY + 4, 0xFFFFFFFF);
        }
    }

    /** Maps a species ordinal to its column in the two-column toggle layout. */
    private static int speciesButtonX(int panelX, FeederModuleItem.Species species) {
        int columns = 2;
        return panelX + SPECIES_START_X
                + species.ordinal() % columns * (SPECIES_BUTTON_WIDTH + SPECIES_BUTTON_GAP_X);
    }

    /** Maps a species ordinal to its row in the two-column toggle layout. */
    private static int speciesButtonY(int panelY, FeederModuleItem.Species species) {
        int columns = 2;
        return panelY + SPECIES_START_Y
                + species.ordinal() / columns * (SPECIES_BUTTON_HEIGHT + SPECIES_BUTTON_GAP_Y);
    }

    /** Checks whether the pointer is over the requested species toggle. */
    private static boolean isSpeciesButtonAt(double mouseX, double mouseY, int panelX, int panelY,
                                             FeederModuleItem.Species species) {
        return isInside(mouseX, mouseY, speciesButtonX(panelX, species), speciesButtonY(panelY, species),
                SPECIES_BUTTON_WIDTH, SPECIES_BUTTON_HEIGHT);
    }

    /** Checks whether the pointer is within the range slider's expanded click area. */
    private static boolean isRangeSliderAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isInside(mouseX, mouseY, panelX + RANGE_SLIDER_X - 4, panelY + RANGE_SLIDER_Y - 5,
                RANGE_SLIDER_WIDTH + 8, 12);
    }

    /** Checks whether the pointer is inside the close button. */
    private static boolean isCloseButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isInside(mouseX, mouseY, panelX + CLOSE_BUTTON_X, panelY + CLOSE_BUTTON_Y,
                CLOSE_BUTTON_SIZE, CLOSE_BUTTON_SIZE);
    }

    /** Tests a rectangle with inclusive top/left edges and exclusive bottom/right edges. */
    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** Maps the pointer position to the bounded range and sends a setting update only when it changes. */
    private static void updateRange(Context context, FeederModuleItem feeder, double mouseX, int panelX) {
        int minimumRange = FeederModuleItem.MIN_ATTRACTION_RANGE;
        int maximumRange = Math.max(minimumRange, Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get());
        double progress = (mouseX - (panelX + RANGE_SLIDER_X)) / (RANGE_SLIDER_WIDTH - 1.0);
        double clampedProgress = Math.max(0.0, Math.min(1.0, progress));
        int newRange = minimumRange + (int) Math.round((maximumRange - minimumRange) * clampedProgress);
        if (newRange == feeder.getAttractionRange(context.moduleStack())) return;
        feeder.setAttractionRange(context.moduleStack(), newRange);
        sendSetting(context, feeder.getAttractionRangeSetting(), newRange);
    }

    /** Encodes a typed Feeder setting using client registry access before sending it to the server. */
    private static void sendSetting(Context context, ModuleSetting<Integer> setting, int value) {
        if (context.minecraft() == null || context.minecraft().player == null) return;
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                context.machinePos(), context.moduleSlot(), setting.id(),
                setting.encodeValue(value, context.minecraft().player.registryAccess())));
    }

    /** Plays the standard UI click sound when a client player is available. */
    private static void playClickSound(Context context) {
        if (context.minecraft() != null && context.minecraft().player != null) {
            context.minecraft().player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }
}