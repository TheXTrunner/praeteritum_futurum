package com.thextrunner.praeteritum_futurum.redstone;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/**
 * A lightweight snapshot of redstone circuit state intended for client rendering.
 * <p>
 * This is the bridge between the Logic Layer and the Render Layer in the three-layer
 * architecture. The server creates this snapshot after running propagation, serializes
 * it to NBT, and sends it to the client via {@link com.thextrunner.praeteritum_futurum.network.ClientboundRedstoneCircuitStatePacket}.
 * The client screen stores this state and reads from it for rendering overlays and tooltips,
 * without local propagation or inventory access.
 * <p>
 * <b>Three-Layer Architecture:</b>
 * <ul>
 *   <li><b>Inventory Layer</b> — stores ItemStacks in menu slots (RedstoneConfigMenu)</li>
 *   <li><b>Logic Layer</b> — holds component properties and runs circuit simulation (RedstoneCircuit)</li>
 *   <li><b>Render Layer</b> — displays data from this snapshot (RedstoneConfigScreen)</li>
 * </ul>
 * <p>
 * This class holds all the data the render layer needs: component types, rotations,
 * lever states, lock states, and computed signal strengths — without requiring the
 * client to run propagation or access inventory slots directly.
 * <p>
 * <b>Ownership:</b> Snapshot data is stored in private arrays and exposed through per-slot read
 * methods. NBT serialization creates detached data. The server refreshes the snapshot when circuit
 * state is synchronized; circuits without timed components may only be evaluated at the configured
 * interval, so a snapshot is not guaranteed to be replaced every game tick.
 */
public class RedstoneCircuitState {

    /** Number of component slots stored in each circuit snapshot. */
    public static final int GRID_SIZE = RedstoneCircuit.GRID_SIZE; // 54 slots

    /** RedstoneComponent ID per grid slot; -1 means the slot is empty. */
    private final int[] componentIds = new int[GRID_SIZE];

    /** Rotation per slot (0-3 for N/E/S/W). Used by REPEATER, COMPARATOR, and OBSERVER. */
    private final int[] rotations = new int[GRID_SIZE];

    /** Lever on/off state per slot. Only meaningful for LEVER. */
    private final boolean[] leverStates = new boolean[GRID_SIZE];

    /** Repeater locked state per slot. True when side-locked by another repeater/comparator output. */
    private final boolean[] repeaterLocked = new boolean[GRID_SIZE];

    /** Repeater frozen output value per slot (true=ON/15, false=OFF/0). Only meaningful when repeaterLocked is true. */
    private final boolean[] repeaterLockOutput = new boolean[GRID_SIZE];

    /** Repeater delay setting per slot (1-4 redstone ticks). */
    private final int[] repeaterDelays = new int[GRID_SIZE];

    /** Torch support direction per slot (0-4 for N/E/S/W/Standing). Only meaningful for TORCH. */
    private final int[] torchRotations = new int[GRID_SIZE];

    /** Lever attachment direction per slot (0-4 for N/E/S/W/Standing). Only meaningful for LEVER. */
    private final int[] leverRotations = new int[GRID_SIZE];

    /** Computed signal strength per slot (0-15). Calculated by server-side propagation. */
    private final int[] signalStrengths = new int[GRID_SIZE];

    /** Horizontal connection arms for each wire, encoded with one bit per direction's 3D data value. */
    private final int[] wireConnectionMasks = new int[GRID_SIZE];

    /** Output signal strength per slot (0-15). Used by REPEATER, COMPARATOR, and OBSERVER. */
    private final int[] outputSignals = new int[GRID_SIZE];

    /** Rear input strength used during the latest propagation pass for REPEATER and COMPARATOR. */
    private final int[] inputStrengths = new int[GRID_SIZE];


    /** Comparator subtract mode per slot. True = subtract mode, False = compare mode. Only meaningful for COMPARATOR. */
    private final boolean[] comparatorSubtract = new boolean[GRID_SIZE];

    /** Button pulse duration in game ticks per slot. Only meaningful for BUTTON. */
    private final int[] buttonDurations = new int[GRID_SIZE];

    /** Button attachment direction per slot (0-4 for N/E/S/W/floor-perched). */
    private final int[] buttonRotations = new int[GRID_SIZE];

    /** Configured strength per SIGNAL_SOURCE slot (0-15). */
    private final int[] signalSourceStrengths = new int[GRID_SIZE];

    /** Configured block registry ID per BLOCK_DETECTOR slot. */
    private final String[] blockDetectorTargets = new String[GRID_SIZE];

    /** Configured item registry ID per ITEM_DETECTOR slot. */
    private final String[] itemDetectorTargets = new String[GRID_SIZE];

    /** Configured entity-type registry ID per ENTITY_DETECTOR slot. */
    private final String[] entityDetectorTargets = new String[GRID_SIZE];

    /** Selected sensing edge per BLOCK_DETECTOR slot, including unset and legacy sentinels. */
    private final int[] blockDetectorSensingSides = new int[GRID_SIZE];

    /** Current world match state per BLOCK_DETECTOR slot. */
    private final boolean[] blockDetectorPowered = new boolean[GRID_SIZE];

    /** Current inventory match state per ITEM_DETECTOR slot. */
    private final boolean[] itemDetectorPowered = new boolean[GRID_SIZE];

    /** Current living-entity match state per ENTITY_DETECTOR slot. */
    private final boolean[] entityDetectorPowered = new boolean[GRID_SIZE];

    /**
     * Creates an empty circuit state with all slots cleared.
     */
    public RedstoneCircuitState() {
        for (int i = 0; i < GRID_SIZE; i++) {
            componentIds[i] = -1;
            repeaterDelays[i] = 1;
            buttonDurations[i] = RedstoneCircuit.STONE_BUTTON_DURATION_GAME_TICKS;
            buttonRotations[i] = 4;
            blockDetectorTargets[i] = "";
            itemDetectorTargets[i] = "";
            entityDetectorTargets[i] = "";
            blockDetectorSensingSides[i] = RedstoneCircuit.BLOCK_DETECTOR_SIDE_UNSELECTED;
        }
    }

    /**
     * Creates a snapshot from a RedstoneCircuit after propagation.
     *
     * @param circuit The circuit to snapshot
     */
    public RedstoneCircuitState(RedstoneCircuit circuit) {
        for (int i = 0; i < GRID_SIZE; i++) {
            RedstoneSlotData data = circuit.getSlotData(i);
            if (data == null || data.type == null) {
                componentIds[i] = -1;
            } else {
                componentIds[i] = data.type.getId();
                rotations[i] = data.rotation;
                torchRotations[i] = data.torchRotation;
                leverStates[i] = data.leverOn;
                leverRotations[i] = data.leverRotation;
                repeaterLocked[i] = data.repeaterLocked;
                repeaterLockOutput[i] = data.repeaterLockOutput;
                repeaterDelays[i] = data.repeaterDelay;
                comparatorSubtract[i] = data.comparatorSubtract;
                buttonDurations[i] = data.buttonDurationGameTicks;
                buttonRotations[i] = data.buttonRotation;
                signalSourceStrengths[i] = data.signalSourceStrength;
                blockDetectorTargets[i] = data.blockDetectorTarget;
                itemDetectorTargets[i] = data.itemDetectorTarget;
                entityDetectorTargets[i] = data.entityDetectorTarget;
                blockDetectorSensingSides[i] = data.blockDetectorSensingSide;
                blockDetectorPowered[i] = data.blockDetectorPowered;
                itemDetectorPowered[i] = data.itemDetectorPowered;
                entityDetectorPowered[i] = data.entityDetectorPowered;
                signalStrengths[i] = data.signalStrength;
                wireConnectionMasks[i] = data.type == RedstoneComponent.WIRE ? circuit.getWireConnectionMask(i) : 0;
                outputSignals[i] = data.outputSignal;
                inputStrengths[i] = data.inputStrength;
            }
        }
    }

    /**
     * Returns the component type at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return component type, or {@code null} when the slot is invalid or empty
     */
    public RedstoneComponent getComponent(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return null;
        int id = componentIds[slotIndex];
        if (id < 0) return null;
        return RedstoneComponent.fromId(id);
    }

    /**
     * Returns the rotation at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return component rotation, or zero when the slot is invalid
     */
    public int getRotation(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 0;
        return rotations[slotIndex];
    }

    /**
     * Returns the lever state at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return whether the lever is on, or {@code false} when the slot is invalid
     */
    public boolean getLeverState(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return false;
        return leverStates[slotIndex];
    }

    /**
     * Returns whether the repeater at the given slot index is locked.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return whether the repeater is locked, or {@code false} when the slot is invalid
     */
    public boolean isRepeaterLocked(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return false;
        return repeaterLocked[slotIndex];
    }

    /**
     * Returns the frozen output value of a locked repeater.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return frozen repeater output, or {@code false} when the slot is invalid
     */
    public boolean getRepeaterLockOutput(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return false;
        return repeaterLockOutput[slotIndex];
    }

    /** Returns the repeater delay setting in redstone ticks (1-4).
     *
     * @param slotIndex circuit grid slot to inspect
     * @return configured delay, or one tick when the slot is invalid
     */
    public int getRepeaterDelay(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 1;
        return repeaterDelays[slotIndex];
    }

    /**
     * Returns the torch rotation at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return torch attachment rotation, or zero when the slot is invalid
     */
    public int getTorchRotation(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 0;
        return torchRotations[slotIndex];
    }

    /**
     * Returns the lever attachment rotation at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return lever attachment rotation, or the default floor value when the slot is invalid
     */
    public int getLeverRotation(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 4;
        return leverRotations[slotIndex];
    }

    /**
     * Returns the signal strength at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return current signal strength, or zero when the slot is invalid
     */
    public int getSignalStrength(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 0;
        return signalStrengths[slotIndex];
    }

    /** Checks whether the rendered wire has a connection arm in the given direction.
     *
     * @param slotIndex circuit grid slot to inspect
     * @param direction direction of the connection arm
     * @return whether the wire connects that way, or {@code false} for invalid input
     */
    public boolean isWireConnected(int slotIndex, Direction direction) {
        return slotIndex >= 0 && slotIndex < GRID_SIZE && direction != null &&
                (wireConnectionMasks[slotIndex] & (1 << direction.get3DDataValue())) != 0;
    }

    /**
     * Returns the output signal strength at the given slot index.
     * Only meaningful for REPEATER and COMPARATOR (0=off, >0=on).
     *
     * @param slotIndex circuit grid slot to inspect
     * @return component output strength, or zero when the slot is invalid
     */
    public int getOutputSignal(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 0;
        return outputSignals[slotIndex];
    }

    /**
     * Returns whether the comparator at the given slot index is in subtract mode.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return whether subtract mode is active, or {@code false} when the slot is invalid
     */
    public boolean getComparatorSubtract(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return false;
        return comparatorSubtract[slotIndex];
    }

    /** Returns the button pulse duration in game ticks.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return configured pulse duration, or the stone-button duration when the slot is invalid
     */
    public int getButtonDurationGameTicks(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return RedstoneCircuit.STONE_BUTTON_DURATION_GAME_TICKS;
        return buttonDurations[slotIndex];
    }

    /** Returns the button attachment rotation at the given slot index.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return attachment rotation, or the default floor value when the slot is invalid
     */
    public int getButtonRotation(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 4;
        return buttonRotations[slotIndex];
    }

    /** Returns the configured output strength for a Signal Source slot.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return configured output strength, or zero when the slot is invalid
     */
    public int getSignalSourceStrength(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 0;
        return signalSourceStrengths[slotIndex];
    }

    /** Returns the configured target block registry ID for a detector slot.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return block registry ID, or an empty string when the target is unset or slot is invalid
     */
    public String getBlockDetectorTarget(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return "";
        return blockDetectorTargets[slotIndex] == null ? "" : blockDetectorTargets[slotIndex];
    }

    /** Returns the configured target item registry ID for a detector slot.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return item registry ID, or an empty string when the target is unset or slot is invalid
     */
    public String getItemDetectorTarget(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return "";
        return itemDetectorTargets[slotIndex] == null ? "" : itemDetectorTargets[slotIndex];
    }

    /** Returns the configured target entity-type registry ID for an Entity Detector slot.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return entity-type registry ID, or an empty string when the target is unset or slot is invalid
     */
    public String getEntityDetectorTarget(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return "";
        return entityDetectorTargets[slotIndex] == null ? "" : entityDetectorTargets[slotIndex];
    }

    /** Returns the selected sensing edge for a detector, or an unset/legacy sentinel.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return selected edge index or sentinel, defaulting to unselected for an invalid slot
     */
    public int getBlockDetectorSensingSide(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return RedstoneCircuit.BLOCK_DETECTOR_SIDE_UNSELECTED;
        return blockDetectorSensingSides[slotIndex];
    }

    /** Checks whether the detector currently matches a block through its linked I/O Module.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return whether the detector is powered by a matching block
     */
    public boolean isBlockDetectorPowered(int slotIndex) {
        return slotIndex >= 0 && slotIndex < GRID_SIZE && blockDetectorPowered[slotIndex];
    }

    /** Checks whether the Item Detector currently matches its adjacent Inventory Module.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return whether the detector is powered by a matching item
     */
    public boolean isItemDetectorPowered(int slotIndex) {
        return slotIndex >= 0 && slotIndex < GRID_SIZE && itemDetectorPowered[slotIndex];
    }

    /** Checks whether the Entity Detector currently matches a living entity.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return whether the detector is powered by a matching entity
     */
    public boolean isEntityDetectorPowered(int slotIndex) {
        return slotIndex >= 0 && slotIndex < GRID_SIZE && entityDetectorPowered[slotIndex];
    }

    /**
     * Returns the rear input strength used during the latest propagation pass.
     *
     * @param slotIndex circuit grid slot to inspect
     * @return latest component input strength, or zero when the slot is invalid
     */
    public int getInputStrength(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= GRID_SIZE) return 0;
        return inputStrengths[slotIndex];
    }


    /** Kept for callers using the former direction-derived accessor; {@code rotation} is ignored.
     *
     * @param slotIndex circuit grid slot to inspect
     * @param rotation legacy argument retained for source compatibility
     * @return latest component input strength
     */
    public int getInputStrength(int slotIndex, int rotation) {
        return getInputStrength(slotIndex);
    }

    /**
     * Converts a 2D grid coordinate to a slot index.
     *
     * @param x zero-based grid column
     * @param y zero-based grid row
     * @return row-major slot index
     */
    public static int slotIndex(int x, int y) {
        return y * RedstoneCircuit.GRID_WIDTH + x;
    }

    /**
     * Serializes the circuit state to NBT for network transmission.
     * Uses compact arrays instead of per-slot CompoundTags for efficiency.
     *
     * @return The NBT tag containing the circuit state
     */
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("ComponentIds", componentIds.clone());
        tag.putIntArray("Rotations", rotations.clone());
        tag.putIntArray("TorchRotations", torchRotations.clone());
        tag.putIntArray("LeverRotations", leverRotations.clone());
        tag.putIntArray("SignalStrengths", signalStrengths.clone());
        tag.putIntArray("WireConnectionMasks", wireConnectionMasks.clone());
        tag.putIntArray("OutputSignals", outputSignals.clone());
        tag.putIntArray("InputStrengths", inputStrengths.clone());
        tag.putIntArray("RepeaterDelays", repeaterDelays.clone());
        tag.putIntArray("ButtonDurations", buttonDurations.clone());
        tag.putIntArray("ButtonRotations", buttonRotations.clone());
        tag.putIntArray("SignalSourceStrengths", signalSourceStrengths.clone());

        ListTag detectorTargets = new ListTag();
        ListTag itemDetectorTargets = new ListTag();
        ListTag entityDetectorTargets = new ListTag();
        byte[] detectorPowered = new byte[GRID_SIZE];
        byte[] itemDetectorPowered = new byte[GRID_SIZE];
        byte[] entityDetectorPowered = new byte[GRID_SIZE];
        for (int i = 0; i < GRID_SIZE; i++) {
            detectorTargets.add(StringTag.valueOf(blockDetectorTargets[i] == null ? "" : blockDetectorTargets[i]));
            itemDetectorTargets.add(StringTag.valueOf(this.itemDetectorTargets[i] == null ? "" : this.itemDetectorTargets[i]));
            entityDetectorTargets.add(StringTag.valueOf(this.entityDetectorTargets[i] == null ? "" : this.entityDetectorTargets[i]));
            detectorPowered[i] = (byte) (blockDetectorPowered[i] ? 1 : 0);
            itemDetectorPowered[i] = (byte) (this.itemDetectorPowered[i] ? 1 : 0);
            entityDetectorPowered[i] = (byte) (this.entityDetectorPowered[i] ? 1 : 0);
        }
        tag.put("BlockDetectorTargets", detectorTargets);
        tag.put("ItemDetectorTargets", itemDetectorTargets);
        tag.put("EntityDetectorTargets", entityDetectorTargets);
        tag.putIntArray("BlockDetectorSensingSides", blockDetectorSensingSides.clone());
        tag.putByteArray("BlockDetectorPowered", detectorPowered);
        tag.putByteArray("ItemDetectorPowered", itemDetectorPowered);
        tag.putByteArray("EntityDetectorPowered", entityDetectorPowered);

        // Pack booleans into byte arrays for compactness
        byte[] leverBytes = new byte[GRID_SIZE];
        byte[] lockedBytes = new byte[GRID_SIZE];
        byte[] lockOutputBytes = new byte[GRID_SIZE];
        for (int i = 0; i < GRID_SIZE; i++) {
            leverBytes[i] = (byte) (leverStates[i] ? 1 : 0);
            lockedBytes[i] = (byte) (repeaterLocked[i] ? 1 : 0);
            lockOutputBytes[i] = (byte) (repeaterLockOutput[i] ? 1 : 0);
        }
        tag.putByteArray("LeverStates", leverBytes);
        tag.putByteArray("RepeaterLocked", lockedBytes);
        tag.putByteArray("RepeaterLockOutput", lockOutputBytes);

        byte[] subtractBytes = new byte[GRID_SIZE];
        for (int i = 0; i < GRID_SIZE; i++) {
            subtractBytes[i] = (byte) (comparatorSubtract[i] ? 1 : 0);
        }
        tag.putByteArray("ComparatorSubtract", subtractBytes);

        return tag;
    }

    /**
     * Deserializes the circuit state from NBT data.
     *
     * @param tag The NBT tag containing the circuit state
     * @return A new RedstoneCircuitState with the deserialized data
     */
    public static RedstoneCircuitState deserializeNBT(CompoundTag tag) {
        RedstoneCircuitState state = new RedstoneCircuitState();

        copyAvailableIntArray(tag, "ComponentIds", state.componentIds);
        copyAvailableIntArray(tag, "Rotations", state.rotations);
        copyAvailableIntArray(tag, "TorchRotations", state.torchRotations);
        copyAvailableIntArray(tag, "LeverRotations", state.leverRotations);
        copyAvailableIntArray(tag, "SignalStrengths", state.signalStrengths);
        copyAvailableIntArray(tag, "WireConnectionMasks", state.wireConnectionMasks);
        copyAvailableIntArray(tag, "OutputSignals", state.outputSignals);
        copyAvailableIntArray(tag, "InputStrengths", state.inputStrengths);
        copyAvailableIntArray(tag, "RepeaterDelays", state.repeaterDelays);
        copyAvailableIntArray(tag, "ButtonDurations", state.buttonDurations);
        copyAvailableIntArray(tag, "ButtonRotations", state.buttonRotations);
        if (tag.contains("SignalSourceStrengths")) {
            int[] strengths = tag.getIntArray("SignalSourceStrengths");
            for (int i = 0; i < Math.min(strengths.length, GRID_SIZE); i++) {
                state.signalSourceStrengths[i] = Math.clamp(strengths[i], 0, 15);
            }
        }
        if (tag.contains("BlockDetectorTargets")) {
            ListTag detectorTargets = tag.getList("BlockDetectorTargets", 8);
            for (int i = 0; i < Math.min(detectorTargets.size(), GRID_SIZE); i++) {
                state.blockDetectorTargets[i] = detectorTargets.getString(i);
            }
        }
        if (tag.contains("ItemDetectorTargets")) {
            ListTag detectorTargets = tag.getList("ItemDetectorTargets", 8);
            for (int i = 0; i < Math.min(detectorTargets.size(), GRID_SIZE); i++) {
                state.itemDetectorTargets[i] = detectorTargets.getString(i);
            }
        }
        if (tag.contains("EntityDetectorTargets")) {
            ListTag detectorTargets = tag.getList("EntityDetectorTargets", 8);
            for (int i = 0; i < Math.min(detectorTargets.size(), GRID_SIZE); i++) {
                state.entityDetectorTargets[i] = detectorTargets.getString(i);
            }
        }
        if (tag.contains("BlockDetectorSensingSides")) {
            int[] sides = tag.getIntArray("BlockDetectorSensingSides");
            for (int i = 0; i < Math.min(sides.length, GRID_SIZE); i++) {
                int side = sides[i];
                state.blockDetectorSensingSides[i] = side == RedstoneCircuit.BLOCK_DETECTOR_SIDE_LEGACY_AUTO ||
                        side == RedstoneCircuit.BLOCK_DETECTOR_SIDE_UNSELECTED || (side >= 0 && side < 4)
                        ? side : RedstoneCircuit.BLOCK_DETECTOR_SIDE_UNSELECTED;
            }
        }
        if (tag.contains("BlockDetectorPowered")) {
            byte[] bytes = tag.getByteArray("BlockDetectorPowered");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.blockDetectorPowered[i] = bytes[i] == 1;
            }
        }
        if (tag.contains("ItemDetectorPowered")) {
            byte[] bytes = tag.getByteArray("ItemDetectorPowered");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.itemDetectorPowered[i] = bytes[i] == 1;
            }
        }
        if (tag.contains("EntityDetectorPowered")) {
            byte[] bytes = tag.getByteArray("EntityDetectorPowered");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.entityDetectorPowered[i] = bytes[i] == 1;
            }
        }
        if (tag.contains("LeverStates")) {
            byte[] bytes = tag.getByteArray("LeverStates");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.leverStates[i] = bytes[i] == 1;
            }
        }
        if (tag.contains("RepeaterLocked")) {
            byte[] bytes = tag.getByteArray("RepeaterLocked");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.repeaterLocked[i] = bytes[i] == 1;
            }
        }
        if (tag.contains("RepeaterLockOutput")) {
            byte[] bytes = tag.getByteArray("RepeaterLockOutput");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.repeaterLockOutput[i] = bytes[i] == 1;
            }
        }
        if (tag.contains("ComparatorSubtract")) {
            byte[] bytes = tag.getByteArray("ComparatorSubtract");
            for (int i = 0; i < Math.min(bytes.length, GRID_SIZE); i++) {
                state.comparatorSubtract[i] = bytes[i] == 1;
            }
        }

        return state;
    }

    /** Copies an available serialized integer array without reading beyond either array's length.
     *
     * @param tag source NBT compound
     * @param key array key to read
     * @param destination fixed-size snapshot array to populate
     */
    private static void copyAvailableIntArray(CompoundTag tag, String key, int[] destination) {
        if (!tag.contains(key)) return;
        int[] source = tag.getIntArray(key);
        System.arraycopy(source, 0, destination, 0, Math.min(source.length, destination.length));
    }
}
