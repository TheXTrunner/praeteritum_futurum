package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.*;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorProcessingEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Module-item behavior for automated block placement and breaking.
 * <p>
 * Owns per-direction PLACE/BREAK modes, selection of an adjacent IO Module, overlay
 * interaction, redstone control state, and the configured module tick cadence. The actual
 * world operations and adjacent-module coordination are delegated to the engines in the
 * {@code blockmanipulator} package.
 */
public class BlockManipulatorModuleItem extends LogisticsModuleItem
        implements IModuleAnalogOutput, IModuleRedstoneControl, IModuleObserverActionEvents {

    /** Returns configured direction modes for the machine overview. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Reports whether the current redstone policy is satisfied for the displayed indicator.
     *
     * @param stack installed Block Manipulator module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the current signal satisfies the configured policy
     */
    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return getRedstoneControlMode(stack).allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
    }

    private static final String IO_SELECTION_CONFIGURED_KEY = "ioSelectionConfigured";
    private static final String REDSTONE_PULSE_STATE_KEY = "ManipulatorRedstonePulse";
    private static final String LAST_SIGNAL_POWERED_KEY = "LastSignalPowered";
    private static final String PENDING_PULSES_KEY = "PendingPulses";
    private static final int MAX_PENDING_PULSES = 64;

    /**
     * Configuration stored for an adjacent machine-grid direction.
     * Inventory neighbors use the modes for item pools; {@code PLACE} marks a selected IO neighbor.
     */
    public enum ManipulatorMode {
        /** The Inventory Module is in neither pool, nor the adjacent IO Module is unselected. */
        DISABLED("D", 0xFF555555),
        /** Adds an inventory to the placement pool, or marks an IO neighbor as selected. */
        PLACE("P", 0xFF33CC33),
        /** Adds an inventory to the block-breaking drop pool. */
        BREAK("B", 0xFFCC3333);

        private final String labelChar;
        private final int color;

        /** Creates a placement or breaking mode with its button label and color. */
        ManipulatorMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label displayed on the mode button.
         *
         * @return localized display label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the ARGB color used for the mode button.
         *
         * @return button color
         */
        public int getColor() {
            return color;
        }

        /** Returns the next mode in the cycling order.
         *
         * @return next manipulator mode
         */
        public ManipulatorMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** Returns the previous mode in the cycling order.
         *
         * @return previous manipulator mode
         */
        public ManipulatorMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }
    }

    /** Creates the Block Manipulator Module item.
     *
     * @param properties item properties supplied during registration
     */
    public BlockManipulatorModuleItem(Properties properties) {
        super(properties);
    }

    /** Opens the inline overlay used to configure placement and breaking links. */
    @Override
    public boolean opensInlineOverlay() {
        return true;
    }

    /** Computes comparator output from items in linked Inventory Modules.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module, or {@code null}
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed module stack with direction configuration
     * @return signal strength from zero to fifteen
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return 0;
        List<Integer> linkedInventorySlots = new ArrayList<>();
        Map<Direction, ManipulatorMode> modes = getManipulatorModes(moduleStack, getModuleConfigKey());
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            ManipulatorMode mode = modes.get(toWorldDirection(direction));
            if (adjacentSlot >= 0 && mode != ManipulatorMode.DISABLED
                    && blockEntity.hasInventoryModule(adjacentSlot)) {
                linkedInventorySlots.add(adjacentSlot);
            }
        }
        return IModuleAnalogOutput.getItemHandlerSignal(blockEntity.getInventoryHandler(), linkedInventorySlots);
    }

    /** Adds rising-edge pulse control to the normal powered and unpowered policies. */
    @Override
    public RedstoneControlMode[] getRedstoneControlModes() {
        return new RedstoneControlMode[]{
                RedstoneControlMode.IGNORE,
                RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW,
                RedstoneControlMode.PULSE
        };
    }

    /** Clears queued pulses when switching away from PULSE mode. */
    @Override
    public void setRedstoneControlMode(ItemStack stack, RedstoneControlMode mode) {
        super.setRedstoneControlMode(stack, mode);
        if (mode != RedstoneControlMode.PULSE && getRedstoneControlMode(stack) == mode) {
            RedstonePulseTracker.clearPendingPulses(stack, REDSTONE_PULSE_STATE_KEY, PENDING_PULSES_KEY);
        }
    }

    /**
     * Updates the remembered input level and queues rising edges while PULSE is selected.
     * The machine uses the returned eligibility to decide whether to call this module's
     * normal tick; the pending pulse is consumed later, only when an operation pass can run.
     */
    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        int signalStrength = getRedstoneControlSignal(stack, blockEntity, slotIndex);
        RedstoneControlMode mode = getRedstoneControlMode(stack);
        boolean pendingPulse = RedstonePulseTracker.update(stack, REDSTONE_PULSE_STATE_KEY,
                LAST_SIGNAL_POWERED_KEY, PENDING_PULSES_KEY, signalStrength,
                mode == RedstoneControlMode.PULSE, MAX_PENDING_PULSES);
        if (mode == RedstoneControlMode.PULSE) {
            return pendingPulse;
        }
        return mode.allowsSignal(signalStrength);
    }

    /** Renders the Block Manipulator texture within its module slot. */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/block_manipulator_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Returns the stable CustomData key that stores direction modes and IO selection state. */
    @Override
    public String getModuleConfigKey() {
        return "BlockManipulatorConfig";
    }

    /**
     * Reads every grid-direction mode from the named module configuration compound.
     * Missing or invalid entries are returned as {@link ManipulatorMode#DISABLED}.
     *
     * @param stack the Block Manipulator stack to read
     * @param nbtKey the CustomData compound key containing the mode entries
     * @return a map containing a mode for each world direction
     */
    public static Map<Direction, ManipulatorMode> getManipulatorModes(ItemStack stack, String nbtKey) {
        Map<Direction, ManipulatorMode> modes = new EnumMap<>(Direction.class);
        for (Direction dir : Direction.values()) {
            modes.put(dir, ManipulatorMode.DISABLED);
        }

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains(nbtKey)) {
                CompoundTag modesTag = tag.getCompound(nbtKey);
                for (Direction dir : Direction.values()) {
                    if (modesTag.contains(dir.getName())) {
                        try {
                            modes.put(dir, ManipulatorMode.valueOf(modesTag.getString(dir.getName())));
                        } catch (IllegalArgumentException ignored) {
                            modes.put(dir, ManipulatorMode.DISABLED);
                        }
                    }
                }
            }
        }
        return modes;
    }

    /**
     * Stores a direction mode in the named module configuration compound.
     *
     * @param stack the Block Manipulator stack to update
     * @param dir the grid direction encoded as a Minecraft direction (UP, DOWN, WEST, or EAST)
     * @param mode the mode to store
     * @param nbtKey the CustomData compound key containing the mode entries
     */
    public static void setManipulatorMode(ItemStack stack, Direction dir, ManipulatorMode mode, String nbtKey) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag modesTag = tag.contains(nbtKey) ? tag.getCompound(nbtKey) : new CompoundTag();

        modesTag.putString(dir.getName(), mode.name());
        tag.put(nbtKey, modesTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Returns whether the stack explicitly stores an adjacent I/O Module selection.
     *
     * @param stack Block Manipulator stack to inspect
     * @return whether selection was explicitly configured, disabling legacy first-adjacent fallback
     */
    public boolean hasExplicitIoModuleSelection(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return false;
        }
        CompoundTag tag = customData.copyTag();
        return tag.contains(getModuleConfigKey())
                && tag.getCompound(getModuleConfigKey()).getBoolean(IO_SELECTION_CONFIGURED_KEY);
    }

    /** Persists the marker that makes I/O Module selection explicit, including when none is selected.
     *
     * @param stack Block Manipulator stack whose configuration is updated
     */
    private void setExplicitIoModuleSelection(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag modesTag = tag.contains(getModuleConfigKey())
                ? tag.getCompound(getModuleConfigKey())
                : new CompoundTag();
        modesTag.putBoolean(IO_SELECTION_CONFIGURED_KEY, true);
        tag.put(getModuleConfigKey(), modesTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** The Block Manipulator can configure adjacent Inventory and IO Modules. */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.IO);
    }

    /** Includes the rendered direction buttons in the overlay hit test. */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return super.isInsideOverlay(mouseX, mouseY, slotX, slotY)
                || isCloseButton(mouseX, mouseY, slotX, slotY)
                || isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY);
    }

    /** Reports whether a mode other than DISABLED is configured for this adjacent grid direction. */
    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection direction) {
        return getManipulatorModes(stack, getModuleConfigKey()).get(toWorldDirection(direction))
                != ManipulatorMode.DISABLED;
    }

    /** Describes item movement and the selected adjacent I/O Module for the grid overlay.
     *
     * @param stack installed Block Manipulator module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return configured flow and effect-link indicators
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        Map<Direction, ManipulatorMode> modes = getManipulatorModes(stack, getModuleConfigKey());
        boolean hasExplicitIoSelection = hasExplicitIoModuleSelection(stack);
        int fallbackIoSlot = -1;
        if (!hasExplicitIoSelection) {
            for (GridDirection direction : GridDirection.VALUES) {
                int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
                if (adjacentSlot >= 0
                        && blockEntity.getModuleHandler().getStackInSlot(adjacentSlot).is(ModItems.IO_MODULE.get())) {
                    fallbackIoSlot = adjacentSlot;
                    break;
                }
            }
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) {
                continue;
            }

            ItemStack adjacentModule = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentModule.is(ModItems.INVENTORY_MODULE.get())) {
                ManipulatorMode mode = modes.get(toWorldDirection(direction));
                if (mode == ManipulatorMode.PLACE) {
                    indicators.add(new ModuleFlowIndicator(direction,
                            ModuleFlowIndicator.FlowDirection.INTO_MODULE,
                            ModuleFlowIndicator.Shape.ARROW, mode.getColor()));
                } else if (mode == ManipulatorMode.BREAK) {
                    indicators.add(new ModuleFlowIndicator(direction,
                            ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE,
                            ModuleFlowIndicator.Shape.ARROW, mode.getColor()));
                }
            } else if (adjacentModule.is(ModItems.IO_MODULE.get())) {
                boolean selected = hasExplicitIoSelection
                        ? modes.get(toWorldDirection(direction)) == ManipulatorMode.PLACE
                        : adjacentSlot == fallbackIoSlot;
                if (selected) {
                    indicators.add(new ModuleFlowIndicator(direction,
                            ModuleFlowIndicator.FlowDirection.NONE,
                            ModuleFlowIndicator.Shape.EFFECT_LINK, 0xFF3366CC));
                }
            }
        }
        return indicators;
    }

    /** Clears this direction's mode and records an explicit IO choice when clearing an IO neighbor. */
    @Override
    public void resetDirection(ItemStack stack, GridDirection direction,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        setManipulatorMode(stack, toWorldDirection(direction), ManipulatorMode.DISABLED, getModuleConfigKey());
        if (getAdjacentModuleType(blockEntity, slotIndex, direction) == AdjacentModuleType.IO) {
            setExplicitIoModuleSelection(stack);
        }
    }

    /** Applies the module's mode reset through the direction-specific reset logic. */
    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection direction,
                                   MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        resetDirection(stack, direction, blockEntity, slotIndex);
    }

    /** Cycles the adjacent IO selection or the Inventory Module's PLACE/BREAK mode. */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                    boolean shiftHeld) {
        cycleDirectionMode(stack, direction, blockEntity, slotIndex, shiftHeld);
    }

    /** Applies one click's mode change, allowing only one explicitly selected IO Module. */
    private void cycleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                    boolean shiftHeld) {
        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (!isAdjacentModuleAllowed(adjacentType)) {
            return;
        }

        Direction moduleDirection = toWorldDirection(direction);
        ManipulatorMode current = getManipulatorModes(stack, getModuleConfigKey()).get(moduleDirection);
        ManipulatorMode next = adjacentType == AdjacentModuleType.IO
                ? current == ManipulatorMode.DISABLED ? ManipulatorMode.PLACE : ManipulatorMode.DISABLED
                : shiftHeld ? current.previous() : current.next();
        if (adjacentType == AdjacentModuleType.IO) {
            if (next == ManipulatorMode.PLACE) {
                for (GridDirection otherDirection : GridDirection.VALUES) {
                    if (otherDirection != direction
                            && getAdjacentModuleType(blockEntity, slotIndex, otherDirection) == AdjacentModuleType.IO) {
                        setManipulatorMode(stack, toWorldDirection(otherDirection), ManipulatorMode.DISABLED,
                                getModuleConfigKey());
                    }
                }
            }
            setExplicitIoModuleSelection(stack);
        }
        setManipulatorMode(stack, moduleDirection, next, getModuleConfigKey());
    }

    /** Maps a module-grid direction to the cardinal direction used by its saved mode key. */
    private Direction toWorldDirection(GridDirection direction) {
        return switch (direction) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case LEFT -> Direction.WEST;
            case RIGHT -> Direction.EAST;
        };
    }

    /** Validates and applies a direction-button click, cycling the selected IO or Inventory mode and
     * synchronizing the choice to the server.
     *
     * @param mouseX cursor x-coordinate
     * @param mouseY cursor y-coordinate
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param minecraft active client instance
     */
    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack,
                                  MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                  net.minecraft.client.Minecraft minecraft) {
        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);
        if (isCloseButton(mouseX, mouseY, slotX, slotY)) {
            return;
        }

        GridDirection clickedDir = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (clickedDir == null) {
            return;
        }
        if (!isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, clickedDir))) {
            return;
        }
        if (minecraft.player != null) {
            minecraft.player.playNotifySound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }

        boolean shiftHeld = isShiftHeld();
        cycleDirectionMode(stack, clickedDir, blockEntity, slotIndex, shiftHeld);
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket(
                        slotIndex, clickedDir, blockEntity.getBlockPos(), shiftHeld)
        );
    }

    /** Renders IO selection and PLACE/BREAK mode buttons around the center module slot. */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity,
                                    net.minecraft.client.gui.Font font) {
        int slotIndex = getOverlaySlotIndex();
        if (slotIndex >= 0) {
            validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);
        }
        Map<Direction, ManipulatorMode> modes = getManipulatorModes(stack, getModuleConfigKey());
        int centerX = slotX + 8;
        int offset = 18;
        GridDirection[] directions = {GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT, GridDirection.RIGHT};
        int[] buttonX = {centerX, centerX, slotX - (offset - 8), slotX + 16 + (offset - 8)};
        int[] buttonY = {slotY - (offset - 8), slotY + 16 + (offset - 8), slotY + 8, slotY + 8};

        for (int i = 0; i < directions.length; i++) {
            GridDirection direction = directions[i];
            if (slotIndex >= 0 && !hasAdjacentSlot(slotIndex, direction)) {
                continue;
            }

            AdjacentModuleType adjacentType = slotIndex >= 0
                    ? getAdjacentModuleType(blockEntity, slotIndex, direction)
                    : AdjacentModuleType.NONE;
            ManipulatorMode mode = adjacentType == AdjacentModuleType.INVENTORY
                    || adjacentType == AdjacentModuleType.IO
                    ? modes.get(toWorldDirection(direction))
                    : ManipulatorMode.DISABLED;
            boolean ioSelected = adjacentType == AdjacentModuleType.IO && mode == ManipulatorMode.PLACE;
            int color = adjacentType == AdjacentModuleType.IO
                    ? ioSelected ? 0xFF3366CC : ManipulatorMode.DISABLED.getColor()
                    : mode.getColor();
            String label = adjacentType == AdjacentModuleType.IO
                    ? ioSelected ? "E" : ManipulatorMode.DISABLED.getLabelChar()
                    : mode.getLabelChar();
            drawManipulatorButton(graphics, font, buttonX[i], buttonY[i], color, label);
        }

        drawDarkHatchLid(graphics, slotX, slotY);
        drawCloseButton(graphics, font, slotX, slotY);
    }

    /** Returns contextual instructions for adjacent IO and Inventory direction buttons. */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        GridDirection direction = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (direction == null) {
            return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
        }

        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (!isAdjacentModuleAllowed(adjacentType)) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                            gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.no_compatible_adjacent_module")
                            .withStyle(ChatFormatting.RED)
            );
        }

        ManipulatorMode mode = getManipulatorModes(stack, getModuleConfigKey()).get(toWorldDirection(direction));
        if (adjacentType == AdjacentModuleType.IO) {
            boolean selected = mode == ManipulatorMode.PLACE;
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                            gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                    tooltipValue("tooltip.praeteritum_futurum.label.selection",
                            Component.translatable(selected ? "tooltip.praeteritum_futurum.active"
                                    : "tooltip.praeteritum_futurum.inactive"),
                            selected ? 0xFF3366CC : ManipulatorMode.DISABLED.getColor()),
                    Component.translatable(selected
                                    ? "tooltip.praeteritum_futurum.block_manipulator.io_selected"
                                    : "tooltip.praeteritum_futurum.block_manipulator.io_not_selected")
                            .withStyle(ChatFormatting.GRAY),
                    tooltipHint("tooltip.praeteritum_futurum.block_manipulator.select_io")
            );
        }
        String descriptionKey = switch (mode) {
            case DISABLED -> "tooltip.praeteritum_futurum.block_manipulator.disabled_description";
            case PLACE -> "tooltip.praeteritum_futurum.block_manipulator.place_description";
            case BREAK -> "tooltip.praeteritum_futurum.block_manipulator.break_description";
        };
        return List.of(
                Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                        gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                tooltipValue("tooltip.praeteritum_futurum.label.mode",
                        Component.translatable("tooltip.praeteritum_futurum.block_manipulator.mode." +
                                mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()),
                Component.translatable(descriptionKey).withStyle(ChatFormatting.GRAY),
                tooltipHint("tooltip.praeteritum_futurum.cycle_hint")
        );
    }

    /** Draws one labeled mode button in the Block Manipulator overlay.
     *
     * @param graphics GUI graphics context
     * @param font font used for the button label
     * @param x button center x-coordinate
     * @param y button center y-coordinate
     * @param color button fill color
     * @param label compact mode label
     */
    private void drawManipulatorButton(GuiGraphics graphics, net.minecraft.client.gui.Font font,
                                       int x, int y, int color, String label) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, color);
        graphics.drawCenteredString(font, label, x, y - 4, 0xFFFFFF);
    }

    /**
     * Applies the configured Block Module tick cadence and delegates an eligible pass to
     * {@link BlockManipulatorProcessingEngine}.
     */
    @Override
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {
        int tickRate = Config.getBlockModuleTickRate();
        if (level.getGameTime() % tickRate != 0) {
            return;
        }

        Map<Direction, ManipulatorMode> modes = getManipulatorModes(stack, getModuleConfigKey());
        boolean pulseMode = getRedstoneControlMode(stack) == RedstoneControlMode.PULSE;
        BlockManipulatorProcessingEngine.process(level, pos, blockEntity, slotIndex, modes,
                hasExplicitIoModuleSelection(stack), pulseMode,
                () -> RedstonePulseTracker.consumePendingPulse(stack, REDSTONE_PULSE_STATE_KEY,
                        PENDING_PULSES_KEY));
    }
}