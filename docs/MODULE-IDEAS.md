# Module Roadmap

This is an internal roadmap of module concepts and open design questions. The sections distinguish the intended planning horizon: pre-1.0.0 ideas are candidates for the development leading up to the first stable release, while post-1.0.0 ideas are deferred until after that release. These are priorities, not promises that every idea will ship; check [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues) for active proposals and the changelog for implemented features. The Redstone Module and its current circuit behavior are implemented; see [REDSTONE-MODULE.md](REDSTONE-MODULE.md) for the developer reference. The circuit model is internal, and custom redstone component registration is not currently an add-on API.

---

## Pre-1.0.0: Vanilla Module Ideas

These are pre-1.0.0 candidates that automate existing vanilla Minecraft mechanics. This is a planning group, not a committed release sequence; item order does not imply priority.

### Trader Module

**GitHub Issue:** [#12](https://github.com/TheXTrunner/praeteritum_futurum/issues/12)

**Summary:** Configurable module that inputs emeralds and outputs traded items.

**Proposed mechanics:**
- Requires capturing a villager (somehow) to be placed inside the machine as an item.
- Detects a job station through an IO slot or adjacent module acting as a station.
- Allows rerolling trades with a single button.

**Notes:** Complex implementation, requires villager capture mechanics and job station detection.

### Crafter Module

**GitHub Issue:** [#9](https://github.com/TheXTrunner/praeteritum_futurum/issues/9)

**Summary:** Automates the auto-crafting behavior of vanilla Crafter blocks.

**Proposed mechanics:**
- Interfaces with vanilla Crafter auto-crafting behavior.
- May include filtering for inputs and outputs.
- Will likely require a custom UI.


### More Logistic Modules

**GitHub Issue:** [#6](https://github.com/TheXTrunner/praeteritum_futurum/issues/6)

**Summary:** Modules to handle liquids, piping of items and liquids, and advanced IO/Filter modules.

**Proposed mechanics:**
- Expand automation by utilizing the grid itself as a logistic chain.
- Liquid handling and piping.
- Advanced filtering beyond the current Filter module.

#### Entity Inventory Detection

**Summary:** Allow IO modules to detect and interact with entity inventories (e.g., minecarts with chests, hoppers on minecarts) in addition to block inventories.

**Proposed mechanics:**
- IO modules query entity capabilities at adjacent positions, not just block capabilities.
- Supports minecarts with chests, hoppers on minecarts, and other entity inventories.

**Notes:** IO modules will query entity capabilities at adjacent positions in addition to block capabilities, requiring changes to the existing adjacency detection logic.

### Fluid/Block Interaction Module

**GitHub Issue:** [#14](https://github.com/TheXTrunner/praeteritum_futurum/issues/14)

**Summary:** A module that creates products from the mix of fluids and blocks.

**Proposed mechanics:**
- Pulls fluids from tank modules to interact with items in inventory slots.
- Examples: lava + water = obsidian, water + blue ice = packed ice, etc.
- Cobblestone generator automation.
- Infinite water source.
- Lava generator (dripstone interaction)

### Apiary Module

**GitHub Issue:** [#17](https://github.com/TheXTrunner/praeteritum_futurum/issues/17)

**Summary:** Converts a bee hive block into an automated honey harvesting system.

**Proposed mechanics:**
- Places a bee hive block as part of the module structure.
- Uses adjacent IO module output faces to determine where bees spawn and pop off from.
- Handles full hive load automatically: the module manages bee population internally.
- **Honey harvesting:** Input an empty bottle, output a honey bottle.
- **Wax harvesting:** Input scissors (consumes durability), output wax (honeycomb block or wax item).

**Notes:** Needs to determine how to handle bee spawning and hive fullness detection. The module should prevent bees from leaving the hive structure and manage the pollination cycle internally.

### Note Block Module 🔴

**GitHub Issue:** [#19](https://github.com/TheXTrunner/praeteritum_futurum/issues/19)

**Summary:** Automates note block music playing, allowing machines to play melodies via configured sequences.

**Proposed mechanics:**
- Related to [#16](https://github.com/TheXTrunner/praeteritum_futurum/issues/16) (Jukebox Module, released v0.1.3)
- Note blocks have 12 pitches + 15 instrument types: UI for configuring sequences will need to be intuitive
- How does a player input a melody? (e.g., a "score" item, a config screen with a piano roll, or detecting adjacent note block patterns?)
- Does the module physically place note blocks, or simulate the sound server-side?
- Tempo/rate control: how fast does it cycle through notes?
- Can multiple Note Block modules sync to play harmonies?

**Notes:** Will hook into the Redstone Module's circuit system (🔴) for programmable melody sequences. Note blocks are a vanilla Minecraft mechanic.

## Post-1.0.0: Non-Vanilla Module Ideas

These concepts are deferred until after 1.0.0 because they require new items, non-vanilla mechanics, or custom design beyond what vanilla Minecraft provides. Their order does not imply priority.

### Fletching Module

**GitHub Issue:** [#13](https://github.com/TheXTrunner/praeteritum_futurum/issues/13)

**Summary:** Streamlines the creation of arrows and tipped arrows.

**Proposed mechanics:**
- Inputs materials or potions (as fuel/charge) and outputs arrows/tipped arrows.
- Needs non-vanilla design, vanilla fletching table has no meaningful use beyond villager trading.

**Ideas for non-vanilla extensions:**
- Bulk arrow crafting with custom recipes (e.g., tipped arrows from potions + feathers)
- Spectral arrow crafting from glow ink sacs
- Custom arrow types (explosive, piercing, etc.) if other mods add them
- Feather/stick processing (splitting, sharpening)

### Smithing Table

**Summary:** Deferred, niche use case.

**Reason:** Players only use the Smithing Table a couple of times per playthrough (diamond to netherite upgrade, occasional armor trims). Not worth automating unless given additional uses.

**Ideas for extended use:**
- Custom upgrade materials beyond netherite
- Modular armor enhancement system
- Tool/weapon upgrade paths (e.g., adding enchantment-like properties through materials)
- Future new armor tiers or materials?

### RC Module (Remote Signal) 🔴

**Summary:** A module that enables remote signal activation without physical connections.

**Proposed mechanics:**
- Two RC modules can be paired to transmit signals across distance without wire.
- Frequency-based channels allow multiple pairs to operate independently.
- Supports both momentary (pulse) and toggle (latch) signal modes.
- Configurable range limit for balance.

**Notes:** Will hook into the Redstone Module's circuit system (🔴) for signal transmission logic. Pairing and frequency channel state will need to be stored per-module.

### Self-Destruct Module

**Summary:** Immediately detonates its Machine Framework when triggered, making the machine act like instant TNT.

**Proposed mechanics:**
- Requires a Redstone Module circuit to send a signal directly to the Self-Destruct Module; any signal strength detonates it, while an IO module input alone cannot trigger it.
- Detonates without a fuse, with the power of a normal TNT explosion. The blast destroys the Machine Framework's contents, including installed modules and stored items, without dropping them.

### Woodcutter Module

**GitHub Issue:** [#11](https://github.com/TheXTrunner/praeteritum_futurum/issues/11)

**Summary:** Converts logs into stripped logs and planks into decorative wood variants.

**Proposed mechanics:**
- Acts as a dedicated wood-based stonecutter.
- Custom recipes for streamlining wood building blocks.

### Loom Module (Non-Vanilla)

**Summary:** Cross-color banner copier that consumes a custom fuel item.

**Proposed mechanics:**
- **Color Mix item:** crafted from primary color dyes, acts as fuel for the module.
- **Center config slot:** holds the source banner (blueprint with patterns to copy).
- **Input slot:** accepts blank banners of any base color.
- **Output slot:** produces an exact clone of the source banner in the input banner's base color.
- **Fuel consumption:** each copy consumes Color Mix, scaling with pattern count.

**Notes:** Color Mix fuel consumption will scale with the number of patterns on the source banner, similar to how the Smelting module tracks fuel levels.

### Grinder Module

**Summary:** A module that attacks entities in the world based on IO module direction, functioning as an automated entity damager.

**Proposed mechanics:**
- Uses adjacent IO module output faces to determine which direction(s) to target entities.
- Detects entities within range and deals damage at a configurable tick rate.
- Damaged entities drop XP orbs, which the machine collects into its internal inventory.

**Open design questions:**
- **Damage scaling:** Fixed per hit, fuel-based, grid-scaling, or config-item-based?
- **XP capture:** From damage or kills only? Stored as XP bottles or custom item? Output to enchanting module?
- **Targeting rules:** All entities, hostile only, passive only, or filter-configurable?
- **Range and rate:** Configurable or fixed to prevent performance issues?

**Notes:** Entity detection and damage logic will need to respect server tick rates and spawn lag limits to avoid performance issues.
