# Forester

![forester.png](images/forester.png)

The Forester recognizes and harvests a whole tree when a configured I/O `INPUT` or `OPEN` face points at one of its logs. It queues the tree's ordinary drops for linked Inventory Modules and gives block-breaking sound and debris feedback when a harvest succeeds. Built-in recognition includes mangroves, their roots and hanging propagules, and moss carpets directly supported by mangrove roots.

## Set Up the Forester

1. Install the Forester in a Machine Framework.
2. Install an I/O Module in a neighboring grid slot and configure the Forester's link to that I/O Module as `INPUT`.
3. Configure the I/O Module's physical face that points at a tree log as `INPUT` or `OPEN`.
4. Install one or more neighboring Inventory Modules and set their Forester links to `OUTPUT`.
5. Keep the output inventories and the Forester's queue clear. The module has a 27-slot queue, transfers queued items to linked outputs, and waits to harvest another tree until the queue is empty. If every drop from a candidate tree cannot fit in an empty queue, the Forester leaves that tree untouched.

![forester-module.png](images/forester-module.png)

The Forester targets the block beside the machine on the selected I/O face. That target must be a log, not a propagule, root, leaf, or moss carpet. After selecting a log, the Forester checks the connected candidate and only harvests it if it matches a registered tree definition.

The machine overview shows a connection marker for the configured I/O link and flow indicators for output inventories; these show configured routes, not whether a tree is currently being harvested.

## Where to Place It for Mangroves

![mangrove.png](images/mangrove.png)

There is no single machine height that works for every mangrove. Mangroves grown from propagules vary in trunk height and branching, and their roots can spread outward and downward according to the available terrain. A propagule's position is therefore not a reliable fixed-height measurement for where the machine should go. See the [Minecraft Wiki's mangrove reference](https://minecraft.wiki/w/Mangrove) for the vanilla tree's growth and shape details.

For a reliable first setup:

1. Plant and grow the propagule in an open space before placing the machine. This lets the tree choose its shape and avoids obstructing the trunk or the space needed by its roots.
2. Find an exposed log on the grown trunk. It does not have to be the bottom log; the Forester follows the connected trunk and canopy from the log it targets.
3. Place the Machine Framework beside that log, with a clear I/O face aimed directly at it. If roots occupy the ground-level sides, use an accessible log higher up the trunk instead of forcing the machine into the root mass.
4. Check that the entire tree is within the Forester's bounded scan and keep other tree structures from joining the same connected candidate. The built-in scan reaches 12 blocks horizontally and 32 blocks vertically from the target log.

This grow-first approach accommodates short and tall trees, bent trunks, varying root layouts, and different terrain. For a repeatable farm, leave the propagule's growth area open, let it mature, then mount the machine beside a consistently accessible trunk section. Do not assume the machine must sit directly above the propagule or at a fixed number of blocks from it.

## Mangrove Outputs

Mangrove roots, hanging propagules, and moss carpets directly supported by mangrove roots are staged with the rest of the tree's normal drops. They are removed before their supports so they do not spill into the world as loose items. Configure enough output space for the roots and other tree drops; if the full harvest cannot fit in the Forester's 27-slot queue, the tree is left untouched until the output path can accept it.

## Limits

The Forester uses bounded shape recognition rather than recording natural-tree provenance. A player-built structure that deliberately matches a registered tree definition may still qualify. Modded trees can register their own definitions; see [Forester Tree Definitions](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md#18-forester-tree-definitions).