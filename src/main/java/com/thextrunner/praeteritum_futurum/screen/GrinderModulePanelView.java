package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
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

/** Client view for the Grinder's target-selection and settings panels. */
public final class GrinderModulePanelView implements ModulePanelClientView {
    private static final int PANEL_WIDTH = 162;
    private static final int PANEL_HEIGHT = 67;
    private static final int TARGET_BUTTON_WIDTH = 74;
    private static final int TARGET_BUTTON_HEIGHT = 9;
    private static final int TARGET_START_Y = 38;
    private static final int SPECIES_ACTIONS_Y = 27;
    private static final int SELECT_ALL_X = PANEL_WIDTH - 61;
    private static final int SELECT_ALL_WIDTH = 25;
    private static final int SELECT_NONE_X = PANEL_WIDTH - 32;
    private static final int SELECT_NONE_WIDTH = 27;
    private static final int SPECIES_ACTION_BUTTON_HEIGHT = 10;
    private static final int TARGET_PAGE_SIZE = 6;
    private static final int CATEGORY_Y = 16;
    private static final int CATEGORY_HEIGHT = 10;
    private static final int CATEGORY_WIDTH = 49;
    private static final int RANGE_SLIDER_X = 12;
    private static final int RANGE_SLIDER_Y = 39;
    private static final int RANGE_SLIDER_WIDTH = PANEL_WIDTH - RANGE_SLIDER_X * 2;
    private static final int ADULT_KEEP_SLIDER_Y = 59;
    private static final int PAGE_PREVIOUS_X = PANEL_WIDTH - 45;
    private static final int PAGE_NEXT_X = PANEL_WIDTH - 19;
    private static final int PAGE_BUTTON_SIZE = 12;
    private static final int CLOSE_BUTTON_X = PANEL_WIDTH - 15;
    private static final int CLOSE_BUTTON_SIZE = 10;
    private boolean draggingRange;
    private boolean draggingAdultsToKeep;
    private Tab tab = Tab.LIVESTOCK;
    private int hostilePage;

    /** Creates the client view for Grinder target and settings controls. */
    public GrinderModulePanelView() {
    }

    private enum Tab {
        LIVESTOCK,
        HOSTILE,
        SETTINGS
    }

    /** Draws the active target/settings tab and the carried-item preview when applicable. */
    @Override
    public void render(Context context) {
        GuiGraphics graphics = context.graphics();
        if (graphics == null || !(context.moduleStack().getItem() instanceof GrinderModuleItem grinder)) return;
        int panelX = context.panelX();
        int panelY = context.panelY();
        drawPanel(graphics, panelX, panelY);
        graphics.drawString(context.font(), Component.translatable(
                "screen.praeteritum_futurum.grinder.title"), panelX + 5, panelY + 4, 0xFFE9E2D0, false);
        drawCloseButton(graphics, context.font(), panelX, panelY,
                isCloseButtonAt(context.mouseX(), context.mouseY(), panelX, panelY));
        drawCategoryTabs(graphics, context.font(), panelX, panelY, tab,
                isCategoryAt(context.mouseX(), context.mouseY(), panelX, panelY, Tab.LIVESTOCK),
                isCategoryAt(context.mouseX(), context.mouseY(), panelX, panelY, Tab.HOSTILE),
                isCategoryAt(context.mouseX(), context.mouseY(), panelX, panelY, Tab.SETTINGS));

        if (tab == Tab.HOSTILE) {
            drawHostileTargets(context, grinder, panelX, panelY);
        } else if (tab == Tab.SETTINGS) {
            drawSettings(context, grinder, panelX, panelY);
        } else {
            drawLivestockTargets(context, grinder, panelX, panelY);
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

    /** Handles tab/page selection, target toggles, and Grinder settings sliders. */
    @Override
    public boolean mouseClicked(Context context) {
        if (!(context.moduleStack().getItem() instanceof GrinderModuleItem grinder)) return false;
        int panelX = context.panelX();
        int panelY = context.panelY();
        if (context.button() == 0 && isCloseButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            playClickSound(context);
            context.close();
            return true;
        }
        Tab clickedTab = getTabAt(context.mouseX(), context.mouseY(), panelX, panelY);
        if (context.button() == 0 && clickedTab != null) {
            tab = clickedTab;
            if (tab == Tab.HOSTILE) hostilePage = 0;
            draggingRange = false;
            draggingAdultsToKeep = false;
            playClickSound(context);
            return true;
        }
        if (tab == Tab.SETTINGS && context.button() == 0
                && isRangeSliderAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            draggingRange = true;
            draggingAdultsToKeep = false;
            playClickSound(context);
            updateRange(context, grinder, context.mouseX(), panelX);
            return true;
        }
        if (tab == Tab.SETTINGS && context.button() == 0
                && isAdultsToKeepSliderAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            draggingAdultsToKeep = true;
            draggingRange = false;
            playClickSound(context);
            updateAdultsToKeep(context, grinder, context.mouseX(), panelX);
            return true;
        }
        if (context.button() == 0) {
            if (tab == Tab.HOSTILE && isHostilePageButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
                int pageCount = getHostilePageCount();
                hostilePage = Math.floorMod(hostilePage
                        + (context.mouseX() < panelX + PAGE_NEXT_X ? -1 : 1), pageCount);
                playClickSound(context);
                return true;
            }
            if (tab == Tab.LIVESTOCK) {
                if (isSelectAllButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
                    updateSpeciesMask(context, grinder, GrinderModuleItem.ALL_SPECIES_MASK);
                    playClickSound(context);
                    return true;
                }
                if (isSelectNoneButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
                    updateSpeciesMask(context, grinder, 0);
                    playClickSound(context);
                    return true;
                }
                for (GrinderModuleItem.Species species : GrinderModuleItem.Species.values()) {
                    if (!isTargetButtonAt(context.mouseX(), context.mouseY(), panelX, panelY,
                            species.ordinal())) continue;
                    int nextMask = grinder.getSpeciesMask(context.moduleStack()) ^ species.getMask();
                    grinder.setSpeciesMask(context.moduleStack(), nextMask);
                    sendSetting(context, grinder.getSpeciesMaskSetting(), nextMask);
                    playClickSound(context);
                    return true;
                }
            } else if (tab == Tab.HOSTILE) {
                GrinderModuleItem.HostileTarget[] targets = GrinderModuleItem.HostileTarget.values();
                int firstTarget = hostilePage * TARGET_PAGE_SIZE;
                for (int index = firstTarget; index < Math.min(firstTarget + TARGET_PAGE_SIZE, targets.length); index++) {
                    GrinderModuleItem.HostileTarget target = targets[index];
                    if (!isTargetButtonAt(context.mouseX(), context.mouseY(), panelX, panelY,
                            index - firstTarget)) continue;
                    long nextMask = grinder.getHostileTargetMask(context.moduleStack()) ^ target.getMask();
                    grinder.setHostileTargetMask(context.moduleStack(), nextMask);
                    sendSetting(context, grinder.getHostileTargetMaskSetting(), nextMask);
                    playClickSound(context);
                    return true;
                }
            }
        }
        return context.panel().getBounds().contains(
                context.mouseX(), context.mouseY(), context.leftPos(), context.topPos());
    }

    /** Continues adjusting a settings slider while the primary mouse button is held. */
    @Override
    public boolean mouseDragged(Context context) {
        if (context.button() != 0 || !(context.moduleStack().getItem() instanceof GrinderModuleItem grinder)) {
            return false;
        }
        if (draggingRange) {
            updateRange(context, grinder, context.mouseX(), context.panelX());
            return true;
        }
        if (draggingAdultsToKeep) {
            updateAdultsToKeep(context, grinder, context.mouseX(), context.panelX());
            return true;
        }
        return false;
    }

    /** Ends the active slider drag when the primary mouse button is released. */
    @Override
    public boolean mouseReleased(Context context) {
        if (context.button() == 0 && (draggingRange || draggingAdultsToKeep)) {
            draggingRange = false;
            draggingAdultsToKeep = false;
            return true;
        }
        return false;
    }

    /** Returns tooltips for the active tab's controls and hovered targets. */
    @Override
    public List<Component> getTooltip(Context context) {
        if (!(context.moduleStack().getItem() instanceof GrinderModuleItem grinder)) return List.of();
        int panelX = context.panelX();
        int panelY = context.panelY();
        if (tab == Tab.SETTINGS && isRangeSliderAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(
                    Component.translatable("screen.praeteritum_futurum.grinder.range.tooltip",
                            grinder.getAttractionRange(context.moduleStack()),
                            Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get()).withStyle(ChatFormatting.AQUA),
                    Component.translatable("screen.praeteritum_futurum.grinder.range.hint")
                            .withStyle(ChatFormatting.GOLD));
        }
        if (tab == Tab.SETTINGS
                && isAdultsToKeepSliderAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(
                    Component.translatable("screen.praeteritum_futurum.grinder.adults_to_keep.tooltip",
                            grinder.getAdultsToKeep(context.moduleStack())).withStyle(ChatFormatting.AQUA),
                    Component.translatable("screen.praeteritum_futurum.grinder.adults_to_keep.hint")
                            .withStyle(ChatFormatting.GOLD));
        }
        if (isCloseButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.return_to_machine")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (isCategoryAt(context.mouseX(), context.mouseY(), panelX, panelY, Tab.LIVESTOCK)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.grinder.livestock.tooltip")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (isCategoryAt(context.mouseX(), context.mouseY(), panelX, panelY, Tab.HOSTILE)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.grinder.hostile.tooltip")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (isCategoryAt(context.mouseX(), context.mouseY(), panelX, panelY, Tab.SETTINGS)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.grinder.settings.tooltip")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (tab == Tab.LIVESTOCK && isSelectAllButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.grinder.select_all.tooltip")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (tab == Tab.LIVESTOCK && isSelectNoneButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.grinder.select_none.tooltip")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (tab == Tab.HOSTILE && isHostilePageButtonAt(context.mouseX(), context.mouseY(), panelX, panelY)) {
            return List.of(Component.translatable("screen.praeteritum_futurum.grinder.hostile.pages",
                    hostilePage + 1, getHostilePageCount()).withStyle(ChatFormatting.AQUA));
        }
        if (tab == Tab.LIVESTOCK) {
            for (GrinderModuleItem.Species species : GrinderModuleItem.Species.values()) {
                if (!isTargetButtonAt(context.mouseX(), context.mouseY(), panelX, panelY, species.ordinal())) continue;
                boolean enabled = grinder.isSpeciesEnabled(context.moduleStack(), species);
                return List.of(
                        species.getDisplayName().withStyle(ChatFormatting.AQUA),
                        Component.translatable("module.praeteritum_futurum.grinder_module.species."
                                + (enabled ? "enabled" : "disabled")).withStyle(
                                enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
        } else if (tab == Tab.HOSTILE) {
            GrinderModuleItem.HostileTarget[] targets = GrinderModuleItem.HostileTarget.values();
            int firstTarget = hostilePage * TARGET_PAGE_SIZE;
            for (int index = firstTarget; index < Math.min(firstTarget + TARGET_PAGE_SIZE, targets.length); index++) {
                GrinderModuleItem.HostileTarget target = targets[index];
                if (!isTargetButtonAt(context.mouseX(), context.mouseY(), panelX, panelY,
                        index - firstTarget)) continue;
                boolean enabled = grinder.isHostileTargetEnabled(context.moduleStack(), target);
                return List.of(target.getDisplayName().withStyle(ChatFormatting.AQUA),
                        Component.translatable("module.praeteritum_futurum.grinder_module.species."
                                + (enabled ? "enabled" : "disabled")).withStyle(
                                enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY));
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
        int y = panelY + 3;
        graphics.fill(x, y, x + CLOSE_BUTTON_SIZE, y + CLOSE_BUTTON_SIZE, 0xFF171613);
        graphics.fill(x + 1, y + 1, x + CLOSE_BUTTON_SIZE - 1,
                y + CLOSE_BUTTON_SIZE - 1, hovered ? 0xFF777064 : 0xFF514B40);
        graphics.drawCenteredString(font, Component.literal("×"), x + CLOSE_BUTTON_SIZE / 2, y + 1, 0xFFE9E2D0);
    }

    /** Draws the livestock, hostile, and settings tabs with their current hover and selection states. */
    private static void drawCategoryTabs(GuiGraphics graphics, Font font, int panelX, int panelY, Tab selectedTab,
                                         boolean livestockHovered, boolean hostileHovered, boolean settingsHovered) {
        drawCategoryTab(graphics, font, panelX + 5, panelY + CATEGORY_Y, CATEGORY_WIDTH,
                Component.translatable("screen.praeteritum_futurum.grinder.livestock"),
                selectedTab == Tab.LIVESTOCK, livestockHovered);
        drawCategoryTab(graphics, font, panelX + 56, panelY + CATEGORY_Y, CATEGORY_WIDTH,
                Component.translatable("screen.praeteritum_futurum.grinder.hostile"),
                selectedTab == Tab.HOSTILE, hostileHovered);
        drawCategoryTab(graphics, font, panelX + 107, panelY + CATEGORY_Y, CATEGORY_WIDTH,
                Component.translatable("screen.praeteritum_futurum.grinder.settings"),
                selectedTab == Tab.SETTINGS, settingsHovered);
    }

    /** Draws one category tab and highlights it when selected or hovered. */
    private static void drawCategoryTab(GuiGraphics graphics, Font font, int x, int y, int width,
                                        Component label, boolean selected, boolean hovered) {
        graphics.fill(x, y, x + width, y + CATEGORY_HEIGHT,
                hovered ? 0xFF5A5549 : selected ? 0xFF49463C : 0xFF24231F);
        graphics.drawCenteredString(font, label, x + width / 2, y + 1,
                selected ? 0xFFFFE6A8 : 0xFFB7B1A3);
    }

    /** Draws livestock selection counts, bulk controls, and per-species toggles. */
    private static void drawLivestockTargets(Context context, GrinderModuleItem grinder, int panelX, int panelY) {
        int selectedCount = Integer.bitCount(grinder.getSpeciesMask(context.moduleStack()));
        int speciesCount = GrinderModuleItem.Species.values().length;
        context.graphics().drawString(context.font(), Component.translatable(
                        "screen.praeteritum_futurum.grinder.livestock.selected", selectedCount, speciesCount),
                panelX + 5, panelY + SPECIES_ACTIONS_Y + 1, 0xFFE9E2D0, false);
        drawSpeciesActionButton(context.graphics(), context.font(), panelX + SELECT_ALL_X,
                panelY + SPECIES_ACTIONS_Y, SELECT_ALL_WIDTH,
                Component.translatable("screen.praeteritum_futurum.grinder.select_all"),
                isSelectAllButtonAt(context.mouseX(), context.mouseY(), panelX, panelY));
        drawSpeciesActionButton(context.graphics(), context.font(), panelX + SELECT_NONE_X,
                panelY + SPECIES_ACTIONS_Y, SELECT_NONE_WIDTH,
                Component.translatable("screen.praeteritum_futurum.grinder.select_none"),
                isSelectNoneButtonAt(context.mouseX(), context.mouseY(), panelX, panelY));
        for (GrinderModuleItem.Species species : GrinderModuleItem.Species.values()) {
            int index = species.ordinal();
            drawTargetButton(context.graphics(), context.font(), panelX, panelY, index,
                    Component.translatable("screen.praeteritum_futurum.grinder.species."
                            + species.name().toLowerCase(Locale.ROOT)),
                    grinder.isSpeciesEnabled(context.moduleStack(), species),
                    isTargetButtonAt(context.mouseX(), context.mouseY(), panelX, panelY, index));
        }
    }

    /** Draws a bulk species-selection button with its hover state. */
    private static void drawSpeciesActionButton(GuiGraphics graphics, Font font, int x, int y, int width,
                                                Component label, boolean hovered) {
        graphics.fill(x, y, x + width, y + SPECIES_ACTION_BUTTON_HEIGHT,
                hovered ? 0xFF5A5549 : 0xFF37352D);
        graphics.drawCenteredString(font, label, x + width / 2, y + 1, 0xFFE9E2D0);
    }

    /** Draws attraction-range and adult-reserve values with their sliders. */
    private static void drawSettings(Context context, GrinderModuleItem grinder, int panelX, int panelY) {
        int maximumRange = Math.max(GrinderModuleItem.MIN_ATTRACTION_RANGE,
                Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get());
        int range = grinder.getAttractionRange(context.moduleStack());
        int rangeSpan = maximumRange - GrinderModuleItem.MIN_ATTRACTION_RANGE;
        float rangeProgress = rangeSpan == 0 ? 0.0F
                : (float) (range - GrinderModuleItem.MIN_ATTRACTION_RANGE) / rangeSpan;
        context.graphics().drawString(context.font(), Component.translatable(
                        "screen.praeteritum_futurum.grinder.range", range, maximumRange),
                panelX + 5, panelY + 27, 0xFFE9E2D0, false);
        drawSettingSlider(context.graphics(), panelX, panelY, RANGE_SLIDER_Y, rangeProgress,
                isRangeSliderAt(context.mouseX(), context.mouseY(), panelX, panelY));

        int adultsToKeep = grinder.getAdultsToKeep(context.moduleStack());
        context.graphics().drawString(context.font(), Component.translatable(
                        "screen.praeteritum_futurum.grinder.adults_to_keep", adultsToKeep),
                panelX + 5, panelY + 45, 0xFFE9E2D0, false);
        drawSettingSlider(context.graphics(), panelX, panelY, ADULT_KEEP_SLIDER_Y,
                (float) adultsToKeep / GrinderModuleItem.MAX_ADULT_KEEP_COUNT,
                isAdultsToKeepSliderAt(context.mouseX(), context.mouseY(), panelX, panelY));
    }

    /** Draws the current page of hostile targets and its page-navigation controls. */
    private void drawHostileTargets(Context context, GrinderModuleItem grinder, int panelX, int panelY) {
        context.graphics().drawString(context.font(), Component.translatable(
                "screen.praeteritum_futurum.grinder.hostile.hint"), panelX + 5, panelY + 28,
                0xFFE9E2D0, false);
        int pageCount = getHostilePageCount();
        drawHostilePageControls(context.graphics(), context.font(), panelX, panelY, pageCount,
                isHostilePagePreviousButtonAt(context.mouseX(), context.mouseY(), panelX, panelY),
                isHostilePageNextButtonAt(context.mouseX(), context.mouseY(), panelX, panelY));

        GrinderModuleItem.HostileTarget[] targets = GrinderModuleItem.HostileTarget.values();
        int firstTarget = hostilePage * TARGET_PAGE_SIZE;
        for (int index = firstTarget; index < Math.min(firstTarget + TARGET_PAGE_SIZE, targets.length); index++) {
            GrinderModuleItem.HostileTarget target = targets[index];
            int pageIndex = index - firstTarget;
            drawTargetButton(context.graphics(), context.font(), panelX, panelY, pageIndex,
                    target.getDisplayName(), grinder.isHostileTargetEnabled(context.moduleStack(), target),
                    isTargetButtonAt(context.mouseX(), context.mouseY(), panelX, panelY, pageIndex));
        }
    }

    /** Draws previous/next controls and the current hostile-target page number. */
    private void drawHostilePageControls(GuiGraphics graphics, Font font, int panelX, int panelY,
                                         int pageCount, boolean previousHovered, boolean nextHovered) {
        int y = panelY + 26;
        int previousX = panelX + PAGE_PREVIOUS_X;
        int nextX = panelX + PAGE_NEXT_X;
        drawPageButton(graphics, font, previousX, y, "<", previousHovered);
        drawPageButton(graphics, font, nextX, y, ">", nextHovered);
        Component page = Component.translatable("screen.praeteritum_futurum.grinder.hostile.pages",
                hostilePage + 1, pageCount);
        graphics.drawCenteredString(font, page,
                panelX + (PAGE_PREVIOUS_X + PAGE_BUTTON_SIZE + PAGE_NEXT_X) / 2, y + 2, 0xFFE9E2D0);
    }

    /** Draws a hostile-target page arrow button with its hover state. */
    private static void drawPageButton(GuiGraphics graphics, Font font, int x, int y, String label, boolean hovered) {
        graphics.fill(x, y, x + PAGE_BUTTON_SIZE, y + PAGE_BUTTON_SIZE,
                hovered ? 0xFF5A5549 : 0xFF37352D);
        graphics.drawCenteredString(font, label, x + PAGE_BUTTON_SIZE / 2, y + 2, 0xFFE9E2D0);
    }

    /** Draws a target toggle, truncating its label to fit beside the enabled-state marker. */
    private static void drawTargetButton(GuiGraphics graphics, Font font, int panelX, int panelY, int index,
                                         Component label, boolean enabled, boolean hovered) {
        int x = targetButtonX(panelX, index);
        int y = targetButtonY(panelY, index);
        graphics.fill(x, y, x + TARGET_BUTTON_WIDTH, y + TARGET_BUTTON_HEIGHT,
                hovered ? 0xFF4A473C : enabled ? 0xFF37352D : 0xFF24231F);
        int textX = x + 3;
        int markerSize = 6;
        int markerX = x + TARGET_BUTTON_WIDTH - 9;
        int markerY = y + (TARGET_BUTTON_HEIGHT - markerSize) / 2;
        graphics.fill(markerX, markerY, markerX + markerSize, markerY + markerSize, 0xFF171613);
        graphics.fill(markerX + 1, markerY + 1, markerX + markerSize - 1,
                markerY + markerSize - 1, enabled ? 0xFF4F9B50 : 0xFF625E54);
        if (enabled) {
            graphics.fill(markerX + 1, markerY + 3, markerX + 2, markerY + 4, 0xFFFFFFFF);
            graphics.fill(markerX + 2, markerY + 4, markerX + 3, markerY + 5, 0xFFFFFFFF);
            graphics.fill(markerX + 3, markerY + 3, markerX + 4, markerY + 4, 0xFFFFFFFF);
            graphics.fill(markerX + 4, markerY + 2, markerX + 5, markerY + 3, 0xFFFFFFFF);
        }

        int availableTextWidth = markerX - textX - 3;
        String labelText = label.getString();
        String visibleLabel = font.plainSubstrByWidth(labelText, availableTextWidth);
        if (visibleLabel.length() < labelText.length() && availableTextWidth > font.width("...")) {
            visibleLabel = font.plainSubstrByWidth(visibleLabel,
                    availableTextWidth - font.width("...")) + "...";
        }
        graphics.drawString(font, visibleLabel, textX, y, enabled ? 0xFFE9E2D0 : 0xFF9B9689, false);
    }

    /** Draws a settings slider at the supplied normalized progress value. */
    private static void drawSettingSlider(GuiGraphics graphics, int panelX, int panelY, int sliderY,
                                         float progress, boolean hovered) {
        int sliderX = panelX + RANGE_SLIDER_X;
        int y = panelY + sliderY;
        int thumbX = sliderX + Math.round((RANGE_SLIDER_WIDTH - 1) * Math.clamp(progress, 0.0F, 1.0F));
        graphics.fill(sliderX, y, sliderX + RANGE_SLIDER_WIDTH, y + 2, 0xFF444444);
        graphics.fill(sliderX, y, thumbX + 1, y + 2, 0xFF55AAFF);
        graphics.fill(thumbX - 3, y - 4, thumbX + 4, y + 6, 0xFF171613);
        graphics.fill(thumbX - 2, y - 3, thumbX + 3, y + 5,
                hovered ? 0xFFFFFFFF : 0xFFD8D8D8);
    }


    /** Maps the pointer to the configured range, clamps it to the server maximum, and sends changes. */
    private static void updateRange(Context context, GrinderModuleItem grinder, double mouseX, int panelX) {
        int maximumRange = Math.max(GrinderModuleItem.MIN_ATTRACTION_RANGE,
                Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get());
        double progress = (mouseX - (panelX + RANGE_SLIDER_X)) / (RANGE_SLIDER_WIDTH - 1);
        int range = Math.clamp(GrinderModuleItem.MIN_ATTRACTION_RANGE
                + (int) Math.round(progress * (maximumRange - GrinderModuleItem.MIN_ATTRACTION_RANGE)),
                GrinderModuleItem.MIN_ATTRACTION_RANGE, maximumRange);
        if (range == grinder.getAttractionRange(context.moduleStack())) return;
        grinder.setAttractionRange(context.moduleStack(), range);
        sendSetting(context, grinder.getAttractionRangeSetting(), range);
    }

    /** Maps the pointer to the configured per-species adult reserve and sends changes. */
    private static void updateAdultsToKeep(Context context, GrinderModuleItem grinder, double mouseX, int panelX) {
        double progress = (mouseX - (panelX + RANGE_SLIDER_X)) / (RANGE_SLIDER_WIDTH - 1);
        int count = Math.clamp((int) Math.round(progress * GrinderModuleItem.MAX_ADULT_KEEP_COUNT),
                0, GrinderModuleItem.MAX_ADULT_KEEP_COUNT);
        if (count == grinder.getAdultsToKeep(context.moduleStack())) return;
        grinder.setAdultsToKeep(context.moduleStack(), count);
        sendSetting(context, grinder.getAdultsToKeepSetting(), count);
    }

    /** Applies a bulk livestock selection and synchronizes it through the module's validated setting. */
    private static void updateSpeciesMask(Context context, GrinderModuleItem grinder, int speciesMask) {
        if (speciesMask == grinder.getSpeciesMask(context.moduleStack())) return;
        grinder.setSpeciesMask(context.moduleStack(), speciesMask);
        sendSetting(context, grinder.getSpeciesMaskSetting(), speciesMask);
    }

    /** Encodes a typed Grinder setting using client registry access before sending it to the server. */
    private static <T> void sendSetting(Context context, ModuleSetting<T> setting, T value) {
        if (context.minecraft() == null || context.minecraft().player == null) return;
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                context.machinePos(), context.moduleSlot(), setting.id(),
                setting.encodeValue(value, context.minecraft().player.registryAccess())));
    }

    /** Checks whether the pointer is inside the attraction-range slider. */
    private static boolean isRangeSliderAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isSettingSliderAt(mouseX, mouseY, panelX, panelY, RANGE_SLIDER_Y);
    }

    /** Checks whether the pointer is inside the adult-reserve slider. */
    private static boolean isAdultsToKeepSliderAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isSettingSliderAt(mouseX, mouseY, panelX, panelY, ADULT_KEEP_SLIDER_Y);
    }

    /** Checks the shared slider hit area at the requested panel row. */
    private static boolean isSettingSliderAt(double mouseX, double mouseY, int panelX, int panelY, int sliderY) {
        return mouseX >= panelX + RANGE_SLIDER_X - 4
                && mouseX < panelX + RANGE_SLIDER_X + RANGE_SLIDER_WIDTH + 4
                && mouseY >= panelY + sliderY - 4
                && mouseY < panelY + sliderY + 6;
    }

    /** Checks whether the pointer is over the requested category tab. */
    private static boolean isCategoryAt(double mouseX, double mouseY, int panelX, int panelY, Tab tab) {
        return getTabAt(mouseX, mouseY, panelX, panelY) == tab;
    }

    /** Resolves the hovered category tab, or returns {@code null} outside the tab strip. */
    private static Tab getTabAt(double mouseX, double mouseY, int panelX, int panelY) {
        if (mouseY < panelY + CATEGORY_Y || mouseY >= panelY + CATEGORY_Y + CATEGORY_HEIGHT) return null;
        if (isWithinCategory(mouseX, panelX + 5)) return Tab.LIVESTOCK;
        if (isWithinCategory(mouseX, panelX + 56)) return Tab.HOSTILE;
        if (isWithinCategory(mouseX, panelX + 107)) return Tab.SETTINGS;
        return null;
    }

    /** Checks whether the horizontal pointer coordinate lies within a category tab. */
    private static boolean isWithinCategory(double mouseX, int x) {
        return mouseX >= x && mouseX < x + CATEGORY_WIDTH;
    }

    /** Checks whether the pointer is over either hostile-target page button. */
    private static boolean isHostilePageButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isHostilePagePreviousButtonAt(mouseX, mouseY, panelX, panelY)
                || isHostilePageNextButtonAt(mouseX, mouseY, panelX, panelY);
    }

    /** Checks whether the pointer is over the previous-page button. */
    private static boolean isHostilePagePreviousButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isPageButtonAt(mouseX, mouseY, panelX + PAGE_PREVIOUS_X, panelY + 26);
    }

    /** Checks whether the pointer is over the next-page button. */
    private static boolean isHostilePageNextButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isPageButtonAt(mouseX, mouseY, panelX + PAGE_NEXT_X, panelY + 26);
    }

    /** Checks whether the pointer lies within a page-navigation button. */
    private static boolean isPageButtonAt(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + PAGE_BUTTON_SIZE
                && mouseY >= y && mouseY < y + PAGE_BUTTON_SIZE;
    }

    /** Checks whether the pointer is over the target button at the supplied visible index. */
    private static boolean isTargetButtonAt(double mouseX, double mouseY, int panelX, int panelY, int index) {
        int x = targetButtonX(panelX, index);
        int y = targetButtonY(panelY, index);
        return mouseX >= x && mouseX < x + TARGET_BUTTON_WIDTH
                && mouseY >= y && mouseY < y + TARGET_BUTTON_HEIGHT;
    }

    /** Checks whether the pointer is over the select-all livestock button. */
    private static boolean isSelectAllButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isSpeciesActionButtonAt(mouseX, mouseY, panelX, panelY, SELECT_ALL_X, SELECT_ALL_WIDTH);
    }

    /** Checks whether the pointer is over the select-none livestock button. */
    private static boolean isSelectNoneButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isSpeciesActionButtonAt(mouseX, mouseY, panelX, panelY, SELECT_NONE_X, SELECT_NONE_WIDTH);
    }

    /** Checks whether the pointer is inside a bulk species-selection button. */
    private static boolean isSpeciesActionButtonAt(double mouseX, double mouseY, int panelX, int panelY,
                                                   int buttonX, int buttonWidth) {
        return mouseX >= panelX + buttonX && mouseX < panelX + buttonX + buttonWidth
                && mouseY >= panelY + SPECIES_ACTIONS_Y
                && mouseY < panelY + SPECIES_ACTIONS_Y + SPECIES_ACTION_BUTTON_HEIGHT;
    }

    /** Maps a visible target index to its column's left coordinate. */
    private static int targetButtonX(int panelX, int index) {
        return panelX + 5 + index % 2 * 77;
    }

    /** Maps a visible target index to its row's top coordinate. */
    private static int targetButtonY(int panelY, int index) {
        return panelY + TARGET_START_Y + index / 2 * 9;
    }

    /** @return the number of pages needed to show every hostile target */
    private static int getHostilePageCount() {
        return (GrinderModuleItem.HostileTarget.values().length + TARGET_PAGE_SIZE - 1) / TARGET_PAGE_SIZE;
    }

    /** Checks whether the pointer is inside the close button. */
    private static boolean isCloseButtonAt(double mouseX, double mouseY, int panelX, int panelY) {
        int x = panelX + CLOSE_BUTTON_X;
        int y = panelY + 3;
        return mouseX >= x && mouseX < x + CLOSE_BUTTON_SIZE
                && mouseY >= y && mouseY < y + CLOSE_BUTTON_SIZE;
    }

    /** Plays the standard UI click sound when a client player is available. */
    private static void playClickSound(Context context) {
        if (context.minecraft() != null && context.minecraft().player != null) {
            context.minecraft().player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }
}