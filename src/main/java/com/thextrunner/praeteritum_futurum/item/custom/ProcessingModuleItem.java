package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.client.GhostItemRenderer;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.network.ServerboundSetModuleSettingPacket;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Base class for all processing modules — modules that transform items over time.
 * <p>
 * Provides the framework for modules like Smelting, Blast, Smoker, Stonecutter,
 * Composter, Grindstone, Cartography, Anvil, Brewing, and Jukebox. Each subclass
 * implements {@link #processModule} to define its specific processing logic.
 * <p>
 * Key features:
 * <ul>
 *   <li>Direction button system: U/D/L/R buttons cycle through slot modes (INPUT, OUTPUT, FUEL, etc.)</li>
 *   <li>Progress bar rendering: shows processing progress in the GUI</li>
 *   <li>Config slot support: optional center slot for configuration items (used by Brewing, Cartography)</li>
 *   <li>Progress persistence: saves burn/cook progress to NBT when modules are removed</li>
 *   <li>Slot mode limits: enforces max input/output counts per direction</li>
 * </ul>
 * <p>
 * Each subclass defines its own mode enum implementing {@link ProcessingMode}, and declares
 * the supported modes via {@link #getSupportedModes()}.
 * <p>
 * Third-party modders should extend this class for any module that transforms items
 * over time. Override {@link #processModule} for the core logic,
 * {@link #getSupportedModes} for the direction button cycle, and
 * {@link #getMaxInputs}/{@link #getMaxOutputs} for slot limits.
 */
public abstract class ProcessingModuleItem extends BaseModuleItem implements IModuleAnalogOutput {
    public static final ResourceLocation CONFIG_ITEM_SETTING_ID = ResourceLocation.fromNamespaceAndPath(
            "praeteritum_futurum", "config_item");

    @Override
    public void renderModuleStatusOverlay(
            GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
            MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        float progress = getProgressPercent(stack, blockEntity, slotIndex);
        if (progress > 0.0F) {
            int barHeight = (int) (progress * 14.0F);
            graphics.fill(slotX + 14, slotY + 1, slotX + 16, slotY + 15, 0xFF333333);
            graphics.fill(slotX + 14, slotY + 15 - barHeight, slotX + 16, slotY + 15, 0xFF33CC33);
        }
    }

    /**
     * Draws a compact, inset status bar when the current value is positive.
     *
     * @param graphics GUI graphics context
     * @param x left coordinate of the bar
     * @param y top coordinate of the bar
     * @param current current progress value
     * @param total value corresponding to a full bar
     * @param color ARGB fill color
     */
    protected static void renderInsetProgressBar(GuiGraphics graphics, int x, int y,
                                                 int current, int total, int color) {
        if (current <= 0 || total <= 0) {
            return;
        }

        graphics.fill(x + 1, y, x + 9, y + 1, 0xFF333333);
        int fillWidth = (int) (Math.min(1.0F, (float) current / total) * 8.0F);
        if (fillWidth > 0) {
            graphics.fill(x + 1, y, x + 1 + fillWidth, y + 1, color);
        }
    }

    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        boolean center = isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16);
        boolean close = isWithinBounds(mouseX, mouseY, slotX - 18, slotY - 18, 16, 16);

        return center || isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY) || close;
    }


    /**
     * Calculates the progress percentage for rendering custom progress bars.
     *
     * @param stack       The module stack instance, reserved for reading stored progress or energy data
     * @param blockEntity The parent machine framework block entity
     * @param slotIndex   The inventory index of the module slot
     * @return A float value between 0.0 and 1.0 representing progress completion
     */
    public float getProgressPercent(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return 0.0F;
    }

    /**
     * Reports average fullness across linked Inventory Modules enabled for any processing role.
     * Empty linked storage slots are included in the average.
     *
     * @param level world containing the machine
     * @param pos Machine Framework position
     * @param blockEntity machine whose inventory links are inspected
     * @param slotIndex slot containing this processing module
     * @param moduleStack installed module stack with its direction modes
     * @return comparator-style fullness from 0 to 15
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()) {
            return 0;
        }

        List<Integer> linkedInventorySlots = new ArrayList<>();
        Map<GridDirection, ProcessingMode> modes = getSlotModes(moduleStack);
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
            ProcessingMode mode = modes.get(direction);
            if (adjacentSlot >= 0 && mode != null && mode.getRole() != ProcessingMode.Role.DISABLED
                    && blockEntity.hasInventoryModule(adjacentSlot)) {
                linkedInventorySlots.add(adjacentSlot);
            }
        }
        return IModuleAnalogOutput.getItemHandlerSignal(blockEntity.getInventoryHandler(), linkedInventorySlots);
    }

    /**
     * Constructs a ProcessingModuleItem with the given properties.
     * <p>
     * Third-party modders should extend this class for modules that transform items
     * over time (e.g., smelting, brewing, cartography). Override {@link #processModule(Level, BlockPos, MachineFrameworkBlockEntity, int, ItemStack)}
     * to define the processing logic.
     *
     * @param properties The item properties (stack size, rarity, etc.)
     */
    public ProcessingModuleItem(Properties properties) {
        super(properties);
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
        var itemId = BuiltInRegistries.ITEM.getKey(this);
        return "module." + itemId.getNamespace() + "." + itemId.getPath()
                + ".mode." + mode.getName().toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean supportsRedstoneControl() {
        return true;
    }

    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        // Processing modules use the dot to show whether their HIGH/LOW policy permits ticking.
        int signalStrength = getRedstoneControlSignal(stack, blockEntity, slotIndex);
        return getRedstoneControlMode(stack).allowsSignal(signalStrength);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull net.minecraft.world.item.Item.TooltipContext context, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag tooltipFlag) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
        boolean configured = false;
        for (ProcessingMode mode : modes.values()) {
            if (mode.getRole() != ProcessingMode.Role.DISABLED) {
                configured = true;
                break;
            }
        }
        if (configured) {
            tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.configured").withStyle(ChatFormatting.GRAY));
        }
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }

    /**
     * Returns the CustomData compound key used to store this module's direction and slot configuration.
     * The key is owned by the concrete module type and should remain stable for saved module stacks.
     *
     * @return stable CustomData key for this module's direction settings
     */
    public abstract String getModuleConfigKey();

    /**
     * Whether this module reserves its center grid slot for an additional configuration item.
     * Modules without such a slot use the default value of {@code false}.
     *
     * @return whether the inline overlay exposes a center configuration item slot
     */
    public boolean hasConfigSlot() {
        return false;
    }

    /**
     * Returns the maximum number of input slots this module can have configured.
     * Override in subclasses to limit input slot count.
     *
     * @return The maximum number of input slots (default: no limit)
     */
    public int getMaxInputs() {
        return Integer.MAX_VALUE;
    }

    /**
     * Returns the maximum number of output slots this module can have configured.
     * Override in subclasses to limit output slot count.
     *
     * @return The maximum number of output slots (default: no limit)
     */
    public int getMaxOutputs() {
        return Integer.MAX_VALUE;
    }

    /**
     * Returns the list of modes this module supports in its direction-button cycle.
     * <p>
     * Subclasses that use processing direction buttons declare their local modes here.
     * The DISABLED mode must be first, followed by the modes in the desired cycle order.
     * Modules with a separate configuration model can leave the list empty.
     *
     * @return An array of supported modes in cycle order (DISABLED should be first)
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

    /**
     * Returns the maximum count for a given slot mode.
     * <p>
     * Used by {@link #getCycledMode(ItemStack, GridDirection, boolean)} to enforce slot limits.
     * The shared framework limits input and output roles; subclasses can override this method
     * to enforce limits for their own module-specific modes.
     *
     * @param mode The slot mode to get the max count for
     * @return The maximum number of slots that can be configured to this mode
     */
    protected int getMaxForMode(ProcessingMode mode) {
        if (mode.getRole() == ProcessingMode.Role.INPUT) return getMaxInputs();
        if (mode.getRole() == ProcessingMode.Role.OUTPUT) return getMaxOutputs();
        return Integer.MAX_VALUE;
    }

    /**
     * Counts how many slots are currently configured as INPUT or OUTPUT
     * in the given module stack's slot mode map.
     *
     * @param stack  The module item stack
     * @param mode   The slot mode to count (INPUT or OUTPUT)
     * @return The number of directions currently set to the given mode
     */
    protected int countSlotMode(ItemStack stack, ProcessingMode mode) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
        int count = 0;
        for (ProcessingMode m : modes.values()) {
            if (m == mode) count++;
        }
        return count;
    }

    @Override
    public java.util.List<BaseModuleItem.AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return java.util.List.of(BaseModuleItem.AdjacentModuleType.INVENTORY);
    }

    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection dir) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
        return modes.get(dir).getRole() != ProcessingMode.Role.DISABLED;
    }

    @Override
    public void resetDirection(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        clearDirectionMode(stack, dir);
    }

    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        clearDirectionMode(stack, dir);
    }

    private void clearDirectionMode(ItemStack stack, GridDirection dir) {
        setSlotMode(stack, dir, getDisabledMode(), getModuleConfigKey());
    }

    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex, net.minecraft.client.Minecraft minecraft) {
        // Validate config — auto-disable directions that are no longer valid
        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);

        // 1. Center config ghost slot click
        if (hasConfigSlot() && mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
            if (minecraft.player != null) {
                ItemStack carried = minecraft.player.containerMenu.getCarried();
                ItemStack ghostCopy = carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1);

                // Check if the module accepts this item for its config slot
                if (!ghostCopy.isEmpty() && !acceptsConfigSlotItem(ghostCopy)) {
                    return;
                }

                sendConfigItemSettingUpdate(ghostCopy, blockEntity, slotIndex);
            }
            return;
        }

        GridDirection clickedDir = getClickedDirection(slotX, slotY, mouseX, mouseY, slotIndex);
        if (clickedDir != null) {
            // Check if the adjacent module type is allowed for configuration
            BaseModuleItem.AdjacentModuleType adjType = BaseModuleItem.getAdjacentModuleType(blockEntity, slotIndex, clickedDir);
            if (!isAdjacentModuleAllowed(adjType)) {
                return; // No relevant adjacent module — ignore click
            }

            if (minecraft.player != null) {
                minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
            }
            // Client-side preview — server will cycle the actual mode
            ProcessingMode nextMode = getCycledMode(stack, clickedDir, isShiftHeld());
            setSlotMode(stack, clickedDir, nextMode, getModuleConfigKey());

            PacketDistributor.sendToServer(new ServerboundToggleModuleDirectionPacket(slotIndex, clickedDir, blockEntity.getBlockPos(), isShiftHeld()));
        }
    }

    @Override
    public boolean opensInlineOverlay() {
        return true; // Processing modules use inline overlays
    }

    /**
     * Retrieves the item stack stored in the module configuration slot.

     * @param moduleStack the module stack containing configuration data
     * @param registries registry access for the stored item
     * @return the configured item stack
     */
    public ItemStack getConfigSlotItem(ItemStack moduleStack, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    /**
     * Sets the item stack stored in the module configuration slot.

     * @param moduleStack the module stack containing configuration data
     * @param target the configured item stack
     * @param registries registry access for the stored item
     */
    public void setConfigSlotItem(ItemStack moduleStack, ItemStack target, HolderLookup.Provider registries) {}

    @Nullable
    /**
     * Creates the typed setting for the optional center-slot item when default click handling is enabled.
     * The server accepts only empty stacks or items allowed by {@link #acceptsConfigSlotItem(ItemStack)}.
     *
     * @return the config-item setting, or {@code null} when this module does not expose it through the shared API
     */
    public ModuleSetting<ItemStack> getConfigItemSetting() {
        if (!hasConfigSlot() || !useDefaultConfigSlotClick()) {
            return null;
        }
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

    /**
     * Encodes and sends a one-item config-slot value through the shared validated module-setting packet.
     *
     * @param value requested config item; only one item is retained
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    public void sendConfigItemSettingUpdate(
            ItemStack value, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        ModuleSetting<ItemStack> setting = getConfigItemSetting();
        if (setting == null || blockEntity.getLevel() == null) {
            return;
        }
        ItemStack singleItem = value.isEmpty() ? ItemStack.EMPTY : value.copyWithCount(1);
        PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
                blockEntity.getBlockPos(), slotIndex, setting.id(),
                setting.encodeValue(singleItem, blockEntity.getLevel().registryAccess())));
    }

    /**
     * Checks whether the given item is accepted by this module's config slot.
     * Override in subclasses to restrict which items can be placed in the config slot.
     *
     * @param item The item to check
     * @return true if the item is accepted, false otherwise
     */
    public boolean acceptsConfigSlotItem(ItemStack item) {
        return true;
    }

    /**
     * Controls whether the MachineInfoScreen should handle the center config slot click
     * with the default item-pickup behavior. Override to return false if the module
     * handles the config slot click itself (e.g., opening a custom text input screen).
     *
     * @return true to use the default item-pickup behavior, false to handle clicks in handleCustomClick
     */
    public boolean useDefaultConfigSlotClick() {
        return true;
    }

    /** @return the saved direction modes, defaulting every direction to the module's disabled mode */
    public Map<GridDirection, ProcessingMode> getSlotModes(ItemStack stack) {
        return getSlotModes(stack, getModuleConfigKey());
    }

    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= MachineFrameworkBlockEntity.GRID_SIZE) {
            return List.of();
        }

        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex);
            if (adjacentSlot < 0 || !blockEntity.hasInventoryModule(adjacentSlot)) {
                continue;
            }

            ProcessingMode mode = modes.get(direction);
            if (mode == null || mode.getFlowDirection() == ModuleFlowIndicator.FlowDirection.NONE) {
                continue;
            }

            indicators.add(new ModuleFlowIndicator(
                    direction, mode.getFlowDirection(), mode.getFlowShape(), mode.getFlowColor()));
        }
        return indicators;
    }

    /**
     * Reads direction modes from the named CustomData compound and ignores unknown directions or modes.
     * Missing entries use the module's disabled mode.
     *
     * @param stack module stack containing the configuration
     * @param nbtKey stable CustomData key owned by the concrete module type
     * @return a mode entry for each grid direction, or an empty map when no modes are supported
     */
    public Map<GridDirection, ProcessingMode> getSlotModes(ItemStack stack, String nbtKey) {
        ProcessingMode[] supportedModes = getSupportedModes();
        if (supportedModes.length == 0) {
            return Map.of();
        }
        ProcessingMode disabledMode = getDisabledMode();
        Map<GridDirection, ProcessingMode> modes = new EnumMap<>(GridDirection.class);
        for (GridDirection dir : GridDirection.VALUES) {
            modes.put(dir, disabledMode);
        }

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains(nbtKey)) {
                CompoundTag modesTag = tag.getCompound(nbtKey);
                // Iterate over NBT keys and parse GridDirection from them
                for (String key : modesTag.getAllKeys()) {
                    GridDirection dir = GridDirection.fromNbtKey(key);
                    if (dir != null) {
                        String modeName = modesTag.getString(key);
                        for (ProcessingMode mode : supportedModes) {
                            if (mode.getName().equals(modeName)) {
                                modes.put(dir, mode);
                                break;
                            }
                        }
                    }
                }
            }
        }
        return modes;
    }

    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag tag = super.getBlueprintData(stack);
        if (tag != null) {
            // Strip the generic runtime progress channel container so blueprints
            // never clone active processing states, leaving channel interpretation
            // entirely to the respective module implementations.
            tag.remove("ModuleChannels");
        }
        return tag;
    }

    /**
     * Returns the next or previous slot mode when a direction button is clicked.
     * <p>
     * Iterates through {@link #getSupportedModes()} in the direction determined by {@code reverse},
     * enforcing the per-mode slot limits via {@link #getMaxForMode(ProcessingMode)}.
     * Returns the module's disabled mode when the cycle wraps back to the beginning.
     * <p>
     * Subclasses with module-specific slot constraints can override
     * {@link #getMaxForMode(ProcessingMode)}.
     *
     * @param stack       The module item stack
     * @param clickedDir  The grid direction whose button was clicked
     * @param reverse     If true, cycle in reverse order (shift-click behavior)
     * @return The next or previous slot mode in the cycle
     */
    public ProcessingMode getCycledMode(ItemStack stack, GridDirection clickedDir, boolean reverse) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
        ProcessingMode current = modes.get(clickedDir);
        ProcessingMode[] supported = getSupportedModes();

        // Find the current mode's index in the supported array
        int currentIndex = 0;
        for (int i = 0; i < supported.length; i++) {
            if (supported[i] == current) {
                currentIndex = i;
                break;
            }
        }

        // Iterate through supported modes in the appropriate direction
        for (int i = 1; i <= supported.length; i++) {
            int step = reverse ? -i : i;
            int nextIndex = (currentIndex + step + supported.length) % supported.length;
            ProcessingMode next = supported[nextIndex];

            if (next.getRole() == ProcessingMode.Role.DISABLED) {
                return next;
            }

            // Check if we've reached the max for this mode
            int currentCount = countSlotMode(stack, next);
            if (current == next) {
                currentCount--; // exclude the clicked direction itself
            }

            int max = getMaxForMode(next);
            if (currentCount >= max) {
                continue; // skip this mode, limit reached
            }

            return next;
        }
        return getDisabledMode();
    }

    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        // Only cycle mode if an adjacent Inventory module is present
        AdjacentModuleType adjType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (!isAdjacentModuleAllowed(adjType)) {
            return;
        }
        ProcessingMode nextMode = getCycledMode(stack, direction, shiftHeld);
        setSlotMode(stack, direction, nextMode, getModuleConfigKey());
    }

    /**
     * Stores one direction's mode under the concrete module's stable CustomData key.
     *
     * @param stack module stack to update
     * @param dir grid direction whose mode is being stored
     * @param mode mode to store
     * @param nbtKey stable CustomData compound key owned by the concrete module
     */
    public static void setSlotMode(ItemStack stack, GridDirection dir, ProcessingMode mode, String nbtKey) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
        CompoundTag modesTag = tag.contains(nbtKey) ? tag.getCompound(nbtKey) : new CompoundTag();

        modesTag.putString(dir.nbtKey(), mode.getName());
        tag.put(nbtKey, modesTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, net.minecraft.client.gui.Font font) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
        drawDirectionButtons(graphics, font, slotX, slotY, blockEntity, modes);

        if (hasConfigSlot()) {
            graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0xFF888888);
            assert blockEntity.getLevel() != null;
            ItemStack targetItem = getConfigSlotItem(stack, blockEntity.getLevel().registryAccess());
            if (!targetItem.isEmpty()) {
                GhostItemRenderer.renderItemWithDecorations(graphics, font, targetItem, slotX, slotY);
            }
        } else if (!usesCenterSlot()) {
            drawDarkHatchLid(graphics, slotX, slotY);
        }

        drawCloseButton(graphics, font, slotX, slotY);
    }

    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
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
            ProcessingMode mode = allowed
                    ? getSlotModes(stack, getModuleConfigKey()).get(direction)
                    : getDisabledMode();

            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("tooltip.praeteritum_futurum.grid_direction_slot",
                    gridDirectionName(direction)).withStyle(ChatFormatting.AQUA));
            lines.add(tooltipValue("tooltip.praeteritum_futurum.label.mode", getModeName(mode), mode.getColor()));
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

        if (hasConfigSlot() && mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.target_item").withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.select_target_item")
                            .withStyle(ChatFormatting.GRAY),
                    tooltipHint("tooltip.praeteritum_futurum.clear_target_item")
            );
        }

        return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
    }


    /**
     * Draws the 4 direction buttons (U/D/L/R) around a module slot.
     * If the overlay slot index is known, only draws buttons for directions with adjacent slots.
     * Subclasses like AnvilModuleItem can call this instead of duplicating the pattern.
     * Coordinates use the GUI graphics coordinate space.
     *
     * @param graphics GUI graphics context
     * @param font GUI font
     * @param slotX x coordinate of the module slot
     * @param slotY y coordinate of the module slot
     * @param blockEntity machine containing the module
     * @param modes configured mode for each grid direction
     */
    @SuppressWarnings("unused")
    protected void drawDirectionButtons(GuiGraphics graphics, net.minecraft.client.gui.Font font, int slotX, int slotY,
                                        MachineFrameworkBlockEntity blockEntity, Map<GridDirection, ProcessingMode> modes) {
        int centerX = slotX + 8;
        int centerY = slotY + 8;
        int offset = 18;

        int slotIndex = getOverlaySlotIndex();
        if (slotIndex >= 0) {
            if (hasAdjacentSlot(slotIndex, GridDirection.UP))
                drawProcessingButtonWithCheck(graphics, font, slotIndex, blockEntity, centerX, slotY - (offset - 8), GridDirection.UP, modes.get(GridDirection.UP));
            if (hasAdjacentSlot(slotIndex, GridDirection.LEFT))
                drawProcessingButtonWithCheck(graphics, font, slotIndex, blockEntity, slotX - (offset - 8), centerY, GridDirection.LEFT, modes.get(GridDirection.LEFT));
            if (hasAdjacentSlot(slotIndex, GridDirection.RIGHT))
                drawProcessingButtonWithCheck(graphics, font, slotIndex, blockEntity, slotX + 16 + (offset - 8), centerY, GridDirection.RIGHT, modes.get(GridDirection.RIGHT));
            if (hasAdjacentSlot(slotIndex, GridDirection.DOWN))
                drawProcessingButtonWithCheck(graphics, font, slotIndex, blockEntity, centerX, slotY + 16 + (offset - 8), GridDirection.DOWN, modes.get(GridDirection.DOWN));
        } else {
            // Fallback: render all buttons if slot index is unknown (e.g., third-party overlay)
            drawProcessingButton(graphics, font, centerX, slotY - (offset - 8), modes.get(GridDirection.UP));
            drawProcessingButton(graphics, font, slotX - (offset - 8), centerY, modes.get(GridDirection.LEFT));
            drawProcessingButton(graphics, font, slotX + 16 + (offset - 8), centerY, modes.get(GridDirection.RIGHT));
            drawProcessingButton(graphics, font, centerX, slotY + 16 + (offset - 8), modes.get(GridDirection.DOWN));
        }
    }

    /**
     * Draws one direction button using the supplied mode's color and label.
     * Coordinates are the button center in the GUI graphics coordinate space.
     *
     * @param graphics GUI graphics context
     * @param font GUI font
     * @param x button center x coordinate
     * @param y button center y coordinate
     * @param mode mode represented by the button
     */
    protected void drawProcessingButton(GuiGraphics graphics, net.minecraft.client.gui.Font font, int x, int y, ProcessingMode mode) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, mode.getColor());

        // Displays e.g., "T" or "F"
        graphics.drawCenteredString(font, mode.getLabelChar(), x, y - 4, 0xFFFFFF);
    }

    /**
     * Draws a processing button that checks if the adjacent module type is allowed.
     * If no allowed module is adjacent, renders the button in disabled state.
     *
     * @param graphics GUI graphics context
     * @param font GUI font
     * @param slotIndex module-grid slot containing this processing module
     * @param blockEntity machine containing the module
     * @param x button center x coordinate
     * @param y button center y coordinate
     * @param dir adjacent grid direction represented by the button
     * @param mode configured mode for that direction
     */
    protected void drawProcessingButtonWithCheck(GuiGraphics graphics, net.minecraft.client.gui.Font font, int slotIndex, MachineFrameworkBlockEntity blockEntity, int x, int y, GridDirection dir, ProcessingMode mode) {
        BaseModuleItem.AdjacentModuleType adjType = BaseModuleItem.getAdjacentModuleType(blockEntity, slotIndex, dir);
        boolean allowed = isAdjacentModuleAllowed(adjType);

        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        if (allowed) {
            graphics.fill(x - 7, y - 7, x + 7, y + 7, mode.getColor());
            graphics.drawCenteredString(font, mode.getLabelChar(), x, y - 4, 0xFFFFFF);
        } else {
            // No relevant adjacent module — show disabled
            ProcessingMode disabledMode = getDisabledMode();
            graphics.fill(x - 7, y - 7, x + 7, y + 7, disabledMode.getColor());
            graphics.drawCenteredString(font, disabledMode.getLabelChar(), x, y - 4, 0xFFAAAAAA);
        }
    }

    // --- STANDARDIZED GRID NEIGHBOR RESOLVER ---
    /**
     * Resolved adjacent Inventory Module slots for a processing module's input and output roles.
     *
     * @param inputs module-grid indices configured with an input mode
     * @param outputs module-grid indices configured with an output mode
     */
    public record ResolvedIoSlots(List<Integer> inputs, List<Integer> outputs) {}

    /**
     * Resolves neighboring Inventory Modules whose configured modes have generic input or output roles.
     * Other module types and modes with {@link ProcessingMode.Role#OTHER} are not returned.
     *
     * @param blockEntity machine containing the module grid
     * @param slotIndex module-grid slot containing the processing module
     * @param modes mode configured for each neighboring direction
     * @return input and output module-grid indices
     */
    public static ResolvedIoSlots resolveAdjacentIoSlots(MachineFrameworkBlockEntity blockEntity, int slotIndex, Map<GridDirection, ProcessingMode> modes) {
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        List<Integer> inputs = new ArrayList<>();
        List<Integer> outputs = new ArrayList<>();

        for (GridDirection dir : GridDirection.VALUES) {
            int adjSlot = dir.getAdjacentSlotIndex(slotIndex);
            if (adjSlot < 0) continue;

            ItemStack adjModule = moduleHandler.getStackInSlot(adjSlot);
            if (!adjModule.is(ModItems.INVENTORY_MODULE.get())) {
                continue;
            }

            ProcessingMode mode = modes.get(dir);
            if (mode.getRole() == ProcessingMode.Role.INPUT) {
                inputs.add(adjSlot);
            } else if (mode.getRole() == ProcessingMode.Role.OUTPUT) {
                outputs.add(adjSlot);
            }
        }

        return new ResolvedIoSlots(inputs, outputs);
    }

    /**
     * Restores saved processing channels when needed, then invokes the module-specific tick hook.
     * The machine calls this only when the module's redstone policy permits its normal tick.
     */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        // Restore from saved NBT when channels 0 and 2 are zero, but skip if a stalled disc
        // is held (channel 4 > 0) — restoring would wipe the stalled flag before the stall
        // handler has a chance to run. The module grid slot (moduleHandler) always contains
        // the module item itself, so we cannot use slot emptiness as a guard.
        int stalled = blockEntity.getModuleData(slotIndex, 4);
        if (blockEntity.getModuleData(slotIndex, 2) == 0 && blockEntity.getModuleData(slotIndex, 0) == 0 && stalled == 0) {
            if (stack.has(DataComponents.CUSTOM_DATA)) {
                CustomData customDataComp = stack.get(DataComponents.CUSTOM_DATA);
                if (customDataComp != null) {
                    CompoundTag tag = customDataComp.copyTag();
                    if (tag.contains("ModuleChannels")) {
                        int[] channels = tag.getIntArray("ModuleChannels");
                        for (int i = 0; i < Math.min(channels.length, 6); i++) {
                            blockEntity.setModuleData(slotIndex, i, channels[i]);
                        }
                    }
                }
            }
        }
        processModule(level, pos, blockEntity, slotIndex, stack);
    }

    /**
     * Executes core ticking logic for processing modules.
     *
     * @param level       The world level instance
     * @param pos         The block position of the machine framework
     * @param blockEntity The parent machine framework block entity
     * @param slotIndex   The inventory index of the module slot
     * @param stack       The module stack instance
     */
    protected abstract void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack);

    public static void saveProgressData(MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        int burnTime = blockEntity.getModuleData(slotIndex, 0);
        int cookTime = blockEntity.getModuleData(slotIndex, 2);
        int stalled = blockEntity.getModuleData(slotIndex, 4);

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();

        if (burnTime > 0 || cookTime > 0 || stalled > 0) {
            int[] channels = new int[6];
            for (int i = 0; i < 6; i++) {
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

    public static void clearProgressData(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            tag.remove("ModuleChannels");
            if (tag.isEmpty()) {
                stack.remove(DataComponents.CUSTOM_DATA);
            } else {
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            }
        }
    }
}