# Catcher Module

![catcher.png](images/catcher.png)

The Catcher is a configurable logistics module for dropped item entities and experience orbs. It defaults to `BOTH` mode. Open its inline menu and use the center button to select `ITEMS`, `XP`, or `BOTH`; the center button has a `#` marker and a hover hint.

## Links and collection areas

Configure a directional `INPUT` link to an adjacent I/O Module. The I/O Module's world-facing `INPUT` or `OPEN` faces mark the collection areas. Configure directional `OUTPUT` links to adjacent Inventory Modules for items and Tank Modules for XP fluid.

XP orbs are attracted toward the nearest active input-face anchor within the vanilla 8-block follow distance. Items use a separate per-Catcher range setting, capped by the server's `Catcher Maximum Item Collection Range` setting. The default item range and server maximum are 16 blocks. Accepted items visibly move from the I/O collection area to the machine-side intake face before entering storage.

Item collection respects linked Filter Modules, item pickup delays, and owner restrictions. The Catcher may collect any XP orb inside its attraction area, including orbs from nearby sources that are not part of this machine.

The Catcher only removes item counts or whole XP orbs that a linked destination accepts. Filtered items, partially accepted item stacks, and XP orbs that do not fully fit in the linked Tank remain in the world. If the Catcher has no eligible input face or matching output link, it does not collect that resource.

A boundary Observer pulses after the Catcher successfully stores collected items or XP. Attraction by itself and entities rejected by filters or full storage do not trigger it.

## Crafting

The current provisional recipe uses four Lapis Lazuli around one Advanced Salvage. This recipe is a temporary progression mockup.