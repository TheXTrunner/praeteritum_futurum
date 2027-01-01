# Redstone Module

Build vanilla-inspired circuits in the Redstone Module's 9-by-6 grid. Use them for clocks, logic, signal routing, and controlling compatible modules in the same machine. The grid uses Minecraft redstone signals but does not reproduce every vanilla behavior.

For module setup and machine controls, see [[Modules]].

![A Redstone Module circuit controlling a machine](images/redstone-module.gif)

## The Circuit Grid

The grid has 54 component slots: 9 columns by 6 rows. Place redstone items with Config Mode off. The Block Detector and Entity Detector are experimental components. To configure a component without moving it, use either method:

- Hold the rebindable **Configure Redstone Component** key (Left Alt by default) while clicking the component.
- Click the status-light button in the upper-right corner of the title row to turn on persistent Config Mode. While it is on, grid clicks configure components instead of moving them. Hover over the light to see its state and key hint.

![Config Mode toggle in the upper-right corner of the Redstone Module title row](images/redstone-config-toggle.png)

Tooltips show signal strength, inputs, outputs, facing, attachment, or timing where relevant.

When two Redstone Modules are next to each other in the machine grid, signals cross their shared edge only at matching row or column positions. Signal strength follows vanilla weak and strong power rules: weak power can reach repeaters and comparators across the edge, while dust needs strong power.

![The Redstone Module's 9-by-6 circuit grid](images/redstone-grid.png)

## Component Configuration Controls

Use the configure key or turn on Config Mode to use these component actions. The held key only captures clicks that configure a component; other clicks still manage items normally.

| Component | Left-click | Right-click |
|---|---|---|
| Lever | Toggle on or off | Cycle attachment direction |
| Repeater | Cycle delay from 1 to 4 | Rotate facing |
| Comparator | Switch Compare or Subtract mode | Rotate facing |
| Torch | No action | Cycle through nearby supports and standing mode |
| Button | Press | Cycle attachment direction |
| Observer | No action | Rotate watched direction |
| Block Detector | Set target to the held block item; with an empty cursor, clear target and detect any non-air block | Switch sensing side when two I/O Modules are adjacent |
| Item Detector | Set target to the held item; with an empty cursor, clear target and detect any item | Switch sensing side when two Inventory Modules are adjacent |
| Entity Detector (experimental) | Optionally hold a spawn egg to filter by type; with an empty cursor, clear the filter and detect any living entity, including players | Switch sensing side when two I/O Modules are adjacent |
| Signal Source | Open or update its strength editor | No action |

The Signal Source editor has a slider and `-` and `+` buttons for choosing an exact strength from 0 to 15. New Signal Sources start at 0, so they do not power the circuit until changed.

## Components

- **Redstone Dust:** Connects automatically to eligible neighboring components. Signal strength decreases by one when passing from one dust slot to another. The grid chooses the wire shape automatically.
- **Repeater:** Sends a full-strength signal in one direction after its selected delay. One setting is one redstone tick, or two game ticks, so the four settings are 2, 4, 6, and 8 game ticks. A repeater can be locked by a powered repeater or comparator output at its side.
- **Comparator:** Reads its rear input and side inputs. Side wire contributes its current strength; a side repeater or comparator must point into the comparator; strongly powered walls and adjacent redstone blocks also count. Torches and levers do not count directly. A comparator at a circuit boundary can also read the analog output of the machine module directly behind its rear input; if both sources are present, the stronger value is used, not their sum. Compare mode passes the rear strength when it is at least as strong as the side input; Subtract mode outputs the rear strength minus the strongest side input, down to zero. Output changes are scheduled two game ticks later.
- **Redstone Torch:** A standing torch is always on in this grid. An attached torch reads the block or grid border it is attached to and inverts its power state. Attached torches have scheduled transitions and can burn out after repeated rapid toggles.
- **Lever:** A toggleable signal source. When attached to a wall, it also strongly powers that support; it can still power eligible neighboring circuit components.
- **Button:** A momentary signal source. Stone and polished blackstone buttons pulse for 20 game ticks. Wooden buttons pulse for 30 game ticks. The selected support can be a nearby wall or the grid border, or the button can be floor-perched.
- **Observer:** Watches the adjacent slot in its selected direction. A watched change produces a delayed pulse lasting two game ticks. The grid compares a simplified slot state rather than every vanilla block update. At a circuit edge, it can also watch a directly adjacent module that exposes Observer state; see below.
- **Redstone Block:** A constant strength-15 source.
- **Scrap Block wall:** Acts as the grid's abstract wall cell. A powered wall can pass strong power to adjacent dust, but it does not represent every vanilla block's conductivity.
- **Block Detector:** Checks for a selected block, or any non-air block when no target is set, through an adjacent I/O Module's `INPUT` or `OPEN` face. Its signal enters the inner circuit, not the outer edge. At a corner with two adjacent I/O Modules, it stays inactive until you choose which one to sense; see the setup below.
- **Item Detector:** Checks an adjacent Inventory Module's machine-storage slot for any item or a selected item type. Its signal enters the inner circuit, not the outer edge. At a corner with two adjacent Inventory Modules, choose which one to sense.
- **Entity Detector (experimental):** Checks for any living entity, including players, or a selected entity type configured with an available spawn egg, in the block outside an adjacent I/O Module's `INPUT` or `OPEN` face. No egg is needed for unfiltered detection. Its signal enters the inner circuit. At a corner with two adjacent I/O Modules, choose which one to sense. Its behavior and configuration may change.
- **Signal Source:** A custom analog source that emits the chosen strength from 0 to 15.

### Module Comparator Outputs

A comparator at a Redstone Module circuit edge can read the analog output of the module directly behind its rear input. The table lists the built-in module outputs. Values are from 0 to 15 unless noted otherwise.

| Adjacent module | Comparator output |
|---|---|
| Inventory | Vanilla-style fullness of this module's corresponding machine-storage stack. An empty stack is 0; a non-empty stack ranges from 1 to 15 based on its count. |
| Anvil, Blast, Brewing, Cartography, Grindstone, Smelting, Smoker, Stonecutter | Vanilla-style fullness averaged across adjacent Inventory Modules enabled in this module's input/output links. Every enabled inventory slot is included in the average, even when empty. |
| Feeder | Vanilla-style fullness averaged across adjacent Inventory Modules configured as food sources. Empty linked inventory slots are included in the average. |
| Ejection | Vanilla-style fullness averaged across adjacent Inventory Modules configured for `DISPENSE` or `DROP`. `CATCH` links are not included. Empty linked inventory slots are included in the average. |
| Block Manipulator | Vanilla-style fullness averaged across adjacent Inventory Modules enabled in its direction settings. Empty linked inventory slots are included in the average. |
| Crafter | Vanilla-style fullness of its internal ingredient and result inventory, including empty slots in the average. |
| Grinder | Vanilla-style fullness of its internal queued-drop buffer. |
| Filter | Vanilla-style fullness averaged across the 27 configured filter slots. |
| Composter | Current compost level from 0 to 7; a full level 7 reports 8, matching vanilla composter output. |
| Jukebox | The comparator value of the disc currently in its module slot, or 0 when there is no disc. |
| I/O | The strongest current signal reported across its six face channels. |
| Redstone | The strongest current signal across its four circuit edges. |
| Other modules | 0 when the module does not provide an analog output. Add-on modules can implement the experimental `IModuleAnalogOutput` API. |

For fullness-based outputs, the module averages the fullness of the relevant slots and converts it to a vanilla-style 0 to 15 signal. Empty slots count in the average; if all relevant slots are empty, the output is 0. The Redstone Module clamps module outputs to 0 through 15.

In the Machine Mode screen, a small cyan marker appears on the connector between a Redstone Module and an adjacent analog-output module when a boundary comparator is configured to read that module and its current output is nonzero. The marker is separate from the circuit editor and does not change the usual redstone connector displays.

### Boundary Observer Outputs

An Observer at the outer edge of a Redstone Module can watch the directly adjacent machine module when it faces outward across that edge. The observed module must expose Observer state; modules that do not opt in remain invisible to boundary Observers. Built-in observations are:

- Apiary honey becoming ready or being harvested.
- Forester, Ejection, Fishing, and Grinder output queues changing between empty and occupied. Changing queue contents while the queue stays occupied does not pulse again.
- Inventory storage and the Crafter result buffer changing between empty and occupied.
- Composter compost-level changes and Jukebox playback starting or stopping.
- Tank bank fluid identity or pooled comparator-fullness changes. Small fluid transfers that do not change the bank's comparator level do not pulse.
- Catcher item/XP collection, and successful Anvil or Grindstone operations. Attraction alone, rejected collection, or a failed operation does not count.
- Successful Feeder interactions, changed Block Manipulator targets, completed Smelting/Blast/Smoker recipes, Brewing potion transformations, Stonecutter outputs, and Cartography map operations. A blocked or failed operation does not count.

Each observed state change uses the Observer's usual delay and pulse. A Comparator remains the right component for reading a continuously useful analog value such as fullness.

For a corner Block Detector with two adjacent I/O Modules, configure the detector to choose which I/O face to sense. Set that face to `INPUT` and the other to `OUTPUT`, then connect the detector through the circuit to the output edge. Place a repeater or comparator at that edge facing the output I/O Module; a border wire alone does not send a signal through the I/O Module. The detector's tooltip shows its selected sensing side. An `OPEN` face can still participate in feedback. Weak outside dust is ignored at the Redstone Module port, while a repeater or comparator aimed into the face deliberately carries its signal to the matching circuit edge.

For a corner Item Detector with two adjacent Inventory Modules, right-click to select the inventory slot it checks. The detector matches item type, not stack count or item components. With no target item set, any non-empty slot activates it.

For a corner Entity Detector with two adjacent I/O Modules, right-click in Config Mode to select which I/O Module to sense. Set that module's relevant world face to `INPUT` or `OPEN`; an entity in the block just outside the face activates the detector. In Config Mode, left-click while holding a spawn egg to filter by that entity type, or use an empty cursor to clear the filter and detect any living entity, including players. To send the detector's signal outside the machine, route it to a circuit edge and place a repeater or comparator there facing an output I/O Module; a border wire alone does not send the signal through the I/O Module.

## I/O Module and World Redstone

The I/O Module's face settings govern world redstone exchange as well as item transfer:

- **INPUT** reads redstone from that world face and does not emit the circuit output there.
- **OUTPUT** emits the circuit output as weak redstone power and does not read that face as input.
- **OPEN** reads and emits on the same face.
- **DISABLED** does neither.

Each Redstone Module reads world signals only from I/O Modules directly beside it in the machine grid. The I/O Module passes strong or direct signals from its `INPUT` and `OPEN` faces along the circuit edge beside it: above to top, below to bottom, left to left, and right to right. These signals can power dust and components across that edge.

- Directional sources, such as repeaters and comparators, must point into the I/O face. Comparator strength is preserved.
- A powered button or lever attached to the machine's I/O face powers that port at full strength.
- Weak redstone dust outside the machine is ignored. This prevents a circuit output from feeding itself through an `OPEN` face.
- An I/O Module must be directly beside a Redstone Module to provide input to its circuit.

A Redstone Module sends output only from the strong signal at the circuit edge beside its directly adjacent I/O Module. A border wire can light inside the circuit, but it does not power the outside by itself. To send a signal out, place a repeater or comparator at that edge facing the I/O Module. Repeaters send full strength; comparators preserve analog strength. I/O faces set to `OUTPUT` or `OPEN` can expose this deliberate boundary signal as weak power. The machine does not provide direct strong power to the neighboring block.

If multiple Redstone Modules touch the same I/O Module, their matching edge outputs combine using the strongest value. An output-enabled face does not emit when it receives a strong signal equal to or greater than its circuit output; this prevents feedback. Other output-enabled faces can still emit if they are not receiving strong input. Use `INPUT` when a face must never emit, or `OUTPUT` when it must never read a world signal.

## Redstone Control for Modules

![Redstone control button in a module's configuration overlay](images/redstone-control.png)

The redstone button in a supported module's configuration overlay controls when it can work or accept new work:

- **IGNORE:** Run normally without checking redstone. This is the default.
- **HIGH:** Run when the strongest eligible signal is above zero.
- **LOW:** Run when the strongest eligible signal is zero.
- **PULSE:** An off-to-on signal edge triggers or queues one module-specific work pass. Holding the signal high does not trigger another pass; queueing and retry behavior depend on the module.

Available modes depend on the module. A paused processing module keeps its items and progress. Separate I/O transfers may continue. For the Jukebox, redstone gates playlist loading but never interrupts a disc that is already playing. In `PULSE`, each rising edge queues one disc, and the next disc waits for another edge.

The control signal is the strongest of the world inputs from I/O faces set to `INPUT` or `OPEN` and the output from any immediately adjacent Redstone Module. You do not need a Redstone Module to control a module with a world signal. Only modules that support redstone control show this button.

Every module with redstone control lets you choose which adjacent signals to use. Right-click the red badge beside an eligible I/O or Redstone Module to include or ignore that source. This affects redstone control only; it does not change the module's operational route. By default, eligible sources contribute to the signal.

![Red badge used to include or ignore an adjacent redstone source](images/red-badge.png)

The red badge shows whether a neighboring module contributes a control signal. Route markers are separate and show module-defined operational connections; see [[Modules]] for examples.

## Blueprints and Saved Data

Blueprints copy Redstone Module grids, component positions, and saved settings. In Survival, applying one consumes the required clean modules and the exact component items stored in the copied grids; Creative pasting is free. Hold Shift over a Blueprint in your inventory to see missing materials. Active pulses and pending timing transitions are cleared when the Blueprint is applied. See [[Modules]] for the full Blueprint instructions.

![Blueprint containing a saved Redstone Module circuit](images/blueprint.png)

The Data Cleaning recipe removes saved data. When you clean a Redstone Module, its components return to your inventory and any overflow drops nearby. Cleaning a Blueprint removes its saved circuit data.

## Known Limits

- The grid is two-dimensional, with no vertical or stair-step dust paths.
- `WALL` is an abstract component, not a complete simulation of how every block conducts power.
- Wire shapes are selected automatically; the vanilla dot/cross toggle is not available.
- Timed components use Minecraft's scheduled block tick system, but do not reproduce every vanilla update-order detail.
- Signal settling across module boundaries and torch burnout recovery are simplified.
- Other mods cannot currently register custom redstone components; the circuit implementation is internal.
- Two-client synchronization, module isolation, and private-machine access have been tested on a local development server (checks 13.2, 13.3, and 13.12 in the [redstone test guide](https://github.com/TheXTrunner/praeteritum_futurum/blob/main/docs/REDSTONE-TESTS.md)). These checks are not exhaustive multiplayer coverage.

If the module behaves differently from this guide, report it on [GitHub Issues](https://github.com/TheXTrunner/praeteritum_futurum/issues). Include the component layout, what you expected, what happened, and whether you were playing single-player or multiplayer. Screenshots and steps to reproduce the issue are helpful.

## References

- [Minecraft Wiki: Redstone dust](https://minecraft.wiki/w/Redstone_dust)
- [Minecraft Wiki: Redstone mechanics](https://minecraft.wiki/w/Redstone_mechanics)
- [Minecraft Wiki: Redstone repeater](https://minecraft.wiki/w/Redstone_Repeater)
- [Minecraft Wiki: Redstone comparator](https://minecraft.wiki/w/Redstone_Comparator)
- [Minecraft Wiki: Redstone torch](https://minecraft.wiki/w/Redstone_Torch)
- [Minecraft Wiki: Button](https://minecraft.wiki/w/Button)
- [Minecraft Wiki: Observer](https://minecraft.wiki/w/Observer)