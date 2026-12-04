# FAQ

Common questions about Praeteritum Futurum.

## General

### What is Praeteritum Futurum?

A modular automation mod for Minecraft. Instead of dozens of specialized machines, you build custom machines by placing modules in a single Machine Framework block.

### How do I install the mod?

Install NeoForge for Minecraft 1.21.1, download the latest JAR from [GitHub Releases](https://github.com/TheXTrunner/praeteritum_futurum/releases), place it in your mods folder, and launch the game. See [[Getting-Started]] for details.

### Where can I get help?

- [Report bugs](https://github.com/TheXTrunner/praeteritum_futurum/issues) on GitHub Issues
- [Ask questions](https://github.com/TheXTrunner/praeteritum_futurum/discussions) on GitHub Discussions

## Machine Framework

### How do I place modules?

Right-click the Machine Framework with the **Yool wrench** to place modules in the grid. Right-click normally to open the machine UI.

### How do I configure modules?

Left-click a module in the machine UI to open its configuration. Use the direction buttons to point at adjacent inventory slots for input, output, etc. Left-click cycles forward; shift-click cycles backward.

### What are the direction buttons?

Each direction button (U/D/L/R) cycles through modes: DISABLED, INPUT, OUTPUT... They tell the module which adjacent inventory slots to use for its work.

### How do blueprints work?

Blueprints are crafted from paper and refined scrap. Shift-right-click a machine to copy its configuration, then right-click an empty machine you can modify to paste it. In Survival, pasting consumes the required **clean** modules and every component item stored inside copied Redstone Modules. Hold Shift while hovering over the Blueprint in your inventory to see missing materials. Creative pasting is free. Circuit layouts and durable settings are copied, but active pulses and pending timing transitions are cleared.

Place a configured module or Blueprint alone in any crafting grid to clear its saved data. Cleaning a Redstone Module returns its components to your inventory and drops any overflow nearby.

### What is the Public/Private toggle?

The Public/Private setting is a work in progress. Visitors can open a private machine and use its operational storage and processing slots, but only its owner or a server operator can change configuration, install or remove modules, or toggle the setting. Processing and configured I/O continue while private. This is not complete world protection: Yool pickup and Blueprint pasting have separate owner/operator checks, Block Manipulators collect only public machines, and pistons can still move private machines. The privacy feature is still being developed, so its interaction rules may evolve. See [[Modules]] for details and share feedback through the linked GitHub Issues page.

### Can pistons move the Machine Framework?

Yes. The Machine Framework is the only block entity this mod adds piston-movement support for. Its modules, stored items, and configuration are preserved during supported pushes and sticky retractions. If a required position is unavailable, or a move would also move another block entity, the move is aborted before it begins. Other blocks keep their own piston behavior.

### How do IO modules work?

I/O Modules connect your machine to external chests and hoppers. Place an I/O Module next to an Inventory Module, then configure its faces to point at the external block. Items transfer automatically at the configured tick rate. The same face settings control redstone: INPUT reads world power, OUTPUT exposes the machine's circuit output as weak power, OPEN does both, and DISABLED does neither. See [[Redstone]] for circuit input routing and other details.

### How do I use the Redstone Module?

Place redstone components in its 9-by-6 grid, then hold the rebindable Configure Redstone Component key (Left Alt by default) while clicking to configure them without moving the items. You can also click the small status-light button in the upper-right of the title row to keep Config Mode on. The [Redstone guide](Redstone) explains controls, component timing, module control, I/O behavior, and known limits.

## Modules

### Which modules are available?

See [[Modules]] for a complete list of all processing, logistics, and special modules.

### Can I create custom modules?

Yes. The mod has an experimental, unsettled API for third-party modders, with no backward-compatibility guarantee yet. See the [Module API Guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md) for details.

### What modules are planned?

There is no fixed public release roadmap. Check [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues) for proposed features and current work.

## Exploration

### How do I find Ruined Outposts?

Use the Anomaly Compass. Right-click to look at the nearest structure, sneak and right-click to cycle between targets. See [[Exploration]] for more details.

### What are salvage blocks?

Salvage blocks spawn in Ruined Outposts. Mine them with a pickaxe to get Salvage Scrap, or use the Salvage Cutter to get Refined Scrap and Strange Artifacts. You can craft 9 Salvage Scrap into a Scrap Block, then craft the block back into 9 Salvage Scrap.

## Configuration

### Can I change how the mod works?

Yes. Mod settings are stored in `config/praeteritum_futurum-common.toml` after the first launch. The file groups settings for machine behavior, loot, and world generation, with descriptions beside the options. Note that the Ruined Outpost spawn-rate setting only affects newly created worlds.

## Tips

- Start with a simple setup: one processing module and a few inventory modules
- Use blueprints to copy working configurations to new machines
- Check module directions if something isn't working
- The Yool wrench is needed for both machine building and general block rotation
