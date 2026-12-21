# Block Manipulator Module - Engine Architecture

[Documentation index](README.md) | [Architecture overview](ARCHITECTURE.md)

This guide documents the internal architecture of the Block Manipulator Module, which places and breaks blocks in the world on behalf of a Machine Framework. It explains the module item's configuration and scheduling, processing coordination, placement and breaking algorithms, compatibility boundary, and how to extend the module with new block types. Player setup instructions are in the [Block Manipulator wiki guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Block-Manipulator).

## Why Five Classes?

The Block Manipulator was originally a single 3,000+ line class. Its active behavior is now separated into five focused classes:

| Class | Responsibility |
|---|---|
| `BlockManipulatorModuleItem` | Item behavior: UI, NBT config, redstone control, and tick cadence |
| `BlockManipulatorProcessingEngine` | Runtime coordination: IO/Inventory discovery and action dispatch |
| `BlockManipulatorPlacementEngine` | Placement dispatch, smart orientation, and shared placement helpers |
| `BlockManipulatorScaffoldingPlacementEngine` | Scaffolding-specific stacking, extension, and support calculations |
| `BlockManipulatorBreakingEngine` | Breaking: drops, block entity data handling, and related-block removal |

The module item owns its configuration and decides when a processing pass is eligible. The processing engine finds adjacent modules and dispatches operations. The placement engines and breaking engine handle world changes.

## Class Responsibilities

### `BlockManipulatorModuleItem` - Module Item

The main module item class. It handles:

- **UI rendering**: overlay buttons (U/D/L/R/X), mode cycling, click handling
- **NBT serialization**: saving and loading `ManipulatorMode` per direction
- **Redstone and tick cadence**: deciding whether a processing pass is eligible
- **Tooltip**: showing whether the module is configured

The `processModule()` hook applies the configured tick rate and passes eligible work to `BlockManipulatorProcessingEngine`.

### `BlockManipulatorProcessingEngine` - Runtime Coordination

Finds adjacent IO and Inventory modules, matches configured inventory modes to IO faces, consumes a queued pulse when a pass can run, and dispatches operations to the placement or breaking engine. The basic Filter Module applies item-type whitelist/blacklist rules to these actions: placement skips disallowed source stacks, while breaking checks the target block's item type before changing the world and routes drops only to allowed BREAK inventories. Filters adjacent to the Block Manipulator apply to every action it performs; filters adjacent to the selected IO Module apply to every route through that IO; filters adjacent to an inventory module apply to that inventory route. All linked filters must allow an item for the operation or route to proceed. Item components and block-entity data are not considered by the basic filter. A pulse authorizes one pass, not a guaranteed successful operation: once the IO and at least one adjacent Inventory Module are available, the pulse is consumed even if no configured face can act, a placement source is empty, or a target is blocked. Missing IO or adjacent Inventory Modules leave the pulse queued. For an IO face set to `OPEN`, placement runs before breaking; if placement succeeds into an empty target, that newly placed block can be the block broken immediately afterward.

### `BlockManipulatorPlacementEngine` - Placement

Most block placement logic lives here. The entry point is `placeBlockFromSlot()`, which:

1. Extracts block state and block entity NBT from the stored item
2. Merges CONTAINER data component (vanilla 1.21+ inventory storage) into block entity NBT
3. Dispatches to the appropriate special-case handler based on block type
4. Falls back to `trySmartPlacement()` for generic blocks
5. As a last resort, attempts placement with the stored state if floating blocks are allowed

The source item is only consumed after successful placement. A failed placement leaves the item in its configured inventory.

The placement engine contains:

- **Block-specific handlers** for block types that need custom logic; scaffolding is delegated to `BlockManipulatorScaffoldingPlacementEngine`
- **`trySmartPlacement()`** — the generic placement algorithm with orientation logic
- **`createPlacementState()`** — creates a `BlockState` with correct properties for a given facing
- **`getWallVariant()`** — maps floor/ceiling blocks to wall-mounted equivalents
- **Utility methods**: `canBlockSurvive()`, `isPositionValidForPlacement()`, `getWallPlacementDirections()`

### `BlockManipulatorBreakingEngine` - Breaking

All block breaking logic lives here. The entry point is `breakBlockInSlot()`, which:

1. Gets the block's loot using a Silk Touch tool, except for explicit pickup exceptions
2. Preserves Machine Framework data, shulker contents, and spawner data where required
3. Inserts each loot stack into the configured inventory slot and drops any overflow
4. Removes related blocks such as the other half of a door or bed
5. Counts a kelp column as one stack with the corresponding item count

## Placement Algorithm

### Dispatch Order

`placeBlockFromSlot()` checks block types in this order:

1. **Scaffolding** — stacks vertically or extends horizontally; if its special placement fails, it may continue to generic placement.
2. **Double-height blocks** (doors, tall plants, end rods, and blocks with `DOUBLE_BLOCK_HALF`) — checks support and space, then places both halves; failure is terminal.
3. **Beds** — places head and foot parts with the required facing; failure is terminal.
4. **Candles, sea pickles, snow layers, and pink petals** — stack on compatible blocks at the target; failure is terminal.
5. **Pointed dripstone** — extends chains or starts a new formation; failure is terminal.
6. **Turtle eggs** — adds eggs to a compatible existing egg block or places a new block; failure is terminal.
7. **Amethyst buds and clusters** — tries attachment directions, with the machine-facing side last; failure is terminal.
8. **Glow lichen and vines** — tries valid attachment directions but never the machine-facing side; failure is terminal.
9. **Bell** — prefers floor attachment, then a ceiling only when no floor exists, then the opposite wall only when neither floor nor ceiling exists; failure is terminal.
10. **Sculk vein** — tries valid attachment directions but never the machine-facing side; failure is terminal.
11. **Kelp** — climbs water columns and can stack on existing kelp; failure is terminal.
12. **Generic smart placement** — orientation-based placement for other blocks.
13. **Floating-block fallback** — only after generic smart placement fails, and only if the config allows it.

### Placement Compatibility Boundary

The special-case handlers cover known block behaviors that need explicit placement logic; they are not an exhaustive catalog of vanilla or modded blocks. Generic smart placement constructs a state using common block-state properties and checks whether the block can survive at the target. It does not reproduce every player-facing block-item placement interaction or arbitrary custom placement logic, so a block may fail or behave differently from manual placement.

Treat the dispatch list as the current supported coverage, not a compatibility guarantee. When an unexpected case is reported, record the block name or registry ID, expected and actual results, and a reproducible machine setup. Before adding a handler, verify the block's intended placement behavior and add a focused GameTest for the reported case, including relevant failure conditions such as blocked space or missing support.

### Smart Placement (`trySmartPlacement`)

For blocks not handled by a special-case method, `trySmartPlacement()` categorizes the block and tries orientations in priority order:

| Block category | Placement order |
|---|---|
| Wall-only (ladders, wall signs, tripwire hooks) | Opposite wall → side walls (never the machine) |
| Face-attached (buttons, levers) | Opposite wall → side walls → floor → ceiling |
| Floor/ceiling (torches, lanterns, trapdoors) | Floor (DOWN) → ceiling (UP) |
| Wall-variant blocks (torches, signs, banners, skulls) | Wall variant first, then floor/ceiling |
| Regular blocks (logs, chains, dispensers) | World direction |

The machine's own wall is **never** used as a placement surface — blocks are always placed facing away from the machine.

### State Creation (`createPlacementState`)

Creates a `BlockState` with the correct properties for a given facing direction:

- Restores from stored NBT if present (preserving saved block state)
- Applies `HORIZONTAL_FACING`, `FACING`, `ATTACH_FACE`, `AXIS`, `HANGING`
- Special handling for stairs (HALF), trapdoors (HALF + FACING), slabs (TYPE)
- Applies `WATERLOGGED` based on current fluid state
- Machine Framework items keep only their block-entity data; placement faces the horizontal output direction, or the placer machine's facing for vertical output

## Breaking Algorithm

### Block Type Handling

| Block type | Behavior |
|---|---|
| Bedrock, barrier, portal blocks, portal frames | Skipped |
| Redstone components | Skipped; these are handled by the Redstone Module |
| Moving piston blocks and piston heads | Skipped; these are transient parts of a piston move and may carry machine data |
| Private Machine Framework | Skipped; private machines cannot be collected by a Block Manipulator |
| Other blocks | Uses the block's Silk Touch loot-table result |
| Kelp | Breaks the column and stores the number of kelp segments |
| Machine Framework | Preserves machine data via `BLOCK_ENTITY_DATA`; placement orientation comes from the placing machine |
| Shulker boxes | Preserves contents via the `CONTAINER` component |
| Beehives and bee nests | Uses Silk Touch loot so the bee data is retained by vanilla loot behavior |
| Spawners and trial spawners | Explicitly collectible; block entity data is saved to the item |
| Budding amethyst | Explicit pickup exception despite its vanilla no-drop loot |
| Double-height blocks | Removes both halves |
| Beds | Removes both head and foot parts |

Collected spawner and trial-spawner items retain their block-entity data and can be placed by Survival players. `SpawnerBlockEntityMixin` only relaxes the operator-only item-data check for those two block-entity types; it does not change item-data permissions for other blocks.

### NBT Preservation

For Machine Framework blocks, the breaking engine:
1. Saves all machine framework data (modules, inventory, config) with `saveToItem`, matching Yool pickup's `BLOCK_ENTITY_DATA`
2. Does not preserve the old block facing; the placing machine determines the new orientation
3. Clears the machine's inventory to prevent duplicate drops

## Adding Support for a New Block Type

### Step 1: Identify the Block's Placement Rules

Determine how the block behaves in vanilla:
- Does it stack on itself? (candles, snow, sea pickles)
- Does it need a specific attachment surface? (amethyst, glow lichen, vines)
- Is it a multi-block structure? (doors, beds, kelp)
- Does it have special state properties? (dripstone thickness, bell attachment)

### Step 2: Add a Dispatch Check

In `BlockManipulatorPlacementEngine.placeBlockFromSlot()`, add a new `instanceof` check in the dispatch chain:

```java
// New block type: special case — brief description
if (block instanceof NewBlockType) {
    if (tryPlaceNewBlockType(level, targetPos, block, blockStateNbt, blockEntityNbt,
            itemHandler, invSlot, worldDirection, attachDirection)) {
        return;
    }
    // If placement fails, reject entirely (or fall through to smart placement)
    return;
}
```

Place the check in the correct position in the dispatch order — before the generic `trySmartPlacement()` fallback.

### Step 3: Implement the `tryPlaceX` Method

Create a new private static method following the existing pattern:

```java
/**
 * Brief description of what this method does and any special rules.
 */
private static boolean tryPlaceNewBlockType(
        Level level,
        BlockPos targetPos,
        Block block,
        CompoundTag blockStateNbt,
        CompoundTag blockEntityNbt,
        ItemStackHandler itemHandler,
        int invSlot,
        Direction worldDirection,
        Direction attachDirection
) {
    // 1. Check if target position is valid
    if (!isPositionValidForPlacement(level, targetPos, block)) {
        return false;
    }

    // 2. Build placement logic (try directions, check survival, etc.)
    // ...

    // 3. Place the block and consume from inventory
    if (placeBlockAt(level, targetPos, placeState, blockEntityNbt,
            itemHandler, invSlot, block, worldDirection)) {
        return true;
    }

    return false;
}
```

### Step 4: Handle Breaking (if needed)

Breaking normally follows that block's Silk Touch loot table. Add a special case to `BlockManipulatorBreakingEngine.breakBlockInSlot()` only when the module intentionally needs behavior beyond those drops, such as a pickup exception or custom block-entity data preservation.

### Step 5: Document the New Block Type

Update this document's dispatch order table and block type handling table to include the new block type.

## Future Improvements

### Strategy Pattern (Option B)

The current dispatch chain in `placeBlockFromSlot()` works well but grows linearly with each new block type. A future refactoring could replace the `if (block instanceof X)` chain with a registry of placement strategies:

```java
public interface BlockPlacementStrategy {
    boolean accepts(Block block);
    boolean tryPlace(Level level, BlockPos pos, Block block,
                     CompoundTag blockStateNbt, CompoundTag blockEntityNbt,
                     ItemStackHandler itemHandler, int invSlot,
                     Direction worldDirection, Direction attachDirection,
                     Direction machineFacing);
}
```

Each strategy would be registered at mod load, making it trivial for other mods to add placement support without modifying the core engine. This is the pattern used by mods like Applied Energistics 2 and Create.

### Progress Tracking for Breaking

Currently, block breaking is instant (no progress tracking). Adding progress tracking would make the module more realistic and allow breaking of blocks that require tools or have high hardness.

### Block Entity Data for Vanilla Blocks

Vanilla Silk Touch loot determines which block data is retained in ordinary drops. The Block Manipulator adds explicit preservation for Machine Framework blocks, shulker boxes, spawners, and trial spawners; other block entities are not copied generically. The spawner item data is accepted during ordinary Survival placement by a targeted mixin for the two spawner block-entity classes.

## Related Files

- `BlockManipulatorModuleItem.java` — Orchestrator class
- `BlockManipulatorPlacementEngine.java` — Placement engine
- `BlockManipulatorScaffoldingPlacementEngine.java` — Scaffolding placement helper engine
- `BlockManipulatorBreakingEngine.java` — Breaking engine
- `IoModuleItem.java` — IO module configuration
- `InventoryModuleItem.java` — Inventory module configuration
- `Config.java` — Tick rate and floating block config
