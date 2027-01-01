package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.authlib.GameProfile;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.CyclingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.RedstonePulseTracker;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.SuspiciousEffectHolder;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ejects items from adjacent Inventory Modules toward configured I/O faces.
 * <p>
 * Inventory neighbors cycle through DISABLED, DISPENSE, DROP, and CATCH; I/O neighbors cycle through
 * DISABLED and ENABLED. DISPENSE delegates to registered dispenser behavior, with explicit interactions
 * for animal containers and suspicious-stew-effect items on adult brown Mooshrooms. DROP spawns items
 * directly. CATCH routes eligible returns into an Inventory Module and buffers accepted overflow on this
 * module until the destination can receive it; rejected items and overflow beyond the buffer stay in the world.
 * Boundary Observers can detect when this catch buffer becomes occupied or empties.
 */
public class EjectionModuleItem extends LogisticsModuleItem
        implements IModuleAnalogOutput, IModuleObserverOutput, IModuleRedstoneControl {
    /** Returns configured direction lines for the Ejection Module overview.
     *
     * @param stack installed Ejection Module stack
     * @return configured direction summary
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Adds the persistent catch-buffer item count when machine context is available.
     *
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return direction lines and the buffered catch count when it can be read
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        List<Component> tooltip = new ArrayList<>(getMachineOverviewTooltip(stack));
        if (blockEntity == null || blockEntity.getLevel() == null) return tooltip;
        int queuedItems = getQueuedCatchItemCount(stack, blockEntity.getLevel().registryAccess());
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.module_status.queued_items",
                queuedItems).withStyle(net.minecraft.ChatFormatting.GRAY));
        return tooltip;
    }

    private static final String NBT_KEY = "EjectionModes";
    private static final String CATCH_BUFFER_KEY = "EjectionCatchBuffer";
    private static final int CATCH_BUFFER_SIZE = 27;
    private static final String REDSTONE_PULSE_STATE_KEY = "EjectionRedstonePulse";
    private static final String LAST_SIGNAL_POWERED_KEY = "LastSignalPowered";
    private static final String PENDING_PULSES_KEY = "PendingPulses";
    private static final int MAX_PENDING_PULSES = 64;
    private static final GameProfile EJECTION_FAKE_PLAYER_PROFILE = new GameProfile(
            UUID.nameUUIDFromBytes("praeteritum_futurum:ejection".getBytes(StandardCharsets.UTF_8)),
            "[Praeteritum Futurum]"
    );

    /**
     * Mode for directions adjacent to an Inventory module.
     */
    public enum InventoryMode implements CyclingMode<InventoryMode> {
        /** Do not eject or collect items through this adjacent inventory. */
        DISABLED("D", 0xFF555555),  // Disabled (Dark Gray)
        /** Use dispenser behavior to process items from this inventory. */
        DISPENSE("S", 0xFF33CC33),  // Dispense with smart behavior (Green)
        /** Drop items from this inventory into the world. */
        DROP("R", 0xFFCC3333),      // Drop as entity (Red)
        /** Receive eligible items returned by dispenser behavior. */
        CATCH("C", 0xFFCC9933);     // Catch returned items (Orange)

        private final String labelChar;
        private final int color;

        /** Creates a link mode with its button label and overlay color.
         *
         * @param labelChar compact mode label
         * @param color packed color used by the overlay
         */
        InventoryMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label displayed for this mode.
         *
         * @return the mode label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the overlay color assigned to this mode.
         *
         * @return ARGB color value
         */
        public int getColor() {
            return color;
        }

        /** Resolves a saved ordinal, defaulting to {@link #DISABLED} when it is invalid.
         *
         * @param id saved mode ordinal
         * @return the matching mode or {@link #DISABLED}
         */
        public static InventoryMode fromId(int id) {
            for (InventoryMode mode : values()) {
                if (mode.ordinal() == id) return mode;
            }
            return DISABLED;
        }

        /** {@inheritDoc} */
        @Override public InventoryMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** {@inheritDoc} */
        @Override public InventoryMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }
    }

    /**
     * Mode for directions adjacent to an IO module.
     */
    public enum IoMode implements CyclingMode<IoMode> {
        /** Do not use this I/O Module as a control-signal source or ejection route. */
        DISABLED("D", 0xFF555555),  // Disabled (Dark Gray)
        /** Enable this I/O Module for ejection and redstone-control routing. */
        ENABLED("E", 0xFF3366CC);   // Enabled (Blue)

        private final String labelChar;
        private final int color;

        /** Creates an I/O link mode with its button label and overlay color.
         *
         * @param labelChar compact mode label
         * @param color packed color used by the overlay
         */
        IoMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label displayed for this mode.
         *
         * @return the mode label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the overlay color assigned to this mode.
         *
         * @return ARGB color value
         */
        public int getColor() {
            return color;
        }

        /** Resolves a saved ordinal, defaulting to {@link #DISABLED} when it is invalid.
         *
         * @param id saved mode ordinal
         * @return the matching mode or {@link #DISABLED}
         */
        public static IoMode fromId(int id) {
            for (IoMode mode : values()) {
                if (mode.ordinal() == id) return mode;
            }
            return DISABLED;
        }

        /** {@inheritDoc} */
        @Override public IoMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** {@inheritDoc} */
        @Override public IoMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }
    }

    /** Creates the Ejection Module item.
     *
     * @param properties item properties supplied by registration
     */
    public EjectionModuleItem(Properties properties) {
        super(properties);
    }

    /** Reports fullness across adjacent Inventory Modules configured for dispensing or dropping.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Ejection Module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Ejection Module stack
     * @return comparator fullness signal for its configured item sources
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return 0;
        List<Integer> sourceSlots = new ArrayList<>();
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            InventoryMode mode = getInventoryMode(moduleStack, direction);
            if (adjacentSlot >= 0 && (mode == InventoryMode.DISPENSE || mode == InventoryMode.DROP)
                    && blockEntity.hasInventoryModule(adjacentSlot)) {
                sourceSlots.add(adjacentSlot);
            }
        }
        return IModuleAnalogOutput.getItemHandlerSignal(blockEntity.getInventoryHandler(), sourceSlots);
    }

    /** Signals whether the persistent catch buffer is occupied for boundary Observer checks.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Ejection Module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Ejection Module stack
     * @return one when queued returns exist, otherwise zero
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getQueuedCatchItemCount(moduleStack, level.registryAccess()) > 0 ? 1L : 0L;
    }


    /** Displays pending pulses in pulse mode and the current signal policy otherwise.
     *
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the redstone indicator is active
     */
    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        RedstoneControlMode mode = getRedstoneControlMode(stack);
        if (mode == RedstoneControlMode.PULSE) {
            return RedstonePulseTracker.getPendingPulses(stack, REDSTONE_PULSE_STATE_KEY,
                    PENDING_PULSES_KEY) > 0;
        }
        return mode.allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
    }

    /** Adds a pulse-specific explanation when the Ejection Module uses pulse control.
     *
     * @param stack installed Ejection Module stack
     * @return pulse guidance or the inherited redstone-control tooltip
     */
    @Override
    public List<Component> getRedstoneControlTooltip(ItemStack stack) {
        if (getRedstoneControlMode(stack) != RedstoneControlMode.PULSE) {
            return super.getRedstoneControlTooltip(stack);
        }
        return List.of(
                Component.translatable("tooltip.praeteritum_futurum.redstone_control.title")
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("module.praeteritum_futurum.ejection_module.pulse_mode")
                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("tooltip.praeteritum_futurum.ejection_module.pulse_description")
                        .withStyle(ChatFormatting.GRAY),
                Component.translatable("tooltip.praeteritum_futurum.redstone_control.source_hint")
                        .withStyle(ChatFormatting.GRAY)
        );
    }

    /** Returns the redstone policies supported by the Ejection Module.
     *
     * @return ignore, high, low, and pulse modes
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

    /** Excludes the transient catch buffer from copied Blueprint settings.
     *
     * @param stack Ejection Module stack being serialized
     * @return Blueprint data without queued return items, or {@code null} when no data exists
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData != null) blueprintData.remove(CATCH_BUFFER_KEY);
        return blueprintData;
    }

    /** Clears queued redstone pulses when switching to a non-pulse control mode.
     *
     * @param stack installed Ejection Module stack to update
     * @param mode selected redstone-control policy
     */
    @Override
    public void setRedstoneControlMode(ItemStack stack, RedstoneControlMode mode) {
        super.setRedstoneControlMode(stack, mode);
        if (mode != RedstoneControlMode.PULSE && getRedstoneControlMode(stack) == mode) {
            RedstonePulseTracker.clearPendingPulses(stack, REDSTONE_PULSE_STATE_KEY, PENDING_PULSES_KEY);
        }
    }

    /** Allows pending catch-buffer delivery to bypass redstone, otherwise evaluates configured control.
     *
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the module may perform its current processing pass
     */
    @Override
    public boolean isRedstoneControlSatisfied(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                              int slotIndex) {
        Level level = blockEntity.getLevel();
        if (level != null && isCatchBufferPassThisTick(level, blockEntity, slotIndex)) return true;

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

    /** Draws the Ejection Module overlay texture in its module slot.
     *
     * @param graphics machine configuration graphics
     * @param slot module-grid slot view
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/ejection_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
    }

    /** Tests the center, close, and directional controls handled by the inline overlay.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @return whether the pointer is over an interactive overlay element
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        boolean center = isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16);
        boolean close = isWithinBounds(mouseX, mouseY, slotX - 18, slotY - 18, 16, 16);
        return center || isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY) || close;
    }


    /** Declares that this module edits settings through an inline overlay rather than a separate screen.
     *
     * @return always {@code true}
     */
    @Override
    public boolean opensInlineOverlay() {
        return true;
    }

    /** Lists adjacent module families used by Ejection routing and control.
     *
     * @return Inventory and I/O module types
     */
    @Override
    public java.util.List<BaseModuleItem.AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return java.util.List.of(
                BaseModuleItem.AdjacentModuleType.INVENTORY,
                BaseModuleItem.AdjacentModuleType.IO
        );
    }

    /** Leaves configuration to the client-side inline overlay.
     *
     * @param player server player requesting configuration
     * @param moduleStack installed Ejection Module stack
     * @param slotIndex module-grid slot containing this module
     * @param blockPos machine position
     */
    @Override
    public void openConfiguration(net.minecraft.server.level.ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos) {
        // Client-side overlay handled via screen state
    }

    /** Reports whether either the inventory mode or I/O mode is enabled for this direction.
     *
     * @param stack installed Ejection Module stack
     * @param dir adjacent module-grid direction
     * @return whether either saved mode is enabled
     */
    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection dir) {
        return getInventoryMode(stack, dir) != InventoryMode.DISABLED || getIoMode(stack, dir) != IoMode.DISABLED;
    }

    /** Builds link and processing indicators for valid I/O routes and adjacent inventory modes.
     *
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return flow and effect-link indicators for currently usable routes
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        List<IoEjectionRoute> ioRoutes = findAdjacentIoRoutes(stack, blockEntity, slotIndex);

        boolean hasEjectSource = false;
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0 || !blockEntity.hasInventoryModule(adjacentSlot)) {
                continue;
            }
            InventoryMode mode = getInventoryMode(stack, direction);
            if (mode == InventoryMode.DISPENSE || mode == InventoryMode.DROP) {
                hasEjectSource = true;
                break;
            }
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (IoEjectionRoute route : ioRoutes) {
            indicators.add(new ModuleFlowIndicator(route.gridDirection(),
                    ModuleFlowIndicator.FlowDirection.NONE,
                    ModuleFlowIndicator.Shape.EFFECT_LINK, 0xFF3366CC));
        }
        int dispenseCount = 0;
        int dropCount = 0;
        int catchCount = 0;
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0 || !blockEntity.hasInventoryModule(adjacentSlot)) {
                continue;
            }

            InventoryMode mode = getInventoryMode(stack, direction);
            if (mode == InventoryMode.DISPENSE && dispenseCount++ < getMaxDispenseSlots()) {
                indicators.add(new ModuleFlowIndicator(direction,
                        ModuleFlowIndicator.FlowDirection.INTO_MODULE,
                        ModuleFlowIndicator.Shape.ARROW, mode.getColor()));
            } else if (mode == InventoryMode.DROP && dropCount++ < getMaxDropSlots()) {
                indicators.add(new ModuleFlowIndicator(direction,
                        ModuleFlowIndicator.FlowDirection.INTO_MODULE,
                        ModuleFlowIndicator.Shape.ARROW, mode.getColor()));
            } else if (mode == InventoryMode.CATCH && hasEjectSource && catchCount++ < getMaxCatchSlots()) {
                indicators.add(new ModuleFlowIndicator(direction,
                        ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE,
                        ModuleFlowIndicator.Shape.ARROW, mode.getColor()));
            }
        }
        return indicators;
    }

    /** Resets both inventory and I/O routing modes for the selected direction.
     *
     * @param stack installed Ejection Module stack to update
     * @param dir adjacent module-grid direction
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    @Override
    public void resetDirection(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        clearDirectionModes(stack, dir);
    }

    /** Resets both mode types when the base module clears a direction configuration.
     *
     * @param stack installed Ejection Module stack to update
     * @param dir adjacent module-grid direction
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        clearDirectionModes(stack, dir);
    }

    /** Disables both inventory and I/O settings for one adjacent direction.
     *
     * @param stack installed Ejection Module stack to update
     * @param dir adjacent module-grid direction
     */
    private void clearDirectionModes(ItemStack stack, GridDirection dir) {
        setInventoryMode(stack, dir, InventoryMode.DISABLED);
        setIoMode(stack, dir, IoMode.DISABLED);
    }

    /** Cycles the adjacent module's mode and sends the selected direction change to the server.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param minecraft active client instance
     */
    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex, net.minecraft.client.Minecraft minecraft) {
        // Validate config — auto-disable directions that are no longer valid
        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);

        GridDirection clickedDir = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (clickedDir != null) {
            if (minecraft.player != null) {
                minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
            }

            BaseModuleItem.AdjacentModuleType adjType = BaseModuleItem.getAdjacentModuleType(blockEntity, slotIndex, clickedDir);

            if (adjType == BaseModuleItem.AdjacentModuleType.INVENTORY) {
                InventoryMode current = getInventoryMode(stack, clickedDir);
                InventoryMode next = isShiftHeld() ? current.previous() : current.next();
                setInventoryMode(stack, clickedDir, next);
            } else if (adjType == BaseModuleItem.AdjacentModuleType.IO) {
                IoMode current = getIoMode(stack, clickedDir);
                IoMode next = isShiftHeld() ? current.previous() : current.next();
                setIoMode(stack, clickedDir, next);
            } else {
                // No relevant adjacent module — ignore click
                return;
            }

            // Sync to server
            com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket packet =
                    new com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket(slotIndex, clickedDir, blockEntity.getBlockPos(), isShiftHeld());
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(packet);
        }
    }

    /** Draws direction controls for adjacent modules plus the hatch and close controls.
     *
     * @param graphics machine configuration graphics
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param font GUI font
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, Font font) {
        int slotIndex = getOverlaySlotIndex();
        int centerX = slotX + 8;
        int offset = 18;

        GridDirection[] dirs = {GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT, GridDirection.RIGHT};
        int[] buttonX = {centerX, centerX, slotX - (offset - 8), slotX + 16 + (offset - 8)};
        int[] buttonY = {slotY - (offset - 8), slotY + 16 + (offset - 8), slotY + 8, slotY + 8};

        for (int i = 0; i < dirs.length; i++) {
            GridDirection dir = dirs[i];
            if (slotIndex >= 0 && !BaseModuleItem.hasAdjacentSlotStatic(slotIndex, dir)) continue;

            BaseModuleItem.AdjacentModuleType adjType = slotIndex >= 0
                    ? BaseModuleItem.getAdjacentModuleType(blockEntity, slotIndex, dir)
                    : BaseModuleItem.AdjacentModuleType.NONE;

            // Determine the display mode for this button
            int modeColor;
            String modeLabel;

            if (adjType == BaseModuleItem.AdjacentModuleType.INVENTORY) {
                InventoryMode mode = getInventoryMode(stack, dir);
                modeColor = mode.getColor();
                modeLabel = mode.getLabelChar();
            } else if (adjType == BaseModuleItem.AdjacentModuleType.IO) {
                IoMode mode = getIoMode(stack, dir);
                modeColor = mode.getColor();
                modeLabel = mode.getLabelChar();
            } else {
                modeColor = InventoryMode.DISABLED.getColor();
                modeLabel = InventoryMode.DISABLED.getLabelChar();
            }

            drawEjectionButton(graphics, font, buttonX[i], buttonY[i], modeColor, modeLabel);
        }

        drawDarkHatchLid(graphics, slotX, slotY);

        drawCloseButton(graphics, font, slotX, slotY);
    }

    /** Describes the inventory or I/O mode under the pointer on a directional control.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Ejection Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return mode description and interaction hint, or an empty list outside the controls
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        List<Component> baseTooltip = super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY,
                stack, blockEntity, slotIndex);
        if (!baseTooltip.isEmpty()) return baseTooltip;

        GridDirection direction = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (direction == null) return List.of();

        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                gridDirectionName(direction)).withStyle(ChatFormatting.AQUA));

        if (adjacentType == AdjacentModuleType.INVENTORY) {
            InventoryMode mode = getInventoryMode(stack, direction);
            lines.add(tooltipValue("tooltip.praeteritum_futurum.label.inventory_mode",
                    Component.translatable("module.praeteritum_futurum.ejection_module.inventory_mode." +
                            mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()));
            lines.add(getInventoryModeDescription(mode).withStyle(ChatFormatting.GRAY));
            lines.add(tooltipHint("tooltip.praeteritum_futurum.cycle_hint"));
        } else if (adjacentType == AdjacentModuleType.IO) {
            IoMode mode = getIoMode(stack, direction);
            lines.add(tooltipValue("tooltip.praeteritum_futurum.label.io_link",
                    Component.translatable("module.praeteritum_futurum.ejection_module.io_mode." +
                            mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()));
            lines.add(Component.translatable(mode == IoMode.ENABLED
                    ? "tooltip.praeteritum_futurum.ejection_module.io_enabled"
                    : "tooltip.praeteritum_futurum.ejection_module.io_disabled")
                    .withStyle(ChatFormatting.GRAY));
            lines.add(tooltipHint("tooltip.praeteritum_futurum.cycle_hint"));
        } else {
            lines.add(Component.translatable("tooltip.praeteritum_futurum.no_compatible_adjacent_module")
                    .withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    /** Resolves the localized description for an inventory ejection mode.
     *
     * @param mode inventory mode to describe
     * @return localized mode description component
     */
    private MutableComponent getInventoryModeDescription(InventoryMode mode) {
        return Component.translatable("module.praeteritum_futurum.ejection_module.inventory_mode." +
                mode.name().toLowerCase(java.util.Locale.ROOT) + ".description");
    }

    /** Draws a colored directional mode button and its compact label.
     *
     * @param graphics machine configuration graphics
     * @param font GUI font
     * @param x button center x coordinate
     * @param y button center y coordinate
     * @param color packed button color
     * @param text button label
     */
    private void drawEjectionButton(GuiGraphics graphics, Font font, int x, int y, int color, String text) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, color);
        graphics.drawCenteredString(font, text, x, y - 4, 0xFFFFFF);
    }

    // --- NBT Storage ---

    /** Loads all inventory-link modes, defaulting unspecified or invalid directions to disabled.
     *
     * @param stack installed Ejection Module stack
     * @return a mode entry for each grid direction
     */
    private Map<GridDirection, InventoryMode> getInventoryModes(ItemStack stack) {
        Map<GridDirection, InventoryMode> modes = new EnumMap<>(GridDirection.class);
        for (GridDirection dir : GridDirection.VALUES) {
            modes.put(dir, InventoryMode.DISABLED);
        }
        CompoundTag tag = getCustomTag(stack, NBT_KEY);
        for (String key : tag.getAllKeys()) {
            GridDirection dir = GridDirection.fromNbtKey(key);
            if (dir != null && tag.contains(key)) {
                modes.put(dir, InventoryMode.fromId(tag.getInt(key)));
            }
        }
        return modes;
    }

    /** Returns the configured mode for an adjacent Inventory Module direction.
     *
     * @param stack Ejection Module stack
     * @param dir adjacent grid direction
     * @return configured inventory mode, or {@link InventoryMode#DISABLED} by default
     */
    public InventoryMode getInventoryMode(ItemStack stack, GridDirection dir) {
        return getInventoryModes(stack).get(dir);
    }

    /** Saves the ejection mode for an adjacent Inventory Module direction.
     *
     * @param stack Ejection Module stack to update
     * @param dir adjacent grid direction
     * @param mode mode to save
     */
    public void setInventoryMode(ItemStack stack, GridDirection dir, InventoryMode mode) {
        modifyCustomData(stack, NBT_KEY, tag -> tag.putInt(dir.nbtKey(), mode.ordinal()));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Loads all I/O-link modes, defaulting unspecified or invalid directions to disabled.
     *
     * @param stack installed Ejection Module stack
     * @return a mode entry for each grid direction
     */
    private Map<GridDirection, IoMode> getIoModes(ItemStack stack) {
        Map<GridDirection, IoMode> modes = new EnumMap<>(GridDirection.class);
        for (GridDirection dir : GridDirection.VALUES) {
            modes.put(dir, IoMode.DISABLED);
        }
        CompoundTag tag = getCustomTag(stack, NBT_KEY + "Io");
        for (String key : tag.getAllKeys()) {
            GridDirection dir = GridDirection.fromNbtKey(key);
            if (dir != null && tag.contains(key)) {
                modes.put(dir, IoMode.fromId(tag.getInt(key)));
            }
        }
        return modes;
    }

    /** Returns whether an adjacent I/O Module is enabled for this Ejection Module.
     *
     * @param stack Ejection Module stack
     * @param dir adjacent grid direction
     * @return configured I/O mode, or {@link IoMode#DISABLED} by default
     */
    public IoMode getIoMode(ItemStack stack, GridDirection dir) {
        return getIoModes(stack).get(dir);
    }

    /** Saves the I/O routing mode for an adjacent I/O Module direction.
     *
     * @param stack Ejection Module stack to update
     * @param dir adjacent grid direction
     * @param mode mode to save
     */
    public void setIoMode(ItemStack stack, GridDirection dir, IoMode mode) {
        modifyCustomData(stack, NBT_KEY + "Io", tag -> tag.putInt(dir.nbtKey(), mode.ordinal()));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Checks whether any adjacent inventory or I/O mode is enabled on the module stack.
     *
     * @param stack installed Ejection Module stack
     * @return whether at least one direction has a non-disabled mode
     */
    private boolean hasAnyConfig(ItemStack stack) {
        Map<GridDirection, InventoryMode> invModes = getInventoryModes(stack);
        for (InventoryMode m : invModes.values()) {
            if (m != InventoryMode.DISABLED) return true;
        }
        Map<GridDirection, IoMode> ioModes = getIoModes(stack);
        for (IoMode m : ioModes.values()) {
            if (m != IoMode.DISABLED) return true;
        }
        return false;
    }

    /** Cycles the configured inventory or I/O mode for an adjacent module.
     *
     * @param stack installed Ejection Module stack to update
     * @param direction adjacent module-grid direction
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param shiftHeld whether Shift requests reverse cycling
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        AdjacentModuleType adjType = getAdjacentModuleType(blockEntity, slotIndex, direction);

        if (adjType == AdjacentModuleType.INVENTORY) {
            InventoryMode current = getInventoryMode(stack, direction);
            InventoryMode next = shiftHeld ? current.previous() : current.next();
            setInventoryMode(stack, direction, next);
        } else if (adjType == AdjacentModuleType.IO) {
            IoMode current = getIoMode(stack, direction);
            IoMode next = shiftHeld ? current.previous() : current.next();
            setIoMode(stack, direction, next);
        }
    }

    /** Drains queued catch returns before the module attempts another ejection pass. */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
        if (level.isClientSide() || level.getGameTime() % Config.getIoTransferTickRate() != 0) return;

        ItemStackHandler catchBuffer = getOrCreateCatchBuffer(
                blockEntity, slotIndex, stack, level.registryAccess());
        if (isCatchBufferEmpty(catchBuffer)) return;

        blockEntity.setModuleObject(slotIndex, new CatchBufferPass(level.getGameTime()));
        List<Integer> inventorySlots = findAdjacentInventoryModules(blockEntity, slotIndex);
        int catchSlot = findCatchSlot(slotIndex, inventorySlots, getInventoryModes(stack));
        if (catchSlot < 0) return;

        ItemStackHandler machineInventory = blockEntity.getInventoryHandler();
        for (int bufferSlot = 0; bufferSlot < catchBuffer.getSlots(); bufferSlot++) {
            ItemStack pending = catchBuffer.getStackInSlot(bufferSlot);
            if (pending.isEmpty()) continue;
            catchBuffer.setStackInSlot(bufferSlot,
                    machineInventory.insertItem(catchSlot, pending, false));
        }
    }

    /** Processes configured I/O ejection routes on the server at the shared transfer interval.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Ejection Module stack
     */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        if (level.isClientSide()) return;

        if (isCatchBufferPassThisTick(level, blockEntity, slotIndex)) {
            blockEntity.setModuleObject(slotIndex, null);
            return;
        }

        // Respect the configured tick rate for ejection (shares IO transfer tick rate)
        int tickRate = Config.getIoTransferTickRate();
        if (level.getGameTime() % tickRate != 0) {
            return;
        }

        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();

        // Get the machine's facing for world direction conversion
        BlockState machineState = blockEntity.getBlockState();
        Direction machineFacing = machineState.hasProperty(MachineFrameworkBlock.FACING)
                ? machineState.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;

        // Find every enabled adjacent IO module and use each of its output faces.
        List<IoEjectionRoute> ioRoutes = findAdjacentIoRoutes(stack, blockEntity, slotIndex);
        if (ioRoutes.isEmpty()) {
            return;
        }

        // Find all adjacent Inventory Modules
        List<Integer> inventorySlots = findAdjacentInventoryModules(blockEntity, slotIndex);
        if (inventorySlots.isEmpty()) {
            return;
        }

        if (getRedstoneControlMode(stack) == RedstoneControlMode.PULSE
                && !RedstonePulseTracker.consumePendingPulse(stack, REDSTONE_PULSE_STATE_KEY, PENDING_PULSES_KEY)) {
            return;
        }

        // Get the ejection mode configuration
        Map<GridDirection, InventoryMode> invModes = getInventoryModes(stack);

        // Find the CATCH slot (if configured) to receive returned items
        int catchSlot = findCatchSlot(slotIndex, inventorySlots, invModes);
        ItemStackHandler catchBuffer = catchSlot >= 0
                ? getOrCreateCatchBuffer(blockEntity, slotIndex, stack, level.registryAccess())
                : null;

        EnumSet<Direction> processedWorldDirections = EnumSet.noneOf(Direction.class);
        for (IoEjectionRoute route : ioRoutes) {
            for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : route.faceModes().entrySet()) {
                IoModuleItem.FaceMode faceMode = entry.getValue();
                if (faceMode != IoModuleItem.FaceMode.OUTPUT && faceMode != IoModuleItem.FaceMode.OPEN) {
                    continue;
                }

                Direction ioWorldDir = entry.getKey().toWorldDirection(machineFacing);
                if (!processedWorldDirections.add(ioWorldDir)) {
                    continue;
                }

                int ioModuleSlot = route.moduleSlot();
                List<Integer> dispenseSlots = findInventorySlotsByMode(slotIndex, inventorySlots, invModes, InventoryMode.DISPENSE);
                for (int dispenseSlot : dispenseSlots) {
                    if (FilterModuleItem.isItemBlockedByFilters(blockEntity,
                            itemHandler.getStackInSlot(dispenseSlot), slotIndex, ioModuleSlot, dispenseSlot)) {
                        continue;
                    }
                    dispenseItem(level, pos, blockEntity, slotIndex, ioModuleSlot,
                            itemHandler, dispenseSlot, ioWorldDir, catchSlot, catchBuffer);
                    if (catchBuffer != null && !isCatchBufferEmpty(catchBuffer)) return;
                }

                List<Integer> dropSlots = findInventorySlotsByMode(slotIndex, inventorySlots, invModes, InventoryMode.DROP);
                for (int dropSlot : dropSlots) {
                    if (FilterModuleItem.isItemBlockedByFilters(blockEntity,
                            itemHandler.getStackInSlot(dropSlot), slotIndex, ioModuleSlot, dropSlot)) {
                        continue;
                    }
                    dropItem(level, pos, blockEntity, slotIndex, ioModuleSlot,
                            itemHandler, dropSlot, ioWorldDir, catchSlot);
                }
            }
        }
    }

    /**
     * Finds enabled adjacent IO Modules that have at least one outward item face.
     */
    private List<IoEjectionRoute> findAdjacentIoRoutes(
            ItemStack ejectionStack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        List<IoEjectionRoute> routes = new ArrayList<>();
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();

        for (GridDirection direction : GridDirection.VALUES) {
            if (getIoMode(ejectionStack, direction) != IoMode.ENABLED) {
                continue;
            }
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0 || adjacentSlot >= moduleHandler.getSlots()) {
                continue;
            }
            ItemStack ioStack = moduleHandler.getStackInSlot(adjacentSlot);
            if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) {
                continue;
            }
            Map<RelativeSide, IoModuleItem.FaceMode> faceModes = ioModule.getFaceModes(ioStack);
            boolean hasEjectionFace = faceModes.values().stream()
                    .anyMatch(mode -> mode == IoModuleItem.FaceMode.OUTPUT || mode == IoModuleItem.FaceMode.OPEN);
            if (hasEjectionFace) {
                routes.add(new IoEjectionRoute(direction, adjacentSlot, faceModes));
            }
        }
        return routes;
    }

    /**
     * Finds all adjacent Inventory Module slots.
     */
    private List<Integer> findAdjacentInventoryModules(MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        List<Integer> result = new ArrayList<>();
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        int[] adjacentSlots = blockEntity.getAdjacentSlots(slotIndex);

        for (int adj : adjacentSlots) {
            if (adj < 0 || adj >= moduleHandler.getSlots()) continue;
            ItemStack adjModule = moduleHandler.getStackInSlot(adj);
            if (adjModule.is(ModItems.INVENTORY_MODULE.get())) {
                result.add(adj);
            }
        }
        return result;
    }

    /**
     * Returns the maximum number of DISPENSE slots this module can pull from per tick.
     *
     * @return maximum number of adjacent DISPENSE inventories
     */
    public int getMaxDispenseSlots() {
        return 3;
    }

    /**
     * Returns the maximum number of DROP slots this module can pull from per tick.
     *
     * @return maximum number of adjacent DROP inventories
     */
    public int getMaxDropSlots() {
        return 3;
    }

    /**
     * Returns the maximum number of CATCH slots this module can have configured.
     * Only one catch slot is needed to receive all returned items.
     *
     * @return maximum number of adjacent CATCH inventories
     */
    public int getMaxCatchSlots() {
        return 1;
    }

    /**
     * Finds all Inventory Module slots configured with the given ejection mode,
     * up to the maximum allowed for that mode.
     */
    private List<Integer> findInventorySlotsByMode(
            int slotIndex,
            List<Integer> inventorySlots,
            Map<GridDirection, InventoryMode> modes,
            InventoryMode mode
    ) {
        List<Integer> result = new ArrayList<>();
        int maxSlots;
        if (mode == InventoryMode.DISPENSE) {
            maxSlots = getMaxDispenseSlots();
        } else if (mode == InventoryMode.DROP) {
            maxSlots = getMaxDropSlots();
        } else if (mode == InventoryMode.CATCH) {
            maxSlots = getMaxCatchSlots();
        } else {
            maxSlots = Integer.MAX_VALUE;
        }

        for (int invSlot : inventorySlots) {
            if (result.size() >= maxSlots) break;
            for (GridDirection dir : GridDirection.VALUES) {
                int adjSlot = getAdjacentSlotIndex(slotIndex, dir);
                if (adjSlot == invSlot && modes.get(dir) == mode) {
                    result.add(invSlot);
                    break;
                }
            }
        }
        return result;
    }

    /**
     * Finds the Inventory Module slot configured as CATCH mode.
     * Returns -1 if no CATCH slot is configured.
     */
    private int findCatchSlot(
            int slotIndex,
            List<Integer> inventorySlots,
            Map<GridDirection, InventoryMode> modes
    ) {
        List<Integer> catchSlots = findInventorySlotsByMode(slotIndex, inventorySlots, modes, InventoryMode.CATCH);
        return catchSlots.isEmpty() ? -1 : catchSlots.get(0);
    }

    /**
     * Dispenses one item from the inventory slot using vanilla dispenser behavior.
     * Uses registered DispenseItemBehavior implementations to handle item types correctly
     * (arrows, snowballs, potions, eggs, spawn eggs, bone meal, boats, buckets, etc.)
     * without reimplementing their vanilla behavior.
     * <p>
     * Buckets, bowls, and suspicious-stew-effect items also use entity interactions that are not
     * registered as dispenser behaviors, so those are handled before the vanilla behavior lookup.
     * <p>
     * If a catchSlot is configured, newly spawned item entities from the behavior (for example,
     * wool from shearing) are routed to it or buffered when linked filters allow them. Empty-bucket,
     * bowl, and Mooshroom-flower interactions use their explicit result handling instead.
     *
     * @param catchSlot The inventory slot index to receive returned items, or -1 if not configured
     */
    private void dispenseItem(Level level, BlockPos machinePos, MachineFrameworkBlockEntity blockEntity,
                              int ejectionModuleSlot, int ioModuleSlot, ItemStackHandler itemHandler,
                              int invSlot, Direction direction, int catchSlot, ItemStackHandler catchBuffer) {
        ItemStack stack = itemHandler.getStackInSlot(invSlot);
        if (stack.isEmpty() || !(level instanceof ServerLevel serverLevel)) return;

        if (tryMooshroomFlowerInteraction(serverLevel, machinePos, itemHandler, invSlot, direction, stack)) {
            return;
        }

        if (tryAnimalContainerInteraction(serverLevel, machinePos, blockEntity,
                ejectionModuleSlot, ioModuleSlot,
                itemHandler, invSlot, direction, catchSlot, catchBuffer, stack)) {
            return;
        }

        try {
            // Find the BEHAVIORS map field by iterating over all declared fields
            // (the field name may vary between mapping versions)
            Map<?, ?> behaviors = null;
            for (java.lang.reflect.Field field : DispenserBlock.class.getDeclaredFields()) {
                if (Map.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    Object value = field.get(null);
                    if (value instanceof Map<?, ?> map) {
                        behaviors = map;
                        break;
                    }
                }
            }
            Object registeredBehavior = behaviors != null ? behaviors.get(stack.getItem()) : null;
            DispenseItemBehavior behavior = registeredBehavior instanceof DispenseItemBehavior dispenseBehavior
                    ? dispenseBehavior : null;

            // If the item has no registered dispenser behavior, fall back to DROP mode
            // (simple entity drop) so the item still ejects instead of silently doing nothing.
            if (behavior == null || behavior == DispenseItemBehavior.NOOP) {
                dropItem(level, machinePos, blockEntity, ejectionModuleSlot, ioModuleSlot,
                        itemHandler, invSlot, direction, catchSlot);
                return;
            }

            // Create a BlockSource using a Dispenser block state so vanilla dispense behaviors
            // can read the FACING property they expect (ProjectileDispenseBehavior, etc.).
            // The machine's own block state has MachineFrameworkBlock.FACING, which is a
            // different DirectionProperty instance and causes IllegalArgumentException.
            // The dispenser faces the ejection direction so projectiles fire outward.
            BlockState dispenserState = net.minecraft.world.level.block.Blocks.DISPENSER
                    .defaultBlockState()
                    .setValue(net.minecraft.world.level.block.DispenserBlock.FACING, direction);
            DispenserBlockEntity dispenserBlockEntity = new DispenserBlockEntity(machinePos, dispenserState);
            dispenserBlockEntity.setItem(0, stack);
            BlockSource blockSource = new BlockSource(
                    serverLevel, machinePos, dispenserState, dispenserBlockEntity);

            // If a catch slot is configured, record which item entities already exist
            // so we only capture newly spawned ones after the dispense call
            java.util.Set<ItemEntity> preExistingEntities = catchSlot >= 0
                    ? serverLevel.getEntitiesOfClass(
                        ItemEntity.class,
                        new net.minecraft.world.phys.AABB(
                                machinePos.getX() - 1.5, machinePos.getY() - 1.5, machinePos.getZ() - 1.5,
                                machinePos.getX() + 2.5, machinePos.getY() + 2.5, machinePos.getZ() + 2.5
                        )
                ).stream().collect(java.util.stream.Collectors.toSet())
                    : java.util.Set.of();

            // Let vanilla handle the dispense logic
            DefaultDispenseItemBehavior fallbackBehavior = new DefaultDispenseItemBehavior();
            Item sourceItem = stack.getItem();
            ItemStack remaining = behavior.dispense(blockSource, stack);
            dispenserBlockEntity.setItem(0, remaining);

            // A transformed source result, such as an emptied bucket, is a return for CATCH when configured.
            if (catchSlot >= 0 && !remaining.isEmpty() && remaining.getItem() != sourceItem) {
                remaining = insertIntoCatchOrBuffer(blockEntity, itemHandler, catchBuffer, remaining,
                        ejectionModuleSlot, ioModuleSlot, catchSlot);
                while (!remaining.isEmpty()) {
                    remaining = fallbackBehavior.dispense(blockSource, remaining);
                }
            }

            // Update the inventory slot with the remaining stack
            itemHandler.setStackInSlot(invSlot, remaining);

            // Route vanilla container remainders to CATCH, or machine storage when no catch route exists.
            for (int dispenserSlot = 1; dispenserSlot < dispenserBlockEntity.getContainerSize(); dispenserSlot++) {
                ItemStack remainder = dispenserBlockEntity.getItem(dispenserSlot).copy();
                if (catchSlot >= 0) {
                    remainder = insertIntoCatchOrBuffer(blockEntity, itemHandler, catchBuffer, remainder,
                            ejectionModuleSlot, ioModuleSlot, catchSlot);
                } else {
                    for (int inventorySlot = 0;
                         inventorySlot < itemHandler.getSlots() && !remainder.isEmpty(); inventorySlot++) {
                        remainder = itemHandler.insertItem(inventorySlot, remainder, false);
                    }
                }
                while (!remainder.isEmpty()) {
                    remainder = fallbackBehavior.dispense(blockSource, remainder);
                }
            }

            // If a catch slot is configured, route newly spawned item entities into the catch slot
            // or the persistent buffer when linked filters allow them. Rejected/overflow items stay in the world.
            if (catchSlot >= 0) {
                java.util.List<ItemEntity> nearbyItems = serverLevel.getEntitiesOfClass(
                        ItemEntity.class,
                        new net.minecraft.world.phys.AABB(
                                machinePos.getX() - 1.5, machinePos.getY() - 1.5, machinePos.getZ() - 1.5,
                                machinePos.getX() + 2.5, machinePos.getY() + 2.5, machinePos.getZ() + 2.5
                        )
                );

                for (ItemEntity itemEntity : nearbyItems) {
                    // Only capture entities that didn't exist before the dispense call
                    if (preExistingEntities.contains(itemEntity)) continue;

                    ItemStack caught = itemEntity.getItem();
                    if (!caught.isEmpty()) {
                        ItemStack remainder = insertIntoCatchOrBuffer(blockEntity, itemHandler, catchBuffer,
                                caught, ejectionModuleSlot, ioModuleSlot, catchSlot);
                        if (remainder.isEmpty()) {
                            itemEntity.discard();
                        } else {
                            itemEntity.setItem(remainder);
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            PraeteritumFuturumMod.LOGGER.error("Failed to dispense item using vanilla behavior", e);
        }
    }

    /**
     * Uses an item that provides a suspicious-stew effect on an adult brown Mooshroom in the target block.
     * The source item is consumed only when the entity accepts the interaction.
     */
    private boolean tryMooshroomFlowerInteraction(ServerLevel level, BlockPos machinePos,
                                                  ItemStackHandler itemHandler, int invSlot,
                                                  Direction direction, ItemStack stack) {
        if (SuspiciousEffectHolder.tryGet(stack.getItem()) == null) return false;

        BlockPos targetPos = machinePos.relative(direction);
        MushroomCow mooshroom = level.getEntitiesOfClass(MushroomCow.class,
                        new net.minecraft.world.phys.AABB(targetPos)).stream()
                .filter(MushroomCow::isAlive)
                .filter(mushroomCow -> !mushroomCow.isBaby())
                .filter(mushroomCow -> mushroomCow.getVariant() == MushroomCow.MushroomType.BROWN)
                .findFirst()
                .orElse(null);
        if (mooshroom == null) return false;

        InteractionHand hand = InteractionHand.MAIN_HAND;
        var fakePlayer = FakePlayerFactory.get(level, EJECTION_FAKE_PLAYER_PROFILE);
        ItemStack interactionStack = stack.copy();
        interactionStack.setCount(1);
        fakePlayer.setItemInHand(hand, interactionStack);
        var interactionResult = mooshroom.mobInteract(fakePlayer, hand);
        fakePlayer.setItemInHand(hand, ItemStack.EMPTY);
        if (!interactionResult.consumesAction()) return false;

        stack.shrink(1);
        itemHandler.setStackInSlot(invSlot, stack);
        ModuleSoundHelper.play(level, machinePos, SoundEvents.DISPENSER_DISPENSE,
                SoundSource.BLOCKS, 0.5F, 1.0F);
        return true;
    }

    /** Uses a bucket or bowl on an eligible adjacent animal and routes its returned container.
     *
     * @param level server level containing the target animal
     * @param machinePos machine position whose face is interacted with
     * @param blockEntity machine containing the module
     * @param ejectionModuleSlot module-grid slot containing this module
     * @param ioModuleSlot adjacent I/O Module slot used by the route
     * @param itemHandler machine inventory holding the consumed container
     * @param invSlot source inventory slot
     * @param direction world direction to inspect and interact toward
     * @param catchSlot configured return slot, or a negative value when absent
     * @param catchBuffer persistent overflow buffer, when available
     * @param stack source bucket or bowl stack
     * @return whether an animal interaction consumed the source container
     */
    private boolean tryAnimalContainerInteraction(ServerLevel level, BlockPos machinePos,
                                                  MachineFrameworkBlockEntity blockEntity,
                                                  int ejectionModuleSlot, int ioModuleSlot,
                                                  ItemStackHandler itemHandler, int invSlot,
                                                  Direction direction, int catchSlot, ItemStackHandler catchBuffer,
                                                  ItemStack stack) {
        boolean usingBucket = stack.is(Items.BUCKET);
        boolean usingBowl = stack.is(Items.BOWL);
        if (!usingBucket && !usingBowl) return false;

        BlockPos targetPos = machinePos.relative(direction);
        LivingEntity target = findContainerInteractionTarget(level, targetPos, usingBucket);
        if (target == null) return false;

        InteractionHand hand = InteractionHand.MAIN_HAND;
        var fakePlayer = FakePlayerFactory.get(level, EJECTION_FAKE_PLAYER_PROFILE);
        fakePlayer.setItemInHand(hand, new ItemStack(stack.getItem()));
        ItemStack result;
        if (target instanceof MushroomCow mushroomCow) {
            mushroomCow.mobInteract(fakePlayer, hand);
        } else if (target instanceof Cow cow) {
            cow.mobInteract(fakePlayer, hand);
        } else if (target instanceof Goat goat) {
            goat.mobInteract(fakePlayer, hand);
        }
        result = fakePlayer.getItemInHand(hand).copy();
        fakePlayer.setItemInHand(hand, ItemStack.EMPTY);

        if (usingBucket && !result.is(Items.MILK_BUCKET)) return false;
        if (usingBowl && !result.is(Items.MUSHROOM_STEW) && !result.is(Items.SUSPICIOUS_STEW)) return false;

        stack.shrink(1);
        itemHandler.setStackInSlot(invSlot, stack);
        ItemStack remainder = catchSlot >= 0
                ? insertIntoCatchOrBuffer(blockEntity, itemHandler, catchBuffer, result,
                        ejectionModuleSlot, ioModuleSlot, catchSlot)
                : result;
        if (!remainder.isEmpty()) {
            spawnItemEntity(level, machinePos, remainder, direction);
        }

        ModuleSoundHelper.play(level, machinePos, SoundEvents.DISPENSER_DISPENSE,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.0F);
        return true;
    }

    /** Finds the first live animal in the target block volume that matches a bucket or bowl action.
     *
     * @param level server level to search
     * @param targetPos adjacent block volume to inspect
     * @param usingBucket whether the source is a bucket rather than a bowl
     * @return eligible cow/goat for a bucket, adult mooshroom for a bowl, or {@code null}
     */
    private LivingEntity findContainerInteractionTarget(ServerLevel level, BlockPos targetPos, boolean usingBucket) {
        net.minecraft.world.phys.AABB targetBounds = new net.minecraft.world.phys.AABB(targetPos);
        if (usingBucket) {
            Cow cow = level.getEntitiesOfClass(Cow.class, targetBounds).stream()
                    .filter(Cow::isAlive)
                    .findFirst()
                    .orElse(null);
            if (cow != null) return cow;

            return level.getEntitiesOfClass(Goat.class, targetBounds).stream()
                    .filter(Goat::isAlive)
                    .findFirst()
                    .orElse(null);
        }

        return level.getEntitiesOfClass(MushroomCow.class, targetBounds).stream()
                .filter(MushroomCow::isAlive)
                .filter(mushroomCow -> !mushroomCow.isBaby())
                .findFirst()
                .orElse(null);
    }

    /**
     * Drops one item from the inventory slot.
     * If a catchSlot is configured and accepts the item, it is routed directly there
     * instead of spawning as an entity drop.
     *
     * @param catchSlot The inventory slot index to receive returned items, or -1 to drop as entity
     */
    private void dropItem(Level level, BlockPos machinePos, MachineFrameworkBlockEntity blockEntity,
                          int ejectionModuleSlot, int ioModuleSlot, ItemStackHandler itemHandler,
                          int invSlot, Direction direction, int catchSlot) {
        ItemStack stack = itemHandler.getStackInSlot(invSlot);
        if (stack.isEmpty()) return;

        // If a catch slot is configured, try to route the item directly
        if (catchSlot >= 0) {
            ItemStack oneItem = stack.copy();
            oneItem.setCount(1);
            if (insertIntoCatchSlot(blockEntity, itemHandler, oneItem,
                    ejectionModuleSlot, ioModuleSlot, catchSlot).isEmpty()) {
                stack.shrink(1);
                itemHandler.setStackInSlot(invSlot, stack);
                ModuleSoundHelper.play(level, machinePos, SoundEvents.DISPENSER_DISPENSE,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.0F);
                return;
            }
            // Catch slot rejects or cannot fit the item — fall through to entity drop.
        }

        // No catch slot configured or catch slot can't accept — spawn as entity drop
        ItemStack toDrop = stack.split(1);
        itemHandler.setStackInSlot(invSlot, stack);
        spawnItemEntity(level, machinePos, toDrop, direction);
        ModuleSoundHelper.play(level, machinePos, SoundEvents.DISPENSER_DISPENSE,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    /**
     * Inserts a caught item entity's stack into the catch slot.
     * Items rejected by an adjacent filter or that do not fit remain as an entity remainder.
     */
    private ItemStack insertIntoCatchSlot(MachineFrameworkBlockEntity blockEntity,
                                          ItemStackHandler itemHandler, ItemStack caught,
                                          int ejectionModuleSlot, int ioModuleSlot, int catchSlot) {
        if (caught.isEmpty() || FilterModuleItem.isItemBlockedByFilters(
                blockEntity, caught, ejectionModuleSlot, ioModuleSlot, catchSlot)) {
            return caught;
        }

        ItemStack existing = itemHandler.getStackInSlot(catchSlot);
        int slotLimit = Math.min(itemHandler.getSlotLimit(catchSlot), caught.getMaxStackSize());
        int availableSpace;
        if (existing.isEmpty()) {
            availableSpace = slotLimit;
        } else if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(existing, caught)) {
            availableSpace = Math.max(0, Math.min(slotLimit, existing.getMaxStackSize()) - existing.getCount());
        } else {
            return caught;
        }

        int transfer = Math.min(caught.getCount(), availableSpace);
        if (transfer <= 0) return caught;

        ItemStack inserted = caught.copy();
        inserted.setCount(transfer);
        if (existing.isEmpty()) {
            itemHandler.setStackInSlot(catchSlot, inserted);
        } else {
            existing.grow(transfer);
            itemHandler.setStackInSlot(catchSlot, existing);
        }

        ItemStack remainder = caught.copy();
        remainder.shrink(transfer);
        return remainder;
    }

    /**
     * Inserts eligible returns into the configured catch slot, then stores any accepted remainder
     * in the module's persistent buffer. Returns items rejected by filters or capacity limits.
     */
    private ItemStack insertIntoCatchOrBuffer(MachineFrameworkBlockEntity blockEntity,
                                              ItemStackHandler itemHandler, ItemStackHandler catchBuffer,
                                              ItemStack caught, int ejectionModuleSlot,
                                              int ioModuleSlot, int catchSlot) {
        ItemStack remainder = insertIntoCatchSlot(blockEntity, itemHandler, caught,
                ejectionModuleSlot, ioModuleSlot, catchSlot);
        if (remainder.isEmpty() || catchBuffer == null) return remainder;

        if (FilterModuleItem.isItemBlockedByFilters(blockEntity, remainder,
                ejectionModuleSlot, ioModuleSlot, catchSlot)) return remainder;
        for (int bufferSlot = 0; bufferSlot < catchBuffer.getSlots() && !remainder.isEmpty(); bufferSlot++) {
            remainder = catchBuffer.insertItem(bufferSlot, remainder, false);
        }
        return remainder;
    }

    /** Gets the machine-cached persistent catch-buffer handler for this module slot.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Ejection Module stack
     * @param registries registry access used to load and save queued items
     * @return live catch-buffer handler
     */
    private ItemStackHandler getOrCreateCatchBuffer(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                     ItemStack stack, HolderLookup.Provider registries) {
        return blockEntity.getOrCreateModuleInventoryHandler(slotIndex, stack, CATCH_BUFFER_SIZE, registries,
                moduleStack -> loadCatchBuffer(moduleStack, registries),
                (moduleStack, handler) -> saveCatchBuffer(moduleStack, handler, registries));
    }

    /** Restores the persistent catch queue from the module stack.
     *
     * @param stack Ejection Module stack containing saved queue data
     * @param registries registry access used to deserialize item stacks
     * @return restored catch-buffer handler
     */
    private static ItemStackHandler loadCatchBuffer(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(CATCH_BUFFER_SIZE);
        CompoundTag stored = getCustomTag(stack, CATCH_BUFFER_KEY);
        if (!stored.isEmpty()) handler.deserializeNBT(registries, stored);
        return handler;
    }

    /** Returns the number of eligible returned items waiting in this module's persistent catch queue.
     *
     * @param stack Ejection Module stack whose queue is inspected
     * @param registries registry access used to deserialize queued item stacks
     * @return total item count in the catch queue
     */
    public static int getQueuedCatchItemCount(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = loadCatchBuffer(stack, registries);
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            count += handler.getStackInSlot(slot).getCount();
        }
        return count;
    }

    /** Serializes the catch queue back onto the module stack.
     *
     * @param stack Ejection Module stack to update
     * @param handler current queued item contents
     * @param registries registry access used to serialize item stacks
     */
    private static void saveCatchBuffer(ItemStack stack, ItemStackHandler handler,
                                        HolderLookup.Provider registries) {
        CompoundTag serialized = handler.serializeNBT(registries);
        modifyCustomData(stack, CATCH_BUFFER_KEY, tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, java.util.Objects.requireNonNull(serialized.get(key)).copy());
            }
        });
        updateStackSize(stack, true);
    }

    /** Checks whether every slot in the persistent catch queue is empty.
     *
     * @param catchBuffer handler to inspect
     * @return whether no return items are waiting
     */
    private static boolean isCatchBufferEmpty(ItemStackHandler catchBuffer) {
        for (int slot = 0; slot < catchBuffer.getSlots(); slot++) {
            if (!catchBuffer.getStackInSlot(slot).isEmpty()) return false;
        }
        return true;
    }

    /** Checks whether queued-return delivery already ran for this module during the current tick.
     *
     * @param level level providing the current game time
     * @param blockEntity machine holding the transient pass marker
     * @param slotIndex module-grid slot containing this module
     * @return whether the stored marker matches the current game time
     */
    private static boolean isCatchBufferPassThisTick(Level level, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        CatchBufferPass pass = blockEntity.getModuleObject(slotIndex, CatchBufferPass.class);
        return pass != null && pass.gameTime() == level.getGameTime();
    }

    /**
     * Spawns an item entity at the machine's face with velocity in the ejection direction.
     */
    private void spawnItemEntity(Level level, BlockPos machinePos, ItemStack stack, Direction direction) {
        if (stack.isEmpty()) return;
        double x = machinePos.getX() + 0.5 + direction.getStepX() * 0.5;
        double y = machinePos.getY() + 0.5 + direction.getStepY() * 0.5;
        double z = machinePos.getZ() + 0.5 + direction.getStepZ() * 0.5;

        double speed = level.random.nextDouble() * 0.1 + 0.2;
        double accuracy = 0.0172275 * 6;
        ItemEntity itemEntity = new ItemEntity(level, x, y, z, stack);
        itemEntity.setDeltaMovement(
                level.random.triangle(direction.getStepX() * speed, accuracy),
                level.random.triangle(0.2, accuracy),
                level.random.triangle(direction.getStepZ() * speed, accuracy));
        itemEntity.setPickUpDelay(10);
        level.addFreshEntity(itemEntity);
    }

    private record CatchBufferPass(long gameTime) {
    }

    private record IoEjectionRoute(
            GridDirection gridDirection,
            int moduleSlot,
            Map<RelativeSide, IoModuleItem.FaceMode> faceModes
    ) {}
}
