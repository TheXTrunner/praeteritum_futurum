# Ejection Module Developer Guide

[Documentation index](README.md) | [Architecture guide](ARCHITECTURE.md) | [Module API guide](MODULE-API-GUIDE.md)

This guide describes the built-in Ejection Module implementation and its current behavior. It is an implementation reference, not a stable third-party API contract. The module is implemented in [`EjectionModuleItem`](../src/main/java/com/thextrunner/praeteritum_futurum/item/custom/EjectionModuleItem.java); relevant regression coverage is in [`EjectionModuleGameTests`](../src/main/java/com/thextrunner/praeteritum_futurum/gametest/modules/EjectionModuleGameTests.java).

## Responsibilities and state

`EjectionModuleItem` owns its adjacent-module modes, overlay controls, route discovery, redstone policy, and server-side ejection operations. It extends `LogisticsModuleItem` and uses shared behavior from `BaseModuleItem`, especially redstone signal aggregation and selectable signal sources. `FilterModuleItem` supplies the common linked-filter check, while `MachineFrameworkBlockEntity` owns the module grid, internal inventory, and module tick order.

Configuration, pending pulse state, and the persistent catch buffer are stored in the installed module stack's custom data, so they move with the module. The internal machine inventory holds the actual source and catch item stacks, one slot per adjacent Inventory Module. When a CATCH route exists, the block entity provides a runtime handler for the module's separate 27-slot return buffer; that buffer is serialized on the Ejection Module stack and is intentionally omitted from Blueprint copies.

The current custom-data groups in `EjectionModuleItem` are `EjectionModes` for Inventory Module behavior, `EjectionModesIo` for I/O route enablement, `EjectionRedstonePulse` for the remembered signal level and pending pulse count, and `EjectionCatchBuffer` for queued returns. Redstone source exclusions use the shared `BaseModuleItem` setting. These names are implementation details and may change.

## Neighbor configuration

The overlay configures only cardinally adjacent positions in the machine's tier-dependent module grid: the Machine Framework uses 3-by-9, and the Advanced Framework uses 6-by-9. The same direction button has different settings depending on the neighbor:

| Adjacent module | Setting | Runtime role |
|---|---|---|
| Inventory Module | `DISABLED`, `DISPENSE`, `DROP`, or `CATCH` | Supplies items to eject, or receives eligible returned items |
| I/O Module | `DISABLED` or `ENABLED` | Supplies world-facing ejection directions and its own face settings |

Normal clicks cycle forward; shift-click cycles backward. `DISPENSE` and `DROP` are each capped at three configured source slots, and `CATCH` is capped at one. These are per-mode caps, not extra grid positions: the module can have at most four cardinal neighbors in total.

An enabled I/O link is an operational route only when that I/O Module has at least one `OUTPUT` or `OPEN` world face. Ejection ignores its `INPUT` and `DISABLED` faces. An input-only I/O Module can still provide redstone control if selected as a signal source; that control role does not enable item ejection through the I/O Module.

## Server tick and route resolution

The machine invokes module callbacks as part of its server-side tick. `EjectionModuleItem.tickModule(...)` additionally returns on client levels and runs only at the configured I/O transfer cadence (`Config.getIoTransferTickRate()`). Its processing is:

1. Find every adjacent I/O Module whose Ejection link is enabled and which has an `OUTPUT` or `OPEN` face.
2. Find adjacent Inventory Modules and resolve the configured `DISPENSE`, `DROP`, and optional `CATCH` slots.
3. If pulse control is active, consume a pending pulse only after at least one eligible I/O route and one adjacent Inventory Module have been found.
4. Convert each eligible I/O face from its relative side to a world direction using the Machine Framework's facing.
5. For each unique world direction, attempt the configured `DISPENSE` and `DROP` source slots, applying linked filters before each attempt.

All enabled I/O routes participate; there is no single selected operational I/O provider. If multiple routes point to the same world direction, that direction is processed once, not once per route. The first matching route found for a shared direction supplies the I/O slot used by linked-filter checks for that pass. Separate, non-overlapping routes each run.

Each source is considered for each unique eligible world direction. Consequently, multiple output directions can perform multiple ejection attempts during one transfer pass; `DROP` removes one item from a source for each successful attempt. `DISPENSE` delegates to the registered behavior for the item, so consumption and effects follow that behavior rather than a universal one-item rule.

## Filters

`FilterModuleItem.isItemBlockedByFilters(...)` checks Filter Modules adjacent to each linked module slot passed by the caller. For an outgoing source attempt, Ejection checks filters adjacent to the Ejection Module, the specific I/O route, and the source Inventory Module. For catch insertion, it checks those same route links with the catch Inventory Module as the source endpoint. A filter rejecting an item prevents that transfer; all linked filters must allow it.

The shared filter test compares item identity, not stack components or item tags. Whitelists require a listed item; blacklists reject listed items. This filter behavior is shared infrastructure, not an Ejection-specific matching rule.

## `DISPENSE`, `DROP`, and `CATCH`

### `DISPENSE`

For most items, the module invokes the item's registered vanilla dispenser behavior using a temporary dispenser source facing the resolved world direction. It does not reimplement those behaviors. Items without a registered behavior, or whose behavior is `NOOP`, fall back to the module's `DROP` operation.

Behavior lookup currently uses reflection to find the behavior map among `DispenserBlock`'s declared fields. This is a version-sensitive implementation boundary. When changing Minecraft or NeoForge versions, verify the target-version source and rerun the dispenser GameTests; a reflective lookup failure is logged and can prevent the action from completing.

Buckets, bowls, and suspicious-stew-effect items have explicit entity-interaction handling before the dispenser-behavior lookup:

- A bucket can interact with a live cow (including a Mooshroom) or goat in the adjacent target block. A successful interaction consumes an empty bucket and produces a milk bucket.
- A bowl can interact with an adult Mooshroom in the adjacent target block. The vanilla interaction can produce mushroom stew or suspicious stew; the resulting stack and its components are preserved.
- An item with a suspicious-stew effect can interact with an adult brown Mooshroom in the adjacent target block. It is consumed only when the Mooshroom accepts the interaction, setting up the effect for the next bowl interaction.
- Other targets or unsuccessful interactions fall through to the regular dispenser behavior lookup.

When a catch slot is configured, the module snapshots nearby item entities before invoking the behavior, then considers only newly created item entities for catch insertion. Existing nearby drops are not swept up. Eligible items that do not fit in the catch slot are stored in the Ejection Module's persistent 27-slot buffer; filter-rejected items and overflow that cannot fit in that buffer remain as world entities.

Returned buckets follow one of two paths, depending on how the dispenser behavior produces them:

- If the behavior transforms the source item, such as using a water bucket to place water and return an empty bucket, that returned item goes to the configured `CATCH` slot and persistent buffer when present, applying linked filters. Without a `CATCH` route, it stays in the source inventory slot.
- If the behavior creates a container remainder in another temporary dispenser slot, such as an empty bucket picking up water and producing a water bucket, the remainder goes to `CATCH` and its buffer when configured. Without a `CATCH` route, it is inserted into available machine inventory slots; any remainder that still cannot be stored is dispensed using the default item-drop behavior.

### `DROP`

`DROP` normally splits one item from the source stack and spawns it at the Machine Framework's face in the resolved direction. If a catch slot exists and linked filters allow the item and space is available, the item is inserted directly into that slot instead. If catch insertion rejects the item or cannot fit it, the item is spawned in the world rather than being retained in the source.

### `CATCH`

`CATCH` marks one adjacent Inventory Module as the destination for eligible returned products. It is not an ejection source. Catch insertion requires compatible item and components and passing linked filters. Items that fit enter the destination immediately; eligible remainders are held in a persistent 27-slot buffer and retried at later transfer intervals. While draining a nonempty buffer, the module skips new ejection work for that interval. Items rejected by filters or left over after the buffer fills stay in the world; the module does not delete overflow. `DROP` attempts direct insertion into the catch slot, but a rejected or non-fitting `DROP` item is spawned in the world rather than put in this buffer.

## Redstone control and source selection

The Ejection Module supports `IGNORE` (default), `HIGH`, `LOW`, and `PULSE`. `HIGH` permits repeated ejection passes while the signal is present; `LOW` permits them while it is absent. `PULSE` queues one pass on each low-to-high transition, and a held-high signal does not repeat. The shared `RedstonePulseTracker` stores pending pulses on the module stack and caps the queue at 64. Its first signal observation initializes the remembered level without creating a pulse.

Pulse detection and ejection cadence are distinct: edges can queue between transfer passes, and a queued pulse is consumed by a later eligible pass. A pass cannot consume the pulse if it returns before route and adjacent-inventory discovery succeeds. Redstone control gates the whole Ejection Module pass, not an individual I/O route or source slot.

By default, the module uses the usual machine redstone input plus adjacent Redstone Module outputs. The red badge on an adjacent I/O or Redstone Module toggles that neighbor as a control source; it does not change the I/O route mode. With no saved exclusions, the unfiltered default signal lookup remains active. Once exclusions are saved, only enabled adjacent I/O and Redstone Module sources are included. The selected sources' signal strengths are combined by taking the strongest value. See [REDSTONE-MODULE.md](REDSTONE-MODULE.md) for the broader signal model.

A boundary Observer can watch whether the persistent catch buffer is empty or occupied. It pulses when eligible returned items first enter the backlog and when the backlog drains completely; adding or removing items while the backlog stays occupied does not produce extra pulses. Use a Comparator for the analog fullness of linked source inventories; the Ejection Observer state is specifically about queued catch returns.

## Indicators and tests

`EjectionModuleItem.getModuleFlowIndicators(...)` provides the connection indicators. Enabled operational I/O routes are shown separately from item-flow arrows for `DISPENSE`, `DROP`, and a configured `CATCH` slot. The generic machine UI renders these module-provided indicators; keep route eligibility consistent between the indicator provider and `findAdjacentIoRoutes(...)` when changing routing rules.

[`EjectionModuleGameTests`](../src/main/java/com/thextrunner/praeteritum_futurum/gametest/modules/EjectionModuleGameTests.java) covers mode defaults and cycling, redstone-source independence, separate control and output I/O modules, combined and overlapping routes, pulse edges and held signals, drop location, bucket remainders, cow/goat milking, Mooshroom flower feeding and stew collection including suspicious-stew effects, buffered catch retries, and source/route/catch filters. [`RedstoneModuleObserverGameTests`](../src/main/java/com/thextrunner/praeteritum_futurum/gametest/modules/redstone/RedstoneModuleObserverGameTests.java) covers boundary Observer queue transitions for Ejection and Grinder. Extend these tests when changing route precedence, item ownership, filtering, pulse consumption, or Observer state.

For machine-wide tick ordering and inventory ownership, see [ARCHITECTURE.md](ARCHITECTURE.md#machine-and-module-runtime). For the player-facing setup flow, see the [Modules wiki](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Modules).