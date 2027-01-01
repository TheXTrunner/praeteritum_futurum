package com.thextrunner.praeteritum_futurum.redstone;

/**
 * Redstone component types available in the Redstone Module's circuit editor.
 * <p>
 * This enum is shared across all three layers:
 * <ul>
 *   <li><b>Inventory Layer</b> — maps vanilla ItemStacks to component types via
 *   {@link com.thextrunner.praeteritum_futurum.item.custom.RedstoneModuleItem#getComponentFromItem}</li>
 *   <li><b>Logic Layer</b> — stored in {@link RedstoneSlotData#type} to identify each slot's component</li>
 *   <li><b>Render Layer</b> — read from {@link RedstoneCircuitState} to select overlay textures and tooltip text</li>
 * </ul>
 * <p>
 * Each component has a display name and signal behavior:
 * <ul>
 *   <li><b>Wire</b> — passes signal from neighbors, decays by 1 per block</li>
 *   <li><b>Repeater</b> — passes signal in one direction, outputs full strength (15), can be side-locked</li>
 *   <li><b>Comparator</b> — compares or subtracts side inputs from its rear input and outputs a signal strength</li>
 *   <li><b>Torch</b> — wall-mounted torches invert support power; the grid's standing state is always on</li>
 *   <li><b>Lever</b> — toggleable power source, outputs 15 when ON, 0 when OFF</li>
 *   <li><b>Button</b> — momentary power source, outputs 15 for its configured pulse duration</li>
 *   <li><b>Observer</b> — detects stable block-state changes in the slot it faces and emits a delayed pulse</li>
 *   <li><b>Signal Source</b> — configurable analog source, outputs a selected strength from 0 to 15</li>
 *   <li><b>Block Detector</b> — reads a configured block target through an adjacent I/O Module</li>
 *   <li><b>Item Detector</b> — reads a configured item target from an adjacent Inventory Module</li>
 *   <li><b>Entity Detector</b> — reads living entities through an adjacent I/O Module</li>
 *   <li><b>Redstone Block</b> — constant power source, outputs 15</li>
 *   <li><b>Wall</b> — conductive support block, not an independent source; strong power can pass from it to adjacent dust</li>
 * </ul>
 */
public enum RedstoneComponent {
    /** Dust that propagates and attenuates neighboring signal. */
    WIRE("Wire", 0),
    /** Directional component with delayed full-strength output and optional side locking. */
    REPEATER("Repeater", 1),
    /** Component that compares or subtracts side inputs from its rear input. */
    COMPARATOR("Comparator", 2),
    /** Inverting source attached to a support block. */
    TORCH("Torch", 3),
    /** Player-controlled source that emits while switched on. */
    LEVER("Lever", 4),
    /** Constant full-strength source. */
    REDSTONE_BLOCK("Redstone Block", 5),
    /** Conductive support that can pass strong power to adjacent dust. */
    WALL("Wall", 6),
    /** Temporary source with a material-dependent pulse duration. */
    BUTTON("Button", 7),
    /** Watches a faced slot for stable state changes and emits a delayed pulse. */
    OBSERVER("Observer", 8),
    /** Configurable source that emits a selected strength from zero to fifteen. */
    SIGNAL_SOURCE("Signal Source", 9),
    /** Reads a configured block target through an adjacent I/O Module. */
    BLOCK_DETECTOR("Block Detector", 10),
    /** Reads a configured item target from an adjacent Inventory Module. */
    ITEM_DETECTOR("Item Detector", 11),
    /** Reads configured living-entity targets through an adjacent I/O Module. */
    ENTITY_DETECTOR("Entity Detector", 12);

    private final String displayName;
    private final int id;

    /** Associates a persisted numeric ID and UI label with the component.
     *
     * @param displayName human-readable component label
     * @param id stable serialized component ID
     */
    RedstoneComponent(String displayName, int id) {
        this.displayName = displayName;
        this.id = id;
    }

    /** Returns the component label used by the circuit editor.
     *
     * @return human-readable component name
     */
    public String getDisplayName() {
        return displayName;
    }

    /** Returns the stable numeric ID used to serialize this component.
     *
     * @return persisted component ID
     */
    public int getId() {
        return id;
    }

    /** Resolves a component from its persisted numeric ID.
     *
     * @param id serialized component ID
     * @return matching component, or {@code null} for an unknown ID
     */
    public static RedstoneComponent fromId(int id) {
        for (RedstoneComponent comp : values()) {
            if (comp.id == id) return comp;
        }
        return null;
    }
}
