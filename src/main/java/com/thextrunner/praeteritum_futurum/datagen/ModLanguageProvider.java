package com.thextrunner.praeteritum_futurum.datagen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * Generates language JSON files (en_us.lang) for all mod strings.
 * <p>
 * Includes translations for:
 * <ul>
 *   <li>Item, block, creative tab, and tag display names</li>
 *   <li>Key bindings and Redstone editor controls</li>
 *   <li>Shared and module-specific tooltips and configuration modes</li>
 *   <li>Blueprint, compass, and machine-access feedback</li>
 *   <li>Config screen labels and options, grouped by category</li>
 *   <li>Text input and anvil name input screens</li>
 * </ul>
 */
public class ModLanguageProvider extends LanguageProvider {
    /** Creates the language-file provider for the requested locale.
     *
     * @param output generated-resource output location
     * @param locale language code written by this provider
     */
    public ModLanguageProvider(PackOutput output, String locale) {
        super(output, PraeteritumFuturumMod.MODID, locale);
    }

    /** Registers translated names and text used by the mod's items, screens, and configuration. */
    @Override
    protected void addTranslations() {
        // Item names: tools, materials, and artifacts
        addItem(ModItems.ANOMALY_COMPASS, "Anomaly Compass");
        addItem(ModItems.SALVAGE_SCRAP, "Salvage Scrap");
        addItem(ModItems.YOOL, "Yool");
        addItem(ModItems.SALVAGE_CUTTER, "Salvage Cutter");
        addItem(ModItems.EXPERIENCE_SIPHON, "Experience Siphon");
        addItem(ModItems.REFINED_SCRAP, "Refined Scrap");
        addItem(ModItems.STRANGE_ARTIFACT, "Strange Artifact");

        // Item names: modules
        addItem(ModItems.INVENTORY_MODULE, "Inventory Module");
        addItem(ModItems.TANK_MODULE, "Tank Module");
        addItem(ModItems.CATCHER_MODULE, "Catcher Module");
        addItem(ModItems.IO_MODULE, "IO Module");
        addItem(ModItems.FILTER_MODULE, "Filter Module");
        addItem(ModItems.SMELTING_MODULE, "Smelting Module");
        addItem(ModItems.BLAST_MODULE, "Blast Module");
        addItem(ModItems.SMOKER_MODULE, "Smoker Module");
        addItem(ModItems.STONECUTTER_MODULE, "Stonecutter Module");
        addItem(ModItems.CRAFTER_MODULE, "Crafter Module");
        addItem(ModItems.COMPOSTER_MODULE,"Composter Module");
        addItem(ModItems.GRINDSTONE_MODULE, "Grindstone Module");
        addItem(ModItems.CARTOGRAPHY_MODULE, "Cartography Module");
        addItem(ModItems.ANVIL_MODULE, "Anvil Module");
        addItem(ModItems.BREWING_MODULE, "Brewing Module");
        addItem(ModItems.EJECTION_MODULE, "Ejection Module");
        addItem(ModItems.FEEDER_MODULE, "Feeder Module");
        addItem(ModItems.APIARY_MODULE, "Apiary Module");
        addItem(ModItems.FORESTER_MODULE, "Forester Module");
        addItem(ModItems.FISHING_MODULE, "Fishing Module");
        addItem(ModItems.GRINDER_MODULE, "Grinder Module");
        addItem(ModItems.BLOCK_MANIPULATOR_MODULE, "Block Manipulator Module");
        addItem(ModItems.JUKEBOX_MODULE, "Jukebox Module");

        add("module.praeteritum_futurum.tank_module.mode.disabled", "Disabled");
        add("module.praeteritum_futurum.tank_module.mode.input", "Input");
        add("module.praeteritum_futurum.tank_module.mode.output", "Output");
        add("module.praeteritum_futurum.tank_module.mode.disabled.description", "This slot is ignored");
        add("module.praeteritum_futurum.tank_module.mode.input.description", "Pull fluid containers from this inventory");
        add("module.praeteritum_futurum.tank_module.mode.output.description", "Return emptied or filled containers to this inventory");
        addItem(ModItems.REDSTONE_MODULE, "Redstone Module");
        addItem(ModItems.SIGNAL_SOURCE, "Signal Source");
        addItem(ModItems.BLOCK_DETECTOR, "Block Detector");
        addItem(ModItems.ITEM_DETECTOR, "Item Detector");
        addItem(ModItems.ENTITY_DETECTOR, "Entity Detector");
        add("fluid.praeteritum_futurum.experience", "Experience");

        // Item names: blueprint
        addItem(ModItems.BLUEPRINT, "Blueprint");

        // Block names
        addBlock(ModBlocks.SALVAGE_FRAMING, "Salvage Framing");
        addBlock(ModBlocks.ADVANCED_SALVAGE, "Advanced Salvage");
        addBlock(ModBlocks.MACHINE_FRAMEWORK, "Machine Framework");
        addBlock(ModBlocks.ADVANCED_FRAMEWORK, "Advanced Framework");
        addBlock(ModBlocks.SCRAP_BLOCK, "Scrap Block");

        // Creative tab name
        add("itemGroup.praeteritum_futurum.praeteritum_tab", "Praeteritum Futurum");

        // Item and block tag names
        add("tag.item.praeteritum_futurum.machine_modules", "Machine Modules");
        add("tag.item.praeteritum_futurum.configurable_modules", "Configurable Modules");
        add("tag.item.praeteritum_futurum.redstone_control_modules", "Redstone-Controlled Modules");
        add("tag.item.praeteritum_futurum.processing_modules", "Processing Modules");
        add("tag.item.praeteritum_futurum.logistics_modules", "Logistics Modules");
        add("tag.block.praeteritum_futurum.salvage_blocks", "Salvage Blocks");

        // Key binding category and action names
        add("key.categories.praeteritum_futurum", "Praeteritum Futurum");
        add("key.praeteritum_futurum.configure_redstone_component", "Configure Redstone Component");

        // Redstone editor: configuration button labels and help
        add("screen.praeteritum_futurum.redstone.configure_button_title", "Configure components");
        add("screen.praeteritum_futurum.redstone.configure_button_mode_active", "Active (Config Mode)");
        add("screen.praeteritum_futurum.redstone.configure_button_key_active", "Active (held key)");
        add("screen.praeteritum_futurum.redstone.configure_button_inactive", "Inactive");
        add("screen.praeteritum_futurum.redstone.configure_key_tooltip",
                "Hold %s to configure components");
        add("screen.praeteritum_futurum.redstone.configure_button_toggle",
                "Click to toggle persistent Config Mode");

        // Shared tooltips: configuration status and Redstone control
        add("tooltip.praeteritum_futurum.configured", "Configured");
        add("tooltip.praeteritum_futurum.not_configured", "Not configured");
        add("tooltip.praeteritum_futurum.contents_saved", "Contents saved");
        add("tooltip.praeteritum_futurum.redstone_control.title", "Redstone control");
        add("tooltip.praeteritum_futurum.redstone_control.mode.ignore", "Always run");
        add("tooltip.praeteritum_futurum.redstone_control.mode.high", "Run when powered");
        add("tooltip.praeteritum_futurum.redstone_control.mode.low", "Run when unpowered");
        add("tooltip.praeteritum_futurum.redstone_control.mode.pulse", "Activate on pulse");
        add("tooltip.praeteritum_futurum.redstone_control.pulse_description", "Runs one operation on redstone pulse");
        add("tooltip.praeteritum_futurum.redstone_control.signal_description", "Uses enabled I/O input faces and adjacent Redstone Module signals");
        add("tooltip.praeteritum_futurum.fishing_module.summary", "Stores fishing rods and queues vanilla fishing loot");
        add("tooltip.praeteritum_futurum.jukebox.pulse_description", "Each rising edge queues one disc; a playing disc finishes first");
        add("tooltip.praeteritum_futurum.jukebox.signal_description", "Redstone gates queued discs; a playing disc always finishes");
        add("tooltip.praeteritum_futurum.redstone_control.source_hint", "Right-click a red badge to include or ignore its signal");
        add("tooltip.praeteritum_futurum.redstone_control.source.toggle_hint", "Right-click the red badge to include or ignore this signal");

        // Shared tooltips: navigation and module requirements
        add("tooltip.praeteritum_futurum.close_configuration", "Close configuration");
        add("tooltip.praeteritum_futurum.cycle_hint", "Click to cycle; Shift-click to cycle backward");
        add("tooltip.praeteritum_futurum.requires_adjacent_compatible_module", "Requires an adjacent compatible module");
        add("tooltip.praeteritum_futurum.requires_adjacent_io_module", "Requires an adjacent I/O module");
        add("tooltip.praeteritum_futurum.no_compatible_adjacent_module", "No compatible adjacent module");
        add("tooltip.praeteritum_futurum.processing.redstone_signal_source",
                "Configured I/O inputs or adjacent Redstone Modules can provide control");

        // Shared tooltips: grid directions and machine-side labels
        add("tooltip.praeteritum_futurum.grid_direction_slot", "%s slot");
        add("tooltip.praeteritum_futurum.grid_direction_connection", "%s connection");
        add("tooltip.praeteritum_futurum.grid_direction_io_connection", "%s I/O connection");
        add("tooltip.praeteritum_futurum.direction.grid.up", "Up");
        add("tooltip.praeteritum_futurum.direction.grid.down", "Down");
        add("tooltip.praeteritum_futurum.direction.grid.left", "Left");
        add("tooltip.praeteritum_futurum.direction.grid.right", "Right");
        add("tooltip.praeteritum_futurum.direction.side.front", "Front");
        add("tooltip.praeteritum_futurum.direction.side.back", "Back");
        add("tooltip.praeteritum_futurum.direction.side.left", "Left");
        add("tooltip.praeteritum_futurum.direction.side.right", "Right");
        add("tooltip.praeteritum_futurum.direction.side.up", "Top");
        add("tooltip.praeteritum_futurum.direction.side.down", "Bottom");

        // Shared tooltips: field labels and common state values
        add("tooltip.praeteritum_futurum.label.rename_items_to", "Rename items to: ");
        add("tooltip.praeteritum_futurum.label.selection", "Selection: ");
        add("tooltip.praeteritum_futurum.label.mode", "Mode: ");
        add("tooltip.praeteritum_futurum.label.inventory_mode", "Inventory mode: ");
        add("tooltip.praeteritum_futurum.label.io_link", "I/O link: ");
        add("tooltip.praeteritum_futurum.label.playlist_mode", "Playlist mode: ");
        add("tooltip.praeteritum_futurum.machine_face", "Machine face: %s");
        add("tooltip.praeteritum_futurum.face_configurations", "Face configurations:");
        add("tooltip.praeteritum_futurum.face_configuration_entry", " • %s: %s");
        add("tooltip.praeteritum_futurum.selected", "Selected");
        add("tooltip.praeteritum_futurum.not_selected", "Not selected");
        add("tooltip.praeteritum_futurum.active", "Active");
        add("tooltip.praeteritum_futurum.inactive", "Inactive");
        add("tooltip.praeteritum_futurum.not_set", "Not set");
        add("tooltip.praeteritum_futurum.module_status.apiary_bees", "Bees: %s / %s");
        add("tooltip.praeteritum_futurum.module_status.apiary_honey", "Honey: %s / %s");
        add("tooltip.praeteritum_futurum.module_status.fuel", "Fuel: %s%%");
        add("tooltip.praeteritum_futurum.module_status.progress", "Progress: %s%%");
        add("tooltip.praeteritum_futurum.module_status.queued_items", "Queued items: %s");
        add("tooltip.praeteritum_futurum.module_status.crafter_output", "Recipe output: %s × %s");
        add("tooltip.praeteritum_futurum.module_status.crafter_output_missing", "Recipe output: No matching recipe");
        add("tooltip.praeteritum_futurum.module_status.stonecutter_output", "Selected output: %s");
        add("tooltip.praeteritum_futurum.module_status.stonecutter_output_not_set", "Selected output: Not set");
        add("tooltip.praeteritum_futurum.module_status.jukebox_empty", "Disc: None");
        add("tooltip.praeteritum_futurum.module_status.jukebox_mode_disabled", "Playback mode: Manual only");
        add("tooltip.praeteritum_futurum.module_status.jukebox_mode_queue", "Playback mode: Queue");
        add("tooltip.praeteritum_futurum.module_status.jukebox_mode_shuffle", "Playback mode: Shuffle");
        add("tooltip.praeteritum_futurum.module_status.jukebox_loaded", "Loaded: %s");
        add("tooltip.praeteritum_futurum.module_status.jukebox_playing", "Playing: %s");
        add("tooltip.praeteritum_futurum.module_status.fishing_not_open_water", "Open water: No");
        add("tooltip.praeteritum_futurum.module_status.fishing_open_water", "Open water: Yes");
        add("tooltip.praeteritum_futurum.module_status.fishing_target_none", "Open water: No target selected");

        // Anvil module: custom-name controls
        add("tooltip.praeteritum_futurum.edit_anvil_name", "Edit the custom name");

        // Crafter module: center action
        add("tooltip.praeteritum_futurum.crafter.configure", "Configure crafting recipe");
        add("tooltip.praeteritum_futurum.crafter.configure_hint", "Click to open recipe and contents settings");

        // Target item selection controls
        add("tooltip.praeteritum_futurum.target_item", "Target item");
        add("tooltip.praeteritum_futurum.select_target_item", "Click with an item on your cursor to select it");
        add("tooltip.praeteritum_futurum.clear_target_item", "Click with an empty cursor to clear it");

        // Block Manipulator module: I/O selection and operation modes
        add("tooltip.praeteritum_futurum.block_manipulator.io_selected", "Uses this I/O module's configured faces for block processing");
        add("tooltip.praeteritum_futurum.block_manipulator.io_not_selected", "This I/O module is not selected for block processing");
        add("tooltip.praeteritum_futurum.block_manipulator.select_io", "Click to select or deselect this I/O module");
        add("tooltip.praeteritum_futurum.block_manipulator.mode.disabled", "Disabled");
        add("tooltip.praeteritum_futurum.block_manipulator.mode.place", "Place");
        add("tooltip.praeteritum_futurum.block_manipulator.mode.break", "Break");
        add("tooltip.praeteritum_futurum.block_manipulator.disabled_description", "No block operation is configured for this direction");
        add("tooltip.praeteritum_futurum.block_manipulator.place_description", "Places blocks from the configured PLACE inventories");
        add("tooltip.praeteritum_futurum.block_manipulator.break_description", "Breaks blocks into the configured BREAK inventories");

        // Ejection module: I/O links and pulse behavior
        add("tooltip.praeteritum_futurum.ejection_module.io_enabled", "OUTPUT/OPEN faces provide the ejection route");
        add("tooltip.praeteritum_futurum.ejection_module.io_disabled", "Disabled links do not provide an ejection route");
        add("tooltip.praeteritum_futurum.ejection_module.pulse_description", "Runs one ejection pass when the signal changes from off to on");
        add("module.praeteritum_futurum.ejection_module.pulse_mode", "Eject on pulse");

        // Jukebox module: playlist controls
        add("tooltip.praeteritum_futurum.jukebox.cycle_mode_hint", "Click to cycle mode; Shift-click to cycle backward");
        add("tooltip.praeteritum_futurum.jukebox.select_connection_hint", "Click to connect and start Queue; Shift-click to start Shuffle");

        // Filter module: filter status; Redstone module: circuit capacity
        add("tooltip.praeteritum_futurum.filter_mode", "Mode: %s");
        add("tooltip.praeteritum_futurum.filter_items", "Filter items: %s / %s");
        add("tooltip.praeteritum_futurum.filter_fluids", "Filter fluids: %s / %s");
        add("tooltip.praeteritum_futurum.redstone.circuit_slots", "Circuit: %s / %s slots");

        // Processing module inventory modes
        addStandardProcessingModes("anvil_module");
        addStandardProcessingModes("apiary_module");
        addForesterModes();
        addFuelProcessingModes("blast_module");
        addBrewingModes();
        addStandardProcessingModes("cartography_module");
        addStandardProcessingModes("composter_module");
        addGrindstoneModes();
        addFuelProcessingModes("smelting_module");
        addFuelProcessingModes("smoker_module");
        addStandardProcessingModes("stonecutter_module");
        addCrafterModes();
        addIoFaceModes();

        // Ejection module: inventory and I/O modes
        add("module.praeteritum_futurum.ejection_module.inventory_mode.disabled", "Disabled");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.disabled.description", "No items are taken from this inventory for ejection");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.dispense", "Dispense");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.dispense.description", "Use dispenser behavior to eject items through an enabled I/O output face");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.drop", "Drop");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.drop.description", "Drop items as entities through an enabled I/O output face");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.catch", "Catch");
        add("module.praeteritum_futurum.ejection_module.inventory_mode.catch.description", "Catch returned item entities for routing back into an inventory");
        add("module.praeteritum_futurum.ejection_module.io_mode.disabled", "Disabled");
        add("module.praeteritum_futurum.ejection_module.io_mode.enabled", "Enabled");

        // Filter module: whitelist and blacklist modes
        add("module.praeteritum_futurum.filter_module.mode.whitelist", "Whitelist");
        add("module.praeteritum_futurum.filter_module.mode.whitelist.description", "Only listed items pass the filter");
        add("module.praeteritum_futurum.filter_module.mode.blacklist", "Blacklist");
        add("module.praeteritum_futurum.filter_module.mode.blacklist.description", "Listed items are blocked; other items pass");
        // Jukebox module: playlist modes
        add("module.praeteritum_futurum.jukebox_module.mode.disabled", "Disabled");
        add("module.praeteritum_futurum.jukebox_module.mode.disabled.description", "Automatic playlist loading is off; manually inserted discs can still play");
        add("module.praeteritum_futurum.jukebox_module.mode.queue", "Queue");
        add("module.praeteritum_futurum.jukebox_module.mode.queue.description", "Play discs in playlist order, then loop back to the start");
        add("module.praeteritum_futurum.jukebox_module.mode.shuffle", "Shuffle");
        add("module.praeteritum_futurum.jukebox_module.mode.shuffle.description", "Play every playlist disc in a shuffled order before reshuffling");

        // Module configuration screens: navigation and filter controls
        add("screen.praeteritum_futurum.back", "<- Back");
        add("screen.praeteritum_futurum.machine_config.title", "Machine Configuration");
        add("screen.praeteritum_futurum.return_to_machine", "Return to machine");
        add("screen.praeteritum_futurum.return_to_machine.description", "Close this module's configuration and reopen the machine");
        add("screen.praeteritum_futurum.crafter.mode.recipe", "Recipe");
        add("screen.praeteritum_futurum.crafter.mode.contents", "Contents");
        add("screen.praeteritum_futurum.crafter.recipe_hint", "Click an item to set a recipe cell");
        add("screen.praeteritum_futurum.crafter.recipe_clear_hint", "Right-click or empty-click to clear");
        add("screen.praeteritum_futurum.crafter.contents_hint", "Real ingredients filtered by recipe");
        add("screen.praeteritum_futurum.filter.mode", "Mode: %s");
        add("screen.praeteritum_futurum.filter.title", "Filter mode");
        add("screen.praeteritum_futurum.filter.toggle_hint", "Click to switch modes");
        add("screen.praeteritum_futurum.filter.fluid_sample", "Fluid: %s");
        add("screen.praeteritum_futurum.filter.item_filter_hint", "Left-click with held item: item filter");
        add("screen.praeteritum_futurum.filter.fluid_sample_hint",
                "Right-click held fluid container: sample fluid");

        // Text input screen controls
        add("screen.praeteritum_futurum.text_input.clear_name", "Clear name");
        add("screen.praeteritum_futurum.text_input.clear_name.description", "Remove the current custom name");
        add("screen.praeteritum_futurum.text_input.save_name", "Save name");
        add("screen.praeteritum_futurum.text_input.save_name.description", "Apply this name to the anvil module");

        // Machine access tooltip
        add("tooltip.praeteritum_futurum.machine_access.title", "Machine access");
        add("tooltip.praeteritum_futurum.machine_access.change_permission", "Only the owner or a creative admin can change this setting");

        // Blueprint tooltip: contents, requirements, and player instructions
        add("tooltip.praeteritum_futurum.blueprint.inventory_unavailable", "Inventory unavailable");
        add("tooltip.praeteritum_futurum.blueprint.creative_costs_waived", "Creative mode: material costs are waived");
        add("tooltip.praeteritum_futurum.blueprint.all_materials_available", "You have all required materials");
        add("tooltip.praeteritum_futurum.blueprint.missing_materials", "Missing materials:");
        add("tooltip.praeteritum_futurum.blueprint.missing_material_entry", " • %sx %s");
        add("tooltip.praeteritum_futurum.blueprint.invalid_data", "Invalid blueprint data");
        add("tooltip.praeteritum_futurum.blueprint.summary", "Stores %s modules and %s redstone components");
        add("tooltip.praeteritum_futurum.blueprint.shift_missing", "Hold Shift to see missing materials");
        add("tooltip.praeteritum_futurum.blueprint.right_click_apply", "Right-click a machine to apply");
        add("tooltip.praeteritum_futurum.blueprint.reset_recipe", "Use in crafting table to reset");
        add("tooltip.praeteritum_futurum.blueprint.empty_status", "Status: Empty");
        add("tooltip.praeteritum_futurum.blueprint.shift_copy", "Shift + Right-Click a machine to copy");

        // Blueprint feedback: copy and apply results
        add("message.praeteritum_futurum.blueprint.empty_machine", "Cannot copy: Targeted machine framework is empty!");
        add("message.praeteritum_futurum.blueprint.copied", "Blueprint copied! Recorded %s modules.");
        add("message.praeteritum_futurum.blueprint.machine_locked", "This machine is locked! Only the owner can apply blueprints.");
        add("message.praeteritum_futurum.blueprint.blank", "Blueprint is blank! Shift + Right-Click a configured machine first.");
        add("message.praeteritum_futurum.blueprint.target_not_empty", "Target Machine Framework must be empty to apply a blueprint!");
        add("message.praeteritum_futurum.blueprint.invalid", "Blueprint data is invalid and cannot be applied.");
        add("message.praeteritum_futurum.blueprint.missing_materials", "Missing materials:");
        add("message.praeteritum_futurum.blueprint.material_entry", "%sx %s");
        add("message.praeteritum_futurum.blueprint.applied", "Blueprint applied successfully!");

        // Anomaly Compass feedback messages
        add("message.praeteritum_futurum.anomaly_compass.target_cycled", "Anomaly Signal Cycled: Target %s / %s");
        add("message.praeteritum_futurum.anomaly_compass.calibrated", "Anomaly Signal Calibrated! Target locked (%s nearby).");
        add("message.praeteritum_futurum.anomaly_compass.no_signatures", "No anomalous signatures detected nearby...");

        // Redstone editor: component display names
        add("screen.praeteritum_futurum.redstone.component.wire", "Wire");
        add("screen.praeteritum_futurum.redstone.component.repeater", "Repeater");
        add("screen.praeteritum_futurum.redstone.component.comparator", "Comparator");
        add("screen.praeteritum_futurum.redstone.component.torch", "Torch");
        add("screen.praeteritum_futurum.redstone.component.lever", "Lever");
        add("screen.praeteritum_futurum.redstone.component.redstone_block", "Redstone Block");
        add("screen.praeteritum_futurum.redstone.component.wall", "Wall");
        add("screen.praeteritum_futurum.redstone.component.button", "Button");
        add("screen.praeteritum_futurum.redstone.component.observer", "Observer");
        add("screen.praeteritum_futurum.redstone.component.signal_source", "Signal Source");
        add("screen.praeteritum_futurum.redstone.component.block_detector", "Block Detector");
        add("screen.praeteritum_futurum.redstone.component.item_detector", "Item Detector");
        add("screen.praeteritum_futurum.redstone.component.entity_detector", "Entity Detector");

        // Redstone tooltips: shared facing, attachment, and state fields
        add("tooltip.praeteritum_futurum.redstone.facing", "Facing: %s");
        add("tooltip.praeteritum_futurum.redstone.state", "State: %s");
        add("tooltip.praeteritum_futurum.redstone.standing", "Standing (no wall)");
        add("tooltip.praeteritum_futurum.redstone.attached", "Attached: %s");
        add("tooltip.praeteritum_futurum.redstone.attached_border", "Attached: %s (border)");
        add("tooltip.praeteritum_futurum.redstone.attachment", "Attachment: %s");
        add("tooltip.praeteritum_futurum.redstone.attachment_border", "Attachment: %s (border)");

        // Redstone tooltips: component configuration hints
        add("tooltip.praeteritum_futurum.redstone.torch_rotate_hint", "(Config Mode: Right-click to rotate)");
        add("tooltip.praeteritum_futurum.redstone.observer_watches", "Watches: %s");
        add("tooltip.praeteritum_futurum.redstone.observer_output", "Output: %s");
        add("tooltip.praeteritum_futurum.redstone.observer_rotate_hint", "(Config Mode: Right-click to rotate)");
        add("tooltip.praeteritum_futurum.redstone.lever_config_hint", "(Config Mode: Left-click toggle, Right-click cycle attachment)");
        add("tooltip.praeteritum_futurum.redstone.button_pulse", "Pulse: %s game ticks (%s redstone ticks)");
        add("tooltip.praeteritum_futurum.redstone.button_floor_perched", "Attachment: Floor-perched");
        add("tooltip.praeteritum_futurum.redstone.button_config_hint", "(Config Mode: Left-click press, Right-click cycle attachment)");
        add("tooltip.praeteritum_futurum.redstone.configured_output", "Configured output: %s / 15");
        add("tooltip.praeteritum_futurum.redstone.signal_source_config_hint", "Config Mode: Left-click to set strength");
        add("tooltip.praeteritum_futurum.redstone.target", "Target: %s");
        add("tooltip.praeteritum_futurum.redstone.not_set", "Not set");
        add("tooltip.praeteritum_futurum.redstone.sensing_no_io", "Sensing side: No adjacent I/O Module");
        add("tooltip.praeteritum_futurum.redstone.sensing_automatic", "Sensing side: Automatic (%s)");
        add("tooltip.praeteritum_futurum.redstone.sensing_either", "Sensing side: Either (existing setting)");
        add("tooltip.praeteritum_futurum.redstone.sensing_choose", "Sensing side: Choose a side");
        add("tooltip.praeteritum_futurum.redstone.sensing_side", "Sensing side: %s");
        add("tooltip.praeteritum_futurum.redstone.sensing_disconnected", "Sensing side: %s (no adjacent I/O)");
        add("tooltip.praeteritum_futurum.redstone.match", "Match: %s");
        add("tooltip.praeteritum_futurum.redstone.yes", "Yes");
        add("tooltip.praeteritum_futurum.redstone.no", "No");
        add("tooltip.praeteritum_futurum.redstone.block_detector_config_hint", "Config Mode: hold a block and left-click to set; empty cursor left-click to clear");
        add("tooltip.praeteritum_futurum.redstone.block_detector_switch_hint", "Right-click to switch sensing side");
        add("tooltip.praeteritum_futurum.redstone.any_non_air", "Any non-air block");
        add("tooltip.praeteritum_futurum.redstone.item_detector_config_hint", "Config Mode: hold an item and left-click to set; empty cursor left-click to clear");
        add("tooltip.praeteritum_futurum.redstone.item_detector_switch_hint", "Right-click to switch Inventory Module");
        add("tooltip.praeteritum_futurum.redstone.entity_detector_config_hint", "Config Mode: hold a spawn egg to filter by type; empty cursor clears the filter to detect any living entity, including players");
        add("tooltip.praeteritum_futurum.redstone.entity_detector_switch_hint", "Right-click to switch sensing side");
        add("tooltip.praeteritum_futurum.redstone.any_living_entity", "Any living entity, including players");
        add("tooltip.praeteritum_futurum.redstone.sensing_no_inventory", "Sensing side: No adjacent Inventory Module");

        add("tooltip.praeteritum_futurum.redstone.any_item", "Any item");

        // Redstone tooltips: component outputs, statuses, and behavior descriptions
        add("tooltip.praeteritum_futurum.redstone.on", "ON (15)");
        add("tooltip.praeteritum_futurum.redstone.off", "OFF (0)");
        add("tooltip.praeteritum_futurum.redstone.pressed", "PRESSED (15)");
        add("tooltip.praeteritum_futurum.redstone.released", "Released (0)");
        add("tooltip.praeteritum_futurum.redstone.on_standing", "ON (15) - Standing");
        add("tooltip.praeteritum_futurum.redstone.torch_standing_description", "(Acts like redstone block)");
        add("tooltip.praeteritum_futurum.redstone.torch_wall_description", "(Inverts the signal at its support block)");
        add("tooltip.praeteritum_futurum.redstone.powered", "Powered: %s / 15");
        add("tooltip.praeteritum_futurum.redstone.pulsing", "PULSING (15)");
        add("tooltip.praeteritum_futurum.redstone.idle", "Idle (0)");
        add("tooltip.praeteritum_futurum.redstone.observer_pulse_description", "Pulse: 2 game ticks after a detected change");
        add("tooltip.praeteritum_futurum.redstone.repeater_delay_singular", "Delay: %s redstone tick (%s game ticks)");
        add("tooltip.praeteritum_futurum.redstone.repeater_delay_plural", "Delay: %s redstone ticks (%s game ticks)");
        add("tooltip.praeteritum_futurum.redstone.repeater_config_hint", "(Config Mode: Left-click delay, Right-click rotate)");
        add("tooltip.praeteritum_futurum.redstone.locked_on", "LOCKED ON");
        add("tooltip.praeteritum_futurum.redstone.locked_off", "LOCKED OFF");
        add("tooltip.praeteritum_futurum.redstone.output_direction", "Output: %s / 15 → %s");
        add("tooltip.praeteritum_futurum.redstone.repeater_locked_description", "(Frozen by side power)");
        add("tooltip.praeteritum_futurum.redstone.input", "Input: %s / 15");
        add("tooltip.praeteritum_futurum.redstone.mode", "Mode: %s");
        add("tooltip.praeteritum_futurum.redstone.comparator_subtract", "Subtract");
        add("tooltip.praeteritum_futurum.redstone.comparator_compare", "Compare");
        add("tooltip.praeteritum_futurum.redstone.comparator_config_hint", "(Config Mode: Left-click toggle mode, Right-click rotate)");
        add("tooltip.praeteritum_futurum.redstone.signal", "Signal: %s / 15");
        add("tooltip.praeteritum_futurum.redstone.position", "Position: (%s, %s)");
        add("tooltip.praeteritum_futurum.redstone.direction.north", "North ↑");
        add("tooltip.praeteritum_futurum.redstone.direction.east", "East →");
        add("tooltip.praeteritum_futurum.redstone.direction.south", "South ↓");
        add("tooltip.praeteritum_futurum.redstone.direction.west", "West ←");

        // Mod configuration screen: title and config-file section labels
        add("praeteritum_futurum.configuration.title", "Praeteritum Futurum");
        
        add("praeteritum_futurum.configuration.section.praeteritum_futurum-common.toml", "Common Settings");
        add("praeteritum_futurum.configuration.section.praeteritum_futurum-common.toml.title", "Common Settings");
        
        // Dotted section-key variants generated by NeoForge
        add("praeteritum_futurum.configuration.section.praeteritum.futurum.common.toml", "Common Settings");
        add("praeteritum_futurum.configuration.section.praeteritum.futurum.common.toml.title", "Common Settings");
        
        // Mod configuration screen: category names, descriptions, and buttons
        add("text.autoconfig.praeteritum_futurum.category.general", "General");
        add("text.autoconfig.praeteritum_futurum.category.general.tooltip",
            "General mod settings including tool behavior");
        add("text.autoconfig.praeteritum_futurum.category.general.button",
            "General");
        add("text.autoconfig.praeteritum_futurum.category.machine", "Machine");
        add("text.autoconfig.praeteritum_futurum.category.machine.tooltip",
            "Machine module settings including tick rates and behavior");
        add("text.autoconfig.praeteritum_futurum.category.machine.button",
            "Machine");
        add("text.autoconfig.praeteritum_futurum.category.worldgen", "World Generation");
        add("text.autoconfig.praeteritum_futurum.category.worldgen.tooltip",
            "World generation settings including structure spawn rates");
        add("text.autoconfig.praeteritum_futurum.category.worldgen.button",
            "World Generation");
        add("text.autoconfig.praeteritum_futurum.category.loot", "Loot");
        add("text.autoconfig.praeteritum_futurum.category.loot.tooltip",
            "Entity loot drop settings");
        add("text.autoconfig.praeteritum_futurum.category.loot.button",
            "Loot");

        // General settings: Yool behavior
        add("text.autoconfig.praeteritum_futurum.option.general.enableYoolRotation", "Enable Yool Rotation");
        add("text.autoconfig.praeteritum_futurum.option.general.enableYoolRotation.@", 
            "Enable the Yool wrench block rotation feature. When disabled, right-clicking with a Yool on directional blocks will do nothing.");
        add("text.autoconfig.praeteritum_futurum.option.general.enableYoolRotation.tooltip",
            "When enabled, the Yool wrench rotates directional blocks on right-click; disable to prevent accidental rotation");

        // Machine settings: transfer and repair limits
        add("text.autoconfig.praeteritum_futurum.option.machine.ioTransferTickRate", "IO Transfer Tick Rate");
        add("text.autoconfig.praeteritum_futurum.option.machine.ioTransferTickRate.@",
            "How many ticks between IO module item transfer attempts. Higher values = slower transfers but less server load. Default: 8 ticks between attempts (hopper cooldown).");
        add("text.autoconfig.praeteritum_futurum.option.machine.ioTransferTickRate.tooltip",
            "How many ticks between IO module item transfer attempts; higher values mean slower transfers but less server load; default: 8 ticks between attempts (hopper cooldown)");
        add("text.autoconfig.praeteritum_futurum.option.machine.anvilMaxRepairCost", "Anvil Max Repair Cost");
        add("text.autoconfig.praeteritum_futurum.option.machine.anvilMaxRepairCost.@",
            "Maximum repair cost for Anvil module operations. 0 = no limit (default), 40 = vanilla behavior.");
        add("text.autoconfig.praeteritum_futurum.option.machine.anvilMaxRepairCost.tooltip",
            "Maximum repair cost for Anvil module operations; 0 = no limit (default), 40 = vanilla behavior");

        // Machine settings: diagnostics and evaluation timing
        add("text.autoconfig.praeteritum_futurum.option.machine.enableDebugLogging", "Enable Debug Logging");
        add("text.autoconfig.praeteritum_futurum.option.machine.enableDebugLogging.@",
            "Enable verbose debug logging for all machine modules. Generates a large amount of log output — only enable for debugging.");
        add("text.autoconfig.praeteritum_futurum.option.machine.enableDebugLogging.tooltip",
            "Enable verbose debug logging for all machine modules; generates a large amount of log output, so only enable for debugging");
        add("text.autoconfig.praeteritum_futurum.option.machine.redstoneEvaluationTickRate", "Redstone Evaluation Tick Rate");
        add("text.autoconfig.praeteritum_futurum.option.machine.redstoneEvaluationTickRate.@",
            "How many ticks between Redstone Module circuit evaluations. Higher values slow redstone response but reduce server load. Default: 5 ticks (4 evaluations per second). Range: 1-100.");
        add("text.autoconfig.praeteritum_futurum.option.machine.redstoneEvaluationTickRate.tooltip",
            "How often the Redstone Module evaluates its circuit; higher values reduce server load but slow redstone response; default: 5 ticks (4 evaluations per second)");

        // Machine settings: Block Manipulator behavior
        add("text.autoconfig.praeteritum_futurum.option.machine.blockModuleTickRate", "Block Manipulator Tick Rate");
        add("text.autoconfig.praeteritum_futurum.option.machine.blockModuleTickRate.@",
            "How many ticks between Block Manipulator operations. Higher values reduce server load but slow operations. Default: 8 ticks.");
        add("text.autoconfig.praeteritum_futurum.option.machine.blockModuleTickRate.tooltip",
            "How many ticks between Block Manipulator operations; higher values reduce server load but slow operations; default: 8 ticks");
        add("text.autoconfig.praeteritum_futurum.option.machine.allowFloatingBlocks", "Allow Floating Blocks");
        add("text.autoconfig.praeteritum_futurum.option.machine.allowFloatingBlocks.@",
            "Allow the Block Manipulator to place blocks without valid support. Disabled by default.");
        add("text.autoconfig.praeteritum_futurum.option.machine.allowFloatingBlocks.tooltip",
            "Allow the Block Manipulator to place blocks without valid support; disabled by default");

        addFeederTranslations();
        addCatcherTranslations();
        addGrinderTranslations();


        // World generation settings: Ruined Outpost frequency
        add("text.autoconfig.praeteritum_futurum.option.worldgen.ruinedOutpostSpawnRate", "Ruined Outpost Spawn Rate");
        add("text.autoconfig.praeteritum_futurum.option.worldgen.ruinedOutpostSpawnRate.@",
            "Multiplier for Ruined Outpost structure spawn rate. 1.0 = default, 2.0 = twice as many, 0.5 = half as many, 0.0 = disabled.");
        add("text.autoconfig.praeteritum_futurum.option.worldgen.ruinedOutpostSpawnRate.tooltip",
            "Adjusts how often Ruined Outposts appear; set to 0 to disable; changes apply only at world creation");

        // Loot settings: Husk sand drop toggle and chance
        add("text.autoconfig.praeteritum_futurum.option.loot.enableHuskSandDrop", "Enable Husk Sand Drop");
        add("text.autoconfig.praeteritum_futurum.option.loot.enableHuskSandDrop.@",
            "Enable sand drops from Husks. Husks live in deserts, so sand is their biome signature drop.");
        add("text.autoconfig.praeteritum_futurum.option.loot.enableHuskSandDrop.tooltip",
            "Husks will occasionally drop sand on death, reflecting their desert biome origin");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropChance", "Husk Sand Drop Chance");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropChance.@",
            "Chance for Husks to drop sand (0.0 to 1.0). 0.025 = 2.5% chance (matches iron/carrot/potato rarity).");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropChance.tooltip",
            "Probability per Husk death that sand will drop; default 2.5% matches rarity of other Husk drops");

        // Loot settings: Husk sand drop quantity range
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMin", "Husk Sand Drop Min");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMin.@",
            "Minimum sand count dropped by Husks when the drop triggers.");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMin.tooltip",
            "Fewest sand items dropped when a Husk's sand drop triggers; paired with the max value for a random range");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMax", "Husk Sand Drop Max");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMax.@",
            "Maximum sand count dropped by Husks when the drop triggers.");
        add("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMax.tooltip",
            "Most sand items dropped when a Husk's sand drop triggers; paired with the min value for a random range");

        // Text input screen: shared save and clear actions
        add("screen.praeteritum_futurum.text_input.save", "Save");
        add("screen.praeteritum_futurum.text_input.clear", "Clear");

        // Anvil name input screen: title and placeholder
        add("screen.praeteritum_futurum.anvil_name_input.title", "Set Item Name");
        add("screen.praeteritum_futurum.anvil_name_input.hint", "Enter name...");

        // Machine ownership and privacy tooltips
        add("tooltip.praeteritum_futurum.machine_owner", "Owner: %s");
        add("tooltip.praeteritum_futurum.unknown_owner", "Unknown");
        add("tooltip.praeteritum_futurum.machine_public", "Public: Anyone can apply blueprints or pick it up with Yool or a Block Manipulator");
        add("tooltip.praeteritum_futurum.machine_private", "Private: Only the owner can apply blueprints or use Yool pickup; Block Manipulators cannot pick it up");

        // Machine privacy feedback
        add("message.praeteritum_futurum.machine_pickup_locked", "This private machine can only be picked up by its owner.");
    }

    /** Registers Feeder Module status, controls, and configuration translations. */
    private void addFeederTranslations() {
        add("tooltip.praeteritum_futurum.feeder_module.source_mode", "Food source: ");
        add("module.praeteritum_futurum.feeder_module.source_mode.disabled", "Disabled");
        add("module.praeteritum_futurum.feeder_module.source_mode.disabled.description",
            "Do not draw food from this inventory");
        add("module.praeteritum_futurum.feeder_module.source_mode.food", "Food input");
        add("module.praeteritum_futurum.feeder_module.source_mode.food.description",
            "Draw compatible food from this inventory");
        add("module.praeteritum_futurum.feeder_module.io_mode.disabled", "Disabled");
        add("module.praeteritum_futurum.feeder_module.io_mode.disabled.description",
            "Ignore this I/O link");
        add("module.praeteritum_futurum.feeder_module.io_mode.enabled", "Enabled");
        add("module.praeteritum_futurum.feeder_module.io_mode.enabled.description",
            "Use OUTPUT/OPEN faces as feeding points");
        add("module.praeteritum_futurum.feeder_module.species.enabled_count", "%s of 7 species selected");
        add("module.praeteritum_futurum.feeder_module.species.click_hint", "Click to configure animal selection");
        add("module.praeteritum_futurum.feeder_module.species.enabled", "Attracted");
        add("module.praeteritum_futurum.feeder_module.species.disabled", "Ignored");
        add("module.praeteritum_futurum.feeder_module.species.cow", "Cow (includes Mooshrooms)");
        add("module.praeteritum_futurum.feeder_module.species.pig", "Pig");
        add("module.praeteritum_futurum.feeder_module.species.sheep", "Sheep");
        add("module.praeteritum_futurum.feeder_module.species.chicken", "Chicken");
        add("module.praeteritum_futurum.feeder_module.species.goat", "Goat");
        add("module.praeteritum_futurum.feeder_module.species.rabbit", "Rabbit");
        add("module.praeteritum_futurum.feeder_module.species.axolotl", "Axolotl");
        add("screen.praeteritum_futurum.feeder.species.title", "Animals");
        add("screen.praeteritum_futurum.feeder.species.cow", "Cow");
        add("screen.praeteritum_futurum.feeder.species.pig", "Pig");
        add("screen.praeteritum_futurum.feeder.species.sheep", "Sheep");
        add("screen.praeteritum_futurum.feeder.species.chicken", "Chicken");
        add("screen.praeteritum_futurum.feeder.species.goat", "Goat");
        add("screen.praeteritum_futurum.feeder.species.rabbit", "Rabbit");
        add("screen.praeteritum_futurum.feeder.species.axolotl", "Axolotl");
        add("screen.praeteritum_futurum.feeder.range", "Range: %s/%s");
        add("screen.praeteritum_futurum.feeder.range.tooltip",
            "Attraction range: %s blocks. Server-configured maximum: %s blocks.");
        add("screen.praeteritum_futurum.feeder.range.hint",
            "Click or drag the slider to adjust attraction range");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederAttractionRange",
            "Feeder Maximum Attraction Range");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederAttractionRange.@",
            "Maximum distance in blocks any Feeder can attract livestock. Each Feeder can use a lower range. Default: 24; range: 4-64.");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederAttractionRange.tooltip",
            "Server maximum attraction distance for Feeder Modules; individual Feeders can be set lower; default: 24 blocks");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederPopulationLimit",
            "Feeder Population Limit");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederPopulationLimit.@",
            "Maximum local number of each supported species, including babies. Default: 24.");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederPopulationLimit.tooltip",
            "Local count of each supported species, including babies; this blocks additional breeding at the limit");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederTickRate",
            "Feeder Tick Rate");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederTickRate.@",
            "Ticks between attraction and feeding checks. Higher values reduce server load. Default: 8; range: 1-100.");
        add("text.autoconfig.praeteritum_futurum.option.machine.feederTickRate.tooltip",
            "Ticks between livestock attraction and feeding checks; higher values reduce server load; default: 8 ticks");
    }

    /** Registers Catcher and Tank Module status and configuration translations. */
    private void addCatcherTranslations() {
        add("module.praeteritum_futurum.catcher_module.mode.disabled", "Disabled");
        add("module.praeteritum_futurum.catcher_module.mode.disabled.description", "Ignore this adjacent module");
        add("module.praeteritum_futurum.catcher_module.mode.input", "Input");
        add("module.praeteritum_futurum.catcher_module.mode.input.description", "Use this I/O Module as a collection anchor");
        add("module.praeteritum_futurum.catcher_module.mode.output", "Output");
        add("module.praeteritum_futurum.catcher_module.mode.output.description", "Route collected resources to this storage module");
        add("tooltip.praeteritum_futurum.catcher.mode", "Collection mode: %s");
        add("tooltip.praeteritum_futurum.catcher.item_range", "Item range: %s blocks");
        add("screen.praeteritum_futurum.catcher.title", "Catcher");
        add("screen.praeteritum_futurum.catcher.mode.items", "Items");
        add("screen.praeteritum_futurum.catcher.mode.xp", "XP");
        add("screen.praeteritum_futurum.catcher.mode.both", "Both");
        add("screen.praeteritum_futurum.catcher.item_range", "Items: %s/%s blocks");
        add("tooltip.praeteritum_futurum.catcher.configure", "Configure Catcher");
        add("tooltip.praeteritum_futurum.catcher.configure_hint", "Click to choose what this module collects");

        add("text.autoconfig.praeteritum_futurum.option.machine.catcherMaxItemRange",
                "Catcher Maximum Item Collection Range");
        add("text.autoconfig.praeteritum_futurum.option.machine.catcherMaxItemRange.@",
                "Maximum item collection distance in blocks. Each Catcher can use a lower range. Default: 16; range: 4-16.");
        add("text.autoconfig.praeteritum_futurum.option.machine.catcherMaxItemRange.tooltip",
                "Server maximum item collection distance for Catcher Modules; individual Catchers can be set lower; default: 16 blocks");

        add("tooltip.praeteritum_futurum.tank.empty", "Fluid: Empty");
        add("tooltip.praeteritum_futurum.tank.fluid", "Fluid: %s");
        add("tooltip.praeteritum_futurum.tank.amount", "Storage: %s / %s mB");
        add("tooltip.praeteritum_futurum.tank.container", "Transfer Fluid");
        add("tooltip.praeteritum_futurum.tank.container_hint",
                "Tap the center with a compatible fluid container to fill or drain the Tank");
        add("tooltip.praeteritum_futurum.tank.discard_hint",
                "Shift-right-click with an empty cursor to discard all stored fluid");
        add("tooltip.praeteritum_futurum.tank.siphon_hint",
                "With an Experience Siphon: left-click deposits XP, right-click withdraws; Shift-click transfers as much as possible");
    }

    /** Registers Grinder Module status, target controls, and configuration translations. */
    private void addGrinderTranslations() {
        add("module.praeteritum_futurum.grinder_module.inventory_mode.disabled", "Disabled");
        add("module.praeteritum_futurum.grinder_module.inventory_mode.disabled.description",
            "Do not send Grinder drops to this inventory");
        add("module.praeteritum_futurum.grinder_module.inventory_mode.catch", "Catch");
        add("module.praeteritum_futurum.grinder_module.inventory_mode.catch.description",
            "Receive queued Grinder drops in machine storage");
        add("module.praeteritum_futurum.grinder_module.io_mode.disabled", "Disabled");
        add("module.praeteritum_futurum.grinder_module.io_mode.disabled.description", "Ignore this I/O link");
        add("module.praeteritum_futurum.grinder_module.io_mode.enabled", "Enabled");
        add("module.praeteritum_futurum.grinder_module.io_mode.enabled.description",
            "Use OPEN faces as processing points");
        add("module.praeteritum_futurum.grinder_module.status.label", "Status: %s");
        add("module.praeteritum_futurum.grinder_module.status.ready", "Ready");
        add("module.praeteritum_futurum.grinder_module.status.processing", "Processing a mob");
        add("module.praeteritum_futurum.grinder_module.status.waiting_for_catch", "Waiting for a linked CATCH inventory");
        add("module.praeteritum_futurum.grinder_module.status.output_blocked", "Output blocked; waiting for space or filter access");
        add("module.praeteritum_futurum.grinder_module.status.no_open_face", "No enabled OPEN processing face");
        add("module.praeteritum_futurum.grinder_module.status.redstone_paused", "Paused by redstone control");
        add("module.praeteritum_futurum.grinder_module.status.no_targets", "No mob types selected");
        add("module.praeteritum_futurum.grinder_module.backlog", "Queued drops: %s items");
        add("module.praeteritum_futurum.grinder_module.hostile.enabled_count", "Hostile mobs: %s of %s selected");
        add("module.praeteritum_futurum.grinder_module.species.enabled_count", "Livestock: %s of %s selected");
        add("module.praeteritum_futurum.grinder_module.species.click_hint",
            "Click to configure livestock and hostile targets");
        add("module.praeteritum_futurum.grinder_module.species.enabled", "Selected");
        add("module.praeteritum_futurum.grinder_module.species.disabled", "Ignored");
        add("module.praeteritum_futurum.grinder_module.species.cow", "Cow (includes Mooshrooms)");
        add("module.praeteritum_futurum.grinder_module.species.pig", "Pig");
        add("module.praeteritum_futurum.grinder_module.species.sheep", "Sheep");
        add("module.praeteritum_futurum.grinder_module.species.chicken", "Chicken");
        add("module.praeteritum_futurum.grinder_module.species.goat", "Goat");
        add("module.praeteritum_futurum.grinder_module.species.rabbit", "Rabbit");
        add("screen.praeteritum_futurum.grinder.title", "Grinder settings");
        add("screen.praeteritum_futurum.grinder.livestock", "Livestock");
        add("screen.praeteritum_futurum.grinder.livestock.tooltip", "Attracts selected adult livestock to the Grinder");
        add("screen.praeteritum_futurum.grinder.livestock.selected", "Selected: %s/%s");
        add("screen.praeteritum_futurum.grinder.select_all", "All");
        add("screen.praeteritum_futurum.grinder.select_all.tooltip", "Select all livestock");
        add("screen.praeteritum_futurum.grinder.select_none", "None");
        add("screen.praeteritum_futurum.grinder.select_none.tooltip", "Clear livestock selection");
        add("screen.praeteritum_futurum.grinder.hostile", "Hostile");
        add("screen.praeteritum_futurum.grinder.hostile.tooltip",
            "Processes selected mobs that reach an enabled face; they are not attracted");
        add("screen.praeteritum_futurum.grinder.hostile.hint", "Funnel mobs to a face");
        add("screen.praeteritum_futurum.grinder.hostile.pages", "%s/%s");
        add("screen.praeteritum_futurum.grinder.settings", "Settings");
        add("screen.praeteritum_futurum.grinder.settings.tooltip", "Adjust livestock range and adult reserve");
        add("screen.praeteritum_futurum.grinder.range", "Range: %s/%s");
        add("screen.praeteritum_futurum.grinder.range.tooltip",
            "Attraction range: %s blocks. Server-configured maximum: %s blocks.");
        add("screen.praeteritum_futurum.grinder.range.hint", "Click or drag the slider to adjust attraction range");
        add("screen.praeteritum_futurum.grinder.adults_to_keep", "Adults to keep: %s per species");
        add("screen.praeteritum_futurum.grinder.adults_to_keep.tooltip",
            "Minimum adults of each selected livestock species to leave in range: %s");
        add("screen.praeteritum_futurum.grinder.adults_to_keep.hint",
            "Babies and hostile mobs are not counted");
        add("screen.praeteritum_futurum.grinder.species.cow", "Cow");
        add("screen.praeteritum_futurum.grinder.species.pig", "Pig");
        add("screen.praeteritum_futurum.grinder.species.sheep", "Sheep");
        add("screen.praeteritum_futurum.grinder.species.chicken", "Chicken");
        add("screen.praeteritum_futurum.grinder.species.goat", "Goat");
        add("screen.praeteritum_futurum.grinder.species.rabbit", "Rabbit");
        add("screen.praeteritum_futurum.grinder.hostile.zombie", "Zombie");
        add("screen.praeteritum_futurum.grinder.hostile.husk", "Husk");
        add("screen.praeteritum_futurum.grinder.hostile.drowned", "Drowned");
        add("screen.praeteritum_futurum.grinder.hostile.zombie_villager", "Zombie Villager");
        add("screen.praeteritum_futurum.grinder.hostile.skeleton", "Skeleton");
        add("screen.praeteritum_futurum.grinder.hostile.stray", "Stray");
        add("screen.praeteritum_futurum.grinder.hostile.wither_skeleton", "Wither Skeleton");
        add("screen.praeteritum_futurum.grinder.hostile.creeper", "Creeper");
        add("screen.praeteritum_futurum.grinder.hostile.spider", "Spider");
        add("screen.praeteritum_futurum.grinder.hostile.cave_spider", "Cave Spider");
        add("screen.praeteritum_futurum.grinder.hostile.enderman", "Enderman");
        add("screen.praeteritum_futurum.grinder.hostile.witch", "Witch");
        add("screen.praeteritum_futurum.grinder.hostile.slime", "Slime");
        add("screen.praeteritum_futurum.grinder.hostile.magma_cube", "Magma Cube");
        add("screen.praeteritum_futurum.grinder.hostile.blaze", "Blaze");
        add("screen.praeteritum_futurum.grinder.hostile.pillager", "Pillager");
        add("screen.praeteritum_futurum.grinder.hostile.piglin_brute", "Piglin Brute");
        add("screen.praeteritum_futurum.grinder.hostile.vindicator", "Vindicator");
        add("screen.praeteritum_futurum.grinder.hostile.evoker", "Evoker");
        add("screen.praeteritum_futurum.grinder.hostile.vex", "Vex");
        add("screen.praeteritum_futurum.grinder.hostile.ravager", "Ravager");
        add("screen.praeteritum_futurum.grinder.hostile.phantom", "Phantom");
        add("screen.praeteritum_futurum.grinder.hostile.silverfish", "Silverfish");
        add("screen.praeteritum_futurum.grinder.hostile.endermite", "Endermite");
        add("screen.praeteritum_futurum.grinder.hostile.shulker", "Shulker");
        add("screen.praeteritum_futurum.grinder.hostile.ghast", "Ghast");
        add("screen.praeteritum_futurum.grinder.hostile.guardian", "Guardian");
        add("screen.praeteritum_futurum.grinder.hostile.elder_guardian", "Elder Guardian");
        add("screen.praeteritum_futurum.grinder.hostile.hoglin", "Hoglin");
        add("screen.praeteritum_futurum.grinder.hostile.zoglin", "Zoglin");
        add("screen.praeteritum_futurum.grinder.hostile.bogged", "Bogged");
        add("screen.praeteritum_futurum.grinder.hostile.breeze", "Breeze");
        add("screen.praeteritum_futurum.grinder.hostile.warden", "Warden");
        add("text.autoconfig.praeteritum_futurum.option.machine.grinderAttractionRange",
            "Grinder Maximum Attraction Range");
        add("text.autoconfig.praeteritum_futurum.option.machine.grinderAttractionRange.@",
            "Maximum distance in blocks any Grinder can attract livestock. Each Grinder can use a lower range. Default: 24; range: 4-64.");
        add("text.autoconfig.praeteritum_futurum.option.machine.grinderAttractionRange.tooltip",
            "Server maximum attraction distance for Grinder Modules; individual Grinders can be set lower; default: 24 blocks");
        add("text.autoconfig.praeteritum_futurum.option.machine.grinderTickRate", "Grinder Tick Rate");
        add("text.autoconfig.praeteritum_futurum.option.machine.grinderTickRate.@",
            "Ticks between Grinder attraction, processing, and output checks. Higher values reduce server load. Default: 20; range: 1-100.");
        add("text.autoconfig.praeteritum_futurum.option.machine.grinderTickRate.tooltip",
            "Ticks between Grinder attraction, processing, and output checks; higher values reduce server load; default: 20 ticks");
    }

    /** Registers disabled, input, and output labels for a standard processing module.
     *
     * @param moduleId translation-key module identifier
     */
    private void addStandardProcessingModes(String moduleId) {
        String prefix = processingModePrefix(moduleId);
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "This slot is ignored");
        add(prefix + "input", "Input");
        add(prefix + "input.description", "Pulls items from the adjacent inventory for processing");
        add(prefix + "output", "Output");
        add(prefix + "output.description", "Sends processed items to the adjacent inventory");
    }

    /** Registers Grindstone direction-mode labels and descriptions. */
    private void addGrindstoneModes() {
        String prefix = processingModePrefix("grindstone_module");
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "This slot is ignored");
        add(prefix + "input", "Input");
        add(prefix + "input.description", "Pulls items from the adjacent inventory for processing");
        add(prefix + "output", "Output");
        add(prefix + "output.description",
                "Sends the result to an Inventory Module; sends Grindstone XP to a linked Tank when accepted");
    }

    /** Registers input, fuel, and output labels for a fuel-using processing module.
     *
     * @param moduleId translation-key module identifier
     */
    private void addFuelProcessingModes(String moduleId) {
        String prefix = processingModePrefix(moduleId);
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "This slot is ignored");
        add(prefix + "input", "Input");
        add(prefix + "input.description", "Pulls items from the adjacent inventory for processing");
        add(prefix + "fuel", "Fuel");
        add(prefix + "fuel.description", "Uses items from the adjacent inventory as fuel");
        add(prefix + "output", "Output");
        add(prefix + "output.description", "Sends processed items to the adjacent inventory");
    }

    /** Registers Forester direction-mode labels and descriptions. */
    private void addForesterModes() {
        String prefix = processingModePrefix("forester_module");
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "This slot is ignored");
        add(prefix + "output", "Output");
        add(prefix + "output.description", "Sends harvested items to the adjacent inventory");
    }

    /** Registers Potion and Ingredient link-mode labels for Brewing Modules. */
    private void addBrewingModes() {
        String prefix = processingModePrefix("brewing_module");
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "This slot is ignored");
        add(prefix + "potion", "Potion");
        add(prefix + "potion.description", "Pulls potions from the adjacent inventory");
        add(prefix + "ingredient", "Ingredient");
        add(prefix + "ingredient.description", "Pulls brewing ingredients from the adjacent inventory");
    }

    /** Registers Crafter input and output link-mode labels. */
    private void addCrafterModes() {
        String prefix = processingModePrefix("crafter_module");
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "This slot is ignored");
        add(prefix + "input", "Input");
        add(prefix + "input.description", "Pulls items matching the configured recipe from the adjacent inventory");
        add(prefix + "output", "Output");
        add(prefix + "output.description", "Sends crafted items and excess remainders to the adjacent inventory");
    }

    /** Registers the four I/O face-mode labels and behavior descriptions. */
    private void addIoFaceModes() {
        String prefix = "module." + PraeteritumFuturumMod.MODID + ".io_module.face_mode.";
        add(prefix + "disabled", "Disabled");
        add(prefix + "disabled.description", "No item transfer or redstone signaling on this face");
        add(prefix + "input", "Input");
        add(prefix + "input.description", "Pulls items from the adjacent inventory into the machine and reads redstone signals from this face");
        add(prefix + "output", "Output");
        add(prefix + "output.description", "Pushes items to the adjacent inventory and can output signals from a connected Redstone Module");
        add(prefix + "open", "Open");
        add(prefix + "open.description", "Allows item transfers in both directions, reads redstone signals, and can output signals from a connected Redstone Module");
    }

    /** Builds the common translation-key prefix for a module's processing modes.
     *
     * @param moduleId translation-key module identifier
     * @return prefix shared by that module's mode names and descriptions
     */
    private String processingModePrefix(String moduleId) {
        return "module." + PraeteritumFuturumMod.MODID + "." + moduleId + ".mode.";
    }
}
