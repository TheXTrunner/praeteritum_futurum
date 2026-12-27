<!--suppress MarkdownUnresolvedLinkLabel -->
# Changelog

All notable changes to Praeteritum Futurum will be documented in this file.

[Project README](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/README.md) | [Documentation index](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/README.md)

## [0.6.0] - 2026-12-26

### Added
- **Apiary Module** stores bee and honey data on the module, lets bees enter and leave through clear configured `OPEN` I/O faces, and automatically harvests honey. At honey level 5, input bottles produce honey bottles or shears produce three honeycombs for configured output inventories; shears take durability damage.
- **Forester Module** harvests recognized trees targeted through linked I/O `INPUT` or `OPEN` faces and queues ordinary drops for linked inventories; built-in recognition includes mangrove roots, hanging propagules, and root-supported moss carpets, with add-on tree definitions supported.
- **Module sound APIs** let add-on modules play one-shot action sounds on the server and optional ambient sounds on the client. Built-in modules play sounds for successful actions, while Smelting, Blast, and Smoker Modules play ambient sounds while burning.
- **Jukebox redstone control** can gate playlist loading or queue one disc per pulse; a disc already playing always finishes.
- **Ejection Module `DISPENSE` mode** can feed flowers that grant suspicious-stew effects to adult brown Mooshrooms, then collect the resulting stew with a bowl through the configured `CATCH` route.
- **Machine overview tooltips** show the module's name, whether it is configured, and useful details such as progress, fuel, queued items, recipe outputs, Jukebox song titles and playback modes, and Apiary bee and honey levels; configured module items use a consistent “Configured” label when saved data is present.
- **Boundary Observers** can detect when Apiary honey becomes ready or is harvested, and when Forester, Ejection, or Grinder output queues become occupied or empty.

### Changed
- **Ejection Module `CATCH` mode** buffers eligible returned items that do not fit in the configured catch inventory, then retries them before dispensing resumes. Items rejected by filters or exceeding buffer capacity remain in the world.
- **Adjacent inventory priority** follows the machine grid's top-to-bottom, left-to-right reading order.
- **I/O Modules** share scarce input items more evenly: modules pulling from the same external inventory take turns being checked first, and each module rotates among its linked inventory destinations after successful pulls.
- **Redstone source badges** are available on every module with redstone control, so adjacent I/O and Redstone Module signals can be included or ignored individually.
- **Composter Module** waits one second after reaching full compost before producing bone meal, matching vanilla's maturation delay.

### Fixed
- **Yool rotation** no longer leaves blocks that require support floating; it skips invalid orientations and rotates to the next facing that can survive at the block's position. Blocks with no valid alternate orientation remain unchanged.

## [0.5.1] - 2026-12-22

### Fixed
- Added the missing Feeder Module crafting recipe using a Hay Bale and four Refined Scrap.

## [0.5.0] - 2026-12-21

### Added
- **Feeder Module** attracts selected common livestock to selected adjacent I/O Modules' `OUTPUT`/`OPEN` faces and uses vanilla food interactions to breed adults or accelerate baby growth. Its center-button panel toggles supported species and sets a per-Feeder attraction range up to the server-configured maximum; inline direction controls configure I/O links and Inventory Module food sources. Supports shared `IGNORE`, `HIGH`, and `LOW` redstone control; the local per-species population limit remains in Machine config.
- **Grinder Module** can attract selected adult livestock or process selected hostile mobs brought to configured `OPEN` faces. Its settings configure livestock range and a per-species adult reserve; the default reserve leaves two adults of each selected livestock species in range. It queues item drops for a linked `CATCH` inventory, shows operational status and queued-drop count on hover, and leaves experience orbs in the world. Shared `IGNORE`, `HIGH`, and `LOW` redstone control pauses new processing while queued drops continue to transfer.
- **Experimental Entity Detector redstone component** detects any living entity, including players, or an optional spawn-egg-selected entity type through an adjacent I/O Module.
- **Item Detector redstone component** detects any item or a selected item in an adjacent Inventory Module slot.

### Changed
- **Feeder and Grinder target selection** now defaults to no animals or mobs selected when no selection is saved; existing saved selections are preserved. Choose the livestock and, for the Grinder, hostile types you want each module to handle.
- **Comparators in the Redstone Module circuit** can read analog output from adjacent modules at a circuit edge, including inventory fullness and module-specific states. This implementation is a work in progress; feedback on useful outputs and behavior is welcome.
- **Block Detector redstone component** now detects any non-air block when no target is configured and has a dedicated circuit overlay texture.

## [0.4.0] - 2026-12-15

### Added

- **Crafter Module** configures a vanilla 3×3 recipe with ghost filters, gathers matching items from linked input inventories, crafts through Minecraft's recipe manager, and buffers results and crafting remainders safely. It uses all 3 modes of redstone control (Always on, Always off and Pulse)
- **Side-adjacent IO for entity inventories** lets IO modules pull from and push items to automation-accessible entities, including chest, boats with chests and hopper minecarts, while preferring adjacent block inventories when both are present
- **Ejection Module animal interactions** let `DISPENSE` mode milk cows, goats, and Mooshrooms with empty buckets, and collect mushroom stew from adult Mooshrooms with empty bowls. Brown Mooshrooms can produce flower-effect suspicious stew, and returned products use the configured `CATCH` route when available
- **Redstone source selection** lets Ejection and Block Manipulator Modules independently ignore adjacent I/O or Redstone Modules as control inputs without changing their operational routes
- **Machine Framework interaction indicators** show item flow, Filter effects, and redstone connections between adjacent modules directly in the machine overview, including I/O-to-processing control links, Block Manipulator placement/break routes, and Ejection Module source/catch connections

### Changed
- **Machine Configuration screen** now has its own title and background, visually distinguishing module setup from the machine overview
- **Module progress indicators** now use centered vertical pips for Composter progress and compact, adjacent fuel and operation bars for fuel-using processing modules

### Fixed
- **Ejection Module I/O routing** combines every enabled adjacent I/O module with `OUTPUT` or `OPEN` faces; overlapping world directions are processed once, while input-only links remain available for redstone control
- **Grindstone and Anvil Modules** now accept and produce only operations supported by their corresponding vanilla blocks
- Added the missing Block Detector component crafting recipe
- **Anvil Module name editing** no longer displays redundant confirmation subtitles when saving or clearing a name

## [0.3.0] - 2026-12-11

### Added
- **Block Manipulator engine** for automated block placement and Silk Touch-style breaking, with dedicated handling for supported special blocks and configurable inventory pools; collected spawners and trial spawners can be placed by Survival players with their data intact
- **Block Manipulator redstone pulse control** for one-shot activation, regardless of whether the module is set to place or break blocks
- **Experimental Block Detector component** for Redstone Modules, which detects configured block types through adjacent I/O Modules and sends its signal inward into the circuit without powering the I/O face it senses. Corner detectors can select one sensing side; this prototype is still in development and feedback is welcome
- **Redstone component quick configuration** with a rebindable hold-to-configure key, defaulting to Left Alt, and persistent Config Mode
- **Filter Module support for Ejection routes**, filtering source items and returned items routed into CATCH inventories
- **Piston movement support for the Machine Framework only**, preserving machine data through pushes and sticky retractions while aborting unsupported mixed block-entity moves

### Changed
- **Yool machine pickup** now preserves a Machine Framework's modules, inventory, and settings when picked up while sneaking, restoring them on placement instead of dropping the machine empty
- **Machine access tooltip** now displays the recorded owner's name
- **Redstone Config Mode toggle** now uses a compact button inside the screen with a visible active indicator
- **Processing Module redstone status indicators** now show when redstone control permits processing, rather than only whether the signal is powered
- **Ejection Module redstone status indicator** now shows when redstone control permits ejection, or when a `PULSE` ejection is queued, rather than only whether the signal is powered
- **Private-machine access (work in progress)** lets visitors use operational storage and processing slots, while only owners and server operators can change settings or install/remove modules. Redstone grids and Filter rules remain protected; processing and configured I/O continue. Yool pickup and Blueprint pasting use separate owner/operator checks, Block Manipulators collect only public machines, and pistons can still move private machines. This is a limited interaction lock, not complete world protection; the privacy feature is still being developed and feedback is welcome. See the [Modules guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/wiki/Modules.md#private-machines-work-in-progress)
- **Player-facing tooltips and messages** across module configuration, machine information, blueprints, the Anomaly Compass, and the Redstone editor now use translation keys with English source translations, making them ready for additional languages

### Fixed
- **Redstone Module world-input routing** no longer broadcasts the machine-wide strongest input to every circuit edge. Each Redstone Module now reads only directly adjacent I/O Modules and routes their configured world inputs to the matching grid-side circuit edge; the former shared-bus behavior was an old implementation artifact
- **Redstone Module shared walls** now distinguish weak and strong power like a vanilla one-block wall, so weak dust power cannot propagate directly into neighboring dust
- **Redstone Module I/O input and feedback** routes strong/direct world signals through the matching edge of an adjacent I/O Module, where they can power edge dust just like strong power crossing between Redstone Modules. For output, boundary dust alone no longer propagates through the I/O Module; use a directional repeater, comparator, or other strong boundary output to deliberately send a signal outside. Powered buttons and levers attached to the I/O face still provide strong input, and the per-face echo guard remains in effect
- **Brewing Module fuel handling** now prevents brewing progress and ingredient consumption when the module has no fuel
- **Ejection Module dispenser remainders** such as empty buckets are returned to machine inventory, with overflow dispensed instead of lost
- **Ejection Module `DROP` items** now spawn from the center of the selected machine face and use vanilla-style randomized launch motion; please report if they consistently drop slower than normal droppers.
- **Concurrent module configuration screens** now share per-module server inventory handlers and sync module-stack changes, preventing stale Redstone views from independently transferring the same components
- **Machine privacy lock state** now synchronizes to both open machine screens, so lock icons and permissions update without closing and reopening the screens. (multiplayer fix)
- **Machine privacy lock buttons** have adjusted placement and no longer retain a stale focus highlight after a click

## [0.2.2] - 2026-11-28

### Fixed
- Added the missing Redstone Module crafting recipe using a Comparator and 4 Refined Scrap

## [0.2.1] - 2026-11-27

### Fixed
- Release builds now run data generation before packaging, ensuring generated models, block states, translations, tags, and recipes are included in the mod jar

## [0.2.0] - 2026-11-27

### Added
- **Scrap Block** - the block form of Salvage Scrap; crafted from 9 Salvage Scrap (reversible). In the redstone circuit grid, it acts as a WALL component that can be powered by adjacent redstone, enabling torch inversion circuits
- **Redstone Module** - a 9×6, 54-slot circuit grid with dust, repeaters, comparators, torches, levers, buttons, observers, redstone blocks, Scrap Block wall cells, and a configurable Signal Source
- **Redstone circuit behavior** - signal strengths and dust connections, comparator compare/subtract modes, side inputs, repeater delays, scheduled comparator and torch transitions, observer pulses, button timing, and attached-torch burnout
- **Redstone module chaining and I/O** - adjacent redstone modules share slot-aligned borders and settle as one circuit; configured I/O faces read world signals and expose the strongest circuit edge output as weak redstone power
- **Configurable Signal Source** - a redstone grid component with an editable 0-15 output (default 0), a numeric tile readout, and a slider with precise step buttons
- **Direct redstone control for eligible processing modules** - `INPUT` and `OPEN` I/O faces can control opted-in modules directly from world redstone, without requiring a redstone module; the Jukebox and basic Filter Module are intentionally excluded
- **Ejection Module redstone control** - ignore redstone, repeat while powered or unpowered, or eject once on each rising edge
- **Blueprint material requirements** - Survival pasting requires clean modules and every component item stored inside Redstone Modules; hold Shift over the blueprint to see missing materials, while Creative pasting is free
- **Clean redstone blueprint copies** - circuit layouts and durable settings are retained, but pending transitions, pulses, locks, and burnout runtime state are reset on paste
- **Data Cleaning component recovery** - components stored inside a Redstone Module are returned to the player's inventory, with overflow dropped nearby
- **Shift-click item transfer** - modules with custom config slots (Filter, Redstone) now support vanilla-like shift-click item transfer between the module's slots and the player's inventory

### Changed
- **Module configuration tooltips** now explain buttons, icons, and modes with colored, state-aware descriptions; slot tooltips are suppressed behind active inline controls
- **I/O module face display** now uses the current machine frame and face textures, with centered color markers for INPUT, OUTPUT, and OPEN modes
- **IO face overlays** now use proper baked models instead of colored quads, improving visual accuracy and making overlay textures easier to maintain
- **Machine Framework blockstate and models** are now hand-crafted resources instead of data-generated, allowing more control over the model output
- **Module configuration** is now persisted correctly when the machine saves, fixing a bug where module changes could be lost
- **Spectator mode** no longer crashes when opening machine menus
- Internal refactoring of network packet handling and client rendering for better maintainability (details in [ARCHITECTURE.md](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/ARCHITECTURE.md))

### Testing
- Multiplayer redstone configuration sync has not yet been verified with multiple clients. Please follow the [redstone client and multiplayer checks](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/REDSTONE-TESTS.md#13-client-and-multiplayer-checks) and report whether open screens stay synchronized and remain isolated to the correct module

## [0.1.3] - 2026-11-17

### Added
- **Ejection Module** for ejecting items from the machine to the world
  - Three ejection styles: `DISPENSE` (uses vanilla `DispenseItemBehavior` - arrows fire, snowballs throw, potions splash, eggs throw, spawn eggs spawn, bone meal fertilizes, boats place, buckets collect/place fluids, armor equips mobs, etc.), `DROP` (simple entity drop - items eject as pickups), and `CATCH` (captures item entities spawned by DISPENSE/DROP and routes them to a designated output slot)
  - DISPENSE mode delegates entirely to vanilla dispenser logic, so all current and future dispenser-compatible items work automatically
  - CATCH mode captures items returned by dispenser behaviors (e.g., shearing sheep drops wool, bucket collecting returns filled bucket, armor ejection) before they fall to the ground
  - Direction buttons adapt to adjacent module type: inventory modules cycle DISPENSE/DROP/CATCH, IO modules cycle ENABLED/DISABLED
  - Only interacts with `OUTPUT` and `OPEN` IO faces; `INPUT` faces are ignored
  - Requires an adjacent IO module to determine world directions and adjacent Inventory modules for item storage
- **Adjacent-module detection infrastructure** in `BaseModuleItem`
  - `AdjacentModuleType` enum for classifying modules (INVENTORY, IO, FILTER, PROCESSING, LOGISTICS)
  - `getAllowedAdjacentModuleTypes()` hook for configurable modules to declare which adjacent types they care about
  - Shared UI helpers (`getClickedDirection`, `hasAdjacentSlot`, `isInsideButton`) eliminate code duplication across modules
  - Processing modules now detect only Inventory modules, preventing invalid direction configuration
- Generic direction-toggle packet handler for all configurable modules via `BaseModuleItem.toggleDirectionMode()`
- **Blast Module** for faster ore and metal smelting
  - Uses `RecipeType.BLASTING` with 100-tick cook time (faster than Smelting Module)
  - Crafted with a Blast Furnace and Refined Scrap
- **Smoker Module** for faster food cooking
  - Uses `RecipeType.SMOKING` with 100-tick cook time (faster than Smelting Module)
  - Crafted with a Smoker and Refined Scrap
- **Jukebox Module** for automated music disc playback
  - Plays music discs with sound and vanilla song title subtitles
  - Playlist building from connected external inventories via IO modules
  - Queue mode: plays discs in strict order, looping when finished
  - Shuffle mode: shuffles playlist once, plays through, then reshuffles
  - Disc lifecycle: extracts disc from chest, plays it, returns it after playback
  - Disc retention: holds finished disc in module slot when no output inventories are available, auto-returns when a chest appears
  - Single-disc auto-replay when it is the only disc in any connected inventory
  - Uses `c:music_discs` Common Tags for disc detection
  - In the machine UI, holding a music disc and clicking the Jukebox Module slot places it directly; empty hand or invalid item opens the config overlay instead
- **Husk sand drops:** Husks have a chance to drop sand on death, with configurable drop chance and amount

### Changed
- **`GridDirection` enum** replaces raw `Direction` for all grid-adjacent slot navigation
  - Separates grid directions (`UP`, `DOWN`, `LEFT`, `RIGHT`) from world-facing IO directions (`NORTH`, `SOUTH`, `WEST`, `EAST`, `UP`, `DOWN`)
  - Prevents confusion between grid-adjacent slot lookup and world-facing block directions
  - All configurable module overlays, NBT config maps, and adjacent-module detection now use `GridDirection`
- **Slot mode cycle is now declarative** via `getSupportedModes()` in `ProcessingModuleItem`
  - Each module declares which `SlotMode` values it supports (e.g., Smelting uses INPUT/FUEL/OUTPUT; Brewing uses POTION/INGREDIENT)
  - The base `getCycledMode()` iterates only over supported modes, so modules never cycle into modes they don't use
  - Per-mode limits are controlled by `getMaxForMode()`, eliminating duplicate cycling logic across subclasses
- **ProcessingModuleItem NBT save/restore** now uses a stalled-flag guard instead of a slot-empty check, fixing mid-progress module pickup for all processing modules (Smelting, Blast, Smoker, Brewing)
- **MachineFrameworkBlockEntity data channels** increased from 4 to 6 to support module-specific state (e.g., Jukebox stalled flag and shuffle cycle)

## [0.1.2] - 2026-11-15

### Added
- **Blueprint system for copying machine configurations**
- Blacklist mode for Filter Module
- **Brewing Module** for automated potion brewing
  - 3 potion slots with in-place brewing, 1 ingredient slot for both fuel and ingredients
  - Dedicated `POTION` and `INGREDIENT` slot modes for clear labeling
  - Uses a hardcoded vanilla recipe map because the NeoForge `PotionBrewing` API is unavailable for this use in 1.21.1. Mod-added potions are not supported by the built-in module; the [Module API Guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md#13-creating-a-custom-brewing-module) describes an add-on approach
- **Cartography Module** for map cloning, zoom-out, and locking operations
- **Anvil Module** for item repair, enchantment combining, and renaming
  - Text input panel for configuring custom names directly in the machine UI
  - Configurable "too expensive" repair cost threshold via config file
- **Module API** for third-party mod development
  - `BaseModuleItem`, `ProcessingModuleItem`, and `LogisticsModuleItem` constructors made public
  - `ITextInputModule` interface for modules needing text configuration
  - Generic network packets for module text and config screen communication
  - Comprehensive API guide at https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md
- **Title screen splash texts** for the main menu

### Changed
- **SlotMode enum** extended with `POTION` and `INGREDIENT` modes for the Brewing module
- **Config system** added for runtime-tunable mod settings (Config-driven structure spawn rate is read on world creation only)
  - IO transfer tick rate configuration
  - Yool rotation toggle configuration
  - Anvil Module max repair cost: override the "Too Expensive" limit (0 = no limit)
- Various internal logic improvements to machine and module behavior

## [0.1.1] - 2026-10-30

### Added
- Ruined Outpost structures spawning in the Overworld
- Anomaly Compass for locating structures via right-click
- Salvage Framing and Advanced Salvage custom blocks
- Salvage Cutter and Yool wrench tools for dual inventory mechanics
- Salvage Scrap and Refined Scrap materials
- Strange Artifact dropped from advanced salvage blocks using the cutter
- Machine Framework block entity with 27-slot modular grid
- Inventory Module for accessing internal slots
- Directional IO modules for routing inputs and outputs
- Filter Module with whitelist mode
- Ghost item filter containers for precise inventory control
- Smelting Module, Stonecutter Module, Composter Module, and Grindstone Module
- Data Cleaning recipe for resetting module and blueprint configuration
