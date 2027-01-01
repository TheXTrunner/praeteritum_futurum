# Tank Module

![tank-module.png](images/tank-module.png)

The Tank Module stores and transfers one fluid type at a time. It can hold water, lava, experience fluid, and other fluids supported by compatible handlers, but fluids cannot be mixed in one Tank. Each Tank holds up to **8,960 mB**.

A Redstone Module comparator placed at a circuit edge can read the fill level of an adjacent Tank. Tanks in a connected compatible bank report the pooled bank fullness; separate banks and conflicting fluids report independently, from 0 when empty to 15 when full.

A boundary Observer detects when the connected bank's fluid identity changes or its pooled comparator level changes. Tiny transfers within one comparator level do not pulse it.

Other mods can access the Tank through NeoForge's standard fluid-handler capabilities. Without an adjacent fluid filter, it can store fluids from other mods as long as they transfer through the standard fluid-handler API. Tank transfers and Filter sampling support standard item fluid capabilities; containers that cannot expose that capability can be integrated by registering an `IFluidContainerAdapter` through `FluidContainerAdapters` (see the [Module API Guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/MODULE-API-GUIDE.md#fluid-container-adapters)). The Tank preserves the identity of the fluid it receives. The mod's `praeteritum_futurum:experience` fluid is included in the shared `c:experience` tag, which uses **20 mB per XP point**.

## Tank banks

![tank-banks.png](images/tank-banks.png)

Adjacent Tank Modules on the same machine connect into a bank when their nonempty contents are the same fluid. The bank shares the sum of its member Tanks' capacities, and empty adjacent Tanks join that bank. If a connected group already contains different fluids, those modules remain individually accessible and do not pool or mix. Container transfers, manual center-button actions, module routing, and I/O fluid capabilities use the bank; shift-right-click discard on any member Tank discards the whole compatible bank.

When a Tank bank is filled, fluid spreads evenly across the connected Tanks in the lowest installed horizontal run. That run fills before fluid overflows into runs above it. Draining starts with the highest occupied run and keeps the remaining Tanks in that run level before reaching lower runs. Each Tank's saved amount follows this shared level; a leftover millibucket goes to the leftmost Tank in its run. This behaves like communicating vessels without simulating pressure. The same rules apply regardless of which Tank is used to access the bank. Older same-fluid contents are normalized to this layout; conflicting fluids remain separate.

## Recovering Tanks when a machine breaks

Breaking a Machine Framework drops its installed Tank Modules as items with their saved fluid contents, rather than spilling or deleting the fluid. To move a Tank out while keeping the machine intact, empty it first; a Tank with fluid or pending transfer-recovery data cannot be picked up through the module configuration menu.

## Container processing

Configure an adjacent Inventory Module as `INPUT` to supply fluid containers and another as `OUTPUT` to receive the changed containers.

- Standard fluid-handler containers, including water and lava buckets, can be drained into or filled from the Tank. Containers registered through the adapter API use the same path. The changed container is sent to an adjacent Inventory Module configured `OUTPUT`, when the container produces a returned item.
- Bottles o' Enchanting are a special XP conversion: one bottle adds **140 mB** of this mod's experience fluid and returns a Glass Bottle; a Glass Bottle can be filled from **140 mB** of this mod's experience fluid to produce a Bottle o' Enchanting. Other fluids in `c:experience` keep their fluid identity and are not converted into vanilla XP bottles.
- Glass Bottles can be filled from **250 mB** of stored water to make Water Bottles, and Water Bottles can add **250 mB** of water to the Tank and return a Glass Bottle. Other potion types are not treated as water.
- Container processing checks the output filters and available space before changing the Tank or consuming an input. An incompatible container or blocked output is left untouched.

Adjacent Filter Modules can restrict fluid intake for a Tank bank. Open a Filter Module's configuration, hold a filled fluid-capable container on the cursor, and right-click an empty slot to sample its fluid; the container is not consumed or stored. Shift-clicking a filled container from player inventory adds the container item as an item filter instead. Fluid samples display the fluid's animated texture and a tooltip with its name. Whitelist mode accepts only sampled fluids, while blacklist mode rejects them. A filter beside any Tank in a connected bank applies to all fills through containers, I/O, external fluid handlers, and module XP routing. Filters do not block draining.

For manual transfers, open the Tank Module's inline menu and tap its center while holding a compatible fluid container. A normal click processes one container. Shift-click processes as many containers from the held stack as the Tank can complete, returning the changed containers to the player's inventory and dropping any overflow nearby. If the Tank runs out of room or fluid, unprocessed containers remain on the cursor. Automated container processing continues to use linked Inventory Modules.

The **Experience Siphon** provides deliberate player XP transfers through the same center control. Hold it on the GUI cursor and left-click to deposit XP or right-click to withdraw it. A normal click transfers up to **7 XP (140 mB)**; shift-click transfers as much as the player's XP and the connected Tank bank allow. Successful transfers play a randomized XP-orb pickup sound. Transfers use whole XP points, so any remaining amount below 20 mB stays in the Tank. Fluid filters apply to deposits, and the Siphon exchanges only this mod's experience fluid. It can be crafted with one Diamond, two Lapis Lazuli, and two Refined Scrap.

To empty a Tank without a compatible container or fluid-handler destination, shift-right-click the center with an empty cursor. This permanently discards all stored fluid; the action is unavailable while carrying an item.

The Bottle o' Enchanting conversion uses the vanilla average, not a fixed throw yield. A vanilla bottle still awards a random 3–11 XP when thrown.

## Fluid connections

When multiple Tanks in one bank are exposed through an I/O face, the capability presents the bank once with its combined capacity, rather than duplicating the same storage for each adjacent Tank.

Tank Modules store one fluid type at a time. Adjacent I/O Modules can pull fluid from a neighboring block handler with an `INPUT` face or push it to a neighboring handler with an `OUTPUT` face. An `OPEN` face exposes both fill and drain access to external pipes or machines. Machine I/O transfers up to **1,000 mB (one bucket) per transfer pass**. At the default 8-tick I/O interval, that is up to **2,500 mB per second (2.5 buckets per second) per active face**; actual rates depend on what the connected handlers accept. The I/O interval is configurable. External pipes and machines using the fluid capability directly are not limited by this machine-side transfer schedule.

If an external handler accepts or drains a different amount during execution than it reported during simulation, the Machine Framework checks the handlers' observable contents, attempts to return any undelivered fluid, and logs the mismatch. Fluid that still cannot be returned is saved in the linked Tank Module's recovery data and retried when the Tank has room and compatible contents; if it is a different fluid, drain the Tank's current fluid first. Keep the Tank Module installed until its recovery data has been restored. A handler that mutates fluid and then throws without exposing its resulting contents cannot be reconciled exactly.

Fishing, Smelting, Blast, and Smoker Modules can link a Tank Module as an additional `OUTPUT` for their experience. They still need an Inventory Module `OUTPUT` for their item results. If a Tank link is unavailable or full, their XP is released as world orbs. The Catcher can collect those orbs when configured in `XP` or `BOTH` mode.

## Crafting

The Tank Module recipe uses a Cauldron in the center and four Advanced Salvage in the corners.