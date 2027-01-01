# Fishing Module

![fishing.png](images/fishing.png)

The Fishing Module uses a stored fishing rod and a machine-side fishing engine to generate catches from the vanilla fishing loot table. It routes catches through linked Machine Framework inventories. While active, a decorative bobber bobs over the selected water, connected to the machine center by a gently sagging tether. Bubbles, splash particles, and fishing sounds provide feedback but do not control fishing or generate catches.

## Set Up

1. Install the Fishing Module in the Machine Framework.
2. Open the inline configuration popup and place a fishing rod in its center slot, or link one neighboring Inventory Module as `INPUT`. The rod is hidden on the ordinary module button and can be manually inserted or retrieved only through the popup's center slot. The module stores one rod at a time, including its components and remaining durability.
3. Link one or two neighboring Inventory Modules as `OUTPUT` for catches. Optionally, link a Tank Module as `OUTPUT` to store fishing experience and a separate Tank Module as `INPUT` to supply XP for Mending repairs.
4. Place the machine within 8 blocks horizontally and 2 blocks vertically of source water. The module prefers the nearest eligible source-water block whose surrounding pool passes the open-water condition, and falls back to the nearest eligible source if none do. It rechecks its target every 5 seconds, so a module using a cramped fallback can move to an open pool that becomes available nearby. Active Fishing Modules in the same machine claim different source-water blocks; this limit does not apply between machines, so separate machines may use the same target block. Each bobber follows its module's target, and a module waits if no distinct target is available within its machine.

Hover over a Fishing Module in the machine overview to see whether its selected water passes the open-water check. `Open water: Yes` means treasure entries can be selected; `Open water: No` means fishing can continue, but treasure entries are unavailable. This reports the fishing open-water condition, not simply the water's physical depth. If no target is active, the tooltip reports that no target water is selected.

![fishing-module.png](images/fishing-module.png)

The module makes catches every 5 to 30 seconds; each Lure level reduces the wait by 5 seconds (100 ticks), down to the module's 5-second minimum. Luck of the Sea and other rod components are used when evaluating the vanilla fishing loot table. Each catch damages the rod using vanilla durability rules. A damaged rod with Mending uses experience from the configured Tank `INPUT` bank to repair itself at the vanilla rate of two durability per XP point, consuming 20 mB per point; it does not drain fluid when the rod is undamaged or the bank has less than 20 mB available. The configured Tank `OUTPUT` link receives catch experience; without room in that Tank, experience appears as world orbs at the machine.

The open-water check uses a 5×5 area across four vertical layers, from one block below the target through two blocks above it. Each layer must be entirely source water without collision or entirely air/lily pads; water layers must be below any air/lily-pad layers. A solid block, flowing water, or a layer mixing water with air fails the check. The selected fishing target must itself be source water with air or a lily pad directly above it. If no nearby target passes the open-water check, the module still uses the nearest eligible source, so small pools can fish but cannot produce treasure entries. Its floating bobber is only a visual indicator; the machine-side engine checks the selected target and rolls the vanilla loot table.

## Output Queue

Catches are buffered in a persistent 9-slot module buffer before they move to linked output inventories. Each slot holds a stack up to the item's normal limit, so the total item count depends on the catches. When the buffer is full, fishing pauses until linked outputs make room; the module transfers queued catches before generating more.