# Quick Start: Your First Machine

Build a basic smelting machine in Survival. By the end, you'll have a setup that automatically smelts furnace-compatible items in the Machine Framework.

## What You'll Build

A simple smelting setup uses four modules:

- **Inventory Module** - stores furnace-compatible items (input)
- **Inventory Module** - stores fuel
- **Smelting Module** - smelts furnace-compatible items
- **Inventory Module** - collects the smelted output

## Step 1: Craft the Machine Framework

Craft a Machine Framework block. This is the base of each machine; modules fit into its grid to create custom setups.

![Crafting recipe for the Machine Framework](images/quickstart-framework-block.png)

## Step 2: Place the Machine Framework

Place the base Machine Framework block, then right-click it empty-handed to open its information screen. It has 27 module slots arranged like a chest inventory: 9 columns by 3 rows. The Advanced Framework shows all 54 positions together in a 6×9 grid; see [[Advanced-Framework]].

![Machine Framework placed in the world](images/quickstart-framework-placed.png)
![Empty Machine Framework interface](images/empty-machine.png)

## Step 3: Place the Modules

Right-click the framework while holding a **Yool** to open its configuration screen, then place the module items in the grid. For this setup, you'll need:

- **3 Inventory Modules** - for storing items and fuel
- **1 Smelting Module** - for smelting

Arrange them in the grid. For example:

```
[Inventory] [Smelting] [Inventory]
   (input)    (process)  (output)
```

Place the third Inventory Module in another slot next to the Smelting Module. It will hold the fuel.

![Inventory and Smelting Modules installed in the machine grid](images/quickstart-modules-placed.png)

## Step 4: Open the Machine Interface

Right-click the Machine Framework without the Yool to open its information screen. You should see the modules you installed.

![Machine interface showing the installed modules](images/quickstart-machine-ui.png)

## Step 5: Configure the Smelting Module

Left-click the Smelting Module to open its configuration. Its direction buttons connect it to neighboring Inventory Modules and assign each one a role. This module uses `INPUT`, `FUEL`, and `OUTPUT`; other modules have their own modes.

The Smelting Module accepts the same recipes as a regular furnace, so it can process more than ores. The Blast Module uses blasting recipes, while the Smoker Module uses smoking recipes.

- Set the link beside the input inventory to **INPUT**.
- Set the link beside the fuel inventory to **FUEL**.
- Set the link beside the output inventory to **OUTPUT**.

Left-click a direction button to cycle through `DISABLED`, `INPUT`, `FUEL`, and `OUTPUT`. Shift-click to cycle backward.

![Smelting Module configured for input, fuel, and output](images/quickstart-module-configured.png)
![Machine with the smelting setup configured](images/configured-machine.png)

## Step 6: Load Items and Fuel

- Open the input Inventory Module and add furnace-compatible items, such as iron ore.
- Open the fuel Inventory Module and add coal or another valid fuel.
- Leave the output Inventory Module empty so it can collect the results.

## Step 7: Run the Machine

Once the modules are configured and stocked, the Smelting Module starts automatically. Its progress indicator shows the current operation, and finished items appear in the output Inventory Module.

![Smelting setup running with its progress indicator](images/quickstart-machine-running.png)

## Understanding the Basics

### How Module Connections Work

Direction buttons connect a module to neighboring slots and assign each slot a role. Common modes include:

- **INPUT** - pull items from this slot
- **OUTPUT** - send items to this slot
- **DISABLED** - ignore this slot

Other modules may have their own modes. For example, the Smelting Module also uses `FUEL`, while the Stonecutter uses `INPUT` and `OUTPUT`.

### Connect to Nearby Inventories

To move items between a machine and nearby inventories, use an **I/O Module** connected to an Inventory Module. The Machine Framework has six physical faces: Up, Down, Left, Right, Front, and Back.

- Set an I/O face to `INPUT` to pull items from an adjacent inventory, or `OUTPUT` to push items to one.
- The I/O Module checks for a block inventory first, then an automation-accessible entity inventory at that position. A block inventory takes priority if both are present. Supported examples include chest minecarts, hopper minecarts, and chest boats.
- I/O face settings also control redstone: `INPUT` reads world power, `OUTPUT` emits the machine's circuit signal as weak power, `OPEN` allows both, and `DISABLED` blocks both directions.

See the [Redstone guide](Redstone) to learn how adjacent Redstone Modules receive world signals and control compatible modules.

## Next Steps

Once you're comfortable with this basic setup, try:

- **Add a Filter Module** - control which items pass through by setting whitelists or blacklists.
- **Chain processing modules** - connect a Smelting Module to a Stonecutter Module for multistep processing, or use multiple Composter Modules to process items in parallel.
- **Use Blueprints** - copy your working configuration to other machines. In Survival, bring the required clean modules and any components stored in Redstone Modules.
- **Try redstone control** - see [[Redstone]] for circuits, I/O signals, and controlling processing modules.
- **Try other modules** - see [[Modules]] for all available options.

![Machine setup with Composter and Filter Modules](images/composter-setup.png)

## Tips

- Start simple. A single processing module with the inventory modules it needs is enough to learn the basics.
- Use the blueprint system to save configurations you like. In Survival, applying a Blueprint consumes the required clean modules and any Redstone components stored in its copied circuits. Hold Shift over the Blueprint to see missing materials.
- Private access is a work-in-progress feature: visitors can use operational item slots but cannot change configuration. Owners and server operators can configure private machines; its interaction rules may evolve, so see [[Modules]] for current details and how to share feedback.
- If something isn't working, check that your module directions are set correctly and point to the right slots.
