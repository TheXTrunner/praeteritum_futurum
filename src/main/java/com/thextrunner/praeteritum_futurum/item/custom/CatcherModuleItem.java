package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.*;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.module.CatcherEntityCollector;
import com.thextrunner.praeteritum_futurum.screen.CatcherModulePanel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import java.util.*;

/** Logistics module that collects nearby dropped items and experience orbs through configured links. */
public class CatcherModuleItem extends LogisticsModuleItem
        implements IModulePanelProvider, IModuleSettingProvider, IModuleObserverOutput {
    /** Smallest allowed radius for item collection. */
    public static final int MIN_ITEM_RANGE = 4;
    /** Maximum range used when attracting experience orbs. */
    public static final int MAX_XP_FOLLOW_DISTANCE = 8;
    private static final String MODE_KEY = "CatcherMode";
    private static final String RANGE_KEY = "CatcherItemRange";
    /** Setting ID used to synchronize the Catcher's item and experience collection mode. */
    public static final ResourceLocation MODE_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "catcher_mode");
    /** Setting ID used to synchronize the Catcher's item collection radius. */
    public static final ResourceLocation RANGE_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "catcher_item_range");

    /** Selects which kinds of dropped resources the Catcher collects. */
    public enum CollectionMode {
        /** Collect dropped items only. */
        ITEMS,
        /** Collect experience orbs only. */
        XP,
        /** Collect both dropped items and experience orbs. */
        BOTH;

        /** Returns whether this mode includes dropped items.
         *
         * @return whether item collection is enabled
         */
        public boolean collectsItems() {
            return this == ITEMS || this == BOTH;
        }

        /** Returns whether this mode includes experience orbs.
         *
         * @return whether experience collection is enabled
         */
        public boolean collectsExperience() {
            return this == XP || this == BOTH;
        }

        /** Returns the localized display name for this mode.
         *
         * @return the translated mode name
         */
        public Component getDisplayName() {
            return Component.translatable("screen.praeteritum_futurum.catcher.mode."
                    + name().toLowerCase(Locale.ROOT));
        }

        /** Resolves a saved ordinal, defaulting to {@link #BOTH} for an invalid value.
         *
         * @param id saved mode ordinal
         * @return the matching mode or {@link #BOTH}
         */
        public static CollectionMode fromId(int id) {
            return id >= 0 && id < values().length ? values()[id] : BOTH;
        }
    }

    /** Assigns a role to each adjacent module link. */
    public enum SlotMode implements ProcessingMode {
        /** Ignore the adjacent module. */
        DISABLED("D", 0xFF555555, "Ignore this adjacent module", Role.DISABLED),
        /** Use an I/O Module as a collection anchor. */
        INPUT("I", 0xFF3366CC, "Use this I/O Module as a collection anchor", Role.INPUT),
        /** Route collected resources to adjacent storage. */
        OUTPUT("O", 0xFF33AA55, "Route collected resources to this storage module", Role.OUTPUT);

        private final String label;
        private final int color;
        private final String description;
        private final Role role;

        /** Defines one Catcher link role and its panel presentation.
         *
         * @param label one-character mode label
         * @param color packed color used by the panel
         * @param description user-facing mode description
         * @param role processing role assigned to the link
         */
        SlotMode(String label, int color, String description, Role role) {
            this.label = label;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the mode's compact panel label.
         * @return one-character label
         */
        @Override
        public String getLabelChar() {
            return label;
        }

        /** Returns the mode's panel color.
         * @return packed color value
         */
        @Override
        public int getColor() {
            return color;
        }

        /** Returns the mode's user-facing description.
         * @return mode description
         */
        @Override
        public String getDescription() {
            return description;
        }

        /** Returns the processing role assigned to this mode.
         * @return input, output, or disabled role
         */
        @Override
        public Role getRole() {
            return role;
        }
    }

    private final ModuleSetting<Integer> modeSetting = new ModuleSetting<>(MODE_SETTING_ID, Codec.INT,
            (stack, context) -> getCollectionMode(stack).ordinal(),
            (stack, mode, context) -> mode >= 0 && mode < CollectionMode.values().length,
            (stack, mode, context) -> setCollectionMode(stack, CollectionMode.fromId(mode)));
    private final ModuleSetting<Integer> rangeSetting = new ModuleSetting<>(RANGE_SETTING_ID, Codec.INT,
            (stack, context) -> getItemRange(stack),
            (stack, range, context) -> range >= MIN_ITEM_RANGE
                    && range <= Config.Machine.CATCHER_MAX_ITEM_RANGE.get(),
            (stack, range, context) -> setItemRange(stack, range));

    /** Creates the Catcher Module item.
     *
     * @param properties item properties supplied by registration
     */
    public CatcherModuleItem(Item.Properties properties) {
        super(properties);
    }

    /** Uses the successful-collection counter as the Catcher's Observer state signature.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Catcher
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Catcher Module stack
     * @return count of successfully accepted collections recorded on the stack
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return ModuleObserverEvents.getCount(moduleStack);
    }

    /** Lists module types that can serve as collection anchors or destinations.
     *
     * @return I/O, Inventory, and Tank module types
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.IO, AdjacentModuleType.INVENTORY, AdjacentModuleType.TANK);
    }

    /** Returns the Catcher's disabled, input, and output link modes.
     *
     * @return supported slot modes
     */
    @Override
    public ProcessingMode[] getSupportedModes() {
        return SlotMode.values();
    }

    /** Allows the Catcher to route to any number of linked Tank outputs.
     *
     * @return maximum integer output count, representing no configured limit
     */
    @Override
    public int getMaxTankOutputs() {
        return Integer.MAX_VALUE;
    }

    /** Restricts I/O links to input mode and storage links to output mode.
     *
     * @param mode proposed mode for the adjacent link
     * @param type type of adjacent module
     * @return whether the mode is valid for that adjacent module type
     */
    @Override
    protected boolean isModeAllowedForAdjacentModuleType(ProcessingMode mode, AdjacentModuleType type) {
        if (type == AdjacentModuleType.IO) return mode.getRole() == ProcessingMode.Role.INPUT;
        if (type == AdjacentModuleType.INVENTORY || type == AdjacentModuleType.TANK) {
            return mode.getRole() == ProcessingMode.Role.OUTPUT;
        }
        return false;
    }

    /** Adds effect-link indicators for configured I/O collection anchors.
     *
     * @param stack installed Catcher Module stack
     * @param blockEntity machine containing the Catcher
     * @param slotIndex module-grid slot containing this module
     * @return inherited indicators and valid I/O anchor indicators
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(ItemStack stack,
                                                              MachineFrameworkBlockEntity blockEntity,
                                                              int slotIndex) {
        List<ModuleFlowIndicator> indicators = new ArrayList<>(
                super.getModuleFlowIndicators(stack, blockEntity, slotIndex));
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack);
        for (GridDirection direction : GridDirection.VALUES) {
            if (modes.get(direction) != SlotMode.INPUT) continue;
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0 || getAdjacentModuleType(blockEntity, slotIndex, direction)
                    != AdjacentModuleType.IO) continue;
            indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.NONE,
                    ModuleFlowIndicator.Shape.EFFECT_LINK, SlotMode.INPUT.getColor()));
        }
        return indicators;
    }

    /** Toggles a valid adjacent I/O anchor or storage destination for the selected direction.
     *
     * @param stack installed Catcher Module stack to update
     * @param direction adjacent module-grid direction
     * @param blockEntity machine containing the Catcher
     * @param slotIndex module-grid slot containing this module
     * @param shiftHeld whether Shift was held during the interaction
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        SlotMode nextMode;
        if (adjacentType == AdjacentModuleType.IO) {
            nextMode = getSlotModes(stack).get(direction) == SlotMode.INPUT ? SlotMode.DISABLED : SlotMode.INPUT;
        } else if (adjacentType == AdjacentModuleType.INVENTORY || adjacentType == AdjacentModuleType.TANK) {
            nextMode = getSlotModes(stack).get(direction) == SlotMode.OUTPUT ? SlotMode.DISABLED : SlotMode.OUTPUT;
        } else {
            return;
        }
        setSlotMode(stack, direction, nextMode, getModuleConfigKey());
        updateStackSize(stack, true);
    }

    /** Clears link modes that no longer match their adjacent I/O or storage module types.
     *
     * @param stack installed Catcher Module stack to validate
     * @param blockEntity machine containing the Catcher
     * @param slotIndex module-grid slot containing this module
     * @return whether invalid saved direction modes were cleared
     */
    @Override
    public boolean validateDirectionConfig(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        boolean changed = super.validateDirectionConfig(stack, blockEntity, slotIndex);
        for (GridDirection direction : GridDirection.VALUES) {
            SlotMode mode = getSlotModes(stack).get(direction) instanceof SlotMode slotMode
                    ? slotMode : SlotMode.DISABLED;
            AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
            if ((adjacentType == AdjacentModuleType.IO && mode == SlotMode.OUTPUT)
                    || ((adjacentType == AdjacentModuleType.INVENTORY || adjacentType == AdjacentModuleType.TANK)
                    && mode == SlotMode.INPUT)) {
                setSlotMode(stack, direction, SlotMode.DISABLED, getModuleConfigKey());
                updateStackSize(stack, true);
                changed = true;
            }
        }
        return changed;
    }

    /** Returns the shared Catcher configuration panel descriptor.
     *
     * @return Catcher panel
     */
    @Override
    public ModulePanel getModulePanel() {
        return CatcherModulePanel.INSTANCE;
    }

    /** Declares that the Catcher center slot opens its custom configuration panel.
     *
     * @return always {@code true}
     */
    @Override
    public boolean usesCenterSlot() {
        return true;
    }

    /** Resolves the Catcher's synchronized collection-mode and item-range settings.
     *
     * @param id setting identifier to resolve
     * @return matching setting descriptor, or a setting inherited from the base module
     */
    @Override
    public @Nullable ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        if (MODE_SETTING_ID.equals(id)) return modeSetting;
        if (RANGE_SETTING_ID.equals(id)) return rangeSetting;
        return super.getModuleSetting(id);
    }

    /** Builds overview lines for configured links, collection mode, and item range.
     *
     * @param stack installed Catcher Module stack
     * @return configured direction lines followed by mode and range
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(getConfiguredDirectionSummary(stack));
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.catcher.mode",
                getCollectionMode(stack).getDisplayName()));
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.catcher.item_range", getItemRange(stack)));
        return tooltip;
    }

    /** Draws the Catcher overlay texture before shared module indicators.
     *
     * @param graphics machine configuration graphics
     * @param slot module-grid slot view
     * @param stack installed Catcher Module stack
     * @param blockEntity machine containing the Catcher
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/catcher_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Adds the Catcher marker after rendering shared configuration controls.
     *
     * @param graphics machine configuration graphics
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Catcher Module stack
     * @param blockEntity machine containing the Catcher
     * @param font GUI font
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        super.renderCustomOverlay(graphics, slotX, slotY, stack, blockEntity, font);
        graphics.drawCenteredString(font, "#", slotX + 8, slotY + 4, 0xFFFFFFFF);
    }

    /** Returns a configuration hint when the pointer is over the Catcher's center slot.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Catcher Module stack
     * @param blockEntity machine containing the Catcher
     * @param slotIndex module-grid slot containing this module
     * @return configuration hint lines or the inherited overlay tooltip
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.catcher.configure")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.catcher.configure_hint")
                            .withStyle(ChatFormatting.GRAY)
            );
        }
        return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
    }

    /** Reads the collection mode saved on a module stack, using {@link CollectionMode#BOTH} by default.
     *
     * @param stack Catcher Module stack
     * @return the configured collection mode
     */
    public CollectionMode getCollectionMode(ItemStack stack) {
        var storedMode = getCustomTag(stack, MODE_KEY);
        return storedMode.contains("Mode") ? CollectionMode.fromId(storedMode.getInt("Mode")) : CollectionMode.BOTH;
    }

    /** Returns the synchronized setting descriptor for the collection mode.
     *
     * @return the mode setting
     */
    public ModuleSetting<Integer> getModeSetting() {
        return modeSetting;
    }

    /** Saves the collection mode on the stack and refreshes its serialized module data.
     *
     * @param stack Catcher Module stack to update
     * @param mode collection mode to save
     */
    public void setCollectionMode(ItemStack stack, CollectionMode mode) {
        modifyCustomData(stack, MODE_KEY, tag -> tag.putInt("Mode", mode.ordinal()));
        updateStackSize(stack, !getCustomTag(stack, MODE_KEY).isEmpty()
                || !getCustomTag(stack, RANGE_KEY).isEmpty());
    }

    /** Reads the saved item collection radius, clamped to the current configured limits.
     *
     * @param stack Catcher Module stack
     * @return effective item collection radius
     */
    public int getItemRange(ItemStack stack) {
        int maximumRange = Math.max(MIN_ITEM_RANGE, Config.Machine.CATCHER_MAX_ITEM_RANGE.get());
        int configuredRange = getCustomTag(stack, RANGE_KEY).getInt("Range");
        return Math.clamp(configuredRange == 0 ? maximumRange : configuredRange, MIN_ITEM_RANGE, maximumRange);
    }

    /** Returns the synchronized setting descriptor for the item collection radius.
     *
     * @return the item range setting
     */
    public ModuleSetting<Integer> getItemRangeSetting() {
        return rangeSetting;
    }

    /** Saves an item collection radius after clamping it to the current configured limits.
     *
     * @param stack Catcher Module stack to update
     * @param range requested item collection radius
     */
    public void setItemRange(ItemStack stack, int range) {
        int boundedRange = Math.clamp(range, MIN_ITEM_RANGE,
                Math.max(MIN_ITEM_RANGE, Config.Machine.CATCHER_MAX_ITEM_RANGE.get()));
        modifyCustomData(stack, RANGE_KEY, tag -> tag.putInt("Range", boundedRange));
        updateStackSize(stack, !getCustomTag(stack, MODE_KEY).isEmpty()
                || !getCustomTag(stack, RANGE_KEY).isEmpty());
    }

    /** Includes saved collection mode and item range when deciding whether to show the configured marker.
     *
     * @param stack installed Catcher Module stack
     * @param context item tooltip context
     * @return whether base or Catcher-specific settings are stored
     */
    @Override
    protected boolean hasItemTooltipConfiguration(ItemStack stack, Item.TooltipContext context) {
        return super.hasItemTooltipConfiguration(stack, context)
                || !getCustomTag(stack, MODE_KEY).isEmpty()
                || !getCustomTag(stack, RANGE_KEY).isEmpty();
    }

    /** Runs server-side item and experience collection for the active Catcher module.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Catcher
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Catcher Module stack
     */
    @Override
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        CatcherEntityCollector.tick(this, serverLevel, pos, blockEntity, slotIndex, stack);
    }

}