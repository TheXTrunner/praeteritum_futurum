# Praeteritum Futurum

[![CurseForge](https://cf.way2muchnoise.eu/short_1774651.svg)](https://www.curseforge.com/minecraft/mc-mods/praeteritum-futurum)
[![Modrinth](https://img.shields.io/modrinth/dt/praeteritum-futurum?label=modrinth)](https://modrinth.com/mod/praeteritum-futurum)

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-blue.svg)](https://minecraft.net)
[![Build](https://github.com/TheXTrunner/praeteritum_futurum/actions/workflows/build.yml/badge.svg)](https://github.com/TheXTrunner/praeteritum_futurum/actions/workflows/build.yml)

Praeteritum Futurum is a modular automation mod for Minecraft 1.21.1 on NeoForge. Build a Machine Framework from interchangeable modules to route items and automate jobs like smelting and crafting. Add a Redstone Module to control compatible parts of your setup, and explore Ruined Outposts to find materials for your machines.

---

## See it in action


![A configured Machine Framework showing its modules and item routes](https://raw.githubusercontent.com/TheXtrunner/praeteritum_futurum/main/docs/images/showcase/machine-framework-layout.png)
![Items moving through a processing setup built with the Machine Framework](https://raw.githubusercontent.com/TheXtrunner/praeteritum_futurum/main/docs/images/showcase/item-processing-loop.gif)

![The Redstone Module activating connected modules through its embedded circuit](https://raw.githubusercontent.com/TheXtrunner/praeteritum_futurum/main/docs/images/showcase/redstone-module-control.gif)
![The Redstone Module's 2D circuit grid](https://raw.githubusercontent.com/TheXtrunner/praeteritum_futurum/main/docs/images/showcase/redstone-module.gif)

![A chain of Machine Frameworks set up as a basic bonemeal farm beside a crop field](https://raw.githubusercontent.com/TheXTrunner/praeteritum_futurum/main/docs/images/showcase/machine-framework-in-world.png)
![The Block Manipulator placing a block from its configured inventory](https://raw.githubusercontent.com/TheXTrunner/praeteritum_futurum/main/docs/images/showcase/block-manipulator-placement.gif)
![A Ruined Outpost standing among trees at night](https://raw.githubusercontent.com/TheXTrunner/praeteritum_futurum/main/docs/images/showcase/ruined-outpost.png)

## Make the machine your own

### Set up one machine for the job

Place modules in the Machine Framework and combine storage, I/O, filters, and processors to suit your base. Start with a small smelting setup, then build out from there. The overview makes item movement, Filter effects, and redstone connections between neighboring modules visible at a glance.

### Give items somewhere to go

I/O Modules connect the machine to nearby inventories, and Filter Modules let you choose which item types pass through a route. Processing modules handle jobs such as smelting, crafting, brewing, and stonecutting.

### Put redstone logic inside the machine

Build a compact 2D circuit in a Redstone Module and use it to control compatible modules or exchange signals through I/O faces. The circuit is vanilla-inspired, not a full simulation of every vanilla redstone behavior.

### Let the machine work with nearby blocks

The Block Manipulator can place blocks from configured inventories or break blocks into configured destinations. Its placement behavior has limits, especially for unusual or modded blocks, so check the [Block Manipulator guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Block-Manipulator) for setup and compatibility details.

### Explore for machine materials

Find Ruined Outposts with the Anomaly Compass, then salvage materials used to craft the Machine Framework and modules. The [Exploration guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Exploration) covers the route from your first discovery to your first machine.

## New to the mod?

Follow the [First Machine walkthrough](https://github.com/TheXTrunner/praeteritum_futurum/wiki/First-Machine) to build a simple automated smelting setup. For more detail, browse the [player wiki](https://github.com/TheXTrunner/praeteritum_futurum/wiki), including its [module guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Modules) and [FAQ](https://github.com/TheXTrunner/praeteritum_futurum/wiki/FAQ).

## Requirements and installation

- **Minecraft:** 1.21.1
- **NeoForge:** Use the version specified for the mod release you download.

1. Install [NeoForge](https://neoforged.net/) for Minecraft 1.21.1.
2. Download the mod from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/praeteritum-futurum), [Modrinth](https://modrinth.com/mod/praeteritum-futurum), or [GitHub Releases](https://github.com/TheXTrunner/praeteritum_futurum/releases).
3. Place the downloaded JAR in your `mods/` folder and launch the game.

## More player guides

- [Getting Started](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Getting-Started)
- [All modules](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Modules)
- [Redstone](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Redstone)
- [Block Manipulator](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Block-Manipulator)
- [Exploration](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Exploration)
- [Frequently asked questions](https://github.com/TheXTrunner/praeteritum_futurum/wiki/FAQ)

## Contributing and development

Contributions, bug reports, and feature requests are welcome.

- [Report a bug or suggest a feature](https://github.com/TheXTrunner/praeteritum_futurum/issues)
- [Join a discussion](https://github.com/TheXTrunner/praeteritum_futurum/discussions)
- [Security policy](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/.github/SECURITY.md)
- [Contributing guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/CONTRIBUTING.md)
- [Documentation index](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/README.md), including the [architecture overview](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/ARCHITECTURE.md), [Module API Guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md), and [Block Manipulator engine guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/BLOCK-MANIPULATOR-ENGINE.md)
- [Changelog](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/CHANGELOG.md)
- [License](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/LICENSE)


