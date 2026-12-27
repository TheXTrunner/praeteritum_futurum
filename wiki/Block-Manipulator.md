# Block Manipulator

The Block Manipulator places blocks from the machine's inventories and breaks blocks in the world. It uses one selected neighboring I/O Module to choose which machine faces to use.

![Two Machine Frameworks with Block Manipulators placing and breaking each other in a loop](images/block-manipulator-shenanigans.gif)

## Set Up the Module

1. Install the Block Manipulator in the machine grid.
2. Place an I/O Module and Inventory Modules in neighboring grid slots. The Block Manipulator has four neighboring positions, so one I/O Module leaves up to three for inventories.
3. Open the machine configuration and click the direction button beside the I/O Module to select it. The button shows `I` when selected. Only one neighboring I/O Module is used at a time. Older module items without a saved selection use the first adjacent I/O Module until you choose one.
4. Click the direction buttons beside Inventory Modules to choose `D` (disabled), `P` (place), or `B` (break). Shift-click to cycle backward. You can assign multiple inventories to either pool.
5. Set the selected I/O Module's world-facing sides:
   - `OUTPUT` places a block at that face.
   - `INPUT` breaks the block at that face.
   - `OPEN` attempts placement first, then breaking at that face. If the target is empty and placement succeeds, the newly placed block may be the block broken immediately afterward in the same pass.
   - `DISABLED` does nothing at that face.

The I/O face settings refer to the machine's physical sides. The Block Manipulator's direction buttons refer to neighboring positions in its module grid.

![Block Manipulator controls in the machine configuration](images/block-manipulator.png)

## Inventory Pools and Operation Rate

All adjacent inventories marked `PLACE` form one source pool. For each placement attempt, the module checks them in machine-grid reading order: top to bottom, then left to right. For a Block Manipulator in the center, that means Up, Left, Right, then Down. It uses the first configured inventory with a block item that can be placed at the target. Inventories marked `BREAK` form a shared destination pool for drops and use the same order. Drops that do not fit remain at the broken block's position.

Adjacent Filter Modules can limit what the Block Manipulator places or breaks. A filter beside the Block Manipulator applies to all operations; a filter beside the selected I/O Module applies to operations through that I/O Module.

For placement, filters beside `PLACE` inventories decide which blocks can be used. If a stack is rejected, the module checks the next source. For breaking, filters match the target block's item type, while filters beside `BREAK` inventories decide whether those inventories can accept its drops. If every break route rejects the target, the block is left untouched. The basic Filter Module matches item types only; it does not inspect item components or block-entity data.

During one pass, the Block Manipulator places at most one block on each enabled I/O face. Multiple Block Manipulators work independently, even when they share an I/O Module, so they can place several blocks in one game tick. This is especially noticeable with blocks that stack, such as scaffolding.

The **Block Module Tick Rate** setting controls the delay between operation attempts. It defaults to 8 game ticks and can be set from 1 to 100. Higher values make the module work less often.

## Redstone Control

The redstone control button in the module overlay has these modes:

- `IGNORE`: run on the normal operation cadence without checking redstone.
- `HIGH`: run while the strongest eligible signal is above zero.
- `LOW`: run while the strongest eligible signal is zero.
- `PULSE`: queue one operation pass for each off-to-on signal edge. Holding the signal on does not repeat the pulse.

A pulse permits one pass across the configured I/O faces, not just one block in total. If the required I/O or Inventory Modules are unavailable, the pulse stays queued until a pass can start. Once a pass starts, the pulse is consumed, even if a target is blocked or no usable block is available. It will not retry when the setup changes; send another pulse to try again. The queue holds up to 64 pulses.

## Placement and Breaking Behavior

The module has special handling for blocks such as doors, beds, candles, sea pickles, snow layers, pink petals, turtle eggs, pointed dripstone, kelp, and scaffolding. It uses a general placement method for other blocks. This does not fully mimic player placement, so blocks with unusual multiblock rules or custom behavior, including modded blocks, may fail or behave differently.

Placement checks support and survival conditions. **Allow Floating Blocks** is off by default. When enabled, it allows a fallback attempt using the block's saved state if normal placement fails. The item is consumed only when placement succeeds.

For ordinary blocks, the module generates drops as if using Silk Touch. It also preserves data for these specific blocks:

- When the Block Manipulator breaks a Machine Framework, its dropped block item keeps the installed modules, internal inventory, and configuration, so the machine can be placed again intact.
- Shulker boxes keep their stored contents.
- Beehives and bee nests use Silk Touch loot so their bees are retained.
- Spawners and trial spawners keep their stored data when collected and can be placed by Survival players; budding amethyst can also be collected.
- Other blocks with stored data follow their normal breaking behavior; that data is not generally copied into the dropped item.
- Protected blocks and selected redstone components are not broken.

For implementation details, handler coverage, and GameTest expectations, see the developer-facing [Block Manipulator engine guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/BLOCK-MANIPULATOR-ENGINE.md).

## Reporting Unexpected Behavior

The special handlers are not an exhaustive compatibility list. If a block places or breaks unexpectedly, report its name or registry ID, what you expected, what happened, and the machine setup and steps needed to reproduce it. Screenshots and relevant log excerpts are helpful.