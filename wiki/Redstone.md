<!--suppress ALL -->
# Redstone Module

The Redstone Module lets you build vanilla-inspired circuits inside a 9-by-6 grid. Use it for clocks, logic, signal routing, and controlling compatible modules in the same machine. The grid works with Minecraft redstone signals, but it does not model every vanilla behavior.

For module setup and machine controls, see [[Modules]].

## The Circuit Grid

- The grid has 9 columns and 6 rows, for 54 component slots.
- Place redstone items into the grid with Config Mode off. The item stays in its slot while you configure it.
- Hold the rebindable **Configure Redstone Component** key (Left Alt by default) while clicking to configure a component without switching modes. The small status light in the upper-right of the title row lights up while configuration is active.
- Click the status-light button to toggle persistent Config Mode; while it is on, grid clicks configure components instead of moving items. Hover the button for its current state and key hint.
- Tooltips show signal strength, inputs, outputs, facing, attachment, or timing where relevant.
- Adjacent Redstone Modules in the same machine share a metaphorical one-block wall. Signals cross only at matching row or column positions and follow vanilla-style weak/strong power: weak power can reach repeaters and comparators across the wall, while dust on the other side requires strong power.

## Component Configuration Controls

Use the held configure key or turn on Config Mode to use these component actions. The held key only captures clicks that perform a configuration action, so other clicks continue to manage items normally.

| Component | Left-click | Right-click |
|---|---|---|
| Lever | Toggle on or off | Cycle attachment direction |
| Repeater | Cycle delay from 1 to 4 | Rotate facing |
| Comparator | Switch Compare or Subtract mode | Rotate facing |
| Torch | No action | Cycle through nearby supports and standing mode |
| Button | Press | Cycle attachment direction |
| Observer | No action | Rotate watched direction |
| Block Detector | Set target to the held block item; with an empty cursor, clear target | Switch sensing side when two I/O Modules are adjacent |
| Signal Source | Open or update its strength editor | No action |

The Signal Source editor has a slider and `-` and `+` buttons for choosing an exact strength from 0 to 15. New Signal Sources start at 0, so they do not power the circuit until changed.

## Components

- **Redstone Dust:** Connects automatically to eligible neighboring components. Signal strength decreases by one when passing from one dust slot to another. The grid chooses the wire shape automatically.
- **Repeater:** Sends a full-strength signal in one direction after its selected delay. One setting is one redstone tick, or two game ticks, so the four settings are 2, 4, 6, and 8 game ticks. A repeater can be locked by a powered repeater or comparator output at its side.
- **Comparator:** Reads its rear input and side inputs. Side wire contributes its current strength; a side repeater or comparator must point into the comparator; strongly powered walls and adjacent redstone blocks also count. Torches and levers do not count directly. Compare mode passes the rear strength when it is at least as strong as the side input; Subtract mode outputs the rear strength minus the strongest side input, down to zero. Output changes are scheduled two game ticks later.
- **Redstone Torch:** A standing torch is always on in this grid. An attached torch reads the block or grid border it is attached to and inverts its power state. Attached torches have scheduled transitions and can burn out after repeated rapid toggles.
- **Lever:** A toggleable signal source. When attached to a wall, it also strongly powers that support; it can still power eligible neighboring circuit components.
- **Button:** A momentary signal source. Stone and polished blackstone buttons pulse for 20 game ticks. Wooden buttons pulse for 30 game ticks. The selected support can be a nearby wall or the grid border, or the button can be floor-perched.
- **Observer:** Watches the adjacent slot in its selected direction. A watched change produces a delayed pulse lasting two game ticks. The grid compares a simplified slot state rather than every vanilla block update.
- **Redstone Block:** A constant strength-15 source.
- **Scrap Block wall:** Acts as the grid's abstract wall cell. A powered wall can pass strong power to adjacent dust, but it does not represent every vanilla block's conductivity.
- **Block Detector (experimental):** Checks for a selected block through an adjacent I/O Module's `INPUT` or `OPEN` face. Along one circuit edge, it automatically uses the adjacent I/O Module. In a corner with two adjacent I/O Modules, right-click anywhere on the detector while configuring to switch which one it senses; a new detector stays inactive until you choose. Its signal still enters both available inner circuit neighbors, and it does not directly power either outer edge.
- **Signal Source:** A custom analog source that emits the chosen strength from 0 to 15.

For a corner detector that reads from one I/O Module and signals another, right-click anywhere on the detector while configuring to select its sensing side, set that I/O face to `INPUT`, and set the other face to `OUTPUT`. Wire the detector through the circuit to the output edge, then place a repeater or comparator at that border facing the output I/O Module. A border wire alone does not send its signal through the I/O Module. The tooltip shows the chosen sensing side. An `OPEN` face can still participate in feedback. Weak outside dust is ignored at the Redstone Module port; a repeater or comparator aimed into the face deliberately brings its output into the matching circuit edge.

## I/O Module and World Redstone

The I/O Module's face settings govern world redstone exchange as well as item transfer:

- **INPUT** reads redstone from that world face and does not emit the circuit output there.
- **OUTPUT** emits the circuit output as weak redstone power and does not read that face as input.
- **OPEN** reads and emits on the same face.
- **DISABLED** does neither.

Each Redstone Module reads world signals only from I/O Modules directly beside it in the machine grid. An adjacent I/O Module passes strong/direct world signals from its configured `INPUT` and `OPEN` faces along the full circuit edge matching its grid position: above to top, below to bottom, left to left, and right to right. Like strong power crossing between Redstone Modules, this can power dust and components across the matching edge. Directional sources such as repeaters and comparators must point into the I/O face, and comparator strength remains analog. A powered button or lever attached to the machine's I/O face also powers that port at full strength. Weak outside redstone dust is excluded so the machine's output cannot sustain itself through an `OPEN` face. An I/O Module that is not beside that Redstone Module cannot feed its circuit. The former behavior that broadcast one machine-wide signal to every circuit edge was an old implementation artifact, not intended behavior.

For output, each Redstone Module sends only the strong boundary output from the circuit edge facing its directly adjacent I/O Module. A border wire can light inside the circuit, but it does not by itself power the outside. To intentionally send a signal through the I/O Module, place a directional repeater or comparator at that circuit edge facing outward; repeaters send full strength and comparators preserve analog strength. The I/O Module can expose that deliberate output on its world faces set to `OUTPUT` or `OPEN`. A face does not emit when its incoming strong signal is equal to or stronger than the circuit output, preventing same-face feedback; sibling output-enabled faces can still emit a deliberate boundary output if they are not themselves receiving strong input. If multiple Redstone Modules touch the same I/O Module, their matching strong edge outputs combine using the strongest value. The machine provides weak redstone power, not direct strong power into the neighboring block.

`OPEN` reads and emits on the same world face. Strong/direct world signals can enter through it and power the matching circuit edge, including its dust. A lit border wire does not itself emit through the I/O Module; use a boundary repeater or comparator when you deliberately want to carry the signal back outside. If the signal entering a face is equal to or stronger than a deliberate boundary output, it is not emitted back through that face. Sibling `OUTPUT` or `OPEN` faces can carry a deliberate boundary output when they are not themselves receiving strong input. Weak outside dust is excluded from Redstone Module circuit input, preventing weak dust from directly sustaining an output. Use `INPUT` for a face that must never emit, or `OUTPUT` for one that must never read.

## Redstone Control for Modules

The redstone button in a supported module's configuration overlay controls whether its normal module tick runs:

- **IGNORE:** Always run. This is the default.
- **HIGH:** Run when the strongest eligible signal is above zero.
- **LOW:** Run when the strongest eligible signal is zero.
- **PULSE:** On the Ejection Module and Block Manipulator, queue one operation pass when the signal changes from off to on. Holding the signal on does not repeat the pulse.

Most processing modules support `IGNORE`, `HIGH`, and `LOW`; the Ejection Module and Block Manipulator also support `PULSE`, while the Jukebox does not use this control. A paused processing module keeps its items and progress; separate I/O transfers may continue.

For Block Manipulator setup and how one pulse applies across its configured IO faces, see [[Block-Manipulator]].

Control signals combine world input from I/O faces set to `INPUT` or `OPEN` with the facing edge signal from any immediately adjacent Redstone Module. A Redstone Module is not required for simple world-signal control. The basic Filter, I/O, Inventory, Redstone, and Jukebox modules do not have this control button.

## Blueprints and Saved Data

Blueprints can copy Redstone Module grids, component positions, and durable settings. Applying a Blueprint in Survival consumes the required clean module items and the exact component items stored in the copied Redstone Module grids. Hold Shift over a Blueprint in your inventory to see missing materials. Creative pasting is free. Active pulses and pending timing transitions are cleared when the Blueprint is applied. See [[Modules]] for the full Blueprint workflow.

The Data Cleaning recipe removes saved custom data. When cleaning a Redstone Module, its embedded components return to your inventory; any items that do not fit are dropped nearby. Cleaning a Blueprint removes its saved circuit data.

## Known Limits

- The grid is two-dimensional. It has no vertical or stair-step dust paths.
- `WALL` is one abstract component, not a complete simulation of every block's power behavior.
- Wire shape selection is automatic; the vanilla manual dot/cross toggle is not implemented.
- Timed components use Minecraft's scheduled block tick system, but the grid does not reproduce every vanilla update-order detail.
- Shared module boundaries settle in a bounded number of rounds. Torch burnout recovery is also a simplified model.
- Custom redstone components cannot currently be registered by other mods. The circuit implementation is internal.
- Two-client synchronization, module isolation, and private-machine access have been manually tested on a local development server (checks 13.2, 13.3, and 13.12 in the contributor test guide). This is limited testing, not exhaustive multiplayer compatibility coverage.

If you encounter behavior that differs from this guide, report it on the [GitHub Issues page](https://github.com/TheXTrunner/praeteritum_futurum/issues) with the component layout, expected and actual result, and whether it happened in single-player or multiplayer. A screenshot or steps to reproduce the issue are helpful.

## References

- [Minecraft Wiki: Redstone dust](https://minecraft.wiki/w/Redstone_dust)
- [Minecraft Wiki: Redstone mechanics](https://minecraft.wiki/w/Redstone_mechanics)
- [Minecraft Wiki: Redstone repeater](https://minecraft.wiki/w/Redstone_Repeater)
- [Minecraft Wiki: Redstone comparator](https://minecraft.wiki/w/Redstone_Comparator)
- [Minecraft Wiki: Redstone torch](https://minecraft.wiki/w/Redstone_Torch)
- [Minecraft Wiki: Button](https://minecraft.wiki/w/Button)
- [Minecraft Wiki: Observer](https://minecraft.wiki/w/Observer)