package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem;
import com.thextrunner.praeteritum_futurum.screen.GenericModuleConfigMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Packet sent when the player configures a redstone component in Config Mode or with the configure key.
 * <p>
 * Flow: Player configures a component in the screen → client sends this packet
 * → server performs the configuration action (toggle lever, rotate component, etc.).
 *
 * @param moduleSlotIndex module-grid slot containing the Redstone Module
 * @param gridSlotIndex component slot in the Redstone circuit grid
 * @param action action identifier from this packet's {@code ACTION_*} constants
 * @param signalSourceStrength requested analog source strength, or {@code -1} when unused
 * @param detectorTarget block or item registry ID, or an empty string when unused
 * @param entityDetectorTarget entity type registry ID, or an empty string when unused
 * @param blockPos position of the Machine Framework
 */
public record ServerboundRedstoneConfigPacket(int moduleSlotIndex, int gridSlotIndex, int action,
                                              int signalSourceStrength, String detectorTarget,
                                              String entityDetectorTarget, BlockPos blockPos) implements CustomPacketPayload {
    
    // Action types
    public static final int ACTION_TOGGLE_LEVER = 0;
    public static final int ACTION_ROTATE_COMPONENT = 1;
    public static final int ACTION_ROTATE_TORCH = 2;
    public static final int ACTION_CYCLE_LEVER_ATTACHMENT = 3;
    public static final int ACTION_TOGGLE_COMPARATOR_MODE = 4;
    public static final int ACTION_CYCLE_REPEATER_DELAY = 5;
    public static final int ACTION_PRESS_BUTTON = 6;
    public static final int ACTION_CYCLE_BUTTON_ATTACHMENT = 7;
    public static final int ACTION_SET_SIGNAL_SOURCE_STRENGTH = 8;
    public static final int ACTION_SET_BLOCK_DETECTOR_TARGET = 9;
    public static final int ACTION_CYCLE_BLOCK_DETECTOR_SENSING_SIDE = 10;
    public static final int ACTION_SET_ITEM_DETECTOR_TARGET = 11;
    public static final int ACTION_SET_ENTITY_DETECTOR_TARGET = 12;

    /** Creates a component action packet without target-specific data.
     *
     * @param moduleSlotIndex module-grid slot containing the Redstone Module
     * @param gridSlotIndex component slot in its circuit
     * @param action action identifier
     * @param blockPos machine block position
     */
    public ServerboundRedstoneConfigPacket(int moduleSlotIndex, int gridSlotIndex, int action, BlockPos blockPos) {
        this(moduleSlotIndex, gridSlotIndex, action, -1, "", "", blockPos);
    }

    /** Creates a component action packet carrying an analog source strength.
     *
     * @param moduleSlotIndex module-grid slot containing the Redstone Module
     * @param gridSlotIndex component slot in its circuit
     * @param action action identifier
     * @param signalSourceStrength requested analog strength
     * @param blockPos machine block position
     */
    public ServerboundRedstoneConfigPacket(int moduleSlotIndex, int gridSlotIndex, int action,
                                           int signalSourceStrength, BlockPos blockPos) {
        this(moduleSlotIndex, gridSlotIndex, action, signalSourceStrength, "", "", blockPos);
    }

    /** Creates a component action packet carrying a block or item registry target.
     *
     * @param moduleSlotIndex module-grid slot containing the Redstone Module
     * @param gridSlotIndex component slot in its circuit
     * @param action action identifier
     * @param signalSourceStrength analog strength, or {@code -1} when unused
     * @param detectorTarget block or item registry ID, or empty when unused
     * @param blockPos machine block position
     */
    public ServerboundRedstoneConfigPacket(int moduleSlotIndex, int gridSlotIndex, int action,
                                           int signalSourceStrength, String detectorTarget, BlockPos blockPos) {
        this(moduleSlotIndex, gridSlotIndex, action, signalSourceStrength, detectorTarget, "", blockPos);
    }
    
    public static final Type<ServerboundRedstoneConfigPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "redstone_config")
    );

    /** Paired target strings encoded as one optional packet field.
     *
     * @param detectorTarget block or item registry ID
     * @param entityDetectorTarget entity-type registry ID
     */
    private record DetectorTargets(String detectorTarget, String entityDetectorTarget) {
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, DetectorTargets> DETECTOR_TARGETS_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    DetectorTargets::detectorTarget,
                    ByteBufCodecs.STRING_UTF8,
                    DetectorTargets::entityDetectorTarget,
                    DetectorTargets::new
            );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRedstoneConfigPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            ServerboundRedstoneConfigPacket::moduleSlotIndex,
            ByteBufCodecs.INT,
            ServerboundRedstoneConfigPacket::gridSlotIndex,
            ByteBufCodecs.INT,
            ServerboundRedstoneConfigPacket::action,
            ByteBufCodecs.INT,
            ServerboundRedstoneConfigPacket::signalSourceStrength,
            DETECTOR_TARGETS_CODEC,
            packet -> new DetectorTargets(packet.detectorTarget(), packet.entityDetectorTarget()),
            BlockPos.STREAM_CODEC,
            ServerboundRedstoneConfigPacket::blockPos,
            (moduleSlotIndex, gridSlotIndex, action, signalSourceStrength, targets, blockPos) ->
                    new ServerboundRedstoneConfigPacket(moduleSlotIndex, gridSlotIndex, action,
                            signalSourceStrength, targets.detectorTarget(), targets.entityDetectorTarget(), blockPos)
    );

    /** Checks module/circuit bounds and validates fields required by the selected action.
     *
     * @return whether the packet contains a supported action and well-formed action data
     */
    public boolean isValid() {
        return moduleSlotIndex >= 0 && moduleSlotIndex < MachineGridLayout.ADVANCED_FRAMEWORK.slotCount()
                && gridSlotIndex >= 0 && gridSlotIndex < RedstoneCircuit.GRID_SIZE
                && isKnownAction(action)
                && (action == ACTION_SET_SIGNAL_SOURCE_STRENGTH
                        ? signalSourceStrength >= 0 && signalSourceStrength <= 15 && detectorTarget.isEmpty()
                                && entityDetectorTarget.isEmpty()
                        : signalSourceStrength == -1)
                && (action == ACTION_SET_BLOCK_DETECTOR_TARGET || action == ACTION_SET_ITEM_DETECTOR_TARGET
                        ? detectorTarget.length() <= 256 && (detectorTarget.isEmpty() ||
                                ResourceLocation.tryParse(detectorTarget) != null) && entityDetectorTarget.isEmpty()
                        : action == ACTION_SET_ENTITY_DETECTOR_TARGET
                                ? detectorTarget.isEmpty() && entityDetectorTarget.length() <= 256 &&
                                        (entityDetectorTarget.isEmpty() ||
                                                ResourceLocation.tryParse(entityDetectorTarget) != null)
                                : detectorTarget.isEmpty() && entityDetectorTarget.isEmpty());
    }

    /** Checks whether an action ID is one of the protocol's supported action constants.
     *
     * @param action received action ID
     * @return whether the action ID is recognized
     */
    private static boolean isKnownAction(int action) {
        return switch (action) {
            case ACTION_TOGGLE_LEVER,
                 ACTION_ROTATE_COMPONENT,
                 ACTION_ROTATE_TORCH,
                 ACTION_CYCLE_LEVER_ATTACHMENT,
                 ACTION_TOGGLE_COMPARATOR_MODE,
                 ACTION_CYCLE_REPEATER_DELAY,
                 ACTION_PRESS_BUTTON,
                 ACTION_CYCLE_BUTTON_ATTACHMENT,
                 ACTION_SET_SIGNAL_SOURCE_STRENGTH,
                 ACTION_SET_BLOCK_DETECTOR_TARGET,
                 ACTION_CYCLE_BLOCK_DETECTOR_SENSING_SIDE,
                 ACTION_SET_ITEM_DETECTOR_TARGET,
                 ACTION_SET_ENTITY_DETECTOR_TARGET -> true;
            default -> false;
        };
    }

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<ServerboundRedstoneConfigPacket> type() {
        return TYPE;
    }

    /** Validates and applies a client circuit edit on the server for the matching open module menu.
     *
     * @param packet requested circuit action
     * @param context network context providing the sender and server work queue
     */
    public static void handle(ServerboundRedstoneConfigPacket packet, IPayloadContext context) {
        if (!packet.isValid()) return;

        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof GenericModuleConfigMenu menu)
                    || !menu.matchesModule(packet.blockPos(), packet.moduleSlotIndex())) {
                return;
            }
            MachineFrameworkBlockEntity updatedMachine = ModulePacketHandler.handleAtBlock(
                    player, packet.blockPos(), packet.moduleSlotIndex(),
                    RedstoneModuleItem.class::isInstance,
                    machine -> machine.hasModuleConfigViewer(packet.moduleSlotIndex(), player),
                    (machine, stack) -> {
                        RedstoneCircuit circuit = RedstoneCircuit.fromStack(stack, player.registryAccess());
                        int action = packet.action();
                        int slot = packet.gridSlotIndex();
                        
                        switch (action) {
                            case ACTION_TOGGLE_LEVER -> circuit.toggleLever(slot);
                            case ACTION_ROTATE_COMPONENT -> circuit.rotateComponent(slot);
                            case ACTION_ROTATE_TORCH -> circuit.rotateTorch(slot);
                            case ACTION_CYCLE_LEVER_ATTACHMENT -> circuit.cycleLeverAttachment(slot);
                            case ACTION_TOGGLE_COMPARATOR_MODE -> circuit.toggleComparatorMode(slot);
                            case ACTION_CYCLE_REPEATER_DELAY -> circuit.cycleRepeaterDelay(slot);
                            case ACTION_PRESS_BUTTON -> circuit.pressButton(slot, player.level().getGameTime());
                            case ACTION_CYCLE_BUTTON_ATTACHMENT -> circuit.cycleButtonAttachment(slot);
                            case ACTION_SET_SIGNAL_SOURCE_STRENGTH ->
                                    circuit.setSignalSourceStrength(slot, packet.signalSourceStrength());
                            case ACTION_SET_BLOCK_DETECTOR_TARGET -> {
                                String targetId = packet.detectorTarget();
                                if (targetId.isEmpty()) {
                                    circuit.setBlockDetectorTarget(slot, "");
                                } else {
                                    ResourceLocation id = ResourceLocation.tryParse(targetId);
                                    Block target = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
                                    if (target != null && target.asItem() instanceof BlockItem) {
                                        circuit.setBlockDetectorTarget(slot, targetId);
                                    }
                                }
                            }
                            case ACTION_SET_ITEM_DETECTOR_TARGET -> {
                                String targetId = packet.detectorTarget();
                                if (targetId.isEmpty()) {
                                    circuit.setItemDetectorTarget(slot, "");
                                } else {
                                    ResourceLocation id = ResourceLocation.tryParse(targetId);
                                    if (id != null && BuiltInRegistries.ITEM.getOptional(id).isPresent()) {
                                        circuit.setItemDetectorTarget(slot, targetId);
                                    }
                                }
                            }
                            case ACTION_SET_ENTITY_DETECTOR_TARGET -> {
                                String targetId = packet.entityDetectorTarget();
                                if (targetId.isEmpty()) {
                                    circuit.setEntityDetectorTarget(slot, "");
                                } else {
                                    ResourceLocation id = ResourceLocation.tryParse(targetId);
                                    EntityType<?> target = id == null
                                            ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
                                    if (target != null && SpawnEggItem.byId(target) != null) {
                                        circuit.setEntityDetectorTarget(slot, targetId);
                                    }
                                }
                            }
                            case ACTION_CYCLE_BLOCK_DETECTOR_SENSING_SIDE ->
                                    circuit.cycleBlockDetectorSensingSide(slot);
                        }
                        
                        // Save updated circuit NBT to the module stack
                        circuit.toStack(stack);
                    },
                    "configure redstone component"
            );

            if (updatedMachine != null) {
                // Recompute the whole machine so neighboring modules immediately reflect this change.
                RedstoneModuleItem.recomputeMachineCircuits(player.level(), packet.blockPos(), updatedMachine);
            }
        });
    }
}
