package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.client.GhostItemRenderer;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared implementation for modules that configure routes through the Machine Framework grid.
 * <p>
 * This class owns reusable direction modes, adjacent-module configuration, inline grid controls,
 * and optional center-slot settings. It does not declare a gameplay family or require a processing
 * workflow. Processing and Logistics module bases can both use these grid mechanics.
 */
public abstract class GridModuleBase extends BaseModuleItem {
    public static final ResourceLocation CONFIG_ITEM_SETTING_ID = ResourceLocation.fromNamespaceAndPath(
            "praeteritum_futurum", "config_item");

    public GridModuleBase(Properties properties) {
        super(properties);
    }

    /** Returns the stable CustomData key used for this module's direction modes. */
    public String getModuleConfigKey() {
        return "ModuleGridModes";
    }

    /** Returns whether the center grid slot accepts an optional configuration item. */
    public boolean hasConfigSlot() {
        return false;
    }

    /** Returns the maximum number of configured INPUT directions. */
    public int getMaxInputs() {
        return Integer.MAX_VALUE;
    }

    /** Returns the maximum number of configured OUTPUT directions. */
    public int getMaxOutputs() {
        return Integer.MAX_VALUE;
    }

    /**
     * Returns this module's grid-direction modes in cycle order. The DISABLED mode must be first.
     * Modules with a separate configuration model can leave the list empty.
     */
    public ProcessingMode[] getSupportedModes() {
        return new ProcessingMode[0];
    }

    private ProcessingMode getDisabledMode() {
        ProcessingMode[] modes = getSupportedModes();
        if (modes.length == 0 || modes[0].getRole() != ProcessingMode.Role.DISABLED) {
            throw new IllegalStateException(getClass().getSimpleName() + " must list its DISABLED mode first");
        }
        return modes[0];
    }

    /** Returns the maximum count for a mode, including module-specific roles. */
    protected int getMaxForMode(ProcessingMode mode) {
        if (mode.getRole() == ProcessingMode.Role.INPUT) return getMaxInputs();
        if (mode.getRole() == ProcessingMode.Role.OUTPUT) return getMaxOutputs();
        return Integer.MAX_VALUE;
    }

    /** Counts the directions currently set to the supplied mode. */
    protected int countSlotMode(ItemStack stack, ProcessingMode mode) {
        int count = 0;
        for (ProcessingMode configured : getSlotModes(stack).values()) {
            if (configured == mode) count++;
        }
        return count;
    }

    /** By default, grid modes configure adjacent Inventory Modules. */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return getSupportedModes().length > 0
                ? List.of(AdjacentModuleType.INVENTORY)
                : List.of();
    }

    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection direction) {
        ProcessingMode mode = getSlotModes(stack).get(direction);
        return mode != null && mode.getRole() != ProcessingMode.Role.DISABLED;
    }

    @Override
    public void resetDirection(ItemStack stack, GridDirection direction,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (getSupportedModes().length > 0) {
            setSlotMode(stack, direction, getDisabledMode(), getModuleConfigKey());
        }
    }

    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection direction,
                                   MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        resetDirection(stack, direction, blockEntity, slotIndex);
    }

    /** Resolves the translated mode label, falling back to the name supplied by the mode. */
    protected Component getModeName(ProcessingMode mode) {
        return Component.translatableWithFallback(getModeTranslationKey(mode), mode.getName());
    }

    /** Resolves the translated mode description, falling back to the description supplied by the mode. */
    protected MutableComponent getModeDescription(ProcessingMode mode) {
        return Component.translatableWithFallback(getModeTranslationKey(mode) + ".description", mode.getDescription());
    }

    private String getModeTranslationKey(ProcessingMode mode) {
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(this);
        return "module." + itemId.getNamespace() + "." + itemId.getPath()
                + ".mode." + mode.getName().toLowerCase(Locale.ROOT);
    }

    /** Returns saved direction modes, defaulting every direction to "DISABLED". */
    public Map<GridDirection, ProcessingMode> getSlotModes(ItemStack stack) {
        return getSlotModes(stack, getModuleConfigKey());
    }

    /** Reads direction modes from the named CustomData compound and ignores unknown entries. */
    public Map<GridDirection, ProcessingMode> getSlotModes(ItemStack stack, String nbtKey) {
        ProcessingMode[] supportedModes = getSupportedModes();
        if (supportedModes.length == 0) return Map.of();

        ProcessingMode disabledMode = getDisabledMode();
        Map<GridDirection, ProcessingMode> modes = new EnumMap<>(GridDirection.class);
        for (GridDirection direction : GridDirection.VALUES) {
            modes.put(direction, disabledMode);
        }

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains(nbtKey)) {
                CompoundTag modesTag = tag.getCompound(nbtKey);
                for (String key : modesTag.getAllKeys()) {
                    GridDirection direction = GridDirection.fromNbtKey(key);
                    if (direction == null) continue;
                    String modeName = modesTag.getString(key);
                    for (ProcessingMode mode : supportedModes) {
                        if (mode.getName().equals(modeName)) {
                            modes.put(direction, mode);
                            break;
                        }
                    }
                }
            }
        }
        return modes;
    }

    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= MachineFrameworkBlockEntity.GRID_SIZE) {
            return List.of();
        }

        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
            if (adjacentSlot < 0 || !blockEntity.hasInventoryModule(adjacentSlot)) continue;

            ProcessingMode mode = modes.get(direction);
            if (mode == null || mode.getFlowDirection() == ModuleFlowIndicator.FlowDirection.NONE) continue;
            indicators.add(new ModuleFlowIndicator(
                    direction, mode.getFlowDirection(), mode.getFlowShape(), mode.getFlowColor()));
        }
        return indicators;
    }

    /** Returns the next or previous supported mode while respecting per-mode limits. */
    @Nullable
    public ProcessingMode getCycledMode(ItemStack stack, GridDirection clickedDirection, boolean reverse) {
        ProcessingMode[] supported = getSupportedModes();
        if (supported.length == 0) return null;

        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        ProcessingMode current = modes.get(clickedDirection);
        int currentIndex = 0;
        for (int i = 0; i < supported.length; i++) {
            if (supported[i] == current) {
                currentIndex = i;
                break;
            }
        }

        for (int i = 1; i <= supported.length; i++) {
            int step = reverse ? -i : i;
            ProcessingMode next = supported[(currentIndex + step + supported.length) % supported.length];
            if (next.getRole() == ProcessingMode.Role.DISABLED) return next;

            int currentCount = countSlotMode(stack, next);
            if (current == next) currentCount--;
            if (currentCount < getMaxForMode(next)) return next;
        }
        return getDisabledMode();
    }

    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        if (getSupportedModes().length == 0
                || !isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, direction))) return;
        ProcessingMode nextMode = getCycledMode(stack, direction, shiftHeld);
        if (nextMode != null) setSlotMode(stack, direction, nextMode, getModuleConfigKey());
    }

    /** Stores one direction's mode under the module's stable CustomData key. */
    public static void setSlotMode(ItemStack stack, GridDirection direction, ProcessingMode mode, String nbtKey) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag modesTag = tag.contains(nbtKey) ? tag.getCompound(nbtKey) : new CompoundTag();
        modesTag.putString(direction.nbtKey(), mode.getName());
        tag.put(nbtKey, modesTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag tag = super.getBlueprintData(stack);
        if (tag != null) tag.remove("ModuleChannels");
        return tag;
    }

    /** Restores saved module channels before invoking the module's grid tick callback. */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                           int slotIndex, ItemStack stack) {
        int stalled = blockEntity.getModuleData(slotIndex, 4);
        if (blockEntity.getModuleData(slotIndex, 2) == 0
                && blockEntity.getModuleData(slotIndex, 0) == 0 && stalled == 0) {
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            if (customData != null) {
                CompoundTag tag = customData.copyTag();
                if (tag.contains("ModuleChannels")) {
                    int[] channels = tag.getIntArray("ModuleChannels");
                    for (int i = 0; i < Math.min(channels.length, 6); i++) {
                        blockEntity.setModuleData(slotIndex, i, channels[i]);
                    }
                    clearSavedModuleChannels(stack);
                }
            }
        }
        tickGridModule(level, pos, blockEntity, slotIndex, stack);
    }

    /** Module-specific tick work for modules using the shared grid lifecycle. */
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {}

    /** Returns whether the current module channels should be retained on the item during extraction. */
    protected boolean shouldSaveModuleChannels(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return blockEntity.getModuleData(slotIndex, 0) > 0
                || blockEntity.getModuleData(slotIndex, 2) > 0
                || blockEntity.getModuleData(slotIndex, 4) > 0;
    }

    /** Saves this module's runtime channels when the framework removes its item from the grid. */
    public void saveModuleChannelsOnPickup(
            MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        if (shouldSaveModuleChannels(blockEntity, slotIndex)) {
            saveModuleChannels(blockEntity, slotIndex, stack);
        } else {
            clearSavedModuleChannels(stack);
        }
    }

    /** Saves the six shared module channels on a grid module when it is extracted. */
    public static void saveModuleChannels(
            MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        int burnTime = blockEntity.getModuleData(slotIndex, 0);
        int cookTime = blockEntity.getModuleData(slotIndex, 2);
        int stalled = blockEntity.getModuleData(slotIndex, 4);
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        if (burnTime > 0 || cookTime > 0 || stalled > 0) {
            int[] channels = new int[6];
            for (int i = 0; i < channels.length; i++) {
                channels[i] = blockEntity.getModuleData(slotIndex, i);
            }
            tag.putIntArray("ModuleChannels", channels);
        } else {
            tag.remove("ModuleChannels");
        }

        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    /** Removes any saved shared module channels from a stack. */
    public static void clearSavedModuleChannels(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return;
        CompoundTag tag = customData.copyTag();
        tag.remove("ModuleChannels");
        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        boolean center = isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16);
        boolean close = isCloseButton(mouseX, mouseY, slotX, slotY);
        boolean directions = getSupportedModes().length > 0
                && isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY);
        return center || directions || close;
    }

    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack,
                                  MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);
        if (hasConfigSlot() && isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)) {
            if (minecraft.player != null) {
                ItemStack carried = minecraft.player.containerMenu.getCarried();
                ItemStack selected = carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1);
                if (!selected.isEmpty() && !acceptsConfigSlotItem(selected)) return;
                sendConfigItemSettingUpdate(selected, blockEntity, slotIndex);
            }
            return;
        }

        if (getSupportedModes().length == 0) return;
        GridDirection clickedDirection = getClickedDirection(slotX, slotY, mouseX, mouseY, slotIndex);
        if (clickedDirection == null
                || !isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, clickedDirection))) return;

        if (minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        ProcessingMode nextMode = getCycledMode(stack, clickedDirection, isShiftHeld());
        if (nextMode == null) return;
        setSlotMode(stack, clickedDirection, nextMode, getModuleConfigKey());
        PacketDistributor.sendToServer(new ServerboundToggleModuleDirectionPacket(
                slotIndex, clickedDirection, blockEntity.getBlockPos(), isShiftHeld()));
    }

    /** Returns whether the module uses the machine screen's inline grid overlay. */
    @Override
    public boolean opensInlineOverlay() {
        return getSupportedModes().length > 0 || hasConfigSlot();
    }

    /** Returns the configured item stored in the optional center slot. */
    public ItemStack getConfigSlotItem(ItemStack moduleStack, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    /** Stores the configured item for the optional center slot. */
    public void setConfigSlotItem(ItemStack moduleStack, ItemStack target, HolderLookup.Provider registries) {}

    /** Creates the typed setting for the optional center-slot item when default click handling is enabled. */
    @Nullable
    public ModuleSetting<ItemStack> getConfigItemSetting() {
        if (!hasConfigSlot() || !useDefaultConfigSlotClick()) return null;
        return new ModuleSetting<>(CONFIG_ITEM_SETTING_ID, ItemStack.OPTIONAL_CODEC,
                (stack, context) -> getConfigSlotItem(stack, context.registries()),
                (stack, value, context) -> value.isEmpty() || acceptsConfigSlotItem(value),
                (stack, value, context) -> setConfigSlotItem(stack,
                        value.isEmpty() ? ItemStack.EMPTY : value.copyWithCount(1), context.registries()));
    }

    @Override
    @Nullable
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return CONFIG_ITEM_SETTING_ID.equals(id) ? getConfigItemSetting() : super.getModuleSetting(id);
    }

    /** Sends a validated update for the optional center-slot item. */
    public void sendConfigItemSettingUpdate(
            ItemStack value, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        ModuleSetting<ItemStack> setting = getConfigItemSetting();
        if (setting == null || blockEntity.getLevel() == null) return;
        ItemStack singleItem = value.isEmpty() ? ItemStack.EMPTY : value.copyWithCount(1);
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                blockEntity.getBlockPos(), slotIndex, setting.id(),
                setting.encodeValue(singleItem, blockEntity.getLevel().registryAccess())));
    }

    /** Returns whether the optional center slot accepts the supplied item. */
    public boolean acceptsConfigSlotItem(ItemStack item) {
        return true;
    }

    /** Returns whether center-slot clicks use the default item-pickup behavior. */
    public boolean useDefaultConfigSlotClick() {
        return true;
    }

    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        if (getSupportedModes().length > 0) {
            drawDirectionButtons(graphics, font, slotX, slotY, blockEntity, getSlotModes(stack));
        }
        if (hasConfigSlot()) {
            graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0xFF888888);
            assert blockEntity.getLevel() != null;
            ItemStack targetItem = getConfigSlotItem(stack, blockEntity.getLevel().registryAccess());
            if (!targetItem.isEmpty()) GhostItemRenderer.renderItemWithDecorations(graphics, font, targetItem, slotX, slotY);
        } else if (!usesCenterSlot()) {
            drawDarkHatchLid(graphics, slotX, slotY);
        }
        drawCloseButton(graphics, font, slotX, slotY);
    }

    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (getSupportedModes().length > 0) {
            GridDirection direction = getClickedDirection(slotX, slotY, mouseX, mouseY, slotIndex);
            if (direction != null) {
                AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
                boolean allowed = isAdjacentModuleAllowed(adjacentType);
                int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
                ItemStack adjacentStack = adjacentSlot < 0
                        ? ItemStack.EMPTY
                        : blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
                boolean signalSource = supportsRedstoneControl()
                        && (adjacentType == AdjacentModuleType.IO
                        || adjacentStack.getItem() instanceof RedstoneModuleItem);
                ProcessingMode mode = allowed ? getSlotModes(stack).get(direction) : getDisabledMode();

                List<Component> lines = new ArrayList<>();
                lines.add(Component.translatable("tooltip.praeteritum_futurum.grid_direction_slot",
                        gridDirectionName(direction)).withStyle(ChatFormatting.AQUA));
                lines.add(tooltipValue("tooltip.praeteritum_futurum.label.mode",
                        getModeName(mode), mode.getColor()));
                lines.add(getModeDescription(mode).withStyle(ChatFormatting.GRAY));
                if (allowed) {
                    lines.add(tooltipHint("tooltip.praeteritum_futurum.cycle_hint"));
                } else if (signalSource) {
                    lines.add(Component.translatable(
                                    "tooltip.praeteritum_futurum.processing.redstone_signal_source")
                            .withStyle(ChatFormatting.GRAY));
                } else {
                    lines.add(Component.translatable("tooltip.praeteritum_futurum.requires_adjacent_compatible_module")
                            .withStyle(ChatFormatting.RED));
                }
                return lines;
            }
        }

        if (hasConfigSlot() && isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.target_item").withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.select_target_item")
                            .withStyle(ChatFormatting.GRAY),
                    tooltipHint("tooltip.praeteritum_futurum.clear_target_item"));
        }
        return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
    }

    /** Draws the mode buttons for all valid grid directions. */
    protected void drawDirectionButtons(GuiGraphics graphics, Font font, int slotX, int slotY,
                                        MachineFrameworkBlockEntity blockEntity,
                                        Map<GridDirection, ProcessingMode> modes) {
        int centerX = slotX + 8;
        int centerY = slotY + 8;
        int offset = 18;
        int slotIndex = getOverlaySlotIndex();
        if (slotIndex >= 0) {
            if (hasAdjacentSlot(slotIndex, GridDirection.UP))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity, centerX,
                        slotY - (offset - 8), GridDirection.UP, modes.get(GridDirection.UP));
            if (hasAdjacentSlot(slotIndex, GridDirection.LEFT))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity,
                        slotX - (offset - 8), centerY, GridDirection.LEFT, modes.get(GridDirection.LEFT));
            if (hasAdjacentSlot(slotIndex, GridDirection.RIGHT))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity,
                        slotX + 16 + (offset - 8), centerY, GridDirection.RIGHT, modes.get(GridDirection.RIGHT));
            if (hasAdjacentSlot(slotIndex, GridDirection.DOWN))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity, centerX,
                        slotY + 16 + (offset - 8), GridDirection.DOWN, modes.get(GridDirection.DOWN));
        } else {
            drawGridModeButton(graphics, font, centerX, slotY - (offset - 8), modes.get(GridDirection.UP));
            drawGridModeButton(graphics, font, slotX - (offset - 8), centerY, modes.get(GridDirection.LEFT));
            drawGridModeButton(graphics, font, slotX + 16 + (offset - 8), centerY, modes.get(GridDirection.RIGHT));
            drawGridModeButton(graphics, font, centerX, slotY + 16 + (offset - 8), modes.get(GridDirection.DOWN));
        }
    }

    private void drawGridModeButton(GuiGraphics graphics, Font font, int x, int y, ProcessingMode mode) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, mode.getColor());
        graphics.drawCenteredString(font, mode.getLabelChar(), x, y - 4, 0xFFFFFF);
    }

    private void drawGridModeButtonWithCheck(GuiGraphics graphics, Font font, int slotIndex,
                                             MachineFrameworkBlockEntity blockEntity, int x, int y,
                                             GridDirection direction, ProcessingMode mode) {
        boolean allowed = isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, direction));
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        ProcessingMode displayMode = allowed ? mode : getDisabledMode();
        graphics.fill(x - 7, y - 7, x + 7, y + 7, displayMode.getColor());
        graphics.drawCenteredString(font, displayMode.getLabelChar(), x, y - 4,
                allowed ? 0xFFFFFF : 0xFFAAAAAA);
    }
}