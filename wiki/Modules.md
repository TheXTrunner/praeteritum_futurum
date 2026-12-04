# Modules

All modules that can be placed in the Machine Framework's 27-slot grid.

## Processing Modules

Modules that transform items over time. Each uses direction buttons to point to adjacent inventory slots.

| Module | Description | Available Modes |
|--------|-------------|-----------------|
| **Smelting Module** | Furnace-style smelting with fuel support | INPUT, FUEL, OUTPUT |
| **Blast Module** | Faster ore and metal smelting (100-tick cook time) | INPUT, FUEL, OUTPUT |
| **Smoker Module** | Faster food cooking (100-tick cook time) | INPUT, FUEL, OUTPUT |
| **Stonecutter Module** | Instant stonecutter recipes | INPUT, OUTPUT |
| **Composter Module** | Turn items into bone meal | INPUT, OUTPUT |
| **Grindstone Module** | Disenchant items or repair equipment | INPUT, OUTPUT |
| **Cartography Module** | Use cartography table recipes | INPUT, OUTPUT |
| **Anvil Module** | Use anvil recipes | INPUT, OUTPUT |
| **Brewing Module** | Use brewing stand recipes | POTION, INGREDIENT |
| **Jukebox Module** | Play music discs with playlist support | QUEUE, SHUFFLE |

### Mode descriptions

Each processing module declares its own slot modes. Common modes include INPUT and OUTPUT; special modes belong to their owning module classes:

- **INPUT** - pull items from this slot
- **OUTPUT** - send results to this slot
- **FUEL** - pull fuel from this slot (smelting, blasting, smoking only)
- **POTION** - pull potions to brew from this slot (brewing only, up to 3 slots)
- **INGREDIENT** - pull brewing ingredients and fuel (Blaze Powder) from this slot (brewing only, 1 slot; Blaze Powder is auto-detected as fuel when the brewer is out of fuel)
- **QUEUE** - play discs in order from the connected IO module (jukebox only)
- **SHUFFLE** - play discs in random order from the connected IO module (jukebox only)

Any direction not yet assigned to a mode will simply be ignored.

## Logistics Modules

Modules that manage item flow, filtering, and storage.

| Module | Description | Available Modes |
|--------|-------------|-----------------|
| **Inventory Module** | Internal item storage within the framework | None (simple storage) |
| **IO Module** | Directional item routing and world-redstone input/output | INPUT, OUTPUT, OPEN, DISABLED |
| **Filter Module** | Whitelist/blacklist by item type; ignores item components and block-entity data | None (configured via screen) |
| **Ejection Module** | Eject items with vanilla dispenser behavior or direct drops, with an optional catch slot | DISPENSE, DROP, CATCH |
| **Block Manipulator** | Place blocks from configured inventories and break blocks through a selected IO Module | PLACE, BREAK (inventory links) |

### Mode descriptions

- **IO Module** - the configuration shows 6 buttons, each representing one physical face of the machine block. These settings route both items and redstone signals:
  - **Up** - the top face of the machine
  - **Down** - the bottom face of the machine
  - **Left** - the left face relative to the machine's front
  - **Right** - the right face relative to the machine's front
  - **Front** - the front face of the machine (the side with the block facing)
  - **Back** - the back face of the machine
  - Each face can be set to a mode independently:
    - **INPUT** - pull items from adjacent inventories and accept redstone from that world face
    - **OUTPUT** - push items to adjacent inventories and emit the circuit output as weak redstone power from that face
    - **OPEN** - allow item and redstone signals in both directions
    - **DISABLED** - no item or redstone transfer on that face
    - Faces not yet assigned will simply be ignored

- **Ejection Module** - direction buttons connect the module to adjacent Inventory Modules and assign their slots:
  - **DISPENSE** - use the item's vanilla dispenser behavior (for example, arrows shoot and snowballs throw). Items without a registered dispenser behavior fall back to a direct drop, which can still be routed into CATCH. Container items returned by a behavior, such as an empty bucket, go back into the machine's inventories; overflow is dispensed.
  - **DROP** - eject one item as a world item entity toward the selected I/O face. If the configured CATCH slot accepts it, the item is routed there directly instead.
  - **CATCH** - designate one inventory slot to receive eligible item entities created by DISPENSE behaviors or items routed directly from DROP. Filters and available compatible space apply; rejected or excess items remain in the world. For example, a DISPENSE behavior that shears a sheep can produce wool for the CATCH slot.
  - Directions not yet assigned will simply be ignored.
  - Adjacent Filter Modules can restrict items taken from a source inventory or accepted by a CATCH inventory. A filter beside the Ejection Module or its selected IO Module applies across its routes; rejected items stay in their source inventory or remain as world drops.

## Block Manipulator

The Block Manipulator places blocks from adjacent Inventory Modules and breaks world blocks into configured inventories, using an adjacent IO Module to choose target faces. See the [[Block-Manipulator]] guide for setup, inventory pooling, redstone control, and compatibility details.

## Redstone Module

The Redstone Module provides a 9-by-6 circuit grid with vanilla-inspired components, timed behavior, and signal connections to the world through I/O Modules. Hold the rebindable Configure Redstone Component key (Left Alt by default) for quick configuration, or click the small status-light button in the upper-right of the title row to keep Config Mode on. The Block Detector is experimental. See [[Redstone]] for component behavior, controls, I/O signal routing, and known limits.

## Redstone Control

The control button in a module's machine configuration overlay sets how its normal tick responds to redstone:

- **IGNORE** - run normally, without checking redstone. This is the default.
- **HIGH** - run while the strongest eligible signal is above 0.
- **LOW** - run while the strongest eligible signal is 0.
- **PULSE** - available on the Ejection Module and Block Manipulator; queue one operation pass for each off-to-on signal change. A held signal does not retrigger it.

Most processing modules support IGNORE, HIGH, and LOW; the Ejection Module and Block Manipulator also support PULSE, while the Jukebox does not use this control. A paused processing module keeps its progress and items; I/O transfers are a separate machine phase and can continue.

Control signals combine the strongest world input from I/O faces set to INPUT or OPEN with the facing-edge output of any immediately adjacent Redstone Module. No redstone component grid is needed for simple direct world-signal control. The basic Filter, I/O, Inventory, Redstone, and Jukebox modules do not use this control button.

## How Modules Work

- Use the Yool Wrench to install or remove modules in the Machine Framework grid.
- Right-click the Machine Framework normally to open its UI, then left-click a module to configure its direction buttons (U/D/L/R) to point to adjacent module slots.
- Use IO modules to connect to external inventories (these extract and push items from/to adjacent inventory modules)
- Use Filter modules to control which items pass through
- Mix and match to create custom automation pipelines

## Private Machines (Work in Progress)

The Machine Framework's public/private setting currently locks configuration, not normal machine use. The privacy feature is still being developed, and its interaction rules may evolve. This is not complete world protection; feedback is welcome on the [GitHub Issues page](https://github.com/TheXTrunner/praeteritum_futurum/issues).

- On a private machine, only its owner or a server operator can change configuration, install/remove modules, or toggle the public/private setting. Creative mode alone does not bypass the lock.
- Other players can still open the machine UI and insert or extract items through operational storage and processing slots. Redstone component grids, Filter rules, and other configuration slots remain protected.
- The machine keeps processing and configured I/O transfers while private. Yool pickup and Blueprint pasting on private machines use separate owner/server-operator checks. The Block Manipulator collects only public machines. Pistons can still move private machines.

## Blueprint System

Copy configurations across machines without reconfiguring each module:

- **Copy:** Shift-right-click a configured machine with a blank blueprint to save its layout and module settings.
- **Paste:** Right-click an empty machine you can modify with a filled blueprint. In Survival, it consumes the required clean module items and the exact items stored inside Redstone Module grids. Creative pasting is free. A failed paste should leave both the machine and inventory unchanged.
- **Reset:** Place a configured module or blueprint by itself in any crafting grid to clear its saved data with the Data Cleaning recipe. Components inside a Redstone Module return to your inventory, with overflow dropped nearby.

The normal Blueprint tooltip summarizes its contents. Hold Shift over it in your inventory to see only the materials you are missing, including embedded redstone components. Circuit layouts and durable settings are copied, but in-progress pulses and pending timing transitions are cleared when pasted.

## More Information

- [[FAQ]] - Common questions about modules and configuration
