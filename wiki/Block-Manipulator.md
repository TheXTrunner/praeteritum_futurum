# Block Manipulator

The Block Manipulator places blocks from the machine's internal inventories and breaks blocks in the world. It works through one selected adjacent IO Module, so the IO face settings decide where placement and breaking happen.

## Set Up the Module

1. Install the Block Manipulator in the machine grid.
2. Place an IO Module and Inventory Modules in neighboring grid slots around it. The module has four neighboring grid positions. If one is used for the IO Module, up to three can be used for inventories.
3. Open the machine configuration. Click the direction button beside the IO Module to select it; the button shows `I` when selected. Only one adjacent IO Module is used at a time. Existing module stacks without a saved selection use the first adjacent IO Module until you select one explicitly.
4. Click the direction buttons beside Inventory Modules to choose `D` (disabled), `P` (place), or `B` (break). Shift-click cycles backward. You can configure multiple inventories for either pool.
5. Configure the selected IO Module's world-facing sides:
   - `OUTPUT` places a block at that face.
   - `INPUT` breaks the block at that face.
   - `OPEN` attempts placement first, then breaking at that face. If the target is empty and placement succeeds, the newly placed block may be the block broken immediately afterward in the same pass.
   - `DISABLED` does nothing at that face.

The IO face directions are physical sides of the machine. The Block Manipulator's direction buttons instead refer to neighboring positions in the machine's module grid.

## Inventory Pools and Operation Rate

All adjacent inventories marked `PLACE` form one source pool. For each placement attempt, the module finds the first configured inventory containing a block item. All adjacent inventories marked `BREAK` form one destination pool for block drops. If a drop does not fit in any configured break inventory, the remainder is dropped at the broken block's position.

Adjacent Filter Modules can restrict these operations. A filter beside the Block Manipulator applies to all of its operations, while a filter beside the selected IO Module applies to every operation through that IO. For placement, filters beside a `PLACE` inventory decide whether that inventory's block item can be used; the module skips rejected stacks and checks the next source. For breaking, filters match the target block's item type, and filters beside each `BREAK` inventory decide whether that inventory can receive the block's drops. If every break route rejects the target, the block is left untouched. The basic Filter Module matches item types only; it does not inspect item components or block-entity data.

The Block Manipulator does not place multiple blocks into the same IO face during one pass, but multiple enabled IO faces can each be processed in that pass. Separate Block Manipulators are also independent, so each can process a shared IO Module. This is why a machine with multiple manipulators can place more than one block during a game tick; stacking blocks such as scaffolding can make the result especially visible.

The machine's Block Module Tick Rate setting controls how many game ticks pass between operation attempts. Its default is 8 ticks, and its range is 1 to 100. Increasing it slows operations and reduces how often the module attempts work.

## Redstone Control

The control button in the module overlay supports:

- `IGNORE`: run on the normal operation cadence without checking redstone.
- `HIGH`: run while the strongest eligible signal is above zero.
- `LOW`: run while the strongest eligible signal is zero.
- `PULSE`: queue one operation pass for each off-to-on signal edge. Holding the signal on does not repeat the pulse.

A pulse permits one pass across the configured IO faces, not one block globally. If the required IO or adjacent Inventory Modules are unavailable, the pulse remains queued until a pass can be attempted. Once a pass starts, the pulse is consumed even if a target is blocked or a placement inventory has no usable block; it will not retry later when the setup changes. Send another pulse to try again. The queue is capped at 64 pulses.

## Placement and Breaking Behavior

The placement engine has dedicated logic for selected cases such as doors, beds, candles, sea pickles, snow layers, pink petals, turtle eggs, pointed dripstone, kelp, and scaffolding. Other blocks use generic state-based placement. The engine is not a full simulation of player placement, so blocks with unusual multiblock rules or custom placement behavior, including modded blocks, can fail or behave differently.

Placement checks support and survival conditions. The Allow Floating Blocks setting is off by default; enabling it permits a fallback placement attempt with the block's saved state when the normal placement path fails. The item is consumed only after a successful placement.

For ordinary blocks, the module generates drops using a Silk Touch loot context. It also has specific pickup and data-preservation exceptions:

- Machine Framework blocks preserve their machine data.
- Shulker boxes keep their stored contents.
- Beehives and bee nests use Silk Touch loot so their bees are retained.
- Spawners and trial spawners can be collected with their block-entity data and placed by Survival players; budding amethyst can also be collected.
- Other block entities follow their normal breaking behavior; their data is not copied into the block item by a general rule.
- Protected blocks and selected redstone components are skipped.

For implementation details, handler coverage, and GameTest expectations, see the developer-facing [Block Manipulator engine guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/BLOCK-MANIPULATOR-ENGINE.md).

## Reporting Unexpected Behavior

The special handlers are not an exhaustive compatibility list. If a block places or breaks unexpectedly, report its name or registry ID, what you expected, what happened, and the machine setup and steps needed to reproduce it. Screenshots and relevant log excerpts are helpful.