package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.blockmanipulator.BlockManipulatorProcessingEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Module-specific configuration and scheduling for block placement and breaking. */
public class BlockManipulatorModuleItem extends ProcessingModuleItem {

    private static final String REDSTONE_PULSE_STATE_KEY = "ManipulatorRedstonePulse";
    private static final String LAST_SIGNAL_POWERED_KEY = "LastSignalPowered";
    private static final String PENDING_PULSES_KEY = "PendingPulses";
    private static final int MAX_PENDING_PULSES = 64;

    public enum ManipulatorMode {
        DISABLED("D", 0xFF555555),
        PLACE("P", 0xFF33CC33),
        BREAK("B", 0xFFCC3333);

        private final String labelChar;
        private final int color;

        ManipulatorMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        public String getLabelChar() {
            return labelChar;
        }

        public int getColor() {
            return color;
        }

        public ManipulatorMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public ManipulatorMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }
    }

    public BlockManipulatorModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public RedstoneControlMode[] getSupportedRedstoneControlModes() {
        return new RedstoneControlMode[]{
                RedstoneControlMode.IGNORE,
                RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW,
                RedstoneControlMode.PULSE
        };
    }

    @Override
    public void setRedstoneControlMode(ItemStack stack, RedstoneControlMode mode) {
        super.setRedstoneControlMode(stack, mode);
        if (mode != RedstoneControlMode.PULSE && getRedstoneControlMode(stack) == mode) {
            modifyCustomData(stack, REDSTONE_PULSE_STATE_KEY, tag -> tag.putInt(PENDING_PULSES_KEY, 0));
        }
    }

    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        int signalStrength = getRedstoneControlSignal(blockEntity, slotIndex);
        boolean signalPowered = signalStrength > 0;
        RedstoneControlMode mode = getRedstoneControlMode(stack);
        CompoundTag pulseState = getCustomTag(stack, REDSTONE_PULSE_STATE_KEY);
        boolean signalStateInitialized = pulseState.contains(LAST_SIGNAL_POWERED_KEY);
        boolean lastSignalPowered = pulseState.getBoolean(LAST_SIGNAL_POWERED_KEY);
        int pendingPulses = pulseState.getInt(PENDING_PULSES_KEY);

        if (!signalStateInitialized || signalPowered != lastSignalPowered) {
            boolean risingEdge = signalStateInitialized && signalPowered && !lastSignalPowered;
            int updatedPendingPulses = risingEdge && mode == RedstoneControlMode.PULSE
                    ? Math.min(MAX_PENDING_PULSES, pendingPulses + 1)
                    : pendingPulses;
            modifyCustomData(stack, REDSTONE_PULSE_STATE_KEY, tag -> {
                tag.putBoolean(LAST_SIGNAL_POWERED_KEY, signalPowered);
                tag.putInt(PENDING_PULSES_KEY, updatedPendingPulses);
            });
            pendingPulses = updatedPendingPulses;
        }

        if (mode == RedstoneControlMode.PULSE) {
            return pendingPulses > 0;
        }
        return mode.allowsSignal(signalStrength);
    }

    private boolean consumePendingPulse(ItemStack stack) {
        CompoundTag pulseState = getCustomTag(stack, REDSTONE_PULSE_STATE_KEY);
        int pendingPulses = pulseState.getInt(PENDING_PULSES_KEY);
        if (pendingPulses <= 0) return false;

        modifyCustomData(stack, REDSTONE_PULSE_STATE_KEY,
                tag -> tag.putInt(PENDING_PULSES_KEY, pendingPulses - 1));
        return true;
    }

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

    @Override
    public String getModuleConfigKey() {
        return "BlockManipulatorConfig";
    }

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

    public static void setManipulatorMode(ItemStack stack, Direction dir, ManipulatorMode mode, String nbtKey) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag modesTag = tag.contains(nbtKey) ? tag.getCompound(nbtKey) : new CompoundTag();

        modesTag.putString(dir.getName(), mode.name());
        tag.put(nbtKey, modesTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.IO);
    }

    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection direction) {
        return getManipulatorModes(stack, getModuleConfigKey()).get(toWorldDirection(direction))
                != ManipulatorMode.DISABLED;
    }

    @Override
    public void resetDirection(ItemStack stack, GridDirection direction,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        setManipulatorMode(stack, toWorldDirection(direction), ManipulatorMode.DISABLED, getModuleConfigKey());
    }

    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection direction,
                                   MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        resetDirection(stack, direction, blockEntity, slotIndex);
    }

    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                    boolean shiftHeld) {
        cycleDirectionMode(stack, direction, blockEntity, slotIndex, shiftHeld);
    }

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
        setManipulatorMode(stack, moduleDirection, next, getModuleConfigKey());
    }

    private Direction toWorldDirection(GridDirection direction) {
        return switch (direction) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case LEFT -> Direction.WEST;
            case RIGHT -> Direction.EAST;
        };
    }

    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack,
                                  MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                  net.minecraft.client.Minecraft minecraft) {
        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);
        if (isCloseButton(mouseX, mouseY, slotX, slotY)) {
            return;
        }

        GridDirection clickedDir = getClickedDirection(slotX, slotY, mouseX, mouseY, slotIndex);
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
            drawManipulatorButton(graphics, font, buttonX[i], buttonY[i], mode.getColor(), mode.getLabelChar());
        }

        drawDarkHatchLid(graphics, slotX, slotY);
        drawCloseButton(graphics, font, slotX, slotY);
    }

    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        GridDirection direction = getClickedDirection(slotX, slotY, mouseX, mouseY, slotIndex);
        if (direction == null) {
            return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
        }

        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (!isAdjacentModuleAllowed(adjacentType)) {
            return List.of(
                    Component.literal(direction.name() + " connection").withStyle(ChatFormatting.AQUA),
                    Component.literal("No compatible adjacent module").withStyle(ChatFormatting.RED)
            );
        }

        ManipulatorMode mode = getManipulatorModes(stack, getModuleConfigKey()).get(toWorldDirection(direction));
        String description = switch (mode) {
            case DISABLED -> "No block operation is configured for this direction.";
            case PLACE -> "Places blocks from the adjacent inventory.";
            case BREAK -> "Breaks blocks into the adjacent inventory.";
        };
        return List.of(
                Component.literal(direction.name() + " connection").withStyle(ChatFormatting.AQUA),
                tooltipValue("Mode: ", mode.name(), mode.getColor()),
                Component.literal(description).withStyle(ChatFormatting.GRAY),
                tooltipHint("Click to cycle; Shift-click to cycle backward")
        );
    }

    private void drawManipulatorButton(GuiGraphics graphics, net.minecraft.client.gui.Font font,
                                       int x, int y, int color, String label) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, color);
        graphics.drawCenteredString(font, label, x, y - 4, 0xFFFFFF);
    }

    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack stack) {
        int tickRate = Config.getBlockModuleTickRate();
        if (level.getGameTime() % tickRate != 0) {
            return;
        }

        Map<Direction, ManipulatorMode> modes = getManipulatorModes(stack, getModuleConfigKey());
        boolean pulseMode = getRedstoneControlMode(stack) == RedstoneControlMode.PULSE;
        BlockManipulatorProcessingEngine.process(level, pos, blockEntity, slotIndex, modes, pulseMode,
                () -> consumePendingPulse(stack));
    }


    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
                                @NotNull List<Component> tooltipComponents,
                                @NotNull TooltipFlag tooltipFlag) {
        Map<Direction, ManipulatorMode> modes = getManipulatorModes(stack, getModuleConfigKey());
        boolean configured = modes.values().stream().anyMatch(mode -> mode != ManipulatorMode.DISABLED);
        if (configured) {
            tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.configured")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}