# FAQ

Common questions about Praeteritum Futurum.

## General

### What is Praeteritum Futurum?

Praeteritum Futurum is a modular automation mod for Minecraft. Build custom machines by combining modules in a single Machine Framework block.

### How do I install the mod?

Install NeoForge for Minecraft 1.21.1, download the latest JAR from [GitHub Releases](https://github.com/TheXTrunner/praeteritum_futurum/releases), place it in your mods folder, and launch the game. See [[Getting-Started]] for details.

### Where can I get help?

- [Report a bug on GitHub](https://github.com/TheXTrunner/praeteritum_futurum/issues).
- [Ask a question on GitHub](https://github.com/TheXTrunner/praeteritum_futurum/discussions).

## Machine Framework

### How do I place modules?

Right-click the Machine Framework while holding a **Yool** to open its configuration screen, then place module items in the grid. Right-click empty-handed to open the information screen.

### What else can the Yool do?

Right-click a Machine Framework with the Yool to open its configuration screen. Sneak and right-click to pick up the machine with its contents and configuration intact, subject to its access rules. On other supported directional blocks, right-click to rotate them. The Yool skips orientations where a block would not survive; it also leaves double chests, beds, doors, extended pistons, piston heads, and moving piston blocks unchanged. Hoppers cycle through their six facings, including up and down.

The general directional-block rotation setting can be disabled in the mod configuration. Hopper facing changes use a separate interaction and remain available when that setting is off.

### How do I configure modules?

Left-click a module in the machine interface to open its configuration. The controls and available modes depend on the selected module. Left-click a direction button to cycle forward; Shift-click to cycle backward.

### What are the direction buttons?

On modules that use grid directions, U/D/L/R buttons configure neighboring module slots. Other modules use direction buttons for different settings, such as the I/O Module's physical machine faces. See [[Modules]] for each module's available modes.

### How do blueprints work?

Craft a Blueprint from paper and Refined Scrap. Shift-right-click a configured machine to copy its setup, then right-click an empty machine you can modify to paste it. In Survival, pasting consumes the required **clean** modules and the component items stored in copied Redstone Modules. Creative pasting is free. Hold Shift while hovering over the Blueprint in your inventory to see missing materials. Circuit layouts and saved settings are copied, but active pulses and pending timing transitions are cleared.

To clear saved data, place a configured module or Blueprint by itself in a crafting grid. Components inside a Redstone Module return to your inventory; any overflow drops nearby.

### What is the Public/Private toggle?

The Public/Private setting is still being developed, and its rules may change. On a private machine, visitors can use storage and processing slots, but only the owner or a server operator can change its configuration, install or remove modules, or change the setting. Processing and configured I/O continue while the machine is private.

This setting is not complete world protection. Yool pickup and Blueprint pasting have separate owner/operator checks, Block Manipulators collect only public machines, and pistons can still move private machines. See [[Modules]] for details or share feedback on [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues).

### Can pistons move the Machine Framework?

Yes. The Machine Framework is the only block this mod supports for piston movement. Supported piston pushes and sticky-piston pulls preserve its modules, stored items, and configuration. A move is canceled if there is not enough space or if another block that needs to keep its data would have to move too. Other blocks use their normal piston behavior.

### How do I/O Modules work?

I/O Modules connect to nearby block inventories, such as chests and hoppers, and to automation-accessible entity inventories, such as chest minecarts, hopper minecarts, and chest boats. Place an I/O Module beside an Inventory Module and set its physical faces toward the inventories you want to use. It checks for a block inventory first, then an automation-accessible entity inventory at that position. Transfers happen at the configured interval.

The same face settings control redstone: `INPUT` reads world power, `OUTPUT` emits the machine's circuit signal as weak power, `OPEN` allows both, and `DISABLED` blocks both. See [[Redstone]] for details about circuit input and output.

### How do I use the Redstone Module?

Place redstone components in its 9-by-6 grid. Hold the rebindable **Configure Redstone Component** key (Left Alt by default) while clicking to configure a component without moving it, or click the status-light button in the upper-right of the title row to keep Config Mode on. The [Redstone guide](Redstone) covers component controls and timing, I/O behavior, module control, and known limits.

## Modules

### Which modules are available?

See [[Modules]] for a complete list of all processing, logistics, and special modules.

### Can I create custom modules?

Yes. The mod has an experimental, unsettled API for third-party modders, with no backward-compatibility guarantee yet. See the [Module API Guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md) for details.

### What modules are planned?

There is no fixed public release roadmap. See the [module ideas](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-IDEAS.md) for proposals, and [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues) for current work.

## Exploration

### How do I find Ruined Outposts?

Use the Anomaly Compass. Right-click to view the nearest structure, then sneak and right-click to cycle between targets. See [[Exploration]] for more details.

### What are salvage blocks?

Salvage blocks are found in Ruined Outposts. Mine them with a pickaxe or use the Salvage Cutter to collect materials. See [[Exploration]] for what each block drops. You can craft 9 Salvage Scrap into a Scrap Block, then break it back down into 9 Salvage Scrap.

## Configuration

### Can I change how the mod works?

Yes. After the first launch, settings are stored in `config/praeteritum_futurum-common.toml`. The file groups options for general behavior, machines, loot, and world generation, with descriptions beside each setting. Some useful options are:

- **Yool rotation:** general directional-block rotation is enabled by default and can be disabled; Hopper facing changes remain available.
- **I/O transfer interval:** 8 game ticks by default; configurable from 1 to 100.
- **Redstone evaluation interval:** 5 game ticks by default; configurable from 1 to 100.
- **Block Manipulator:** operation interval defaults to 8 game ticks (range 1 to 100); floating-block fallback is off by default.
- **Feeder Module:** the server maximum attraction range defaults to 24 blocks, and each Feeder can be set to a lower range from its center-button panel. The local per-species population limit defaults to 24 animals and processing interval to 8 ticks. See [[Mob-Farm-Automation]] for setup and limits.
- **Grinder Module:** the server maximum livestock attraction range defaults to 24 blocks, and each Grinder can be set to a lower range. Attraction, processing, and output checks run every 20 ticks by default. Hostile mobs are not attracted; they must be funneled to an enabled `OPEN` face. See [[Mob-Farm-Automation]].
- **Anvil repair cost:** `0` means no maximum; `40` matches the vanilla cost limit.
- **Debug logging:** verbose logging is off by default.
- **Husk sand drops:** enabled by default, with configurable chance and amount.
- **Ruined Outpost spawn rate:** configurable, but changes only affect newly created worlds.

## Tips

- Start with a simple setup: one processing module and a few Inventory Modules.
- Use Blueprints to copy a working setup to another machine.
- If something is not working, check the module directions and connections.
- Use a Yool to open the machine configuration screen and rotate supported directional blocks.
