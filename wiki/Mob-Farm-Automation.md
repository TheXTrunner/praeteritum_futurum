# Mob Farm Automation

![mob-farm.png](images/mob-farm.png)

Use the **Feeder** to attract and feed selected livestock, and the **Grinder** to harvest selected adult livestock or process hostile mobs delivered by a player-built farm. They can be used separately or in a multi-machine farm. This guide covers the shared setup first, then explains each module's specific behavior. See [[Modules]] for the full module list.

## Shared setup and controls

Both modules use adjacent module links configured with the U/D/L/R controls around their icon. These links start disabled. Each direction acts on the adjacent module in that direction, and the link mode depends on whether that neighbor is an Inventory or I/O Module.

| Neighbor | Feeder link | Grinder link |
|---|---|---|
| Inventory Module | `FOOD`, supplying compatible food | `CATCH`, receiving processed item drops |
| I/O Module | `ENABLED`, providing feeding points | `ENABLED`, providing processing points |

For both modules, the I/O link must be enabled and its physical face must be configured for the module's role. The space just beyond the face must have no collision shape. Feeder accepts `OUTPUT` and `OPEN` faces; Grinder accepts **only `OPEN`** faces. `OUTPUT` is not a Grinder processing point.

Click the center button for the module's inline settings panel. Species and target selections are saved per module, and both modules start with no mobs selected. Choose at least one target before expecting either module to attract or process livestock; select hostile types separately in the Grinder. The Grinder panel has separate **Livestock**, **Hostile**, and **Settings** tabs, so target lists stay separate from the range and adult-reserve controls. The server-wide attraction maximum defaults to 24 blocks and is configurable from 4 to 64; each module can use a smaller range down to 4 blocks. The range is a three-dimensional radius from the machine, not a square pen size. The Grinder's range applies only to livestock, not hostile mobs.

Both modules use machine-directed animal navigation rather than vanilla player-held-food temptation. Selected livestock need a navigable path to the configured point, and the area must be loaded and ticking. Pen shape, obstacles, water, crowding, and pathfinding can affect whether an animal arrives.

## Feeder Module

![feeder.png](images/feeder.png)

The Feeder supports cows (including Mooshrooms variants), pigs, sheep, chickens, goats, axolotls and rabbits. No species are selected by default. Its center panel lets you toggle each species and adjust the Feeder's individual attraction radius.

Add compatible food to an adjacent Inventory Module and set that direction to `FOOD`. Set an adjacent I/O Module link to `ENABLED` and use an `OUTPUT` or `OPEN` face as the feeding point. The Feeder follows each animal's vanilla food rules.

- The Feeder attracts one eligible animal at a time.
- Adults are fed only when they can start breeding. Babies can be fed to accelerate growth, including when the population limit is reached.
- Food is consumed only when the vanilla interaction succeeds. Successful baby feeding has green particle feedback.
- The local per-species population limit defaults to 24 and counts babies and adults in range. It stops additional adult breeding for that selected species, but does not cull an oversized herd or stop chickens hatching from dispensed eggs.

The Feeder's processing interval defaults to 8 game ticks. Machine config controls the global range maximum, population limit, and interval. The Feeder supports `IGNORE`, `HIGH`, and `LOW` redstone control; when paused it stops feeding and cancels its own selected-animal attraction paths.

## Grinder Module

![grinder.png](images/grinder.png)

The Grinder has two separate target lists:

- **Livestock:** Cows (including Mooshrooms), pigs, sheep, chickens, goats, and rabbits. None are selected by default. The tab shows the selected count and has **All** and **None** shortcuts. Only selected adults are attracted and processed; babies are ignored.
- **Hostile mobs:** Zombie, Husk, Drowned, Zombie Villager, Skeleton, Stray, Wither Skeleton, Creeper, Spider, Cave Spider, Enderman, Witch, Slime, Magma Cube, Blaze, Pillager, Piglin Brute, Vindicator, Evoker, Vex, Ravager, Phantom, Silverfish, Endermite, Shulker, Ghast, Guardian, Elder Guardian, Hoglin, Zoglin, Bogged, Breeze, and Warden. None are selected by default.

The **Settings** tab contains two sliders: the livestock attraction range and the number of adults to keep per selected livestock species. The reserve defaults to **2 adults**, can be set from 0 to 64, and counts only adults of that species inside this Grinder's range. Babies are not counted and are never processed. At or below the reserve, that species is neither attracted nor processed; set the reserve to 0 to disable this protection. This is local to each Grinder, so overlapping ranges are not coordinated. Hostile mobs are **not attracted**, and the adult reserve does not affect them. Build a mob farm or another funnel that brings selected hostile types to an enabled `OPEN` face. Players, neutral mobs, and types not in the selector are ignored.

The Grinder requires one adjacent Inventory Module linked as `CATCH` and an enabled I/O link with an `OPEN` face. It processes one mob at a time and stores item drops in a persistent internal buffer before transferring them to the catch inventory. It waits while drops remain queued.

- A full catch slot blocks transfer; queued items remain stored.
- A linked Filter can block an item from entering the catch inventory. Change the filter or route to drain the queue.
- The center-button tooltip reports the operational status and total queued item count. The status light and backlog bar give a quick visual cue.
- Experience orbs are dropped into the world and are not collected by the Grinder.
- The reserve is not a shared herd manager. Keep breeding animals in a separate pen if you want guaranteed separation from the Grinder's harvest population.

The Grinder's attraction, processing, and output checks run every 20 game ticks by default. It supports `IGNORE`, `HIGH`, and `LOW` redstone control. Pausing stops new processing and selected-adult attraction, but queued drops continue to transfer.

## Troubleshooting

- For a Feeder that does not feed, check the selected species, `FOOD` link, food type, enabled I/O link, and `OUTPUT` or `OPEN` face.
- For a Grinder that does not process livestock, check its selection, range, and adult reserve as well as the `CATCH` link and enabled I/O link with an `OPEN` face. A reserve of 2 intentionally leaves the last two adults of each selected species alone. Hostiles must be selected and delivered by a farm; the Grinder does not attract them.
- If livestock do not arrive, test beside a clear face first. Successful feeding or processing beside the point separates link setup from pathfinding behavior.
- If a Grinder reports blocked output, check catch-slot capacity and linked Filters. It keeps queued drops and waits rather than processing more mobs.

For implementation details, saved state, and GameTest coverage, see the [Mob Farm Automation developer guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MOB-FARM-AUTOMATION.md).