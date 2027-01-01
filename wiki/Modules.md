# Modules

Browse the modules you can install in either Machine Framework tier.

## Machine Framework Tiers

The base **Machine Framework** has 27 module positions in a 3×9 grid. The **[Advanced Framework](Advanced-Framework)** has 54 positions in one 6×9 grid, all visible together in its configuration and information screens. Each position has its matching item slot, and the Advanced Framework uses the same module behavior and processing speed as the base tier.

The Advanced Framework is a separate machine item, not an upgrade to a placed Machine Framework. Its temporary shapeless recipe uses one Machine Framework and one Strange Artifact.

## Inventory source order

Linked Inventory Modules are scanned in machine-grid reading order: **top to bottom, then left to right**. These are positions in the machine interface, not physical directions in the world. For a module in the center of the grid, the adjacent order is **Up, Left, Right, Down**.

This priority applies to I/O transfers and combined I/O handlers, as well as processing inputs, Tank container links, Catcher item outputs, Feeder food links, the Ejection Module's `DISPENSE` or `DROP` sources, and the Block Manipulator's `PLACE` and `BREAK` pools. When an operation needs one item, the first linked inventory with a suitable item is used. Other operations can draw from multiple sources in that order. For example, the Apiary uses the first input with a usable harvesting tool whose product can be stored; see the [[Apiary]] guide.

When multiple I/O Modules pull from the same external inventory, they take turns being checked first on each transfer pass. Each I/O Module also rotates through its adjacent inventory destinations after a successful pull, so a scarce item is not always sent to the same first inventory. Full or filter-rejected destinations are skipped.

## Processing Modules

Processing Modules perform defined operations on supplied inputs. Some transform items using recipes; others perform a task over time, such as playing queued music discs. Most connect to neighboring Inventory Modules; the Jukebox connects to a neighboring I/O Module instead.

Smelting, Blast, and Smoker Modules can also connect one Tank Module as an additional `OUTPUT` for recipe experience. They still need an Inventory Module `OUTPUT` for the crafted item result.

The Grindstone Module can also connect one Tank Module as an additional `OUTPUT` for its vanilla XP reward. When the Tank accepts the full reward, XP is stored as fluid instead of spawning orbs; otherwise, vanilla XP orbs remain available for the Catcher.

| Module | What it does | Modes |
|--------|-------------|-----------------|
| **Smelting Module** | Furnace-style smelting with fuel support | INPUT, FUEL, OUTPUT |
| **Blast Module** | Faster ore and metal smelting (100-tick cook time) | INPUT, FUEL, OUTPUT |
| **Smoker Module** | Faster food cooking (100-tick cook time) | INPUT, FUEL, OUTPUT |
| **Stonecutter Module** | Instant stonecutter recipes | INPUT, OUTPUT |
| **Crafter Module** | Automated vanilla crafting with a configurable 3×3 recipe grid | INPUT, OUTPUT |
| **Composter Module** | Turn items into bone meal | INPUT, OUTPUT |
| **Grindstone Module** | Disenchant items or repair equipment; route its XP reward to a Tank | INPUT, OUTPUT |
| **Cartography Module** | Use cartography table recipes | INPUT, OUTPUT |
| **[Anvil Module](Anvil)** | Apply vanilla anvil repairs, renames, and enchantment combinations for XP-fluid cost | INPUT, OUTPUT |
| **Brewing Module** | Use brewing stand recipes | POTION, INGREDIENT |
| **[Jukebox Module](Jukebox)** | Play music discs from a connected inventory | QUEUE, SHUFFLE |
| **Apiary Module** | House up to three bees and automatically harvest honey | INPUT, OUTPUT |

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

Smelting, Blast, and Smoker Modules can use one additional `OUTPUT` link to a Tank Module for recipe experience. Their item results still require an Inventory Module `OUTPUT` link.

In the machine overview, arrows show configured routes, not live item transfers. I/O Module arrows summarize its world-facing settings: `INPUT` points toward a neighboring machine inventory, while `OUTPUT` points toward the I/O Module. `OPEN`, or a mix of input and output faces, appears bidirectional. These overview arrows are separate from the physical face buttons in the I/O configuration.

Hover over an installed module in the normal machine overview to see the summary it provides. Depending on the module, this can include its configuration and live status such as progress, fuel, queued items, stored Tank fluid, Catcher mode and range, or the Apiary's bee and honey levels. Hovering a center button inside a configuration overlay still explains that button's action.

### Jukebox Module

Connect the Jukebox to an adjacent I/O Module and set its world-facing sides to `OPEN` where disc inventories are attached. Choose Queue to play discs in order or Shuffle to play them in a random order without repeats until each playlist position has been tried. See the [[Jukebox]] guide for setup, disc returns, and redstone behavior.

### Crafter Module

Click the center `#` button in the Crafter Module's machine overlay to open its settings. In **Recipe** mode, left-click a cell with an item on your cursor to set its ghost filter. Right-click a cell, or left-click it with an empty cursor, to clear the filter. The result preview shows the matching vanilla crafting recipe. Switch to **Contents** to view or remove items in the Crafter's 3×3 ingredient grid and result buffer. Click `X` to return to the machine screen with the Crafter overlay selected.

Set adjacent Inventory Module links to **INPUT** to supply ingredients and **OUTPUT** to collect results. The Crafter draws only items that match its recipe filters, spreading repeated ingredients across the matching cells. Unused items stay in their source inventories. Ingredient collection continues even when redstone pauses crafting.

The Crafter uses Minecraft's crafting recipes and works automatically when its grid is ready. It waits if it cannot safely store the result or any crafting remainders, rather than consuming ingredients. Bucket and bottle remainders, including milk buckets and glass bottles, return to their grid cells or configured outputs; a craft does not consume ingredients if the remainder cannot be stored. Recipe filters and the real contents are saved on the module item. A boundary Observer detects when its result buffer changes between empty and occupied. Set its redstone control to **PULSE** to attempt one processing pass on each off-to-on signal edge.

### Anvil Module

The Anvil Module applies vanilla anvil operations to items from linked Inventory Modules. Set an adjacent Tank Module to `INPUT` to pay the operation's exact vanilla level cost from experience fluid at 20 mB per level; adjacent compatible Tanks share their capacity. The default bypasses the vanilla `Too Expensive!` ceiling, but the full XP-fluid cost must be available. The operation waits without consuming inputs or XP if the Tank bank is short or the result output is blocked. A boundary Observer pulses after a successful operation. See the [[Anvil]] guide for link setup and the separate configurable repair-cost threshold.

### Grindstone Module

Connect up to three Inventory Modules as `INPUT` sources and one Inventory Module as `OUTPUT` for the ground item. You can also configure one adjacent Tank Module as an additional `OUTPUT` for the Grindstone's vanilla XP reward. If the Tank accepts the whole reward, the module stores it as experience fluid instead of spawning XP orbs; if there is no Tank, or it cannot accept the full amount, vanilla orbs spawn and remain available to a Catcher. A boundary Observer pulses after the Grindstone successfully processes a result, including when its XP falls back to world orbs.

## Logistics Modules

Logistics Modules handle utility tasks such as item and fluid storage, item movement, filtering, redstone control, and interactions with blocks or entities. Their workflows and controls vary by module.

| Module | What it does | Modes |
|--------|-------------|-----------------|
| **Inventory Module** | Internal item storage within the framework | None (simple storage) |
| **Tank Module** | Store one fluid type at a time and transfer it through containers, pipes, or I/O Modules | INPUT, OUTPUT |
| **Catcher Module** | Vacuum dropped items, XP orbs, or both into linked storage | ITEMS, XP, BOTH |
| **I/O Module** | Transfers items and fluids to or from nearby handlers, and exchanges world redstone signals | INPUT, OUTPUT, OPEN, DISABLED |
| **Filter Module** | Whitelist or blacklist item types and sampled fluid identities; item components and block-entity data are ignored | Configured in its screen |
| **[Ejection Module](Ejection)** | Use items through dispenser-style actions or drop them through I/O faces; collect eligible returns | DISPENSE, DROP, CATCH |
| **Feeder Module** | Attract and feed selected livestock; can also breed Axolotls with Tropical Fish Buckets | Food inventory and I/O feeding-point links |
| **Grinder Module** | Process selected mobs and queue their drops | Target settings, I/O processing points, Inventory `CATCH` link |
| **Block Manipulator** | Place blocks from configured inventories and break blocks through a selected I/O Module | PLACE, BREAK (inventory links) |
| **Forester Module** | Harvest recognized trees at linked I/O `INPUT` or `OPEN` faces and queue ordinary drops for linked inventories | INPUT, OUTPUT |
| **[Fishing Module](Fishing)** | Automate fishing with a stored rod and vanilla fishing loot | INPUT, OUTPUT |

### Boundary Observer outputs

An Observer at the edge of a Redstone Module can watch a directly adjacent module that exposes Observer state. The Apiary signals honey readiness; Inventory and Crafter signal empty/non-empty storage transitions; Forester, Ejection, Fishing, and Grinder signal when their output queues become occupied or empty. Composter signals compost-level changes, Jukebox signals playback starting or stopping, and Tank signals fluid identity or pooled fullness-level changes. Catcher signals accepted item/XP collections. Feeder signals successful feeding; Block Manipulator signals a changed target block; Smelting, Blast, and Smoker signal completed recipes; Brewing signals transformed potions; Stonecutter signals committed output; Cartography signals completed map operations; Anvil and Grindstone signal successful operations. Failed or blocked actions do not trigger these event signals. See [[Redstone]] for the complete behavior.

### Filter Module

Filter slots can contain item types or fluid samples. Left-click an item carried by the cursor into a filter slot to add its item type, including a filled fluid container. To sample fluid from the cursor, right-click a filled fluid container; the container remains unchanged, and the slot shows the fluid's animated texture and a tooltip with its name. Water Bottles sample water, and Bottles o' Enchanting sample experience fluid. Shift-clicking any item from your inventory, including a filled fluid container, adds that item type as a filter rather than sampling its fluid. Click a filter slot with an empty cursor to clear its entry. Existing item filters still match item type only.

For Tank Modules, a Filter Module beside any Tank in a connected bank controls fluid intake. In whitelist mode, only sampled fluids can enter; in blacklist mode, sampled fluids are rejected. This applies to containers, I/O transfers, external fluid handlers, and module XP routing. Filters never prevent draining stored fluid.

### I/O Module modes

The six buttons represent the Machine Framework's physical faces: Up, Down, Left, Right, Front, and Back. Left and Right are relative to the machine's front, while Front is the side the block faces. Each face has an independent setting:

- **INPUT** - Pull items or fluid from the adjacent handler and read redstone from that world face. Its machine-side item capability allows external insertion into linked Inventory Modules, but not extraction.
- **OUTPUT** - Push items or fluid to the adjacent handler and emit circuit output as weak redstone power. Its machine-side item capability allows external extraction from linked Inventory Modules, but not insertion.
- **OPEN** - Allow item and redstone signals in both directions; external item handlers can insert into or extract from linked Inventory Modules, and fluid handlers can fill or drain connected Tank Modules.
- **DISABLED** - Block item and fluid transfers and redstone signals on that face.

![io-setting.png](images/io-setting.png)

For item transfers, the I/O Module checks for a block inventory first, then an automation-accessible entity inventory at that position, such as a chest minecart, hopper minecart, or chest boat. A block inventory takes priority when both are present. Fluid transfers use the standard NeoForge fluid handler capability and move up to one bucket per transfer pass.

### Tank Module

The Cauldron-crafted Tank Module stores up to **8,960 mB** of one fluid type at a time. Adjacent Tanks containing the same fluid share a bank with summed capacity; Tanks containing different fluids remain individually accessible and never mix. Container handling, manual transfers, module routing, and I/O fluid capabilities use the shared bank. The Tank can store water, lava, experience fluid, and other fluids supported by compatible handlers. Its storage is available through the standard fluid-handler capability for compatible pipes and machines. The mod's experience fluid uses the shared `c:experience` tag and standard **20 mB per XP point** convention. A boundary Observer detects when the bank's fluid identity or pooled comparator fullness changes; transfers within one comparator level do not pulse it.

Use the Tank Module's directional links to connect Inventory Modules. `INPUT` inventories supply fluid containers; `OUTPUT` inventories receive drained or filled containers. Standard fluid-handler containers, such as water and lava buckets, use their normal capabilities. Bottles o' Enchanting are a special XP conversion at the vanilla average of 7 XP, or 140 mB, per bottle; individual throws still award a random amount. The module checks filters and output capacity before changing fluid or consuming a container.

For player XP, hold the **Experience Siphon** on the GUI cursor while the Tank inline menu is open. Left-click the center to deposit and right-click to withdraw; normal clicks transfer up to 7 XP, while shift-clicks transfer as much as possible. Deposits respect fluid filters, and withdrawals exchange only the mod's experience fluid. Craft the Siphon with one Diamond, two Lapis Lazuli, and two Refined Scrap.

The Tank Module recipe uses one Cauldron and four Advanced Salvage. See the [[Tank]] guide for container handling, capacity, I/O faces, and XP conversions.

### Catcher Module

The Catcher has three modes: `ITEMS`, `XP`, and `BOTH`. Configure a directional `INPUT` link to an adjacent I/O Module, then set the I/O Module's world-facing side to `INPUT` or `OPEN` to mark a collection area. Set directional `OUTPUT` links to adjacent Inventory Modules for items and Tank Modules for XP fluid.

XP attraction follows the vanilla player-like 8-block range. Item collection has a separate configurable range. Linked Filter Modules apply to dropped items, and the Catcher respects item pickup delay and owner restrictions. It leaves items or XP orbs in the world when linked storage is full or unavailable. It can collect any nearby XP orb, not only ones created by this machine. A boundary Observer pulses only when item or XP storage succeeds, not while entities are being attracted or rejected.

The current provisional recipe uses four Lapis Lazuli and one Advanced Salvage. See the [[Catcher]] guide for modes, linking, filters, range, and output behavior.

### Ejection Module

Configure neighboring Inventory Module links as `DISPENSE` or `DROP` sources, with an optional `CATCH` destination. Enable a neighboring I/O Module and set its world-facing sides to `OUTPUT` or `OPEN` for the directions where items should be used or dropped. See the [[Ejection]] guide for setup, returned-item handling, Mooshroom interactions, filters, and redstone behavior.

### Feeder Module

The Feeder attracts selected livestock to configured feeding points and supplies their compatible food from adjacent Inventory Modules. No species are selected by default. It can also feed Axolotls with Tropical Fish Buckets; after successful feeding, the returned Water Bucket is routed to a linked `FOOD` inventory. Feeding will not begin if a filter or full inventory prevents storing that remainder. Ordinary fish such as cod are not breedable Feeder targets. See [[Mob-Farm-Automation]] for livestock setup, settings, limits, and troubleshooting.

### Grinder Module

The Grinder processes selected adult livestock at configured `OPEN` faces or processes selected hostile mobs delivered by a farm; its drops go to a linked `CATCH` inventory, while mob XP appears as world orbs for the Catcher to collect. No targets are selected by default. See [[Mob-Farm-Automation]] for target lists, setup, backlog behavior, and troubleshooting.

### Forester Module

The Forester harvests recognized trees through an I/O Module aimed at one of their logs. It stores ordinary drops in its queue for linked output inventories. See the [[Forester]] guide for setup and mangrove farm examples.

### Fishing Module

Link a rod inventory as `INPUT`, a catch inventory as `OUTPUT`, and optionally a Tank Module as another `OUTPUT`. The module searches nearby source water, uses the vanilla fishing loot table and rod enchantments, buffers catches until output storage is available, and routes XP to the Tank when it can accept it. Otherwise, experience appears as world orbs. It preserves rod components and durability. See [[Fishing]] for water targeting, timing, and output details.

### Apiary Module

The Apiary stores up to three bees and automatically harvests honey as nectar-bearing bees leave. It uses clear `OPEN` faces on adjacent I/O Modules as entrances, plus configured inventory links for bottles or shears and their products. See the [[Apiary]] guide for setup and harvesting details.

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

The public/private setting currently limits who can change a machine's configuration, not who can use it. The feature is still being developed, so its rules may change; it is not full world protection. Share feedback on the [GitHub Issues page](https://github.com/TheXTrunner/praeteritum_futurum/issues).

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
