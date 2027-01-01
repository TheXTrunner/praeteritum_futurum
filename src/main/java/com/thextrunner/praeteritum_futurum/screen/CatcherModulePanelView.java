package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.client.ModulePanelClientView;
import com.thextrunner.praeteritum_futurum.item.custom.CatcherModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/** Client-side rendering and input handling for the Catcher configuration panel. */
public final class CatcherModulePanelView implements ModulePanelClientView {
    private static final int PANEL_WIDTH = 162;
    private static final int PANEL_HEIGHT = 67;
    private static final int MODE_BUTTON_WIDTH = 47;
    private static final int MODE_BUTTON_HEIGHT = 13;
    private static final int MODE_START_X = 5;
    private static final int MODE_START_Y = 21;
    private static final int MODE_GAP = 3;
    private static final int RANGE_SLIDER_X = 5;
    private static final int RANGE_SLIDER_Y = 54;
    private static final int RANGE_SLIDER_WIDTH = PANEL_WIDTH - 10;
    private static final int CLOSE_BUTTON_X = PANEL_WIDTH - 15;
    private static final int CLOSE_BUTTON_Y = 3;
    private static final int CLOSE_BUTTON_SIZE = 10;
    private boolean draggingRange;

    /** Creates a view with no active pointer interaction. */
    public CatcherModulePanelView() {
    }

    /** Renders the Catcher mode buttons, item-range slider, and carried stack. */
    @Override
    public void render(Context context) {
        GuiGraphics graphics = context.graphics();
        if (graphics == null || !(context.moduleStack().getItem() instanceof CatcherModuleItem catcher)) return;

        int x = context.panelX();
        int y = context.panelY();
        drawPanel(graphics, x, y);
        graphics.drawString(context.font(), Component.translatable(
                "screen.praeteritum_futurum.catcher.title"), x + 5, y + 4, 0xFFE9E2D0, false);
        drawCloseButton(graphics, context.font(), x, y,
                isInside(context.mouseX(), context.mouseY(), x + CLOSE_BUTTON_X, y + CLOSE_BUTTON_Y,
                        CLOSE_BUTTON_SIZE, CLOSE_BUTTON_SIZE));

        CatcherModuleItem.CollectionMode currentMode = catcher.getCollectionMode(context.moduleStack());
        for (CatcherModuleItem.CollectionMode mode : CatcherModuleItem.CollectionMode.values()) {
            int buttonX = modeButtonX(x, mode);
            drawModeButton(graphics, context.font(), mode, currentMode == mode, buttonX, y + MODE_START_Y,
                    isInside(context.mouseX(), context.mouseY(), buttonX, y + MODE_START_Y,
                            MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT));
        }

        int maximumRange = Math.max(CatcherModuleItem.MIN_ITEM_RANGE,
                Config.Machine.CATCHER_MAX_ITEM_RANGE.get());
        int range = catcher.getItemRange(context.moduleStack());
        graphics.drawString(context.font(), Component.translatable(
                "screen.praeteritum_futurum.catcher.item_range", range, maximumRange),
                x + 5, y + 39, 0xFFE9E2D0, false);
        drawRangeSlider(graphics, x, y, range, maximumRange,
                isInside(context.mouseX(), context.mouseY(), x + RANGE_SLIDER_X - 4,
                        y + RANGE_SLIDER_Y - 5, RANGE_SLIDER_WIDTH + 8, 12));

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

    /** Handles clicks on the close button, collection modes, and item-range slider.
     *
     * @param context current panel view and pointer state
     * @return whether this panel consumed the click
     */
    @Override
    public boolean mouseClicked(Context context) {
        if (!(context.moduleStack().getItem() instanceof CatcherModuleItem catcher)) return false;
        int x = context.panelX();
        int y = context.panelY();

        if (context.button() == 0 && isInside(context.mouseX(), context.mouseY(),
                x + CLOSE_BUTTON_X, y + CLOSE_BUTTON_Y, CLOSE_BUTTON_SIZE, CLOSE_BUTTON_SIZE)) {
            playClickSound(context);
            context.close();
            return true;
        }

        if (context.button() == 0) {
            for (CatcherModuleItem.CollectionMode mode : CatcherModuleItem.CollectionMode.values()) {
                int buttonX = modeButtonX(x, mode);
                if (!isInside(context.mouseX(), context.mouseY(), buttonX, y + MODE_START_Y,
                        MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT)) continue;
                if (mode != catcher.getCollectionMode(context.moduleStack())) {
                    catcher.setCollectionMode(context.moduleStack(), mode);
                    sendSetting(context, catcher.getModeSetting(), mode.ordinal());
                    playClickSound(context);
                }
                return true;
            }
            if (isRangeSliderAt(context.mouseX(), context.mouseY(), x, y)) {
                draggingRange = true;
                updateRange(context, catcher, context.mouseX(), x);
                playClickSound(context);
                return true;
            }
        }
        return context.panel().getBounds().contains(
                context.mouseX(), context.mouseY(), context.leftPos(), context.topPos());
    }

    /** Updates the item range while the slider is being dragged.
     *
     * @param context current panel view and pointer state
     * @return whether a slider drag is active
     */
    @Override
    public boolean mouseDragged(Context context) {
        if (!draggingRange || !(context.moduleStack().getItem() instanceof CatcherModuleItem catcher)) return false;
        updateRange(context, catcher, context.mouseX(), context.panelX());
        return true;
    }

    /** Ends an active range-slider drag.
     *
     * @param context current panel view state
     * @return whether this panel consumed the release
     */
    @Override
    public boolean mouseReleased(Context context) {
        if (!draggingRange) return false;
        draggingRange = false;
        return true;
    }

    /** Draws the Catcher panel background and section divider.
     *
     * @param graphics drawing context
     * @param x panel left coordinate
     * @param y panel top coordinate
     */
    private static void drawPanel(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF171613);
        graphics.fill(x + 1, y + 1, x + PANEL_WIDTH - 1, y + PANEL_HEIGHT - 1, 0xFF6E6759);
        graphics.fill(x + 2, y + 2, x + PANEL_WIDTH - 2, y + PANEL_HEIGHT - 2, 0xFF292720);
        graphics.fill(x + 4, y + 16, x + PANEL_WIDTH - 4, y + 17, 0xFF514B40);
    }

    /** Draws the panel close button with hover feedback.
     *
     * @param graphics drawing context
     * @param font font used for the close glyph
     * @param panelX panel left coordinate
     * @param panelY panel top coordinate
     * @param hovered whether the pointer is over the button
     */
    private static void drawCloseButton(GuiGraphics graphics, net.minecraft.client.gui.Font font,
                                        int panelX, int panelY, boolean hovered) {
        int x = panelX + CLOSE_BUTTON_X;
        int y = panelY + CLOSE_BUTTON_Y;
        int background = hovered ? 0xFF777064 : 0xFF514B40;
        graphics.fill(x, y, x + CLOSE_BUTTON_SIZE, y + CLOSE_BUTTON_SIZE, 0xFF171613);
        graphics.fill(x + 1, y + 1, x + CLOSE_BUTTON_SIZE - 1,
                y + CLOSE_BUTTON_SIZE - 1, background);
        graphics.drawCenteredString(font, Component.literal("×"),
                x + CLOSE_BUTTON_SIZE / 2, y + 1, 0xFFE9E2D0);
    }

    /** Draws one collection-mode button with selected and hover states.
     *
     * @param graphics drawing context
     * @param font font used for the localized mode label
     * @param mode collection mode represented by the button
     * @param selected whether this mode is active
     * @param x button left coordinate
     * @param y button top coordinate
     * @param hovered whether the pointer is over the button
     */
    private static void drawModeButton(GuiGraphics graphics, net.minecraft.client.gui.Font font,
                                       CatcherModuleItem.CollectionMode mode, boolean selected,
                                       int x, int y, boolean hovered) {
        int fill = selected ? 0xFF4F7251 : hovered ? 0xFF4A473C : 0xFF24231F;
        graphics.fill(x, y, x + MODE_BUTTON_WIDTH, y + MODE_BUTTON_HEIGHT, 0xFF171613);
        graphics.fill(x + 1, y + 1, x + MODE_BUTTON_WIDTH - 1,
                y + MODE_BUTTON_HEIGHT - 1, fill);
        Component label = Component.translatable("screen.praeteritum_futurum.catcher.mode."
                + mode.name().toLowerCase(Locale.ROOT));
        graphics.drawCenteredString(font, label, x + MODE_BUTTON_WIDTH / 2, y + 3,
                selected ? 0xFFFFFFFF : 0xFFD8D8D8);
    }

    /** Draws the item-range slider track and thumb for the current configured range.
     *
     * @param graphics drawing context
     * @param panelX panel left coordinate
     * @param panelY panel top coordinate
     * @param range current item collection range
     * @param maximumRange configured upper bound
     * @param hovered whether the pointer is over the slider hit area
     */
    private static void drawRangeSlider(GuiGraphics graphics, int panelX, int panelY,
                                        int range, int maximumRange, boolean hovered) {
        int sliderX = panelX + RANGE_SLIDER_X;
        int sliderY = panelY + RANGE_SLIDER_Y;
        int span = maximumRange - CatcherModuleItem.MIN_ITEM_RANGE;
        float progress = span <= 0 ? 0.0F
                : (float) (range - CatcherModuleItem.MIN_ITEM_RANGE) / span;
        int thumbX = sliderX + Math.round((RANGE_SLIDER_WIDTH - 1) * progress);
        graphics.fill(sliderX, sliderY, sliderX + RANGE_SLIDER_WIDTH, sliderY + 2, 0xFF444444);
        graphics.fill(sliderX, sliderY, thumbX + 1, sliderY + 2, 0xFF55AAFF);
        int thumbColor = hovered ? 0xFFFFFFFF : 0xFFD8D8D8;
        graphics.fill(thumbX - 3, sliderY - 4, thumbX + 4, sliderY + 6, 0xFF171613);
        graphics.fill(thumbX - 2, sliderY - 3, thumbX + 3, sliderY + 5, thumbColor);
    }

    /** Calculates a collection-mode button's horizontal position from its enum order.
     *
     * @param panelX panel left coordinate
     * @param mode mode whose button position is requested
     * @return left coordinate for the mode button
     */
    private static int modeButtonX(int panelX, CatcherModuleItem.CollectionMode mode) {
        return panelX + MODE_START_X + mode.ordinal() * (MODE_BUTTON_WIDTH + MODE_GAP);
    }

    /** Tests whether the pointer is inside the expanded range-slider hit area.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param panelX panel left coordinate
     * @param panelY panel top coordinate
     * @return whether the range slider should handle the pointer
     */
    private static boolean isRangeSliderAt(double mouseX, double mouseY, int panelX, int panelY) {
        return isInside(mouseX, mouseY, panelX + RANGE_SLIDER_X - 4, panelY + RANGE_SLIDER_Y - 5,
                RANGE_SLIDER_WIDTH + 8, 12);
    }

    /** Tests a pointer against a half-open rectangle.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param x rectangle left coordinate
     * @param y rectangle top coordinate
     * @param width rectangle width
     * @param height rectangle height
     * @return whether the pointer lies inside the rectangle
     */
    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** Maps the pointer to the configured range, updates the module, and sends the setting change.
     *
     * @param context current panel and machine context
     * @param catcher active Catcher module item
     * @param mouseX pointer x coordinate
     * @param panelX panel left coordinate
     */
    private static void updateRange(Context context, CatcherModuleItem catcher, double mouseX, int panelX) {
        int min = CatcherModuleItem.MIN_ITEM_RANGE;
        int max = Math.max(min, Config.Machine.CATCHER_MAX_ITEM_RANGE.get());
        double progress = (mouseX - (panelX + RANGE_SLIDER_X)) / (RANGE_SLIDER_WIDTH - 1.0);
        double clamped = Math.max(0.0, Math.min(1.0, progress));
        int range = min + (int) Math.round((max - min) * clamped);
        if (range == catcher.getItemRange(context.moduleStack())) return;
        catcher.setItemRange(context.moduleStack(), range);
        sendSetting(context, catcher.getItemRangeSetting(), range);
    }

    /** Encodes an integer module setting and sends it to the server for the active module slot.
     *
     * @param context current panel and machine context
     * @param setting setting descriptor to encode
     * @param value new setting value
     */
    private static void sendSetting(Context context, ModuleSetting<Integer> setting, int value) {
        if (context.minecraft() == null || context.minecraft().player == null) return;
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                context.machinePos(), context.moduleSlot(), setting.id(),
                setting.encodeValue(value, context.minecraft().player.registryAccess())));
    }

    /** Plays the panel click sound when a client player is available.
     *
     * @param context current panel context
     */
    private static void playClickSound(Context context) {
        if (context.minecraft() != null && context.minecraft().player != null) {
            context.minecraft().player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }
}