package com.thextrunner.praeteritum_futurum.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.client.GhostItemRenderer;
import com.thextrunner.praeteritum_futurum.client.RedstoneKeyMappings;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuitState;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.InventoryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.network.ServerboundRedstoneConfigPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom screen for the Redstone Module circuit editor.
 * <p>
 * This is the Render Layer in the three-layer architecture. It reads from the server-synced
 * {@link RedstoneCircuitState} snapshot to display overlays, tooltips, and visual indicators.
 * It does not run circuit simulation or access inventory slots directly for logic purposes.
 * <p>
 * <b>Three-Layer Architecture:</b>
 * <ul>
 *   <li><b>Inventory Layer</b> — {@link com.thextrunner.praeteritum_futurum.screen.RedstoneConfigMenu}
 *   stores ItemStacks in 54 slots</li>
 *   <li><b>Logic Layer</b> — {@link com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit}
 *   runs propagation on the server and creates a state snapshot</li>
 *   <li><b>Render Layer (this class)</b> — reads from {@link #serverCircuitState} for all display data</li>
 * </ul>
 * <p>
 * <b>Data flow:</b> The server sends a {@link com.thextrunner.praeteritum_futurum.network.ClientboundRedstoneCircuitStatePacket}
 * after circuit evaluations and component changes. Untimed circuits may be evaluated only at the
 * configured interval, while scheduled transitions and configuration actions can trigger updates sooner.
 * The packet handler calls
 * {@link #setServerCircuitState(RedstoneCircuitState)} to update the stored state.
 * This screen reads from that state for rendering overlays and tooltips.
 * If no server state has been received yet (first frame), the grid shows nothing.
 * <p>
 * Extends GenericModuleConfigScreen to inherit the standard back button and background rendering.
 * Uses a double-chest layout for the 54-slot (9×6) grid.
 * <p>
 * Visual indicators include:
 * <ul>
 *   <li>Component overlays (including cropped vanilla material textures for buttons)</li>
 *   <li>Directional artwork for repeaters, comparators, observers, and attachable components</li>
 *   <li>A dark bar overlay on side-locked repeaters</li>
 *   <li>Custom tooltips showing signal strength, input/output, and lock state</li>
 * </ul>
 * <p>
 * Third-party modules can similarly extend GenericModuleConfigScreen
 * to add their own custom UI overlays.
 */
public class RedstoneConfigScreen extends GenericModuleConfigScreen<RedstoneConfigMenu> {

    // Vanilla double chest texture (176x166) — used for 54-slot inventories
    private static final ResourceLocation DOUBLE_CHEST_GUI_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    // Vanilla redstone sprites are used directly so the GUI matches the game's pixel art.
    private static final ResourceLocation VANILLA_WIRE_LINE_0 = ResourceLocation.withDefaultNamespace("textures/block/redstone_dust_line0.png");
    private static final ResourceLocation VANILLA_WIRE_LINE_1 = ResourceLocation.withDefaultNamespace("textures/block/redstone_dust_line1.png");
    private static final ResourceLocation VANILLA_WIRE_DOT = ResourceLocation.withDefaultNamespace("textures/block/redstone_dust_dot.png");
    private static final ResourceLocation VANILLA_WIRE_OVERLAY = ResourceLocation.withDefaultNamespace("textures/block/redstone_dust_overlay.png");
    private static final ResourceLocation VANILLA_REDSTONE_BLOCK = ResourceLocation.withDefaultNamespace("textures/block/redstone_block.png");
    private static final ResourceLocation VANILLA_OBSERVER_TOP = ResourceLocation.withDefaultNamespace("textures/block/observer_top.png");
    // Custom overlay textures for redstone components (16×16 PNGs)
    private static final ResourceLocation OVERLAY_REPEATER_ON = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/repeater_on.png");
    private static final ResourceLocation OVERLAY_REPEATER_OFF = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/repeater_off.png");
    private static final ResourceLocation OVERLAY_COMPARATOR_COMPARE_ON = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/comparator_compare_on.png");
    private static final ResourceLocation OVERLAY_COMPARATOR_COMPARE_OFF = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/comparator_compare_off.png");
    private static final ResourceLocation OVERLAY_COMPARATOR_SUBTRACT_ON = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/comparator_subtract_on.png");
    private static final ResourceLocation OVERLAY_COMPARATOR_SUBTRACT_OFF = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/comparator_subtract_off.png");
    private static final ResourceLocation OVERLAY_TORCH_ATTACHED_ON = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/torch_attached_on.png");
    private static final ResourceLocation OVERLAY_TORCH_ATTACHED_OFF = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/torch_attached_off.png");
    private static final ResourceLocation OVERLAY_TORCH_STANDING_ON = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/torch_standing_on.png");
    private static final ResourceLocation OVERLAY_TORCH_STANDING_OFF = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/torch_standing_off.png");
    private static final ResourceLocation OVERLAY_LEVER_ON = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/lever_on.png");
    private static final ResourceLocation OVERLAY_LEVER_OFF = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/lever_off.png");
    private static final ResourceLocation OVERLAY_LEVER_ON_STANDING = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/lever_on_standing.png");
    private static final ResourceLocation OVERLAY_LEVER_OFF_STANDING = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/lever_off_standing.png");
    private static final ResourceLocation OVERLAY_REPEATER_LOCK_BAR = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/repeater_lock_bar.png");
    private static final ResourceLocation OVERLAY_BLOCK_DETECTOR = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/block_detector.png");
    private static final ResourceLocation OVERLAY_ITEM_DETECTOR = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/item_detector.png");
    private static final ResourceLocation OVERLAY_ENTITY_DETECTOR = ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/redstone/entity_detector.png");

    /** Circuit state synced from the server. Null until the first packet arrives. */
    private RedstoneCircuitState serverCircuitState;

    /** When true, clicks configure components instead of interacting with items. */
    private boolean configMode = false;

    /** Compact button for toggling persistent Config Mode. */
    private Button configModeButton;

    private int editingSignalSourceSlot = -1;
    private int editingSignalSourceValue;
    private boolean draggingSignalSourceSlider;

    private static final int SIGNAL_SOURCE_EDITOR_WIDTH = 72;
    private static final int SIGNAL_SOURCE_EDITOR_HEIGHT = 18;

    /** Creates the circuit editor screen for the supplied Redstone Module menu.
     *
     * @param menu menu containing the component inventory and machine target
     * @param playerInventory inventory displayed by the screen
     * @param title screen title
     */
    public RedstoneConfigScreen(RedstoneConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        // Shulker box layout: 176x166 for the grid area, inventory below
        this.imageHeight = 222;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    /** Creates the Config Mode toggle after the screen has calculated its layout. */
    @Override
    protected void init() {
        super.init();

        // Keep the persistent Config Mode toggle compact in the title row.
        this.configModeButton = Button.builder(
                Component.empty(), button -> toggleConfigMode())
                .bounds(this.leftPos + this.imageWidth - 17, this.topPos + 5, 10, 10)
                .build();

        this.addRenderableWidget(this.configModeButton);
    }

    /**
     * Intercepts mouse clicks in Config Mode or while the configure key is held.
     * Config Mode captures all grid clicks; the held key only captures clicks that perform
     * a component configuration action, leaving other clicks as normal inventory actions.
     * - Left-click (button 0): Toggle lever/comparator mode, cycle repeater delay, press button
     * - Right-click (button 1): Rotate components, torches, cycle lever attachment
     * - Detectors: Left-click sets or clears the target; right-click switches sensing side
     */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && configModeButton != null && configModeButton.isMouseOver(mouseX, mouseY)) {
            toggleConfigMode();
            return true;
        }

        if (editingSignalSourceSlot >= 0) {
            handleSignalSourceEditorClick(mouseX, mouseY, button);
            return true;
        }

        boolean configureKeyDown = RedstoneKeyMappings.isConfigureComponentDown();
        if (this.configMode || configureKeyDown) {
            int gridStartX = leftPos + 8;
            int gridStartY = topPos + 18;

            for (int slotIndex = 0; slotIndex < RedstoneCircuit.GRID_SIZE; slotIndex++) {
                int col = slotIndex % RedstoneCircuit.GRID_WIDTH;
                int row = slotIndex / RedstoneCircuit.GRID_WIDTH;
                int x = gridStartX + col * 18;
                int y = gridStartY + row * 18;

                if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                    // Check if this slot has a configurable component
                    RedstoneCircuitState state = getCircuitState();
                    if (state != null) {
                        RedstoneComponent component = state.getComponent(slotIndex);
                        if (component != null) {
                            if (component == RedstoneComponent.BLOCK_DETECTOR ||
                                    component == RedstoneComponent.ITEM_DETECTOR ||
                                    component == RedstoneComponent.ENTITY_DETECTOR) {
                                boolean itemDetector = component == RedstoneComponent.ITEM_DETECTOR;
                                boolean blockDetector = component == RedstoneComponent.BLOCK_DETECTOR;
                                boolean entityDetector = component == RedstoneComponent.ENTITY_DETECTOR;
                                int targetAction = itemDetector
                                        ? ServerboundRedstoneConfigPacket.ACTION_SET_ITEM_DETECTOR_TARGET
                                        : entityDetector
                                                ? ServerboundRedstoneConfigPacket.ACTION_SET_ENTITY_DETECTOR_TARGET
                                                : ServerboundRedstoneConfigPacket.ACTION_SET_BLOCK_DETECTOR_TARGET;
                                List<Direction> linkedEdges = getDetectorLinkedEdges(slotIndex);
                                if (button == 1 && linkedEdges.size() > 1) {
                                    PacketDistributor.sendToServer(new ServerboundRedstoneConfigPacket(
                                            menu.getSlotIndexInMachine(), slotIndex,
                                            ServerboundRedstoneConfigPacket.ACTION_CYCLE_BLOCK_DETECTOR_SENSING_SIDE,
                                            menu.getBlockPos()));
                                    return true;
                                } else if (button == 0 && blockDetector &&
                                        menu.getCarried().getItem() instanceof BlockItem blockItem) {
                                    String targetId = BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()).toString();
                                    PacketDistributor.sendToServer(new ServerboundRedstoneConfigPacket(
                                            menu.getSlotIndexInMachine(), slotIndex,
                                            targetAction, -1, targetId, menu.getBlockPos()));
                                    return true;
                                } else if (button == 0 && itemDetector && !menu.getCarried().isEmpty()) {
                                    String targetId = BuiltInRegistries.ITEM.getKey(menu.getCarried().getItem()).toString();
                                    PacketDistributor.sendToServer(new ServerboundRedstoneConfigPacket(
                                            menu.getSlotIndexInMachine(), slotIndex,
                                            targetAction, -1, targetId, menu.getBlockPos()));
                                    return true;
                                } else if (button == 0 && entityDetector &&
                                        menu.getCarried().getItem() instanceof SpawnEggItem spawnEgg) {
                                    String targetId = BuiltInRegistries.ENTITY_TYPE.getKey(
                                            spawnEgg.getType(menu.getCarried())).toString();
                                    PacketDistributor.sendToServer(new ServerboundRedstoneConfigPacket(
                                            menu.getSlotIndexInMachine(), slotIndex,
                                            targetAction, -1, "", targetId, menu.getBlockPos()));
                                    return true;
                                } else if (button == 0 && menu.getCarried().isEmpty()) {
                                    PacketDistributor.sendToServer(new ServerboundRedstoneConfigPacket(
                                            menu.getSlotIndexInMachine(), slotIndex,
                                            targetAction, -1, "", menu.getBlockPos()));
                                    return true;
                                }
                                if (this.configMode) return true;
                            }

                            if (component == RedstoneComponent.SIGNAL_SOURCE && button == 0) {
                                editingSignalSourceSlot = slotIndex;
                                editingSignalSourceValue = state.getSignalSourceStrength(slotIndex);
                                return true;
                            }

                            int action = -1;
                            // Left-click (button 0): toggle, cycle, or press a component
                            if (button == 0) {
                                if (component == RedstoneComponent.LEVER) {
                                    action = ServerboundRedstoneConfigPacket.ACTION_TOGGLE_LEVER;
                                } else if (component == RedstoneComponent.COMPARATOR) {
                                    action = ServerboundRedstoneConfigPacket.ACTION_TOGGLE_COMPARATOR_MODE;
                                } else if (component == RedstoneComponent.REPEATER) {
                                    action = ServerboundRedstoneConfigPacket.ACTION_CYCLE_REPEATER_DELAY;
                                } else if (component == RedstoneComponent.BUTTON) {
                                    action = ServerboundRedstoneConfigPacket.ACTION_PRESS_BUTTON;
                                }
                            }
                            // Right-click (button 1): rotate components, torches, cycle lever attachment
                            else if (button == 1) {
                                switch (component) {
                                    case REPEATER, COMPARATOR, OBSERVER -> action = ServerboundRedstoneConfigPacket.ACTION_ROTATE_COMPONENT;
                                    case TORCH -> action = ServerboundRedstoneConfigPacket.ACTION_ROTATE_TORCH;
                                    case LEVER -> action = ServerboundRedstoneConfigPacket.ACTION_CYCLE_LEVER_ATTACHMENT;
                                    case BUTTON -> action = ServerboundRedstoneConfigPacket.ACTION_CYCLE_BUTTON_ATTACHMENT;
                                    default -> { /* redstone block and wall have no config action */ }
                                }
                            }
                            if (action >= 0) {
                                // Play click sound for feedback
                                if (this.minecraft != null && this.minecraft.player != null) {
                                    this.minecraft.player.playNotifySound(
                                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                                            net.minecraft.sounds.SoundSource.PLAYERS,
                                            0.5F,
                                            1.0F
                                    );
                                }

                                // Send configuration packet to server
                                PacketDistributor.sendToServer(
                                        new ServerboundRedstoneConfigPacket(menu.getSlotIndexInMachine(), slotIndex, action, menu.getBlockPos())
                                );

                                // Consume the click — don't let it reach the inventory
                                return true;
                            }
                            if (this.configMode) return true;
                        }
                    }
                    // Consume the click even if no action — prevent item interaction in Config Mode
                    if (this.configMode) return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Toggles persistent Config Mode and cancels any in-progress signal-source edit when closing it. */
    private void toggleConfigMode() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playNotifySound(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    0.5F,
                    1.0F
            );
        }
        this.configMode = !this.configMode;
        if (!this.configMode) {
            editingSignalSourceSlot = -1;
            draggingSignalSourceSlider = false;
        }
    }

    /** Applies pointer dragging to the active signal-source slider before delegating other drags.
     *
     * @param mouseX pointer x coordinate in GUI space
     * @param mouseY pointer y coordinate in GUI space
     * @param button mouse button being dragged
     * @param dragX horizontal pointer movement
     * @param dragY vertical pointer movement
     * @return whether the screen consumed the drag
     */
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (editingSignalSourceSlot >= 0 && draggingSignalSourceSlider && button == 0) {
            setSignalSourceValueFromSlider(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    /** Ends an active signal-source slider drag before delegating other releases.
     *
     * @param mouseX pointer x coordinate in GUI space
     * @param mouseY pointer y coordinate in GUI space
     * @param button mouse button released
     * @return whether the screen consumed the release
     */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (editingSignalSourceSlot >= 0 && draggingSignalSourceSlider) {
            draggingSignalSourceSlider = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** Closes the signal-source editor on Escape before forwarding other key presses.
     *
     * @param keyCode keyboard key code
     * @param scanCode hardware scan code
     * @param modifiers active keyboard modifiers
     * @return whether the screen consumed the key press
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editingSignalSourceSlot >= 0 && keyCode == 256) {
            editingSignalSourceSlot = -1;
            draggingSignalSourceSlider = false;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Applies increment, decrement, slider, or dismissal clicks to the open signal-source editor.
     *
     * @param mouseX pointer x coordinate in GUI space
     * @param mouseY pointer y coordinate in GUI space
     * @param button mouse button pressed
     */
    private void handleSignalSourceEditorClick(double mouseX, double mouseY, int button) {
        int panelX = signalSourceEditorX();
        int panelY = signalSourceEditorY();
        if (button == 0 && isInside(mouseX, mouseY, panelX + 2, panelY + 2, 12, 14)) {
            setSignalSourceStrength(editingSignalSourceValue - 1);
        } else if (button == 0 && isInside(mouseX, mouseY, panelX + 58, panelY + 2, 12, 14)) {
            setSignalSourceStrength(editingSignalSourceValue + 1);
        } else if (button == 0 && isInside(mouseX, mouseY, signalSliderStartX(), panelY + 1,
                signalSliderWidth(), SIGNAL_SOURCE_EDITOR_HEIGHT - 2)) {
            draggingSignalSourceSlider = true;
            setSignalSourceValueFromSlider(mouseX);
        } else if (!isInside(mouseX, mouseY, panelX, panelY,
                SIGNAL_SOURCE_EDITOR_WIDTH, SIGNAL_SOURCE_EDITOR_HEIGHT)) {
            editingSignalSourceSlot = -1;
            draggingSignalSourceSlider = false;
        }
    }

    /** Converts a horizontal slider coordinate to the editor's 0-15 signal range.
     *
     * @param mouseX pointer x coordinate in GUI space
     */
    private void setSignalSourceValueFromSlider(double mouseX) {
        double progress = (mouseX - signalSliderStartX()) / (signalSliderWidth() - 1.0);
        setSignalSourceStrength((int) Math.round(Math.clamp(progress, 0.0, 1.0) * 15.0));
    }

    /** Clamps and sends a changed signal-source strength to the server.
     *
     * @param strength requested signal strength, clamped to the supported 0-15 range
     */
    private void setSignalSourceStrength(int strength) {
        int updatedStrength = Math.clamp(strength, 0, 15);
        if (updatedStrength == editingSignalSourceValue) return;
        editingSignalSourceValue = updatedStrength;
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playNotifySound(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    0.35F,
                    1.0F
            );
        }
        PacketDistributor.sendToServer(new ServerboundRedstoneConfigPacket(
                menu.getSlotIndexInMachine(), editingSignalSourceSlot,
                ServerboundRedstoneConfigPacket.ACTION_SET_SIGNAL_SOURCE_STRENGTH,
                editingSignalSourceValue, menu.getBlockPos()));
    }

    /** Tests whether a GUI pointer lies within a rectangle using inclusive top/left and exclusive bottom/right edges.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param x rectangle's left coordinate
     * @param y rectangle's top coordinate
     * @param width rectangle width
     * @param height rectangle height
     * @return whether the pointer lies within the rectangle
     */
    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** Computes the editor's horizontal position, placing it beside the slot within the screen bounds.
     *
     * @return editor left coordinate in GUI space
     */
    private int signalSourceEditorX() {
        int col = editingSignalSourceSlot % RedstoneCircuit.GRID_WIDTH;
        int slotX = leftPos + 8 + col * 18;
        return col < RedstoneCircuit.GRID_WIDTH / 2
                ? slotX + 18
                : slotX - SIGNAL_SOURCE_EDITOR_WIDTH;
    }

    /** Computes the editor's vertical position from the selected circuit row.
     *
     * @return editor top coordinate in GUI space
     */
    private int signalSourceEditorY() {
        int row = editingSignalSourceSlot / RedstoneCircuit.GRID_WIDTH;
        return topPos + 18 + row * 18;
    }

    /** Returns the left edge of the signal-strength slider track.
     *
     * @return slider left coordinate in GUI space
     */
    private int signalSliderStartX() {
        return signalSourceEditorX() + 16;
    }

    /** Returns the fixed width of the signal-strength slider track.
     *
     * @return slider width in GUI pixels
     */
    private int signalSliderWidth() {
        return 40;
    }

    /** Draws the double-chest background behind the 54-slot circuit and player inventory.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param partialTick progress through the current client tick
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     */
    @Override
    protected void renderBg(@NotNull GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        // Render the full double chest texture (generic_54.png is 176x222, covers grid + inventory)
        guiGraphics.blit(DOUBLE_CHEST_GUI_TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    /** Renders the base menu, circuit overlays, Config Mode feedback, tooltips, and signal editor.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param partialTick progress through the current client tick
     */
    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        boolean configureKeyDown = RedstoneKeyMappings.isConfigureComponentDown();
        if (configModeButton != null) {
            configModeButton.setFGColor(configMode || configureKeyDown ? 0xFF66FF66 : 0xFFAAAAAA);
        }
        renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        // Render redstone-specific overlays ON TOP of everything
        if (menu.getModuleStack().getItem() instanceof RedstoneModuleItem) {
            renderRedstoneOverlays(guiGraphics);
            renderConfigureIndicator(guiGraphics, configureKeyDown);
            // Render custom tooltips instead of vanilla item tooltips for grid slots
            renderRedstoneTooltips(guiGraphics, mouseX, mouseY);
        }

        if (configModeButton != null && configModeButton.isMouseOver(mouseX, mouseY)) {
            guiGraphics.renderComponentTooltip(this.font, List.of(
                    Component.translatable("screen.praeteritum_futurum.redstone.configure_button_title")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable(configMode
                                    ? "screen.praeteritum_futurum.redstone.configure_button_mode_active"
                                    : configureKeyDown
                                    ? "screen.praeteritum_futurum.redstone.configure_button_key_active"
                                    : "screen.praeteritum_futurum.redstone.configure_button_inactive")
                            .withStyle(configMode || configureKeyDown ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                    Component.translatable("screen.praeteritum_futurum.redstone.configure_key_tooltip",
                            RedstoneKeyMappings.CONFIGURE_COMPONENT.get().getTranslatedKeyMessage())
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("screen.praeteritum_futurum.redstone.configure_button_toggle")
                            .withStyle(ChatFormatting.GOLD)
            ), mouseX, mouseY);
        }

        if (editingSignalSourceSlot >= 0) {
            renderSignalSourceEditor(guiGraphics, mouseX, mouseY);
        }
    }

    /** Draws the small status indicator for persistent Config Mode and the held configure key.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param configureKeyDown whether the temporary configure key is currently held
     */
    private void renderConfigureIndicator(GuiGraphics guiGraphics, boolean configureKeyDown) {
        if (configModeButton == null) return;

        int x = configModeButton.getX() + 2;
        int y = configModeButton.getY() + 2;
        int lightColor = configMode ? 0xFFFFC857 : configureKeyDown ? 0xFF66FF66 : 0xFF555555;
        guiGraphics.fill(x, y, x + 6, y + 6, 0xFF202020);
        guiGraphics.fill(x + 1, y + 1, x + 5, y + 5, lightColor);
    }

    /**
     * Overrides tooltip rendering to suppress vanilla item tooltips for grid slots.
     * The custom redstone tooltips are rendered separately in renderRedstoneTooltips().
     */
    @Override
    protected void renderTooltip(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Check if mouse is over a grid slot — if so, skip the vanilla tooltip
        int gridStartX = leftPos + 8;
        int gridStartY = topPos + 18;
        for (int slotIndex = 0; slotIndex < RedstoneCircuit.GRID_SIZE; slotIndex++) {
            int col = slotIndex % RedstoneCircuit.GRID_WIDTH;
            int row = slotIndex / RedstoneCircuit.GRID_WIDTH;
            int x = gridStartX + col * 18;
            int y = gridStartY + row * 18;
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                // Skip vanilla tooltip for grid slots — custom tooltip handles this
                return;
            }
        }
        // For non-grid slots (player inventory, etc.), use vanilla tooltips
        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    /**
     * Overrides slot rendering to hide vanilla item sprites for redstone components.
     * This allows the custom overlay textures to replace the item appearance.
     */
    @Override
    protected void renderSlot(@NotNull GuiGraphics graphics, @NotNull Slot slot) {
        // For grid slots (0-53), hide the vanilla item sprite so only the custom overlay shows
        if (slot.index >= 0 && slot.index < RedstoneCircuit.GRID_SIZE && slot.hasItem()) {
            ItemStack saved = slot.getItem();
            slot.set(ItemStack.EMPTY);
            super.renderSlot(graphics, slot);
            slot.set(saved);
        } else {
            super.renderSlot(graphics, slot);
        }
    }

    /**
     * Renders visual indicators for component overlays and wall attachments on the 9×6 grid.
     * Reads from the server-synced circuit state (logic layer) — no inventory access or propagation.
     */
    private void renderRedstoneOverlays(GuiGraphics guiGraphics) {
        RedstoneCircuitState state = getCircuitState();
        if (state == null) return;

        int gridStartX = leftPos + 8;
        int gridStartY = topPos + 18;

        for (int slotIndex = 0; slotIndex < RedstoneCircuit.GRID_SIZE; slotIndex++) {
            int col = slotIndex % RedstoneCircuit.GRID_WIDTH;
            int row = slotIndex / RedstoneCircuit.GRID_WIDTH;

            int x = gridStartX + col * 18;
            int y = gridStartY + row * 18;

            RedstoneComponent component = state.getComponent(slotIndex);
            if (component != null) {
                // Each directional component has its own rotation field:
                // - torches use torchRotation, levers use leverRotation, repeaters/comparators use rotation
                int rotation;
                if (component == RedstoneComponent.TORCH) {
                    rotation = state.getTorchRotation(slotIndex);
                } else if (component == RedstoneComponent.LEVER) {
                    rotation = state.getLeverRotation(slotIndex);
                } else if (component == RedstoneComponent.BUTTON) {
                    rotation = state.getButtonRotation(slotIndex);
                } else {
                    rotation = state.getRotation(slotIndex);
                }
                renderComponentOverlay(guiGraphics, x, y, component, rotation, slotIndex, state);
            }
        }
    }

    /**
     * Called by the network packet handler when the server sends updated circuit state.
     *
     * @param state latest read-only circuit snapshot received from the server
     */
    public void setServerCircuitState(RedstoneCircuitState state) {
        this.serverCircuitState = state;
    }

    /**
     * Checks whether a server update belongs to the module shown by this screen.
     *
     * @param blockPos machine block position carried by the update
     * @param moduleSlotIndex module grid slot carried by the update
     * @return whether both target coordinates match this screen's menu
     */
    public boolean matchesModule(BlockPos blockPos, int moduleSlotIndex) {
        return menu.getBlockPos().equals(blockPos) && menu.getSlotIndexInMachine() == moduleSlotIndex;
    }

    /**
     * Returns the circuit state synced from the server.
     * Returns null if no server state has been received yet (first frame before the first packet).
     * The render layer reads from this state only — no local computation or fallback.
     */
    private RedstoneCircuitState getCircuitState() {
        return serverCircuitState;
    }

    /**
     * Renders a custom overlay texture for a redstone component.
     * For directional components (repeater, comparator), rotates the texture programmatically.
     * For levers, selects the ON/OFF texture based on state.
     * For side-powered repeaters, draws a colored lock indicator.
     */
    private void renderComponentOverlay(GuiGraphics guiGraphics, int x, int y, RedstoneComponent component,
                                        int rotation, int slotIndex, RedstoneCircuitState state) {
        // WALL is drawn programmatically to match the Machine Framework slot lid style
        if (component == RedstoneComponent.WALL) {
            renderWallOverlay(guiGraphics, x, y);
            return;
        }
        if (component == RedstoneComponent.WIRE) {
            renderWireOverlay(guiGraphics, x, y, slotIndex, state);
            return;
        }
        if (component == RedstoneComponent.BUTTON) {
            renderButtonOverlay(guiGraphics, x, y, slotIndex, state);
            return;
        }
        if (component == RedstoneComponent.OBSERVER) {
            renderObserverOverlay(guiGraphics, x, y, rotation, slotIndex, state);
            return;
        }
        if (component == RedstoneComponent.SIGNAL_SOURCE) {
            renderSignalSourceOverlay(guiGraphics, x, y, state.getSignalSourceStrength(slotIndex));
            return;
        }
        if (component == RedstoneComponent.BLOCK_DETECTOR || component == RedstoneComponent.ITEM_DETECTOR ||
                component == RedstoneComponent.ENTITY_DETECTOR) {
            renderDetectorOverlay(guiGraphics, x, y, slotIndex, component, state);
            return;
        }

        ResourceLocation texture;
        switch (component) {
            case REPEATER:
                int repeaterOutput = state.getOutputSignal(slotIndex);
                texture = repeaterOutput > 0 ? OVERLAY_REPEATER_ON : OVERLAY_REPEATER_OFF;
                break;
            case COMPARATOR:
                int comparatorOutput = state.getOutputSignal(slotIndex);
                boolean isSubtract = state.getComparatorSubtract(slotIndex);
                if (isSubtract) {
                    texture = comparatorOutput > 0 ? OVERLAY_COMPARATOR_SUBTRACT_ON : OVERLAY_COMPARATOR_SUBTRACT_OFF;
                } else {
                    texture = comparatorOutput > 0 ? OVERLAY_COMPARATOR_COMPARE_ON : OVERLAY_COMPARATOR_COMPARE_OFF;
                }
                break;
            case TORCH:
                int torchRot = rotation;
                int signalStrength = state.getSignalStrength(slotIndex);
                boolean torchOn = signalStrength > 0;
                if (torchRot == 4) {
                    // Standing torch — use standing textures, no rotation
                    texture = torchOn ? OVERLAY_TORCH_STANDING_ON : OVERLAY_TORCH_STANDING_OFF;
                } else {
                    // Attached torch — use attached textures, rotated by direction
                    texture = torchOn ? OVERLAY_TORCH_ATTACHED_ON : OVERLAY_TORCH_ATTACHED_OFF;
                }
                break;
            case LEVER:
                int leverRot = state.getLeverRotation(slotIndex);
                boolean leverOn = state.getLeverState(slotIndex);
                if (leverRot == 4) {
                    // Standing lever — use standing textures, no rotation
                    texture = leverOn ? OVERLAY_LEVER_ON_STANDING : OVERLAY_LEVER_OFF_STANDING;
                } else {
                    // Attached lever — use attached textures, rotated by direction
                    texture = leverOn ? OVERLAY_LEVER_ON : OVERLAY_LEVER_OFF;
                }
                break;
            case REDSTONE_BLOCK: texture = VANILLA_REDSTONE_BLOCK; break;
            default: return;
        }

        int texSize = 16;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // Determine if this component needs directional rotation
        boolean isDirectional = false;
        if (component == RedstoneComponent.REPEATER || component == RedstoneComponent.COMPARATOR) {
            isDirectional = true;
        }
        else if (component == RedstoneComponent.TORCH && rotation < 4) {
            isDirectional = true;
        }
        else if (component == RedstoneComponent.LEVER) {
            int leverRot = state.getLeverRotation(slotIndex);
            isDirectional = leverRot < 4;
        }

        if (isDirectional) {
            // Directional components: rotate the texture around its center
            // The texture is 16x16, drawn at (x, y), so the center is at (x+8, y+8)
            // Standing torches (rotation 4) are drawn without rotation
            // Torches and levers: base texture faces South (attached to block below), so add 180° offset
            // Repeaters and comparators: base texture faces North, no offset
            float texCenterX = x + (texSize / 2.0f);
            float texCenterY = y + (texSize / 2.0f);

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(texCenterX, texCenterY, 0);
            float baseAngle = rotation * 90.0f;
            float offset = (component == RedstoneComponent.TORCH || component == RedstoneComponent.LEVER) ? 180.0f : 0.0f;
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(baseAngle + offset));
            guiGraphics.pose().translate(-texCenterX, -texCenterY, 0);
            guiGraphics.blit(texture, x, y, 0, 0, texSize, texSize, texSize, texSize);
            guiGraphics.pose().popPose();
        } else {
            // Non-directional components: draw centered in the slot
            guiGraphics.blit(texture, x, y, 0, 0, texSize, texSize, texSize, texSize);
        }

        RenderSystem.disableBlend();

        if (component == RedstoneComponent.REPEATER) {
            renderRepeaterDelayOverlay(guiGraphics, x, y, rotation, slotIndex, state);
        }

        // Draw lock bar for repeaters when locked (bedrock-style dark bar across the top)
        if (component == RedstoneComponent.REPEATER && state.isRepeaterLocked(slotIndex)) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, OVERLAY_REPEATER_LOCK_BAR);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            // Draw the lock bar across the top of the repeater, rotated to match the repeater's facing
            // Rotate around the texture center (16x16 texture drawn at x, y)
            float texCenterX = x + 8.0f;
            float texCenterY = y + 8.0f;
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(texCenterX, texCenterY, 0);
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(rotation * 90.0f));
            guiGraphics.pose().translate(-texCenterX, -texCenterY, 0);
            guiGraphics.blit(OVERLAY_REPEATER_LOCK_BAR, x, y, 0, 0, 16, 16, 16, 16);
            guiGraphics.pose().popPose();
            RenderSystem.disableBlend();
        }

    }

    /** Draws a narrow crop from the bottom of the placed button's vanilla material texture. */
    private void renderButtonOverlay(GuiGraphics guiGraphics, int x, int y, int slotIndex, RedstoneCircuitState state) {
        ItemStack buttonStack = menu.getSlot(slotIndex).getItem();
        if (!(buttonStack.getItem() instanceof BlockItem buttonItem)) return;

        TextureAtlasSprite materialSprite = Minecraft.getInstance().getBlockRenderer()
                .getBlockModelShaper().getBlockModel(buttonItem.getBlock().defaultBlockState()).getParticleIcon();
        var materialTexture = materialSprite.contents();
        ResourceLocation textureLocation = materialTexture.name()
                .withPath(path -> "textures/" + path + ".png");
        int rotation = state.getButtonRotation(slotIndex);
        boolean pressed = state.getSignalStrength(slotIndex) > 0;
        float angle = rotation < 4 ? (rotation - 2) * 90.0F : 0.0F;
        int textureWidth = materialTexture.width();
        int textureHeight = materialTexture.height();
        int cropWidth = Math.min(8, textureWidth);
        int cropHeight = Math.min(3, textureHeight);
        int cropX = (textureWidth - cropWidth) / 2;
        int cropY = textureHeight - cropHeight;
        int drawX = x + (16 - cropWidth) / 2;
        int baseY = rotation < 4 ? y + 16 - cropHeight : y + (16 - cropHeight) / 2;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x + 8.0F, y + 8.0F, 0.0F);
        guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        guiGraphics.pose().translate(-x - 8.0F, -y - 8.0F, 0.0F);
        guiGraphics.blit(textureLocation, drawX, baseY + (pressed ? 1 : 0), 0,
                cropX, cropY, cropWidth, cropHeight, textureWidth, textureHeight);
        guiGraphics.pose().popPose();
    }

    /** Draws an Observer's facing and current output indicator over its grid slot.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param rotation observer facing index
     * @param slotIndex circuit slot supplying the output state
     * @param state server-synchronized circuit snapshot
     */
    private void renderObserverOverlay(GuiGraphics guiGraphics, int x, int y, int rotation,
                                       int slotIndex, RedstoneCircuitState state) {
        Direction observedDirection = RedstoneCircuit.getFacingDirection(rotation);
        Direction outputDirection = observedDirection.getOpposite();
        int outputX = x + (outputDirection == Direction.WEST ? 1 : outputDirection == Direction.EAST ? 13 : 7);
        int outputY = y + (outputDirection == Direction.NORTH ? 1 : outputDirection == Direction.SOUTH ? 13 : 7);
        boolean powered = state.getOutputSignal(slotIndex) > 0;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x + 8.0F, y + 8.0F, 0.0F);
        guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(rotation * 90.0F));
        guiGraphics.pose().translate(-x - 8.0F, -y - 8.0F, 0.0F);
        guiGraphics.blit(VANILLA_OBSERVER_TOP, x, y, 0, 0, 0, 16, 16, 16, 16);
        guiGraphics.pose().popPose();

        guiGraphics.fill(outputX, outputY, outputX + 2, outputY + 2,
                powered ? 0xFFFF2222 : 0xFF552222);
    }

    /** Draws the repeater's delay torch at the configured delay offset and facing.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param rotation repeater facing index
     * @param slotIndex circuit slot supplying delay and output state
     * @param state server-synchronized circuit snapshot
     */
    private void renderRepeaterDelayOverlay(GuiGraphics guiGraphics, int x, int y, int rotation,
                                            int slotIndex, RedstoneCircuitState state) {
        ResourceLocation texture = state.getOutputSignal(slotIndex) > 0
                ? OVERLAY_TORCH_STANDING_ON
                : OVERLAY_TORCH_STANDING_OFF;
        int verticalOffset = Math.clamp(state.getRepeaterDelay(slotIndex), 1, 4) * 2 - 3;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        float texCenterX = x + 8.0f;
        float texCenterY = y + 8.0f;
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(texCenterX, texCenterY, 0);
        guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(rotation * 90.0f));
        guiGraphics.pose().translate(-texCenterX, -texCenterY, 0);
        guiGraphics.blit(texture, x, y + verticalOffset, 0, 0, 16, 16, 16, 16);
        guiGraphics.pose().popPose();

        RenderSystem.disableBlend();
    }

    /** Draws connected wire arms and the center dot with a color derived from signal strength.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param slotIndex circuit slot supplying connections and strength
     * @param state server-synchronized circuit snapshot
     */
    private void renderWireOverlay(GuiGraphics guiGraphics, int x, int y, int slotIndex, RedstoneCircuitState state) {
        int tint = getWireTint(state.getSignalStrength(slotIndex));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);

        boolean north = state.isWireConnected(slotIndex, Direction.NORTH);
        boolean east = state.isWireConnected(slotIndex, Direction.EAST);
        boolean south = state.isWireConnected(slotIndex, Direction.SOUTH);
        boolean west = state.isWireConnected(slotIndex, Direction.WEST);

        // Vanilla uses two half-wire sprites for the four arms and adds the dot sprite for
        // isolated, corner, and branched shapes, but not for a straight run.
        if (north) drawWireArm(guiGraphics, x, y, Direction.NORTH, tint);
        if (east) drawWireArm(guiGraphics, x, y, Direction.EAST, tint);
        if (south) drawWireArm(guiGraphics, x, y, Direction.SOUTH, tint);
        if (west) drawWireArm(guiGraphics, x, y, Direction.WEST, tint);

        boolean straightNorthSouth = north && south && !east && !west;
        boolean straightEastWest = east && west && !north && !south;
        if (!straightNorthSouth && !straightEastWest) {
            drawWireTexture(guiGraphics, VANILLA_WIRE_DOT, x, y, tint);
            drawWireTexture(guiGraphics, VANILLA_WIRE_OVERLAY, x, y, 0xFFFFFF);
        }

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    /** Draws one wire arm and its untinted vanilla overlay for the selected direction.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param direction direction of the wire arm
     * @param tint packed RGB tint for the signal-colored layer
     */
    private void drawWireArm(GuiGraphics guiGraphics, int x, int y, Direction direction, int tint) {
        ResourceLocation lineTexture = direction.getAxis() == Direction.Axis.Z ? VANILLA_WIRE_LINE_0 : VANILLA_WIRE_LINE_1;
        drawWireArmTexture(guiGraphics, lineTexture, x, y, direction, tint);
        drawWireArmTexture(guiGraphics, VANILLA_WIRE_OVERLAY, x, y, direction, 0xFFFFFF);
    }

    /** Draws the appropriate half of a wire-arm texture, rotating it for east-west directions.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param texture wire texture to draw
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param direction direction represented by this half-arm
     * @param tint packed RGB tint applied to the texture
     */
    private void drawWireArmTexture(GuiGraphics guiGraphics, ResourceLocation texture, int x, int y,
                                    Direction direction, int tint) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(((tint >> 16) & 0xFF) / 255.0f,
                ((tint >> 8) & 0xFF) / 255.0f, (tint & 0xFF) / 255.0f, 1.0f);

        if (direction == Direction.NORTH) {
            guiGraphics.blit(texture, x, y, 0, 0, 16, 8, 16, 16);
        } else if (direction == Direction.SOUTH) {
            guiGraphics.blit(texture, x, y + 8, 0, 8, 16, 8, 16, 16);
        } else {
            // Rotating the vanilla north/south half-wire maps its top/bottom half to west/east.
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(x + 8.0f, y + 8.0f, 0.0f);
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(270.0f));
            guiGraphics.pose().translate(-(x + 8.0f), -(y + 8.0f), 0.0f);
            if (direction == Direction.EAST) {
                guiGraphics.blit(texture, x, y + 8, 0, 8, 16, 8, 16, 16);
            } else {
                guiGraphics.blit(texture, x, y, 0, 0, 16, 8, 16, 16);
            }
            guiGraphics.pose().popPose();
        }
    }

    /** Draws a complete 16-by-16 wire texture with the supplied RGB tint.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param texture texture to draw
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param tint packed RGB tint
     */
    private void drawWireTexture(GuiGraphics guiGraphics, ResourceLocation texture, int x, int y, int tint) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(((tint >> 16) & 0xFF) / 255.0f,
                ((tint >> 8) & 0xFF) / 255.0f, (tint & 0xFF) / 255.0f, 1.0f);
        guiGraphics.blit(texture, x, y, 0, 0, 16, 16, 16, 16);
    }

    /** Converts a redstone strength to the screen's vanilla-style wire RGB color.
     *
     * @param signalStrength redstone strength, clamped to 0-15
     * @return packed RGB color without an alpha component
     */
    private int getWireTint(int signalStrength) {
        float power = Math.clamp(signalStrength, 0, 15) / 15.0f;
        float red = power * 0.6f + (power > 0.0f ? 0.4f : 0.3f);
        float green = Math.clamp(power * power * 0.7f - 0.5f, 0.0f, 1.0f);
        float blue = Math.clamp(power * power * 0.6f - 0.7f, 0.0f, 1.0f);
        return (Math.round(red * 255.0f) << 16) |
                (Math.round(green * 255.0f) << 8) | Math.round(blue * 255.0f);
    }


    /**
     * Renders a WALL overlay that matches the Machine Framework slot lid style.
     * Uses the same "raised lid" (inverted inset frame) visual as empty module slots.
     */
    private void renderWallOverlay(GuiGraphics guiGraphics, int x, int y) {
        // 1. Flat base filled with the exact UI panel background color
        guiGraphics.fill(x, y, x + 16, y + 16, 0xFFC6C6C6);

        // 2. Subtle outer border for the inverted inset frame (raised lid illusion)
        // Top and Left edges (Light highlights)
        guiGraphics.fill(x, y, x + 16, y + 1, 0xFFFFFFFF);
        guiGraphics.fill(x, y, x + 1, y + 16, 0xFFFFFFFF);

        // Bottom and Right edges (Dark shadows)
        guiGraphics.fill(x, y + 15, x + 16, y + 16, 0xFF555555);
        guiGraphics.fill(x + 15, y, x + 16, y + 16, 0xFF555555);
    }

    /** Draws the signal-source tile and its current numeric strength.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param strength signal strength shown in the tile
     */
    private void renderSignalSourceOverlay(GuiGraphics guiGraphics, int x, int y, int strength) {
        int color = strength == 0 ? 0xFF383838 : getWireTint(strength) | 0xFF000000;
        guiGraphics.fill(x + 1, y + 1, x + 15, y + 15, 0xFF202020);
        guiGraphics.fill(x + 2, y + 2, x + 14, y + 14, color);
        guiGraphics.drawCenteredString(font, Integer.toString(strength), x + 8, y + 4, 0xFFFFFFFF);
    }

    /** Draws a detector's configured target or placeholder, target frame, and powered indicator.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x slot's left coordinate
     * @param y slot's top coordinate
     * @param slotIndex detector's circuit slot
     * @param component detector type being rendered
     * @param state server-synchronized circuit snapshot
     */
    private void renderDetectorOverlay(GuiGraphics guiGraphics, int x, int y, int slotIndex,
                                       RedstoneComponent component, RedstoneCircuitState state) {
        boolean itemDetector = component == RedstoneComponent.ITEM_DETECTOR;
        boolean entityDetector = component == RedstoneComponent.ENTITY_DETECTOR;
        String targetId = itemDetector ? state.getItemDetectorTarget(slotIndex)
                : entityDetector ? state.getEntityDetectorTarget(slotIndex) : state.getBlockDetectorTarget(slotIndex);
        ResourceLocation id = ResourceLocation.tryParse(targetId);
        boolean hasConfiguredTarget = false;
        if (itemDetector) {
            var target = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (target != null) {
                GhostItemRenderer.renderItem(guiGraphics, new ItemStack(target), x, y);
                hasConfiguredTarget = true;
            } else {
                guiGraphics.blit(OVERLAY_ITEM_DETECTOR, x, y, 0, 0, 16, 16, 16, 16);
            }
        } else if (entityDetector) {
            var target = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            var spawnEgg = target == null ? null : SpawnEggItem.byId(target);
            if (spawnEgg != null) {
                GhostItemRenderer.renderItem(guiGraphics, new ItemStack(spawnEgg), x, y);
                hasConfiguredTarget = true;
            } else {
                guiGraphics.blit(OVERLAY_ENTITY_DETECTOR, x, y, 0, 0, 16, 16, 16, 16);
            }
        } else {
            var target = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (target != null && target.asItem() instanceof BlockItem) {
                GhostItemRenderer.renderItem(guiGraphics, new ItemStack(target.asItem()), x, y);
                hasConfiguredTarget = true;
            } else {
                guiGraphics.blit(OVERLAY_BLOCK_DETECTOR, x, y, 0, 0, 16, 16, 16, 16);
            }
        }

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0, 0, 200);
        if (hasConfiguredTarget) {
            renderDetectorTargetFrame(guiGraphics, x, y);
        }
        guiGraphics.fill(x + 12, y + 2, x + 15, y + 5,
                (itemDetector ? state.isItemDetectorPowered(slotIndex)
                        : entityDetector ? state.isEntityDetectorPowered(slotIndex)
                        : state.isBlockDetectorPowered(slotIndex))
                        ? 0xFF55FF55 : 0xFF555555);
        guiGraphics.pose().popPose();
    }

    /** Draws corner marks around a configured detector target icon.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x target icon's left coordinate
     * @param y target icon's top coordinate
     */
    private void renderDetectorTargetFrame(GuiGraphics guiGraphics, int x, int y) {
        int color = 0xFFB0B0B0;
        guiGraphics.fill(x, y, x + 4, y + 1, color);
        guiGraphics.fill(x, y, x + 1, y + 4, color);
        guiGraphics.fill(x + 12, y, x + 16, y + 1, color);
        guiGraphics.fill(x + 15, y, x + 16, y + 4, color);
        guiGraphics.fill(x, y + 15, x + 4, y + 16, color);
        guiGraphics.fill(x, y + 12, x + 1, y + 16, color);
        guiGraphics.fill(x + 12, y + 15, x + 16, y + 16, color);
        guiGraphics.fill(x + 15, y + 12, x + 16, y + 16, color);
    }

    /** Finds boundary edges connected to a neighboring module compatible with the detector type.
     *
     * @param detectorSlot circuit slot containing the detector
     * @return linked circuit-edge directions, or an empty list when the client target is unavailable
     */
    private List<Direction> getDetectorLinkedEdges(int detectorSlot) {
        if (minecraft == null || minecraft.level == null ||
                !(minecraft.level.getBlockEntity(menu.getBlockPos()) instanceof MachineFrameworkBlockEntity machine)) {
            return List.of();
        }

        RedstoneCircuitState state = getCircuitState();
        RedstoneComponent component = state == null ? null : state.getComponent(detectorSlot);
        boolean blockDetector = component == RedstoneComponent.BLOCK_DETECTOR;
        boolean itemDetector = component == RedstoneComponent.ITEM_DETECTOR;
        boolean entityDetector = component == RedstoneComponent.ENTITY_DETECTOR;
        if (!blockDetector && !itemDetector && !entityDetector) return List.of();

        List<Direction> linkedEdges = new ArrayList<>(2);
        for (Direction circuitEdge : RedstoneCircuit.getBoundaryDirections(detectorSlot)) {
            GridDirection gridDirection = switch (circuitEdge) {
                case NORTH -> GridDirection.UP;
                case EAST -> GridDirection.RIGHT;
                case SOUTH -> GridDirection.DOWN;
                case WEST -> GridDirection.LEFT;
                default -> null;
            };
            if (gridDirection == null) continue;
            int adjacentSlot = BaseModuleItem.getAdjacentSlotIndex(menu.getSlotIndexInMachine(), gridDirection);
            if (adjacentSlot < 0) continue;
            ItemStack adjacentModule = machine.getModuleHandler().getStackInSlot(adjacentSlot);
            if ((blockDetector && adjacentModule.getItem() instanceof IoModuleItem) ||
                    (itemDetector && adjacentModule.getItem() instanceof InventoryModuleItem) ||
                    (entityDetector && adjacentModule.getItem() instanceof IoModuleItem)) {
                linkedEdges.add(circuitEdge);
            }
        }
        return linkedEdges;
    }

    /** Draws the active signal-source strength editor, clearing it if its circuit component is no longer valid.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param mouseX pointer x coordinate, used for hover states
     * @param mouseY pointer y coordinate, used for hover states
     */
    private void renderSignalSourceEditor(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        RedstoneCircuitState state = getCircuitState();
        if (state == null || state.getComponent(editingSignalSourceSlot) != RedstoneComponent.SIGNAL_SOURCE) {
            editingSignalSourceSlot = -1;
            draggingSignalSourceSlider = false;
            return;
        }

        int x = signalSourceEditorX();
        int y = signalSourceEditorY();
        guiGraphics.fill(x, y, x + SIGNAL_SOURCE_EDITOR_WIDTH, y + SIGNAL_SOURCE_EDITOR_HEIGHT, 0xE0202020);
        guiGraphics.fill(x, y, x + SIGNAL_SOURCE_EDITOR_WIDTH, y + 1, 0xFF777777);
        guiGraphics.fill(x, y + SIGNAL_SOURCE_EDITOR_HEIGHT - 1,
                x + SIGNAL_SOURCE_EDITOR_WIDTH, y + SIGNAL_SOURCE_EDITOR_HEIGHT, 0xFF111111);
        drawSignalSourceEditorButton(guiGraphics, x + 2, y + 2, "−",
                isInside(mouseX, mouseY, x + 2, y + 2, 12, 14));
        drawSignalSourceEditorButton(guiGraphics, x + 58, y + 2, "+",
                isInside(mouseX, mouseY, x + 58, y + 2, 12, 14));

        int sliderX = signalSliderStartX();
        int sliderY = y + 8;
        int sliderWidth = signalSliderWidth();
        guiGraphics.fill(sliderX, sliderY, sliderX + sliderWidth, sliderY + 2, 0xFF444444);
        int progress = sliderX + Math.round((sliderWidth - 1) * editingSignalSourceValue / 15.0f);
        guiGraphics.fill(sliderX, sliderY, progress + 1, sliderY + 2, 0xFF55AAFF);
        for (int value = 0; value <= 15; value++) {
            int tickX = sliderX + Math.round((sliderWidth - 1) * value / 15.0f);
            guiGraphics.fill(tickX, sliderY - 3, tickX + 1, sliderY + 5, 0xFFCCCCCC);
        }
        guiGraphics.fill(progress - 2, sliderY - 4, progress + 3, sliderY + 6, 0xFFFFFFFF);
    }

    /** Draws one increment/decrement control in the signal-source editor.
     *
     * @param guiGraphics graphics context for screen rendering
     * @param x button's left coordinate
     * @param y button's top coordinate
     * @param label text shown in the button
     * @param hovered whether the pointer is over the button
     */
    private void drawSignalSourceEditorButton(GuiGraphics guiGraphics, int x, int y, String label, boolean hovered) {
        int baseColor = hovered ? 0xFF777777 : 0xFF3A3A3A;
        guiGraphics.fill(x, y, x + 12, y + 14, baseColor);
        guiGraphics.fill(x, y, x + 12, y + 1, 0xFFAAAAAA);
        guiGraphics.fill(x, y + 13, x + 12, y + 14, 0xFF111111);
        guiGraphics.drawCenteredString(font, label, x + 6, y + 3, 0xFFFFFFFF);
    }

    /**
     * Renders custom tooltips for redstone components when hovering over grid slots.
     * Shows component name, rotation direction, signal strength, and lever state.
     * Reads from the server-synced circuit state (logic layer) — no inventory access or propagation.
     */
    private void renderRedstoneTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        RedstoneCircuitState state = getCircuitState();
        if (state == null || editingSignalSourceSlot >= 0) return;

        int gridStartX = leftPos + 8;
        int gridStartY = topPos + 18;

        for (int slotIndex = 0; slotIndex < RedstoneCircuit.GRID_SIZE; slotIndex++) {
            int col = slotIndex % RedstoneCircuit.GRID_WIDTH;
            int row = slotIndex / RedstoneCircuit.GRID_WIDTH;

            int x = gridStartX + col * 18;
            int y = gridStartY + row * 18;

            // Check if mouse is over this slot
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                RedstoneComponent component = state.getComponent(slotIndex);
                if (component != null) {
                    List<Component> tooltipLines = new ArrayList<>();

                    // Line 1: Component name with color based on component type
                    ChatFormatting nameColor = getComponentChatFormatting(component);
                    tooltipLines.add(Component.translatable("screen.praeteritum_futurum.redstone.component." +
                            component.name().toLowerCase(java.util.Locale.ROOT)).withStyle(nameColor));

                    // Line 2: Rotation direction (for directional components)
                    if (component == RedstoneComponent.REPEATER || component == RedstoneComponent.COMPARATOR) {
                        int rotation = state.getRotation(slotIndex);
                        tooltipLines.add(redstoneTooltip("facing", getDirectionName(rotation))
                                .withStyle(ChatFormatting.GRAY));
                    } else if (component == RedstoneComponent.TORCH) {
                        int torchRot = state.getTorchRotation(slotIndex);
                        if (torchRot == 4) {
                            tooltipLines.add(redstoneTooltip("state", redstoneTooltip("standing"))
                                    .withStyle(ChatFormatting.GRAY));
                        } else {
                            Component direction = getDirectionName(torchRot);
                            // Check if the torch is attached to a border wall
                            int tx = slotIndex % RedstoneCircuit.GRID_WIDTH;
                            int ty = slotIndex / RedstoneCircuit.GRID_WIDTH;
                            boolean isBorder = (torchRot == 0 && ty == 0) || (torchRot == 2 && ty == RedstoneCircuit.GRID_HEIGHT - 1) ||
                                              (torchRot == 1 && tx == RedstoneCircuit.GRID_WIDTH - 1) || (torchRot == 3 && tx == 0);
                            if (isBorder) {
                                tooltipLines.add(redstoneTooltip("attached_border", direction)
                                        .withStyle(ChatFormatting.GRAY));
                            } else {
                                tooltipLines.add(redstoneTooltip("attached", direction).withStyle(ChatFormatting.GRAY));
                            }
                        }
                        tooltipLines.add(redstoneTooltip("torch_rotate_hint").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (component == RedstoneComponent.OBSERVER) {
                        int rotation = state.getRotation(slotIndex);
                        tooltipLines.add(redstoneTooltip("observer_watches", getDirectionName(rotation))
                                .withStyle(ChatFormatting.GRAY));
                        tooltipLines.add(redstoneTooltip("observer_output", getDirectionName((rotation + 2) % 4))
                                .withStyle(ChatFormatting.GRAY));
                        tooltipLines.add(redstoneTooltip("observer_rotate_hint").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (component == RedstoneComponent.LEVER) {
                        int leverRot = state.getLeverRotation(slotIndex);
                        if (leverRot == 4) {
                            tooltipLines.add(redstoneTooltip("attachment", redstoneTooltip("standing"))
                                    .withStyle(ChatFormatting.GRAY));
                        } else {
                            Component direction = getDirectionName(leverRot);
                            // Check if the lever is attached to a border wall
                            int tx = slotIndex % RedstoneCircuit.GRID_WIDTH;
                            int ty = slotIndex / RedstoneCircuit.GRID_WIDTH;
                            boolean isBorder = (leverRot == 0 && ty == 0) || (leverRot == 2 && ty == RedstoneCircuit.GRID_HEIGHT - 1) ||
                                              (leverRot == 1 && tx == RedstoneCircuit.GRID_WIDTH - 1) || (leverRot == 3 && tx == 0);
                            if (isBorder) {
                                tooltipLines.add(redstoneTooltip("attachment_border", direction)
                                        .withStyle(ChatFormatting.GRAY));
                            } else {
                                tooltipLines.add(redstoneTooltip("attachment", direction)
                                        .withStyle(ChatFormatting.GRAY));
                            }
                        }
                        tooltipLines.add(redstoneTooltip("lever_config_hint").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (component == RedstoneComponent.BUTTON) {
                        int duration = state.getButtonDurationGameTicks(slotIndex);
                        tooltipLines.add(redstoneTooltip("button_pulse", duration, duration / 2)
                                .withStyle(ChatFormatting.GRAY));
                        int buttonRot = state.getButtonRotation(slotIndex);
                        if (buttonRot == 4) {
                            tooltipLines.add(redstoneTooltip("button_floor_perched").withStyle(ChatFormatting.GRAY));
                        } else {
                            Component direction = getDirectionName(buttonRot);
                            int tx = slotIndex % RedstoneCircuit.GRID_WIDTH;
                            int ty = slotIndex / RedstoneCircuit.GRID_WIDTH;
                            boolean isBorder = (buttonRot == 0 && ty == 0) ||
                                    (buttonRot == 2 && ty == RedstoneCircuit.GRID_HEIGHT - 1) ||
                                    (buttonRot == 1 && tx == RedstoneCircuit.GRID_WIDTH - 1) ||
                                    (buttonRot == 3 && tx == 0);
                            tooltipLines.add(redstoneTooltip(isBorder ? "attachment_border" : "attachment", direction)
                                    .withStyle(ChatFormatting.GRAY));
                        }
                        tooltipLines.add(redstoneTooltip("button_config_hint").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (component == RedstoneComponent.SIGNAL_SOURCE) {
                        int configuredStrength = state.getSignalSourceStrength(slotIndex);
                        tooltipLines.add(redstoneTooltip("configured_output", configuredStrength)
                                .withStyle(configuredStrength > 0 ? ChatFormatting.AQUA : ChatFormatting.WHITE));
                        tooltipLines.add(redstoneTooltip("signal_source_config_hint").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (component == RedstoneComponent.BLOCK_DETECTOR ||
                            component == RedstoneComponent.ITEM_DETECTOR ||
                            component == RedstoneComponent.ENTITY_DETECTOR) {
                        boolean itemDetector = component == RedstoneComponent.ITEM_DETECTOR;
                        boolean blockDetector = component == RedstoneComponent.BLOCK_DETECTOR;
                        boolean entityDetector = component == RedstoneComponent.ENTITY_DETECTOR;
                        String targetId = itemDetector ? state.getItemDetectorTarget(slotIndex)
                                : entityDetector ? state.getEntityDetectorTarget(slotIndex)
                                : state.getBlockDetectorTarget(slotIndex);
                        ResourceLocation id = ResourceLocation.tryParse(targetId);
                        Component targetName;
                        if (targetId.isEmpty() && blockDetector) {
                            targetName = redstoneTooltip("any_non_air");
                        } else if (itemDetector) {
                            var target = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                            targetName = target == null ? redstoneTooltip("any_item") : new ItemStack(target).getHoverName();
                        } else if (entityDetector) {
                            var target = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
                            var spawnEgg = target == null ? null : SpawnEggItem.byId(target);
                            targetName = targetId.isEmpty() ? redstoneTooltip("any_living_entity")
                                    : spawnEgg == null ? redstoneTooltip("not_set")
                                    : new ItemStack(spawnEgg).getHoverName();
                        } else {
                            var target = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
                            targetName = target == null ? redstoneTooltip("not_set") : target.getName();
                        }
                        tooltipLines.add(redstoneTooltip("target", targetName).withStyle(ChatFormatting.GRAY));
                        List<Direction> linkedEdges = getDetectorLinkedEdges(slotIndex);
                        int sensingSide = state.getBlockDetectorSensingSide(slotIndex);
                        if (linkedEdges.isEmpty()) {
                            tooltipLines.add(redstoneTooltip(itemDetector ? "sensing_no_inventory" : "sensing_no_io")
                                    .withStyle(ChatFormatting.DARK_GRAY));
                        } else if (linkedEdges.size() == 1) {
                            tooltipLines.add(redstoneTooltip("sensing_automatic",
                                    getDirectionName(RedstoneCircuit.getBlockDetectorSideIndex(linkedEdges.getFirst())))
                                    .withStyle(ChatFormatting.GRAY));
                        } else if (sensingSide == RedstoneCircuit.BLOCK_DETECTOR_SIDE_LEGACY_AUTO) {
                            tooltipLines.add(redstoneTooltip("sensing_either").withStyle(ChatFormatting.GOLD));
                        } else if (sensingSide == RedstoneCircuit.BLOCK_DETECTOR_SIDE_UNSELECTED) {
                            tooltipLines.add(redstoneTooltip("sensing_choose").withStyle(ChatFormatting.YELLOW));
                        } else if (sensingSide >= 0) {
                            Direction selectedDirection = RedstoneCircuit.getBlockDetectorSideDirection(sensingSide);
                            boolean connected = linkedEdges.contains(selectedDirection);
                            tooltipLines.add(redstoneTooltip(connected ? "sensing_side" : "sensing_disconnected",
                                    getDirectionName(sensingSide))
                                    .withStyle(connected ? ChatFormatting.GRAY : ChatFormatting.YELLOW));
                        } else {
                            List<Direction> boundaryDirections = RedstoneCircuit.getBoundaryDirections(slotIndex);
                            if (!boundaryDirections.isEmpty()) {
                                tooltipLines.add(redstoneTooltip("sensing_automatic",
                                        getDirectionName(RedstoneCircuit.getBlockDetectorSideIndex(boundaryDirections.getFirst())))
                                        .withStyle(ChatFormatting.GRAY));
                            }
                        }
                        boolean matched = itemDetector ? state.isItemDetectorPowered(slotIndex)
                                : entityDetector ? state.isEntityDetectorPowered(slotIndex)
                                : state.isBlockDetectorPowered(slotIndex);
                        tooltipLines.add(redstoneTooltip("match", redstoneTooltip(matched ? "yes" : "no"))
                                .withStyle(matched ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
                        tooltipLines.add(redstoneTooltip(itemDetector ? "item_detector_config_hint"
                                        : entityDetector ? "entity_detector_config_hint" : "block_detector_config_hint")
                                .withStyle(ChatFormatting.DARK_GRAY));
                        if (linkedEdges.size() > 1) {
                            tooltipLines.add(redstoneTooltip(itemDetector ? "item_detector_switch_hint"
                                            : entityDetector ? "entity_detector_switch_hint"
                                            : "block_detector_switch_hint")
                                    .withStyle(ChatFormatting.DARK_GRAY));
                        }
                    }

                    // Line 3: Signal strength or power
                    int signalStrength = state.getSignalStrength(slotIndex);
                    if (component == RedstoneComponent.LEVER) {
                        boolean on = state.getLeverState(slotIndex);
                        tooltipLines.add(redstoneTooltip("state", redstoneTooltip(on ? "on" : "off"))
                                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
                    } else if (component == RedstoneComponent.BUTTON) {
                        boolean on = signalStrength > 0;
                        tooltipLines.add(redstoneTooltip("state", redstoneTooltip(on ? "pressed" : "released"))
                                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
                    } else if (component == RedstoneComponent.TORCH) {
                        // Torch is a NOT gate — show ON/OFF state
                        if (state.getTorchRotation(slotIndex) == 4) {
                            tooltipLines.add(redstoneTooltip("state", redstoneTooltip("on_standing"))
                                    .withStyle(ChatFormatting.GREEN));
                            tooltipLines.add(redstoneTooltip("torch_standing_description")
                                    .withStyle(ChatFormatting.DARK_GRAY));
                        } else {
                            boolean torchOn = signalStrength > 0;
                            tooltipLines.add(redstoneTooltip("state", redstoneTooltip(torchOn ? "on" : "off"))
                                    .withStyle(torchOn ? ChatFormatting.GREEN : ChatFormatting.RED));
                            tooltipLines.add(redstoneTooltip("torch_wall_description")
                                    .withStyle(ChatFormatting.DARK_GRAY));
                        }
                    } else if (component == RedstoneComponent.WALL) {
                        tooltipLines.add(redstoneTooltip("powered", signalStrength)
                                .withStyle(signalStrength > 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE));
                    } else if (component == RedstoneComponent.OBSERVER) {
                        int output = state.getOutputSignal(slotIndex);
                        tooltipLines.add(redstoneTooltip("state", redstoneTooltip(output > 0 ? "pulsing" : "idle"))
                                .withStyle(output > 0 ? ChatFormatting.RED : ChatFormatting.WHITE));
                        tooltipLines.add(redstoneTooltip("observer_pulse_description")
                                .withStyle(ChatFormatting.DARK_GRAY));
                    } else if (component == RedstoneComponent.REPEATER || component == RedstoneComponent.COMPARATOR) {
                        // Repeaters/comparators are pass-through — show input and output
                        int rotation = state.getRotation(slotIndex);
                        int inputStrength = state.getInputStrength(slotIndex);
                        Component direction = getDirectionName(rotation);
                        if (component == RedstoneComponent.REPEATER) {
                            int delay = state.getRepeaterDelay(slotIndex);
                            tooltipLines.add(redstoneTooltip(delay == 1 ? "repeater_delay_singular" : "repeater_delay_plural",
                                    delay, delay * 2).withStyle(ChatFormatting.GRAY));
                            tooltipLines.add(redstoneTooltip("repeater_config_hint")
                                    .withStyle(ChatFormatting.DARK_GRAY));
                            if (state.isRepeaterLocked(slotIndex)) {
                                // Locked repeater: show frozen output state
                                boolean lockedOn = state.getRepeaterLockOutput(slotIndex);
                                tooltipLines.add(redstoneTooltip("state", redstoneTooltip(lockedOn
                                        ? "locked_on" : "locked_off")).withStyle(lockedOn
                                        ? ChatFormatting.GREEN : ChatFormatting.RED));
                                tooltipLines.add(redstoneTooltip("output_direction", lockedOn ? 15 : 0, direction)
                                        .withStyle(lockedOn ? ChatFormatting.GREEN : ChatFormatting.RED));
                                tooltipLines.add(redstoneTooltip("repeater_locked_description")
                                        .withStyle(ChatFormatting.DARK_GRAY));
                            } else {
                                tooltipLines.add(redstoneTooltip("input", inputStrength).withStyle(ChatFormatting.GRAY));
                                int output = state.getOutputSignal(slotIndex);
                                tooltipLines.add(redstoneTooltip("output_direction", output, direction)
                                        .withStyle(output > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
                            }
                        } else {
                            // Comparator: show mode, input, side inputs, and output
                            boolean subtractMode = state.getComparatorSubtract(slotIndex);
                            tooltipLines.add(redstoneTooltip("mode", redstoneTooltip(subtractMode
                                    ? "comparator_subtract" : "comparator_compare"))
                                    .withStyle(subtractMode ? ChatFormatting.DARK_RED : ChatFormatting.BLUE));
                            tooltipLines.add(redstoneTooltip("input", inputStrength).withStyle(ChatFormatting.GRAY));
                            int compOutput = state.getOutputSignal(slotIndex);
                            tooltipLines.add(redstoneTooltip("output_direction", compOutput, direction)
                                    .withStyle(ChatFormatting.BLUE));
                            tooltipLines.add(redstoneTooltip("comparator_config_hint")
                                    .withStyle(ChatFormatting.DARK_GRAY));
                        }
                    } else if (component != RedstoneComponent.SIGNAL_SOURCE) {
                        tooltipLines.add(redstoneTooltip("signal", signalStrength).withStyle(ChatFormatting.GRAY));
                    }
                    // WALL tooltip is handled above in the WALL case


                    // Line 5: Grid position
                    tooltipLines.add(redstoneTooltip("position", col, row).withStyle(ChatFormatting.DARK_GRAY));

                    if (this.minecraft != null) {
                        guiGraphics.renderComponentTooltip(this.minecraft.font, tooltipLines, mouseX, mouseY);
                    }
                    return; // Only show one tooltip at a time
                }
            }
        }
    }

    /**
     * Maps a component type to a ChatFormatting color for tooltip display.
     */
    private ChatFormatting getComponentChatFormatting(RedstoneComponent component) {
        return switch (component) {
            case WIRE -> ChatFormatting.RED;
            case REPEATER -> ChatFormatting.GREEN;
            case COMPARATOR -> ChatFormatting.BLUE;
            case TORCH -> ChatFormatting.YELLOW;
            case LEVER -> ChatFormatting.GOLD;
            case BUTTON -> ChatFormatting.GOLD;
            case OBSERVER -> ChatFormatting.DARK_RED;
            case SIGNAL_SOURCE -> ChatFormatting.AQUA;
            case BLOCK_DETECTOR -> ChatFormatting.GREEN;
            case ITEM_DETECTOR -> ChatFormatting.GREEN;
            case ENTITY_DETECTOR -> ChatFormatting.LIGHT_PURPLE;
            case REDSTONE_BLOCK -> ChatFormatting.DARK_RED;
            case WALL -> ChatFormatting.GRAY;
        };
    }

    /** Creates a translated component from the Redstone Module tooltip namespace.
     *
     * @param key translation key suffix
     * @param arguments values passed to the translation format
     * @return translated tooltip component
     */
    private MutableComponent redstoneTooltip(String key, Object... arguments) {
        return Component.translatable("tooltip.praeteritum_futurum.redstone." + key, arguments);
    }

    /**
     * Converts a rotation index (0-3) to a direction name.
     */
    private Component getDirectionName(int rotation) {
        return switch (rotation % 4) {
            case 0 -> redstoneTooltip("direction.north");
            case 1 -> redstoneTooltip("direction.east");
            case 2 -> redstoneTooltip("direction.south");
            case 3 -> redstoneTooltip("direction.west");
            default -> redstoneTooltip("direction.north");
        };
    }

}
