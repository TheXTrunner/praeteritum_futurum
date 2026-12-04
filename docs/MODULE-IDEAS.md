# Module Ideas

This is a public pool of module concepts and open design questions, not a committed roadmap or promise that every idea will ship. The sections distinguish ideas by planning horizon: pre-1.0.0 concepts could be explored before the first stable release, while post-1.0.0 ideas are deferred until afterward. Ideas may change; check [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues) for proposals being actively tracked and the changelog for implemented features. The Redstone Module and its current circuit behavior are implemented; see [REDSTONE-MODULE.md](REDSTONE-MODULE.md) for the developer reference. The circuit model is internal, and custom redstone component registration is not currently an add-on API.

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

### Enchanting Module

**GitHub Issue:** [#54](https://github.com/TheXTrunner/praeteritum_futurum/issues/54)

**Summary:** Automates enchanting-table enchantments, complementing the implemented Anvil Module's item combining and repair.

**Proposed mechanics:**
- Apply enchantments using vanilla Java Edition enchanting rules rather than duplicating anvil operations.
- Explore using vanilla enchanting offers and allowing the player to choose an offer through module configuration.
- Use the vanilla enchanting table mechanics as the reference: offers depend on enchantment power and the enchanting seed, and enchanting normally costs lapis lazuli and player experience levels.

**Open design questions:**
- How can vanilla offer generation and enchantment selection work without an enchanting-table menu or a player's experience seed?
- Should the machine require nearby bookshelves, use another power source, or provide a fixed enchantment level?
- What resource should pay the experience cost, and could experience collected by the Grinder Module be used?
- Should the module enchant books as well as equipment, and how should it select among the available offers?

**Reference:** [Minecraft Wiki: Enchanting table mechanics](https://minecraft.wiki/w/Enchanting_table_mechanics).

### Livestock Care Module

**GitHub Issue:** [#55](https://github.com/TheXTrunner/praeteritum_futurum/issues/55)

**Summary:** Feeds nearby animals to breed or maintain livestock, potentially supplying animals for the Grinder Module.

**Proposed mechanics:**
- Accept animal food through the machine's inventory and feed eligible animals using their vanilla breeding behavior.
- Let players configure which animal types to feed and optionally limit the population or feeding rate.
- Complement the Ejection Module, which already handles shearing and milk collection; focus this concept on feeding and breeding instead.

**Open design questions:**
- Should this be a dedicated module or an additional behavior for the Ejection Module?
- How should the machine identify eligible animals, choose food, and manage pairs, breeding cooldowns, and population limits?
- Should it support only livestock, or any breedable animal with a valid food item?
- How should it coordinate with a Grinder Module without causing unwanted animal deaths or uncontrolled population growth?

### Forester Module

**GitHub Issue:** [#56](https://github.com/TheXTrunner/praeteritum_futurum/issues/56)

**Summary:** Automates tree farming by managing sapling planting, tree growth, harvesting, and replanting in a configured area.

**Proposed mechanics:**
- Focus on the tree growth and harvesting cycle, distinct from crop setups that can already be assembled with the Ejection Module and Block Manipulator.
- Explore using the Block Manipulator for tree harvesting, with the Forester handling the wider planting and replanting workflow.

**Open design questions:**
- How should the module detect when a tree is ready to harvest and define the area it manages?
- How should it handle different tree species, sapling requirements, and tree shapes?
- Should leaf, saplings, and other tree drops be handled by the module or left to existing item collection systems?
- What prevents the module from damaging nearby blocks or harvesting trees outside its configured area?


### More Logistic Modules

**GitHub Issue:** [#6](https://github.com/TheXTrunner/praeteritum_futurum/issues/6)

**Summary:** Modules to handle liquids, piping of items and liquids, and advanced IO/Filter modules.

**Proposed mechanics:**
- Expand automation by utilizing the grid itself as a logistic chain.
- Liquid handling and piping.
- The basic Filter Module currently allows or denies item types and ignores item components and block-entity data. Advanced filters can add richer matching rules, such as tags or selected data components; the exact rule set remains to be decided.
- Advanced IO modules can select which inventory module or redstone activation module receives a push, instead of pushing in all four directions.

#### Entity Inventory Detection

**GitHub Issue:** [#57](https://github.com/TheXTrunner/praeteritum_futurum/issues/57)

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

**Summary:** An exploration-driven equipment upgrade concept that gives the Smithing Table a role beyond automating its occasional vanilla uses.

**Proposed mechanics:**
- Discover upgrade patterns or templates and suitable materials at distinct ruins or anomaly sites.
- Apply recovered patterns and materials to compatible equipment at a Smithing Table.
- Focus upgrades on modest, specific exploration utility rather than a straight power tier or effects that duplicate enchantments.
- Offer different upgrade paths so discoveries give players meaningful equipment choices.

**Open design questions:**
- Should upgrades use custom smithing templates and materials, or build on existing vanilla ingredients?
- What exploration-focused effects fit the system without replacing enchantments or creating simple power creep?
- How should site discoveries map to upgrade options, and should upgrades be permanent or reversible?

### RC Module (Remote Signal) 🔴

**Summary:** A player-configurable module for pairing machines and transmitting redstone signals between them without physical connections. This is a player-facing feature idea for after 1.0.0, not hidden infrastructure for the existing circuit.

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

### Multi-head Piston Module

**GitHub Issue:** [#8](https://github.com/TheXTrunner/praeteritum_futurum/issues/8)

**Summary:** Lets a Machine Framework extend and retract piston heads independently of multiple faces, complementing the existing vanilla piston push/pull support for machines.

**Proposed mechanics:**
- Configure which machine faces have piston heads, with each head controlled by that face's IO or redstone input.
- Use vanilla piston movement rules where appropriate, while allowing multiple heads to move separate structures during the same activation.
- Plan all activated heads against the same starting world state before moving blocks.

**Open design questions:**
- How should overlapping movement plans be resolved, including opposing or perpendicular heads and slime-connected structures?
- How should movement handle block entities, sticky retraction, head state, synchronization, and animation?
- Which face input and movement behaviors should be configurable?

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

### Spawner Module

**Summary:** An open concept for automating mob spawning or producing mob drops; the approach is undecided.

**Possible approaches:**
- Produces selected mob drops directly, without spawning entities.
- Makes the assembled machine function as a spawner that creates selected entities in the world.

**Open design questions:**
- Which approach should the module use, and should it support both?
- How are the mob type and production rate selected or limited?
- What inputs, costs, or conditions should govern production?
- If it spawns entities, how should their behavior, targeting, and drop collection work?
- How does this relate to the Digitalizer concept for configuring or creating spawners: is it an alternative, a prerequisite, or a separate feature?
