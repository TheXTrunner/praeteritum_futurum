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
    /** Setting identifier used to synchronize an optional center-slot configuration item. */
    public static final ResourceLocation CONFIG_ITEM_SETTING_ID = ResourceLocation.fromNamespaceAndPath(
            "praeteritum_futurum", "config_item");

    /** Creates a module that uses the shared grid-direction configuration behavior.
     *
     * @param properties item registration properties
     */
    public GridModuleBase(Properties properties) {
        super(properties);
    }

    /** Returns the stable CustomData key used for this module's direction modes.
     *
     * @return the key used to save and read direction modes
     */
    public String getModuleConfigKey() {
        return "ModuleGridModes";
    }

    /** Returns whether the center grid slot accepts an optional configuration item.
     *
     * @return whether the module uses a center configuration slot
     */
    public boolean hasConfigSlot() {
        return false;
    }

    /** Returns the maximum number of configured INPUT directions.
     *
     * @return maximum input links
     */
    public int getMaxInputs() {
        return Integer.MAX_VALUE;
    }

    /** Returns the maximum number of configured OUTPUT directions.
     *
     * @return maximum output links
     */
    public int getMaxOutputs() {
        return Integer.MAX_VALUE;
    }

    /** Returns the maximum number of configured Tank Module destinations.
     *
     * @return maximum Tank Module output links
     */
    public int getMaxTankOutputs() {
        return 0;
    }

    /** Returns the maximum number of configured Tank Module sources.
     *
     * @return maximum Tank Module input links
     */
    public int getMaxTankInputs() {
        return 0;
    }

    /**
     * Returns this module's grid-direction modes in cycle order. The DISABLED mode must be first.
     * Modules with a separate configuration model can leave the list empty.
     *
     * @return supported direction modes in their cycling order
     */
    public ProcessingMode[] getSupportedModes() {
        return new ProcessingMode[0];
    }

    /** Returns the module's disabled mode, enforcing the required first-entry convention.
     *
     * @return the first supported mode, which must have the {@link ProcessingMode.Role#DISABLED} role
     * @throws IllegalStateException if no modes are supported or the first mode is not disabled
     */
    private ProcessingMode getDisabledMode() {
        ProcessingMode[] modes = getSupportedModes();
        if (modes.length == 0 || modes[0].getRole() != ProcessingMode.Role.DISABLED) {
            throw new IllegalStateException(getClass().getSimpleName() + " must list its DISABLED mode first");
        }
        return modes[0];
    }

    /** Returns the maximum count for a mode, including module-specific roles.
     *
     * @param mode mode whose configured-link limit is requested
     * @return the maximum number of links allowed in that mode
     */
    protected int getMaxForMode(ProcessingMode mode) {
        if (mode.getRole() == ProcessingMode.Role.INPUT) return getMaxInputs();
        if (mode.getRole() == ProcessingMode.Role.OUTPUT) return getMaxOutputs();
        return Integer.MAX_VALUE;
    }

    /** Returns whether a mode can target the specified adjacent module type.
     *
     * @param mode mode selected for the grid direction
     * @param type type of the module in that direction
     * @return whether the mode is valid for that adjacent module type
     */
    protected boolean isModeAllowedForAdjacentModuleType(ProcessingMode mode, AdjacentModuleType type) {
        return isAdjacentModuleAllowed(type)
                && (type != AdjacentModuleType.TANK || mode.getRole() == ProcessingMode.Role.OUTPUT);
    }

    /** Counts the directions currently set to the supplied mode.
     *
     * @param stack installed module stack whose links are inspected
     * @param mode mode to count
     * @return number of directions configured with the mode
     */
    protected int countSlotMode(ItemStack stack, ProcessingMode mode) {
        int count = 0;
        for (ProcessingMode configured : getSlotModes(stack).values()) {
            if (configured == mode) count++;
        }
        return count;
    }

    /** By default, grid modes configure adjacent Inventory Modules. */
    /** Returns the adjacent module types accepted by this module's configured direction modes.
     *
     * @return Inventory Modules when direction modes exist, or an empty list otherwise
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return getSupportedModes().length > 0
                ? List.of(AdjacentModuleType.INVENTORY)
                : List.of();
    }

    /** Checks whether a grid direction has a saved mode other than disabled.
     *
     * @param stack installed module stack
     * @param direction direction to inspect
     * @return whether the direction is actively configured
     */
    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection direction) {
        ProcessingMode mode = getSlotModes(stack).get(direction);
        return mode != null && mode.getRole() != ProcessingMode.Role.DISABLED;
    }

    /** Resets a supported direction to its disabled mode.
     *
     * @param stack installed module stack to update
     * @param direction direction to disable
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    @Override
    public void resetDirection(ItemStack stack, GridDirection direction,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (getSupportedModes().length > 0) {
            setSlotMode(stack, direction, getDisabledMode(), getModuleConfigKey());
        }
    }

    /** Delegates the lifecycle reset callback to {@link #resetDirection}.
     *
     * @param stack installed module stack to update
     * @param direction direction to reset
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection direction,
                                   MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        resetDirection(stack, direction, blockEntity, slotIndex);
    }

    /** Resolves the translated mode label, falling back to the name supplied by the mode.
     *
     * @param mode mode whose display name is requested
     * @return localized mode-name component
     */
    protected Component getModeName(ProcessingMode mode) {
        return Component.translatableWithFallback(getModeTranslationKey(mode), mode.getName());
    }

    /** Resolves the translated mode description, falling back to the description supplied by the mode.
     *
     * @param mode mode whose description is requested
     * @return localized mode-description component
     */
    protected MutableComponent getModeDescription(ProcessingMode mode) {
        return Component.translatableWithFallback(getModeTranslationKey(mode) + ".description", mode.getDescription());
    }

    /** Builds this item's translation key for a direction mode.
     *
     * @param mode mode whose translation key is requested
     * @return translation key derived from the module registry ID and mode name
     */
    private String getModeTranslationKey(ProcessingMode mode) {
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(this);
        return "module." + itemId.getNamespace() + "." + itemId.getPath()
                + ".mode." + mode.getName().toLowerCase(Locale.ROOT);
    }

    /** Returns saved direction modes, defaulting every direction to "DISABLED".
     *
     * @param stack installed module stack whose modes are read
     * @return a mode for each grid direction
     */
    public Map<GridDirection, ProcessingMode> getSlotModes(ItemStack stack) {
        return getSlotModes(stack, getModuleConfigKey());
    }

    /** Reads direction modes from the named CustomData compound and ignores unknown entries.
     *
     * @param stack installed module stack whose modes are read
     * @param nbtKey CustomData compound containing the direction modes
     * @return a mode for each grid direction
     */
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

    /** Builds flow indicators for configured routes to valid adjacent Inventory or Tank Modules.
     *
     * @param stack installed module stack containing the configured modes
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return visible route indicators, or an empty list when the machine or slot is invalid
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;
            BaseModuleItem.AdjacentModuleType adjacentType =
                    BaseModuleItem.getAdjacentModuleType(blockEntity, slotIndex, direction);
            if (adjacentType == BaseModuleItem.AdjacentModuleType.TANK) {
                if (!isAdjacentModuleAllowed(adjacentType)) continue;
            } else if (adjacentType != BaseModuleItem.AdjacentModuleType.INVENTORY) continue;

            ProcessingMode mode = modes.get(direction);
            if (mode == null || mode.getFlowDirection() == ModuleFlowIndicator.FlowDirection.NONE) continue;
            indicators.add(new ModuleFlowIndicator(
                    direction, mode.getFlowDirection(), mode.getFlowShape(), mode.getFlowColor()));
        }
        return indicators;
    }

    /** Returns the next or previous supported mode while respecting per-mode limits.
     *
     * @param stack installed module stack whose current modes are inspected
     * @param clickedDirection direction whose mode is being changed
     * @param reverse whether to cycle backward
     * @return the next valid mode, or {@code null} when the module has no direction modes
     */
    @Nullable
    public ProcessingMode getCycledMode(ItemStack stack, GridDirection clickedDirection, boolean reverse) {
        return getCycledMode(stack, clickedDirection, reverse, null, -1);
    }

    /**
     * Cycles to the next supported mode that fits this adjacent module and the configured mode limits.
     * If no direction modes are supported, returns {@code null}; if no active mode fits, returns disabled.
     * When {@code blockEntity} is {@code null}, adjacent-module type constraints cannot be applied.
     *
     * @param stack module stack whose current direction modes are inspected
     * @param clickedDirection direction whose mode is being changed
     * @param reverse whether to cycle backward
     * @param blockEntity machine used to identify the adjacent module, or {@code null} when unavailable
     * @param slotIndex module slot in the machine grid
     * @return the next valid mode, or {@code null} when the module has no direction modes
     */
    public ProcessingMode getCycledMode(ItemStack stack, GridDirection clickedDirection, boolean reverse,
                                        MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        ProcessingMode[] supported = getSupportedModes();
        if (supported.length == 0) return null;

        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        ProcessingMode current = modes.get(clickedDirection);
        AdjacentModuleType adjacentType = blockEntity == null
                ? AdjacentModuleType.NONE
                : getAdjacentModuleType(blockEntity, slotIndex, clickedDirection);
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
            if (blockEntity != null && !isModeAllowedForAdjacentModuleType(next, adjacentType)) continue;

            int currentCount = countSlotMode(stack, next);
            int maximum = getMaxForMode(next);
            if (blockEntity != null && next.getRole() == ProcessingMode.Role.INPUT
                    && adjacentType == AdjacentModuleType.TANK) {
                currentCount = countSlotModeForAdjacentType(stack, next, blockEntity, slotIndex, adjacentType);
                maximum = getMaxTankInputs();
            } else if (blockEntity != null && next.getRole() == ProcessingMode.Role.OUTPUT) {
                if (adjacentType == AdjacentModuleType.TANK
                        || adjacentType == AdjacentModuleType.INVENTORY) {
                    currentCount = countSlotModeForAdjacentType(stack, next, blockEntity, slotIndex, adjacentType);
                    maximum = adjacentType == AdjacentModuleType.TANK ? getMaxTankOutputs() : getMaxOutputs();
                }
            }
            if (current == next) currentCount--;
            if (currentCount < maximum) return next;
        }
        return getDisabledMode();
    }

    /** Counts matching mode assignments whose neighboring module has the requested type.
     *
     * @param stack installed module stack whose direction modes are counted
     * @param mode mode to count
     * @param blockEntity machine used to resolve neighboring module types
     * @param slotIndex module-grid slot containing this module
     * @param adjacentType neighbor type whose links are included
     * @return number of directions matching both the mode and neighbor type
     */
    private int countSlotModeForAdjacentType(ItemStack stack, ProcessingMode mode,
                                             MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                             AdjacentModuleType adjacentType) {
        int count = 0;
        for (GridDirection direction : GridDirection.VALUES) {
            if (getSlotModes(stack).get(direction) != mode) continue;
            if (getAdjacentModuleType(blockEntity, slotIndex, direction) == adjacentType) count++;
        }
        return count;
    }

    /** Cycles the selected direction to a mode valid for its neighbor and configured link limits.
     *
     * @param stack installed module stack to update
     * @param direction direction whose mode is being changed
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param shiftHeld whether cycling should proceed in reverse
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        if (getSupportedModes().length == 0
                || !isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, direction))) return;
        ProcessingMode nextMode = getCycledMode(stack, direction, shiftHeld, blockEntity, slotIndex);
        if (nextMode != null) setSlotMode(stack, direction, nextMode, getModuleConfigKey());
    }

    /** Stores one direction's mode under the supplied CustomData key.
     *
     * @param stack module stack whose saved modes are updated
     * @param direction grid direction being configured
     * @param mode selected mode
     * @param nbtKey CustomData compound used to store the modes
     */
    public static void setSlotMode(ItemStack stack, GridDirection direction, ProcessingMode mode, String nbtKey) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag modesTag = tag.contains(nbtKey) ? tag.getCompound(nbtKey) : new CompoundTag();
        modesTag.putString(direction.nbtKey(), mode.getName());
        tag.put(nbtKey, modesTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Removes runtime module channels from the blueprint snapshot because they are persisted separately.
     *
     * @param stack installed module stack being copied into a blueprint
     * @return blueprint data without the separately restored runtime channels
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag tag = super.getBlueprintData(stack);
        if (tag != null) tag.remove("ModuleChannels");
        return tag;
    }

    /** Restores saved module channels before invoking the module's grid tick callback.
     *
     * @param level current level
     * @param pos machine block position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack that may contain saved channels
     */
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

    /** Module-specific tick work for modules using the shared grid lifecycle.
     *
     * @param level current level
     * @param pos machine block position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack
     */
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {}

    /** Returns whether runtime channels should be retained on the item during extraction.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return whether the channels contain state worth preserving
     */
    protected boolean shouldSaveModuleChannels(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return blockEntity.getModuleData(slotIndex, 0) > 0
                || blockEntity.getModuleData(slotIndex, 2) > 0
                || blockEntity.getModuleData(slotIndex, 4) > 0;
    }

    /** Saves this module's runtime channels when the framework removes its item from the grid.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot being removed
     * @param stack module item stack receiving the saved state
     */
    public void saveModuleChannelsOnPickup(
            MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        if (shouldSaveModuleChannels(blockEntity, slotIndex)) {
            saveModuleChannels(blockEntity, slotIndex, stack);
        } else {
            clearSavedModuleChannels(stack);
        }
    }

    /** Saves the six shared module channels on a grid module when it is extracted.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot being extracted
     * @param stack module item stack receiving the saved channels
     */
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

    /** Removes any saved shared module channels from a stack.
     *
     * @param stack module item stack whose saved channels are cleared
     */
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

    /** Checks whether the mouse lies over the center, a direction control, or the close button.
     *
     * @param mouseX mouse x coordinate relative to the overlay
     * @param mouseY mouse y coordinate relative to the overlay
     * @param slotX module overlay x coordinate
     * @param slotY module overlay y coordinate
     * @return whether the pointer is over an interactive overlay element
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        boolean center = isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16);
        boolean close = isCloseButton(mouseX, mouseY, slotX, slotY);
        boolean directions = getSupportedModes().length > 0
                && isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY);
        return center || directions || close;
    }

    /** Handles center-slot selection and directional mode clicks in the module overlay.
     *
     * @param mouseX mouse x coordinate relative to the overlay
     * @param mouseY mouse y coordinate relative to the overlay
     * @param slotX module overlay x coordinate
     * @param slotY module overlay y coordinate
     * @param stack installed module stack being configured
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param minecraft client instance used for player input and feedback
     */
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
        GridDirection clickedDirection = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (clickedDirection == null
                || !isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, clickedDirection))) return;

        if (minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        ProcessingMode nextMode = getCycledMode(stack, clickedDirection, isShiftHeld(), blockEntity, slotIndex);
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

    /** Returns the configured item stored in the optional center slot.
     *
     * @param moduleStack installed module stack
     * @param registries registry access used to decode item data
     * @return configured item, or an empty stack when none is set
     */
    public ItemStack getConfigSlotItem(ItemStack moduleStack, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    /** Stores the configured item for the optional center slot.
     *
     * @param moduleStack installed module stack to update
     * @param target configured item to store
     * @param registries registry access used to encode item data
     */
    public void setConfigSlotItem(ItemStack moduleStack, ItemStack target, HolderLookup.Provider registries) {}

    /** Creates the typed setting for the optional center-slot item when default click handling is enabled.
     *
     * @return the center-slot setting, or {@code null} when the slot has no default setting
     */
    @Nullable
    public ModuleSetting<ItemStack> getConfigItemSetting() {
        if (!hasConfigSlot() || !useDefaultConfigSlotClick()) return null;
        return new ModuleSetting<>(CONFIG_ITEM_SETTING_ID, ItemStack.OPTIONAL_CODEC,
                (stack, context) -> getConfigSlotItem(stack, context.registries()),
                (stack, value, context) -> value.isEmpty() || acceptsConfigSlotItem(value),
                (stack, value, context) -> setConfigSlotItem(stack,
                        value.isEmpty() ? ItemStack.EMPTY : value.copyWithCount(1), context.registries()));
    }

    /** Returns the center-slot setting when its identifier matches the supplied ID.
     *
     * @param id setting identifier to resolve
     * @return the center-slot item setting, or the inherited setting for other IDs
     */
    @Override
    @Nullable
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return CONFIG_ITEM_SETTING_ID.equals(id) ? getConfigItemSetting() : super.getModuleSetting(id);
    }

    /** Sends a validated update for the optional center-slot item.
     *
     * @param value selected center-slot item
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    public void sendConfigItemSettingUpdate(
            ItemStack value, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        ModuleSetting<ItemStack> setting = getConfigItemSetting();
        if (setting == null || blockEntity.getLevel() == null) return;
        ItemStack singleItem = value.isEmpty() ? ItemStack.EMPTY : value.copyWithCount(1);
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                blockEntity.getBlockPos(), slotIndex, setting.id(),
                setting.encodeValue(singleItem, blockEntity.getLevel().registryAccess())));
    }

    /** Returns whether the optional center slot accepts the supplied item.
     *
     * @param item candidate item stack
     * @return whether the candidate can be stored in this module's center slot
     */
    public boolean acceptsConfigSlotItem(ItemStack item) {
        return true;
    }

    /** Returns whether center-slot clicks use the default item-pickup behavior.
     *
     * @return whether default item selection is enabled
     */
    public boolean useDefaultConfigSlotClick() {
        return true;
    }

    /** Draws configured direction controls, the optional center item slot, and the close control.
     *
     * @param graphics graphics context for the overlay
     * @param slotX module overlay x coordinate
     * @param slotY module overlay y coordinate
     * @param stack installed module stack being displayed
     * @param blockEntity machine containing the module
     * @param font font used for overlay labels and icons
     */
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

    /** Builds the tooltip for a hovered direction control or optional center item slot.
     *
     * @param mouseX mouse x coordinate relative to the overlay
     * @param mouseY mouse y coordinate relative to the overlay
     * @param slotX module overlay x coordinate
     * @param slotY module overlay y coordinate
     * @param stack installed module stack being inspected
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return contextual tooltip lines, or the inherited tooltip when no custom control is hovered
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (getSupportedModes().length > 0) {
            GridDirection direction = getClickedDirection(
                    slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
            if (direction != null) {
                AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
                boolean allowed = isAdjacentModuleAllowed(adjacentType);
                int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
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

    /** Draws the mode buttons for all valid grid directions.
     *
     * @param graphics GUI graphics context
     * @param font GUI font
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param blockEntity machine used to identify valid adjacent slots
     * @param modes configured mode for each direction
     */
    protected void drawDirectionButtons(GuiGraphics graphics, Font font, int slotX, int slotY,
                                        MachineFrameworkBlockEntity blockEntity,
                                        Map<GridDirection, ProcessingMode> modes) {
        int centerX = slotX + 8;
        int centerY = slotY + 8;
        int offset = 18;
        int slotIndex = getOverlaySlotIndex();
        if (slotIndex >= 0) {
            if (hasAdjacentSlot(slotIndex, GridDirection.UP, blockEntity))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity, centerX,
                        slotY - (offset - 8), GridDirection.UP, modes.get(GridDirection.UP));
            if (hasAdjacentSlot(slotIndex, GridDirection.LEFT, blockEntity))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity,
                        slotX - (offset - 8), centerY, GridDirection.LEFT, modes.get(GridDirection.LEFT));
            if (hasAdjacentSlot(slotIndex, GridDirection.RIGHT, blockEntity))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity,
                        slotX + 16 + (offset - 8), centerY, GridDirection.RIGHT, modes.get(GridDirection.RIGHT));
            if (hasAdjacentSlot(slotIndex, GridDirection.DOWN, blockEntity))
                drawGridModeButtonWithCheck(graphics, font, slotIndex, blockEntity, centerX,
                        slotY + 16 + (offset - 8), GridDirection.DOWN, modes.get(GridDirection.DOWN));
        } else {
            drawGridModeButton(graphics, font, centerX, slotY - (offset - 8), modes.get(GridDirection.UP));
            drawGridModeButton(graphics, font, slotX - (offset - 8), centerY, modes.get(GridDirection.LEFT));
            drawGridModeButton(graphics, font, slotX + 16 + (offset - 8), centerY, modes.get(GridDirection.RIGHT));
            drawGridModeButton(graphics, font, centerX, slotY + 16 + (offset - 8), modes.get(GridDirection.DOWN));
        }
    }

    /** Draws one enabled direction-mode button at the supplied center coordinate.
     *
     * @param graphics graphics context for the overlay
     * @param font font used for the mode label
     * @param x button center x coordinate
     * @param y button center y coordinate
     * @param mode mode represented by the button
     */
    private void drawGridModeButton(GuiGraphics graphics, Font font, int x, int y, ProcessingMode mode) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, mode.getColor());
        graphics.drawCenteredString(font, mode.getLabelChar(), x, y - 4, 0xFFFFFF);
    }

    /** Draws a direction-mode button, displaying it disabled when its neighbor is incompatible.
     *
     * @param graphics graphics context for the overlay
     * @param font font used for the mode label
     * @param slotIndex module-grid slot containing this module
     * @param blockEntity machine used to inspect the adjacent module
     * @param x button center x coordinate
     * @param y button center y coordinate
     * @param direction direction represented by the button
     * @param mode configured mode to display when the neighbor is compatible
     */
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