package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.CyclingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.api.module.RedstonePulseTracker;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.inventory.FilteredSingleSlotItemHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Jukebox Module — playlist manager that plays music discs from connected chests.
 * <p>
 * The module's inventory slot holds a single music disc. When a disc is present,
 * the machine plays it with sound and the colorful song title subtitle, just like
 * a vanilla jukebox. The player can manually place/remove discs via the config overlay
 * center slot.
 * <p>
 * Configuration: one direction button points to the IO module. Clicking a connection
 * starts QUEUE mode; Shift-click starts SHUFFLE. Clicking the active connection cycles
 * between those modes and DISABLED. Mode changes reset the playlist position.
 * <p>
 * Playlist building: scans all OPEN faces of the configured IO module in order
 * (UP → FRONT → BACK → LEFT → RIGHT → DOWN), then slot index (0 → 1 → 2...).
 * Creates one long playlist that loops when finished.
 * <p>
 * Disc lifecycle: extract disc from chest → hold in module slot → play sound + subtitle
 * → return to original slot → load next disc. If the original slot is occupied,
 * try any slot in that inventory, then any other inventory with OPEN face.
 * If all inventories are full, stay idle with the disc in the module slot.
 * <p>
 * QUEUE mode: plays discs in strict playlist order, looping when finished.
 * SHUFFLE mode: plays discs in random order, no repeats until all are played, then reshuffles.
 * Redstone control gates playlist loading, not an active song; PULSE queues one disc per rising edge.
 * DISABLED: no autoload; the module only plays discs manually placed in its slot.
 * <p>
 * The module acts as an innate filter: only music discs can be inserted.
 * Music disc detection uses the {@code c:music_discs} Common Tags tag
 * and the {@link net.minecraft.world.item.JukeboxPlayable} data component fallback.
 * <p>
 * Channel usage:
 * - Channel 0: Play progress (ticks remaining, 0 when not playing)
 * - Channel 1: Total duration of current disc (in ticks, 0 when not playing)
 * - Channel 2: Current playlist position index
 * - Channel 3: Playlist size (total positions)
 * - Channel 4: Stalled flag (1 = disc in slot but can't return to chest; 0 = normal)
 */
public class JukeboxModuleItem extends ProcessingModuleItem
        implements IModuleRedstoneControl, IModuleObserverOutput {
    /** Adds the current playlist mode to the configured direction summary. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        List<Component> tooltip = new java.util.ArrayList<>(getConfiguredDirectionSummary(stack));
        String modeKey = switch (getMode(stack)) {
            case DISABLED -> "tooltip.praeteritum_futurum.module_status.jukebox_mode_disabled";
            case QUEUE -> "tooltip.praeteritum_futurum.module_status.jukebox_mode_queue";
            case SHUFFLE -> "tooltip.praeteritum_futurum.module_status.jukebox_mode_shuffle";
        };
        tooltip.add(Component.translatable(modeKey).withStyle(net.minecraft.ChatFormatting.GRAY));
        return tooltip;
    }

    /** Reports a binary signal while this slot has an active song and duration.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot whose playback state is queried
     * @param moduleStack installed module stack
     * @return {@code 1} while playing, or {@code 0} otherwise
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()) {
            return 0L;
        }
        return blockEntity.getModuleData(slotIndex, 0) > 0
                && blockEntity.getModuleData(slotIndex, 1) > 0 ? 1L : 0L;
    }

    /** Adds the loaded disc title and playback state to the machine overview.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return inherited progress and current disc status lines
     */
    @Override
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        List<Component> status = new java.util.ArrayList<>(
                super.getMachineOverviewStatus(stack, blockEntity, slotIndex));
        if (blockEntity == null || blockEntity.getLevel() == null
                || slotIndex < 0 || slotIndex >= blockEntity.getInventoryHandler().getSlots()) {
            return status;
        }

        ItemStack disc = blockEntity.getInventoryHandler().getStackInSlot(slotIndex);
        if (disc.isEmpty()) {
            status.add(Component.translatable("tooltip.praeteritum_futurum.module_status.jukebox_empty")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            String key = blockEntity.getModuleData(slotIndex, 0) > 0
                    ? "tooltip.praeteritum_futurum.module_status.jukebox_playing"
                    : "tooltip.praeteritum_futurum.module_status.jukebox_loaded";
            Component songTitle = JukeboxSong.fromStack(blockEntity.getLevel().registryAccess(), disc)
                    .map(song -> song.value().description())
                    .orElseGet(disc::getHoverName);
            status.add(Component.translatable(key, songTitle)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return status;
    }

    private static final String NBT_KEY = "JukeboxConfig";
    private static final String LOG_PREFIX = "[JUKEBOX]";
    private static final String REDSTONE_PULSE_STATE_KEY = "JukeboxRedstonePulse";
    private static final String LAST_SIGNAL_POWERED_KEY = "LastSignalPowered";
    private static final String PENDING_PULSES_KEY = "PendingPulses";
    private static final int MAX_PENDING_PULSES = 64;

    /**
     * Face priority order for playlist building.
     * UP first (vanilla-like), then horizontal sides, DOWN last.
     */
    private static final RelativeSide[] FACE_ORDER = {
            RelativeSide.UP,
            RelativeSide.FRONT, RelativeSide.BACK, RelativeSide.LEFT, RelativeSide.RIGHT,
            RelativeSide.DOWN
    };

    /**
     * Playback mode, selected via the configured direction button.
     */
    public enum JukeboxMode implements CyclingMode<JukeboxMode> {
        /** Keeps the adjacent direction unused for playback. */
        DISABLED("D", 0xFF555555),
        /** Plays discs in configured queue order. */
        QUEUE("Q", 0xFF3366CC),
        /** Plays queued discs in shuffled order. */
        SHUFFLE("S", 0xFF33CC66);

        private final String label;
        private final int color;

        /** Creates a playback mode with its button label and display color. */
        JukeboxMode(String label, int color) {
            this.label = label;
            this.color = color;
        }

        /** Returns the short label shown for this playback mode.
         *
         * @return mode label
         */
        public String getLabel() {
            return label;
        }

        /** Returns the display color assigned to this playback mode.
         *
         * @return packed ARGB color
         */
        public int getColor() {
            return color;
        }

        /** Advances to the next playback mode, wrapping from the last mode to the first. */
        @Override public JukeboxMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** Moves to the previous playback mode, wrapping from the first mode to the last. */
        @Override public JukeboxMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }

        /** Decodes a saved playback-mode ID, defaulting invalid values to disabled.
         *
         * @param id serialized mode ID
         * @return decoded mode, or {@link #DISABLED} when the ID is outside the enum range
         */
        public static JukeboxMode fromId(int id) {
            if (id < 0 || id >= values().length) return DISABLED;
            return values()[id];
        }
    }

    /* ==================================================================== */
    /* Constructor & base overrides                                          */
    /* ==================================================================== */

    /** Creates a Jukebox Module with the supplied item properties.
     *
     * @param properties item registration properties
     */
    public JukeboxModuleItem(Properties properties) {
        super(properties);
    }

    /** Lists signal modes supported for playlist loading and playback control.
     *
     * @return ignored, high, low, and pulse modes
     */
    @Override
    public RedstoneControlMode[] getRedstoneControlModes() {
        return new RedstoneControlMode[]{
                RedstoneControlMode.IGNORE,
                RedstoneControlMode.HIGH,
                RedstoneControlMode.LOW,
                RedstoneControlMode.PULSE
        };
    }

    /** Clears queued edge pulses when switching away from pulse control.
     *
     * @param stack installed module stack whose policy is changed
     * @param mode selected redstone control mode
     */
    @Override
    public void setRedstoneControlMode(ItemStack stack, RedstoneControlMode mode) {
        super.setRedstoneControlMode(stack, mode);
        if (mode != RedstoneControlMode.PULSE && getRedstoneControlMode(stack) == mode) {
            RedstonePulseTracker.clearPendingPulses(stack, REDSTONE_PULSE_STATE_KEY, PENDING_PULSES_KEY);
        }
    }

    /** Keeps an active song running and otherwise applies the selected signal or pending-pulse policy.
     *
     * @param stack installed module stack containing redstone state
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return whether the module may load or continue a playlist item
     */
    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return super.isRedstoneControlSatisfied(stack, blockEntity, slotIndex);
        }

        int signalStrength = getRedstoneControlSignal(stack, blockEntity, slotIndex);
        RedstoneControlMode controlMode = getRedstoneControlMode(stack);
        boolean pendingPulse = RedstonePulseTracker.update(stack, REDSTONE_PULSE_STATE_KEY,
                LAST_SIGNAL_POWERED_KEY, PENDING_PULSES_KEY, signalStrength,
                controlMode == RedstoneControlMode.PULSE, MAX_PENDING_PULSES);

        boolean playing = blockEntity.getModuleData(slotIndex, 0) > 0
                && blockEntity.getModuleData(slotIndex, 1) > 0;
        if (playing) return true;
        return controlMode == RedstoneControlMode.PULSE
                ? pendingPulse
                : controlMode.allowsSignal(signalStrength);
    }

    /** Describes the selected signal policy and pulse behavior in the configuration UI.
     *
     * @param stack installed module stack
     * @return redstone control tooltip lines
     */
    @Override
    public List<Component> getRedstoneControlTooltip(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(super.getRedstoneControlTooltip(stack));
        if (getRedstoneControlMode(stack) == RedstoneControlMode.PULSE && tooltip.size() > 2) {
            tooltip.set(2, Component.translatable("tooltip.praeteritum_futurum.jukebox.pulse_description")
                    .withStyle(ChatFormatting.GRAY));
        } else if (tooltip.size() > 2) {
            tooltip.set(2, Component.translatable("tooltip.praeteritum_futurum.jukebox.signal_description")
                    .withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }

    /** Omits transient pending pulse state from blueprint copies.
     *
     * @param stack module stack to serialize
     * @return persistent blueprint data without pending pulse state
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData != null) blueprintData.remove(REDSTONE_PULSE_STATE_KEY);
        return blueprintData;
    }


    /** Allows the Jukebox Module to link only to adjacent I/O Modules.
     *
     * @return supported adjacent module types
     */
    @Override
    public List<BaseModuleItem.AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(BaseModuleItem.AdjacentModuleType.IO);
    }

    /** Restricts the module's disc inventory slot to a single item and all other slots to zero capacity.
     *
     * @param be machine containing the module
     * @param moduleSlot module-grid slot containing the module
     * @param invSlot machine inventory slot being queried
     * @return slot limit for the requested inventory slot
     */
    @Override
    public int getInventorySlotLimit(MachineFrameworkBlockEntity be, int moduleSlot, int invSlot) {
        return (moduleSlot == invSlot) ? 1 : 0;
    }

    /**
     * Allows the player to interact with the disc slot in the machine UI.
     *
     * @return the mode that supports both inline and direct inventory interaction
     */
    @Override
    public IModuleInventoryAccess.InteractionMode getInventoryInteractionMode() {
        return IModuleInventoryAccess.InteractionMode.INLINE_AND_DIRECT;
    }

    /**
     * Returns true when the player is holding a music disc, so the UI can place
     * it directly instead of opening the config overlay.
     *
     * @param stack item being considered for the disc slot
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return whether the item is recognized as a music disc
     */
    @Override
    public boolean isItemValidForInventorySlot(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return isMusicDisc(stack);
    }

    /** Uses the center control as the module's real single-disc inventory slot.
     *
     * @return always {@code true}
     */
    @Override
    public boolean usesCenterSlot() {
        return true; // real disc slot
    }

    /**
     * Exposes the module slot with an innate filter — only music discs accepted.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param be machine containing the module
     * @param slotIndex module-grid slot exposed as an inventory
     * @param stack installed module stack
     * @param side side requesting the item handler
     * @return a filtered view of the module's single disc slot
     */
    @Override
    public @Nullable IItemHandlerModifiable getItemHandlerForSide(
            Level level, BlockPos pos, MachineFrameworkBlockEntity be,
            int slotIndex, ItemStack stack, Direction side) {

        return new FilteredSingleSlotItemHandler(be.getInventoryHandler(), slotIndex,
                candidate -> isItemValidForInventorySlot(candidate, be, slotIndex));
    }

    /** Returns the stable CustomData key that stores this module's playlist configuration. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Creates a flow indicator for the configured I/O direction when playlist routing is enabled.
     *
     * @param stack installed module stack with direction and playback mode
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return a single inward flow indicator when linked, or an empty list
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        GridDirection direction = getConfigDirection(stack);
        if (direction == null || getMode(stack) == JukeboxMode.DISABLED
                || blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
        if (adjacentSlot < 0
                || !blockEntity.getModuleHandler().getStackInSlot(adjacentSlot).is(ModItems.IO_MODULE.get())) {
            return List.of();
        }

        return List.of(new ModuleFlowIndicator(direction,
                ModuleFlowIndicator.FlowDirection.INTO_MODULE,
                ModuleFlowIndicator.Shape.DOUBLE_ARROW, getMode(stack).getColor()));
    }

    /* ==================================================================== */
    /* NBT configuration helpers — single direction + mode                   */
    /* ==================================================================== */

    /** Reads the configured adjacent grid direction, returning {@code null} for missing or invalid data. */
    @Nullable
    private GridDirection getConfigDirection(ItemStack stack) {
        CompoundTag cfg = getConfigTag(stack);
        if (cfg == null || !cfg.contains("Dir")) return null;
        int idx = cfg.getInt("Dir");
        if (idx < 0 || idx >= GridDirection.VALUES.length) return null;
        return GridDirection.VALUES[idx];
    }

    /** Saves or removes the configured adjacent grid direction in the module's CustomData.
     *
     * @param stack module stack whose playlist direction is updated
     * @param dir selected direction, or {@code null} to clear it
     */
    private void saveConfigDirection(ItemStack stack, @Nullable GridDirection dir) {
        CompoundTag cfg = getConfigTagOrCreate(stack);
        if (dir == null) {
            cfg.remove("Dir");
        } else {
            cfg.putInt("Dir", Arrays.asList(GridDirection.VALUES).indexOf(dir));
        }
        putConfigTag(stack, cfg);
    }

    /** Reads the configured playlist mode, defaulting missing data to disabled.
     *
     * @param stack module stack containing playlist configuration
     * @return configured mode or {@link JukeboxMode#DISABLED}
     */
    private JukeboxMode getMode(ItemStack stack) {
        CompoundTag cfg = getConfigTag(stack);
        if (cfg == null || !cfg.contains("Mode")) return JukeboxMode.DISABLED;
        return JukeboxMode.fromId(cfg.getInt("Mode"));
    }

    /** Saves the selected playlist mode in the module's CustomData.
     *
     * @param stack module stack whose mode is updated
     * @param mode mode to persist
     */
    private void saveMode(ItemStack stack, JukeboxMode mode) {
        CompoundTag cfg = getConfigTagOrCreate(stack);
        cfg.putInt("Mode", mode.ordinal());
        putConfigTag(stack, cfg);
    }

    /** Returns the nested playlist configuration tag, or {@code null} when it is absent. */
    @Nullable
    private CompoundTag getConfigTag(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return null;
        CompoundTag tag = cd.copyTag();
        if (!tag.contains(NBT_KEY)) return null;
        return tag.getCompound(NBT_KEY);
    }

    /** Returns the nested playlist configuration tag, creating it when needed.
     *
     * @param stack module stack whose configuration tag is accessed
     * @return mutable nested playlist configuration tag
     */
    private CompoundTag getConfigTagOrCreate(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = (cd != null) ? cd.copyTag() : new CompoundTag();
        if (!tag.contains(NBT_KEY)) {
            tag.put(NBT_KEY, new CompoundTag());
        }
        return tag.getCompound(NBT_KEY);
    }

    /** Writes the nested playlist configuration tag back to the module stack.
     *
     * @param stack module stack to update
     * @param cfg playlist configuration tag to store
     */
    private void putConfigTag(ItemStack stack, CompoundTag cfg) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = (cd != null) ? cd.copyTag() : new CompoundTag();
        tag.put(NBT_KEY, cfg);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Resolves the configured direction to an adjacent I/O module slot.
     *
     * @param stack module stack containing the selected direction
     * @param slotIndex module-grid slot containing this Jukebox Module
     * @param blockEntity machine whose grid layout determines adjacency
     * @return adjacent slot index, or {@code -1} when no direction is configured
     */
    private int getConfigIoSlotIndex(ItemStack stack, int slotIndex, MachineFrameworkBlockEntity blockEntity) {
        GridDirection dir = getConfigDirection(stack);
        return (dir != null) ? dir.getAdjacentSlotIndex(slotIndex, blockEntity.getGridLayout()) : -1;
    }

    /* ==================================================================== */
    /* Inline overlay system                                                 */
    /* ==================================================================== */

    /** Checks whether the module's inline overlay hides a target slot in the default machine grid.
     *
     * @param configuringSlotIndex grid slot containing the configured module
     * @param targetSlotIndex grid slot being tested
     * @return whether the target is an overlay-covered adjacent slot
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.MACHINE_FRAMEWORK);
    }

    /** Checks overlay slot visibility using a row count to select the machine grid layout.
     *
     * @param configuringSlotIndex grid slot containing the configured module
     * @param targetSlotIndex grid slot being tested
     * @param gridRows number of rows in the machine grid
     * @return whether the target is an overlay-covered adjacent slot
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, int gridRows) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.forRows(gridRows));
    }

    /** Checks whether the target is one of the direction-button positions for the given layout.
     *
     * @param configuringSlotIndex grid slot containing the configured module
     * @param targetSlotIndex grid slot being tested
     * @param gridLayout machine grid geometry
     * @return whether the target is an overlay-covered adjacent slot
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, MachineGridLayout gridLayout) {
        if (gridLayout == null || !gridLayout.containsSlot(configuringSlotIndex)
                || !gridLayout.containsSlot(targetSlotIndex)) return false;
        // Don't hide the center slot — the disc is a real item that should be interactable
        int row = gridLayout.rowOf(configuringSlotIndex);
        int col = gridLayout.columnOf(configuringSlotIndex);

        // Hide adjacent slots (direction buttons)
        if (row > 0 && targetSlotIndex == gridLayout.getAdjacentSlotIndex(configuringSlotIndex, GridDirection.UP)) return true;
        if (row < gridLayout.rows() - 1
                && targetSlotIndex == gridLayout.getAdjacentSlotIndex(configuringSlotIndex, GridDirection.DOWN)) return true;
        if (col > 0 && targetSlotIndex == configuringSlotIndex - 1) return true;
        if (col < gridLayout.columns() - 1 && targetSlotIndex == configuringSlotIndex + 1) return true;
        return row > 0 && col > 0
                && targetSlotIndex == gridLayout.getAdjacentSlotIndex(
                        gridLayout.getAdjacentSlotIndex(configuringSlotIndex, GridDirection.UP), GridDirection.LEFT);
    }


    /** Checks whether the pointer is over a direction control or the close button, excluding the disc slot.
     *
     * @param mx pointer X coordinate
     * @param my pointer Y coordinate
     * @param slotX module slot's left coordinate
     * @param slotY module slot's top coordinate
     * @return whether the pointer is inside the clickable overlay
     */
    @Override
    public boolean isInsideOverlay(double mx, double my, int slotX, int slotY) {
        // Direction buttons + close button — NOT the center slot (disc is a real item)
        boolean close = isWithinBounds(mx, my, slotX - 18, slotY - 18, 16, 16);
        return isAnyDirectionButtonAt(mx, my, slotX, slotY) || close;
    }

    /** Expands overlay hit detection slightly so tooltips remain stable around the control edges.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot's left coordinate
     * @param slotY module slot's top coordinate
     * @return whether the pointer is within the tooltip hit area
     */
    @Override
    public boolean isPointInOverlayForTooltip(double mouseX, double mouseY, int slotX, int slotY) {
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetY = -1; offsetY <= 1; offsetY++) {
                if (isPointInOverlay(mouseX + offsetX, mouseY + offsetY, slotX, slotY)) {
                    return true;
                }
            }
        }
        return false;
    }


    /* ==================================================================== */
    /* Direction config validation hooks                                     */
    /* ==================================================================== */

    /** Checks whether the given direction is configured and enabled for playlist loading.
     *
     * @param stack installed module stack
     * @param dir direction being queried
     * @return whether this direction is the active playlist connection
     */
    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection dir) {
        GridDirection cfgDir = getConfigDirection(stack);
        return cfgDir == dir && getMode(stack) != JukeboxMode.DISABLED;
    }

    /** Clears this module's direction configuration when the grid direction is reset.
     *
     * @param stack installed module stack to update
     * @param dir direction being reset
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    @Override
    public void resetDirection(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity be, int slotIndex) {
        clearDirectionConfiguration(stack, be, slotIndex);
    }

    /** Clears the playlist connection when its cycling mode is reset.
     *
     * @param stack installed module stack to update
     * @param dir direction whose mode is being reset
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity be, int slotIndex) {
        clearDirectionConfiguration(stack, be, slotIndex);
    }

    /** Removes the configured connection and resets its playlist position.
     *
     * @param stack installed module stack to update
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    private void clearDirectionConfiguration(ItemStack stack, MachineFrameworkBlockEntity be, int slotIndex) {
        saveConfigDirection(stack, null);
        saveMode(stack, JukeboxMode.DISABLED);
        resetPlaylistPosition(be, slotIndex);
    }

    /** Resets the saved playlist cursor to its first entry.
     *
     * @param be machine containing the module
     * @param slotIndex module-grid slot whose playlist cursor is reset
     */
    private void resetPlaylistPosition(MachineFrameworkBlockEntity be, int slotIndex) {
        be.setModuleData(slotIndex, 2, 0);
        be.setModuleData(slotIndex, 3, 0);
        be.setModuleData(slotIndex, 5, 0);
        be.setModuleObject(slotIndex + 100, null);
    }

    /* ==================================================================== */
    /* Module removal guard                                                  */
    /* ==================================================================== */

    /** Prevents removing the module while its current disc is actively playing.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param stack installed module stack
     * @return whether the module may be picked up
     */
    @Override
    public boolean mayPickupModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be, int slotIndex, ItemStack stack) {
        // Lock module while a song is actively playing
        return !(be.getModuleData(slotIndex, 0) > 0 && be.getModuleData(slotIndex, 1) > 0);
    }

    /* ==================================================================== */
    /* Click handling (client) & server sync                                 */
    /* ==================================================================== */

    /** Applies a direction-mode click using the configured forward or reverse cycle.
     *
     * @param stack installed module stack to update
     * @param direction adjacent grid direction selected
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param shiftHeld whether the reverse mode cycle was requested
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity be, int slotIndex, boolean shiftHeld) {
        applyDirectionMode(stack, direction, be, slotIndex, shiftHeld);
    }

    /** Selects or cycles the I/O connection and resets playlist progress when its mode changes.
     *
     * @param stack installed module stack to update
     * @param direction adjacent grid direction selected
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param shiftHeld whether to cycle backward or select shuffle mode
     */
    private void applyDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity be, int slotIndex, boolean shiftHeld) {
        if (!isAdjacentModuleAllowed(getAdjacentModuleType(be, slotIndex, direction))) return;

        GridDirection configuredDirection = getConfigDirection(stack);
        JukeboxMode currentMode = getMode(stack);
        if (configuredDirection == direction && currentMode != JukeboxMode.DISABLED) {
            JukeboxMode nextMode = shiftHeld ? currentMode.previous() : currentMode.next();
            if (nextMode == JukeboxMode.DISABLED) {
                clearDirectionConfiguration(stack, be, slotIndex);
            } else {
                saveMode(stack, nextMode);
                resetPlaylistPosition(be, slotIndex);
            }
            return;
        }

        saveConfigDirection(stack, direction);
        saveMode(stack, shiftHeld ? JukeboxMode.SHUFFLE : JukeboxMode.QUEUE);
        resetPlaylistPosition(be, slotIndex);
    }

    /** Handles client clicks on direction controls and synchronizes valid changes to the server.
     *
     * @param mx pointer X coordinate
     * @param my pointer Y coordinate
     * @param slotX module slot's left coordinate
     * @param slotY module slot's top coordinate
     * @param stack installed module stack
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param mc client instance used for player feedback and packet dispatch
     */
    @Override
    public void handleCustomClick(double mx, double my, int slotX, int slotY, ItemStack stack,
                                  MachineFrameworkBlockEntity be, int slotIndex,
                                  net.minecraft.client.Minecraft mc) {
        if (mc.player == null) return;

        // Auto-validate stale direction config
        validateAndSyncDirectionConfig(stack, be, slotIndex);

        GridDirection clicked = getClickedDirection(
                slotX, slotY, mx, my, slotIndex, be.getGridRows());
        if (clicked != null && isAdjacentModuleAllowed(getAdjacentModuleType(be, slotIndex, clicked))) {
            mc.player.playNotifySound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);

            applyDirectionMode(stack, clicked, be, slotIndex, isShiftHeld());
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket(
                            slotIndex, clicked, be.getBlockPos(), isShiftHeld()));
            return;
        }
    }

    /* ==================================================================== */
    /* Overlay rendering                                                     */
    /* ==================================================================== */

    /** Draws the playlist direction buttons, disc slot, progress bar, and close control.
     *
     * @param graphics GUI graphics context
     * @param slotX module slot's left coordinate
     * @param slotY module slot's top coordinate
     * @param stack installed module stack
     * @param be machine containing the module
     * @param font font used for labels and item decorations
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity be, net.minecraft.client.gui.Font font) {
        JukeboxMode mode = getMode(stack);
        GridDirection cfgDir = getConfigDirection(stack);
        int slotIndex = getOverlaySlotIndex();
        int cx = slotX + 8, cy = slotY + 8;
        int off = 18;

        // Direction buttons
        if (slotIndex >= 0) {
            if (hasAdjacentSlot(slotIndex, GridDirection.UP))
                drawButton(graphics, font, slotIndex, be, cx, slotY - (off - 8), GridDirection.UP, mode, cfgDir);
            if (hasAdjacentSlot(slotIndex, GridDirection.LEFT))
                drawButton(graphics, font, slotIndex, be, slotX - (off - 8), cy, GridDirection.LEFT, mode, cfgDir);
            if (hasAdjacentSlot(slotIndex, GridDirection.RIGHT))
                drawButton(graphics, font, slotIndex, be, slotX + 16 + (off - 8), cy, GridDirection.RIGHT, mode, cfgDir);
            if (hasAdjacentSlot(slotIndex, GridDirection.DOWN))
                drawButton(graphics, font, slotIndex, be, cx, slotY + 16 + (off - 8), GridDirection.DOWN, mode, cfgDir);
        }

        // Center slot — render the disc item and progress bar
        if (slotIndex >= 0) {
            ItemStack disc = be.getInventoryHandler().getStackInSlot(slotIndex);
            if (!disc.isEmpty()) {
                // Draw a gray background behind the disc
                graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0xFF888888);
                graphics.renderItem(disc, slotX, slotY);
                graphics.renderItemDecorations(font, disc, slotX, slotY);
                // Draw horizontal progress bar at the bottom if a song is playing
                float progress = getProgressPercent(stack, be, slotIndex);
                if (progress > 0.0F) {
                    int barWidth = (int) (progress * 14.0F);
                    graphics.fill(slotX + 1, slotY + 13, slotX + 15, slotY + 15, 0xFF222222);
                    graphics.fill(slotX + 1, slotY + 13, slotX + 1 + barWidth, slotY + 15, 0xFF33CC33);
                }
            }
        }

        drawCloseButton(graphics, font, slotX, slotY);
    }

    /** Describes the close control or the playlist mode available at the hovered direction.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot's left coordinate
     * @param slotY module slot's top coordinate
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return tooltip lines for the hovered control, or an empty list
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (isCloseButton(mouseX, mouseY, slotX, slotY)) {
            return List.of(Component.translatable("tooltip.praeteritum_futurum.close_configuration")
                    .withStyle(ChatFormatting.RED));
        }

        GridDirection direction = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (direction == null) return List.of();

        boolean compatible = isAdjacentModuleAllowed(getAdjacentModuleType(blockEntity, slotIndex, direction));
        if (!compatible) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                            gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.requires_adjacent_io_module")
                            .withStyle(ChatFormatting.RED)
            );
        }

        GridDirection configuredDirection = getConfigDirection(stack);
        boolean selected = configuredDirection == direction && getMode(stack) != JukeboxMode.DISABLED;
        JukeboxMode mode = selected ? getMode(stack) : JukeboxMode.QUEUE;
        String modeKey = "module.praeteritum_futurum.jukebox_module.mode." +
                mode.name().toLowerCase(java.util.Locale.ROOT);

        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("tooltip.praeteritum_futurum.grid_direction_io_connection",
                gridDirectionName(direction)).withStyle(ChatFormatting.AQUA));
        lines.add(tooltipValue("tooltip.praeteritum_futurum.label.playlist_mode",
                Component.translatable(modeKey), mode.getColor()));
        lines.add(Component.translatable(modeKey + ".description").withStyle(ChatFormatting.GRAY));
        lines.add(tooltipHint(selected ? "tooltip.praeteritum_futurum.jukebox.cycle_mode_hint"
                : "tooltip.praeteritum_futurum.jukebox.select_connection_hint"));
        return lines;
    }

    /** Draws one direction button using its connection availability and selected playlist mode.
     *
     * @param g GUI graphics context
     * @param font font used for the mode label
     * @param slotIndex module-grid slot containing this module
     * @param be machine containing the module
     * @param x button center X coordinate
     * @param y button center Y coordinate
     * @param dir adjacent grid direction represented by the button
     * @param mode current playlist mode
     * @param cfgDir configured playlist direction
     */
    private void drawButton(GuiGraphics g, net.minecraft.client.gui.Font font, int slotIndex,
                            MachineFrameworkBlockEntity be, int x, int y,
                            GridDirection dir, JukeboxMode mode, GridDirection cfgDir) {
        g.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888); // border

        boolean hasIo = isAdjacentModuleAllowed(getAdjacentModuleType(be, slotIndex, dir));
        boolean selected = cfgDir == dir && mode != JukeboxMode.DISABLED;

        if (hasIo) {
            if (selected) {
                g.fill(x - 7, y - 7, x + 7, y + 7, mode.getColor());
                g.drawCenteredString(font, mode.getLabel(), x, y - 4, 0xFFFFFF);
            } else {
                g.fill(x - 7, y - 7, x + 7, y + 7, JukeboxMode.DISABLED.getColor());
                g.drawCenteredString(font, JukeboxMode.DISABLED.getLabel(), x, y - 4, 0xFFAAAAAA);
            }
        } else {
            g.fill(x - 7, y - 7, x + 7, y + 7, 0xFF333333);
            g.drawCenteredString(font, JukeboxMode.DISABLED.getLabel(), x, y - 4, 0xFF555555);
        }
    }

    /* ==================================================================== */
    /* Music disc detection & playback                                       */
    /* ==================================================================== */

    /** Recognizes discs from the shared item tag or the jukebox-playable data component.
     *
     * @param stack candidate item stack
     * @return whether the stack represents a music disc
     */
    private static boolean isMusicDisc(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(ModTags.Items.MUSIC_DISCS)) return true;
        return stack.get(DataComponents.JUKEBOX_PLAYABLE) != null;
    }

    /** Resolves a disc's song duration, using three minutes when song data is unavailable.
     *
     * @param stack music disc stack
     * @param level world providing registry access
     * @return duration in game ticks
     */
    private static int getDiscDurationTicks(ItemStack stack, Level level) {
        Optional<Holder<JukeboxSong>> song = JukeboxSong.fromStack(level.registryAccess(), stack);
        if (song.isPresent()) {
            return (int) (song.get().value().lengthInSeconds() * 20);
        }
        return 180 * 20; // fallback: 3 minutes
    }

    /**
     * Plays the disc sound and shows the colorful song title subtitle.
     * The JukeboxSongPlayer is stored in the block entity as a generic module-owned object
     * so it persists across ticks and can be stopped when the disc is removed.
     * Registers a cleanup action so the song stops when the machine is destroyed.
     */
    private static void playDiscSong(Level level, BlockPos pos, ItemStack stack,
                                      MachineFrameworkBlockEntity be, int slotIndex) {
        Optional<Holder<JukeboxSong>> song = JukeboxSong.fromStack(level.registryAccess(), stack);
        song.ifPresent(holder -> {
            JukeboxSongPlayer player = be.getModuleObject(slotIndex, JukeboxSongPlayer.class);
            if (player == null) {
                player = new JukeboxSongPlayer(() -> {}, pos);
                be.setModuleObject(slotIndex, player);
            }
            // Register cleanup so the song stops when the machine is destroyed
            // Use a final reference so the lambda can capture it
            final JukeboxSongPlayer finalPlayer = player;
            final BlockPos finalPos = pos;
            final Level finalLevel = level;
            be.registerModuleCleanup(slotIndex, () -> {
                finalPlayer.stop(finalLevel, finalLevel.getBlockState(finalPos));
            });
            // Use play() to both play the sound AND show the colorful subtitle
            player.play(level, holder);
        });
    }

    /**
     * Stops the currently playing song for a module slot.
     * Call this when the disc is removed or the song finishes.
     */
    private static void stopDiscSong(Level level, MachineFrameworkBlockEntity be, int slotIndex) {
        JukeboxSongPlayer player = be.getModuleObject(slotIndex, JukeboxSongPlayer.class);
        if (player != null && level != null) {
            player.stop(level, be.getBlockState());
        }
        be.setModuleObject(slotIndex, (JukeboxSongPlayer) null);
    }

    /* ==================================================================== */
    /* Playlist position                                                     */
    /* ==================================================================== */

    /** A slot in an external inventory accessible via an OPEN IO face. */
    private static class PlaylistPosition {
        final BlockPos externalPos;
        final Direction accessSide;
        final int slotIndex;

        /** Captures the block, access face, and slot for one external playlist entry. */
        PlaylistPosition(BlockPos pos, Direction side, int slot) {
            this.externalPos = pos;
            this.accessSide = side;
            this.slotIndex = slot;
        }
    }

    /**
     * Builds the full playlist from all OPEN faces of the configured IO module.
     * Order: UP → FRONT → BACK → LEFT → RIGHT → DOWN, then slot 0 → 1 → 2...
     * Includes all slots (even empty ones) so the order is stable.
     */
    private List<PlaylistPosition> buildPlaylist(Level level, BlockPos pos,
            MachineFrameworkBlockEntity be, int slotIndex, ItemStack moduleStack) {

        List<PlaylistPosition> playlist = new ArrayList<>();
        int adjSlot = getConfigIoSlotIndex(moduleStack, slotIndex, be);
        if (adjSlot < 0) return playlist;

        ItemStack adjModule = be.getModuleHandler().getStackInSlot(adjSlot);
        if (!adjModule.is(ModItems.IO_MODULE.get())) return playlist;

        IoModuleItem ioModule = (IoModuleItem) adjModule.getItem();
        Map<RelativeSide, IoModuleItem.FaceMode> faces = ioModule.getFaceModes(adjModule);

        BlockState state = level.getBlockState(pos);
        Direction facing = state.hasProperty(MachineFrameworkBlock.FACING)
                ? state.getValue(MachineFrameworkBlock.FACING) : Direction.NORTH;

        for (RelativeSide face : FACE_ORDER) {
            if (faces.get(face) != IoModuleItem.FaceMode.OPEN) continue;

            Direction worldDir = face.toWorldDirection(facing);
            BlockPos extPos = pos.relative(worldDir);

            // Chunk load check
            if (level instanceof net.minecraft.server.level.ServerLevel sl
                    && !sl.shouldTickBlocksAt(extPos)) continue;

            IItemHandler inv = level.getCapability(
                    Capabilities.ItemHandler.BLOCK, extPos, worldDir.getOpposite());
            if (inv == null) continue;

            for (int i = 0; i < inv.getSlots(); i++) {
                playlist.add(new PlaylistPosition(extPos, worldDir.getOpposite(), i));
            }
        }

        return playlist;
    }

    /* ==================================================================== */
    /* Disc extract / return                                                 */
    /* ==================================================================== */

    /** Extract one disc from a playlist position into the module's inventory slot. */
    private boolean extractDisc(Level level, MachineFrameworkBlockEntity be,
                                int slotIndex, PlaylistPosition pos) {
        IItemHandler inv = level.getCapability(
                Capabilities.ItemHandler.BLOCK, pos.externalPos, pos.accessSide);
        if (inv == null) return false;

        ItemStack stack = inv.getStackInSlot(pos.slotIndex);
        if (stack.isEmpty() || !isMusicDisc(stack)) return false;

        ItemStack extracted = inv.extractItem(pos.slotIndex, 1, false);
        if (extracted.isEmpty()) return false;

        // Put disc in the module's inventory slot
        IItemHandlerModifiable handler = be.getInventoryHandler();
        if (!handler.getStackInSlot(slotIndex).isEmpty()) {
            // Slot occupied — put it back
            inv.insertItem(pos.slotIndex, extracted, false);
            return false;
        }
        handler.setStackInSlot(slotIndex, extracted.copyWithCount(1));
        return true;
    }

    /* ==================================================================== */
    /* Core tick logic                                                       */
    /* ==================================================================== */

    /** Processes playback, redstone gating, disc return, and automatic playlist loading on the server.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing this Jukebox Module
     * @param moduleStack installed module stack with playlist and redstone configuration
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be,
                                 int slotIndex, ItemStack moduleStack) {
        if (level.isClientSide()) return;

        JukeboxMode mode = getMode(moduleStack);
        RedstoneControlMode controlMode = getRedstoneControlMode(moduleStack);
        GridDirection cfgDir = getConfigDirection(moduleStack);
        boolean canAutoLoad = mode != JukeboxMode.DISABLED && cfgDir != null;

        IItemHandlerModifiable inv = be.getInventoryHandler();
        ItemStack disc = inv.getStackInSlot(slotIndex);

        int progress = be.getModuleData(slotIndex, 0);
        int total = be.getModuleData(slotIndex, 1);
        boolean isPlaying = progress > 0 && total > 0;
        int stalled = be.getModuleData(slotIndex, 4); // 1 = stalled, can't return disc

        // ---- CASE 1: Disc in slot ----
        if (!disc.isEmpty() && isMusicDisc(disc)) {
            // If stalled, try to un-stall by checking if chests have space
            if (stalled == 1 && canAutoLoad) {
                List<PlaylistPosition> playlist = buildPlaylist(level, pos, be, slotIndex, moduleStack);

                // If no inventories are connected yet, keep stalled
                if (playlist.isEmpty()) {
                    return;
                }

                // Try to return the disc to any available slot in any connected inventory
                ItemStack remainder = returnDiscToAnyInventory(level, playlist, disc);
                if (remainder.isEmpty()) {
                    // Successfully returned — clear stall and slot.
                    // Do NOT load the next disc here: the disc was just inserted into an arbitrary
                    // slot in the inventory, and calling loadNextDisc on the same tick would
                    // immediately re-extract it (since loadNextDisc scans from the current
                    // playlist position, which may point to the slot we just filled).
                    // Instead, let the next tick's CASE 2 (no disc in slot) autoload handle
                    // finding the next disc naturally, with a fresh playlist build.
                    inv.setStackInSlot(slotIndex, ItemStack.EMPTY);
                    be.setModuleData(slotIndex, 4, 0); // clear stalled

                    if (Config.isDebugLoggingEnabled()) {
                        PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " UNSTALL SUCCESS: disc returned, waiting for next tick to load");
                    }
                    return;
                }
                // Still stalled — don't do anything this tick.
                return;
            }

            if (!isPlaying) {
                if (controlMode == RedstoneControlMode.PULSE
                        && !RedstonePulseTracker.consumePendingPulse(moduleStack, REDSTONE_PULSE_STATE_KEY,
                        PENDING_PULSES_KEY)) {
                    return;
                }

                // Start playing
                int duration = getDiscDurationTicks(disc, level);
                be.setModuleData(slotIndex, 0, duration);
                be.setModuleData(slotIndex, 1, duration);
                if (Config.isDebugLoggingEnabled()) {
                    PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG START: disc={}, duration={} ticks", disc.getItem(), duration);
                }
                playDiscSong(level, pos, disc, be, slotIndex);
            } else {
                // Tick down
                progress--;
                be.setModuleData(slotIndex, 0, progress);

                if (progress <= 0) {
                    // Song finished — stop the song player and clear progress
                    be.setModuleData(slotIndex, 0, 0);
                    be.setModuleData(slotIndex, 1, 0);
                    stopDiscSong(level, be, slotIndex);

                    if (Config.isDebugLoggingEnabled()) {
                        PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG FINISH: disc={}, canAutoLoad={}", disc.getItem(), canAutoLoad);
                    }

                    if (!canAutoLoad) return; // leave disc in slot for manual handling

                    // Build playlist to find where this disc came from
                    List<PlaylistPosition> playlist = buildPlaylist(level, pos, be, slotIndex, moduleStack);
                    int playlistPos = be.getModuleData(slotIndex, 2);

                    // Extract the disc from the module slot into a local variable
                    // so the slot is empty before we try to return or load
                    ItemStack finishedDisc = inv.getStackInSlot(slotIndex);
                    inv.setStackInSlot(slotIndex, ItemStack.EMPTY);

                    // If no inventories are connected, hold the disc in the module slot
                    if (!finishedDisc.isEmpty() && playlist.isEmpty()) {
                        inv.setStackInSlot(slotIndex, finishedDisc);
                        be.setModuleData(slotIndex, 4, 1); // set stalled — will retry when inventories appear
                        if (Config.isDebugLoggingEnabled()) {
                            PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG FINISH: no inventories, STALLED disc={}", finishedDisc.getItem());
                        }
                        return;
                    }

                    // Try to return the finished disc to its original position first
                    if (!finishedDisc.isEmpty() && !playlist.isEmpty()) {
                        // Try the original playlist position — if the slot is empty or has the
                        // same disc, return it. If it has a different disc, the chest now holds
                        // new content, so we stall instead of overwriting.
                        ItemStack remainder = returnDiscToOriginalPosition(level, playlist, playlistPos, finishedDisc);
                        if (Config.isDebugLoggingEnabled()) {
                            PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG FINISH: playlistSize={}, playlistPos={}, remainder={}, disc={}",
                                    playlist.size(), playlistPos, remainder.isEmpty() ? "none" : remainder.getItem(), finishedDisc.getItem());
                        }
                        if (!remainder.isEmpty()) {
                            // Original position unavailable — stall with the disc in the slot
                            inv.setStackInSlot(slotIndex, remainder);
                            be.setModuleData(slotIndex, 4, 1); // set stalled
                            if (Config.isDebugLoggingEnabled()) {
                                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG FINISH: original pos unavailable, STALLED");
                            }
                            return;
                        }
                    }

                    // Advance position to the next slot in the playlist
                    if (!playlist.isEmpty()) {
                        // If this is the only disc in any connected inventory, replay it
                        if (playlist.size() == 1) {
                            if (Config.isDebugLoggingEnabled()) {
                                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG FINISH: only disc in inventory, REPLAY");
                            }
                            // Keep playlistPos at 0 — the disc is back in the inventory,
                            // so the next tick's CASE 2 (no disc in slot) will autoload it again
                            be.setModuleData(slotIndex, 2, 0);
                            be.setModuleData(slotIndex, 3, 1);
                        } else {
                            int nextPos = playlistPos + 1;
                            if (nextPos >= playlist.size()) nextPos = 0; // loop back to start
                            be.setModuleData(slotIndex, 2, nextPos);
                            be.setModuleData(slotIndex, 3, playlist.size());

                            if (Config.isDebugLoggingEnabled()) {
                                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " SONG FINISH: disc returned, nextPos={}/{}", nextPos, playlist.size());
                            }
                            // Load the next disc only when redstone allows the playlist to continue.
                            int signalStrength = getRedstoneControlSignal(moduleStack, be, slotIndex);
                            if (controlMode != RedstoneControlMode.PULSE
                                    && controlMode.allowsSignal(signalStrength)) {
                                loadNextDisc(level, be, slotIndex, playlist, nextPos, mode == JukeboxMode.SHUFFLE);
                            }
                        }
                    }
                }
            }
        }
        // ---- CASE 2: No disc in slot ----
        else {
            // Clear playing state if disc was removed
            if (isPlaying) {
                be.setModuleData(slotIndex, 0, 0);
                be.setModuleData(slotIndex, 1, 0);
                // Stop the song when disc is removed
                stopDiscSong(level, be, slotIndex);
                if (Config.isDebugLoggingEnabled()) {
                    PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " DISC REMOVED: song stopped");
                }
            }

            // Clear stalled state when slot is empty
            if (stalled == 1) {
                be.setModuleData(slotIndex, 4, 0);
                if (Config.isDebugLoggingEnabled()) {
                    PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " STALL CLEARED: slot emptied");
                }
            }

            if (!canAutoLoad) return;

            // Autoload next disc
            int playlistPos = be.getModuleData(slotIndex, 2);
            List<PlaylistPosition> playlist = buildPlaylist(level, pos, be, slotIndex, moduleStack);
            if (playlist.isEmpty()) return;

            if (playlistPos >= playlist.size()) {
                playlistPos = 0;
                be.setModuleData(slotIndex, 2, 0);
            }
            be.setModuleData(slotIndex, 3, playlist.size());

            loadNextDisc(level, be, slotIndex, playlist, playlistPos, mode == JukeboxMode.SHUFFLE);
        }
    }

    /**
     * Tries to return a disc to the original playlist position first.
     * If the original slot is empty, returns the disc there.
     * If the original slot holds the same disc (exact match), returns it there.
     * If the original slot holds a different disc, the chest now has new content — stall instead.
     * If the inventory is gone (chest removed), returns the disc as remainder.
     * Returns the remainder (the disc if it couldn't be placed in the original inventory).
     */
    private ItemStack returnDiscToOriginalPosition(Level level, List<PlaylistPosition> playlist, int originalPos, ItemStack disc) {
        if (originalPos < 0 || originalPos >= playlist.size()) {
            if (Config.isDebugLoggingEnabled()) {
                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " RETURN ORIGINAL: pos {} out of bounds [0, {})", originalPos, playlist.size());
            }
            return disc; // invalid position, can't return
        }

        PlaylistPosition orig = playlist.get(originalPos);

        IItemHandler inv = level.getCapability(
                Capabilities.ItemHandler.BLOCK, orig.externalPos, orig.accessSide);
        if (inv == null) {
            if (Config.isDebugLoggingEnabled()) {
                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " RETURN ORIGINAL: inventory null at {}", orig.externalPos);
            }
            return disc; // inventory gone, can't return
        }

        // Check what's in the original slot
        ItemStack slotContent = inv.getStackInSlot(orig.slotIndex);
        if (slotContent.isEmpty()) {
            // Slot is empty — return the disc
            ItemStack remainder = inv.insertItem(orig.slotIndex, disc, false);
            if (Config.isDebugLoggingEnabled()) {
                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " RETURN ORIGINAL: success at empty slot {}", orig.slotIndex);
            }
            return remainder;
        }

        // Slot has something — if it's the same disc type, it's fine (shouldn't happen normally,
        // but handles edge cases like chunk reload). If it's a different disc, the chest now
        // holds new content — we should stall instead of overwriting.
        if (ItemStack.isSameItemSameComponents(slotContent, disc)) {
            // Same disc — this shouldn't normally happen since we extracted it, but handle gracefully
            if (Config.isDebugLoggingEnabled()) {
                PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " RETURN ORIGINAL: slot {} already has same disc", orig.slotIndex);
            }
            return ItemStack.EMPTY; // disc is already there, nothing to do
        }

        // Different disc in the slot — the chest now has new content, stall instead
        if (Config.isDebugLoggingEnabled()) {
            PraeteritumFuturumMod.LOGGER.info(LOG_PREFIX + " RETURN ORIGINAL: slot {} has different disc {}, stalling", orig.slotIndex, slotContent.getItem());
        }
        return disc; // can't return, chest has new content
    }

    /**
     * Tries to return a disc to any available slot in any connected inventory.
     * Returns the remainder (the disc if it couldn't be placed anywhere).
     */
    private ItemStack returnDiscToAnyInventory(Level level, List<PlaylistPosition> playlist, ItemStack disc) {
        ItemStack remainder = disc;
        for (PlaylistPosition p : playlist) {
            IItemHandler inv = level.getCapability(
                    Capabilities.ItemHandler.BLOCK, p.externalPos, p.accessSide);
            if (inv == null) continue;
            for (int i = 0; i < inv.getSlots(); i++) {
                remainder = inv.insertItem(i, remainder, false);
                if (remainder.isEmpty()) return remainder;
            }
        }
        return remainder;
    }

    /**
     * Finds and loads the next disc from the playlist.
     * QUEUE: sequential from startPos. SHUFFLE: random order, no repeats until all played.
     * Shuffle state is stored in moduleData channels:
     * - Channel 2: current playlist position (for QUEUE) or current shuffle index (for SHUFFLE)
     * - Channel 3: playlist size
     * - Channel 5: shuffle cycle flag (1 = in middle of a shuffle cycle; 0 = need to reshuffle)
     */
    private void loadNextDisc(Level level, MachineFrameworkBlockEntity be, int slotIndex,
                              List<PlaylistPosition> playlist, int startPos, boolean shuffle) {
        if (playlist.isEmpty()) return;

        if (shuffle) {
            loadNextDiscShuffle(level, be, slotIndex, playlist);
        } else {
            loadNextDiscQueue(level, be, slotIndex, playlist, startPos);
        }
    }

    /** QUEUE mode: sequential search from startPos, wrapping around. */
    private void loadNextDiscQueue(Level level, MachineFrameworkBlockEntity be, int slotIndex,
                                    List<PlaylistPosition> playlist, int startPos) {
        for (int i = 0; i < playlist.size(); i++) {
            int idx = (startPos + i) % playlist.size();
            if (extractDisc(level, be, slotIndex, playlist.get(idx))) {
                be.setModuleData(slotIndex, 2, idx);
                return;
            }
        }
    }

    /** SHUFFLE mode: random order, no repeats until all positions have been tried. */
    private void loadNextDiscShuffle(Level level, MachineFrameworkBlockEntity be, int slotIndex,
                                      List<PlaylistPosition> playlist) {
        int shuffleCycle = be.getModuleData(slotIndex, 5); // 1 = in cycle, 0 = need reshuffle

        // Get or create the shuffle order list stored in NBT
        List<Integer> shuffleOrder = getShuffleOrder(be, slotIndex);

        // If we need a new shuffle order, generate one
        if (shuffleCycle == 0 || shuffleOrder.isEmpty()) {
            shuffleOrder = new ArrayList<>();
            for (int i = 0; i < playlist.size(); i++) {
                shuffleOrder.add(i);
            }
            Collections.shuffle(shuffleOrder, new Random());
            saveShuffleOrder(be, slotIndex, shuffleOrder);
            be.setModuleData(slotIndex, 5, 1); // mark as in cycle
        }

        // Get the current index within the shuffle order
        int shuffleIdx = be.getModuleData(slotIndex, 2); // reuse channel 2 as shuffle order index

        // Try each position in the shuffle order
        for (int i = shuffleIdx; i < shuffleOrder.size(); i++) {
            int playlistPos = shuffleOrder.get(i);
            if (extractDisc(level, be, slotIndex, playlist.get(playlistPos))) {
                // Save progress within the shuffle order
                be.setModuleData(slotIndex, 2, i + 1); // next time, start from next index
                return;
            }
        }

        // All positions in this shuffle cycle have been tried — reshuffle and start over
        shuffleOrder = new ArrayList<>();
        for (int i = 0; i < playlist.size(); i++) {
            shuffleOrder.add(i);
        }
        Collections.shuffle(shuffleOrder, new Random());
        saveShuffleOrder(be, slotIndex, shuffleOrder);
        be.setModuleData(slotIndex, 2, 0); // reset shuffle order index
        be.setModuleData(slotIndex, 5, 1);

        // Try again with the new shuffle order
        for (int i = 0; i < shuffleOrder.size(); i++) {
            int playlistPos = shuffleOrder.get(i);
            if (extractDisc(level, be, slotIndex, playlist.get(playlistPos))) {
                be.setModuleData(slotIndex, 2, i + 1);
                return;
            }
        }
        // No disc found at all — module stays idle
    }

    /** Get the shuffle order list from module object storage. */
    private List<Integer> getShuffleOrder(MachineFrameworkBlockEntity be, int slotIndex) {
        Object storedOrder = be.getModuleObject(slotIndex + 100, List.class); // offset to avoid conflict with JukeboxSongPlayer
        if (!(storedOrder instanceof List<?> values)) return new ArrayList<>();

        List<Integer> order = new ArrayList<>(values.size());
        for (Object value : values) {
            if (!(value instanceof Integer index)) return new ArrayList<>();
            order.add(index);
        }
        return order;
    }

    /** Save the shuffle order list to module object storage. */
    private void saveShuffleOrder(MachineFrameworkBlockEntity be, int slotIndex, List<Integer> order) {
        be.setModuleObject(slotIndex + 100, order); // offset to avoid conflict with JukeboxSongPlayer
    }

    /** Converts remaining playback ticks into the elapsed fraction used by the progress overlay.
     *
     * @param stack installed module stack
     * @param be machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @return elapsed playback fraction from zero to one
     */
    @Override
    public float getProgressPercent(ItemStack stack, MachineFrameworkBlockEntity be, int slotIndex) {
        int progress = be.getModuleData(slotIndex, 0);
        int total = be.getModuleData(slotIndex, 1);
        if (total <= 0) return 0.0F;
        return 1.0F - ((float) progress / total);
    }

    /** Returns the vanilla comparator value for the disc loaded in this module.
     *
     * @param level world providing song registry data
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     * @param moduleStack installed module stack
     * @return current song comparator value, or zero when no valid song is available
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (level == null || blockEntity == null || slotIndex < 0
                || slotIndex >= blockEntity.getInventoryHandler().getSlots()) return 0;
        ItemStack disc = blockEntity.getInventoryHandler().getStackInSlot(slotIndex);
        return JukeboxSong.fromStack(level.registryAccess(), disc)
                .map(song -> song.value().comparatorOutput())
                .orElse(0);
    }

    /**
     * Hides the disc item in the machine screen so the overlay can fully cover the slot.
     */
    @Override
    public boolean hidesSlotItemInMachineScreen(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        // Hide the disc when there's a disc in the slot so the overlay covers it
        return !blockEntity.getInventoryHandler().getStackInSlot(slotIndex).isEmpty();
    }

    /**
     * Renders the module overlay in the machine screen.
     * Hides the disc item with a solid background, then draws the overlay texture.
     * The progress bar is drawn separately with the module status indicators.
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        // Solid fill to fully hide the disc item underneath
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xFF444444);
        // Render the overlay texture on top of the solid background
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/jukebox_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16, 16, 16
        );
    }

    /** Draws the active song's elapsed progress bar along the bottom of the module slot when progress is positive.
     *
     * @param graphics screen graphics
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Jukebox Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     */
    @Override
    public void renderModuleStatusOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                          MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        float progress = getProgressPercent(stack, blockEntity, slotIndex);
        // Draw horizontal progress bar (left to right) at the bottom of the slot
        if (progress > 0.0F) {
            int barWidth = (int) (progress * 14.0F);
            graphics.fill(slotX + 1, slotY + 13, slotX + 15, slotY + 15, 0xFF222222);
            graphics.fill(slotX + 1, slotY + 13, slotX + 1 + barWidth, slotY + 15, 0xFF33CC33);
        }
    }
}
