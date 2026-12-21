# Module API Guide for Third-Party Modders

[Documentation index](README.md) | [Project README](../README.md) | [Contributing guide](../CONTRIBUTING.md)

This guide walks through creating custom modules for the **Praeteritum Futurum** Machine Framework. Modules are items placed in its 27-slot grid, each providing specialized functionality (smelting, filtering, IO control, etc.). Start with dependency setup, then choose direct interface composition or a base class according to the behavior and UI your module needs. The guide targets third-party mod developers familiar with Java, Gradle, and NeoForge.

> **API status: experimental and unsettled.** The extension surface described here is still being designed and has not been declared stable. There is currently no backward-compatibility or deprecation-period guarantee: documented types, method signatures, and behavior may change incompatibly or be removed between releases. Where practical, breaking changes will be called out in release notes or updated documentation, but add-on authors should expect to review and adapt their code as the mod evolves. Do not infer API stability from a type being `public`, appearing in this guide, or being accepted by a dependency version range.

---

## Table of Contents

1. [Prerequisites & Dependency Setup](#1-prerequisites--dependency-setup)
2. [Base Classes](#2-base-classes)
3. [API Interfaces](#3-api-interfaces)
4. [Adjacent Module Detection](#4-adjacent-module-detection)
5. [Module Data Channels](#5-module-data-channels)
6. [Creating a Processing Module](#6-creating-a-processing-module)
7. [Creating a Logistics Module](#7-creating-a-logistics-module)
8. [Creating a Base Module](#8-creating-a-base-module)
9. [Registration](#9-registration)
10. [Textures](#10-textures)
11. [Data Tags](#11-data-tags)
12. [Network Packets](#12-network-packets)
13. [Example: Complete Module](#13-example-complete-module)
14. [Creating a Custom Brewing Module](#14-creating-a-custom-brewing-module)
15. [Inline Overlay System](#15-inline-overlay-system)
16. [Module Object Storage & Cleanup](#16-module-object-storage--cleanup)
17. [Module Implementation Checklist](#module-implementation-checklist)

---

## 1. Prerequisites & Dependency Setup

Before creating a module, your mod needs to depend on Praeteritum Futurum.

### Adding the Dependency in `build.gradle`

The project does not publish artifacts to a public Maven repository. For local development, place the mod JAR in the add-on project libs directory and declare it as a dependency:

```groovy
dependencies {
    compileOnly files("libs/praeteritum-futurum-<version>.jar")
    runtimeOnly files("libs/praeteritum-futurum-<version>.jar")
}
```

### Declaring the Dependency in `neoforge.mods.toml`

Tell NeoForge that your mod requires Praeteritum Futurum. Set the version range to releases your add-on has actually tested with. This example pins the latest published release, `0.4.0`; update it to match the releases you test. `0.5.0` is in development, so use that version only when testing against a local development build, and update the add-on's declared range when it becomes available. An open-ended upper bound lets NeoForge accept later releases, but does not establish that your add-on is compatible with them.

```toml
[[dependencies.your_mod_id]]
    modId="praeteritum_futurum"
    type="required"
    versionRange="[0.4.0]"
    ordering="NONE"
    side="BOTH"
```

### Current Extension Surface

These are the current documented extension points for custom modules:

- `com.thextrunner.praeteritum_futurum.api.module.*` (module interfaces and mode types)
- `com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem`
- `com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem`
- `com.thextrunner.praeteritum_futurum.item.custom.LogisticsModuleItem`

The interfaces and base classes are complementary options, not a required inheritance chain. They are experimental and are not a stable compatibility contract.

### Choosing an extension path

- **Direct `Item` composition:** Use public interfaces such as `IModuleTickHandler`, `IModuleIoHandler`, `IItemHandlerModule`, `IModuleSettingProvider`, and `IModuleAnalogOutput` when you need those specific roles without the built-in overlay or direction-control behavior. The [lifecycle and IO section](#module-lifecycle-and-io-participation) and [add-on-shaped composition example](#add-on-shaped-composition-example) demonstrate this path.
- **A module base class:** Extend `BaseModuleItem` when you need the standard inline overlay, direction controls, redstone helpers, or the `getModuleFlowIndicators()` hook. Choose `ProcessingModuleItem` or `LogisticsModuleItem` when their processing or logistics conventions fit; see [Base Classes](#2-base-classes).
- **A larger inline view:** Use the generic [module-owned panel extension](#module-owned-inline-panels) for a substantial configuration view hosted inside the Machine Framework screen. It is separate from the compact overlay provided by `BaseModuleItem`.
- **A dedicated configuration screen:** Use the menu and screen contracts described under [API Interfaces](#3-api-interfaces) when the module needs its own container menu or full screen.

Some examples also integrate directly with implementation-facing types, including `MachineFrameworkBlockEntity`, `GenericModuleConfigMenu`, and `GenericModuleConfigScreen` in the `block.entity` and `screen` packages. These types are not independently promised as stable API; their signatures and behavior may change as the framework evolves. Avoid depending on them unless your module needs that integration, and expect to update your add-on when they change.

---

## 2. Base Classes

There are three optional base classes you can extend, depending on your module's purpose. A module does not have to inherit from this hierarchy to implement the public interfaces described in this guide.

### `BaseModuleItem`
**Root of the built-in module base-class hierarchy.** Use this if your module needs its common overlay and module-grid interaction behavior but does not fit the processing or logistics patterns.

- Provides: overlay rendering, click handling, slot hiding, face modes, tick hooks, adjacent module detection, overlay slot index management, NBT helpers
- Constructor: `public BaseModuleItem(Properties properties)`
- Key methods to override:
  - `renderModuleOverlay()` - draws visual indicators on the module slot
  - `getModuleFlowIndicators()` - declares visual-only directional links to neighboring grid slots for the machine overview, including item flow and module effects
  - `handleCustomClick()` - handles clicks on the module's overlay
  - `tickModule()` - dispatched by `MachineFrameworkBlockEntity` on server ticks; redstone-controlled modules can be skipped when their policy denies operation
  - `isInsideOverlay()` - defines the clickable area of the overlay
  - `opensInlineOverlay()` - returns `true` if the module uses inline overlays on the machine screen (default: `false`)
  - `isCloseButton()` - detects clicks on the overlay close button (default: no close button)
  - `toggleDirectionMode()` - server-side handler for direction-button clicks (see [Adjacent Module Detection](#4-adjacent-module-detection))
  - `getAllowedAdjacentModuleTypes()` - declares which adjacent module types this module cares about
- **Overlay slot index:** All modules inherit `getOverlaySlotIndex()` and `setOverlaySlotIndex()` from `BaseModuleItem`. The overlay renderer (e.g., `MachineInfoScreen`) sets the slot index before calling `renderCustomOverlay()`, enabling border-aware button rendering and adjacent-module detection without the screen needing to know about specific module types.
- **Module removal guard:** Override `mayPickupModule()` to return `false` while the module is in a state that should prevent removal (e.g., while a song is playing or an operation is in progress). `ModuleConfigSlotItemHandler` also requires configuration permission, no active config viewers for that module, and an empty corresponding internal inventory slot before checking this hook. Example: JukeboxModuleItem locks itself while a song is playing.
- **Interactable inventory slot:** Override `hasInteractableInventorySlot()` to return `true` so the player can pick up and place items in the module's slot via the machine UI. Defaults to `false` - items can only be transferred via IO modules or automation. Example: JukeboxModuleItem returns `true` so the player can manually load/remove music discs.
- **Item validation for interactable slots:** When `hasInteractableInventorySlot()` is `true`, also override `isItemValidForSlot(stack, blockEntity, slotIndex)` to return `true` for items the module accepts. The machine UI uses this to decide whether clicking the module with an item in hand should place the item or open the config overlay. This makes the click behavior consistent: holding a valid item always places it, while an empty hand or invalid item opens the config. Example: JukeboxModuleItem returns `true` for music discs.
- **Shift detection:** Call `isShiftHeld()` (inherited from `BaseModuleItem`) in your `handleCustomClick()` to detect whether the player held shift. This wraps `Screen.hasShiftDown()` for reliable GUI-context shift detection. Never use `player.isShiftKeyDown()` in GUI contexts.
- **NBT helpers:** Three static helpers are available on `BaseModuleItem` for all module types:
  - `getCustomTag(stack, key)` - reads a sub-compound from the module's CustomData NBT (returns empty tag if missing)
  - `modifyCustomData(stack, key, action)` - modifies a sub-compound in CustomData NBT with direct component replacement for immediate client-side UI updates
  - `updateStackSize(stack, hasConfig)` - sets max stack size to 1 when configured, or removes the component when unconfigured

#### Optional redstone control

`BaseModuleItem` includes an opt-in run-control hook. It does not affect a module unless `supportsRedstoneControl()` returns `true`. `ProcessingModuleItem` opts in by default, while a subclass can opt out; `EjectionModuleItem` opts in separately. The basic Filter, I/O, Inventory, Redstone, and Jukebox modules do not use this control.

- `getRedstoneControlSignal(blockEntity, slotIndex)` returns a signal from 0 to 15. It combines the strongest world input from I/O faces in `INPUT` or `OPEN` mode with the strongest facing-edge output from any immediately adjacent Redstone Module. It does not expose a particular circuit slot. The stack-aware overload can apply a module's source-selection policy.
- `RedstoneControlMode.IGNORE`, `HIGH`, and `LOW` mean always allow, allow while powered, and allow while unpowered. The default stored policy is `IGNORE`.
- `getSupportedRedstoneControlModes()` declares which modes the module exposes. Override it for module-specific options, and use `setRedstoneControlMode()` or `cycleRedstoneControlMode()` to update the per-stack setting.
- `isRedstoneControlSatisfied(stack, blockEntity, slotIndex)` applies the selected policy. The machine uses this to gate the module's normal tick, not separate machine phases such as I/O item transfers.
- `PULSE` is available in the shared enum, but `allowsSignal()` only reports whether the current level is nonzero for this mode. `RedstonePulseTracker` provides saved rising-edge detection and pending-pulse helpers for modules that queue work. Call `update()` on every control check, including outside PULSE mode, to keep the remembered signal current; consume a pulse only when the corresponding operation actually starts. Ejection and Block Manipulator show the module-specific usage pattern.

The common configuration overlay shows a redstone-dust control button for opted-in modules. Click cycles supported policies forward; Shift-click cycles backward. This hook controls module behavior, not the internal redstone circuit solver.

Modules that need independent control-source selection can also override `supportsRedstoneControlSourceSelection()`. When enabled, small badges appear on adjacent I/O and Redstone Module direction buttons; right-clicking a badge toggles only that neighbor's control contribution, leaving its operational route or circuit settings unchanged. Use `getRedstoneControlSignal(stack, blockEntity, slotIndex)` wherever the module reads its control signal so exclusions affect both run gating and pulse-edge detection. With no exclusions, the overload preserves the existing machine-wide I/O input and adjacent Redstone Module behavior. Ejection and Block Manipulator are the built-in examples.

#### Machine overview flow indicators

Override `getModuleFlowIndicators(ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex)` when your module should show connections in the Machine Framework overview. Use arrows for item movement or directional control, `EFFECT_LINK` for a non-directional relationship such as a Filter affecting an adjacent route, and `SIGNAL_LINK` for adjacent modules that exchange redstone signals. The default returns an empty list. The hook is a visual hint only: it does not transfer items, change module behavior, or confirm that an external inventory currently contains items. It is called while the overview screen renders with configuration overlays closed, so implementations should be read-only and return indicators only for configured, meaningful adjacent connections.

Each `ModuleFlowIndicator` identifies a neighboring `GridDirection`, a direction relative to the module returning it, a visual shape, and an ARGB color. `INTO_MODULE` points from the neighboring slot toward this module; `OUT_OF_MODULE` points from this module toward the neighbor. `EFFECT_LINK` and `SIGNAL_LINK` use `NONE` because they do not represent item movement in one direction; by default, these use the shared effect and signal markers. For module-specific connection art, use the five-argument constructor and provide a `linkIconTexture` resource location. The renderer draws that 16-by-16 texture centered on the shared slot edge, rotates it for vertical neighbors, and tints it with the indicator color. This option is only valid for undirected `EFFECT_LINK` or `SIGNAL_LINK` indicators; the four-argument constructor keeps the default marker. `DOUBLE_ARROW` draws both arrowheads and can represent bidirectional item flow. Grid directions refer to the 9-by-3 module layout, not the block's world-facing sides.

```java
@Override
public List<ModuleFlowIndicator> getModuleFlowIndicators(
        ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
    int neighbor = GridDirection.RIGHT.getAdjacentSlotIndex(slotIndex);
    if (neighbor < 0 || !blockEntity.hasInventoryModule(neighbor)) {
        return List.of();
    }

    return List.of(new ModuleFlowIndicator(
            GridDirection.RIGHT,
            ModuleFlowIndicator.FlowDirection.INTO_MODULE,
            ModuleFlowIndicator.Shape.ARROW,
            0xFF3366CC));
}
```

To provide your own icon for a non-directional connection, pass a texture resource location as the fifth argument:

```java
new ModuleFlowIndicator(
        GridDirection.LEFT,
        ModuleFlowIndicator.FlowDirection.NONE,
        ModuleFlowIndicator.Shape.EFFECT_LINK,
        0xFFFFC1D6,
        ResourceLocation.fromNamespaceAndPath("my_mod", "textures/gui/my_effect_link.png"));
```

`ProcessingMode` provides defaults for processing modules: `INPUT` points into the module, `OUTPUT` points outward, and `DISABLED`/`OTHER` produce no arrow. Its default shape is `ARROW` and default color is `getColor()`. Override `getFlowDirection()`, `getFlowShape()`, or `getFlowColor()` when a mode's visual flow differs from its generic slot role, such as a potion input slot whose contents are transformed in place and then shown flowing outward. Logistics modules can instead override `BaseModuleItem.getModuleFlowIndicators()` based on their own rules. A Filter should use `EFFECT_LINK` for adjacent routes it affects, while a Redstone Module can use `SIGNAL_LINK` for adjacent enabled I/O bridges and Redstone circuit neighbors, and an arrow or chevron for modules it actively controls. Module-owned icons let third-party modules supply connection art without adding module-specific rendering branches to `ModuleScreenRenderer`.

The built-in I/O Module uses a red `SIGNAL_LINK` to an adjacent processing module when it has an `INPUT` or `OPEN` face and that processing module has a redstone policy other than `IGNORE`. The built-in Block Manipulator uses arrows into PLACE inventories and out toward BREAK inventories, plus an `EFFECT_LINK` to its selected I/O Module. The Ejection Module marks the active adjacent I/O Module and shows arrows for configured dispense/drop sources and catch destinations.

### `ProcessingModuleItem` (extends `BaseModuleItem`)
**For modules that transform items over time.** Use this for smelting-like, brewing-like, crafting-like operations.

- Provides: slot direction configuration (U/D/L/R arrows), progress bar overlay, config slot support, IO slot resolution
- Constructor: `public ProcessingModuleItem(Properties properties)`
- **Must override:**
  - `getModuleConfigKey()` - returns the NBT key for storing slot mode data
  - `processModule()` - your core processing logic, called during the module tick when it is allowed to run; a redstone policy can pause that tick without discarding module state
- **Optional overrides:**
  - `getMaxInputs()` - max input slots (default: unlimited)
  - `getMaxOutputs()` - max output slots (default: unlimited)
  - `getInventorySlotLimit()` - restrict the max stack size for a specific inventory slot (default: 0 = no restriction); the Brewing Module uses this to limit ingredient slots to 1 item
  - `hasConfigSlot()` - returns `true` to show a center config button (default: `false`)
  - `acceptsConfigSlotItem()` - restricts what items can be placed in the config slot (default: accepts all)
  - `useDefaultConfigSlotClick()` - returns `false` to handle config slot clicks yourself (default: `true`)
  - `getSupportedModes()` - declares this module's local modes and direction-button cycle order (default: empty; override when using the inherited direction controls)
  - `getMaxForMode()` - returns the max slot count for a mode (default: delegates to `getMaxInputs()`/`getMaxOutputs()` for INPUT/OUTPUT roles; override for module-specific mode limits)
  - `getCycledMode()` - controls the slot mode cycle (usually inherited; override only for custom logic)
  - `getProgressPercent()` - returns 0.0-1.0 for the progress bar overlay
- **Module data channels:** Processing modules use `getModuleData(slot, channel)` and `setModuleData(slot, channel, value)` for per-tick state. See [Module Data Channels](#5-module-data-channels) below for the channel contract and NBT lifecycle rules.
- **NBT save/restore lifecycle:** `ProcessingModuleItem` saves and restores its channel state when a processing module is picked up and placed back, subject to its save condition. This is not automatic for every module using channels. See [NBT Save and Restore Lifecycle](#nbt-save-and-restore-lifecycle) for the rules and common pitfalls.

### `LogisticsModuleItem` (extends `BaseModuleItem`, implements `IConfigurableModule`)
**For modules that manage item flow, filtering, or logistics.** Use this for modules such as Filter and I/O. The built-in redstone circuit engine is internal and is not exposed as an extension API for custom grid components.

- Provides: `IConfigurableModule` as a configuration entry point for modules that open a dedicated menu/screen
- Constructor: `public LogisticsModuleItem(Properties properties)`
- Inherits from `BaseModuleItem`: all overlay rendering, click handling, NBT helpers (`getCustomTag`, `modifyCustomData`, `updateStackSize`), direction config validation, and adjacent module detection
- Override `openConfiguration()` when the module uses this entry point to open a dedicated server-side menu. `BaseModuleItem` supplies a no-op implementation; inline overlays and module-owned panels use their own configuration paths and do not need to open a dedicated menu.

### Module lifecycle and IO participation

Implement `IModuleTickHandler` to participate in the machine's logical-server per-module tick phase. The framework owns cadence and ordering; callbacks own the module's input and processing behavior. `BaseModuleItem` already implements this contract; a module extending `Item` directly can implement it without inheriting the built-in module hierarchy.

- Each game tick, after due IO pulls, the machine visits module slots in grid order and calls `shouldParticipateInModuleTick(...)`.
- If it returns `true`, `tickModuleInput(...)` runs before redstone gating. Use it for collection that should continue while processing is paused.
- `isRedstoneControlSatisfied(...)` then decides whether `tickModule(...)` runs; the default allows work. A denied gate skips only normal processing, not the input callback.
- `shouldParticipateInModuleTick(...)` can return `false` when the module is handled in a separate grouped phase, as the Redstone Module is.
- Callbacks receive the currently installed module `ItemStack`; do not retain that reference after the callback. The machine writes it back after `tickModule(...)` completes. If `tickModuleInput(...)` or `isRedstoneControlSatisfied(...)` changes the stack and later processing is skipped, explicitly write the stack back through `blockEntity.getModuleHandler().setStackInSlot(slotIndex, stack)` or store the state in module data channels. `shouldParticipateInModuleTick(...)` should be a side-effect-free check.

Implement `IModuleIoHandler` to receive `tickInputs(...)` and `tickOutputs(...)` during the configured IO transfer cadence. On due transfer ticks, all input callbacks run before module callbacks; all output callbacks run after module processing and redstone circuit evaluation. Callbacks run server-side in module-grid order. The machine retains responsibility for phase order, cadence, and chunk-ticking checks, while modules own their transfer behavior and item-safety rules. The module stack is not automatically written back after an IO callback, so explicitly persist any stack mutation and do not retain the stack reference.

### Add-on-shaped composition example

The framework dispatches lifecycle interfaces independently of `BaseModuleItem`. A module that needs server-side ticking, IO callbacks, or an exposed item handler can extend Minecraft's `Item` directly and implement the corresponding interfaces. To make the item insertable in the machine grid, include it in the `praeteritum_futurum:machine_modules` item tag. A direct item can also implement `ITextInputModule`, which provides a typed `ModuleSetting` through `IModuleSettingProvider`; use a menu implementing `IModuleSettingMenu` to authorize updates. The built-in `TextInputModuleMenu` is one option for that setting flow.

The registered [standalone API GameTest fixture](../src/main/java/com/thextrunner/praeteritum_futurum/gametest/machine/StandaloneModuleLifecycleGameTests.java) demonstrates this composition without inheriting `BaseModuleItem`. Its tests verify lifecycle ordering, a setting update through `ModulePacketHandler` including validation rejection, and external machine-handler aggregation of an `IItemHandlerModule` backed by a machine inventory slot. The `IModuleSettingMenu` contract is that each menu must authorize only its own module stack and slot; the shared packet path separately checks distance, machine permission, setting identity, and value validation.

The direct-item route is not a replacement for the base class when you need its inline overlay, common direction controls, redstone helpers, or `getModuleFlowIndicators(...)` hook. Player interaction with a module's real internal inventory slot also currently requires `BaseModuleItem` to opt in through `hasInteractableInventorySlot()`. For those features, extend `BaseModuleItem` or a more specialized base class. The Crafter module and its GameTests are the working reference for a module-provided panel, while `ModuleFlowIndicatorGameTests` covers module-owned connection indicators.

---

## 3. API Interfaces

All interfaces are in `com.thextrunner.praeteritum_futurum.api.module`.

### `IConfigurableModule`
Configuration hook for modules with module-specific configuration. Implement this to define how your module opens that configuration.

```java
void openConfiguration(ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos)
```

### `IModuleMenuProvider`
For modules that add custom container slots and handle their menu callbacks through `IModuleMenuContext`. The shared `GenericModuleConfigMenu` implements this context, but providers can target the API contract rather than that concrete menu class.

```java
void addModuleSlots(Inventory playerInventory, ItemStack moduleStack, BlockPos blockPos, Consumer<Slot> slotAdder)
default void saveMenuData(IModuleMenuContext menu, HolderLookup.Provider registries)
default void handleMenuClick(IModuleMenuContext menu, int slotId, int button, ClickType clickType, Player player)
default ItemStack handleQuickMove(IModuleMenuContext menu, Player player, int index)
```

`IModuleMenuContext` exposes the configured module stack, machine position and module index, live menu slots, carried stack, and vanilla click/quick-move fallbacks. Treat the slot list as read-only in structure; update the `Slot` instances, but do not add or remove slots through the returned list. The shared menu calls `saveMenuData()` when it closes. Override the default callback to persist custom slot contents or other menu-owned state; providers that persist every change immediately do not need to override it. The deprecated overloads accepting `GenericModuleConfigMenu` remain as compatibility bridges for existing providers, but new implementations should use `IModuleMenuContext`.

### `IModuleAnalogOutput`
Implement this optional interface when a module can provide a comparator-style value from 0 to 15. A Redstone Module comparator reads the value only when its rear input points out through a circuit boundary directly adjacent to that module. Modules with no meaningful analog state do not need to implement the interface.

```java
int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                              int slotIndex, ItemStack moduleStack)
```

The framework clamps the returned value to 0-15. The helper `IModuleAnalogOutput.getItemStackSignal(stack)` uses vanilla's container fullness calculation for one stack; `getItemHandlerSignal(handler)` applies it across every handler slot, including empty slots in the average, while the overload accepting selected slot indices averages only those slots. Both return 0 for an empty container. Built-in modules use this interface for storage, processing links, and internal buffers; modules with vanilla comparator semantics, such as Composter and Jukebox, expose those values directly.

**Screen extensibility:** Extend `GenericModuleConfigScreen` when your module can use the shared module-config menu and wants its standard background and return-to-machine button. Put module controls in a module-specific screen class and have the module implement `ICustomScreenProvider`; the shared screen factory will select that screen for the module. The built-in Filter Module demonstrates this screen pattern. Feeder and Grinder instead use the [module-owned inline panel API](#module-owned-inline-panels). Use a separate menu type and screen registration when your module needs a different container layout or data payload.

### `ITextInputModule`
For modules that need text input (like Anvil module renaming). Implement this to get a free inline text input panel that appears on top of the machine config screen.

```java
Component getTextInputLabel()           // e.g., Component.translatable("module.my_mod.label")
@Nullable Component getTextInputHint()  // e.g., Component.literal("Enter a name...") - default: null
int getMaxTextLength()                  // max characters allowed - default: 50
String getExistingText(ItemStack stack) // current stored text (for pre-filling)
void setText(ItemStack stack, String text)  // called when player saves text
```

**No custom screen code is needed.** `MachineInfoScreen` automatically provides the inline panel when it detects an `ITextInputModule` in a config slot. Just make sure `hasConfigSlot()` returns `true`.

### `IModuleSettingProvider` and `ModuleSetting<T>`

Use the typed settings contract when a module exposes a value that should be updated through the shared serverbound path. The module owns its setting ID, codec, read behavior, validation, writer, and persistent representation; the framework owns packet decoding, module lookup, permission checks, and synchronization.

```java
private static final ResourceLocation POWER_SETTING_ID =
        ResourceLocation.fromNamespaceAndPath("my_mod", "power");
private static final ModuleSetting<Integer> POWER_SETTING = new ModuleSetting<>(
        POWER_SETTING_ID,
        Codec.intRange(0, 15),
        (stack, context) -> readPower(stack),
        (stack, value, context) -> value >= 0 && value <= 15,
        (stack, value, context) -> writePower(stack, value));

@Override
@Nullable
public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
    return POWER_SETTING_ID.equals(id) ? POWER_SETTING : null;
}
```

Use a mod-namespaced `ResourceLocation` for each setting. A descriptor's codec defines the value's wire representation; its validator should still enforce module-specific rules, and the writer should update the module's existing saved data rather than relying on framework-owned persistence. Readers should not mutate the stack. The framework calls the writer only after decoding and validation succeed, then synchronizes the machine's updated module data. `ModuleSettingContext` exposes the player, machine position, module slot, and registry access, but not the concrete machine block entity. The framework separately checks menu ownership, range, module identity, and machine edit permission.

For example, an add-on can provide one typed setting from its module item and keep its existing NBT layout in module-local helpers:

```java
public final class CalibratorModuleItem extends Item implements IModuleSettingProvider {
    private static final ResourceLocation POWER_ID =
            ResourceLocation.fromNamespaceAndPath("my_addon", "power");
    private static final ModuleSetting<Integer> POWER = new ModuleSetting<>(
            POWER_ID,
            Codec.intRange(0, 15),
            (stack, context) -> readPower(stack),
            (stack, value, context) -> value >= 0 && value <= 15,
            (stack, value, context) -> writePower(stack, value));

    public CalibratorModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return POWER_ID.equals(id) ? POWER : null;
    }

    // readPower and writePower own this module's existing CustomData representation; helpers omitted.
}
```

Use `context.machinePos()`, `context.moduleSlot()`, `context.player()`, or `context.registries()` only when a rule genuinely needs that context. The shared packet path does not choose UI widgets; a module screen still decides how to present and submit its setting.

From a client screen, encode the new typed value with the client's registry access and send the shared packet:

```java
PacketDistributor.sendToServer(new ServerboundSetModuleSettingPacket(
        blockPos,
        moduleSlot,
        POWER_SETTING.id(),
        POWER_SETTING.encodeValue(newPower, minecraft.level.registryAccess())));
```

The server accepts updates only while the player has an `IModuleSettingMenu` open for the target module, is within interaction range, and may edit the machine. Implement `matchesModuleSettingTarget()` in a custom menu to verify the block position, module slot, and module item; this is the opt-in boundary for third-party custom menus. The built-in Machine Info, generic module config, and text input menus implement this contract. Unknown setting IDs, malformed values, and values rejected by the module validator are ignored without calling the writer. `ITextInputModule` supplies a `Codec.STRING` descriptor with the existing maximum-length rule; `ProcessingModuleItem` supplies a one-item config-filter descriptor when its default config-slot click behavior is enabled. If a module extends `ProcessingModuleItem` and implements `ITextInputModule`, override `getModuleSetting()` to combine both providers, as `AnvilModuleItem` does.

### `ICustomScreenProvider`
For modules that declare a custom client screen ID for their configuration menu. The shared module-config screen factory uses this ID to find the module's registered client screen factory instead of the default `GenericModuleConfigScreen`. The interface itself is server-safe and does not reference client screen classes.

```java
public interface ICustomScreenProvider {
    ResourceLocation getConfigScreenId();
}
```

The provider is server-safe and returns only a stable ID. Register the corresponding client factory with `ModuleConfigScreenRegistry`; keep the screen factory and all `AbstractContainerScreen` references on the client:

```java
ModuleConfigScreenRegistry.register(CONFIG_SCREEN_ID, (menu, inventory, title) -> {
    if (menu instanceof GenericModuleConfigMenu configMenu) {
        return new CalibratorConfigScreen(configMenu, inventory, title);
    }
    throw new IllegalArgumentException("Unexpected module config menu");
});
```

The shared screen factory looks up the ID declared by the configured module item. Make sure the menu type opened by the module is compatible with the screen returned by its client factory.

**How it works:** The shared screen factory reads the configured module's screen ID and looks up a client factory registered with `ModuleConfigScreenRegistry`. If the module does not provide an ID, or no client factory is registered, `GenericModuleConfigScreen` is used. Factories must return a screen bound to the menu type they receive.

**Example use cases:** Filter provides a specialized screen while retaining the shared module-config menu. Redstone uses a separate menu type and its own circuit-editor screen. Feeder, Grinder, and Crafter use the separate module-owned inline panel API.

**To implement:** Have your module item implement `ICustomScreenProvider` and return its stable screen ID. Register a matching client factory with `ModuleConfigScreenRegistry`. For shared module-config screens, extend `GenericModuleConfigScreen`; for a different menu type, make the factory accept the correct menu and return a screen bound to it.

### `IItemHandlerModule`
For modules that expose an item handler to IO modules for direct item transfer. When a module implements this interface, adjacent IO modules can pull items into and push items out of the module's exposed item handler - without requiring an Inventory module intermediary.

```java
@Nullable
IItemHandlerModifiable getItemHandlerForSide(
    Level level,
    BlockPos pos,
    MachineFrameworkBlockEntity blockEntity,
    int slotIndex,
    ItemStack stack,
    Direction side
)
```

**How it works:** The machine framework calls `getItemHandlerForSide()` during IO transfer to get the target item handler. If the method returns `null`, the module is skipped for that transfer direction. The returned handler is used as the source or target of the transfer, depending on the IO module's face mode (INPUT/OUTPUT).

**Example use case:** The Jukebox Module implements this interface so its slot can accept music discs from external automation (pipes/hoppers). The module's slot holds a single disc; placing one starts playback, and removing it stops. The module also handles all disc extraction and return from connected chests via the IO module internally, so the IItemHandlerModule interface is primarily for external automation compatibility.

**To implement:** Have your module item implement `IItemHandlerModule` and return a non-null `IItemHandlerModifiable` from `getItemHandlerForSide()`. If you extend `BaseModuleItem`, the interface is already implemented - just override `getItemHandlerForSide()` to return your handler. For standalone items (not extending `BaseModuleItem`), implement the interface directly.

### `CyclingMode<T>`
Generic interface for mode enums that support forward and backward cycling. Implement this on your mode enum to enable shift-click reverse mode cycling on direction buttons.

```java
public interface CyclingMode<T> {
    T next();      // Returns the next mode in the cycle (forward order)
    T previous();  // Returns the previous mode in the cycle (reverse order)
}
```

**How it works:** When the player shift-clicks a direction button, the client sends the shift state to the server via the packet. Modes that use `CyclingMode<T>` can select `previous()` instead of `next()`. Processing modules do not use this interface for their local modes: `ProcessingModuleItem` cycles through the order returned by `getSupportedModes()`, in reverse when shift is held. Built-in jukebox, inventory, and IO mode enums implement this interface.

**To implement:** Add `implements CyclingMode<MyMode>` to a mode enum when your module handles cycling through `toggleDirectionMode()` and wants the interface's forward/reverse helpers. Processing modules should instead implement `ProcessingMode` on a module-local enum and declare its cycle in `getSupportedModes()`; see [Creating a Processing Module](#6-creating-a-processing-module).

### `ProcessingMode`

`ProcessingMode` is implemented by each processing module's own mode type; it is not a shared enum of every mode used by the framework. It provides the metadata and generic role that the shared processing base class needs:

- `getLabelChar()` returns the short label shown on the mode button.
- `getColor()` returns the mode button's ARGB color.
- `getDescription()` returns fallback text for the mode-specific tooltip description; a matching language entry takes precedence.
- `getRole()` returns a shared role: `DISABLED`, `INPUT`, `OUTPUT`, or `OTHER`. Module-specific modes remain owned by their module and can use `OTHER` when they do not have generic input/output behavior.
- `getName()` defaults to the enum constant's name when implemented by an enum, or `toString()` otherwise; override it when a different persisted/display name is required.

The processing module declares which modes it supports and their cycle order through `getSupportedModes()`. The shared processing behavior applies only to the generic input/output roles; module-specific limits and behavior stay with the module that defines those modes.

### Processing mode translations

The shared tooltip builds mode translation keys from the registered item's full ID and the mode's name. For an item registered as `my_addon:crusher` with an enum mode named `INPUT`, add these entries to `src/main/resources/assets/my_addon/lang/en_us.json`:

```json
{
  "module.my_addon.crusher.mode.input": "Input",
  "module.my_addon.crusher.mode.input.description": "Pull items from the connected inventory."
}
```

The same keys are used for other locales, such as `de_de.json`. The mode name is lowercased with `Locale.ROOT`; `getName()` should therefore remain a stable identifier, not a localized display label. If a translation is missing, the UI falls back to `getName()` for the mode label and `getDescription()` for its description instead of showing the raw key. This convention includes the item namespace, so addons can use their own names without colliding with another mod's module item.

Mode translation keys are currently derived from the registered item ID and mode name; the API does not provide a way to declare a custom key. If this convention does not fit your addon, please open an issue or ask about an explicit-key option so we can consider adding support.

---

## 4. Adjacent Module Detection

Configurable modules that use direction-based configuration (U/D/L/R buttons) can detect what type of module sits adjacent in each grid direction. This prevents users from configuring directions toward irrelevant module types and provides a consistent UX.

### GridDirection vs. World Direction

The mod uses grid directions and Minecraft world directions for different coordinates; `RelativeSide` translates labels relative to the machine's facing:

- **`GridDirection`** - navigates the machine's 9-column by 3-row module grid. Values: `UP`, `DOWN`, `LEFT`, `RIGHT`. Direction-button clicks and adjacent-module lookup use this type. Modules own their saved representation; some translate grid directions to world directions for route configuration.
- **`Direction` (Minecraft)** - world-facing block directions (`NORTH`, `SOUTH`, `WEST`, `EAST`, `UP`, `DOWN`). It is used by I/O face handling and world operations such as redstone input/output and Block Manipulator placement/breaking.
- **`RelativeSide`** - represents `FRONT`, `BACK`, `LEFT`, `RIGHT`, `UP`, and `DOWN` relative to the machine's horizontal facing, then converts those sides to and from world `Direction` values.

Using `GridDirection` for slot navigation prevents confusing neighboring module slots with neighboring world blocks. `NORTH` and `SOUTH` are world directions, not grid directions.

### How It Works

`BaseModuleItem` provides these shared methods:

- **`AdjacentModuleType` enum** - classifies modules into `NONE`, `INVENTORY`, `IO`, `FILTER`, `PROCESSING`, and `LOGISTICS`.
- **`getAdjacentSlotIndex(slotIndex, dir)`** - delegates to `GridDirection.getAdjacentSlotIndex()` to compute the adjacent slot, or -1 for grid borders.
- **`getAdjacentModuleType(blockEntity, slotIndex, dir)`** - returns the type of module sitting adjacent in a `GridDirection`.
- **`getClickedDirection(slotX, slotY, mx, my, slotIndex)`** - determines which direction button was clicked, with border awareness. Returns a `@Nullable GridDirection` (`null` if no button was clicked).

### Declaring Allowed Adjacent Types

Override `getAllowedAdjacentModuleTypes()` to declare which adjacent module types your module cares about:

```java
@Override
public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
    return List.of(AdjacentModuleType.INVENTORY);
}
```

The base class uses this to:
1. Limit which direction buttons cycle modes - if no allowed module is adjacent, the button stays disabled.
2. Guide the user - only directions pointing to relevant modules can be configured.

### Server-Side Direction Toggle

Override `toggleDirectionMode()` to handle direction-button clicks on the server:

```java
@Override
public void toggleDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
    AdjacentModuleType adjType = getAdjacentModuleType(blockEntity, slotIndex, direction);
    if (!isAdjacentModuleAllowed(adjType)) {
        return; // No relevant module adjacent - ignore
    }
    // Cycle your mode for this direction (use shiftHeld for reverse cycling)
    MyMode current = getMode(stack, direction);
    MyMode next = shiftHeld ? current.previous() : current.next();
    setMode(stack, direction, next);
}
```

The packet handler automatically delegates to this method - no custom packet registration needed.

### Direction Config Validation

When a player reconfigures a machine - for example, moving a module to a different slot or replacing an adjacent module with a border - previously configured directions may become stale. A direction that pointed to a valid adjacent module might now point to a border or a disallowed module type.

`BaseModuleItem` provides direction-config validation helpers, but does not run them automatically for every module. A module must call the helper from its own interaction path to detect and reset stale settings.

**How it works:** The `validateDirectionConfig()` method iterates all grid directions and checks two conditions:
1. **Border check** - if the direction has no adjacent slot at all (grid border), the config is reset.
2. **Module type check** - if the adjacent slot exists but holds a disallowed module type, the config is reset.

**To enable it:** Override three hooks and call `validateAndSyncDirectionConfig()` at the start of your click handler:

```java
@Override
public boolean isDirectionConfigured(ItemStack stack, GridDirection dir) {
    // Return true if this direction has a non-default (non-disabled) config
    return getMode(stack, dir) != MyMode.DISABLED;
}

@Override
public void resetDirection(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
    // Client-side: Reset this direction's config to its default state
    setMode(stack, dir, MyMode.DISABLED);
}

@Override
public void resetDirectionMode(ItemStack stack, GridDirection dir, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
    // Server-side: Reset this direction's config to its default state
    setMode(stack, dir, MyMode.DISABLED);
}

@Override
public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
    // Validates config and syncs resets to server in one call
    validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);

    // ... rest of your click handling
}
```

`validateAndSyncDirectionConfig()` is available to every `BaseModuleItem` subclass. It combines three steps: collects configured directions, validates and resets any that are invalid, then sends reset packets to the server. Inheriting the helper does not cause validation to run unless the module calls it.

**Shortcut for ProcessingModuleItem subclasses:** The `ProcessingModuleItem` base class already calls `validateAndSyncDirectionConfig()` in its `handleCustomClick()` implementation - no extra work needed. Just override the three hooks above.

**When it runs:** Validation runs at the point where a module calls the helper, commonly when its overlay is clicked. The method returns `true` if any direction was reset, `false` if all configs were already valid.

**Built-in usage:** The `ProcessingModuleItem` base class, Jukebox Module, and Ejection Module use this pattern. If you place a processing module adjacent to an Inventory Module, set a direction to `INPUT`, then replace the Inventory Module, the setting resets the next time the module invokes validation.

---

## 5. Module Data Channels

Module data channels are per-slot integer state stored by the Machine Framework. They are saved with the machine block entity and persist across ticks; a module's values are cleared when it is removed. Only processing modules use `ProcessingModuleItem`'s pickup save/restore path automatically, and its save conditions determine whether the channels are copied into the module stack.

### Channel Array

Each module slot has `NUM_CHANNELS` integer channels (currently 6, indices 0 to 5). Access them via:

```java
// Read a channel value
int value = blockEntity.getModuleData(slotIndex, channel);

// Write a channel value (triggers block state sync to client)
blockEntity.setModuleData(slotIndex, channel, value);
```

Out-of-bounds access returns `0` (read) or is silently ignored (write).

### Built-in Channel Uses

| Channel | Typical name | Used by | Description |
|---------|------|-----|-------------|
| 0 | Processing state, or module-specific | Processing modules; Composter (level) | Processing modules use this for fuel/progress; the Composter stores its current compost level here. |
| 1 | `burnTimeTotal` / `total` | Processing modules, including Jukebox (song duration) | Maximum fuel/progress or playback duration where applicable. |
| 2 | `cookTime` / module-specific | Smelting/Blast/Smoker/Brewing; Jukebox | Secondary processing progress, or the Jukebox playlist position. |
| 3 | `cookTimeTotal` / module-specific | Smelting/Blast/Smoker/Brewing | Secondary progress maximum where applicable. |
| 4 | Module-specific | Jukebox (stalled flag); Grinder (status ID) | Not interpreted by `ProcessingModuleItem` except for its legacy stalled-state restore guard. |
| 5 | Module-specific | Jukebox (shuffle-cycle flag); Grinder (backlog item count); Crafter (previous redstone signal) | These values are module-owned and are not a universal channel contract. |

**Channels 0 to 3** are the processing convention managed by `ProcessingModuleItem`; other modules may reuse those indices for their own state. Channels **4 and 5** are commonly module-specific. These meanings are not globally enforced or reserved by the Machine Framework.

### Rules for Using Channels

1. **Channels 0 to 3 follow the processing convention.** If you extend `ProcessingModuleItem`, these indices are used by its progress UI and save/restore lifecycle. You may read and write them in `processModule()`, but the base class may restore them from saved NBT on tick.

2. **Channels 4 to 5 are commonly module-specific.** If a `ProcessingModuleItem` subclass stores state there, the pickup path copies all six channels only when its save condition is met. A module that uses another channel as its only active state must extend or replace that save condition if it needs the value to survive pickup.

3. **For more than 6 channels of state,** store additional data in the module's CustomData NBT using `BaseModuleItem.getCustomTag()` and `BaseModuleItem.modifyCustomData()`, or use `blockEntity.setModuleObject(slotIndex + offset, object)` for complex objects (like the Jukebox shuffle order list stored at `slotIndex + 100`).

4. **Channel values are integers.** For floating-point values, scale to an integer (e.g., multiply by 1000) and store the scaled value.

### NBT Save and Restore Lifecycle

`ProcessingModuleItem` manages saving and restoring channel state for processing modules. This does not apply to all modules that use the Machine Framework's channel array.

#### Save (`saveProgressData`)

Called when a processing module is picked up from the grid. It copies all 6 channels to the module item's `CustomData` under `ModuleChannels` only when any of these conditions is true:

- Channel 0 (`burnTime`) > 0
- Channel 2 (`cookTime`) > 0
- Channel 4 (`stalled`) > 0

If none of these conditions are met, no NBT is saved - the module is considered idle.

**Important:** If your module uses channel 4 or 5 for state that should persist across pickup, ensure the save condition includes your channel. The current save condition checks `burnTime > 0 || cookTime > 0 || stalled > 0`. If you add a new flag in channel 5 that should trigger a save, you must update the save condition in `saveProgressData()`.

#### Restore (`tickModule`)

Called every tick before `processModule()`. Restores saved channels from NBT when:

- Channel 0 == 0 AND channel 2 == 0 (no active progress)
- Channel 4 == 0 (no stalled state)
- The module stack contains saved `ModuleChannels` NBT

**Why the stalled guard exists:** When a module is in a stalled state (channel 4 > 0), the restore is skipped so the stall handler in `processModule()` has a chance to run first. Without this guard, the restore would overwrite channels 0 and 2 with saved values (which are 0 when stalled), wiping the stalled flag before the stall handler can resolve it. This was the root cause of the Jukebox disc deletion bug.

#### Clear (`clearProgressData`)

Removes the `ModuleChannels` NBT from the module item. Call this when a processing operation completes successfully, and you don't want the progress to carry over.

### Common Pitfalls

| Pitfall | Symptom | Fix |
|---------|---------|-----|
| Using channel index >= NUM_CHANNELS | State silently dropped; module behaves as if channel is always 0 | Ensure `MachineFrameworkBlockEntity.NUM_CHANNELS` is large enough for your highest channel index |
| Not updating save condition | Module-specific state lost on pickup | Add your channel to the `if` condition in `saveProgressData()` |
| Not updating restore channel count | Module-specific state not restored on place back | Ensure the restore loop iterates over all channels you use |
| NBT restore overwrites active state | Module state resets mid-operation | The stalled guard (channel 4 check) prevents this; for other flags, add similar guards |
| Assuming module slot is empty for state detection | Guard never triggers - the module slot always contains the module item itself | Use channel values, not slot emptiness, to detect module state |

### Object Storage for Complex State

For state that doesn't fit in an integer channel (lists, compounds, etc.), use `setModuleObject()`:

```java
// Store complex objects associated with a slot
blockEntity.setModuleObject(slotIndex + 100, myObject);
Object obj = blockEntity.getModuleObject(slotIndex + 100);
```

The `+ 100` offset avoids collision with integer channel indices. The Jukebox Module uses this to store its shuffle order list. Object storage is **not** automatically saved to NBT - you must handle serialization yourself via CustomData NBT if persistence across chunk unload is needed.

### Shift-Click Reverse Mode Cycling

Direction buttons can support **shift-click to cycle modes in reverse order**. `ProcessingModuleItem` handles this automatically by traversing the module's `getSupportedModes()` order backward. Other module types can implement reverse cycling in `toggleDirectionMode()`; `CyclingMode<T>` provides `next()` and `previous()` helpers for that pattern.

**How it works:** In `handleCustomClick()`, call `isShiftHeld()` (inherited from `BaseModuleItem`) to detect whether the player held shift. The shift state is sent to the server via the packet (`ServerboundToggleModuleDirectionPacket` and `ServerboundToggleIoFacePacket`), so the server handles the cycling direction. Processing module mode enums implement `ProcessingMode`, not `CyclingMode`; the base processing class uses the declared supported-mode order for both directions.

The `isShiftHeld()` helper wraps `Screen.hasShiftDown()` so all modules use the same reliable GUI-context shift detection. Never use `player.isShiftKeyDown()` in GUI contexts - it doesn't reflect keyboard state during mouse events.

**For a custom non-processing module:** Implement `CyclingMode<T>` on your mode enum if you want shared forward/reverse helpers:

```java
public enum MyMode implements CyclingMode<MyMode> {
    DISABLED, INPUT, OUTPUT;

    @Override public MyMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    @Override public MyMode previous() {
        return values()[(ordinal() - 1 + values().length) % values().length];
    }
}
```

Then in your `toggleDirectionMode()` override, use the `shiftHeld` parameter:

```java
@Override
public void toggleDirectionMode(ItemStack stack, GridDirection direction, MachineFrameworkBlockEntity be, int slotIndex, boolean shiftHeld) {
    MyMode current = getMyMode(stack, direction);
    MyMode next = shiftHeld ? current.previous() : current.next();
    setMyMode(stack, direction, next);
}
```

**Built-in usage:** Processing modules reverse their declared mode list automatically. Jukebox, inventory, and IO modes use `CyclingMode`; modules with other configuration models may implement their own click behavior.

---

## 6. Creating a Processing Module

```java
public class MyProcessingModule extends ProcessingModuleItem {
    private static final String NBT_KEY = "MyModuleModes";

    // This enum belongs to this module; there is no shared processing SlotMode enum.
    public enum SlotMode implements ProcessingMode {
        DISABLED("D", 0xFF555555, "No items pass through this side.", Role.DISABLED),
        INPUT("I", 0xFF3366CC, "Use items from the adjacent inventory as inputs.", Role.INPUT),
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory.", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        @Override public String getLabelChar() { return labelChar; }
        @Override public int getColor() { return color; }
        @Override public String getDescription() { return description; }
        @Override public Role getRole() { return role; }
    }

    public MyProcessingModule(Properties properties) {
        super(properties);
    }

    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    @Override
    public int getMaxInputs() { return 2; }
    @Override
    public int getMaxOutputs() { return 1; }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be, int slotIndex, ItemStack stack) {
        // 1. Resolve adjacent inventory slots according to this module's configured roles
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ResolvedIoSlots resolved = resolveAdjacentIoSlots(be, slotIndex, modes);

        // 2. Read inputs from resolved.inputs()
        // 3. Check recipe / process
        // 4. Write output to resolved.outputs()
        // 5. Update progress channels
    }
}
```

### Defining Local Modes and Their Behavior

Every processing module defines the modes that make sense for itself. Its enum implements `ProcessingMode`, which provides the button label, ARGB color, tooltip description, and a generic `Role`. The mode name (by default, the enum constant name) is saved in the module's custom data, so keep names stable after release if existing module configurations must continue to load. The base method returns an empty array, but the inherited direction-button and tooltip behavior expects a supported `DISABLED` mode; override it with a non-empty local mode list when using those controls. If a module supplies a different configuration UI, it must also replace the inherited mode-handling paths rather than relying on the empty default.

The role describes only the behavior the shared framework can apply; it does not implement the module's processing logic:

| Role | Shared behavior |
|------|-----------------|
| `DISABLED` | Marks an inactive direction. This mode must be first in `getSupportedModes()`. |
| `INPUT` | Counts against `getMaxInputs()` and is returned as an input by `resolveAdjacentIoSlots()`. The module still decides which items are valid and how to process them. |
| `OUTPUT` | Counts against `getMaxOutputs()` and is returned as an output by `resolveAdjacentIoSlots()`. The module decides what it produces and writes. |
| `OTHER` | No generic input/output resolution or count limit is applied. Handle this mode in the module's own processing logic, or apply a custom limit in `getMaxForMode()`. |

The names below are examples used by built-in module-local enums, not members of a shared enum:

| Built-in mode | Role | Module-specific meaning |
|---------------|------|-------------------------|
| `INPUT` | `INPUT` | Provides items for processing. |
| `OUTPUT` | `OUTPUT` | Receives processed items. |
| `FUEL` | `OTHER` | Smelting, Blast, and Smoker modules handle the adjacent slot as fuel. |
| `POTION` | `INPUT` | Brewing module uses the slot for potion items that are processed in place. |
| `INGREDIENT` | `OTHER` | Brewing module handles the slot as a brewing ingredient. |

Built-in modules declare only their own cycle: Smelting, Blast, and Smoker use `DISABLED`, `INPUT`, `FUEL`, `OUTPUT`; Brewing uses `DISABLED`, `POTION`, `INGREDIENT`; Anvil, Cartography, Composter, Grindstone, and Stonecutter use `DISABLED`, `INPUT`, `OUTPUT`. Your `getSupportedModes()` array determines cycle order; shift-click traverses that order backward. The disabled mode must be first.

`resolveAdjacentIoSlots()` only classifies `INPUT` and `OUTPUT` roles. Modes such as `FUEL` and `INGREDIENT` have role `OTHER`, so inspect the local enum values in `processModule()` to handle them. For example, a module can set a one-slot fuel limit like this:

```java
@Override
protected int getMaxForMode(ProcessingMode mode) {
    if (mode == SlotMode.FUEL) return 1;
    return super.getMaxForMode(mode); // INPUT/OUTPUT use getMaxInputs()/getMaxOutputs()
}
```

The base class handles cycling, reverse cycling, role-based input/output limits, and wrapping. Override `getCycledMode()` or `getMaxForMode()` only when your module needs custom behavior.

### Channel System

Each slot has 6 integer channels for storing progress/state data. Use these methods on `MachineFrameworkBlockEntity`:

```java
int value = be.getModuleData(slotIndex, channel);
be.setModuleData(slotIndex, channel, value);
```

---

## 7. Creating a Logistics Module

```java
public class MyLogisticsModule extends LogisticsModuleItem implements IModuleMenuProvider {
    public MyLogisticsModule(Properties properties) {
        super(properties);
    }

    @Override
    public void openConfiguration(ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos) {
        // Open a GenericModuleConfigMenu or custom menu
    }

    @Override
    public void addModuleSlots(Inventory playerInventory, ItemStack moduleStack, BlockPos blockPos, Consumer<Slot> slotAdder) {
        // Add 9 custom config slots
        for (int i = 0; i < 9; i++) {
            slotAdder.accept(new Slot(/* ... */));
        }
    }

    @Override
    public void handleMenuClick(IModuleMenuContext menu, int slotId, int button, ClickType clickType, Player player) {
        // Handle clicks on custom slots
    }

    @Override
    public ItemStack handleQuickMove(IModuleMenuContext menu, Player player, int index) {
        // Handle shift-click transfers
        return ItemStack.EMPTY;
    }
}
```

---

## 8. Creating a Base Module

For modules that don't fit the processing or logistics patterns:

```java
public class MyBaseModule extends BaseModuleItem {
    public MyBaseModule(Properties properties) {
        super(properties);
    }

    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity be) {
        // Draw your overlay
    }

    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be, int slotIndex, ItemStack stack) {
        // Your per-tick logic (this IS called automatically)
    }

    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        // Define clickable area
        return mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16;
    }
}
```

**Important:** `MachineFrameworkBlockEntity` dispatches `tickModule()` for installed modules on server ticks without extra registration. The redstone circuit is evaluated separately, and opted-in modules are skipped when their configured policy disallows operation; modules may also implement their own cadence inside the hook.

---

## 9. Registration

Register your module item using NeoForge's registry system:

```java
// In your mod's item registration
public static final DeferredItem<MyProcessingModule> MY_MODULE =
    ITEMS.register("my_module", () -> new MyProcessingModule(
        new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)
    ));
```

---

## 10. Textures

### Item Texture
Place a 16-by-16 PNG at:
```
assets/<your_mod_id>/textures/item/my_module.png
```

### Overlay Texture
Place a 16-by-16 PNG at:
```
assets/<your_mod_id>/textures/gui/container/my_module_overlay.png
```

The overlay texture is blitted by your `renderModuleOverlay()` method. The default `ProcessingModuleItem` overlay shows U/D/L/R arrows and a progress bar; you can add your own visual elements on top.

### Item Model
Create a JSON model at:
```
assets/<your_mod_id>/models/item/my_module.json
```
```json
{
  "parent": "item/generated",
  "textures": {
    "layer0": "your_mod_id:item/my_module"
  }
}
```

### Language Keys
Add tooltips in your language file:
```json
{
  "item.your_mod_id.my_module": "My Module",
  "item.your_mod_id.my_module.tooltip": "Does something useful"
}
```

---

## 11. Data Tags

Your module **must** be added to the `praeteritum_futurum:machine_modules` tag to be accepted in module slots. Create a JSON file in your mod's data folder:

```
data/praeteritum_futurum/tags/item/machine_modules.json
```
```json
{
  "values": [
    "your_mod_id:my_module"
  ]
}
```

**Optional tags:**
- `praeteritum_futurum:processing_modules`: adds progress data save/restore on pickup
- `praeteritum_futurum:configurable_modules`: accepted in Data Cleaning recipe
- `praeteritum_futurum:logistics_modules`: for logistics categorization

These tags are **additive**; they use `"values"` (not `"replace": true`), so your data pack won't conflict with other mods.

---

## 12. Network Packets

The shared module-configuration packet paths include these built-in payloads. The list does not include every specialized machine or module payload, and registration alone does not make a packet a general-purpose add-on API. Check its server-side validation and target requirements before using it:

| Packet | Purpose |
|--------|---------|
| `ServerboundToggleModuleDirectionPacket` | Cycles direction modes (U/D/L/R) via `toggleDirectionMode()`. Carries a `GridDirection` for grid-adjacent slot directions. |
| `ServerboundSetModuleConfigItemPacket` | Sets a processing module's config-slot item through its supported config-item contract. |
| `ServerboundSetModuleTextPacket` | Sets text for a module implementing `ITextInputModule`. |
| `ServerboundOpenModuleConfigPacket` | Requests opening a module configuration entry point implemented by `IConfigurableModule`. |
| `ServerboundToggleIoFacePacket` | Changes an I/O Module's world-face mode. |
| `ServerboundSetModuleSettingPacket` | Updates a declared `ModuleSetting` after menu-target, permission, decoding, and value validation. |
| `ServerboundSetModuleSettingTargetPacket` | Selects or clears the active inline module target in `MachineInfoMenu` for setting updates. |
| `ServerboundSetModulePanelStatePacket` | Opens or closes a registered module-owned panel in the active machine menu. |
| `ServerboundResetModuleDirectionPacket` | Synchronizes a stale direction setting reset when a module invokes its validation helper. |
| `ServerboundToggleRedstoneControlSourcePacket` | Toggles an eligible grid direction as a redstone control-signal source for modules that opt into source selection. |

### Direction Toggle Delegation

`ServerboundToggleModuleDirectionPacket` works for `BaseModuleItem` subclasses that use the shared overlay interaction and implement `toggleDirectionMode()`. The packet handler validates the target and delegates; modules with different interaction contracts still need their own packet path. `ServerboundToggleIoFacePacket` is a separate built-in path for the I/O Module's face settings.

For custom interactions not covered by these contracts, register your own payloads using NeoForge's networking system and validate the player, active target, permissions, and values on the server.

---

## 13. Example: Complete Module

Here's a complete minimal processing module that converts one item to another:

```java
package com.example.mymod.item;

import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

public class ConverterModuleItem extends ProcessingModuleItem {
    private static final String NBT_KEY = "ConverterModes";

    public enum SlotMode implements ProcessingMode {
        DISABLED("D", 0xFF555555, "No items pass through this side.", ProcessingMode.Role.DISABLED),
        INPUT("I", 0xFF3366CC, "Use items from the adjacent inventory as inputs.", ProcessingMode.Role.INPUT),
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory.", ProcessingMode.Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final ProcessingMode.Role role;

        SlotMode(String labelChar, int color, String description, ProcessingMode.Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        @Override public String getLabelChar() { return labelChar; }
        @Override public int getColor() { return color; }
        @Override public String getDescription() { return description; }
        @Override public ProcessingMode.Role getRole() { return role; }
    }

    public ConverterModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    @Override
    public int getMaxInputs() { return 1; }
    @Override
    public int getMaxOutputs() { return 1; }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ResolvedIoSlots resolved = resolveAdjacentIoSlots(be, slotIndex, modes);

        // Need at least 1 input and 1 output
        if (resolved.inputs().isEmpty() || resolved.outputs().isEmpty()) return;

        // Find an input slot with cobblestone
        for (int inputSlot : resolved.inputs()) {
            ItemStack input = be.getItemHandler().getStackInSlot(inputSlot);
            if (!input.isEmpty() && input.is(Items.COBBLESTONE)) {
                // Find an empty output slot
                for (int outputSlot : resolved.outputs()) {
                    ItemStack output = be.getItemHandler().getStackInSlot(outputSlot);
                    if (output.isEmpty()) {
                        // Convert cobblestone to stone
                        input.shrink(1);
                        be.getItemHandler().setStackInSlot(outputSlot, new ItemStack(Items.STONE));
                        be.setChanged();
                        return;
                    }
                }
                break;
            }
        }
    }
}
```

Then register it, add it to the `machine_modules` tag, and create the textures. Done!

---

## 14. Creating a Custom Brewing Module

The built-in Brewing Module only supports vanilla potions because NeoForge's `PotionBrewing` API is broken in 1.21.1 (see [Create #9732](https://github.com/Creators-of-Create/Create/issues/9732)). If your mod adds custom potions, you can create your own brewing-like module (for example, a "Distillery Module") that supports your custom recipes.

### Why Not Extend the Brewing Module?

The Brewing Module uses a hardcoded recipe map (`BrewingRecipeItem`) that only knows about vanilla potions. There's no recipe registration hook, so mod-added potions cannot be added to it. The cleanest solution is to create a separate module for your mod's potions.

### Step 1: Define Your Recipes

Create a utility class with a recipe map similar to `BrewingRecipeItem`. Each recipe maps an input potion and ingredient item to an output potion:

```java
public class MyPotionRecipes {
    private static final Map<BrewingKey, Holder<Potion>> RECIPES = new HashMap<>();

    static {
        // Example: Awkward Potion + Custom Herb = Custom Potion
        put(Potions.AWKWARD, MyItems.CUSTOM_HERB.get(), MyPotions.CUSTOM_POTION.get());

        // Example: Custom Potion + Glowstone = Strong Custom Potion
        put(MyPotions.CUSTOM_POTION.get(), Items.GLOWSTONE_DUST, MyPotions.STRONG_CUSTOM_POTION.get());
    }

    private static void put(Holder<Potion> input, Item ingredient, Holder<Potion> output) {
        RECIPES.put(new BrewingKey(input, ingredient), output);
    }

    public static boolean hasRecipe(Holder<Potion> inputPotion, ItemStack ingredient) {
        return RECIPES.containsKey(new BrewingKey(inputPotion, ingredient.getItem()));
    }

    public static Holder<Potion> getOutput(Holder<Potion> inputPotion, ItemStack ingredient) {
        return RECIPES.get(new BrewingKey(inputPotion, ingredient.getItem()));
    }

    // BrewingKey class (same as in BrewingRecipeItem)
    private static class BrewingKey {
        private final Holder<Potion> potion;
        private final Item ingredient;
        private final int hashCode;

        BrewingKey(Holder<Potion> potion, Item ingredient) {
            this.potion = potion;
            this.ingredient = ingredient;
            this.hashCode = System.identityHashCode(potion.value()) ^ ingredient.hashCode();
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BrewingKey other)) return false;
            return this.potion.value() == other.potion.value() && this.ingredient == other.ingredient;
        }

        @Override
        public int hashCode() {
            return hashCode;
        }
    }
}
```

### Step 2: Create the Module Class

Extend `ProcessingModuleItem` and implement brewing logic. The slot layout uses 3 potion input slots and 1 ingredient slot, with Blaze Powder auto-detected as fuel:

```java
public class DistilleryModuleItem extends ProcessingModuleItem {
    private static final String NBT_KEY = "DistilleryModes";
    private static final int BREW_TIME = 200; // ticks per batch
    private static final int MAX_FUEL_TIME = 400; // 20 batches per Blaze Powder

    public enum SlotMode implements ProcessingMode {
        DISABLED("D", 0xFF555555, "No items pass through this side.", ProcessingMode.Role.DISABLED),
        POTION("P", 0xFF9933CC, "Use potion items from the adjacent inventory.", ProcessingMode.Role.INPUT),
        INGREDIENT("G", 0xFF33CC66, "Use ingredients from the adjacent inventory.", ProcessingMode.Role.OTHER);

        private final String labelChar;
        private final int color;
        private final String description;
        private final ProcessingMode.Role role;

        SlotMode(String labelChar, int color, String description, ProcessingMode.Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        @Override public String getLabelChar() { return labelChar; }
        @Override public int getColor() { return color; }
        @Override public String getDescription() { return description; }
        @Override public ProcessingMode.Role getRole() { return role; }
    }

    public DistilleryModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    @Override
    public int getMaxInputs() { return 3; } // 3 potion slots
    @Override
    public int getMaxOutputs() { return 0; } // in-place brewing

    @Override
    protected int getMaxForMode(ProcessingMode mode) {
        if (mode == SlotMode.INGREDIENT) return 1;
        return super.getMaxForMode(mode);
    }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.POTION, SlotMode.INGREDIENT};
    }

    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be,
                                  int slotIndex, ItemStack stack) {
        // Resolve slots
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);

        // Collect potion slots and ingredient slot
        List<Integer> potionSlots = new ArrayList<>();
        int ingredientSlot = -1;
        for (GridDirection dir : GridDirection.VALUES) {
            int slot = getAdjacentSlotIndex(slotIndex, dir);
            if (slot == -1) continue;
            if (modes.get(dir) == SlotMode.POTION) {
                potionSlots.add(slot);
            } else if (modes.get(dir) == SlotMode.INGREDIENT && ingredientSlot == -1) {
                ingredientSlot = slot;
            }
        }

        if (ingredientSlot == -1) return;

        // Read fuel state from module channels
        int fuelTime = be.getModuleData(slotIndex, 0);
        int brewTime = be.getModuleData(slotIndex, 1);
        boolean isBurning = fuelTime > 0;

        // Check ingredient slot for Blaze Powder (fuel) or brewing ingredient
        ItemStack ingredient = be.getItemHandler().getStackInSlot(ingredientSlot);
        if (!ingredient.isEmpty() && ingredient.is(Items.BLAZE_POWDER) && !isBurning) {
            // Load fuel
            ingredient.shrink(1);
            fuelTime = MAX_FUEL_TIME;
            be.setModuleData(slotIndex, 0, fuelTime);
            be.setChanged();
            return;
        }

        // Check if any potion has a valid recipe
        if (!isBurning || ingredient.isEmpty()) return;
        boolean anyRecipe = false;
        for (int potionSlot : potionSlots) {
            ItemStack potion = be.getItemHandler().getStackInSlot(potionSlot);
            if (!potion.isEmpty() && isPotionItem(potion)) {
                Holder<Potion> potionType = getPotionHolder(potion);
                if (potionType != null && MyPotionRecipes.hasRecipe(potionType, ingredient)) {
                    anyRecipe = true;
                    break;
                }
            }
        }
        if (!anyRecipe) return;

        // Brew
        brewTime++;
        be.setModuleData(slotIndex, 1, brewTime);

        if (brewTime >= BREW_TIME) {
            // Batch complete - apply recipes
            for (int potionSlot : potionSlots) {
                ItemStack potion = be.getItemHandler().getStackInSlot(potionSlot);
                if (!potion.isEmpty() && isPotionItem(potion)) {
                    Holder<Potion> potionType = getPotionHolder(potion);
                    if (potionType != null && MyPotionRecipes.hasRecipe(potionType, ingredient)) {
                        Holder<Potion> output = MyPotionRecipes.getOutput(potionType, ingredient);
                        if (output != null) {
                            // Create the output potion in-place
                            ItemStack result = potion.copy();
                            result.set(DataComponents.POTION_CONTENTS,
                                new PotionContents(Optional.of(output), Optional.empty(), Collections.emptyList()));
                            be.getItemHandler().setStackInSlot(potionSlot, result);
                        }
                    }
                }
            }
            // Consume ingredient and fuel
            ingredient.shrink(1);
            fuelTime -= 20;
            brewTime = 0;
            be.setModuleData(slotIndex, 0, fuelTime);
            be.setModuleData(slotIndex, 1, brewTime);
        }
        be.setChanged();
    }

    // Helper methods for potion type checking and extraction
    // (similar to BrewingModuleItem helpers)
}
```

### Step 3: Register and Configure

Follow the standard registration steps (sections 8-10 of this guide):

- Register the item with NeoForge
- Create item and overlay textures
- Add to `praeteritum_futurum:machine_modules` and `processing_modules` tags
- Add language keys and a crafting recipe

### Important Notes

- **In-place brewing**: Potions transform in their input slots, so no output slots are needed. This fits within the 4-adjacent-slot limit.
- **Fuel**: Blaze Powder is auto-detected from the ingredient slot. Each powder provides 20 brew batches.
- **PotionContents constructor**: Always pass `Optional.empty()` and `Collections.emptyList()` for the custom effects parameter. Passing `null` will cause a crash when serializing potions.
- **Splash and lingering conversions**: If your mod has splash/lingering-style conversions, handle them as item-type changes (like the Brewing Module does with gunpowder and dragon breath), not as separate potion types.

## 15. Inline Overlay System

The inline overlay system lets modules render custom UI directly on the machine config screen, without opening a separate container menu. This is used by Processing modules, the Jukebox Module, the Ejection Module, and the IO Module.

### Enabling Inline Overlays

Override `opensInlineOverlay()` to return `true`. This tells `MachineInfoScreen` to set up the overlay rendering pipeline for your module:

```java
@Override
public boolean opensInlineOverlay() {
    return true;
}
```

When `false` (the default), the module opens a separate container menu via `IConfigurableModule` instead.

### Overlay Rendering Lifecycle

When a player clicks a module slot that has an inline overlay, this is the call sequence:

1. **`isInsideOverlay(mouseX, mouseY, slotX, slotY)`** - called during mouse events to determine if the click is within the overlay area. Override to expand the clickable area beyond the center slot (e.g., to include direction buttons).
2. **`handleCustomClick(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex, minecraft)`** - called on click. Handle button clicks, mode cycling, etc.
3. **`renderCustomOverlay(graphics, slotX, slotY, stack, blockEntity, font)`** - called every render frame while the overlay is open. Draw your buttons, labels, and indicators here.
4. **`isCloseButton(mouseX, mouseY, slotX, slotY)`** - called to detect clicks on the close (X) button. All modules use the same standard position above the center slot.

### Module-owned inline panels

Use a module-owned panel when a setting needs a larger inline view than the normal direction overlay, but should remain inside the Machine Framework screen. Implement `IModulePanelProvider` on the module item and return a stable, server-safe `ModulePanel` definition. Register that definition once with `ModulePanelRegistry` during common mod setup, before machine menus can be opened, and register the corresponding `ModulePanelClientView` in `ModulePanelClientRegistry` during client setup. The machine screen hosts the panel and handles modal boundaries; the module's definition owns state and slots, while its client view owns rendering and interactions. Feeder and Grinder demonstrate module-owned settings panels; Crafter demonstrates panel-owned slots and Recipe/Contents states.

`ModulePanel` provides these extension points:

- `getBounds()` defines the panel rectangle in GUI pixels relative to the machine GUI origin.
- `createMenuSlots(MenuContext)` declares module-owned `IItemHandler` slots. It runs on both logical sides, so return stable slot IDs, handler order, and coordinates. `SlotDefinition.panelSlot` is panel-local, `handlerSlot` indexes the supplied handler, and `x`/`y` are relative to the GUI origin. The menu reserves one shared slot bank per registered panel type, even if no matching module is installed yet.
- `MenuContext` exposes the active module slot and stack, registry access, edit permission, active-slot checks, and a shared persistent-handler factory. It intentionally hides `MachineInfoMenu` and `MachineFrameworkBlockEntity`. A slot handler may use the context dynamically because the module can be inserted after the menu was opened.
- `getInitialState()` and `isValidState(int)` declare transient panel state. `isMenuSlotActive(panelSlot, state)` controls which panel slots are interactive in each state. State changes made through the host callback update the local menu and are sent to the server for active-menu, module, and state validation; this UI state is not stored on the module or broadcast to other players' menus.
- `ModulePanelClientView.render(Context)` draws panel content. Use `Context.renderMenuSlot(slot)` for ordinary menu slot rendering and `Context.panelX()` / `Context.panelY()` for absolute panel coordinates. Its context provides the machine position, carried stack, panel-slot lookup, and host callbacks without exposing the concrete menu or block entity.
- `ModulePanelClientView.mouseClicked(Context)` handles module-specific controls and returns whether the click was consumed. The context provides callbacks to change transient state or close the panel.
- `allowsMenuSlotTooltip(...)` and `getTooltip(...)` control tooltips without exposing tooltips from covered machine controls.

`MachineInfoMenu` reserves panel slots from registered definitions so panels still have slots when a player inserts the module after opening the menu. The common `ModulePanel` definition must not reference client-only classes: the machine menu constructs it on both physical sides. Register its client view separately in the client entry point using the same panel ID. The machine host forwards clicks only to the active panel's active slots and the player's inventory; covered machine slots remain blocked. Use a serverbound packet for changes to module data and validate the machine, selected module, panel state, and configuration permission on the server. The host's state callback only changes the transient panel state and does not replace module-specific setting packets.

The provider should return a stable panel definition. Keep rendering and click handling on the client side, treat the carried stack as display data, and enforce item or configuration rules again in the module's item handler or server packet handler. The host checks slot activity and edit permission, but modules still validate item acceptance and any custom packet payload. This API is experimental and may change.

### Center Slot Management

The center slot (the module slot itself) can serve different purposes depending on the module. The system provides hooks to control its behavior:

| Hook | Purpose | Default |
|------|---------|---------|
| `usesCenterSlot()` | Whether the module uses the center slot at all | `false` |
| `allowsCenterSlotInteraction()` | Whether clicks on the center slot pass through to normal inventory interaction while the overlay is open | `false` |
| `hasConfigSlot()` | Whether the center slot holds a ghost config item (stored in NBT) | `false` |
| `hasInteractableInventorySlot()` | Whether the module's inventory slot is player-accessible in the machine UI | `false` |
| `isItemValidForSlot(stack, blockEntity, slotIndex)` | Whether an item can be placed in the module's inventory slot (used to decide click behavior: place item vs. open config) | `false` |
| `hidesSlotItemInMachineScreen(stack, blockEntity, slotIndex)` | Whether the module's slot item should be hidden in the machine screen so the overlay fully covers the slot | `false` |

**When `usesCenterSlot()` is `false`:** The overlay renders a dark hatch lid over the center slot to clearly indicate it has no function. Use `drawDarkHatchLid(graphics, slotX, slotY)` in your overlay.

**When `usesCenterSlot()` is `true`:** The module controls how the center slot renders. Examples:
- **Ghost item** (Stonecutter, Anvil): `hasConfigSlot()` returns `true`; the overlay renders a gray background + ghost item.
- **Real inventory** (Jukebox): `allowsCenterSlotInteraction()` returns `true`; the real item is visible through normal slot rendering.
- **Custom rendering** (Anvil): The overlay renders a button with a label that opens a text input panel.

### UI Drawing Helpers

`BaseModuleItem` and `ProcessingModuleItem` provide protected helper methods to avoid duplicating UI rendering code across modules:

| Helper | Class | Description |
|--------|-------|-------------|
| `drawCloseButton(graphics, font, slotX, slotY)` | `BaseModuleItem` | Draws the standard 16-by-16 close (X) button with raised border - position is controlled by the `slotX`/`slotY` parameters passed |
| `drawDarkHatchLid(graphics, slotX, slotY)` | `BaseModuleItem` | Draws a dark gray panel over the center slot to indicate it has no function |
| `drawDirectionButtons(graphics, font, slotX, slotY, blockEntity, modes)` | `ProcessingModuleItem` | Draws the 4 direction buttons (U/D/L/R) around a module slot, with border awareness |
| `drawProcessingButton(graphics, font, x, y, mode)` | `ProcessingModuleItem` | Draws a single direction button with the mode's color and label |
| `drawProcessingButtonWithCheck(graphics, font, slotIndex, blockEntity, x, y, dir, mode)` | `ProcessingModuleItem` | Like `drawProcessingButton`, but checks if the adjacent module type is allowed and renders disabled if not |

**Usage example:**

```java
@Override
public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                 MachineFrameworkBlockEntity blockEntity, Font font) {
    // Direction buttons (from ProcessingModuleItem)
    Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
    drawDirectionButtons(graphics, font, slotX, slotY, blockEntity, modes);

    // Center slot - dark hatch lid if unused
    if (!usesCenterSlot()) {
        drawDarkHatchLid(graphics, slotX, slotY);
    }

    // Close button
    drawCloseButton(graphics, font, slotX, slotY);
}
```

### Click Detection Helpers

| Helper | Class | Description |
|--------|-------|-------------|
| `getClickedDirection(slotX, slotY, mx, my, slotIndex)` | `BaseModuleItem` | Determines which direction button (U/D/L/R) was clicked, with border awareness. Returns `null` if no button was clicked. |
| `isInsideButton(mx, my, x, y)` | `BaseModuleItem` (static) | Checks if the mouse is inside a 16-by-16 button centered at `(x, y)`. |
| `isShiftHeld()` | `BaseModuleItem` | Returns whether the player is holding shift during a GUI interaction. Wraps `Screen.hasShiftDown()` for reliable shift detection. |

### Slot Hiding

Override `shouldHideSlot(configuringSlotIndex, targetSlotIndex)` to control which adjacent slots are hidden when the overlay is open. The default implementation hides the module slot and its 4 adjacent neighbors, plus the diagonal bottom-left slot.

### Overlay Slot Index

All modules inherit `getOverlaySlotIndex()` and `setOverlaySlotIndex()` from `BaseModuleItem`. The overlay renderer sets the slot index before calling `renderCustomOverlay()`, enabling border-aware button rendering and adjacent-module detection. You don't need to manage this manually - just call `getOverlaySlotIndex()` when you need to know the grid slot position.

### Module Removal Guard

Override `mayPickupModule()` to return `false` while the module is in a state that should prevent removal. The `ModuleConfigSlotItemHandler` checks both the inventory slot emptiness and this hook - both must pass for the module to be removable.

```java
@Override
public boolean mayPickupModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
    // Lock the module while a song is playing
    return getProgressPercent(stack, blockEntity, slotIndex) <= 0;
}
```

### Complete Overlay Example

Here's a minimal inline overlay module:

```java
public class MyOverlayModule extends BaseModuleItem {
    public MyOverlayModule(Properties properties) {
        super(properties);
    }

    @Override
    public boolean opensInlineOverlay() {
        return true;
    }

    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        // Cover the center slot and a button above it
        boolean center = mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16;
        boolean button = BaseModuleItem.isInsideButton(mouseX, mouseY, slotX + 8, slotY - 10);
        boolean close = isCloseButton(mouseX, mouseY, slotX, slotY);
        return center || button || close;
    }

    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY,
                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                   int slotIndex, Minecraft minecraft) {
        if (isCloseButton(mouseX, mouseY, slotX, slotY)) {
            // Close the overlay
            minecraft.screen.close();
            return;
        }
        if (BaseModuleItem.isInsideButton(mouseX, mouseY, slotX + 8, slotY - 10)) {
            // Handle custom button click
            // ...
        }
    }

    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY,
                                     ItemStack stack, MachineFrameworkBlockEntity blockEntity, Font font) {
        // Custom button above the center slot
        graphics.fill(slotX - 6, slotY - 18, slotX + 22, slotY - 2, 0xFF888888);
        graphics.fill(slotX - 5, slotY - 17, slotX + 21, slotY - 3, 0xFF44AA44);
        graphics.drawCenteredString(font, "GO", slotX + 8, slotY - 14, 0xFFFFFF);

        // Center slot - unused, show dark hatch lid
        drawDarkHatchLid(graphics, slotX, slotY);

        // Close button
        drawCloseButton(graphics, font, slotX, slotY);
    }
}
```

## 16. Module Object Storage & Cleanup

Modules sometimes need to keep runtime objects available across ticks (e.g., song players or timers) and clean them up when the machine block is removed. The block entity provides two generic systems so modules can manage their own lifecycle without the block entity knowing about module-specific state.

### Module Object Storage

The block entity maintains a map of module slot indices to arbitrary objects. Modules use `setModuleObject()` to store an object and `getModuleObject(slotIndex, ObjectType.class)` to retrieve it with a runtime type check. The getter returns `null` when the slot has no stored object and throws `ClassCastException` if the stored value has the wrong type.

```java
// Store an object (e.g., a JukeboxSongPlayer)
be.setModuleObject(slotIndex, myObject);

// Retrieve it later
MyObject obj = be.getModuleObject(slotIndex, MyObject.class);

// Remove it (pass null)
be.setModuleObject(slotIndex, (MyObject) null);
```

**How it works:** The block entity stores objects in a `Map<Integer, Object>` keyed by module slot index. The map is runtime-only and is not serialized to world NBT, so it is not durable across block-entity recreation. Store persistent values in module stack data or data channels instead. When the machine block is removed, registered cleanup actions run and the runtime maps are cleared; this is not a chunk-unload callback.

**Example use case:** The Jukebox Module stores a `JukeboxSongPlayer` instance so it remains available to that server-side block entity between ticks. A registered cleanup stops it when the machine block is removed; saved module state is handled separately.

### Module Cleanup

When a machine block is removed, registered module cleanup actions are executed. This lets modules stop ongoing operations (sounds, timers, or connections) before the block entity is removed. This callback is not invoked merely because a chunk unloads.

```java
// Register a cleanup action (called when the machine block is removed or replaced)
be.registerModuleCleanup(slotIndex, () -> {
    // Stop any ongoing operations
    myObject.stop();
});
```

**How it works:** The block entity stores cleanup runnables in a `Map<Integer, Runnable>`. When the machine block is removed or replaced (via `onRemove()`, except during piston movement), it calls `runAllModuleCleanups()`, which executes all registered runnables and clears both the cleanup map and the module object map. If an action throws, the error is logged and the remaining cleanup actions still run. Chunk unload alone does not invoke this cleanup.

**Example use case:** The Jukebox Module registers a cleanup that stops the `JukeboxSongPlayer` when the machine block is removed, preventing orphaned sounds from continuing to play.

### Combined Usage Pattern

The typical pattern for modules that need a runtime object across machine ticks:

```java
@Override
protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity be,
                              int slotIndex, ItemStack stack) {
    // Get or create the runtime object
    MyObject obj = be.getModuleObject(slotIndex, MyObject.class);
    if (obj == null) {
        MyObject createdObject = new MyObject();
        be.setModuleObject(slotIndex, createdObject);
        // Register cleanup for when the machine block is removed
        be.registerModuleCleanup(slotIndex, () -> createdObject.stop(level));
        obj = createdObject;
    }
    // Use the object...
    obj.doSomething();
}
```

---

## Module Implementation Checklist

- [ ] Choose direct `Item` composition with the needed interfaces, or extend a suitable base class for its shared behavior
- [ ] Implement the callbacks and override the hooks required by the chosen interfaces and base class
- [ ] Register the item with NeoForge registry
- [ ] Create item texture (`textures/item/<name>.png`)
- [ ] Add an overlay texture (`textures/gui/container/<name>_overlay.png`) only if the chosen UI uses one
- [ ] Create item model JSON
- [ ] Add language keys
- [ ] Add to `praeteritum_futurum:machine_modules` tag
- [ ] (Optional) Add to `processing_modules` / `configurable_modules` tags
- [ ] (Optional) Add a crafting recipe
