# Praeteritum Futurum Architecture

[Documentation index](README.md) | [Project README](../README.md) | [Contributing guide](../CONTRIBUTING.md)

This is a code-oriented map of the mod for contributors and module authors. It describes the current implementation, rather than a design proposal. For setup and build commands, see [CONTRIBUTING.md](../CONTRIBUTING.md); for the public extension workflow, see the [Module API Guide](MODULE-API-GUIDE.md).

> **Player-facing guides:** See the [Wiki Modules page](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Modules) for module setup and the [Redstone guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Redstone) for circuit behavior. This document contains the code-level details for contributors.

## Platform and Entry Points

- Minecraft 1.21.1, NeoForge, Java 21, and Gradle.
- `PraeteritumFuturumMod` is the common-side entry point. It registers blocks, block entities, items, menus, recipes, network payload handlers, capabilities, config, and worldgen placement types.
- `PraeteritumFuturumModClient` contains client-only setup, including screens, renderers, and item properties.
- The Java package root is `com.thextrunner.praeteritum_futurum`.

## Package Map

| Package | Responsibility |
|---|---|
| `api.module` | Public module contracts for tick/IO participation, machine lifecycle callbacks, item-transfer filter policies, Observer event context, item handlers, analog output, settings, menu authorization, mode cycling, text input, and server-safe inline panel definitions. `api.module.client` contains client-only panel and config-screen registries. |
| `api.forester` | Public Forester tree-definition contract and registry for add-on tree recognition. |
| `api.fluid` | Public fluid-container adapter and transfer-recovery contracts, including the registry for containers without NeoForge's standard item fluid-handler capability. |
| `block`, `block.entity` | Machine block, block entity type, relative-side mapping, machine inventory, module data, persistence, tick dispatch through `MachineFrameworkTicker`, and Apiary bee-home coordination. |
| `item`, `item.custom` | Item registration and module implementations, including the shared module base classes and Block Manipulator module item. |
| `module` | Extracted module runtime helpers, including Catcher item and experience entity collection. |
| `fishing` | Fishing Module water-target and vanilla-loot evaluation, plus Mending-rod repair using linked Tank experience. |
| `blockmanipulator` | Block Manipulator processing coordination, placement, breaking, scaffolding placement, debug-log sampling, and a placement test fixture. |
| `forester` | Bounded tree-candidate discovery, ordinary loot staging, block removal, and harvest feedback for the Forester. |
| `experience` | Experience reward routing services shared by module processing and the Grindstone mixin. |
| `module.links` | Internal configured module-link resolution and routing, including Tank-link XP delivery. |
| `module.ui` | Common-side, client-library-free geometry helpers for module overlay hit-testing and placement. |
| `inventory` | Item-handler adapters for module constraints, config slots, single slots, and read-only views. |
| `fluid` | Fluid registration and storage/transfer helpers, including same-fluid Tank banks, sided machine handlers, transactional transfers with recovery, and Tank-bank display layout calculations. |
| `client` | Client-only setup and rendering: machine and module renderers, IO overlay model loading, panel/screen registries, key mappings, and ghost-item rendering. |
| `client.tooltip` | Client-only tooltip presentation helpers; Blueprint material availability is resolved through a callback so its item data stays encapsulated. |
| `network` | Serverbound payloads for machine and module UI actions. `ModulePacketHandler` provides shared validation and dispatch logic, including typed module-setting updates. |
| `mixin`, `accessor` | Piston hooks, Machine Framework block-entity data movement, targeted survival-placement handling for spawner and trial-spawner item data, and Bee hive hooks used by the Apiary. The custom piston path supports only this mod's Machine Framework block entity. |
| `screen` | Machine and module menus, screens, and menu-type registration. |
| `redstone` | Internal redstone circuit model, component state, and render snapshots. These are implementation classes, not a custom-component extension API. |
| `recipe` | Custom recipe types and serializers. |
| `worldgen` | Config-driven structure placement and registration. |
| `util` | Small shared utilities, including brewing recipe item handling. |
| `datagen` | Generated block states, models, tags, language entries, and recipes. |
| `gametest` | Server-side regression tests and the piston test fixture; see the GameTest registration in `PraeteritumFuturumMod`. |
| `event` | Gameplay event handlers, such as Yool interactions. |
| `loot` | Loot table modifiers, such as the Husk sand drop modifier. |

For module inheritance and shared behavior, start with `BaseModuleItem`, then `GridModuleBase` for reusable machine-grid configuration, and its `ProcessingModuleItem` and `LogisticsModuleItem` family bases. These base classes are optional: modules can also participate by implementing public `api.module` interfaces directly. For machine-wide coordination and item transfer, see `MachineFrameworkBlockEntity` and the package-private `MachineInventoryTransfer`. Representative concrete implementations include `EjectionModuleItem`, `FeederModuleItem`, `GrinderModuleItem`, `BlockManipulatorModuleItem`, `IoModuleItem`, and `RedstoneModuleItem`. Feature-specific deep dives are linked from the relevant sections below; this page focuses on cross-cutting structure and lifecycle.

## Shared Runtime Helpers

Several responsibilities are kept outside the main block-entity and module classes so the callers can focus on state and configuration:

- `MachineFrameworkBlockEntity` delegates client and server tick phases to `MachineFrameworkTicker`. The ticker dispatches client ambient sounds and orders server lifecycle callbacks, scheduled I/O transfers, module work, redstone evaluation, and output transfers.
- `CatcherModuleItem` delegates nearby item and experience-orb attraction and collection to `CatcherEntityCollector`; the module class retains its configuration and module-facing behavior.
- `FishingModuleItem` uses `FishingLootEngine` for water-target selection, open-water evaluation, and vanilla fishing loot rolls. `FishingRodTankRepair` handles Mending-rod repair paid from linked Tank experience.
- `TankBankFluidHandler` owns bank storage and transfer behavior. `TankBankLayout` is only for presenting bank fluid in the machine grid: it orders slots and calculates per-slot fill and texture offsets.
- `BaseMachineContainerMenu` builds the common 27 main-inventory and 9 hotbar slots for machine and module configuration menus. Menus provide their vertical coordinates, while `MachineInfoMenu` can hide slots covered by its inline module panel.

## Block Manipulator Runtime

The Block Manipulator separates module configuration and scheduling from world operations. `BlockManipulatorModuleItem` owns direction modes, selected I/O state, redstone-source exclusions, and pulse state; `BlockManipulatorProcessingEngine` resolves configured routes and delegates placement and breaking to their respective engines. A pulse permits one pass across configured I/O faces, not necessarily one block operation. See the [Block Manipulator engine guide](BLOCK-MANIPULATOR-ENGINE.md) for implementation and testing details, and the [player guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Block-Manipulator) for setup and behavior.

## Apiary Module Runtime

`ApiaryModuleItem` owns both the bee occupants and honey level in the module stack's `CustomData`; neither is machine-wide block-entity state. The module implements `IModuleMachineLifecycle` and delegates bee-home work to `ApiaryBeeHome`; the machine dispatches those hooks without identifying Apiary modules. Bee mixins let supported bees target the machine and enter near a clear world-facing `OPEN` I/O face. The Apiary stores up to the vanilla hive occupant limit, including each bee's entity data and entry time. Stored occupants are released when the machine is removed, and Blueprint data deliberately excludes the Apiary's bees and honey.

`ApiaryBeeHome` periodically assigns nearby eligible bees to an available Apiary, captures them at an open entrance, and releases stored bees after their occupation period when daytime and weather conditions allow. A bee returning with nectar increases the module's honey level. At level 5, `ApiaryModuleItem.processModule()` checks linked inventory inputs and outputs in machine-grid reading order: a glass bottle can produce a honey bottle, or shears can produce three honeycombs and take durability damage. Harvesting only proceeds when a matching output has room. The current hooks target Minecraft's `Bee` class and subclasses; independently implemented bee entities do not participate automatically.

## Forester Module Runtime

`ForesterModuleItem` owns link configuration and the persistent harvest queue. A configured Forester input link selects an adjacent I/O Module; any of that I/O Module's world-facing `INPUT` or `OPEN` faces can identify a target log. A harvest needs at least one linked output Inventory Module and an empty queue. Queued drops are moved to eligible outputs before the Forester attempts another tree, with adjacent filters respected; Blueprint data excludes the queue.

`ForesterHarvestEngine` discovers a bounded candidate using a registered `ForesterTreeDefinition`, stages ordinary block drops into a 27-slot buffer, and changes the world only if the complete harvest fits. The built-in definition recognizes tagged logs and non-persistent leaves, then validates a rooted trunk and canopy; it also includes mangrove roots, hanging propagules, and root-supported moss carpets. Additional tree shapes and parts can be registered through `ForesterTreeRegistry`; its API and scan safety limits are documented in the [Module API Guide](MODULE-API-GUIDE.md#18-forester-tree-definitions). These rules match block shapes and states, not generation history, so a deliberately constructed matching shape can still qualify.

## Grid vs. World Directions

The mod uses grid directions and Minecraft world directions for different coordinates; `RelativeSide` translates labels relative to the machine's facing:

- **`MachineGridLayout` and `GridDirection`** - each machine block provides its immutable dimensions: Machine Framework is nine columns by three rows, and Advanced Framework is nine columns by six rows. `GridDirection` resolves `UP`, `DOWN`, `LEFT`, and `RIGHT` through the active layout, preserving global row-major indices and continuous adjacency. Direction-button clicks and adjacent-module lookup use this type. Inventory source scans use ascending slot index, or top-to-bottom and left-to-right, rather than enum declaration order. Modules own their saved representation; some translate grid directions to world directions for route configuration. They live in `block/MachineGridLayout.java` and `block/GridDirection.java`.

- **`Direction` (Minecraft)** - represents world-facing block directions (`NORTH`, `SOUTH`, `WEST`, `EAST`, `UP`, `DOWN`). It is used by IO face handling and by world operations such as redstone input/output and Block Manipulator placement/breaking.

- **`RelativeSide`** - represents `FRONT`, `BACK`, `LEFT`, `RIGHT`, `UP`, and `DOWN` relative to the machine's horizontal facing, then converts those sides to and from world `Direction` values. It is used for IO face configuration and other machine-facing routes.

Using `GridDirection` for slot navigation prevents confusing neighboring module slots with neighboring world blocks. `NORTH` and `SOUTH` are world directions, not grid directions.

`GridModuleBase` contains shared direction-mode persistence, cycling, overlay behavior, optional config-item slots, flow indicators, and module-channel pickup/placement persistence. `ProcessingModuleItem` adds timed-operation behavior, while `LogisticsModuleItem` declares the Logistics family and does not impose a single utility workflow. This keeps gameplay family separate from reusable grid implementation.

`ModuleInventoryLinks.resolveAdjacentIoSlots()` is the shared inventory-link resolver for grid modules whose saved modes use the generic `INPUT` and `OUTPUT` roles. It filters to adjacent Inventory Modules and returns each role in machine-grid reading order. Module-specific roles such as `FUEL` or `INGREDIENT` remain the owning module's responsibility.

## Slot Mode Cycle Configuration

Each grid module that uses direction buttons declares its own slot modes via `getSupportedModes()`. A basic example is `{DISABLED, INPUT, OUTPUT}`. Modules can add their own modes. For example, furnace modules define `FUEL`, while the Brewing Module defines `POTION` and `INGREDIENT`. The base `getCycledMode()` method in `GridModuleBase` iterates only over the modes each module supports. The shared `ProcessingMode.Role` is only for common behavior such as input/output counts; module-specific modes use `OTHER` and remain defined by their owning module classes.

Per-mode slot limits are controlled by `getMaxForMode()`, which delegates to `getMaxInputs()` and `getMaxOutputs()` for INPUT and OUTPUT modes. A module overrides `getMaxForMode()` for its own special-mode limits; for example, the furnace modules each limit their FUEL mode to one direction, and Brewing limits INGREDIENT to one direction.

This eliminates the need for each subclass to implement custom cycling logic while keeping special-mode behavior local: modules override `getSupportedModes()` and, when needed, `getMaxForMode()`.

## Adjacent Module Detection

Configurable modules that use direction-based configuration (U/D/L/R buttons) need to know what type of module sits adjacent in each grid direction. `BaseModuleItem` provides shared infrastructure for this:

- **`AdjacentModuleType` enum** - classifies modules into `NONE`, `INVENTORY`, `IO`, `FILTER`, `PROCESSING`, and `LOGISTICS`.
- **`getAdjacentSlotIndex()`** - delegates to `GridDirection.getAdjacentSlotIndex()` to compute the grid slot index adjacent to a given slot, returning -1 for grid borders.
- **`getAdjacentModuleType()`** - returns the `AdjacentModuleType` of the module sitting adjacent in a `GridDirection`.
- **`getAllowedAdjacentModuleTypes()`** - hook subclasses override to declare which built-in adjacent types they care about. Grid modules with direction modes return only `INVENTORY` by default; modules without grid modes retain the empty base default. Forester, Block Manipulator, Feeder, Grinder, and Ejection accept both `INVENTORY` and `IO`.
- **`isAdjacentModuleAllowed()` / `hasAllowedAdjacentModule()`** - check if an adjacent module type is relevant for configuration.
- **`module.ui.ModuleOverlayGeometry`** - pure UI hit-testing and direction-button placement calculations shared by the `BaseModuleItem` compatibility hooks; border checks use the active `MachineGridLayout`.
- **`getClickedDirection()` / `isInsideButton()`** - shared UI helpers for direction-button click detection with border awareness. Returns a `GridDirection`.

`ModuleFamily` is the semantic classification: Processing means a timed operation on inputs, including operations such as Jukebox playback that do not transform an item; Logistics means utility through item, block, entity, signal, or other world interaction. It does not imply a shared workflow or grant behavior. `ProcessingModuleItem` and `LogisticsModuleItem` declare their families by default; modules reusing another family's implementation can override `getModuleFamily()`, and direct-item modules can implement `IModuleFamily`. Forester and Block Manipulator are Logistics modules that reuse the neutral `GridModuleBase` implementation without inheriting Processing. Built-in family tags and general adjacent-module classification derive from these declarations, while Inventory, I/O, and Filter remain specific adjacent-module roles.

## NBT Helpers

`BaseModuleItem` provides three static helpers for reading and writing module CustomData NBT, available to all module types:

- **`getCustomTag(stack, key)`** - reads a sub-compound from the module's CustomData NBT. Returns an empty `CompoundTag` if the key doesn't exist.
- **`modifyCustomData(stack, key, action)`** - modifies a sub-compound in CustomData NBT. Uses direct component replacement (not `CustomData.update()`) so client-side UI updates immediately without waiting for a sync packet.
- **`updateStackSize(stack, hasConfig)`** - sets the item's max stack size to 1 when the module has configuration (like a tool), or removes the component when unconfigured.

## Direction Toggle Packet Pattern

When a player clicks a module direction button, the client sends `ServerboundToggleModuleDirectionPacket` with the target slot and `GridDirection`. The server validates the machine and delegates to `BaseModuleItem.toggleDirectionMode()`; the module decides how to change its saved configuration. IO world-face controls use a separate `ServerboundToggleIoFacePacket` carrying a `RelativeSide`, and update the selected I/O module's face mode.

Modules using the common direction overlay can reuse this packet without registering another one. This packet path does not define the module's mode cycle; each module implements its own behavior, and some modules use specialized actions instead.

## Module UI Extension Paths

The machine UI supports distinct extension paths for different amounts of module-owned configuration:

- **Base-module overlay:** `BaseModuleItem` provides common overlay and redstone controls; `GridModuleBase` adds compact direction buttons, center-slot behavior, and grid flow indicators. This path is part of the base-class hierarchy; implementing other module interfaces does not require extending it.
- **Module-owned inline panel:** A module implementing `IModulePanelProvider` can provide a larger view hosted inside the machine screen. The common-side panel definition declares state and slots, while a registered client view renders controls. Feeder and Grinder use panels for settings; Crafter uses one for its Recipe/Contents view.
- **Dedicated menu and screen:** A module can open its own configuration menu and screen through the menu-provider contracts when its UI should be separate from the machine overview.

These paths are complementary, not interchangeable: the base overlay is the regular compact configuration surface, a panel adds a larger module-owned view, and a dedicated menu/screen provides a separate container layout. For registration, callback, slot, and synchronization contracts, see the [Module API Guide](MODULE-API-GUIDE.md#15-inline-overlay-system).

### Typed module setting updates

Modules can implement `IModuleSettingProvider` to expose `ModuleSetting<T>` descriptors. The descriptor supplies its namespaced ID, codec, value reader, validator, and writer; the writer remains responsible for the module's existing persistence format. `ModuleSettingContext` gives callbacks the player, machine position, target module slot, and registry access without exposing the concrete block entity. `ServerboundSetModuleSettingPacket` carries a setting ID and encoded value, while `ModulePacketHandler` resolves the installed module and checks interaction distance, machine edit permission, and `IModuleSettingMenu.matchesModuleSettingTarget()` before applying it. Built-in machine, generic module-config, and text-input menus implement this opt-in authorization contract; third-party custom menus can do the same. Malformed values, unknown IDs, and rejected values do not reach the writer. Built-in uses include text input, Processing Module config-item targets, Filter mode, Feeder species/range, Grinder target selection/range/adult reserve, and the shared redstone-control mode for opted-in modules. Direction changes, redstone source-selection toggles, circuit edits, and Crafter panel state/recipe interactions use dedicated packet paths.

## Direction Config Validation

Modules that use grid-neighbor configuration can have stale settings if the player rearranges modules. `BaseModuleItem` provides validation helpers, but it does not run them automatically for every module:

- **`validateDirectionConfig()`** - iterates all grid directions and resets any that are no longer valid. A direction is invalid if the adjacent slot is a grid border or holds a disallowed module type (per `getAllowedAdjacentModuleTypes()`).
- **`isDirectionConfigured()`** - subclass hook that checks if a direction has an active config (e.g., a non-DISABLED mode).
- **`resetDirection()`** - subclass hook for client-side reset (clears the NBT config for a direction).
- **`resetDirectionMode()`** - subclass hook for server-side reset (mirrors the client-side reset on the server).
- **`validateAndSyncDirectionConfig()`** - convenience helper that combines collecting configured directions, validating, and sending `ServerboundResetModuleDirectionPacket` for each reset direction. Subclasses call this at the start of their `handleCustomClick()` handler.

The helper runs only when a module calls it, commonly at the start of its overlay click handler. The processing base class, Jukebox, and Ejection use this pattern; other modules with different configuration models must validate their own state as needed. For add-on modules using the shared hooks, override the three methods and call `validateAndSyncDirectionConfig()` from the relevant interaction path.

### Shift-Click Reverse Mode Cycling

The shared module-direction and I/O-face packets carry the client's Shift state so the server can apply reverse cycling. `BaseModuleItem.isShiftHeld()` reads Shift in the GUI context; only module controls that use the shared cycling behavior need it. Processing modules reverse their `getSupportedModes()` order, while other mode enums may implement `CyclingMode<T>` and honor `shiftHeld` in their own handler.

This describes a shared interaction pattern, not a guarantee that every module control is a cycle. For custom modules, implement `CyclingMode<T>` when its mode type needs reusable forward/reverse operations, then use the packet's `shiftHeld` value in the module's server-side handler.

## IItemHandlerModule API

An I/O Module can transfer items to and from a neighboring module that exposes an `IItemHandlerModule` handler. `getItemHandlerForSide()` returns the sided `IItemHandlerModifiable`; the adjacent module's behavior and handler constraints determine what can be inserted or extracted.

`BaseModuleItem` implements `IItemHandlerModule` and returns `null` by default. Modules that expose a real handler, such as `JukeboxModuleItem`, override `getItemHandlerForSide()`. An I/O route can therefore address an exposed module inventory without an adjacent Inventory Module intermediary. The Machine Framework's world-facing item capability also aggregates handlers exposed by installed modules; it does not automatically expose the full internal inventory handler.

For Inventory Modules exposed through an adjacent I/O Module, the external item capability enforces that I/O face's current direction: `INPUT` permits insertion only, `OUTPUT` permits extraction only, and `OPEN` permits both. These checks are live, so a cached handler stops working if its I/O Module or linked Inventory Module is removed or its face is disabled.

For external mod developers: implement `IItemHandlerModule` on your module item class and return a non-null `IItemHandlerModifiable` from `getItemHandlerForSide()` to enable IO module item transfer. No need to extend `BaseModuleItem`.

## Interactable Inventory Slot

Player interaction with a module-owned inventory slot in the machine UI is a separate opt-in from automation access. A `BaseModuleItem` must override `hasInteractableInventorySlot()` to return `true`; for example, the Jukebox allows interaction with its disc slot.

`MachineFrameworkBlockEntity.hasItemHandlerModule()` currently checks whether the installed module is a `BaseModuleItem` whose `hasInteractableInventorySlot()` returns true. `ModuleAwareSlotItemHandler` uses that result to allow player slot access. A standalone `Item` that only implements `IItemHandlerModule` can expose automation access, but does not automatically gain a player-interactable machine slot.

Override `hasInteractableInventorySlot()` to return `true` for modules that need a player-accessible slot (e.g., Jukebox Module's disc slot). The default is `false` to prevent accidental item manipulation in modules that shouldn't be directly interacted with.

## Module Removal Guard

Modules can prevent themselves from being removed via the Yool/module configuration menu while in an active state. `BaseModuleItem` provides the `mayPickupModule()` hook that defaults to `true`. `ModuleConfigSlotItemHandler.mayPickup()` also requires configuration permission, no active viewers of that module's config menu, and an empty corresponding internal inventory slot before checking the hook.

Override `mayPickupModule()` to return `false` while the module is busy (e.g., playing a song, mid-operation). Example: `JukeboxModuleItem` returns `false` while a song is actively playing (progress > 0 and total > 0), locking the module in place until playback stops or finishes. This prevents data loss and orphaned state when rearranging modules.

## Jukebox Module Runtime

The Jukebox Module (`JukeboxModuleItem`) is a playlist manager that plays music discs with sound and the vanilla song-title subtitle. It uses a single disc slot that physically holds the disc item, and one configured I/O Module to build a playlist from connected external inventories.

- **Disc slot** - the module's inventory slot holds one music disc. Placing a disc starts playback; removing it stops the music and the playlist advances to the next disc. The slot rejects non-music-disc items, acting as if it has a built-in Filter module. The player can interact with this slot via the config overlay's center slot.
- **Configuration** - one direction button selects the I/O Module used for the playlist. Clicking it cycles `DISABLED` → `QUEUE` → `SHUFFLE`; changing the mode resets the playlist position to 0.
- **Playlist building** - when autoplay is enabled (QUEUE or SHUFFLE), the module reads the configured IO module's OPEN faces, then builds a single ordered playlist from all connected external inventories. Playlist order: face order (UP → FRONT → BACK → LEFT → RIGHT → DOWN) → slot index (0→1→2...). All slots are included (even empty ones) so the order is stable.
- **Queue mode** - plays discs in strict playlist order, looping back to position 0 when finished.
- **Shuffle mode** - searches the playlist in random order when looking for the next disc, but advances sequentially through the shuffled order. Reshuffles when the playlist loops.
- **Disc lifecycle** - the module extracts the disc from the external chest, holds it in its slot while playing with sound and subtitle via `JukeboxSongPlayer`, then returns it after playback completes. Return priority: (1) original slot, (2) any slot in the same inventory, (3) any slot in any other inventory with an OPEN face. If all inventories are full, the module stays idle with the disc in its slot until space opens or the player removes it.
- **Sound and subtitle** - uses `JukeboxSongPlayer` to play the disc's sound and trigger the colorful song title subtitle, matching vanilla jukebox behavior. Each machine creates its own `JukeboxSongPlayer` instance so multiple machines can play different songs simultaneously.
- **Music disc detection** - uses the `c:music_discs` Common Tags tag and `JukeboxPlayable` data component fallback to detect music discs.
- **Removal guard** - overrides `mayPickupModule()` to return `false` while a song is playing, preventing the module from being removed mid-playback.

## Module Object Storage & Cleanup

Modules sometimes need to keep runtime objects available across ticks (e.g., song players or timers), clean them up when the machine block is removed, or participate in machine-wide lifecycle events. `MachineFrameworkBlockEntity` provides generic systems so modules manage their own lifecycle without the block entity knowing about module-specific state.

**Module object storage:** `setModuleObject(slotIndex, object)` stores an arbitrary runtime object keyed by module slot index. `getModuleObject(slotIndex, ObjectType.class)` retrieves it as the requested type and throws `ClassCastException` if the stored object has a different type. This map is not serialized to world NBT and is not durable across block-entity recreation; use module-stack data or module data channels for persistent state. The block entity does not interpret these objects; they belong entirely to the module.

**Module cleanup:** `registerModuleCleanup(slotIndex, runnable)` registers a cleanup action executed when the machine block is removed or replaced. `MachineFrameworkBlock.onRemove()` invokes `runAllModuleCleanups()` except during piston movement; it executes all registered runnables, then clears both the cleanup map and the module object map. If one cleanup throws, the failure is logged with its module slot and machine position, then remaining cleanup actions still run. Chunk unload alone does not invoke this cleanup.

**Machine lifecycle callbacks:** Modules may implement `IModuleMachineLifecycle` for server ticks, pre-removal behavior, and migration from module-specific legacy machine data. The machine dispatches callbacks by interface and module slot; the callback implementation owns all feature policy. Server-tick callbacks run before ordinary I/O and processing phases. Pre-removal callbacks run only when the machine contents are not already stored in a machine item, and legacy migration runs after module stacks load.

**Example:** The Jukebox Module stores a `JukeboxSongPlayer` instance via `setModuleObject()` so it remains available to that server-side block entity between ticks. A registered cleanup stops it when the machine block is removed; saved module state is handled separately.

## Brewing Module Runtime

The Brewing Module (`BrewingModuleItem`) brews potions in-place using Blaze Powder as fuel. It uses 3 potion slots and 1 ingredient slot, with potions transforming in their input slots (no output slots needed).

- **Fuel detection regardless of config** - Blaze Powder is auto-detected from the ingredient slot and consumed as fuel even if no potion slots are configured. This allows the module to fuel up with minimal setup (only ingredient slot needed). The fuel check runs before the "need 3 potion slots" validation, so the module can load fuel independently of brewing operations.
- **Blaze Powder dual purpose** - when fuel is depleted, Blaze Powder in the ingredient slot is consumed as fuel (20 batches per powder). When fuel is already active, Blaze Powder is treated as a brewing ingredient (for Strength potions). This allows Blaze Powder to serve both roles without conflict.
- **In-place brewing** - potions transform in their input slots, so no output slots are needed. This fits within the 4-adjacent-slot limit (3 potions + 1 ingredient).
- **Batch brewing** - all 3 potions brew simultaneously in one batch. The ingredient is consumed once per batch, and fuel decrements by 1 per batch.
- **Progress tracking** - uses module data channels: Channel 0 = fuel time remaining, Channel 1 = total fuel time, Channel 2 = brew progress, Channel 3 = total brew time.

## Ejection Module Runtime

The Ejection Module (`EjectionModuleItem`) combines enabled adjacent I/O routes with `OUTPUT` or `OPEN` faces and processes overlapping world directions only once. Its redstone controls and source exclusions are independent of operational routes. See the [Ejection Module developer guide](EJECTION-MODULE.md) for route, filter, returned-item, redstone, and test details, and the [player Modules guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Modules) for setup.

## Livestock and Mob-Farm Modules

Feeder and Grinder are logistics modules with distinct roles: Feeder attracts selected livestock to configured faces and feeds them; Grinder attracts selected adult livestock or processes selected hostiles delivered to its `OPEN` faces, buffering item drops for a linked `CATCH` inventory. Both use module-owned panels and per-module saved configuration. See the [Mob Farm Automation developer guide](MOB-FARM-AUTOMATION.md) for state, tick order, output buffering, and tests, and its linked player guide for setup.

## Overlay Model Loader

The IO face overlays on the Machine Framework are rendered using `OverlayModelLoader`, a custom `IModelLoader` that bakes the overlay textures (`input`, `output`, `open`, `up`, `down`, `front`, `back`, `left`, `right`) as `BakedModel` objects. This replaced the old vertex-based rendering in `MachineFrameworkRenderer` that manually constructed `VertexConsumer` calls with HSB colors.

**How it works:** `OverlayModelLoader` listens for the model event bus registration, providing a custom deserializer that reads overlay model JSON files. Each overlay model is baked into a `BakedModel` that can be rendered on any block face. `MachineFrameworkRenderer.renderIOOverlays()` iterates through the six block faces, looks up the appropriate baked model for the IO mode, and renders it using `OverlayModelLoader.renderOverlayOnFace()`.

**Benefits:** The model-based approach is simpler to maintain, more accurate in positioning, and allows overlay textures to be edited like normal block models without touching rendering code.

## Module Packet Handler

`ModulePacketHandler` is a shared utility class in the `network` package that centralizes common validation and mutation steps used by many serverbound module packets. Packet flows that edit active menus or inline panels have additional menu-target checks and do not all use the same path.

**How it works:** The `ModulePacketHandler.handleAtBlock(...)` overloads check the interaction range, resolve the machine block entity and module slot, and enforce machine configuration permission. Overloads can also validate the module item or an additional machine condition, and provide the validated machine to the mutation callback when needed. After a successful mutation, the helper writes the module stack back and marks the machine changed. Menu- and panel-specific packets retain their own active-menu and target validation.

## Redstone Module Runtime

The Redstone Module (`RedstoneModuleItem`) owns a 54-slot component inventory and a 9-by-6 circuit model implemented in the internal `redstone` package. It implements `IModuleMachineRedstone` for machine-tick, neighbor-change, and scheduled-tick dispatch; the first installed circuit provider runs the existing whole-machine settlement so adjacent circuits remain order-independent. Redstone settles adjacent circuits together and bridges their edges to directly adjacent I/O faces; the model is intentionally bounded and does not reproduce vanilla's full block-update graph. Its component set is enum-based and has no third-party registration hook. For component behavior, timing, I/O bridging, and configuration details, see [REDSTONE-MODULE.md](REDSTONE-MODULE.md).

A comparator at a circuit boundary can also read a directly adjacent module implementing `IModuleAnalogOutput` when its rear input faces that module. The circuit uses the stronger of this module value and its ordinary rear input, not their sum, and clamps the result to 0-15. Machine Mode marks the Redstone connector when a correctly oriented boundary comparator reads a nonzero module value. Built-in module signal semantics are listed in the [Redstone player guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Redstone#module-comparator-outputs); the interface contract is in the [Module API Guide](MODULE-API-GUIDE.md#imoduleanalogoutput).

## IO Transfer Runtime

`MachineFrameworkBlockEntity` schedules world-facing IO transfers through `pullItemsFromSide(...)` and `pushItemsToSide(...)`. Both delegate inventory discovery and item movement to the package-private `MachineInventoryTransfer` helper. Its `ModuleItemFilterResolver` scans route anchors for modules implementing `IModuleItemTransferFilter`, so generic transfer code does not depend on the built-in Filter Module.

- The resolver requests `Capabilities.ItemHandler.BLOCK` at the adjacent block position first. If that capability is available, it is used even when an entity inventory is also present.
- If no block item handler is available, it searches alive entities in the adjacent block's 1-by-1-by-1 area and requests `Capabilities.ItemHandler.ENTITY_AUTOMATION` using the access direction toward the machine.
- If multiple entities expose an automation item handler, one is selected randomly. This provides hopper-like access to entities such as chest and hopper minecarts without adding chunk loading.

## Fluid Transfer Runtime

`TankModuleItem` owns a persisted `FluidTank` for each installed Tank Module. `TankBankFluidHandler` presents directly connected, compatible Tanks as one handler with pooled capacity; banks with conflicting nonempty fluid identities are not combined. `IFluidHandlerModule` supplies the handler, an optional shared exposure identity, a validity check for cached views, and optional durable transfer recovery. `MachineFluidHandler` aggregates these views and reevaluates configured I/O face permissions while rejecting stale references after a route or backing module changes.

World-facing I/O fluid transfers use `FluidTransfer.transfer()`. It simulates source drain and destination fill before execution, then compares handler return values with observable stored-fluid changes. If execution transfers less than expected, the helper attempts to return the undelivered fluid to the source; fluid that still cannot be returned is saved in recovery data on a linked Tank Module and retried when compatible capacity is available. Mismatches and handler exceptions are logged. Exact reconciliation is not possible when a third-party handler mutates state and throws without exposing the resulting contents, so fluid handlers should keep simulations side-effect-free and avoid throwing after partial mutations.

For the add-on container adapter contract, see [the Module API Guide](MODULE-API-GUIDE.md#fluid-container-adapters). Player-facing Tank setup and recovery behavior are in the [Tank guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Tank).

## Crafter Module Runtime and UI

`CrafterModuleItem` is a `ProcessingModuleItem` with a module-owned ten-slot item handler: nine real ingredient cells and one result buffer. The handler is cached and persisted through the module stack, while a separate nine-slot configuration stores the ghost recipe filters.

- The inherited grid direction overlay is responsible for adjacent Inventory Module connections. `INPUT` links are sources for matching recipe items; each eligible item is distributed among its matching recipe cells. Items that match no configured cell remain in their source inventory.
- Each recipe cell accepts one configured item stack as its filter. The recipe is matched through the Minecraft crafting recipe manager using a 3×3 `CraftingInput`; the module does not implement its own shaped or shapeless recipe matcher.
- The server only consumes one item from each occupied recipe cell after confirming that the result fits in the result buffer and that every crafting remainder can be retained in its original cell or an `OUTPUT` inventory. If either condition fails, ingredients remain untouched.
- The module pushes the buffered result to connected `OUTPUT` Inventory Modules. The result remains in its module-owned buffer until an output accepts it or a player removes it in Contents mode.
- The Crafter supports `IGNORE`, `HIGH`, `LOW`, and rising-edge `PULSE` redstone control. In pulse mode it runs one processing pass on a low-to-high transition; channel 5 tracks the current signal level so a held-high signal cannot retrigger it.
- Clicking the center `#` action opens the Crafter-provided `ModulePanel` over the `MachineInfoScreen` module overlay. Recipe mode edits ghost filters and previews the matching result; Contents mode exposes the real ingredient grid and result buffer. Its X action closes the panel and returns to the Crafter's direction overlay.
- The generic module-panel state packet validates the open machine menu, machine position, selected panel provider, and allowed transient state. The Crafter's recipe-filter packet separately validates configuration permission before changing recipe data; its provider registers the real inventory slots and uses standard menu synchronization.

## Machine and Module Runtime

Each machine block provides a `MachineGridLayout`; the shared `MachineFrameworkBlockEntity` uses it to allocate and address three related pieces of state:

- A tier-specific 27-slot or 54-slot module grid, arranged as three rows by nine columns or six rows by nine columns.
- A matching 27-slot or 54-slot internal item inventory, with module-aware constraints.
- Six integer data channels for each module slot (`NUM_CHANNELS`). Modules use these channels for small per-slot runtime values such as progress and mode state.

Each server tick first dispatches optional `IModuleMachineLifecycle` callbacks, then processes installed modules through the public `IModuleTickHandler` and `IModuleIoHandler` contracts. On due transfer ticks, all IO input callbacks run first. The machine then visits modules in grid order: `shouldParticipateInModuleTick()` gates participation, `tickModuleInput()` runs before redstone gating, and `tickModule()` runs only when `isRedstoneControlSatisfied()` allows it. Redstone circuit modules opt out of per-module ticks and are settled together after module processing. Due IO output callbacks run after processing and circuit evaluation. I/O callbacks can transfer both items and fluids. The normal block-entity ticker only runs when Minecraft ticks the machine's own chunk. IO additionally checks that the adjacent target chunk is inside the block-ticking area before requesting its item or fluid capability. The mod does not add chunk loading.

Machine state is serialized by `saveAdditional` and restored by `loadAdditional`. The saved data includes module stacks, the tier-specific 27- or 54-slot internal inventory, six data channels per module slot, owner UUID/name, and the public/private flag. Module configuration is normally stored in each installed module stack's `CustomData`; some modules also store their private item or fluid inventory there. `getOrCreateModuleInventoryHandler()` and `getOrCreateModuleFluidHandler()` cache live server-side handlers per installed module slot and persist contents through their module-owned storage. These stack-owned handlers are distinct from the machine-wide paired item inventory.

The Machine Framework registers NeoForge's block item-handler and fluid-handler capabilities. Item handlers are delegated to installed modules implementing `IItemHandlerModule`; fluid handlers are exposed through configured I/O faces and installed modules implementing `IFluidHandlerModule`. This is distinct from I/O Module transfers, which discover external block or entity item inventories through `MachineInventoryTransfer` and external fluid handlers through `FluidTransfer`; neither path adds chunk loading.

### Current responsibility and dependency boundaries

The intended direction is for the machine to own shared invariants and scheduling, while each module or focused service owns its feature policy. The current implementation has these boundaries and known exceptions:

| Concern | Current owner | Boundary notes |
|---|---|---|
| Module registration and composition | `PraeteritumFuturumMod`, `ModItems`, `ModBlocks` | These entry points intentionally know concrete built-in types to register them. This is composition, not runtime policy. |
| Machine state and lifecycle invariants | `MachineFrameworkBlockEntity` | Owns tier capacity, paired handlers, status channels, permissions, persistence, caches, cleanup dispatch, capability exposure, and ordered tick phases. |
| Module behavior | Module items and feature services | Modules opt in through `api.module` contracts; built-ins may use shared base classes, but an add-on can implement contracts directly. `StandaloneModuleLifecycleGameTests` covers a direct `Item` implementation, including callbacks in Advanced Framework slot 53. |
| Grid geometry | `MachineGridLayout`, machine blocks | Each machine block supplies an immutable layout; the block entity allocates its paired handlers from it, and menus, overlays, and `GridDirection` delegate dimensions and adjacency to it. Row-count compatibility overloads remain for existing callers but route through the same layout rules. |
| Apiary lifecycle | `ApiaryModuleItem`, `ApiaryBeeHome`, `IModuleMachineLifecycle` | The machine dispatches generic lifecycle hooks; the Apiary module selects its once-per-machine tick, owns legacy-key migration, and delegates bee policy to `ApiaryBeeHome`. |
| Redstone scheduling and machine output | `IModuleMachineRedstone`, `RedstoneModuleItem`, `MachineFrameworkBlockEntity` | The machine dispatches redstone lifecycle hooks by interface; the Redstone feature owns whole-grid settlement. Adjacent I/O output detects any module implementing the circuit-provider contract. |
| Fluid capability aggregation | `IFluidHandlerModule`, `MachineFrameworkBlockEntity` | The machine aggregates provider-declared handler identities and delegates stale-view validation and durable recovery to the module; Tank-specific bank topology remains in `TankModuleItem`. |
| Inventory filtering | `MachineInventoryTransfer`, `ModuleItemFilterResolver`, `IModuleItemTransferFilter` | Generic transfer code asks the resolver to apply any adjacent module policy; the built-in Filter Module owns its whitelist/blacklist implementation. |
| Public module callbacks | `api.module` interfaces | Behavior callbacks that inspect machine state still expose `MachineFrameworkBlockEntity` where required; `ModuleObserverEvents` uses the narrower `IModuleObserverEventContext` because it only needs the installed stack and a synchronization hook. |

The direct-implementation lifecycle and the 27/54-slot behavior are covered by GameTests before structural changes. Refactors should preserve those contracts and remove only the runtime dependencies called out above; registration code may continue to refer to concrete built-in modules.

### Private-machine access (work in progress)

The public/private flag currently locks configuration, not normal machine use. On a private machine, only its owner or a server operator can change configuration, install/remove modules, or toggle the access flag. Creative mode alone does not grant an override. Visitors may open the UI and insert or extract items through operational storage and processing slots, but Redstone component grids, Filter rules, module placement, and non-slot settings remain protected. Processing and configured world-facing I/O continue while the machine is private. Yool pickup and Blueprint restrictions remain separate, and the Block Manipulator still will not collect private machines. The privacy feature is still being developed, and its interaction rules may evolve; feedback is welcome.

## Menus and Network Updates

There are two main Machine Framework menus. `MachineConfigMenu`, opened with the Yool, provides module installation/removal; `MachineInfoMenu`, opened without the Yool, provides the operational inventory view and hosts module overlays, panels, and configuration targets. A module may also open a dedicated menu/screen, as Filter and Redstone do. Client UI actions use payloads registered in `PraeteritumFuturumMod`. Handlers validate range, module/menu target, configuration permission, and action-specific rules; not every packet uses the same validation helper. On private machines, operational item slots remain usable by visitors while configuration actions and module-grid changes are protected. Block-entity updates and menu data synchronize machine state; the Redstone editor has its own circuit-state packet.

**Shared packet handling:** Many module mutation packets use `ModulePacketHandler.handleAtBlock()` for common range, machine, permission, and mutation handling. Packets that edit active menus or inline panels also perform their own menu-target validation; see the [Module Packet Handler](#module-packet-handler) section.

**Redstone circuit sync:** The Redstone Module uses `ClientboundRedstoneCircuitStatePacket` (server to client) to send the evaluated circuit state with machine and module identity, and `ServerboundRedstoneConfigPacket` (client to server) for validated component configuration actions in Config Mode.

Keep client-only classes and APIs in the client entry point or client packages so dedicated servers do not load client classes. For implementation details of module-owned panels, menu contexts, settings, and screen factories, see the [Module API Guide](MODULE-API-GUIDE.md). For Redstone circuit timing and I/O routing, see [REDSTONE-MODULE.md](REDSTONE-MODULE.md).

## Useful Source Locations

- Registrations: `block/ModBlocks.java`, `block/entity/ModBlockEntities.java`, `item/ModItems.java`, `screen/ModMenuTypes.java`, and `recipe/ModRecipeSerializers.java`.
- Machine state and tick flow: `block/entity/MachineFrameworkBlockEntity.java`.
- Module contracts and examples: `api/module/` and `item/custom/`.
- Network payload registration: `PraeteritumFuturumMod.java`; payload implementations are in `network/`. Shared handling: `network/ModulePacketHandler.java`.
- Client rendering and UI registration: `client/`, `api/module/client/`, and `screen/`.
- Redstone circuit system: `redstone/RedstoneCircuit.java`, `redstone/RedstoneComponent.java`, `item/custom/RedstoneModuleItem.java`.
- Fluid integration and transfer recovery: `fluid/FluidTransfer.java`, `fluid/TankBankFluidHandler.java`, `fluid/MachineFluidHandler.java`, and `api/fluid/`.
- Block Manipulator: `item/custom/BlockManipulatorModuleItem.java` and `blockmanipulator/`; see [BLOCK-MANIPULATOR-ENGINE.md](BLOCK-MANIPULATOR-ENGINE.md).
- Piston integration: `mixin/PistonBaseBlockMixin.java`, `mixin/PistonBlockEntityMixin.java`, and `accessor/PistonBlockEntityPatch.java`; see [PISTON_TROUBLESHOOTING.md](PISTON_TROUBLESHOOTING.md) and [PISTON_TEST_SCENARIOS.md](PISTON_TEST_SCENARIOS.md).
- GameTests: `gametest/` sources and `PraeteritumFuturumMod.java` registrations.
- Config defaults and limits: `Config.java`.