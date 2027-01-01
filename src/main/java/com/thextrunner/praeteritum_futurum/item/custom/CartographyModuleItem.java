package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverActionEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/** Automates supported cartography-table operations across linked inventories. */
public class CartographyModuleItem extends ProcessingModuleItem
        implements IModuleRedstoneControl, IModuleObserverActionEvents {
    /** Returns configured input and output directions for the machine overview. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Direction modes supported by Cartography input and output links. */
    public enum SlotMode implements ProcessingMode {
        /** Ignores this grid direction. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls map inputs and materials from the adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        /** Sends cartography results to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a link mode with its label, color, description, and inventory role. */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the compact label displayed for this link mode. */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the color used to render this link mode. */
        @Override public int getColor() { return color; }
        /** Returns the user-facing explanation of this link mode. */
        @Override public String getDescription() { return description; }
        /** Returns the role used when resolving adjacent inventories. */
        @Override public Role getRole() { return role; }
    }

    private static final String NBT_KEY = "CartographyModes";

    /** Creates the Cartography Module item.
     *
     * @param properties item properties supplied during registration
     */
    public CartographyModuleItem(Properties properties) {
        super(properties);
    }

    /** Draws the Cartography Module face texture and inherited configuration marker.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/cartography_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Returns the CustomData key that stores this module's direction modes. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Allows two adjacent Inventory Modules to supply cartography inputs.
     *
     * @return maximum input links
     */
    @Override
    public int getMaxInputs() {
        return 2;
    }

    /** Allows one adjacent Inventory Module to receive cartography results.
     *
     * @return maximum output links
     */
    @Override
    public int getMaxOutputs() {
        return 1;
    }

    /** Lists the disabled, input, and output modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    /** Applies supported map, paper, empty-map, and glass-pane operations across linked inventories.
     *
     * @param level world containing the machine and map data
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, modes);

        List<Integer> inputSlots = resolved.inputs();
        List<Integer> outputSlots = resolved.outputs();

        if (inputSlots.size() < 2 || outputSlots.isEmpty()) return;

        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();

        // Get the two input items
        ItemStack item1 = ItemStack.EMPTY;
        ItemStack item2 = ItemStack.EMPTY;
        int slot1 = -1;
        int slot2 = -1;

        for (int inSlot : inputSlots) {
            ItemStack stackInSlot = itemHandler.getStackInSlot(inSlot);
            if (stackInSlot.isEmpty()) continue;

            if (item1.isEmpty()) {
                item1 = stackInSlot;
                slot1 = inSlot;
            } else if (item2.isEmpty()) {
                item2 = stackInSlot;
                slot2 = inSlot;
                break;
            }
        }

        if (item1.isEmpty() || item2.isEmpty()) return;

        // Cartography operations are hardcoded in vanilla - no recipe system
        // Determine which item is the map
        ItemStack mapItem;
        ItemStack otherItem;
        int mapSlot;
        int otherSlot;

        if (item1.is(Items.FILLED_MAP)) {
            mapItem = item1;
            otherItem = item2;
            mapSlot = slot1;
            otherSlot = slot2;
        } else if (item2.is(Items.FILLED_MAP)) {
            mapItem = item2;
            otherItem = item1;
            mapSlot = slot2;
            otherSlot = slot1;
        } else {
            return; // No map found
        }

        if (!hasEmptyMapOutput(itemHandler, outputSlots, mapSlot, otherSlot)) return;

        // Cartography operations are hardcoded in vanilla - no recipe system
        // Case 1: Map + Paper = Zoom out map
        if (otherItem.is(Items.PAPER)) {
            ItemStack result = zoomOutMap(level, mapItem);
            if (result == null || result.isEmpty()) return;
            if (processSingleOutput(itemHandler, outputSlots, mapSlot, otherSlot, result)) {
                ModuleSoundHelper.play(level, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
                ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
            }
        }
        // Case 2: Map + Empty Map = Clone map (original map is preserved)
        else if (otherItem.is(Items.MAP)) {
            ItemStack cloned = cloneMap(level, mapItem);
            if (cloned == null || cloned.isEmpty()) return;
            // For cloning, consume only the empty map; the original map stays
            // Output the cloned map
            for (int outSlot : outputSlots) {
                if (outSlot == mapSlot || outSlot == otherSlot) continue;

                ItemStack currentOut = itemHandler.getStackInSlot(outSlot);

                if (currentOut.isEmpty()) {
                    itemHandler.setStackInSlot(outSlot, cloned);
                    itemHandler.extractItem(otherSlot, 1, false);
                    ModuleSoundHelper.play(level, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
                    ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
                    return;
                } else if (ItemStack.isSameItemSameComponents(currentOut, cloned) && currentOut.getCount() < currentOut.getMaxStackSize()) {
                    currentOut.grow(cloned.getCount());
                    itemHandler.extractItem(otherSlot, 1, false);
                    ModuleSoundHelper.play(level, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
                    return;
                }
            }
        }
        // Case 3: Map + Glass Pane = Lock map
        else if (otherItem.is(Items.GLASS_PANE)) {
            ItemStack result = lockMap(level, mapItem);
            if (result == null || result.isEmpty()) return;
            if (processSingleOutput(itemHandler, outputSlots, mapSlot, otherSlot, result)) {
                ModuleSoundHelper.play(level, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
                ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
            }
        }
    }

    /** Commits a single-result operation by placing output before consuming both inputs.
     *
     * @param itemHandler machine inventory handler
     * @param outputSlots linked output slot indices
     * @param mapSlot slot containing the input map
     * @param otherSlot slot containing the map material
     * @param result completed cartography result
     * @return whether the result was inserted and both inputs consumed
     */
    private boolean processSingleOutput(ItemStackHandler itemHandler, List<Integer> outputSlots, int mapSlot,
                                        int otherSlot, ItemStack result) {
        for (int outSlot : outputSlots) {
            if (outSlot == mapSlot || outSlot == otherSlot) continue;

            ItemStack currentOut = itemHandler.getStackInSlot(outSlot);

            if (currentOut.isEmpty()) {
                itemHandler.setStackInSlot(outSlot, result);
                itemHandler.extractItem(mapSlot, 1, false);
                itemHandler.extractItem(otherSlot, 1, false);
                return true;
            } else if (ItemStack.isSameItemSameComponents(currentOut, result) && currentOut.getCount() < currentOut.getMaxStackSize()) {
                currentOut.grow(result.getCount());
                itemHandler.extractItem(mapSlot, 1, false);
                itemHandler.extractItem(otherSlot, 1, false);
                return true;
            }
        }
        return false;
    }

    /** Checks whether a linked output other than the two input slots is empty.
     *
     * @param itemHandler machine inventory handler
     * @param outputSlots linked output slot indices
     * @param mapSlot slot containing the input map
     * @param otherSlot slot containing the second input
     * @return whether an eligible output slot is empty
     */
    private boolean hasEmptyMapOutput(ItemStackHandler itemHandler, List<Integer> outputSlots,
                                      int mapSlot, int otherSlot) {
        for (int outSlot : outputSlots) {
            if (outSlot == mapSlot || outSlot == otherSlot) continue;
            if (itemHandler.getStackInSlot(outSlot).isEmpty()) return true;
        }
        return false;
    }

    /** Creates a new map scaled out by one level when the source map can be enlarged.
     *
     * @param level world containing the map data
     * @param map filled map stack to scale
     * @return scaled filled map, or {@code null} if its map data is unavailable or already max-scaled
     */
    @Nullable
    private ItemStack zoomOutMap(Level level, ItemStack map) {
        net.minecraft.world.level.saveddata.maps.MapId mapId = map.get(DataComponents.MAP_ID);
        if (mapId == null) return null;

        MapItemSavedData sourceData = level.getMapData(mapId);
        if (sourceData == null) return null;

        // Check if already at max zoom level (scale 4 = 1:16)
        if (sourceData.scale >= 4) return null;

        // Use the scaled() method to create a zoomed-out copy
        MapItemSavedData scaledData = sourceData.scaled();

        net.minecraft.world.level.saveddata.maps.MapId newMapId = level.getFreeMapId();
        level.setMapData(newMapId, scaledData);
        scaledData.setDirty();

        ItemStack result = new ItemStack(Items.FILLED_MAP);
        result.set(DataComponents.MAP_ID, newMapId);
        return result;
    }

    /** Creates an independent map-data copy under a newly allocated map ID.
     *
     * @param level server world containing the source map
     * @param sourceMap filled map stack to clone
     * @return cloned filled map, or {@code null} when the world or source data is unavailable
     */
    @Nullable
    private ItemStack cloneMap(Level level, ItemStack sourceMap) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel)) return null;

        net.minecraft.world.level.saveddata.maps.MapId sourceMapId = sourceMap.get(DataComponents.MAP_ID);
        if (sourceMapId == null) return null;

        MapItemSavedData sourceData = level.getMapData(sourceMapId);
        if (sourceData == null) return null;

        // Create a new map with the same data
        net.minecraft.world.level.saveddata.maps.MapId newMapId = level.getFreeMapId();

        // Save the source data to a tag and load it as a new map
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        sourceData.save(tag, level.registryAccess());

        MapItemSavedData cloneData = MapItemSavedData.load(tag, level.registryAccess());
        cloneData.setDirty();

        level.setMapData(newMapId, cloneData);

        ItemStack result = new ItemStack(Items.FILLED_MAP);
        result.set(DataComponents.MAP_ID, newMapId);
        return result;
    }

    /** Creates a new locked map copy that no longer updates with world changes.
     *
     * @param level world containing the source map
     * @param map filled map stack to lock
     * @return locked filled map, or {@code null} when its map data is unavailable
     */
    @Nullable
    private ItemStack lockMap(Level level, ItemStack map) {
        net.minecraft.world.level.saveddata.maps.MapId mapId = map.get(DataComponents.MAP_ID);
        if (mapId == null) return null;

        MapItemSavedData sourceData = level.getMapData(mapId);
        if (sourceData == null) return null;

        // Use the locked() method to create a locked copy
        MapItemSavedData lockedData = sourceData.locked();

        net.minecraft.world.level.saveddata.maps.MapId newMapId = level.getFreeMapId();
        level.setMapData(newMapId, lockedData);
        lockedData.setDirty();

        ItemStack result = new ItemStack(Items.FILLED_MAP);
        result.set(DataComponents.MAP_ID, newMapId);
        return result;
    }
}
