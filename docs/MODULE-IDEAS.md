# Module Ideas

This is a public pool of module concepts and open design questions, not a committed roadmap or promise that every idea will ship. The sections distinguish ideas by planning horizon, not by mechanic type: pre-1.0.0 concepts may be selected for any 0.x release, while post-1.0.0 ideas remain deferred until afterward. Pre-1.0.0 proposals generally focus on automating existing vanilla mechanics, but may also include custom systems or complex extensions. Ideas may change; check [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues) for proposals being actively tracked and the changelog for implemented features.

---

## Pre-1.0.0 Ideas

These are candidates for exploration before 1.0.0, generally focused on automating existing vanilla Minecraft mechanics. This is a planning group, not a committed release sequence; item order does not imply priority.

### Trader Module

**GitHub Issue:** [#12](https://github.com/TheXTrunner/praeteritum_futurum/issues/12)

**Summary:** Configurable module that inputs emeralds and outputs traded items.

**Proposed mechanics:**
- Requires capturing a villager (somehow) to be placed inside the machine as an item.
- Detects a job station through an IO slot or adjacent module acting as a station.
- Allows rerolling trades with a single button.

**Notes:** Complex implementation, requires villager capture mechanics (digitalizer) and job station detection(check how block detector works, alternatively we can just put the work station in an inventory/module slot adjacent to it).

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
- What resource should pay the experience cost?
- Should the module enchant books as well as equipment, and how should it select among the available offers?

**Reference:** [Minecraft Wiki: Enchanting table mechanics](https://minecraft.wiki/w/Enchanting_table_mechanics).

### Fluid/Block Interaction Module

**GitHub Issue:** [#14](https://github.com/TheXTrunner/praeteritum_futurum/issues/14)

**Summary:** A module that creates products from the mix of fluids and blocks.

**Proposed mechanics:**
- Pulls fluids from tank modules to interact with items in inventory slots.
- Examples: lava + water = obsidian, water + blue ice = packed ice, etc.
- Stone/cobblestone generator automation(lava + water setting).
- Infinite water source(water + water).
- Lava generator (dripstone + lava interaction)

### Note Block Module

**GitHub Issue:** [#19](https://github.com/TheXTrunner/praeteritum_futurum/issues/19)

**Summary:** Automates note block music playing, allowing machines to play melodies via configured sequences.

**Proposed mechanics:**
- Related to [#16](https://github.com/TheXTrunner/praeteritum_futurum/issues/16) (Jukebox Module, released v0.1.3)
- Note blocks have 12 pitches + 15 instrument types: UI for configuring sequences will need to be intuitive
- How does a player input a melody? (e.g., a "score" item, a config screen with a piano roll, or detecting adjacent note block patterns?)
- Does the module physically place note blocks, or simulate the sound server-side?
- Tempo/rate control: how fast does it cycle through notes?
- Can multiple Note Block modules sync to play harmonies?

**Notes:** Will hook into the Redstone Module's circuit system for programmable melody sequences. Note blocks are a vanilla Minecraft mechanic.

### Crop Farming Module (working name: Farmhand)

**Summary:** Tends a defined crop plot by harvesting mature crops and replanting them, without acting as a general-purpose block breaker.

**Proposed mechanics:**
- Work only inside an explicitly bounded or otherwise clearly selected plot. Harvest supported mature crops, leave immature plants and farmland alone, and never process unrelated blocks.
- Use each crop's normal harvest drops and route them through configured machine inventories. Replant from valid input items or eligible harvested drops, according to a clearly defined rule.
- Let crops grow through ordinary world ticks; do not imply that the module accelerates growth unless that becomes a separately designed feature.
- Provide an extension point for modded crops whose maturity, harvest, or planting behavior is not covered by a shared vanilla rule.

**Open design questions:**
- How does a player mark the plot, and what are the maximum dimensions and work-per-tick limits?
- Which vanilla crops are supported first, and how are crops with distinct harvest or replant behavior handled?
- Does the module replant only from harvested drops, use a dedicated input inventory, or let players choose either policy?
- Is a dedicated Farmhand module worth its own configuration, or would a crop-specific mode on the Block Manipulator be simpler without making that module too general-purpose?
- How should the module handle mixed crops, missing seeds, full outputs, and crops that need special placement conditions?

**Notes:** The appeal is controlled harvesting and replanting, not faster crop growth. Vanilla crop growth depends on random ticks and conditions such as light and farmland, while existing farm designs can already automate harvesting and replanting with villagers or redstone. This should offer a safer, more compact setup rather than simply increase yield. See [Minecraft Wiki: Crop farming](https://minecraft.wiki/w/Tutorial:Crop_farming) and the [1.21.1 CropBlock mappings](https://mappings.dev/1.21.1/net/minecraft/world/level/block/CropBlock.html).

### Weather Module

**Summary:** Requests rain or thunderstorms for the machine's configured level, with rain and thunderstorm behavior independently enabled or disabled in configuration.

**Proposed mechanics:**
- Let configuration choose whether the module may request rain, thunderstorms, or neither; define precedence when both options are enabled, since a thunderstorm includes precipitation.
- Keep weather control level-wide rather than presenting it as a local machine effect. Rain may appear as snow in cold biomes, and thunderstorms can have broader world effects such as lightning.
- Preserve the normal weather cycle unless a deliberate, separately designed behavior says otherwise; disabling an option should not silently change a world gamerule.

**Open design questions:**
- Does the module request weather once, hold a selected state for a bounded duration, or keep requesting it while enabled? When it stops, does the natural weather cycle resume, and should it ever clear weather already in progress?
- Which level or dimension does it control, and how should multiple Weather Modules with conflicting settings interact?
- What activation cost, cooldown, redstone control, and multiplayer or server-owner safeguards are appropriate for a machine that changes shared world weather?
- Should cold-biome snowfall and thunderstorm side effects be accepted as vanilla outcomes, or should the module support fewer states to keep its purpose predictable?

**Notes:** Java weather distinguishes clear, rain, and thunder states, and weather commands can specify a duration. Rain and thunder are not simply a local effect, so the duration, target level, and behavior when configuration is disabled need to be explicit. See [Minecraft Wiki: Weather](https://minecraft.wiki/w/Weather), [Minecraft Wiki: `/weather`](https://minecraft.wiki/w/Commands/weather), and the [1.21.1 `ServerLevel` mappings](https://mappings.dev/1.21.1/net/minecraft/server/level/ServerLevel.html) and [`WeatherCommand` mappings](https://mappings.dev/1.21.1/net/minecraft/server/commands/WeatherCommand.html).

### More Logistics Modules (Advanced Custom Logistics)

**GitHub Issue:** [#6](https://github.com/TheXTrunner/praeteritum_futurum/issues/6)

**Summary:** Modules to handle liquids, piping of items and liquids, and advanced IO/Filter behavior beyond hopper-like vanilla automation.

**Proposed mechanics:**
- Expand automation by utilizing the grid itself as a logistic chain.
- Add a Piping Module that behaves like an Inventory Module while applying configurable item-flow logic to transfers through the machine grid.
- Piping Modules should respect connected Filter Modules, so filters can constrain which items are allowed through a route.
- Add liquid handling and piping; define whether fluid routes share the item-flow model or need separate rules.
- The basic Filter Module currently allows or denies item types and ignores item components and block-entity data. Advanced filters could add richer matching rules, such as tags or selected data components; the exact rule set remains to be decided.
- Advanced IO modules could select which inventory module or redstone activation module receives a push, instead of pushing in all four directions.
- Keep configuration interactions consistent across advanced logistics modules: directional slots use the usual controls for connecting adjacent modules, while the center button opens that module's own configuration. For example, an Advanced Filter opens the filter screen with its advanced matching options, and an IO Module opens the usual six-face configuration.
- Use each module's center-button configuration for its own logistics behavior, such as the Piping Module's item-flow rules, without replacing the shared directional connection controls.

### Experience Catcher and Storage

**Summary:** Collects nearby experience orbs and stores their value for later use instead of automatically awarding it to a nearby player.

**Open design questions:**
- How is stored experience represented, capped, and inserted, withdrawn, or transferred by players and other modules?
- What are the collection range and full-storage behavior, and how can experience be conserved across transfers, saves, chunk unloads, and multiplayer interaction?
- Which Minecraft 1.21.1 experience-orb behavior and NeoForge APIs apply? Verify them from project sources before implementation rather than assuming or overriding vanilla pickup behavior.

### Self-Destruct Module

**Summary:** Immediately detonates its Machine Framework when triggered, making the machine act like instant TNT.

**Proposed mechanics:**
- Requires a Redstone Module circuit to send a signal directly to the Self-Destruct Module; any signal strength detonates it, while an I/O Module input alone cannot trigger it.
- Detonates without a fuse, with the power of a normal TNT explosion. The blast destroys the Machine Framework's contents, including installed modules and stored items, without dropping them.

### Multi-head Piston Module (Vanilla Piston Extension)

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

## Post-1.0.0 Ideas

These remaining concepts are deferred until after 1.0.0 because of scope, complexity, or unresolved design. Some propose custom systems, while others extend vanilla mechanics; their order does not imply priority.

### Artificer Monolith and Third-Tier Machine Framework (post-1.0.0 endgame proposal)

**Summary:** An endgame progression candidate for the post-1.0.0 exploration expansion, reconstructing Artificer technology through a large-scale Machine Framework assembled from several machines and specialized components.

**Proposed mechanics:**
- Tie construction to exploration, an underground resource, and stored anomaly energy, while keeping these requirements out of basic machines and ordinary automation.
- Make assembly a deliberate, multistep process. Decide the required site or preparation, component machines, resource and energy costs, assembly order, and whether existing machines are incorporated or remain independently usable.
- Coordinate the third-tier monolith with the Advanced Framework and advanced custom logistics as a later progression step, not as the same release milestone. Networked machines could contribute storage, throughput, or specialized functions without proximity alone granting endgame capabilities.
- Revisit the Weather Module alongside this advanced framework work. Vanilla 1.21.1 shares weather data across dimensions, so decide between one coordinated world state and a custom dimension-scoped system rather than assuming ordinary per-dimension weather calls are independent.

**Open design questions:**
- What useful capabilities define the third tier, and how should it differ from the Advanced Framework and existing machines?
- How do the monolith, advanced logistics, Brain Module progression, underground resource, and anomaly energy fit together without making one rare discovery block progression?
- How should multiblock validation, synchronization, chunk boundaries, dismantling, and recovery preserve machine state and inventories?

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

### RC Module (Remote Signal)

**Summary:** A player-configurable module for pairing machines and transmitting redstone signals between them without physical connections. This is a player-facing feature idea for after 1.0.0, not hidden infrastructure for the existing circuit.

**Proposed mechanics:**
- Two RC modules can be paired to transmit signals across distance without wire.
- Frequency-based channels allow multiple pairs to operate independently.
- Supports both momentary (pulse) and toggle (latch) signal modes.
- Configurable range limit for balance.

**Notes:** Will hook into the Redstone Module's circuit system for signal transmission logic. Pairing and frequency channel state will need to be stored per-module.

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

**Notes:** Color Mix fuel consumption will scale with the number of patterns on the source banner, similar to how the brewing module tracks fuel levels.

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
- How should mob-type selection and spawner configuration work alongside other machine features?
