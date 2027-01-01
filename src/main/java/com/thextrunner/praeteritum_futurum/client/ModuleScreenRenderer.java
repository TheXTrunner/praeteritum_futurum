package com.thextrunner.praeteritum_futurum.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility class for rendering module overlays in GUI screens.
 * <p>
 * Handles the visual representation of module slots in machine config screens:
 * empty slots show a hatch lid placeholder, while installed modules delegate
 * their overlay rendering to their respective item classes.
 */
public class ModuleScreenRenderer {

    /** Creates the renderer utility while preserving the class's public no-argument construction. */
    public ModuleScreenRenderer() {
    }

    /**
     * Renders the overlay for a module slot in the machine config screen.
     * <p>
     * If the slot is empty, renders a hatch lid placeholder. If a module is
     * installed, delegates to the module's {@link BaseModuleItem#renderModuleOverlay}
     * method for static module artwork. Status indicators are rendered in a separate pass
     * after the machine's connection indicators.
     *
     * @param graphics The GUI graphics context
     * @param slot The inventory slot being rendered
     * @param moduleStack The module item stack in the slot (may be empty)
     * @param blockEntity The machine framework block entity
     */
    public static void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack moduleStack, MachineFrameworkBlockEntity blockEntity) {
        renderModuleOverlay(graphics, slot, moduleStack, blockEntity, slot.index);
    }

    /** Renders one module overlay using its machine-wide grid index.
     *
     * @param graphics GUI graphics context
     * @param slot menu slot occupied by the module
     * @param moduleStack installed module stack
     * @param blockEntity machine containing the module
     * @param globalSlotIndex machine-wide module grid slot
     */
    public static void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack moduleStack,
                                           MachineFrameworkBlockEntity blockEntity, int globalSlotIndex) {
        if (moduleStack.isEmpty()) {
            renderHatchLid(graphics, slot.x, slot.y);
        } else if (moduleStack.getItem() instanceof BaseModuleItem baseModule) {
            baseModule.setOverlaySlotIndex(globalSlotIndex);
            baseModule.setOverlayGridLayout(blockEntity.getGridLayout());
            baseModule.renderModuleOverlay(graphics, slot, moduleStack, blockEntity);
            baseModule.renderRedstoneSignalIndicator(
                    graphics, slot.x, slot.y, moduleStack, blockEntity, globalSlotIndex);
        }
    }

    /** Renders module-provided flow connections after all machine slots have been drawn.
     *
     * @param graphics GUI graphics context used for connector rendering
     * @param slots menu slots corresponding to the machine grid
     * @param blockEntity machine whose modules supply the indicators
     * @param leftPos machine GUI left coordinate
     * @param topPos machine GUI top coordinate
     */
    public static void renderModuleFlowIndicators(
            GuiGraphics graphics, List<Slot> slots, MachineFrameworkBlockEntity blockEntity, int leftPos, int topPos) {
        Map<ConnectionKey, List<FlowIndicatorEntry>> connections = new LinkedHashMap<>();
        for (int slotIndex = 0; slotIndex < blockEntity.getGridSize() && slotIndex < slots.size(); slotIndex++) {
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
            if (!(moduleStack.getItem() instanceof BaseModuleItem module)) {
                continue;
            }

            for (ModuleFlowIndicator indicator : module.getModuleFlowIndicators(moduleStack, blockEntity, slotIndex)) {
                if (indicator.flowDirection() == ModuleFlowIndicator.FlowDirection.NONE
                        && !isEffectLink(indicator.shape())
                        && indicator.shape() != ModuleFlowIndicator.Shape.SIGNAL_LINK) {
                    continue;
                }
                int adjacentSlotIndex = indicator.gridDirection().getAdjacentSlotIndex(
                        slotIndex, blockEntity.getGridLayout());
                if (adjacentSlotIndex < 0 || adjacentSlotIndex >= blockEntity.getGridSize()
                        || adjacentSlotIndex >= slots.size()) {
                    continue;
                }

                ConnectionKey key = new ConnectionKey(
                        Math.min(slotIndex, adjacentSlotIndex), Math.max(slotIndex, adjacentSlotIndex));
                connections.computeIfAbsent(key, ignored -> new ArrayList<>())
                        .add(new FlowIndicatorEntry(slotIndex, adjacentSlotIndex, indicator));
            }
        }

        for (Map.Entry<ConnectionKey, List<FlowIndicatorEntry>> connection : connections.entrySet()) {
            List<FlowIndicatorEntry> indicators = connection.getValue();
            boolean hasEffectLink = indicators.stream().anyMatch(entry ->
                    isEffectLink(entry.indicator().shape()));
            boolean hasSignalLink = indicators.stream().anyMatch(entry ->
                    entry.indicator().shape() == ModuleFlowIndicator.Shape.SIGNAL_LINK);
            boolean combinedLink = hasEffectLink && hasSignalLink;

            if (combinedLink) {
                Slot firstSlot = slots.get(connection.getKey().firstSlotIndex());
                Slot secondSlot = slots.get(connection.getKey().secondSlotIndex());
                int midpointX = leftPos + (firstSlot.x + secondSlot.x) / 2 + 8;
                int midpointY = topPos + (firstSlot.y + secondSlot.y) / 2 + 8;
                ModuleFlowIndicator effectIndicator = findEffectIndicator(indicators);
                ModuleFlowIndicator signalIndicator = findIndicator(indicators, ModuleFlowIndicator.Shape.SIGNAL_LINK);
                drawCombinedLink(graphics, midpointX, midpointY, firstSlot.x == secondSlot.x,
                        effectIndicator, signalIndicator);
            }

            for (FlowIndicatorEntry entry : indicators) {
                ModuleFlowIndicator.Shape shape = entry.indicator().shape();
                if (combinedLink && (isEffectLink(shape)
                        || shape == ModuleFlowIndicator.Shape.SIGNAL_LINK)) {
                    continue;
                }
                renderFlowIndicator(graphics, slots.get(entry.moduleSlotIndex()), slots.get(entry.adjacentSlotIndex()),
                        entry.indicator(), leftPos, topPos);
            }
        }

        renderComparatorInputIndicators(graphics, slots, blockEntity, leftPos, topPos);
    }

    /** Draws a nonzero adjacent-module comparator input marker at the Redstone Module side of its connector. */
    /** Draws indicators for active comparator inputs adjacent to installed Redstone Modules.
     *
     * @param graphics GUI graphics context
     * @param slots menu slots corresponding to the machine grid
     * @param blockEntity machine whose circuit inputs are inspected
     * @param leftPos machine GUI left coordinate
     * @param topPos machine GUI top coordinate
     */
    private static void renderComparatorInputIndicators(
            GuiGraphics graphics, List<Slot> slots, MachineFrameworkBlockEntity blockEntity, int leftPos, int topPos) {
        var level = blockEntity.getLevel();
        if (level == null) return;

        for (int slotIndex = 0; slotIndex < blockEntity.getGridSize() && slotIndex < slots.size(); slotIndex++) {
            ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
            if (!(stack.getItem() instanceof RedstoneModuleItem redstoneModule)) continue;

            for (GridDirection direction : GridDirection.VALUES) {
                int adjacentSlotIndex = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridLayout());
                if (adjacentSlotIndex < 0 || adjacentSlotIndex >= blockEntity.getGridSize()
                        || adjacentSlotIndex >= slots.size()
                        || redstoneModule.getAdjacentComparatorInputSignal(level, blockEntity.getBlockPos(),
                        blockEntity, slotIndex, direction) <= 0) {
                    continue;
                }

                Slot moduleSlot = slots.get(slotIndex);
                int moduleLeft = leftPos + moduleSlot.x;
                int moduleTop = topPos + moduleSlot.y;
                int markerX = switch (direction) {
                    case LEFT -> moduleLeft;
                    case RIGHT -> moduleLeft + 16;
                    case UP, DOWN -> moduleLeft + 8;
                };
                int markerY = switch (direction) {
                    case UP -> moduleTop;
                    case DOWN -> moduleTop + 16;
                    case LEFT, RIGHT -> moduleTop + 8;
                };
                drawComparatorInputMarker(graphics, markerX, markerY);
            }
        }
    }

    /** Draws the small cyan marker used for an active adjacent comparator input.
     *
     * @param graphics GUI graphics context
     * @param centerX marker center x coordinate
     * @param centerY marker center y coordinate
     */
    private static void drawComparatorInputMarker(GuiGraphics graphics, int centerX, int centerY) {
        graphics.fill(centerX - 2, centerY - 2, centerX + 3, centerY + 3, 0xFF171717);
        graphics.fill(centerX - 1, centerY - 1, centerX + 2, centerY + 2, 0xFF55E6E6);
    }

    /** Renders module-owned status indicators above connection indicators and static slot overlays.
     *
     * @param graphics GUI graphics context
     * @param slots menu slots corresponding to the machine grid
     * @param blockEntity machine whose modules provide status indicators
     * @param leftPos machine GUI left coordinate
     * @param topPos machine GUI top coordinate
     */
    public static void renderModuleStatusIndicators(
            GuiGraphics graphics, List<Slot> slots, MachineFrameworkBlockEntity blockEntity, int leftPos, int topPos) {
        for (int slotIndex = 0; slotIndex < blockEntity.getGridSize() && slotIndex < slots.size(); slotIndex++) {
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
            if (!(moduleStack.getItem() instanceof BaseModuleItem module)) {
                continue;
            }

            Slot slot = slots.get(slotIndex);
            module.renderModuleStatusOverlay(graphics, leftPos + slot.x, topPos + slot.y,
                    moduleStack, blockEntity, slotIndex);
        }
    }

    /** Draws one directional flow marker or undirected link between neighboring module slots. */
    private static void renderFlowIndicator(
            GuiGraphics graphics, Slot moduleSlot, Slot adjacentSlot,
            ModuleFlowIndicator indicator, int leftPos, int topPos) {
        GridDirection gridDirection = indicator.gridDirection();
        int gridDx = gridDirection == GridDirection.RIGHT ? 1 : gridDirection == GridDirection.LEFT ? -1 : 0;
        int gridDy = gridDirection == GridDirection.DOWN ? 1 : gridDirection == GridDirection.UP ? -1 : 0;
        boolean pointsTowardNeighbor = indicator.flowDirection() != ModuleFlowIndicator.FlowDirection.INTO_MODULE;
        int flowDx = pointsTowardNeighbor ? gridDx : -gridDx;
        int flowDy = pointsTowardNeighbor ? gridDy : -gridDy;

        int moduleCenterX = leftPos + moduleSlot.x + 8;
        int moduleCenterY = topPos + moduleSlot.y + 8;
        int adjacentCenterX = leftPos + adjacentSlot.x + 8;
        int adjacentCenterY = topPos + adjacentSlot.y + 8;
        int sourceCenterX = pointsTowardNeighbor ? moduleCenterX : adjacentCenterX;
        int sourceCenterY = pointsTowardNeighbor ? moduleCenterY : adjacentCenterY;
        int targetCenterX = pointsTowardNeighbor ? adjacentCenterX : moduleCenterX;
        int targetCenterY = pointsTowardNeighbor ? adjacentCenterY : moduleCenterY;
        int midpointX = (moduleCenterX + adjacentCenterX) / 2;
        int midpointY = (moduleCenterY + adjacentCenterY) / 2;
        int startX = sourceCenterX + flowDx * 8;
        int startY = sourceCenterY + flowDy * 8;
        int tipX = targetCenterX - flowDx * 8;
        int tipY = targetCenterY - flowDy * 8;

        if (indicator.linkIconTexture() != null) {
            drawConnectionIcon(graphics, midpointX, midpointY, gridDx == 0,
                    indicator.linkIconTexture(), indicator.color());
            return;
        }

        switch (indicator.shape()) {
            case ARROW -> {
                drawConnector(graphics, startX, startY, tipX, tipY, indicator.color());
                drawArrowHead(graphics, tipX, tipY, flowDx, flowDy, indicator.color());
            }
            case CHEVRON -> {
                drawConnector(graphics, startX, startY, tipX, tipY, indicator.color());
                drawChevronHead(graphics, tipX, tipY, flowDx, flowDy, indicator.color());
            }
            case DOUBLE_ARROW -> {
                drawConnector(graphics, startX, startY, tipX, tipY, indicator.color());
                drawArrowHead(graphics, tipX, tipY, flowDx, flowDy, indicator.color());
                drawArrowHead(graphics, startX, startY, -flowDx, -flowDy, indicator.color());
            }
            case EFFECT_LINK -> drawEffectLink(graphics, midpointX, midpointY, gridDx == 0, indicator.color());
            case FILTER_LINK -> drawFilterLink(graphics, midpointX, midpointY, gridDx == 0, indicator.color());
            case SIGNAL_LINK -> drawSignalLink(graphics, midpointX, midpointY, gridDx == 0, indicator.color());
        }
    }

    /** Checks whether a visual shape represents an effect-style module link.
     *
     * @param shape indicator shape to inspect
     * @return whether the shape is an effect link or filter link
     */
    private static boolean isEffectLink(ModuleFlowIndicator.Shape shape) {
        return shape == ModuleFlowIndicator.Shape.EFFECT_LINK
                || shape == ModuleFlowIndicator.Shape.FILTER_LINK;
    }

    /** Draws the outlined bar used for an effect link.
     *
     * @param graphics GUI graphics context
     * @param x link center x coordinate
     * @param y link center y coordinate
     * @param horizontal whether the bar runs horizontally
     * @param color interior tint
     */
    private static void drawEffectLink(GuiGraphics graphics, int x, int y, boolean horizontal, int color) {
        int outline = 0xFF1B1B1B;
        if (horizontal) {
            graphics.fill(x - 7, y - 2, x + 7, y + 2, outline);
            graphics.fill(x - 6, y - 1, x + 6, y + 1, color);
        } else {
            graphics.fill(x - 2, y - 7, x + 2, y + 7, outline);
            graphics.fill(x - 1, y - 6, x + 1, y + 6, color);
        }
    }

    /** Draws the compact outlined marker used for a redstone signal link.
     *
     * @param graphics GUI graphics context
     * @param x link center x coordinate
     * @param y link center y coordinate
     * @param horizontal whether the marker runs horizontally
     * @param color interior tint
     */
    private static void drawSignalLink(GuiGraphics graphics, int x, int y, boolean horizontal, int color) {
        int outline = 0xFF1B1B1B;
        if (horizontal) {
            graphics.fill(x - 3, y - 2, x + 3, y + 2, outline);
            graphics.fill(x - 2, y - 1, x + 2, y + 1, color);
        } else {
            graphics.fill(x - 2, y - 3, x + 2, y + 3, outline);
            graphics.fill(x - 1, y - 2, x + 1, y + 2, color);
        }
    }

    /** Draws the segmented outlined marker used for a Filter Module connection.
     *
     * @param graphics GUI graphics context
     * @param x link center x coordinate
     * @param y link center y coordinate
     * @param horizontal whether the segments run horizontally
     * @param color interior tint
     */
    private static void drawFilterLink(GuiGraphics graphics, int x, int y, boolean horizontal, int color) {
        int outline = 0xFF1B1B1B;
        if (horizontal) {
            for (int startX : new int[]{x - 7, x - 2, x + 3}) {
                graphics.fill(startX, y - 2, startX + 4, y + 2, outline);
                graphics.fill(startX + 1, y - 1, startX + 3, y + 1, color);
            }
        } else {
            for (int startY : new int[]{y - 7, y - 2, y + 3}) {
                graphics.fill(x - 2, startY, x + 2, startY + 4, outline);
                graphics.fill(x - 1, startY + 1, x + 1, startY + 3, color);
            }
        }
    }

    /** Draws a custom link texture with optional rotation and the indicator tint.
     *
     * @param graphics GUI graphics context
     * @param x icon center x coordinate
     * @param y icon center y coordinate
     * @param rotate whether the texture is rotated by a quarter turn
     * @param texture texture resource to draw
     * @param color packed ARGB tint
     */
    private static void drawConnectionIcon(
            GuiGraphics graphics, int x, int y, boolean rotate, ResourceLocation texture, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        if (rotate) {
            graphics.pose().mulPose(Axis.ZP.rotationDegrees(90));
        }

        RenderSystem.setShaderColor(
                (color >> 16 & 0xFF) / 255.0F,
                (color >> 8 & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                (color >>> 24) / 255.0F);
        try {
            graphics.blit(texture, -8, -8, 0, 0, 16, 16, 16, 16);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            graphics.pose().popPose();
        }
    }

    /** Selects the first effect-style indicator in a shared connection.
     *
     * @param indicators indicators attached to the connection
     * @return first effect or filter link indicator
     * @throws java.util.NoSuchElementException if the list has no effect-style link
     */
    private static ModuleFlowIndicator findEffectIndicator(List<FlowIndicatorEntry> indicators) {
        return indicators.stream()
                .filter(entry -> isEffectLink(entry.indicator().shape()))
                .map(FlowIndicatorEntry::indicator)
                .findFirst()
                .orElseThrow();
    }

    /** Selects the first indicator with the requested shape in a shared connection.
     *
     * @param indicators indicators attached to the connection
     * @param shape requested shape
     * @return first indicator with that shape
     * @throws java.util.NoSuchElementException if no indicator has the requested shape
     */
    private static ModuleFlowIndicator findIndicator(
            List<FlowIndicatorEntry> indicators, ModuleFlowIndicator.Shape shape) {
        return indicators.stream()
                .filter(entry -> entry.indicator().shape() == shape)
                .map(FlowIndicatorEntry::indicator)
                .findFirst()
                .orElseThrow();
    }

    /** Draws the combined effect and signal markers for a shared module connection.
     *
     * @param graphics GUI graphics context
     * @param x connection midpoint x coordinate
     * @param y connection midpoint y coordinate
     * @param verticalConnection whether the connected slots are vertically aligned
     * @param effectIndicator effect or filter marker to draw
     * @param signalIndicator signal marker to draw
     */
    private static void drawCombinedLink(
            GuiGraphics graphics, int x, int y, boolean verticalConnection,
            ModuleFlowIndicator effectIndicator, ModuleFlowIndicator signalIndicator) {
        boolean horizontal = verticalConnection;
        drawLinkMarker(graphics, x, y, horizontal, effectIndicator);
        drawLinkMarker(graphics, x, y, horizontal, signalIndicator);
    }

    /** Draws one link marker using its custom texture when present or its built-in shape otherwise. */
    private static void drawLinkMarker(
            GuiGraphics graphics, int x, int y, boolean horizontal, ModuleFlowIndicator indicator) {
        if (indicator.linkIconTexture() != null) {
            drawConnectionIcon(graphics, x, y, horizontal, indicator.linkIconTexture(), indicator.color());
        } else if (indicator.shape() == ModuleFlowIndicator.Shape.EFFECT_LINK) {
            drawEffectLink(graphics, x, y, horizontal, indicator.color());
        } else if (indicator.shape() == ModuleFlowIndicator.Shape.FILTER_LINK) {
            drawFilterLink(graphics, x, y, horizontal, indicator.color());
        } else {
            drawSignalLink(graphics, x, y, horizontal, indicator.color());
        }
    }

    private record ConnectionKey(int firstSlotIndex, int secondSlotIndex) {}

    private record FlowIndicatorEntry(
            int moduleSlotIndex, int adjacentSlotIndex, ModuleFlowIndicator indicator) {}


    /** Draws the outlined colored shaft between a flow source and destination.
     *
     * @param graphics GUI graphics context
     * @param startX connector start x coordinate
     * @param startY connector start y coordinate
     * @param endX connector end x coordinate
     * @param endY connector end y coordinate
     * @param color connector tint
     */
    private static void drawConnector(GuiGraphics graphics, int startX, int startY, int endX, int endY, int color) {
        if (startY == endY) {
            int left = Math.min(startX, endX);
            int right = Math.max(startX, endX) + 1;
            graphics.fill(left, startY - 2, right, startY + 2, 0xFF1B1B1B);
            graphics.fill(left, startY - 1, right, startY + 1, color);
        } else {
            int top = Math.min(startY, endY);
            int bottom = Math.max(startY, endY) + 1;
            graphics.fill(startX - 2, top, startX + 2, bottom, 0xFF1B1B1B);
            graphics.fill(startX - 1, top, startX + 1, bottom, color);
        }
    }

    /** Draws a filled arrowhead pointing along the supplied unit direction.
     *
     * @param graphics GUI graphics context
     * @param tipX arrow tip x coordinate
     * @param tipY arrow tip y coordinate
     * @param dx horizontal direction component
     * @param dy vertical direction component
     * @param color arrow tint
     */
    private static void drawArrowHead(GuiGraphics graphics, int tipX, int tipY, int dx, int dy, int color) {
        for (int depth = 0; depth <= 3; depth++) {
            int x = tipX - dx * depth;
            int y = tipY - dy * depth;
            int halfWidth = depth + 1;
            if (dx != 0) {
                graphics.fill(x - 1, y - halfWidth - 1, x + 2, y + halfWidth + 1, 0xFF1B1B1B);
                graphics.fill(x, y - halfWidth, x + 1, y + halfWidth, color);
            } else {
                graphics.fill(x - halfWidth - 1, y - 1, x + halfWidth + 1, y + 2, 0xFF1B1B1B);
                graphics.fill(x - halfWidth, y, x + halfWidth, y + 1, color);
            }
        }
    }

    /** Draws a two-armed chevron at the end of a flow connector.
     *
     * @param graphics GUI graphics context
     * @param tipX chevron tip x coordinate
     * @param tipY chevron tip y coordinate
     * @param dx horizontal direction component
     * @param dy vertical direction component
     * @param color chevron tint
     */
    private static void drawChevronHead(GuiGraphics graphics, int tipX, int tipY, int dx, int dy, int color) {
        int perpendicularX = -dy;
        int perpendicularY = dx;
        for (int depth = 0; depth <= 3; depth++) {
            int back = 3 - depth;
            for (int side : new int[]{-1, 1}) {
                int x = tipX - dx * back + perpendicularX * back * side;
                int y = tipY - dy * back + perpendicularY * back * side;
                graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF1B1B1B);
                graphics.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    /**
     * Renders a hatch lid placeholder for empty module slots.
     * <p>
     * Creates a subtle inset frame effect with light highlights on the top/left
     * edges and dark shadows on the bottom/right edges, giving the appearance
     * of a raised lid covering an empty slot.
     *
     * @param graphics The GUI graphics context
     * @param x The X coordinate of the slot
     * @param y The Y coordinate of the slot
     */
    private static void renderHatchLid(GuiGraphics graphics, int x, int y) {
        // 1. Flat base filled with the exact UI panel background color
        graphics.fill(x, y, x + 16, y + 16, 0xFFC6C6C6);

        // 2. Subtle outer border for the inverted inset frame (raised lid illusion)
        // Top and Left edges (Light highlights)
        graphics.fill(x, y, x + 16, y + 1, 0xFFFFFFFF);
        graphics.fill(x, y, x + 1, y + 16, 0xFFFFFFFF);

        // Bottom and Right edges (Dark shadows)
        graphics.fill(x, y + 15, x + 16, y + 16, 0xFF555555);
        graphics.fill(x + 15, y, x + 16, y + 16, 0xFF555555);
    }
}