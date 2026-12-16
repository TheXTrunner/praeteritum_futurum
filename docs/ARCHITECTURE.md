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
| `api.module` | Public interfaces used to configure modules, including typed settings, setting-menu authorization, server-safe inline panel definitions, and text input. |
| `block`, `block.entity` | Machine block, block entity type, relative-side mapping, machine inventory, module data, persistence, and ticking. |
| `item`, `item.custom` | Item registration and module implementations, including the shared module base classes and Block Manipulator module item. |
| `blockmanipulator` | Block Manipulator processing coordination, placement, breaking, scaffolding placement, and debug-log sampling. |
| `inventory` | Item-handler adapters for module constraints, config slots, single slots, and read-only views. |
| `client` | Client-only rendering: the machine framework block entity renderer and the overlay model loader for IO face overlays. |
| `network` | Serverbound payloads for machine and module UI actions. `ModulePacketHandler` provides shared validation and dispatch logic, including typed module-setting updates. |
| `mixin`, `accessor` | Piston hooks and the interface used to carry Machine Framework data through moving-piston block entities. The custom piston path supports only this mod's Machine Framework block entity. |
| `screen` | Machine and module menus, screens, and menu-type registration. |
| `redstone` | Internal redstone circuit model, component state, and render snapshots. These are implementation classes, not a custom-component extension API. |
| `recipe` | Custom recipe types and serializers. |
| `worldgen` | Config-driven structure placement and registration. |
| `datagen` | Generated block states, models, tags, language entries, and recipes. |
| `gametest` | Server-side regression tests and the piston test fixture; see the GameTest registration in `PraeteritumFuturumMod`. |
| `event` | Gameplay event handlers, such as Yool interactions. |
| `loot` | Loot table modifiers, such as the Husk sand drop modifier. |

The central classes to start reading are `MachineFrameworkBlockEntity`, `BaseModuleItem`, `ProcessingModuleItem`, `LogisticsModuleItem`, `EjectionModuleItem`, `BlockManipulatorModuleItem`, `IoModuleItem`, and `RedstoneModuleItem`.

## Block Manipulator Runtime

The Block Manipulator separates module configuration and scheduling from world operations. `BlockManipulatorModuleItem` owns direction modes, selected I/O state, redstone-source exclusions, and pulse state; `BlockManipulatorProcessingEngine` resolves configured routes and delegates placement and breaking to their respective engines. A pulse permits one pass across configured I/O faces, not necessarily one block operation. See the [Block Manipulator engine guide](BLOCK-MANIPULATOR-ENGINE.md) for implementation and testing details, and the [player guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Block-Manipulator) for setup and behavior.

## Grid vs. World Directions

The mod uses two distinct direction systems that must not be confused:

- **`GridDirection`** - navigates the machine's internal 9-column by 3-row grid of slots. It has four values: `UP` (row above), `DOWN` (row below), `LEFT` (slot to the left), `RIGHT` (slot to the right). All direction-button overlays (U/D/L/R), NBT config maps, and adjacent-module detection use `GridDirection`. It lives in `block/GridDirection.java`.

- **`Direction` (Minecraft)** - represents world-facing block directions (`NORTH`, `SOUTH`, `WEST`, `EAST`, `UP`, `DOWN`). Only the IO module uses these, via `RelativeSide`, to determine which real-world block faces interact with the world.

Using `GridDirection` for grid navigation prevents bugs where `Direction.Plane.HORIZONTAL` (which includes `NORTH`/`SOUTH`) is mistakenly used for grid-adjacent slot lookup, since `NORTH`/`SOUTH` are not valid grid directions.

## Slot Mode Cycle Configuration

Each processing module declares its own slot modes via `getSupportedModes()`. A basic example is `{DISABLED, INPUT, OUTPUT}`. Modules can add their own modes. For example, furnace modules define `FUEL`, while the Brewing Module defines `POTION` and `INGREDIENT`. The base `getCycledMode()` method in `ProcessingModuleItem` iterates only over the modes each module supports. The shared `ProcessingMode.Role` is only for common behavior such as input/output counts; module-specific modes use `OTHER` and remain defined by their owning module classes.

Per-mode slot limits are controlled by `getMaxForMode()`, which delegates to `getMaxInputs()` and `getMaxOutputs()` for INPUT and OUTPUT modes. A module overrides `getMaxForMode()` for its own special-mode limits; for example, the furnace modules each limit their FUEL mode to one direction, and Brewing limits INGREDIENT to one direction.

This eliminates the need for each subclass to implement custom cycling logic while keeping special-mode behavior local: modules override `getSupportedModes()` and, when needed, `getMaxForMode()`.

## Adjacent Module Detection

Configurable modules that use direction-based configuration (U/D/L/R buttons) need to know what type of module sits adjacent in each grid direction. `BaseModuleItem` provides shared infrastructure for this:

- **`AdjacentModuleType` enum** - classifies modules into `NONE`, `INVENTORY`, `IO`, `FILTER`, `PROCESSING`, and `LOGISTICS`.
- **`getAdjacentSlotIndex()`** - delegates to `GridDirection.getAdjacentSlotIndex()` to compute the grid slot index adjacent to a given slot, returning -1 for grid borders.
- **`getAdjacentModuleType()`** - returns the `AdjacentModuleType` of the module sitting adjacent in a `GridDirection`.
- **`getAllowedAdjacentModuleTypes()`** - abstract hook subclasses override to declare which adjacent types they care about. For example, processing modules return only `INVENTORY`, while the Ejection Module returns both `INVENTORY` and `IO`.
- **`isAdjacentModuleAllowed()` / `hasAllowedAdjacentModule()`** - check if an adjacent module type is relevant for configuration.
- **`getClickedDirection()` / `isInsideButton()`** - shared UI helpers for direction-button click detection with border awareness. Returns a `GridDirection`.

This prevents users from configuring directions toward irrelevant module types (e.g., a processing module pointing at a Filter module) and provides a consistent pattern for any future configurable module.

## NBT Helpers

`BaseModuleItem` provides three static helpers for reading and writing module CustomData NBT, available to all module types:

- **`getCustomTag(stack, key)`** - reads a sub-compound from the module's CustomData NBT. Returns an empty `CompoundTag` if the key doesn't exist.
- **`modifyCustomData(stack, key, action)`** - modifies a sub-compound in CustomData NBT. Uses direct component replacement (not `CustomData.update()`) so client-side UI updates immediately without waiting for a sync packet.
- **`updateStackSize(stack, hasConfig)`** - sets the item's max stack size to 1 when the module has configuration (like a tool), or removes the component when unconfigured.

These were previously only in `LogisticsModuleItem` but are now in `BaseModuleItem` so all modules (Processing, Logistics, and custom) can use them without duplication.

## Direction Toggle Packet Pattern

When a player clicks a direction button on a module overlay, the client sends a `ServerboundToggleModuleDirectionPacket` carrying a `GridDirection`. The server handler delegates to `BaseModuleItem.toggleDirectionMode()`, which subclasses override to cycle their own modes. This is the same pattern used by `getFaceModes()` for IO-face configuration: the packet handler checks `instanceof BaseModuleItem` and delegates to the subclass.

Any configurable module that extends `BaseModuleItem` and overrides `toggleDirectionMode()` will automatically work with the direction-toggle packet - no packet handler changes needed.

## Module UI Extension Paths

The machine UI supports distinct extension paths for different amounts of module-owned configuration:

- **Base-module overlay:** `BaseModuleItem` provides compact controls on the Machine Framework screen, including the familiar direction buttons, center-slot behavior, and redstone controls. This path is part of the base-class hierarchy; implementing other module interfaces does not require extending it.
- **Module-owned inline panel:** A module implementing `IModulePanelProvider` can provide a larger view hosted inside the machine screen. The framework owns generic panel selection, slot dispatch, and modal boundaries; the module supplies its panel behavior. The Crafter uses this path for its Recipe/Contents view.
- **Dedicated menu and screen:** A module can open its own configuration menu and screen through the menu-provider contracts when its UI should be separate from the machine overview.

These paths are complementary, not interchangeable: the base overlay is the regular compact configuration surface, while a panel adds a larger module-owned view without making the generic screen Crafter-specific. For registration, callback, slot, and synchronization contracts, see the [Module API Guide](MODULE-API-GUIDE.md#15-inline-overlay-system).

### Typed module setting updates

Modules can implement `IModuleSettingProvider` to expose `ModuleSetting<T>` descriptors. The descriptor supplies its namespaced ID, codec, value reader, validator, and writer; the writer remains responsible for the module's existing persistence format. `ModuleSettingContext` gives callbacks the player, machine position, target module slot, and registry access without exposing the concrete block entity. `ServerboundSetModuleSettingPacket` carries a setting ID and encoded value, while `ModulePacketHandler` resolves the installed module and checks interaction distance, machine edit permission, and `IModuleSettingMenu.matchesModuleSettingTarget()` before applying it. Built-in machine, generic config, and text input menus implement this opt-in authorization contract; third-party custom menus can do the same. Malformed values, unknown IDs, and rejected values do not reach the writer. Built-in text input and Processing Module config-item settings use this path; direction/redstone controls and Crafter panel interactions remain specialized actions.

## Direction Config Validation

Modules that use `GridDirection`-based configuration (e.g., pointing to an adjacent Inventory or IO module) can have stale configs if the player rearranges modules. `BaseModuleItem` provides automatic validation to reset invalid configs:

- **`validateDirectionConfig()`** - iterates all grid directions and resets any that are no longer valid. A direction is invalid if the adjacent slot is a grid border or holds a disallowed module type (per `getAllowedAdjacentModuleTypes()`).
- **`isDirectionConfigured()`** - subclass hook that checks if a direction has an active config (e.g., a non-DISABLED mode).
- **`resetDirection()`** - subclass hook for client-side reset (clears the NBT config for a direction).
- **`resetDirectionMode()`** - subclass hook for server-side reset (mirrors the client-side reset on the server).
- **`validateAndSyncDirectionConfig()`** - convenience helper that combines collecting configured directions, validating, and sending `ServerboundResetModuleDirectionPacket` for each reset direction. Subclasses call this at the start of their `handleCustomClick()` handler.

The validation runs on click, so stale configs are cleaned up immediately when the player opens the overlay. `ProcessingModuleItem`, `JukeboxModuleItem`, and `EjectionModuleItem` all use this pattern. For external mod developers, override the three hooks and call `validateAndSyncDirectionConfig()` in your click handler.

### Shift-Click Reverse Mode Cycling

All module direction buttons support shift-click to cycle modes in reverse. `BaseModuleItem` provides the `isShiftHeld()` helper that wraps `Screen.hasShiftDown()` for reliable GUI-context shift detection - all subclasses call this instead of duplicating the `Screen.hasShiftDown()` call. The shift state is sent to the server via the packet (`ServerboundToggleModuleDirectionPacket` and `ServerboundToggleIoFacePacket`), so the server handles the cycling direction. Each mode enum implements the `CyclingMode<T>` interface (`api.module.CyclingMode`), which requires both `next()` and `previous()` methods. The `toggleDirectionMode()` hook receives a `shiftHeld` parameter that subclasses use to choose the cycling direction.

All built-in modules support this: Processing, Jukebox, Ejection, and IO modules. For custom modules, implement `CyclingMode<T>` on your mode enum and use the `shiftHeld` parameter in your `toggleDirectionMode()` override.

## IItemHandlerModule API

IO modules can transfer items to and from any module that implements `IItemHandlerModule` (`api.module.IItemHandlerModule`). This interface exposes `getItemHandlerForSide()`, returning an `IItemHandlerModifiable` that the IO module can pull from and push to.

`BaseModuleItem` implements `IItemHandlerModule` and returns `null` by default. Subclasses that need IO module item transfer - like `JukeboxModuleItem` - override `getItemHandlerForSide()` to return a non-null handler. This enables the IO module to feed items into modules that are not Inventory modules.

For external mod developers: implement `IItemHandlerModule` on your module item class and return a non-null `IItemHandlerModifiable` from `getItemHandlerForSide()` to enable IO module item transfer. No need to extend `BaseModuleItem`.

## Interactable Inventory Slot

By default, modules that implement `IItemHandlerModule` cannot have their inventory slots interacted with by the player in the machine UI - items can only be transferred via IO modules or automation. To allow player interaction, a module must opt in by overriding `hasInteractableInventorySlot()` in `BaseModuleItem` to return `true`.

`MachineFrameworkBlockEntity.hasItemHandlerModule()` checks both the `IItemHandlerModule` interface and the `hasInteractableInventorySlot()` hook. Only if both pass does `ModuleAwareSlotItemHandler` allow the player to pick up and place items in that module's slot.

Override `hasInteractableInventorySlot()` to return `true` for modules that need a player-accessible slot (e.g., Jukebox Module's disc slot). The default is `false` to prevent accidental item manipulation in modules that shouldn't be directly interacted with.

## Module Removal Guard

Modules can prevent themselves from being removed via the wrench/config menu while in an active state. `BaseModuleItem` provides the `mayPickupModule()` hook that defaults to `true`. The `ModuleConfigSlotItemHandler.mayPickup()` method checks both the inventory slot emptiness and this hook - both must pass for the module to be removable.

Override `mayPickupModule()` to return `false` while the module is busy (e.g., playing a song, mid-operation). Example: `JukeboxModuleItem` returns `false` while a song is actively playing (progress > 0 and total > 0), locking the module in place until playback stops or finishes. This prevents data loss and orphaned state when rearranging modules.

## Jukebox Module Runtime

The Jukebox Module (`JukeboxModuleItem`) is a playlist manager that plays music discs with sound and the vanilla song title subtitle. It uses a single disc slot that physically holds the disc item, and a configured IO module to build a playlist from connected external inventories.

- **Disc slot** - the module's inventory slot holds one music disc. Placing a disc starts playback; removing it stops the music and the playlist advances to the next disc. The slot rejects non-music-disc items, acting as if it has a built-in Filter module. The player can interact with this slot via the config overlay's center slot.
- **Configuration** - one direction button points to THE IO module. Clicking that button cycles the mode: DISABLED → QUEUE → SHUFFLE. Changing the mode resets the playlist position to 0.
- **Playlist building** - when autoplay is enabled (QUEUE or SHUFFLE), the module reads the configured IO module's OPEN faces, then builds a single ordered playlist from all connected external inventories. Playlist order: face order (UP → FRONT → BACK → LEFT → RIGHT → DOWN) → slot index (0→1→2...). All slots are included (even empty ones) so the order is stable.
- **Queue mode** - plays discs in strict playlist order, looping back to position 0 when finished.
- **Shuffle mode** - searches the playlist in random order when looking for the next disc, but advances sequentially through the shuffled order. Reshuffles when the playlist loops.
- **Disc lifecycle** - the module extracts the disc from the external chest, holds it in its slot while playing with sound and subtitle via `JukeboxSongPlayer`, then returns it after playback completes. Return priority: (1) original slot, (2) any slot in the same inventory, (3) any slot in any other inventory with an OPEN face. If all inventories are full, the module stays idle with the disc in its slot until space opens or the player removes it.
- **Sound and subtitle** - uses `JukeboxSongPlayer` to play the disc's sound and trigger the colorful song title subtitle, matching vanilla jukebox behavior. Each machine creates its own `JukeboxSongPlayer` instance so multiple machines can play different songs simultaneously.
- **Music disc detection** - uses the `c:music_discs` Common Tags tag and `JukeboxPlayable` data component fallback to detect music discs.
- **Removal guard** - overrides `mayPickupModule()` to return `false` while a song is playing, preventing the module from being removed mid-playback.

## Module Object Storage & Cleanup

Modules sometimes need to persist objects across ticks (e.g., song players, timers, connection state) and clean them up when the machine is destroyed. `MachineFrameworkBlockEntity` provides two generic systems so modules manage their own lifecycle without the block entity knowing about module-specific state.

**Module object storage:** `setModuleObject(slotIndex, object)` stores an arbitrary object keyed by module slot index. `getModuleObject(slotIndex, ObjectType.class)` retrieves it as the requested type and throws `ClassCastException` if the stored object has a different type. The block entity does not interpret these objects; they belong entirely to the module. When the machine is destroyed, all stored objects are cleared.

**Module cleanup:** `registerModuleCleanup(slotIndex, runnable)` registers a cleanup action executed when the machine block is destroyed. `runAllModuleCleanups()` is called from `MachineFrameworkBlock.onRemove()` and executes all registered runnables, then clears both the cleanup map and the module object map. If one cleanup throws, the failure is logged with its module slot and machine position, then remaining cleanup actions still run.

**Example:** The Jukebox Module stores a `JukeboxSongPlayer` instance via `setModuleObject()` so it persists across ticks. This allows the song to be stopped when the disc is removed or the machine is destroyed, and enables the colorful song title subtitle to display correctly.

## Brewing Module Runtime

The Brewing Module (`BrewingModuleItem`) brews potions in-place using Blaze Powder as fuel. It uses 3 potion slots and 1 ingredient slot, with potions transforming in their input slots (no output slots needed).

- **Fuel detection regardless of config** - Blaze Powder is auto-detected from the ingredient slot and consumed as fuel even if no potion slots are configured. This allows the module to fuel up with minimal setup (only ingredient slot needed). The fuel check runs before the "need 3 potion slots" validation, so the module can load fuel independently of brewing operations.
- **Blaze Powder dual purpose** - when fuel is depleted, Blaze Powder in the ingredient slot is consumed as fuel (20 batches per powder). When fuel is already active, Blaze Powder is treated as a brewing ingredient (for Strength potions). This allows Blaze Powder to serve both roles without conflict.
- **In-place brewing** - potions transform in their input slots, so no output slots are needed. This fits within the 4-adjacent-slot limit (3 potions + 1 ingredient).
- **Batch brewing** - all 3 potions brew simultaneously in one batch. The ingredient is consumed once per batch, and fuel decrements by 1 per batch.
- **Progress tracking** - uses module data channels: Channel 0 = fuel time remaining, Channel 1 = total fuel time, Channel 2 = brew progress, Channel 3 = total brew time.

## Ejection Module Runtime

The Ejection Module (`EjectionModuleItem`) combines enabled adjacent I/O routes with `OUTPUT` or `OPEN` faces and processes overlapping world directions only once. Its redstone controls and source exclusions are independent from operational routes. See the [Ejection Module developer guide](EJECTION-MODULE.md) for route, filter, returned-item, redstone, and test details, and the [player Modules guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Modules) for setup.

## Overlay Model Loader

The IO face overlays on the Machine Framework are rendered using `OverlayModelLoader`, a custom `IModelLoader` that bakes the overlay textures (`input`, `output`, `open`, `up`, `down`, `front`, `back`, `left`, `right`) as `BakedModel` objects. This replaced the old vertex-based rendering in `MachineFrameworkRenderer` that manually constructed `VertexConsumer` calls with HSB colors.

**How it works:** `OverlayModelLoader` listens for the model event bus registration, providing a custom deserializer that reads overlay model JSON files. Each overlay model is baked into a `BakedModel` that can be rendered on any block face. `MachineFrameworkRenderer.renderIOOverlays()` iterates through the six block faces, looks up the appropriate baked model for the IO mode, and renders it using `OverlayModelLoader.renderOverlayOnFace()`.

**Benefits:** The model-based approach is simpler to maintain, more accurate in positioning, and allows overlay textures to be edited like normal block models without touching rendering code.

## Module Packet Handler

`ModulePacketHandler` is a shared utility class in the `network` package that centralizes common validation and mutation steps used by many serverbound module packets. Packet flows that edit active menus or inline panels have additional menu-target checks and do not all use the same path.

**How it works:** The `ModulePacketHandler.handleAtBlock(...)` overloads check the interaction range, resolve the machine block entity and module slot, and enforce machine configuration permission. Overloads can also validate the module item or an additional machine condition, and provide the validated machine to the mutation callback when needed. After a successful mutation, the helper writes the module stack back and marks the machine changed. Menu- and panel-specific packets retain their own active-menu and target validation.

## Redstone Module Runtime

The Redstone Module (`RedstoneModuleItem`) owns a 54-slot component inventory and a 9-by-6 circuit model implemented in the internal `redstone` package. `RedstoneModuleItem` settles adjacent circuits together and bridges their edges to directly adjacent I/O faces; the model is intentionally bounded and does not reproduce vanilla's full block-update graph. Its component set is enum-based and has no third-party registration hook. For component behavior, timing, I/O bridging, and configuration details, see [REDSTONE-MODULE.md](REDSTONE-MODULE.md).

## IO Transfer Runtime

`MachineFrameworkBlockEntity` performs world-facing IO transfers through `pullItemsFromSide(...)` and `pushItemsToSide(...)`. Both methods use the same adjacent-inventory resolver, so input and output faces apply identical target discovery rules.

- The resolver requests `Capabilities.ItemHandler.BLOCK` at the adjacent block position first. If that capability is available, it is used even when an entity inventory is also present.
- If no block item handler is available, it searches alive entities in the adjacent block's 1-by-1-by-1 area and requests `Capabilities.ItemHandler.ENTITY_AUTOMATION` using the access direction toward the machine.
- If multiple entities expose an automation item handler, one is selected randomly. This provides hopper-like access to entities such as chest and hopper minecarts without adding chunk loading.

## Crafter Module Runtime and UI

`CrafterModuleItem` is a `ProcessingModuleItem` with a module-owned ten-slot item handler: nine real ingredient cells and one result buffer. The handler is cached and persisted through the module stack, while a separate nine-slot configuration stores the ghost recipe filters.

- The existing processing-module direction overlay remains responsible for adjacent Inventory Module connections. `INPUT` links are sources for matching recipe items; each eligible item is distributed among its matching recipe cells. Items that match no configured cell remain in their source inventory.
- Each recipe cell accepts one configured item stack as its filter. The recipe is matched through the Minecraft crafting recipe manager using a 3×3 `CraftingInput`; the module does not implement its own shaped or shapeless recipe matcher.
- The server only consumes one item from each occupied recipe cell after confirming that the result fits in the result buffer and that every crafting remainder can be retained in its original cell or an `OUTPUT` inventory. If either condition fails, ingredients remain untouched.
- The module pushes the buffered result to connected `OUTPUT` Inventory Modules. The result remains in its module-owned buffer until an output accepts it or a player removes it in Contents mode.
- The Crafter supports `IGNORE`, `HIGH`, `LOW`, and rising-edge `PULSE` redstone control. In pulse mode it runs one processing pass on a low-to-high transition; channel 5 tracks the current signal level so a held-high signal cannot retrigger it.
- Clicking the center `#` action opens the Crafter-provided `ModulePanel` over the `MachineInfoScreen` module overlay. Recipe mode edits ghost filters and previews the matching result; Contents mode exposes the real ingredient grid and result buffer. Its X action closes the panel and returns to the Crafter's direction overlay.
- The generic module-panel state packet validates the open machine menu, machine position, selected panel provider, and allowed transient state. The Crafter's recipe-filter packet separately validates configuration permission before changing recipe data; its provider registers the real inventory slots and uses standard menu synchronization.

## Machine and Module Runtime

`MachineFrameworkBlockEntity` owns three related pieces of state:

- A 27-slot module grid (`GRID_SIZE`), arranged as three rows by nine columns.
- A 27-slot internal item inventory, with module-aware constraints.
- Six integer data channels for each module slot (`NUM_CHANNELS`). Modules use these channels for small per-slot runtime values such as progress and mode state.

Each server tick processes installed modules through the public `IModuleTickHandler` and `IModuleIoHandler` contracts. On due transfer ticks, all IO input callbacks run first. The machine then visits modules in grid order: `shouldParticipateInModuleTick()` gates participation, `tickModuleInput()` runs before redstone gating, and `tickModule()` runs only when `isRedstoneControlSatisfied()` allows it. Redstone circuit modules opt out of per-module ticks and are settled together after module processing. Due IO output callbacks run after processing and circuit evaluation. The normal block-entity ticker only runs when Minecraft ticks the machine's own chunk. IO additionally checks that the adjacent target chunk is inside the block-ticking area before requesting its item capability. The mod does not add chunk loading.

Machine state is serialized by `saveAdditional` and restored by `loadAdditional`. The saved data includes modules, internal inventory, module channels, owner UUID, and public/private access state. The block entity exposes its item handler through NeoForge's item-handler capability.

### Private-machine access (work in progress)

The public/private flag currently locks configuration, not normal machine use. On a private machine, only its owner or a server operator can change configuration, install/remove modules, or toggle the access flag. Creative mode alone does not grant an override. Visitors may open the UI and insert or extract items through operational storage and processing slots, but Redstone component grids, Filter rules, module placement, and non-slot settings remain protected. Processing and configured world-facing I/O continue while the machine is private. Yool pickup and Blueprint restrictions remain separate, and the Block Manipulator still will not collect private machines. The privacy feature is still being developed, and its interaction rules may evolve; feedback is welcome.

## Menus and Network Updates

The machine configuration menu edits the module grid and can host module-provided inline panels through `IModulePanelProvider` and `ModulePanel`. Module-specific configuration can also use the generic module menu or a module-provided menu/screen. Client UI actions send serverbound payloads registered in `PraeteritumFuturumMod`; packet handlers validate the player, target, and private-machine permission before applying changes. Machine menus allow visitors to use operational item slots, while module-grid actions and generic module configuration slots remain protected. Block-entity state is synchronized back to clients through block-entity update data, while both machine menus synchronize the access flag and lock-button permission for already-open screens.

**Shared packet handling:** Many module mutation packets use `ModulePacketHandler.handleAtBlock()` for common range, machine, permission, and mutation handling. Packets that edit active menus or inline panels also perform their own menu-target validation; see the [Module Packet Handler](#module-packet-handler) section.

**Redstone circuit sync:** The Redstone Module uses `ClientboundRedstoneCircuitStatePacket` (server to client) to send the evaluated circuit state with machine and module identity, and `ServerboundRedstoneConfigPacket` (client to server) for validated component configuration actions in Config Mode.

Keep client-only classes and APIs in the client entry point or client packages so dedicated servers do not load client classes.

## Useful Source Locations

- Registrations: `block/ModBlocks.java`, `block/entity/ModBlockEntities.java`, `item/ModItems.java`, `screen/ModMenuTypes.java`, and `recipe/ModRecipeSerializers.java`.
- Machine state and tick flow: `block/entity/MachineFrameworkBlockEntity.java`.
- Module contracts and examples: `api/module/` and `item/custom/`.
- Network payload registration: `PraeteritumFuturumMod.java`; payload implementations are in `network/`. Shared handling: `network/ModulePacketHandler.java`.
- Client rendering: `client/MachineFrameworkRenderer.java` and `client/OverlayModelLoader.java`.
- Redstone circuit system: `redstone/RedstoneCircuit.java`, `redstone/RedstoneComponent.java`, `item/custom/RedstoneModuleItem.java`.
- Block Manipulator: `item/custom/BlockManipulatorModuleItem.java` and `blockmanipulator/`; see [BLOCK-MANIPULATOR-ENGINE.md](BLOCK-MANIPULATOR-ENGINE.md).
- Piston integration: `mixin/PistonBaseBlockMixin.java`, `mixin/PistonBlockEntityMixin.java`, and `accessor/PistonBlockEntityPatch.java`; see [PISTON_TROUBLESHOOTING.md](PISTON_TROUBLESHOOTING.md) and [PISTON_TEST_SCENARIOS.md](PISTON_TEST_SCENARIOS.md).
- GameTests: `gametest/` sources and `PraeteritumFuturumMod.java` registrations.
- Config defaults and limits: `Config.java`.