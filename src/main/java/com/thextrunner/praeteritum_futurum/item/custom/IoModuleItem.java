package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.CyclingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.MachineFluidHandler;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.api.module.IFluidHandlerModule;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleIoFacePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Routes item and fluid transfers through machine faces configured for input, output, or open access. */
public class IoModuleItem extends LogisticsModuleItem implements IModuleIoHandler, IModuleAnalogOutput {
    private static final ResourceLocation REDSTONE_LINK_ICON = ResourceLocation.fromNamespaceAndPath(
            PraeteritumFuturumMod.MODID, "textures/gui/redstone/control_bolt.png");

    /** Creates an I/O Module with the supplied item properties.
     *
     * @param properties item registration properties
     */
    public IoModuleItem(Properties properties) {
        super(properties);
    }

    /** Returns the configured face modes when at least one face permits transfers. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        if (getFaceModes(stack).values().stream().noneMatch(mode -> mode != FaceMode.DISABLED)) {
            return List.of();
        }
        return getFaceConfigurationTooltip(stack);
    }

    /** Builds a color-coded summary of each relative face and its current transfer mode. */
    private List<Component> getFaceConfigurationTooltip(ItemStack stack) {
        Map<RelativeSide, FaceMode> modes = getFaceModes(stack);
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.face_configurations")
                .withStyle(ChatFormatting.GRAY));
        for (Map.Entry<RelativeSide, FaceMode> entry : modes.entrySet()) {
            FaceMode mode = entry.getValue();
            ChatFormatting color = switch (mode) {
                case DISABLED -> ChatFormatting.DARK_GRAY;
                case INPUT -> ChatFormatting.BLUE;
                case OUTPUT -> ChatFormatting.RED;
                case OPEN -> ChatFormatting.DARK_PURPLE;
            };
            tooltip.add(Component.translatable("tooltip.praeteritum_futurum.face_configuration_entry",
                    relativeSideName(entry.getKey()), Component.translatable("module.praeteritum_futurum.io_module.face_mode." +
                            mode.name().toLowerCase(java.util.Locale.ROOT)))
                    .withStyle(color));
        }
        return tooltip;
    }

    /**
     * Renders the background overlay texture on top of the module slot in the GUI.
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/io_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
    }

    /**
     * Defines the bounding box area that triggers the inline configuration overlay when interacting with the slot.
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)
                || isWithinBounds(mouseX, mouseY, slotX, slotY - 18, 16, 16)
                || isWithinBounds(mouseX, mouseY, slotX, slotY + 18, 16, 16)
                || isWithinBounds(mouseX, mouseY, slotX - 18, slotY, 16, 16)
                || isWithinBounds(mouseX, mouseY, slotX + 18, slotY, 16, 16)
                || isWithinBounds(mouseX, mouseY, slotX + 36, slotY, 16, 16)
                || isCloseButton(mouseX, mouseY, slotX, slotY);
    }

    /**
     * Determines which relative side button the player clicked in the overlay UI.
     */
    private RelativeSide getIoClickedRelativeSide(int slotX, int slotY, double mx, double my) {
        if (isWithinBounds(mx, my, slotX, slotY, 16, 16)) return RelativeSide.FRONT;
        if (isWithinBounds(mx, my, slotX, slotY - 18, 16, 16)) return RelativeSide.UP;
        if (isWithinBounds(mx, my, slotX, slotY + 18, 16, 16)) return RelativeSide.DOWN;
        if (isWithinBounds(mx, my, slotX - 18, slotY, 16, 16)) return RelativeSide.LEFT;
        if (isWithinBounds(mx, my, slotX + 18, slotY, 16, 16)) return RelativeSide.RIGHT;
        if (isWithinBounds(mx, my, slotX + 36, slotY, 16, 16)) return RelativeSide.BACK;
        return null;
    }

    /**
     * Specifies that IO modules use an inline UI overlay rather than opening a separate menu screen.
     */
    @Override
    public boolean opensInlineOverlay() {
        return true;
    }

    /**
     * Hides underlying container slots when the configuration overlay is open to prevent accidental item clicks.
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.MACHINE_FRAMEWORK);
    }

    /** Checks whether a slot is covered by the overlay for a machine grid with the supplied row count.
     *
     * @param configuringSlotIndex grid slot containing the configuring module
     * @param targetSlotIndex grid slot whose visibility is checked
     * @param gridRows number of rows in the machine grid
     * @return whether the target slot should be hidden
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, int gridRows) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.forRows(gridRows));
    }

    /** Hides this module, adjacent slots, and the extra overlay area within the current grid layout.
     *
     * @param configuringSlotIndex grid slot containing the configuring module
     * @param targetSlotIndex grid slot whose visibility is checked
     * @param gridLayout machine layout defining valid slots and adjacency
     * @return whether the target slot should be hidden
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, MachineGridLayout gridLayout) {
        if (gridLayout == null || !gridLayout.containsSlot(configuringSlotIndex)
                || !gridLayout.containsSlot(targetSlotIndex)) return false;
        int col = gridLayout.columnOf(configuringSlotIndex);

        if (targetSlotIndex == configuringSlotIndex) return true;
        for (GridDirection direction : GridDirection.VALUES) {
            if (gridLayout.getAdjacentSlotIndex(configuringSlotIndex, direction) == targetSlotIndex) return true;
        }
        return col < gridLayout.columns() - 2 && targetSlotIndex == configuringSlotIndex + 2
                || col > 1 && targetSlotIndex == configuringSlotIndex - 2;
    }

    /**
     * Renders the interactive configuration overlay buttons around the module slot.
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, Font font) {
        Map<RelativeSide, FaceMode> modes = getFaceModes(stack);

        // Draw textless textured face buttons for each relative side
        drawConfigButton(graphics, slotX, slotY, modes.get(RelativeSide.FRONT), RelativeSide.FRONT, blockEntity);
        drawConfigButton(graphics, slotX, slotY - 18, modes.get(RelativeSide.UP), RelativeSide.UP, blockEntity);
        drawConfigButton(graphics, slotX, slotY + 18, modes.get(RelativeSide.DOWN), RelativeSide.DOWN, blockEntity);
        drawConfigButton(graphics, slotX - 18, slotY, modes.get(RelativeSide.LEFT), RelativeSide.LEFT, blockEntity);
        drawConfigButton(graphics, slotX + 18, slotY, modes.get(RelativeSide.RIGHT), RelativeSide.RIGHT, blockEntity);
        drawConfigButton(graphics, slotX + 36, slotY, modes.get(RelativeSide.BACK), RelativeSide.BACK, blockEntity);

        // Draw the close button in the slot two positions to the left of center.
        drawCloseButton(graphics, font, slotX - 18, slotY + 18);
    }

    /** Returns face-mode details for the hovered face button, or inherited overlay tooltips.
     *
     * @param mouseX cursor x-coordinate
     * @param mouseY cursor y-coordinate
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return tooltip lines for the hovered overlay control
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        List<Component> baseTooltip = super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY,
                stack, blockEntity, slotIndex);
        if (!baseTooltip.isEmpty()) return baseTooltip;

        RelativeSide side = getIoClickedRelativeSide(slotX, slotY, mouseX, mouseY);
        if (side == null) return List.of();

        FaceMode mode = getFaceModes(stack).get(side);
        return List.of(
                Component.translatable("tooltip.praeteritum_futurum.machine_face",
                        relativeSideName(side)).withStyle(ChatFormatting.AQUA),
                tooltipValue("tooltip.praeteritum_futurum.label.mode",
                        Component.translatable("module.praeteritum_futurum.io_module.face_mode." +
                                mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()),
                Component.translatable("module.praeteritum_futurum.io_module.face_mode." +
                        mode.name().toLowerCase(java.util.Locale.ROOT) + ".description")
                        .withStyle(ChatFormatting.GRAY),
                tooltipHint("tooltip.praeteritum_futurum.cycle_hint")
        );
    }

    /**
     * Checks if the user clicked the close button on the overlay menu.
     * The IO Module places the close button in the slot two positions to the left of center.
     */
    @Override
    public boolean isCloseButton(double mouseX, double mouseY, int slotX, int slotY) {
        // The close button is drawn in the slot two positions to the left of the module.
        return isWithinBounds(mouseX, mouseY, slotX - 36, slotY, 16, 16);
    }

    /**
     * Renders an individual relative face configuration button using the machine face textures
     * and a small color marker for its configured mode.
     */
    private void drawConfigButton(GuiGraphics graphics, int x, int y, FaceMode mode, RelativeSide side,
                                  MachineFrameworkBlockEntity blockEntity) {
        Minecraft mc = Minecraft.getInstance();

        TextureAtlasSprite frameSprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(getGuiFrameTextureLocation(blockEntity));
        TextureAtlasSprite faceSprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(getGuiFaceTextureLocation(blockEntity, side));

        graphics.blit(x, y, 0, 16, 16, frameSprite, 1.0f, 1.0f, 1.0f, 1.0f);
        graphics.blit(x + 3, y + 3, 0, 10, 10, faceSprite, 1.0f, 1.0f, 1.0f, 1.0f);

        if (mode != null && mode != FaceMode.DISABLED) {
            int markerSize = mode == FaceMode.INPUT ? 8 : 6;
            int markerOffset = (16 - markerSize) / 2;
            graphics.fill(x + markerOffset, y + markerOffset,
                    x + markerOffset + markerSize, y + markerOffset + markerSize, mode.getColor());
        }
    }

    /** Selects the frame texture matching the machine tier.
     *
     * @param blockEntity machine whose tier determines the texture, or {@code null} for the standard tier
     * @return texture location for the I/O overlay frame
     */
    public static ResourceLocation getGuiFrameTextureLocation(MachineFrameworkBlockEntity blockEntity) {
        String textureName = blockEntity != null
                && blockEntity.getBlockState().is(ModBlocks.ADVANCED_FRAMEWORK.get())
                ? "advanced_framework_frame" : "frame";
        return ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "block/" + textureName);
    }

    /** Selects the face texture matching a relative side and machine tier.
     *
     * @param blockEntity machine whose tier determines the texture, or {@code null} for the standard tier
     * @param side relative machine side to render
     * @return texture location for the selected face
     */
    public static ResourceLocation getGuiFaceTextureLocation(MachineFrameworkBlockEntity blockEntity,
                                                              RelativeSide side) {
        String textureName = side.name().toLowerCase(java.util.Locale.ROOT);
        if (blockEntity != null && blockEntity.getBlockState().is(ModBlocks.ADVANCED_FRAMEWORK.get())) {
            textureName = "advanced_framework_" + textureName;
        }
        return ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "block/" + textureName);
    }

    /** Does nothing because I/O configuration is performed by the machine's inline overlay.
     *
     * @param player player requesting module configuration
     * @param moduleStack configured I/O Module stack
     * @param slotIndex module-grid slot containing the module
     * @param blockPos machine position
     */
    @Override
    public void openConfiguration(ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos) {
        // Client-side overlay handled via screen state
    }

    /**
     * Handles mouse clicks on the configuration overlay, cycles the face mode, updates NBT, and syncs via packet.
     */
    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex, net.minecraft.client.Minecraft minecraft) {
        RelativeSide clickedSide = getIoClickedRelativeSide(slotX, slotY, mouseX, mouseY);
        if (clickedSide != null) {
            if (minecraft.player != null) {
                minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
            }
            Map<RelativeSide, FaceMode> modes = getFaceModes(stack);
            FaceMode nextMode = isShiftHeld() ? modes.get(clickedSide).previous() : modes.get(clickedSide).next();
            setFaceMode(stack, clickedSide, nextMode);

            PacketDistributor.sendToServer(new ServerboundToggleIoFacePacket(slotIndex, clickedSide, blockEntity.getBlockPos(), isShiftHeld()));
        }
    }

    /**
     * Provides an item handler for external pipes and automation based on configured relative side modes.
     */
    @Override
    public @Nullable IItemHandlerModifiable getItemHandlerForSide(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side) {
        if (blockEntity == null) return null;

        Direction machineFacing = Direction.NORTH;
        if (blockEntity.getBlockState().hasProperty(MachineFrameworkBlock.FACING)) {
            machineFacing = blockEntity.getBlockState().getValue(MachineFrameworkBlock.FACING);
        }
        RelativeSide relSide = RelativeSide.fromWorldDirection(side, machineFacing);

        Map<RelativeSide, FaceMode> modes = getFaceModes(stack);
        FaceMode mode = modes.get(relSide);

        if (mode == null || mode == FaceMode.DISABLED) {
            return null;
        }

        int[] adjacentIndices = blockEntity.getAdjacentSlots(slotIndex);
        List<IItemHandlerModifiable> handlers = new ArrayList<>();

        for (int adj : adjacentIndices) {
            ItemStack adjModule = blockEntity.getModuleHandler().getStackInSlot(adj);
            if (adjModule.is(com.thextrunner.praeteritum_futurum.item.ModItems.INVENTORY_MODULE.get())) {
                handlers.add(new FilteredSingleSlotItemHandler(blockEntity.getInventoryHandler(), adj,
                        blockEntity, slotIndex, stack, relSide));
            }
        }

        if (handlers.isEmpty()) {
            return null;
        }

        return new CombinedInvWrapper(handlers.toArray(new IItemHandlerModifiable[0]));
    }

    /** Returns an aggregate fluid handler for adjacent fluid modules exposed through this world side.
     * The configured face mode determines whether the aggregate accepts fills, drains, or both.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine owning this I/O Module
     * @param slotIndex I/O Module grid slot
     * @param stack installed I/O Module stack
     * @param side world side requested by external automation
     * @return side-filtered aggregate handler, or {@code null} when no adjacent fluid storage is exposed
     */
    public @Nullable IFluidHandler getFluidHandlerForSide(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack,
            Direction side) {
        if (blockEntity == null || side == null) return null;

        Direction machineFacing = blockEntity.getBlockState().hasProperty(MachineFrameworkBlock.FACING)
                ? blockEntity.getBlockState().getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;
        RelativeSide relativeSide = RelativeSide.fromWorldDirection(side, machineFacing);
        FaceMode mode = getFaceModes(stack).get(relativeSide);
        if (mode == null || mode == FaceMode.DISABLED) return null;

        List<IFluidHandler> handlers = new ArrayList<>();
        Set<Integer> tankBankIds = new HashSet<>();
        for (int adjacentSlot : blockEntity.getAdjacentSlots(slotIndex)) {
            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (!(adjacentStack.getItem() instanceof IFluidHandlerModule fluidModule)) continue;
            if (adjacentStack.getItem() instanceof TankModuleItem
                    && !tankBankIds.add(TankModuleItem.getTankBankIdentity(level, blockEntity, adjacentSlot))) {
                continue;
            }
            IFluidHandler handler = fluidModule.getFluidHandlerForSide(
                    level, pos, blockEntity, adjacentSlot, adjacentStack, side);
            if (handler != null) handlers.add(handler);
        }

        if (handlers.isEmpty()) return null;
        boolean allowFill = mode == FaceMode.INPUT || mode == FaceMode.OPEN;
        boolean allowDrain = mode == FaceMode.OUTPUT || mode == FaceMode.OPEN;
        return new MachineFluidHandler(handlers, allowFill, allowDrain);
    }

    /** Wraps one inventory slot with the current I/O face permissions and adjacent filter policy. */
    public static class FilteredSingleSlotItemHandler extends com.thextrunner.praeteritum_futurum.inventory.SingleSlotItemHandler {
        private final MachineFrameworkBlockEntity blockEntity;
        private final int ioModuleSlot;
        private final int targetSlot;
        private final ItemStack ioModuleStack;
        private final RelativeSide relativeSide;

        /** Wraps one machine inventory slot with the I/O Module's adjacent filter policy.
         *
         * @param itemHandler backing machine inventory handler
         * @param slot inventory slot exposed by this wrapper
         * @param blockEntity machine containing the I/O and inventory modules
         * @param ioModuleSlot I/O Module grid slot whose transfer policy applies
         * @param ioModuleStack installed I/O Module stack whose live mode is checked
         * @param relativeSide configured face corresponding to the exposed world side
         */
        public FilteredSingleSlotItemHandler(IItemHandlerModifiable itemHandler, int slot,
                                             MachineFrameworkBlockEntity blockEntity, int ioModuleSlot,
                                             ItemStack ioModuleStack, RelativeSide relativeSide) {
            super(itemHandler, slot);
            this.blockEntity = blockEntity;
            this.ioModuleSlot = ioModuleSlot;
            this.targetSlot = slot;
            this.ioModuleStack = ioModuleStack;
            this.relativeSide = relativeSide;
        }

        /** Resolves the face mode only while the captured I/O and Inventory Modules remain installed.
         *
         * @return current configured face mode, or {@link FaceMode#DISABLED} for a stale exposure
         */
        private FaceMode getCurrentFaceMode() {
            if (ioModuleSlot < 0 || ioModuleSlot >= blockEntity.getModuleHandler().getSlots()
                    || blockEntity.getModuleHandler().getStackInSlot(ioModuleSlot) != ioModuleStack
                    || targetSlot < 0 || targetSlot >= blockEntity.getModuleHandler().getSlots()
                    || !blockEntity.getModuleHandler().getStackInSlot(targetSlot)
                    .is(ModItems.INVENTORY_MODULE.get())
                    || !(ioModuleStack.getItem() instanceof IoModuleItem ioModule)) {
                return FaceMode.DISABLED;
            }
            return ioModule.getFaceModes(ioModuleStack).getOrDefault(relativeSide, FaceMode.DISABLED);
        }

        /** Checks whether the captured face currently allows external insertion.
         *
         * @return whether the face is in {@code INPUT} or {@code OPEN} mode
         */
        private boolean allowsInsertion() {
            FaceMode mode = getCurrentFaceMode();
            return mode == FaceMode.INPUT || mode == FaceMode.OPEN;
        }

        /** Checks whether the captured face currently allows external extraction.
         *
         * @return whether the face is in {@code OUTPUT} or {@code OPEN} mode
         */
        private boolean allowsExtraction() {
            FaceMode mode = getCurrentFaceMode();
            return mode == FaceMode.OUTPUT || mode == FaceMode.OPEN;
        }

        /** Prevents direct mutable-handler writes from bypassing face direction permissions.
         *
         * @param slot wrapper slot index
         * @param stack replacement stack
         */
        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (slot != 0) return;
            if (stack.isEmpty()) {
                if (allowsExtraction()) super.setStackInSlot(slot, stack);
                return;
            }
            if (allowsInsertion() && (allowsExtraction() || getStackInSlot(slot).isEmpty())
                    && !FilterModuleItem.isItemBlockedByFilters(blockEntity, stack, ioModuleSlot, targetSlot)) {
                super.setStackInSlot(slot, stack);
            }
        }

        /** Rejects insertion when the I/O Module's filter blocks the offered item.
         *
         * @param slot wrapper slot index
         * @param stack offered item stack
         * @param simulate whether to simulate without changing inventory state
         * @return the uninserted remainder, or an empty stack when accepted
         */
        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (!allowsInsertion()
                    || FilterModuleItem.isItemBlockedByFilters(blockEntity, stack, ioModuleSlot, this.targetSlot)) {
                return stack;
            }
            return super.insertItem(slot, stack, simulate);
        }

        /** Prevents extraction unless the current face mode permits output.
         *
         * @param slot wrapper slot index
         * @param amount maximum amount to extract
         * @param simulate whether to simulate without changing inventory state
         * @return extracted stack, or empty when extraction is disallowed
         */
        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return allowsExtraction() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        /** Reports insertion validity only when the current face mode and item filters allow it.
         *
         * @param slot wrapper slot index
         * @param stack offered item stack
         * @return whether the stack may be inserted through this face
         */
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return allowsInsertion()
                    && !FilterModuleItem.isItemBlockedByFilters(blockEntity, stack, ioModuleSlot, targetSlot)
                    && super.isItemValid(slot, stack);
        }
    }

    /**
     * Enum representing the operational state of an individual machine face.
     */
    public enum FaceMode implements CyclingMode<FaceMode> {
        /** Disables transfers through the face. */
        DISABLED(0, 0xFF555555),
        /** Allows transfers from the adjacent handler into the machine. */
        INPUT(1, 0xFF3366CC),
        /** Allows transfers from the machine to the adjacent handler. */
        OUTPUT(2, 0xFFCC3333),
        /** Allows transfers in both directions. */
        OPEN(3, 0xFF9933CC);

        private final int id;
        private final int color;

        /** Creates a face mode with its serialized ID and display color. */
        FaceMode(int id, int color) {
            this.id = id;
            this.color = color;
        }

        /** Returns the fixed display color assigned to this face mode.
         *
         * @return packed ARGB color
         */
        public int getColor() {
            return color;
        }

        /** Returns the fixed display color for this mode; the time value is unused.
         *
         * @param time animation time supplied by the mode-color interface
         * @return packed ARGB color
         */
        public int getDynamicColor(long time) {
            return color;
        }

        /** Decodes a saved face-mode ID, defaulting unknown values to disabled.
         *
         * @param id serialized mode ID
         * @return decoded mode, or {@link #DISABLED} when the ID is unknown
         */
        public static FaceMode fromId(int id) {
            for (FaceMode mode : values()) {
                if (mode.id == id) return mode;
            }
            return DISABLED;
        }

        /** Returns the next face mode in the cycling order. */
        @Override public FaceMode next() {
            return values()[(this.ordinal() + 1) % values().length];
        }

        /** Returns the preceding face mode in the cycling order. */
        @Override public FaceMode previous() {
            return values()[(this.ordinal() - 1 + values().length) % values().length];
        }
    }

    /**
     * Writes face configuration state for a specific relative side back into the module item's NBT data.
     *
     * @param stack I/O Module stack to update
     * @param side relative machine side whose mode changes
     * @param mode mode to store for that side
     */
    public static void setFaceMode(ItemStack stack, RelativeSide side, FaceMode mode) {
        modifyCustomData(stack, "FaceModes", facesTag -> facesTag.putInt(side.name().toLowerCase(), mode.id));

        boolean hasConfig = false;
        CompoundTag customData = getCustomTag(stack, "FaceModes");
        for (RelativeSide s : RelativeSide.values()) {
            if (customData.contains(s.name().toLowerCase()) && customData.getInt(s.name().toLowerCase()) != 0) {
                hasConfig = true;
                break;
            }
        }
        updateStackSize(stack, hasConfig);
    }

    /**
     * Gets the machine data channel used to expose redstone strength for a relative face.
     * The channel mapping is kept explicit so enum reordering cannot change the data contract.
     *
     * @param side relative machine face
     * @return status channel index assigned to the face
     */
    public static int getRedstoneSignalChannel(RelativeSide side) {
        return switch (side) {
            case FRONT -> 0;
            case BACK -> 1;
            case LEFT -> 2;
            case RIGHT -> 3;
            case UP -> 4;
            case DOWN -> 5;
        };
    }

    /** Returns the strongest redstone signal currently recorded for any relative face.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed module stack
     * @return strongest stored face signal clamped to the comparator range, or zero for an invalid context
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return 0;
        int strongestSignal = 0;
        for (RelativeSide side : RelativeSide.values()) {
            strongestSignal = Math.max(strongestSignal,
                    blockEntity.getModuleData(slotIndex, getRedstoneSignalChannel(side)));
        }
        return Math.clamp(strongestSignal, 0, 15);
    }

    /** Reads each relative face's mode from the module stack, defaulting missing entries to disabled.
     *
     * @param stack installed I/O Module stack
     * @return a complete relative-side-to-mode mapping
     */
    @Override
    public Map<RelativeSide, FaceMode> getFaceModes(ItemStack stack) {
        Map<RelativeSide, FaceMode> modes = new EnumMap<>(RelativeSide.class);
        CompoundTag facesTag = getCustomTag(stack, "FaceModes");
        for (RelativeSide side : RelativeSide.values()) {
            if (facesTag.contains(side.name().toLowerCase())) {
                modes.put(side, FaceMode.fromId(facesTag.getInt(side.name().toLowerCase())));
            } else {
                modes.put(side, FaceMode.DISABLED);
            }
        }
        return modes;
    }

    /** Describes item/fluid transfer paths and enabled redstone-control links around this module.
     *
     * @param stack installed I/O Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return flow and signal-link indicators for adjacent grid positions
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        boolean pullsItems = false;
        boolean pushesItems = false;
        boolean hasRedstoneInputFace = false;
        for (FaceMode mode : getFaceModes(stack).values()) {
            pullsItems |= mode == FaceMode.INPUT || mode == FaceMode.OPEN;
            pushesItems |= mode == FaceMode.OUTPUT || mode == FaceMode.OPEN;
            hasRedstoneInputFace |= mode == FaceMode.INPUT || mode == FaceMode.OPEN;
        }
        if (!pullsItems && !pushesItems) {
            return List.of();
        }

        ModuleFlowIndicator.FlowDirection flowDirection;
        ModuleFlowIndicator.Shape shape;
        int color;
        if (pullsItems && pushesItems) {
            flowDirection = ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE;
            shape = ModuleFlowIndicator.Shape.DOUBLE_ARROW;
            color = FaceMode.OPEN.getColor();
        } else if (pullsItems) {
            flowDirection = ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE;
            shape = ModuleFlowIndicator.Shape.ARROW;
            color = FaceMode.INPUT.getColor();
        } else {
            flowDirection = ModuleFlowIndicator.FlowDirection.INTO_MODULE;
            shape = ModuleFlowIndicator.Shape.ARROW;
            color = FaceMode.OUTPUT.getColor();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) {
                continue;
            }

            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            GridDirection controlDirection = getOppositeGridDirection(direction);
            if (hasRedstoneInputFace
                    && adjacentStack.getItem() instanceof BaseModuleItem controlledModule
                    && controlledModule.supportsRedstoneControl()
                    && controlledModule.getRedstoneControlMode(adjacentStack) != RedstoneControlMode.IGNORE
                    && controlledModule.isRedstoneControlSourceEnabled(adjacentStack, controlDirection)) {
                indicators.add(new ModuleFlowIndicator(direction,
                        ModuleFlowIndicator.FlowDirection.NONE,
                        ModuleFlowIndicator.Shape.SIGNAL_LINK, 0xFFFF2020, REDSTONE_LINK_ICON));
            }
            if (blockEntity.hasInventoryModule(adjacentSlot)
                    || adjacentStack.is(ModItems.TANK_MODULE.get())) {
                indicators.add(new ModuleFlowIndicator(direction, flowDirection, shape, color));
            }
        }
        return indicators;
    }

    /** Maps a grid direction to the direction an adjacent module uses to face this module. */
    private static GridDirection getOppositeGridDirection(GridDirection direction) {
        return switch (direction) {
            case UP -> GridDirection.DOWN;
            case DOWN -> GridDirection.UP;
            case LEFT -> GridDirection.RIGHT;
            case RIGHT -> GridDirection.LEFT;
        };
    }

    /** Leaves the per-module tick empty because the framework invokes the I/O transfer passes separately. */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        // Left empty intentionally: automation is handled via explicit framework pass execution
    }

    /** Pulls items and fluids from world faces configured as inputs.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with its face configuration
     */
    @Override
    public void tickInputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        if (level.isClientSide()) return;

        BlockState state = level.getBlockState(pos);
        Direction machineFacing = state.hasProperty(MachineFrameworkBlock.FACING)
                ? state.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;

        Map<RelativeSide, FaceMode> modes = getFaceModes(stack);
        for (Map.Entry<RelativeSide, FaceMode> entry : modes.entrySet()) {
            if (entry.getValue() == FaceMode.INPUT) {
                Direction worldDir = entry.getKey().toWorldDirection(machineFacing);
                blockEntity.pullItemsFromSide(slotIndex, worldDir);
                blockEntity.pullFluidsFromSide(slotIndex, worldDir);
            }
        }
    }

    /** Pushes items and fluids to world faces configured as outputs.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with its face configuration
     */
    @Override
    public void tickOutputs(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        if (level.isClientSide()) return;

        BlockState state = level.getBlockState(pos);
        Direction machineFacing = state.hasProperty(MachineFrameworkBlock.FACING)
                ? state.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;

        Map<RelativeSide, FaceMode> modes = getFaceModes(stack);
        for (Map.Entry<RelativeSide, FaceMode> entry : modes.entrySet()) {
            if (entry.getValue() == FaceMode.OUTPUT) {
                Direction worldDir = entry.getKey().toWorldDirection(machineFacing);
                blockEntity.pushItemsToSide(slotIndex, worldDir);
                blockEntity.pushFluidsToSide(slotIndex, worldDir);
            }
        }
    }

}