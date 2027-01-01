# Ejection Module

The Ejection Module uses items through dispenser-style actions, drops them through configured I/O faces, and can collect eligible returns. Craft it with one Dispenser and four Refined Scrap.

## Set Up the Module

1. Install the Ejection Module in a Machine Framework.
2. Install Inventory Modules in neighboring grid slots. Set their Ejection links to `DISPENSE` or `DROP` to supply items, and optionally set one link to `CATCH` to receive eligible returns.
3. Install a neighboring I/O Module, enable its link on the Ejection Module, and set its world-facing sides to `OUTPUT` or `OPEN` where you want items used or dropped. `INPUT` and `DISABLED` faces are not ejection directions.
4. Put the items to use or drop in the connected source inventories. Keep the target space beyond each enabled I/O face clear for behaviors that need it.

![ejection.png](images/ejection.png)

The link buttons beside the Ejection Module control its connections to neighboring modules. The I/O Module's face settings separately control which sides interact with the world. The Ejection Module can use several enabled I/O routes at once. Its source inventories are checked in machine-grid reading order; see [[Modules]] for the shared inventory priority rule. Only one Inventory Module can be assigned to `CATCH`, and the machine grid provides up to four adjacent module connections in total.

## Choose a Mode

- **`DISPENSE`** runs the dispenser action registered for the item. Vanilla actions include launching projectiles, placing or using items, and interacting with compatible targets. Dispenser actions added by other mods can also work. If an item has no active dispenser action, it is dropped instead.
- **`DROP`** sends an item from the source inventory toward an enabled I/O face. If a `CATCH` inventory can accept it, the item goes there directly; otherwise, it drops into the world. `DROP` items are not added to the return queue.
- **`CATCH`** selects the Inventory Module that receives eligible returns from dispenser actions and special interactions. It is a destination, not an item source.

## Special Animal Interactions

The Ejection Module handles a few animal interactions directly:

- Empty buckets can milk cows, including Mooshrooms, and goats.
- Empty bowls can collect mushroom stew or suspicious stew from adult Mooshrooms.
- An item that grants a suspicious-stew effect, such as a flower, can be used on an adult brown Mooshroom. After it accepts the item, a bowl collects suspicious stew with that effect. The next bowl produces mushroom stew until another effect item is used.

Milk and stew go to the configured `CATCH` inventory when possible. If it cannot accept them, they are queued when the return buffer has room; any remaining overflow drops toward the configured I/O face.

Buckets returned by `DISPENSE` depend on how the dispenser action produces them. When a water bucket places water, its returned empty bucket goes to `CATCH` when configured; without `CATCH`, it stays in the source slot. When an empty bucket picks up water, the resulting water bucket goes to `CATCH` when configured; without `CATCH`, it goes into available machine storage, and anything that cannot fit is dropped. Only items created by the current use are routed to `CATCH`; it does not collect older item entities nearby.

## Returns, Filters, and the Catch Queue

Adjacent Filter Modules can restrict items taken from a source or accepted by `CATCH`. A rejected source item stays in its inventory. A returned item rejected by a filter remains in the world.

If an eligible return does not fit in `CATCH`, the Ejection Module saves it in an internal queue and tries again later. It pauses new ejections while the queue drains. If the queue fills, any further overflow remains in the world. `DROP` items that do not fit directly in `CATCH` are dropped rather than queued.

A boundary Observer can detect when this return queue changes from empty to occupied or from occupied to empty. Adding or removing items while it remains occupied does not trigger another pulse.

## Redstone Control

The Ejection Module supports `IGNORE`, `HIGH`, `LOW`, and `PULSE` control. `PULSE` queues one work pass for each off-to-on signal edge; holding the signal high does not repeat it. The red badges beside eligible I/O and Redstone Modules control which neighbors contribute to its signal. See [[Redstone]] for the shared redstone rules.

For the full module list and shared machine setup rules, see [[Modules]].