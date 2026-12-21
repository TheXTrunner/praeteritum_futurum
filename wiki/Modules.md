# Modules

Browse the modules you can install in the Machine Framework's 27-slot grid.

## Processing Modules

These modules process items or perform other machine tasks. Most connect to neighboring Inventory Modules; the Jukebox connects to a neighboring I/O Module instead.

| Module | What it does | Modes |
|--------|-------------|-----------------|
| **Smelting Module** | Furnace-style smelting with fuel support | INPUT, FUEL, OUTPUT |
| **Blast Module** | Faster ore and metal smelting (100-tick cook time) | INPUT, FUEL, OUTPUT |
| **Smoker Module** | Faster food cooking (100-tick cook time) | INPUT, FUEL, OUTPUT |
| **Stonecutter Module** | Instant stonecutter recipes | INPUT, OUTPUT |
| **Crafter Module** | Automated vanilla crafting with a configurable 3×3 recipe grid | INPUT, OUTPUT |
| **Composter Module** | Turn items into bone meal | INPUT, OUTPUT |
| **Grindstone Module** | Disenchant items or repair equipment | INPUT, OUTPUT |
| **Cartography Module** | Use cartography table recipes | INPUT, OUTPUT |
| **Anvil Module** | Use anvil recipes | INPUT, OUTPUT |
| **Brewing Module** | Use brewing stand recipes | POTION, INGREDIENT |
| **Jukebox Module** | Play music discs with playlist support | QUEUE, SHUFFLE |

### Processing Module modes

Each processing module has its own slot modes. Common modes include `INPUT` and `OUTPUT`; other modes are specific to their module:

- **INPUT:** Pull items from this slot.
- **OUTPUT:** Send results to this slot.
- **FUEL:** Supply fuel to Smelting, Blast, and Smoker Modules.
- **POTION:** Supply up to three potions to a Brewing Module.
- **INGREDIENT:** Supply a Brewing Module's ingredient. It also accepts Blaze Powder, which is treated as fuel when needed.
- **QUEUE:** Play discs in order from the connected I/O Module.
- **SHUFFLE:** Play discs from the connected I/O Module in a random order.

An adjacent slot without an assigned mode is ignored.

In the machine overview, arrows show configured routes, not live item transfers. I/O Module arrows summarize its world-facing settings: `INPUT` points toward a neighboring machine inventory, while `OUTPUT` points toward the I/O Module. `OPEN`, or a mix of input and output faces, appears bidirectional. These overview arrows are separate from the physical face buttons in the I/O configuration.

### Jukebox setup

Click a compatible I/O direction to connect it in Queue mode. To connect it in Shuffle mode, Shift-click an unconfigured direction. Click the active direction to cycle through Queue, Shuffle, and Disabled; Shift-click to cycle backward. Disabling the connection clears it. The playlist reads discs from the selected I/O Module's `OPEN` faces.

### Crafter Module

Click the center `#` button in the Crafter Module's machine overlay to open its settings. In **Recipe** mode, left-click a cell with an item on your cursor to set its ghost filter. Right-click a cell, or left-click it with an empty cursor, to clear the filter. The result preview shows the matching vanilla crafting recipe. Switch to **Contents** to view or remove items in the Crafter's 3×3 ingredient grid and result buffer. Click `X` to return to the machine screen with the Crafter overlay selected.

Set adjacent Inventory Module links to **INPUT** to supply ingredients and **OUTPUT** to collect results. The Crafter draws only items that match its recipe filters, spreading repeated ingredients across the matching cells. Unused items stay in their source inventories. Ingredient collection continues even when redstone pauses crafting.

The Crafter uses Minecraft's crafting recipes and works automatically when its grid is ready. It waits if it cannot safely store the result or any crafting remainders, rather than consuming ingredients. Recipe filters and the real contents are saved on the module item. Set its redstone control to **PULSE** to attempt one processing pass on each off-to-on signal edge.

## Logistics Modules

Modules that manage item flow, filtering, and storage.

| Module | What it does | Modes |
|--------|-------------|-----------------|
| **Inventory Module** | Internal item storage within the framework | None (simple storage) |
| **I/O Module** | Transfers items to and from nearby block or entity inventories, and exchanges world redstone signals | INPUT, OUTPUT, OPEN, DISABLED |
| **Filter Module** | Whitelist or blacklist item types; item components and block-entity data are ignored | Configured in its screen |
| **Ejection Module** | Eject items with vanilla dispenser behavior or direct drops, with an optional catch slot | DISPENSE, DROP, CATCH |
| **Feeder Module** | Attract selected common livestock, feed babies to grow, and feed adults to breed | Center-button species and range settings; inline Inventory food and I/O links; local herd limit in Machine config |
| **Grinder Module** | Attract selected adult livestock to configured `OPEN` faces or process selected hostile mobs funnelled to those faces; queue item drops for collection | Center-button target and livestock-range settings; inline I/O processing points and Inventory `CATCH` link |
| **Block Manipulator** | Place blocks from configured inventories and break blocks through a selected I/O Module | PLACE, BREAK (inventory links) |

### I/O Module modes

The six buttons represent the Machine Framework's physical faces: Up, Down, Left, Right, Front, and Back. Left and Right are relative to the machine's front, while Front is the side the block faces. Each face has an independent setting:

- **INPUT** - Pull items from the adjacent inventory and read redstone from that world face.
- **OUTPUT** - Push items to the adjacent inventory and emit circuit output as weak redstone power.
- **OPEN** - Allow item and redstone signals in both directions.
- **DISABLED** - Block item and redstone transfers on that face.

For item transfers, the I/O Module checks for a block inventory first, then an automation-accessible entity inventory at that position, such as a chest minecart, hopper minecart, or chest boat. A block inventory takes priority when both are present.

### Ejection Module modes

Direction buttons connect the Ejection Module to neighboring Inventory Modules and assign a role to each connection:

- **DISPENSE** - Run the item's registered dispenser behavior. Vanilla Java Edition 1.21.1 behaviors include launching projectiles, using tools on valid targets, handling buckets and bottles, spawning or placing items, and equipping compatible entities. For the full list, see the [Minecraft Wiki dispenser reference](https://minecraft.wiki/w/Dispenser). Behaviors registered by other mods are also supported.
- **DROP** - Eject one item toward the selected I/O face. If the configured `CATCH` inventory can accept it, the item goes there instead.
- **CATCH** - Choose an inventory slot for eligible item entities created by `DISPENSE` or routed directly from `DROP`. Filters and available space apply; rejected or excess items remain in the world. For example, shearing a sheep can send the wool to `CATCH`.

Beyond its registered dispenser behaviors, the Ejection Module has a few animal interactions. Empty buckets milk cows, goats, and Mooshrooms; empty bowls collect stew from adult Mooshrooms. A recently flower-fed adult brown Mooshroom gives suspicious stew with that flower's effect once, then returns to producing mushroom stew until fed another flower. Milk and stew go to `CATCH` when configured; otherwise, they drop at the output.

Items without an active registered behavior, including `NOOP` behaviors, are dropped directly, but can still be collected by `CATCH`. Container items returned by a behavior, such as empty buckets and bottles, go back into the machine's inventories; overflow is dispensed. Item entities created by a behavior, such as wool from shearing, can also be routed through `CATCH` if its filters and available space allow it.

Adjacent Filter Modules can restrict items taken from a source inventory or accepted by a `CATCH` inventory. A filter beside the Ejection Module or its selected I/O Module applies to all of its routes. Rejected items stay in their source inventory or remain as world drops.

### Feeder Module

Connect the module to adjacent Inventory and I/O Modules. Configure the I/O Module's physical faces to `OUTPUT` or `OPEN`; eligible animals in range are attracted to a clear configured face and only fed when they arrive. Food selection uses the animal's vanilla food rules. The initial supported species are cows (including Mooshrooms), pigs, sheep, chickens, goats, and rabbits; none are selected by default.

Click the Feeder module to open its inline configuration overlay. Click the center button to open its settings panel, where each animal can be toggled independently and the attraction range adjusted. No species are selected by default, so select the animals this Feeder should manage. The `U`, `D`, `L`, and `R` controls adapt to the adjacent module: Inventory links toggle between disabled and food input, while I/O links toggle between disabled and enabled. Both start disabled. Enabling an I/O link lets the Feeder use that I/O Module's `OUTPUT` and `OPEN` faces; disabling it ignores those faces. The Machine config attraction range is the server-wide maximum; individual Feeders can be set lower. The local per-species population limit is still configured globally.

The module attracts one animal at a time. Adults are fed only when vanilla breeding can start; babies can also be fed with their compatible food to accelerate growth. Food is consumed only when the vanilla interaction starts breeding or advances a baby's age. The configured local population limit counts babies and adults of each species inside that Feeder's attraction range and blocks additional breeding at the limit, but does not prevent feeding existing babies to grow. It does not prevent independent reproduction such as chickens hatching dispensed eggs, and it does not cull an oversized herd. The server maximum attraction range, population limit, and processing interval are in the Machine section of the mod config. The Feeder also supports shared `IGNORE`, `HIGH`, and `LOW` redstone control; when paused it stops feeding and cancels its own selected-animal attraction paths.

See [[Mob-Farm-Automation]] for shared setup, range behavior, and troubleshooting for the Feeder and Grinder.

### Grinder Module

Connect the Grinder to an Inventory Module and an I/O Module. Set the Inventory link to `CATCH`, then set the I/O Module's physical faces to `OPEN` and enable that I/O link on the Grinder. `OUTPUT` faces are not processing points for the Grinder. In the center panel, choose **Livestock** to attract selected adult cows (including Mooshrooms), pigs, sheep, chickens, goats, or rabbits to a clear configured face; only adult livestock is processed.

Choose **Hostile** to select from the supported vanilla hostile mobs. No livestock or hostile targets are selected by default, so configure at least one target before expecting the Grinder to operate. The Grinder does not attract hostile targets: use a mob farm or another method to funnel selected types to an enabled processing face. Only the exact mob types selected in the panel are processed; players, the Ender Dragon, the Wither, neutral mobs, and other unselected entities are ignored.

The **Settings** tab contains a per-Grinder livestock-range slider and an **Adults to keep** slider. The range is bounded by the server maximum and applies only to livestock. The adult reserve defaults to 2 per selected species, can be set from 0 to 64, and counts only adults of that species inside this Grinder's range. At or below the reserve, that species is neither attracted nor processed; babies are not counted or processed. Set the reserve to 0 to disable it. Hostile mobs are not affected by this setting.

The Grinder stores the processed mob's vanilla item drops in its persistent catch buffer, then moves them into the configured `CATCH` Inventory Module slot. If that slot is full, drops remain buffered and the Grinder waits before processing another mob. Filters beside the Grinder or its catch inventory can block an item from entering machine storage; blocked items remain queued until the filter or route changes. Hover the center button to see the operational status and total queued item count; the small status light and backlog bar also show whether it is running or blocked. Experience orbs are dropped into the world and are not collected by the Grinder. The Grinder supports shared `IGNORE`, `HIGH`, and `LOW` redstone control: a paused Grinder does not process new mobs, but it continues transferring buffered drops and stops its own selected-adult attraction paths. The reserve is local to each Grinder and does not coordinate machines with overlapping ranges; separate pens remain useful when you want guaranteed separation between breeding and harvest populations.

See [[Mob-Farm-Automation]] for the Grinder's target lists, setup, backlog behavior, and troubleshooting.

### Machine overview indicators

These markers show configured connections, not live transfers or operations. Their styles and exact meanings depend on the connected modules:

- **Operational routes:** Blue markers identify module-defined routes. For example, Ejection markers show eligible I/O routes and connected source/catch inventories; Block Manipulator markers show its selected I/O route and `PLACE`/`BREAK` inventory links.
- **Redstone control:** Red badges show eligible signal connections. On modules with per-source controls, right-click a badge beside an I/O or Redstone Module to include or ignore its signal. This changes redstone control, not the module's operational route. See [[Redstone]].

## Block Manipulator

The Block Manipulator places blocks from adjacent Inventory Modules and breaks world blocks into configured inventories. A selected adjacent I/O Module determines which world faces it uses. See the [[Block-Manipulator]] guide for setup, inventory pools, redstone control, and compatibility details.

## Redstone Module

The Redstone Module has a 9-by-6 circuit grid with vanilla-inspired components, timed behavior, and connections to the world through I/O Modules. To configure components, hold the rebindable **Configure Redstone Component** key (Left Alt by default) while clicking, or click the status-light button in the upper-right of the title row to keep Config Mode on. The Block Detector and Entity Detector are experimental. See [[Redstone]] for component behavior, controls, signal routing, and known limits.

## Redstone Control

The redstone control button in a supported module's configuration overlay sets when it can operate:

- **IGNORE** - Run normally without checking redstone. This is the default.
- **HIGH** - Run while the strongest eligible signal is above 0.
- **LOW** - Run while the strongest eligible signal is 0.
- **PULSE** - An off-to-on signal edge triggers or queues one module-specific work pass. Holding the signal high does not trigger another pass; queueing and retry behavior depend on the module.

Available redstone control modes depend on the module. A paused processing module keeps its progress and items. Separate I/O transfers may continue. Feeder control pauses feeding and attraction; Grinder control pauses new mob processing while allowing its queued drops to keep draining.

The control signal is the strongest of the world inputs from I/O faces set to `INPUT` or `OPEN` and the facing-edge output from any Redstone Module directly beside the module. You do not need a Redstone Module for simple world-signal control. Only modules that support redstone control show this button.

## How Modules Work

- Use the Yool wrench to install or remove modules in the Machine Framework grid.
- Right-click the Machine Framework to open its interface, then left-click a module to configure its direction buttons. These buttons connect to neighboring grid slots.
- Use I/O Modules to move items between the machine and nearby inventories.
- Add Filter Modules to control which items can pass through.
- Combine modules to build an automation setup that suits your needs.

## Private Machines (Work in Progress)

![Public and private machine setting](images/privacy-toggle.png)

The public/private setting currently protects machine configuration, not normal machine use. The feature is still being developed, so its rules may change. It is not complete world protection. Share feedback on the [GitHub Issues page](https://github.com/TheXTrunner/praeteritum_futurum/issues).

- Only the owner or a server operator can change a private machine's configuration, install or remove modules, or change its public/private setting. Creative mode does not bypass this restriction.
- Other players can still open the interface and use operational storage and processing slots. Configuration slots, including Redstone component grids and Filter rules, remain protected.
- Processing and configured I/O transfers continue while the machine is private. Yool pickup and Blueprint pasting have separate owner/operator checks. Block Manipulators collect only public machines, and pistons can still move private machines.

## Blueprint System

Copy configurations across machines without reconfiguring each module:

- **Copy:** Shift-right-click a configured machine with a blank blueprint to save its layout and module settings.
- **Paste:** Right-click an empty machine you can modify with a filled blueprint. In Survival, it consumes the required clean module items and the exact items stored inside Redstone Module grids. Creative pasting is free. A failed paste should leave both the machine and inventory unchanged.
- **Reset:** Place a configured module or blueprint by itself in any crafting grid to clear its saved data with the Data Cleaning recipe. Components inside a Redstone Module return to your inventory, with overflow dropped nearby.

![Blueprint containing a machine configuration](images/blueprint.png)

The normal Blueprint tooltip summarizes its contents. Hold Shift over it in your inventory to see only the materials you are missing, including embedded redstone components. Circuit layouts and durable settings are copied, but in-progress pulses and pending timing transitions are cleared when pasted.

## More Information

- [[FAQ]] - Common questions about modules and configuration
