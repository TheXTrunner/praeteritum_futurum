# Apiary

![bee.png](images/bee.png)

The Apiary lets nearby bees use a Machine Framework as their home. It stores up to three bees and automatically gathers honey as nectar-bearing bees leave. Its recipe uses one Beehive and four Refined Scrap.

## Set Up the Apiary

1. Install the Apiary in a Machine Framework.
2. Install an I/O Module in a neighboring grid slot. Configure at least one clear world-facing side on that I/O Module as `OPEN` so bees have an entrance.
3. Keep bees without an existing hive within the Apiary's nearby search area. They will target the machine and enter through an available opening. Bees leave only when their hive behavior allows it, such as during clear daytime conditions.
4. Install neighboring Inventory Modules and configure the Apiary's links as `INPUT` for harvesting tools and `OUTPUT` for products.
5. Put glass bottles or shears in an enabled input inventory and make sure an output inventory can accept the resulting product.

![apiary.png](images/apiary.png)

The machine overview's connection marker shows a configured I/O link, while its flow indicators show configured inventory routes. Hover over the Apiary module in the normal machine overview to see its current bee count and honey level; the connection and flow indicators themselves do not show this state.

## Harvest Honey

Bees that return carrying nectar raise the Apiary's honey level as they leave. When it reaches level five, the Apiary uses an input glass bottle to produce a Honey Bottle, or uses shears to produce three Honeycombs. The glass bottle is consumed; shears take one durability damage instead of being consumed. Successful harvesting resets the honey level, and the product is sent to a configured output inventory.

If multiple input inventories are configured, the Apiary checks them in machine-grid reading order: top-to-bottom, then left-to-right. For a centrally placed Apiary, that means Up, Left, Right, then Down. It uses the first input with a usable tool whose product can be accepted by an output inventory, so place bottles or shears in the earlier link when you want that product to take priority.

The Apiary needs at least one configured input link and one output link to harvest. If the output cannot accept the product, harvesting waits. Keep the I/O entrance clear so bees can enter and leave.

## Limits

The Apiary currently uses Minecraft `Bee` hive behavior. Compatibility with other mods' bee species is not guaranteed. The colony and honey level belong to the Apiary module itself, not the Machine Framework's general inventory.