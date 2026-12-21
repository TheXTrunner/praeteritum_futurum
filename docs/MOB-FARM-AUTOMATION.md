# Mob Farm Automation Developer Guide

[Documentation index](README.md) | [Architecture guide](ARCHITECTURE.md) | [Player guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Mob-Farm-Automation)

This guide covers the built-in Feeder and Grinder implementations and their shared farm workflow. It is an implementation reference, not a stable add-on API contract. The module items are [`FeederModuleItem`](../src/main/java/com/thextrunner/praeteritum_futurum/item/custom/FeederModuleItem.java) and [`GrinderModuleItem`](../src/main/java/com/thextrunner/praeteritum_futurum/item/custom/GrinderModuleItem.java). Both use module-owned inline panels, defined in [`FeederModulePanel`](../src/main/java/com/thextrunner/praeteritum_futurum/screen/FeederModulePanel.java) and [`GrinderModulePanel`](../src/main/java/com/thextrunner/praeteritum_futurum/screen/GrinderModulePanel.java), with client views in their corresponding `*PanelView` classes.

## Shared architecture and links

Both classes extend `LogisticsModuleItem`, implement `IModulePanelProvider` and `IModuleAnalogOutput`, and store per-module state on the installed module stack. The Machine Framework owns the module grid and shared inventory. Neither module owns a food or catch item handler of its own; the Grinder's internal output buffer is a separate module inventory stored with its stack.

The U/D/L/R direction controls interpret a neighbor by its type:

| Adjacent module | Feeder mode | Grinder mode | Runtime purpose |
|---|---|---|---|
| Inventory Module | `DISABLED` or `FOOD` | `DISABLED` or `CATCH` | Feeder food source or Grinder drop destination |
| I/O Module | `DISABLED` or `ENABLED` | `DISABLED` or `ENABLED` | Enables selected physical I/O faces for the module |

Links default to `DISABLED`. Both modules resolve world points only through an enabled adjacent I/O link and require an empty collision shape at the world position outside the I/O face. The Feeder accepts `OUTPUT` and `OPEN`; the Grinder requires `OPEN` specifically. Both process on the logical server using machine-configured intervals. Livestock queries are bounded by an AABB and then filtered by squared distance from the machine center, producing a three-dimensional spherical range over loaded entities.

The center controls open `ModulePanel` views rather than `ICustomScreenProvider` screens. These are examples of module-specific panel behavior within the common machine UI; see the [module-owned inline panel API](MODULE-API-GUIDE.md#module-owned-inline-panels).

## Feeder behavior

### State and settings

`FeederModuleItem` implements `IModuleAnalogOutput` and owns six species toggles, an individual attraction range, Inventory food links, and I/O point links. Its custom-data keys are `FeederModes`, `FeederIoModes`, `FeederSpeciesMask`, and `FeederAttractionRange`. Species and range are registered as typed settings with IDs `praeteritum_futurum:species_mask` and `praeteritum_futurum:attraction_range`. A missing species mask means no species are selected; a missing range follows `FEEDER_MAX_ATTRACTION_RANGE`. The minimum individual range is 4.

Supported species are Cow (including Mooshrooms), Pig, Sheep, Chicken, Goat, and Rabbit. An Inventory link in `FOOD` mode contributes its corresponding machine inventory slot, and food is selected using `Animal.isFood`. An I/O link contributes unique clear world positions for faces set to `OUTPUT` or `OPEN`.

### Tick flow

`tickModuleInput(...)` runs before redstone gating. If the Feeder's redstone policy pauses normal operation, this callback discovers its feed points and stops selected nearby animals whose current path targets one of them. `tickModule(...)` runs only on the server and at `FEEDER_TICK_RATE` cadence:

1. Resolve linked food inventory slots and feed points; if either set is empty, do nothing.
2. Query loaded animals in range, then restrict the processing candidates to selected supported species.
3. If an eligible animal is already at a feed point, invoke `Animal.mobInteract` with a fake player. Otherwise, assign a navigation target to one eligible animal, unless another selected animal already has a path to this Feeder's points.
4. Feed at most one animal in a pass. Babies are eligible at any local population count; adults must be able to enter love mode and the selected species count must be below `FEEDER_POPULATION_LIMIT`.

Food is decremented only after verifying the behavior: a baby age increased, or an adult newly entered love mode. Baby feeding emits eight `HAPPY_VILLAGER` particles. The population count includes babies and adults of the selected species in the current range snapshot. It blocks additional adult breeding but does not cull a herd or stop independent offspring paths such as chicken eggs.

Global settings are `FEEDER_MAX_ATTRACTION_RANGE` (default 24, 4-64), `FEEDER_POPULATION_LIMIT` (default 24, 2-128), and `FEEDER_TICK_RATE` (default 8, 1-100). Per-Feeder ranges are clamped to 4 through the server maximum.

### Redstone and comparator output

The Feeder supports `IGNORE`, `HIGH`, and `LOW`. Its normal tick is gated by this shared redstone policy. When paused, the input callback still cancels paths to its feed points. Its analog output averages vanilla-style fullness for only the adjacent Inventory Module slots explicitly linked as `FOOD`.

## Grinder behavior

### State and target policy

`GrinderModuleItem` stores `GrinderInventoryModes`, `GrinderIoModes`, `GrinderSpeciesMask`, `GrinderHostileTargetMask`, `GrinderAttractionRange`, `GrinderAdultsToKeep`, and `GrinderOutputBuffer` in module custom data. Both target masks default to zero, so no livestock or hostile types are selected until configured. A missing per-Grinder range follows `GRINDER_MAX_ATTRACTION_RANGE`; the minimum range is 4. A missing adult reserve defaults to two and is bounded from 0 through 64.

Livestock attraction is limited to selected adult Cow, Pig, Sheep, Chicken, Goat, and Rabbit classes. Hostile processing is a whitelist of exact vanilla `Mob` types selected by the panel: Zombie, Husk, Drowned, Zombie Villager, Skeleton, Stray, Wither Skeleton, Creeper, Spider, Cave Spider, Enderman, Witch, Slime, Magma Cube, Blaze, Pillager, Piglin Brute, Vindicator, Evoker, Vex, Ravager, Phantom, Silverfish, Endermite, Shulker, Ghast, Guardian, Elder Guardian, Hoglin, Zoglin, Bogged, Breeze, and Warden. Hostiles are not navigated by the Grinder; only those already at a processing point can be processed. Other entities are not eligible.

Each processing pass requires an enabled I/O link with at least one clear `OPEN` face, a linked `CATCH` Inventory Module, and an empty output buffer. The Grinder supports one catch destination. Its per-module range only affects the livestock query; hostiles are searched locally at processing points. The adult reserve is a per-species minimum within that same range, applies only to selected livestock, and counts adults only. Eligible adults are attracted and processed only while their species count is greater than the reserve; setting **Adults to keep** to 0 disables this protection. When the count falls to the reserve, outstanding paths to this Grinder's processing points are stopped. Babies and hostile mobs are unaffected. Global settings are `GRINDER_MAX_ATTRACTION_RANGE` (default 24, 4-64) and `GRINDER_TICK_RATE` (default 20, 1-100).

### Tick, damage, and item buffering

`tickModuleInput(...)` runs at `GRINDER_TICK_RATE`, independent of the normal redstone processing gate. It drains pending output to the catch slot, refreshes operational status and backlog channels, and stops eligible livestock paths when redstone pauses the Grinder. The normal `tickModule(...)` handles a processing pass:

1. Return if there is no catch destination, if the internal buffer is not empty, or if no clear `OPEN` point is available.
2. Process one selected adult livestock animal already at a point if its species is above the adult reserve, or one exact selected hostile mob already at a point.
3. If no eligible livestock has arrived and none is already traveling to a point, direct one selected adult toward its nearest point if its species is above the reserve. Hostiles are never attracted.

`processMob(...)` uses a fake-player attack and a thread-local `LivingDropsEvent` context restricted to the exact mob being killed. Drops are first staged in a temporary 27-slot handler; the event is canceled only after the complete item-drop set fits. If it does not fit, normal world item drops remain. Experience is not captured, so normal XP orbs appear in the world.

The internal 27-slot handler is created through the machine's persistent module-inventory helper and saved to `GrinderOutputBuffer`. `flushOutputBuffer(...)` attempts insertion into the single linked catch slot. `FilterModuleItem.isItemBlockedByFilters(...)` is checked for each pending stack. Full space or blocked items remain queued, and a non-empty buffer prevents processing another mob.

### Status, redstone, and comparator output

The Grinder synchronizes status through channels 4 and 5. Status IDs represent `READY`, `PROCESSING`, `WAITING_FOR_CATCH`, `OUTPUT_BLOCKED`, `NO_OPEN_FACE`, `REDSTONE_PAUSED`, and `NO_TARGETS`; the backlog channel is the sum of item counts, not occupied slots. Its overlay draws the status light and backlog bar, and the center-button tooltip includes status and count.

The Grinder supports `IGNORE`, `HIGH`, and `LOW`. Pausing gates new processing and cancels selected-adult attraction, but buffered output continues draining. Its `IModuleAnalogOutput` value is vanilla-style fullness of the 27-slot internal output buffer. The center panel separates livestock and hostile target lists from a Settings tab containing the range and adult-reserve sliders.

## Tests and player-facing behavior

[`FeederModuleGameTests`](../src/main/java/com/thextrunner/praeteritum_futurum/gametest/modules/FeederModuleGameTests.java) covers link and setting persistence, feeding and food use, supported species, population limits, attraction target assignment, redstone pausing, and comparator output. [`GrinderModuleGameTests`](../src/main/java/com/thextrunner/praeteritum_futurum/gametest/modules/GrinderModuleGameTests.java) covers defaults and persistence, adult-reserve validation and enforcement, livestock and hostile targets, processing faces, drop capture and buffer sequencing, blocked output, XP, redstone, and comparator behavior.

GameTests verify deterministic server logic, but they do not prove navigation through arbitrary player-built farms. Player setup and troubleshooting are in the [Mob Farm Automation wiki guide](https://github.com/TheXTrunner/praeteritum_futurum/wiki/Mob-Farm-Automation).