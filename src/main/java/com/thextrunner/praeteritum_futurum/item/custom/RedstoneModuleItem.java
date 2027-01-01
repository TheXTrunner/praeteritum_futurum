package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuContext;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMenuProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMachineRedstone;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.network.ClientboundRedstoneCircuitStatePacket;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuitState;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneComponent;
import com.thextrunner.praeteritum_futurum.redstone.RedstoneSlotData;
import com.thextrunner.praeteritum_futurum.screen.ModMenuTypes;
import com.thextrunner.praeteritum_futurum.screen.RedstoneConfigMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.ticks.TickPriority;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Redstone Module — acts like a modified double chest (54-slot inventory) for redstone components.
 * <p>
 * This is the entry point for the Logic Layer in the three-layer architecture. It bridges
 * the Inventory Layer (menu slots with ItemStacks) and the Logic Layer (circuit simulation).
 * When circuit evaluation is triggered by its configured cadence, a scheduled component tick,
 * or a component inventory/configuration change, it syncs inventory items to the circuit,
 * settles connected redstone modules as one circuit, and sends computed states to clients.
 * <p>
 * <b>Three-Layer Architecture:</b>
 * <ul>
 *   <li><b>Inventory → Logic sync</b> — {@link #syncCircuitFromInventory(ItemStack, HolderLookup.Provider)}
 *   reads items from menu slots and populates the {@link com.thextrunner.praeteritum_futurum.redstone.RedstoneCircuit}</li>
 *   <li><b>Logic simulation</b> — {@link #tickMachineCircuits} settles all adjacent modules
 *   together, then creates state snapshots and sends them to clients</li>
 *   <li><b>Logic → Render sync</b> — sends {@link ClientboundRedstoneCircuitStatePacket}
 *   to all players tracking the chunk, so the client screen has current data</li>
 * </ul>
 * <p>
 * Players place redstone components (dust, repeater, comparator, torch, lever, button, observer,
 * redstone block, scrap-block walls, signal source, Block Detector, Item Detector, and Entity Detector)
 * into the 54-slot grid. The module stores these items in NBT (like a real chest) and evaluates
 * the circuit at a configurable interval when it has no timed components. Circuits containing
 * repeaters, comparators, attached torches, or observers are evaluated every game tick, and
 * scheduled transitions or component changes can trigger additional evaluations. In Config Mode,
 * left-click toggles levers/comparator modes, cycles repeater delay, presses buttons, opens the
 * Signal Source editor, or configures detector targets. Right-click rotates directional components,
 * cycles attachments, or selects a detector's corner sensing side.
 * <p>
 * <b>Server-side tick flow:</b>
 * <ol>
 *   <li>Sync all redstone module circuits from their inventories</li>
 *   <li>Read world inputs and snapshot previous shared-wall outputs</li>
 *   <li>Settle modules together, running 16 internal propagation passes per round</li>
 *   <li>Schedule future repeater/comparator/torch transitions; due transitions run from the machine block's scheduled tick</li>
 *   <li>Save circuit state and aggregate output channels</li>
 *   <li>Create state snapshots and send them to tracking clients</li>
 * </ol>
 * <p>
 * <b>Immediate click handling:</b>
 * After a component inventory change or server-handled configuration action, the server
 * immediately runs propagation and sends updated states to clients via
 * {@link #propagateAndSendState(Level, BlockPos)}. This provides visual feedback without waiting
 * for the next periodic or scheduled evaluation.
 */
public class RedstoneModuleItem extends LogisticsModuleItem
        implements IModuleMenuProvider, IModuleAnalogOutput, IModuleMachineRedstone {
    /** Returns no overview text when no machine context is available to inspect the circuit inventory.
     *
     * @param stack Redstone Module stack
     * @return an empty list; use the contextual overload to report configured components
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return List.of();
    }

    /** Reports how many circuit positions contain components when the module is installed in a machine.
     *
     * @param stack Redstone Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return one status line, or no lines when the machine context is unavailable
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        if (blockEntity == null || blockEntity.getLevel() == null) return List.of();
        int componentCount = getCircuitComponentCount(stack, blockEntity.getLevel().registryAccess());
        return List.of(Component.translatable("tooltip.praeteritum_futurum.redstone.circuit_slots",
                componentCount, GRID_SIZE).withStyle(componentCount > 0
                ? ChatFormatting.GREEN : ChatFormatting.GRAY));
    }

    /** Checks whether the module's component inventory contains any installed circuit parts.
     *
     * @param stack Redstone Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return whether the machine-context overview can report at least one configured component
     */
    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        return blockEntity != null && blockEntity.getLevel() != null
                && getCircuitComponentCount(stack, blockEntity.getLevel().registryAccess()) > 0;
    }

    /** Counts occupied positions in the saved circuit component inventory.
     *
     * @param stack Redstone Module stack to inspect
     * @param registries registry access used to load saved item stacks
     * @return number of occupied component positions
     */
    private static int getCircuitComponentCount(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler inventory = getRedstoneInventory(stack, registries);
        int componentCount = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            if (!inventory.getStackInSlot(slot).isEmpty()) componentCount++;
        }
        return componentCount;
    }

    /** Circuit component inventory size, matching {@link RedstoneCircuit#GRID_SIZE}. */
    public static final int GRID_SIZE = RedstoneCircuit.GRID_SIZE; // 54 slots
    private static final ResourceLocation REDSTONE_LINK_ICON = ResourceLocation.fromNamespaceAndPath(
            PraeteritumFuturumMod.MODID, "textures/gui/redstone/control_bolt.png");


    /** Creates a Redstone Module with the supplied item properties.
     *
     * @param properties item registration properties
     */
    public RedstoneModuleItem(Properties properties) {
        super(properties);
    }

    /** Excludes this module from per-module ticking because the machine redstone callback evaluates
     * all circuits together, once per machine evaluation.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine containing this module
     * @param slotIndex installed module slot
     * @param stack Redstone Module stack
     * @return always {@code false}; circuit work is scheduled at machine scope
     */
    @Override
    public boolean shouldParticipateInModuleTick(Level level, BlockPos pos,
                                                  MachineFrameworkBlockEntity blockEntity,
                                                  int slotIndex, ItemStack stack) {
        // Circuits are evaluated once through machine-level redstone callbacks, not per module tick.
        return false;
    }

    /** Shows adjacent redstone links and modules whose redstone controls consume this circuit's output.
     *
     * @param stack Redstone Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex circuit module slot
     * @return directional indicators for connected circuits, I/O faces, and controlled modules
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;

            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentStack.getItem() instanceof RedstoneModuleItem || hasEnabledRedstoneIoFace(adjacentStack)) {
                indicators.add(new ModuleFlowIndicator(direction,
                        ModuleFlowIndicator.FlowDirection.NONE,
                        ModuleFlowIndicator.Shape.SIGNAL_LINK, 0xFFFF2020, REDSTONE_LINK_ICON));
                continue;
            }

            if (!(adjacentStack.getItem() instanceof BaseModuleItem adjacentModule)
                    || !adjacentModule.supportsRedstoneControl()
                    || adjacentModule.getRedstoneControlMode(adjacentStack) == RedstoneControlMode.IGNORE) {
                continue;
            }

            indicators.add(new ModuleFlowIndicator(direction,
                    ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE,
                    ModuleFlowIndicator.Shape.CHEVRON, 0xFFFF5555));
        }
        return indicators;
    }

    /**
     * Returns the live adjacent-module input shown by the Machine Mode connector indicator.
     * A value is present only when an analog-output module is directly beside this Redstone Module and a
     * comparator on that matching circuit edge points its rear input toward the module.
     *
     * @param level world containing the machine
     * @param machinePos machine block position
     * @param blockEntity machine containing this Redstone Module and its neighbor
     * @param redstoneModuleSlot Redstone Module grid slot
     * @param direction direction from the Redstone Module toward the adjacent module
     * @return adjacent analog output strength, clamped to 0-15, or zero when no matching input applies
     */
    public int getAdjacentComparatorInputSignal(Level level, BlockPos machinePos,
                                                MachineFrameworkBlockEntity blockEntity,
                                                int redstoneModuleSlot, GridDirection direction) {
        if (level == null || blockEntity == null || direction == null
                || redstoneModuleSlot < 0 || redstoneModuleSlot >= blockEntity.getGridSize()) {
            return 0;
        }

        int adjacentSlot = direction.getAdjacentSlotIndex(redstoneModuleSlot, blockEntity.getGridRows());
        if (adjacentSlot < 0) return 0;
        ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
        if (!(adjacentStack.getItem() instanceof IModuleAnalogOutput analogOutput)) return 0;

        Direction circuitEdge = switch (direction) {
            case UP -> Direction.NORTH;
            case DOWN -> Direction.SOUTH;
            case LEFT -> Direction.WEST;
            case RIGHT -> Direction.EAST;
        };
        RedstoneCircuit circuit = RedstoneCircuit.fromStack(
                blockEntity.getModuleHandler().getStackInSlot(redstoneModuleSlot), level.registryAccess());
        boolean hasBoundaryComparator = false;
        for (int comparatorSlot = 0; comparatorSlot < RedstoneCircuit.GRID_SIZE; comparatorSlot++) {
            RedstoneSlotData comparator = circuit.getSlotData(comparatorSlot);
            if (comparator != null && comparator.type == RedstoneComponent.COMPARATOR
                    && RedstoneCircuit.getInputDirection(comparator.rotation) == circuitEdge
                    && RedstoneCircuit.getBoundaryDirections(comparatorSlot).contains(circuitEdge)) {
                hasBoundaryComparator = true;
                break;
            }
        }
        if (!hasBoundaryComparator) return 0;

        return Math.clamp(analogOutput.getComparatorOutputSignal(
                level, machinePos, blockEntity, adjacentSlot, adjacentStack), 0, 15);
    }

    /** Checks whether an adjacent I/O Module has a face participating in redstone routing.
     *
     * @param stack adjacent module stack
     * @return whether any face is configured as INPUT, OUTPUT, or OPEN
     */
    private static boolean hasEnabledRedstoneIoFace(ItemStack stack) {
        if (!(stack.getItem() instanceof IoModuleItem ioModule)) return false;
        return ioModule.getFaceModes(stack).values().stream()
                .anyMatch(mode -> mode == IoModuleItem.FaceMode.INPUT
                        || mode == IoModuleItem.FaceMode.OUTPUT
                        || mode == IoModuleItem.FaceMode.OPEN);
    }

    /** Draws the circuit-grid overlay on the module's inventory slot.
     *
     * @param graphics screen graphics
     * @param slot displayed module slot
     * @param stack Redstone Module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/redstone_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Opens the circuit editor with the installed module and machine slot encoded for the menu.
     *
     * @param player player opening the configuration menu
     * @param moduleStack Redstone Module stack to edit
     * @param slotIndex installed module slot
     * @param blockPos machine block position
     */
    @Override
    public void openConfiguration(ServerPlayer player, ItemStack moduleStack, int slotIndex, BlockPos blockPos) {
        SimpleMenuProvider provider = new SimpleMenuProvider(
                (containerId, playerInventory, p) -> new RedstoneConfigMenu(
                        ModMenuTypes.REDSTONE_MODULE_CONFIG_MENU.get(),
                        containerId, playerInventory, moduleStack, slotIndex, blockPos),
                moduleStack.getHoverName()
        );

        player.openMenu(provider, buf -> {
            ItemStack.STREAM_CODEC.encode(buf, moduleStack);
            buf.writeInt(slotIndex);
            buf.writeBlockPos(blockPos);
        });
    }

    /** Adds one component-only slot for each position in the circuit's 9-by-6 grid.
     *
     * <p>When installed, the inventory handler is backed by the machine's module-inventory cache;
     * otherwise the module stack's saved inventory is edited directly.
     *
     * @param playerInventory player inventory used to resolve the current world and registry access
     * @param moduleStack Redstone Module stack whose component inventory is displayed
     * @param blockPos machine position, if installed
     * @param slotAdder consumer that adds each generated menu slot
     * @param moduleSlotIndex installed machine slot, or a negative value when not installed
     */
    @Override
    public void addModuleSlots(Inventory playerInventory, ItemStack moduleStack, BlockPos blockPos,
                               Consumer<Slot> slotAdder, int moduleSlotIndex) {
        HolderLookup.Provider registries = playerInventory.player.registryAccess();
        MachineFrameworkBlockEntity blockEntity = playerInventory.player.level().getBlockEntity(blockPos)
                instanceof MachineFrameworkBlockEntity machine ? machine : null;
        ItemStackHandler inventory = blockEntity != null && moduleSlotIndex >= 0
                ? blockEntity.getOrCreateModuleInventoryHandler(moduleSlotIndex, moduleStack, GRID_SIZE, registries,
                        stack -> getRedstoneInventory(stack, registries),
                        (stack, handler) -> saveRedstoneInventory(stack, handler, registries))
                : getRedstoneInventory(moduleStack, registries);

        // Add slots in a 9×6 grid layout (matching double chest: 9 columns × 6 rows)
        for (int row = 0; row < RedstoneCircuit.GRID_HEIGHT; row++) {
            for (int col = 0; col < RedstoneCircuit.GRID_WIDTH; col++) {
                int index = row * RedstoneCircuit.GRID_WIDTH + col;
                slotAdder.accept(new SlotItemHandler(inventory, index, 8 + col * 18, 18 + row * 18) {
                    /** Accepts only items registered as redstone circuit components.
                     *
                     * @param stack item offered to this component slot
                     * @return whether the item can occupy this circuit position
                     */
                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        // Only allow redstone component items
                        return isRedstoneComponentItem(stack);
                    }

                    /** Limits each circuit position to one component item.
                     *
                     * @param stack item being placed
                     * @return one item
                     */
                    @Override
                    public int getMaxStackSize(@NotNull ItemStack stack) {
                        // Max 1 item per slot, like modules in the config screen
                        return 1;
                    }

                    /** Allows players to remove components from the circuit grid.
                     *
                     * @param player player attempting to take the item
                     * @return always {@code true}
                     */
                    @Override
                    public boolean mayPickup(@NotNull Player player) {
                        return true; // Allow picking up components
                    }
                });
            }
        }
    }

    /** Copies the menu's component slots back into the module's saved inventory data.
     *
     * @param menu open module menu context
     * @param registries registry access used to serialize component stacks
     */
    @Override
    public void saveMenuData(IModuleMenuContext menu, HolderLookup.Provider registries) {
        ItemStackHandler inventory = getRedstoneInventory(menu.getModuleStack(), registries);
        for (int slot = 0; slot < GRID_SIZE && slot < menu.getSlots().size(); slot++) {
            inventory.setStackInSlot(slot, menu.getSlots().get(slot).getItem());
        }
        saveRedstoneInventory(menu.getModuleStack(), inventory, registries);
    }

    /** Applies normal inventory clicks, then immediately persists and propagates server-side edits.
     *
     * @param menu open module menu context
     * @param slotId clicked menu slot
     * @param button mouse button or click-specific button value
     * @param clickType vanilla menu click type
     * @param player player performing the click
     */
    @Override
    public void handleMenuClick(IModuleMenuContext menu, int slotId, int button, ClickType clickType, Player player) {
        // All clicks use vanilla slot handling (place, remove, swap, quick-craft drag, etc.).
        // Component configuration (toggle, rotate, cycle, or edit) is handled by the client screen
        // in Config Mode or while the configure key is held.
        menu.handleVanillaClick(slotId, button, clickType, player);

        // The shared handler persists inventory changes immediately; recompute after each server click.
        if (!player.level().isClientSide()) {
            if (player.level().getBlockEntity(menu.getBlockPos()) instanceof MachineFrameworkBlockEntity blockEntity) {
                blockEntity.markModuleSlotChanged(menu.getSlotIndexInMachine());
            }
            // Immediately propagate and send updated state to the client
            propagateAndSendState(player.level(), menu.getBlockPos());
        }
    }

    /**
     * Recomputes the machine's redstone circuits after a player changes a component.
     * This provides immediate visual feedback without waiting for the next tick.
     *
     * @param level world containing the machine
     * @param pos machine block position
     */
    private void propagateAndSendState(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MachineFrameworkBlockEntity blockEntity) {
            recomputeMachineCircuits(level, pos, blockEntity);
        }
    }

    /**
     * Evaluates all redstone modules in a machine together so adjacent modules behave as
     * one extended circuit instead of depending on module slot tick order.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine whose circuit modules are evaluated
     */
    public static void tickMachineCircuits(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity) {
        if (level.isClientSide()) return;
        int tickRate = Config.getRedstoneEvaluationTickRate();
        boolean hasTimedComponent = false;
        for (int slot = 0; slot < blockEntity.getModuleHandler().getSlots(); slot++) {
            ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(slot);
            if (stack.getItem() instanceof RedstoneModuleItem) {
                RedstoneCircuit circuit = RedstoneCircuit.fromStack(stack, level.registryAccess());
                if (circuit.hasRepeater() || circuit.hasComparator() || circuit.hasAttachedTorch() ||
                    circuit.hasObserver()) {
                    hasTimedComponent = true;
                }
            }
            if (hasTimedComponent) {
                break;
            }
        }
        if (!hasTimedComponent && level.getGameTime() % tickRate != 0) return;
        recomputeMachineCircuits(level, pos, blockEntity);
    }

    /** Recalculates the machine's circuits from the first installed redstone provider's tick callback.
     *
     * <p>Only one provider is allowed to perform machine-wide circuit work so multiple Redstone Modules
     * do not duplicate a tick's evaluation.
     */
    @Override
    public void tickMachineRedstone(Level level, BlockPos machinePos, MachineFrameworkBlockEntity machine,
                                    int moduleSlot, ItemStack moduleStack) {
        if (isPrimaryCircuitProvider(machine, moduleSlot)) {
            tickMachineCircuits(level, machinePos, machine);
        }
    }

    /** Recomputes circuits after a neighboring block changes, on the server and through one provider.
     *
     * @param level world containing the machine
     * @param machinePos machine block position
     * @param machine machine whose circuits may receive changed world inputs
     * @param moduleSlot callback provider's module slot
     * @param moduleStack callback provider's stack
     */
    @Override
    public void onMachineRedstoneNeighborChanged(Level level, BlockPos machinePos,
                                                 MachineFrameworkBlockEntity machine,
                                                 int moduleSlot, ItemStack moduleStack) {
        if (!level.isClientSide() && isPrimaryCircuitProvider(machine, moduleSlot)) {
            recomputeMachineCircuits(level, machinePos, machine);
        }
    }

    /** Processes transitions due at a scheduled machine tick through the primary provider.
     *
     * @param level server world containing the machine
     * @param machinePos machine block position
     * @param machine machine whose scheduled circuit transitions are processed
     * @param moduleSlot callback provider's module slot
     * @param moduleStack callback provider's stack
     */
    @Override
    public void onMachineRedstoneScheduledTick(ServerLevel level, BlockPos machinePos,
                                               MachineFrameworkBlockEntity machine,
                                               int moduleSlot, ItemStack moduleStack) {
        if (isPrimaryCircuitProvider(machine, moduleSlot)) {
            recomputeMachineCircuits(level, machinePos, machine, true);
        }
    }

    /** Checks whether this slot is the first module that provides machine-level circuit behavior.
     *
     * @param machine machine containing the module grid
     * @param moduleSlot module grid slot to check
     * @return whether no earlier slot contains a machine redstone provider
     */
    private static boolean isPrimaryCircuitProvider(MachineFrameworkBlockEntity machine, int moduleSlot) {
        for (int slot = 0; slot < moduleSlot; slot++) {
            if (machine.getModuleHandler().getStackInSlot(slot).getItem() instanceof IModuleMachineRedstone) {
                return false;
            }
        }
        return true;
    }

    /**
     * Handles a machine scheduled block tick in Minecraft's block-tick phase. Timed circuit
     * transitions are processed here so they share the same world scheduler as vanilla redstone.
     *
     * @param level server world containing the machine
     * @param pos machine block position
     */
    public static void tickScheduledMachineCircuits(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MachineFrameworkBlockEntity blockEntity) {
            blockEntity.tickScheduledModuleRedstoneCircuits(level, pos);
        }
    }

    /** Recomputes and syncs all redstone circuits in the machine immediately.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine whose circuit modules are recomputed
     */
    public static void recomputeMachineCircuits(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity) {
        recomputeMachineCircuits(level, pos, blockEntity, false);
    }

    /** Rebuilds circuit inputs, settles shared-wall feedback, applies due transitions, and syncs results.
     *
     * <p>Client worlds are ignored. When requested, due component transitions are processed in event-time
     * order, settling the machine again after any transition changes output.
     *
     * @param level world containing the machine
     * @param pos machine block position
     * @param blockEntity machine whose circuit modules are evaluated
     * @param processDueTicks whether due repeater, comparator, torch, button, and observer events are processed
     */
    private static void recomputeMachineCircuits(Level level, BlockPos pos,
                                                  MachineFrameworkBlockEntity blockEntity,
                                                  boolean processDueTicks) {
        if (level.isClientSide()) return;
        long gameTime = level.getGameTime();

        int moduleCount = blockEntity.getModuleHandler().getSlots();
        RedstoneCircuit[] circuits = new RedstoneCircuit[moduleCount];
        ItemStack[] moduleStacks = new ItemStack[moduleCount];
        int[][] worldCircuitInputs = new int[moduleCount][];

        for (int slot = 0; slot < moduleCount; slot++) {
            ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(slot);
            if (stack.getItem() instanceof RedstoneModuleItem redstoneModule) {
                circuits[slot] = redstoneModule.syncCircuitFromInventory(stack, level.registryAccess());
                moduleStacks[slot] = stack;
                worldCircuitInputs[slot] = gatherWorldCircuitInputs(blockEntity, slot);
                updateDetectorStates(level, pos, blockEntity, slot, circuits[slot]);
                updateComparatorModuleInputs(level, pos, blockEntity, slot, circuits[slot]);
                updateObserverModuleInputs(level, pos, blockEntity, slot, circuits[slot]);
            }
        }

        int[][] aggregateOutputs = settleMachineCircuits(blockEntity, circuits, worldCircuitInputs);
        for (RedstoneCircuit circuit : circuits) {
            if (circuit != null) circuit.updateObserverInputs(gameTime);
        }

        if (processDueTicks) {
            // Components due together read the same settled inputs before shared modules re-settle.
            for (int event = 0; event < moduleCount * RedstoneCircuit.GRID_SIZE; event++) {
                long nextTickTime = Long.MAX_VALUE;
                for (int slot = 0; slot < moduleCount; slot++) {
                    RedstoneCircuit circuit = circuits[slot];
                    if (circuit == null) continue;
                    long repeaterTickTime = circuit.getNextRepeaterTickTime();
                    long comparatorTickTime = circuit.getNextComparatorTickTime();
                    long torchTickTime = circuit.getNextTorchTickTime();
                    long buttonTickTime = circuit.getNextButtonTickTime();
                    long observerTickTime = circuit.getNextObserverTickTime();
                    if (repeaterTickTime >= 0 && repeaterTickTime <= gameTime && repeaterTickTime < nextTickTime) {
                        nextTickTime = repeaterTickTime;
                    }
                    if (comparatorTickTime >= 0 && comparatorTickTime <= gameTime && comparatorTickTime < nextTickTime) {
                        nextTickTime = comparatorTickTime;
                    }
                    if (torchTickTime >= 0 && torchTickTime <= gameTime && torchTickTime < nextTickTime) {
                        nextTickTime = torchTickTime;
                    }
                    if (buttonTickTime >= 0 && buttonTickTime <= gameTime && buttonTickTime < nextTickTime) {
                        nextTickTime = buttonTickTime;
                    }
                    if (observerTickTime >= 0 && observerTickTime <= gameTime && observerTickTime < nextTickTime) {
                        nextTickTime = observerTickTime;
                    }
                }
                if (nextTickTime == Long.MAX_VALUE) break;

                boolean outputChanged = false;
                for (RedstoneCircuit circuit : circuits) {
                    if (circuit != null) {
                        outputChanged |= circuit.processRepeaterTicksAt(nextTickTime);
                        outputChanged |= circuit.processComparatorTicksAt(nextTickTime);
                        outputChanged |= circuit.processTorchTicksAt(nextTickTime);
                        outputChanged |= circuit.processButtonTicksAt(nextTickTime);
                        outputChanged |= circuit.processObserverTicksAt(nextTickTime);
                    }
                }
                if (outputChanged) {
                    aggregateOutputs = settleMachineCircuits(blockEntity, circuits, worldCircuitInputs);
                    for (RedstoneCircuit circuit : circuits) {
                        if (circuit != null) {
                            circuit.updateObserverInputs(gameTime);
                            circuit.scheduleComparatorTransitions(gameTime);
                            circuit.scheduleTorchTransitions(gameTime);
                        }
                    }
                }
            }
        }

        for (RedstoneCircuit circuit : circuits) {
            if (circuit != null) {
                circuit.scheduleRepeaterTransitions(gameTime);
                circuit.scheduleComparatorTransitions(gameTime);
                circuit.scheduleTorchTransitions(gameTime);
            }
        }

        for (int slot = 0; slot < moduleCount; slot++) {
            RedstoneCircuit circuit = circuits[slot];
            if (circuit == null) continue;

            ItemStack stack = moduleStacks[slot];
            circuit.toStack(stack);
            blockEntity.getModuleHandler().setStackInSlot(slot, stack);

            int[] outputs = aggregateOutputs[slot];
            for (int channel = 0; channel < Math.min(outputs.length, 4); channel++) {
                blockEntity.setModuleData(slot, channel, outputs[channel]);
            }

            if (level instanceof ServerLevel serverLevel) {
                RedstoneCircuitState state = circuit.computeState();
                ClientboundRedstoneCircuitStatePacket packet = new ClientboundRedstoneCircuitStatePacket(
                        pos, slot, state.serializeNBT());
                PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(pos), packet);
            }
        }

        publishIoModuleSignals(blockEntity, circuits);

        boolean hasPendingTick = false;
        for (RedstoneCircuit circuit : circuits) {
            if (circuit != null && (circuit.getNextRepeaterTickTime() >= 0 ||
                    circuit.getNextComparatorTickTime() >= 0 || circuit.getNextTorchTickTime() >= 0 ||
                    circuit.getNextButtonTickTime() >= 0 || circuit.getNextObserverTickTime() >= 0)) {
                hasPendingTick = true;
                break;
            }
        }
        if (hasPendingTick && level instanceof ServerLevel serverLevel &&
                level.getBlockState(pos).getBlock() instanceof MachineFrameworkBlock machineBlock) {
            // Keep one scheduled callback per world tick while transitions are pending. A machine
            // contains many independent grid slots, so a one-tick poll in the scheduled-tick phase
            // avoids one later machine event masking a newly-added earlier event at the same world pos.
            serverLevel.scheduleTick(pos, machineBlock, 1,
                    getNextScheduledTickPriority(circuits, gameTime + 1));
        }
    }

    /** Selects a vanilla machine-tick priority that favors transitions turning a powered output off.
     *
     * @param circuits evaluated circuits containing pending component transitions
     * @param nextGameTime game time being scheduled
     * @return normal when no transition is due, very high for a due turn-off, otherwise high
     */
    private static TickPriority getNextScheduledTickPriority(RedstoneCircuit[] circuits, long nextGameTime) {
        boolean hasDueTransition = false;
        boolean hasTurnOffTransition = false;
        for (RedstoneCircuit circuit : circuits) {
            if (circuit == null) continue;
            for (int slot = 0; slot < RedstoneCircuit.GRID_SIZE; slot++) {
                RedstoneSlotData data = circuit.getSlotData(slot);
                if (data == null) continue;

                boolean repeaterDue = data.repeaterScheduledGameTime >= 0 &&
                        data.repeaterScheduledGameTime <= nextGameTime;
                boolean comparatorDue = data.comparatorScheduledGameTime >= 0 &&
                        data.comparatorScheduledGameTime <= nextGameTime;
                boolean torchDue = data.type == RedstoneComponent.TORCH && data.torchRotation < 4 &&
                        data.torchScheduledGameTime >= 0 && data.torchScheduledGameTime <= nextGameTime;
                if (!repeaterDue && !comparatorDue && !torchDue) continue;
                hasDueTransition = true;

                if (repeaterDue && !data.repeaterLocked && data.repeaterPowered && data.inputStrength == 0) {
                    hasTurnOffTransition = true;
                }
                if (comparatorDue && data.outputSignal > 0 && data.comparatorTargetSignal == 0) {
                    hasTurnOffTransition = true;
                }
                if (torchDue && data.torchPowered && data.inputStrength > 0) {
                    hasTurnOffTransition = true;
                }
            }
        }

        if (!hasDueTransition) return TickPriority.NORMAL;
        return hasTurnOffTransition ? TickPriority.VERY_HIGH : TickPriority.HIGH;
    }

    /** Exposes the strongest of the machine's four redstone output channels to an adjacent comparator.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine whose output channels are read
     * @param slotIndex Redstone Module slot
     * @param moduleStack Redstone Module stack
     * @return strongest output channel, clamped to 0 through 15, or zero for an invalid slot/context
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return 0;
        int strongestSignal = 0;
        for (int channel = 0; channel < 4; channel++) {
            strongestSignal = Math.max(strongestSignal, blockEntity.getModuleData(slotIndex, channel));
        }
        return Math.clamp(strongestSignal, 0, 15);
    }

    /**
     * Recalculates each circuit from the previous round's shared-wall outputs, then compares the
     * weak and strong outputs for stability. If feedback keeps them changing through the safety
     * limit, returns the outputs from the final bounded pass.
     */
    private static int[][] settleMachineCircuits(MachineFrameworkBlockEntity blockEntity,
                                                 RedstoneCircuit[] circuits, int[][] worldCircuitInputs) {
        int[][][] boundaryOutputs = readBoundaryWallOutputs(circuits);
        int[][][] boundaryStrongOutputs = readBoundaryStrongWallOutputs(circuits);
        int[][] aggregateOutputs = new int[circuits.length][];
        for (int round = 0; round <= blockEntity.getGridSize(); round++) {
            for (int slot = 0; slot < circuits.length; slot++) {
                RedstoneCircuit circuit = circuits[slot];
                if (circuit == null) continue;
                int[][] boundaryInputs = gatherSharedWallInputs(slot, boundaryOutputs, blockEntity.getGridRows());
                int[][] boundaryStrongInputs = gatherSharedWallInputs(
                        slot, boundaryStrongOutputs, blockEntity.getGridRows());
                aggregateOutputs[slot] = circuit.propagateSignals(
                        worldCircuitInputs[slot], boundaryInputs, boundaryStrongInputs, round == 0);
            }

            int[][][] nextBoundaryOutputs = readBoundaryWallOutputs(circuits);
            int[][][] nextBoundaryStrongOutputs = readBoundaryStrongWallOutputs(circuits);
            boolean settled = Objects.deepEquals(boundaryOutputs, nextBoundaryOutputs) &&
                    Objects.deepEquals(boundaryStrongOutputs, nextBoundaryStrongOutputs);
            boundaryOutputs = nextBoundaryOutputs;
            boundaryStrongOutputs = nextBoundaryStrongOutputs;
            if (settled) break;
        }
        return aggregateOutputs;
    }

    /** Samples strong world redstone inputs from I/O Modules adjacent to the circuit's four edges.
     *
     * @param blockEntity machine containing the circuit and adjacent I/O Modules
     * @param redstoneModuleSlot circuit module slot
     * @return four strongest edge inputs ordered north, south, west, and east
     */
    private static int[] gatherWorldCircuitInputs(MachineFrameworkBlockEntity blockEntity, int redstoneModuleSlot) {
        int[] inputs = new int[4];
        for (GridDirection direction : GridDirection.VALUES) {
            int ioModuleSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot, direction, blockEntity);
            if (ioModuleSlot < 0) continue;

            ItemStack ioStack = blockEntity.getModuleHandler().getStackInSlot(ioModuleSlot);
            if (!(ioStack.getItem() instanceof IoModuleItem)) continue;

            Direction circuitEdge = switch (direction) {
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                case LEFT -> Direction.WEST;
                case RIGHT -> Direction.EAST;
            };
            int edgeIndex = RedstoneCircuit.getBoundarySideIndex(circuitEdge);
            int signal = blockEntity.getStrongRedstoneInputSignal(ioModuleSlot);
            inputs[edgeIndex] = Math.max(inputs[edgeIndex], signal);
        }
        return inputs;
    }

    /** Updates block, item, and entity detector states from their linked adjacent module and configured target.
     *
     * <p>Block detectors inspect enabled I/O faces without loading chunks; item detectors inspect linked
     * inventory contents, and entity detectors query eligible nearby entities. Sensing-side selection is
     * applied when a detector borders multiple compatible modules.
     *
     * @param level world used for target and entity queries
     * @param machinePos machine position used to resolve I/O face targets
     * @param blockEntity machine containing the detector circuit
     * @param redstoneModuleSlot circuit module slot
     * @param circuit circuit whose detector component states are updated
     */
    private static void updateDetectorStates(Level level, BlockPos machinePos,
                                             MachineFrameworkBlockEntity blockEntity,
                                             int redstoneModuleSlot, RedstoneCircuit circuit) {
        var machineState = blockEntity.getBlockState();
        Direction machineFacing = machineState.hasProperty(MachineFrameworkBlock.FACING)
                ? machineState.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;

        for (int detectorSlot = 0; detectorSlot < RedstoneCircuit.GRID_SIZE; detectorSlot++) {
            RedstoneSlotData detector = circuit.getSlotData(detectorSlot);
            if (detector == null) continue;

            boolean blockDetector = detector.type == RedstoneComponent.BLOCK_DETECTOR;
            boolean itemDetector = detector.type == RedstoneComponent.ITEM_DETECTOR;
            boolean entityDetector = detector.type == RedstoneComponent.ENTITY_DETECTOR;
            if (!blockDetector && !itemDetector && !entityDetector) continue;

            List<Direction> adjacentEdges = new ArrayList<>(2);
            for (Direction circuitEdge : RedstoneCircuit.getBoundaryDirections(detectorSlot)) {
                int adjacentSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot,
                        getGridDirectionForCircuitEdge(circuitEdge), blockEntity);
                if (adjacentSlot < 0) continue;
                ItemStack adjacentModule = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
                if ((blockDetector && adjacentModule.getItem() instanceof IoModuleItem) ||
                        (itemDetector && adjacentModule.getItem() instanceof InventoryModuleItem) ||
                        (entityDetector && adjacentModule.getItem() instanceof IoModuleItem)) {
                    adjacentEdges.add(circuitEdge);
                }
            }

            List<Direction> sensingEdges = new ArrayList<>(2);
            if (adjacentEdges.size() == 1 ||
                    detector.blockDetectorSensingSide == RedstoneCircuit.BLOCK_DETECTOR_SIDE_LEGACY_AUTO) {
                sensingEdges.addAll(adjacentEdges);
            } else if (detector.blockDetectorSensingSide >= 0) {
                Direction selectedEdge = RedstoneCircuit.getBlockDetectorSideDirection(
                        detector.blockDetectorSensingSide);
                if (adjacentEdges.contains(selectedEdge)) {
                    sensingEdges.add(selectedEdge);
                }
            }

            boolean powered = false;
            if (blockDetector) {
                boolean hasTarget = !detector.blockDetectorTarget.isEmpty();
                ResourceLocation targetId = ResourceLocation.tryParse(detector.blockDetectorTarget);
                Block targetBlock = targetId == null
                        ? null
                        : BuiltInRegistries.BLOCK.getOptional(targetId).orElse(null);
                if (!hasTarget || targetBlock != null && targetBlock != Blocks.AIR) {
                    for (Direction circuitEdge : sensingEdges) {
                        int ioSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot,
                                getGridDirectionForCircuitEdge(circuitEdge), blockEntity);
                        ItemStack ioStack = blockEntity.getModuleHandler().getStackInSlot(ioSlot);
                        if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;

                        for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> face : ioModule.getFaceModes(ioStack).entrySet()) {
                            if (face.getValue() != IoModuleItem.FaceMode.INPUT &&
                                    face.getValue() != IoModuleItem.FaceMode.OPEN) continue;
                            BlockPos observedPos = machinePos.relative(face.getKey().toWorldDirection(machineFacing));
                            if (!level.hasChunkAt(observedPos)) continue;
                            var observedState = level.getBlockState(observedPos);
                            if (hasTarget ? observedState.is(targetBlock) : !observedState.isAir()) {
                                powered = true;
                                break;
                            }
                        }
                        if (powered) break;
                    }
                }
                circuit.setBlockDetectorPowered(detectorSlot, powered);
            } else if (itemDetector) {
                boolean hasTarget = !detector.itemDetectorTarget.isEmpty();
                ResourceLocation targetId = ResourceLocation.tryParse(detector.itemDetectorTarget);
                Item targetItem = targetId == null
                        ? null
                        : BuiltInRegistries.ITEM.getOptional(targetId).orElse(null);
                if (!hasTarget || targetItem != null) {
                    for (Direction circuitEdge : sensingEdges) {
                        int inventorySlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot,
                                getGridDirectionForCircuitEdge(circuitEdge), blockEntity);
                        ItemStack storedStack = blockEntity.getInventoryHandler().getStackInSlot(inventorySlot);
                        if (!storedStack.isEmpty() && (!hasTarget || storedStack.is(targetItem))) {
                            powered = true;
                            break;
                        }
                    }
                }
                circuit.setItemDetectorPowered(detectorSlot, powered);
            } else {
                boolean hasTarget = !detector.entityDetectorTarget.isEmpty();
                ResourceLocation targetId = ResourceLocation.tryParse(detector.entityDetectorTarget);
                EntityType<?> targetType = targetId == null
                        ? null
                        : BuiltInRegistries.ENTITY_TYPE.getOptional(targetId).orElse(null);
                if (!hasTarget || targetType != null) {
                    for (Direction circuitEdge : sensingEdges) {
                        int ioSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot,
                                getGridDirectionForCircuitEdge(circuitEdge), blockEntity);
                        ItemStack ioStack = blockEntity.getModuleHandler().getStackInSlot(ioSlot);
                        if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;

                        for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> face : ioModule.getFaceModes(ioStack).entrySet()) {
                            if (face.getValue() != IoModuleItem.FaceMode.INPUT &&
                                    face.getValue() != IoModuleItem.FaceMode.OPEN) continue;
                            BlockPos observedPos = machinePos.relative(face.getKey().toWorldDirection(machineFacing));
                            if (!level.hasChunkAt(observedPos)) continue;
                            boolean matchingEntity = !level.getEntitiesOfClass(LivingEntity.class,
                                    new AABB(observedPos), entity -> !hasTarget || entity.getType() == targetType).isEmpty();
                            if (matchingEntity) {
                                powered = true;
                                break;
                            }
                        }
                        if (powered) break;
                    }
                }
                circuit.setEntityDetectorPowered(detectorSlot, powered);
            }
        }
    }

    /** Refreshes transient module analog inputs for comparators whose rear faces cross a circuit boundary. */
    private static void updateComparatorModuleInputs(Level level, BlockPos machinePos,
                                                    MachineFrameworkBlockEntity blockEntity,
                                                    int redstoneModuleSlot, RedstoneCircuit circuit) {
        circuit.clearModuleComparatorInputSignals();
        for (int comparatorSlot = 0; comparatorSlot < RedstoneCircuit.GRID_SIZE; comparatorSlot++) {
            RedstoneSlotData comparator = circuit.getSlotData(comparatorSlot);
            if (comparator == null || comparator.type != RedstoneComponent.COMPARATOR) continue;

            Direction inputDirection = RedstoneCircuit.getInputDirection(comparator.rotation);
            if (!RedstoneCircuit.getBoundaryDirections(comparatorSlot).contains(inputDirection)) continue;

            int adjacentSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot,
                    getGridDirectionForCircuitEdge(inputDirection), blockEntity);
            if (adjacentSlot < 0) continue;
            ItemStack adjacentModule = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentModule.isEmpty() || !(adjacentModule.getItem() instanceof IModuleAnalogOutput analogOutput)) {
                continue;
            }
            int signal = analogOutput.getComparatorOutputSignal(level, machinePos, blockEntity,
                    adjacentSlot, adjacentModule);
            circuit.setModuleComparatorInputSignal(comparatorSlot, signal);
        }
    }

    /** Refreshes transient module state signatures for Observers facing through a circuit boundary. */
    private static void updateObserverModuleInputs(Level level, BlockPos machinePos,
                                                   MachineFrameworkBlockEntity blockEntity,
                                                   int redstoneModuleSlot, RedstoneCircuit circuit) {
        circuit.clearModuleObserverInputSignatures();
        for (GridDirection direction : GridDirection.VALUES) {
            Direction circuitEdge = switch (direction) {
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                case LEFT -> Direction.WEST;
                case RIGHT -> Direction.EAST;
            };
            int adjacentSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneModuleSlot, direction, blockEntity);
            if (adjacentSlot < 0) continue;

            boolean hasFacingObserver = false;
            for (int observerSlot = 0; observerSlot < RedstoneCircuit.GRID_SIZE; observerSlot++) {
                RedstoneSlotData observer = circuit.getSlotData(observerSlot);
                if (observer == null || observer.type != RedstoneComponent.OBSERVER
                        || RedstoneCircuit.getFacingDirection(observer.rotation) != circuitEdge
                        || !RedstoneCircuit.getBoundaryDirections(observerSlot).contains(circuitEdge)) continue;
                hasFacingObserver = true;
                break;
            }
            if (!hasFacingObserver) continue;

            ItemStack adjacentModule = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentModule.isEmpty() || !(adjacentModule.getItem() instanceof IModuleObserverOutput observerOutput)) {
                continue;
            }

            long signature = observerOutput.getObserverStateSignature(
                    level, machinePos, blockEntity, adjacentSlot, adjacentModule);
            for (int observerSlot = 0; observerSlot < RedstoneCircuit.GRID_SIZE; observerSlot++) {
                RedstoneSlotData observer = circuit.getSlotData(observerSlot);
                if (observer == null || observer.type != RedstoneComponent.OBSERVER
                        || RedstoneCircuit.getFacingDirection(observer.rotation) != circuitEdge
                        || !RedstoneCircuit.getBoundaryDirections(observerSlot).contains(circuitEdge)) continue;
                circuit.setModuleObserverInputSignature(observerSlot, signature);
            }
        }
    }

    /** Converts a horizontal circuit edge to its direction in the machine's module grid.
     *
     * @param circuitEdge horizontal side of the circuit
     * @return matching module-grid direction
     * @throws IllegalArgumentException when {@code circuitEdge} is vertical
     */
    private static GridDirection getGridDirectionForCircuitEdge(Direction circuitEdge) {
        return switch (circuitEdge) {
            case NORTH -> GridDirection.UP;
            case EAST -> GridDirection.RIGHT;
            case SOUTH -> GridDirection.DOWN;
            case WEST -> GridDirection.LEFT;
            default -> throw new IllegalArgumentException("Not a horizontal circuit edge: " + circuitEdge);
        };
    }

    /**
     * Publishes strong boundary outputs to adjacent IO faces in OUTPUT or OPEN mode. A face's
     * output is suppressed when its own strong input is at least as strong, and all face channels
     * are rewritten so outputs that disappeared are cleared.
     */
    private static void publishIoModuleSignals(MachineFrameworkBlockEntity blockEntity,
                                               RedstoneCircuit[] circuits) {
        int moduleCount = blockEntity.getModuleHandler().getSlots();
        int[][] ioOutputs = new int[moduleCount][RelativeSide.values().length];

        for (int redstoneSlot = 0; redstoneSlot < moduleCount; redstoneSlot++) {
            RedstoneCircuit circuit = circuits[redstoneSlot];
            if (circuit == null) continue;

            for (GridDirection direction : GridDirection.VALUES) {
                int ioSlot = BaseModuleItem.getAdjacentSlotIndex(redstoneSlot, direction, blockEntity);
                if (ioSlot < 0 || !(blockEntity.getModuleHandler().getStackInSlot(ioSlot).getItem()
                        instanceof IoModuleItem ioModule)) {
                    continue;
                }

                Direction circuitEdge = switch (direction) {
                    case UP -> Direction.NORTH;
                    case DOWN -> Direction.SOUTH;
                    case LEFT -> Direction.WEST;
                    case RIGHT -> Direction.EAST;
                };
                int edgeSignal = 0;
                for (int position = 0; position < RedstoneCircuit.getBoundaryEdgeLength(circuitEdge); position++) {
                    edgeSignal = Math.max(edgeSignal, circuit.getBoundaryStrongWallOutput(circuitEdge, position));
                }
                if (edgeSignal <= 0) continue;

                ItemStack ioStack = blockEntity.getModuleHandler().getStackInSlot(ioSlot);
                Map<RelativeSide, IoModuleItem.FaceMode> faceModes = ioModule.getFaceModes(ioStack);
                for (RelativeSide side : RelativeSide.values()) {
                    IoModuleItem.FaceMode mode = faceModes.getOrDefault(side, IoModuleItem.FaceMode.DISABLED);
                    if (mode != IoModuleItem.FaceMode.OUTPUT && mode != IoModuleItem.FaceMode.OPEN) continue;
                    // Suppress an output no stronger than this face's own input, without blocking
                    // sibling faces or stronger circuit output through this same face.
                    if (edgeSignal <= blockEntity.getStrongRedstoneInputSignal(ioSlot, side)) continue;

                    int channel = IoModuleItem.getRedstoneSignalChannel(side);
                    ioOutputs[ioSlot][channel] = Math.max(ioOutputs[ioSlot][channel], edgeSignal);
                }
            }
        }

        for (int slot = 0; slot < moduleCount; slot++) {
            if (!(blockEntity.getModuleHandler().getStackInSlot(slot).getItem() instanceof IoModuleItem)) continue;
            for (RelativeSide side : RelativeSide.values()) {
                int channel = IoModuleItem.getRedstoneSignalChannel(side);
                blockEntity.setModuleData(slot, channel, ioOutputs[slot][channel]);
            }
        }
    }

    /** Collects per-position outputs from each neighboring module's shared wall.
     *
     * @param moduleSlot receiving circuit's machine-grid slot
     * @param boundaryOutputs neighboring modules' boundary outputs indexed by module and side
     * @param gridRows machine grid row count used to resolve neighboring module slots
     * @return inputs indexed by this circuit's boundary side and edge position
     */
    private static int[][] gatherSharedWallInputs(int moduleSlot, int[][][] boundaryOutputs, int gridRows) {
        int[][] inputs = new int[][]{
                new int[RedstoneCircuit.GRID_WIDTH],
                new int[RedstoneCircuit.GRID_WIDTH],
                new int[RedstoneCircuit.GRID_HEIGHT],
                new int[RedstoneCircuit.GRID_HEIGHT]
        };

        addAdjacentWallSignals(moduleSlot, GridDirection.UP, Direction.SOUTH, Direction.NORTH, boundaryOutputs, inputs, gridRows);
        addAdjacentWallSignals(moduleSlot, GridDirection.DOWN, Direction.NORTH, Direction.SOUTH, boundaryOutputs, inputs, gridRows);
        addAdjacentWallSignals(moduleSlot, GridDirection.LEFT, Direction.EAST, Direction.WEST, boundaryOutputs, inputs, gridRows);
        addAdjacentWallSignals(moduleSlot, GridDirection.RIGHT, Direction.WEST, Direction.EAST, boundaryOutputs, inputs, gridRows);
        return inputs;
    }

    /** Copies one adjacent circuit edge's output into the corresponding receiving edge input.
     *
     * @param moduleSlot receiving circuit's machine-grid slot
     * @param neighborDirection direction to the neighboring module
     * @param neighborOutputDirection side of the neighboring circuit that faces this module
     * @param thisInputDirection receiving circuit side facing the neighbor
     * @param boundaryOutputs neighboring modules' boundary outputs
     * @param inputs receiving circuit's boundary input arrays
     * @param gridRows machine grid row count used to resolve the neighboring slot
     */
    private static void addAdjacentWallSignals(int moduleSlot, GridDirection neighborDirection,
                                               Direction neighborOutputDirection, Direction thisInputDirection,
                                               int[][][] boundaryOutputs, int[][] inputs, int gridRows) {
        int neighborSlot = neighborDirection.getAdjacentSlotIndex(moduleSlot, gridRows);
        if (neighborSlot < 0 || boundaryOutputs[neighborSlot] == null) return;

        int outputSide = RedstoneCircuit.getBoundarySideIndex(neighborOutputDirection);
        int inputSide = RedstoneCircuit.getBoundarySideIndex(thisInputDirection);
        for (int position = 0; position < RedstoneCircuit.getBoundaryEdgeLength(thisInputDirection); position++) {
            inputs[inputSide][position] = Math.max(inputs[inputSide][position],
                    boundaryOutputs[neighborSlot][outputSide][position]);
        }
    }

    /** Snapshots weak boundary outputs from every present circuit.
     *
     * @param circuits circuits indexed by machine module slot
     * @return boundary outputs indexed by module, side, and edge position
     */
    private static int[][][] readBoundaryWallOutputs(RedstoneCircuit[] circuits) {
        return readBoundaryWallOutputs(circuits, false);
    }

    /** Snapshots strong boundary outputs, used for wall power and I/O routing.
     *
     * @param circuits circuits indexed by machine module slot
     * @return strong boundary outputs indexed by module, side, and edge position
     */
    private static int[][][] readBoundaryStrongWallOutputs(RedstoneCircuit[] circuits) {
        return readBoundaryWallOutputs(circuits, true);
    }

    /** Reads either weak or strong edge outputs from every circuit into a stable per-module snapshot.
     *
     * @param circuits circuits indexed by machine module slot
     * @param strongOnly whether to read only strong boundary outputs
     * @return boundary outputs indexed by module, side, and edge position; absent circuits remain {@code null}
     */
    private static int[][][] readBoundaryWallOutputs(RedstoneCircuit[] circuits, boolean strongOnly) {
        int[][][] outputs = new int[circuits.length][][];
        Direction[] directions = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (int slot = 0; slot < circuits.length; slot++) {
            RedstoneCircuit circuit = circuits[slot];
            if (circuit == null) continue;

            outputs[slot] = new int[4][];
            for (Direction direction : directions) {
                int side = RedstoneCircuit.getBoundarySideIndex(direction);
                int edgeLength = RedstoneCircuit.getBoundaryEdgeLength(direction);
                outputs[slot][side] = new int[edgeLength];
                for (int position = 0; position < edgeLength; position++) {
                    outputs[slot][side][position] = strongOnly
                            ? circuit.getBoundaryStrongWallOutput(direction, position)
                            : circuit.getBoundaryWallOutput(direction, position);
                }
            }
        }
        return outputs;
    }

    /** Uses vanilla menu shift-click routing, with component acceptance enforced by the grid slots.
     *
     * @param menu open module menu context
     * @param player player moving the stack
     * @param index clicked menu slot index
     * @return stack returned by vanilla quick-move handling
     */
    @Override
    public ItemStack handleQuickMove(IModuleMenuContext menu, Player player, int index) {
        // Delegate to vanilla shift-click handling — works like a normal double chest.
        // The SlotItemHandler slots already have mayPlace() (redstone-only filter)
        return menu.handleVanillaQuickMove(player, index);
    }

    // --- Item Inventory Storage (NBT-backed, like a real chest) ---

    /** Loads the 54-slot item inventory from the module's saved custom data.
     *
     * @param stack Redstone Module stack containing the serialized inventory
     * @param registries registry lookup used to deserialize item stacks
     * @return new handler populated from saved inventory data
     */
    public static ItemStackHandler getRedstoneInventory(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(GRID_SIZE);
        CompoundTag filterTag = getCustomTag(stack, "RedstoneInventory");
        if (!filterTag.isEmpty()) {
            handler.deserializeNBT(registries, filterTag);
        }
        return handler;
    }

    /** Copies persistent circuit configuration into blueprint data but strips active runtime state.
     *
     * <p>Components, orientation, and configuration are retained; powered states, scheduled transitions,
     * burnout history, observer baselines, and cached boundary outputs are removed so a placed copy starts
     * without inheriting the source machine's live circuit timing.
     *
     * @param stack Redstone Module stack to copy
     * @return blueprint data with transient circuit state removed, or the superclass result when no circuit data exists
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData == null || !blueprintData.contains("Circuit", Tag.TAG_COMPOUND)) return blueprintData;

        CompoundTag circuitData = blueprintData.getCompound("Circuit").copy();
        ListTag slots = circuitData.getList("Slots", Tag.TAG_COMPOUND);
        String[] transientKeys = {
                "TorchPowered", "TorchScheduledGameTime", "TorchBurnedOut", "TorchBurnoutUntil",
                "TorchRecentOffTimes", "TorchLastInputStrength", "RepeaterPowered",
                "RepeaterScheduledGameTime", "Locked", "LockOutput", "ComparatorOutputSignal",
                "ComparatorScheduledGameTime", "ButtonPowered", "ButtonScheduledGameTime",
                "ObserverPowered", "ObserverScheduledGameTime", "ObserverLastObservedRotation",
                "ObserverObservedStateSignature"
        };

        for (int i = 0; i < slots.size(); i++) {
            CompoundTag slot = slots.getCompound(i);
            for (String key : transientKeys) {
                slot.remove(key);
            }
        }

        circuitData.remove("BoundaryWallOutputs");
        blueprintData.put("Circuit", circuitData);
        return blueprintData;
    }

    /** Saves the 54-slot item inventory to the module's custom data.
     *
     * @param stack Redstone Module stack to update
     * @param handler inventory contents to serialize
     * @param registries registry lookup used to serialize item stacks
     */
    public static void saveRedstoneInventory(ItemStack stack, ItemStackHandler handler, HolderLookup.Provider registries) {
        CompoundTag serialized = handler.serializeNBT(registries);
        modifyCustomData(stack, "RedstoneInventory", tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, Objects.requireNonNull(serialized.get(key)));
            }
        });

        // Update stack size to reflect whether the module has components
        boolean hasItems = false;
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                hasItems = true;
                break;
            }
        }
        updateStackSize(stack, hasItems);
    }

    // --- Circuit Data Sync ---

    /**
     * Syncs the RedstoneCircuit metadata from the item inventory.
     * <p>
     * This is the Inventory → Logic bridge in the three-layer architecture. It reads
     * ItemStacks from the menu slots and populates the circuit's slot data. It preserves
     * existing component state (rotation, lever, lock, etc.) when the component type matches,
     * so that user interactions (right-click to rotate, toggle lever) are not lost.
     * <p>
     * Only creates new slot data when a component is newly placed, and clears when removed.
     *
     * @param stack the module item stack containing the circuit NBT
     * @param registries the registry lookup provider
     * @return the updated circuit with synced component data
     */
    private RedstoneCircuit syncCircuitFromInventory(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler inventory = getRedstoneInventory(stack, registries);
        RedstoneCircuit circuit = RedstoneCircuit.fromStack(stack, registries);

        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack slotItem = inventory.getStackInSlot(i);
            if (slotItem.isEmpty()) {
                // Slot is empty — clear circuit data if present
                if (!circuit.isEmpty(i)) {
                    circuit.setComponent(i, null);
                }
            } else {
                RedstoneComponent component = getComponentFromItem(slotItem);
                if (component != null) {
                    // Check if the slot already has this component — preserve existing state
                    RedstoneComponent existing = circuit.getComponent(i);
                    if (existing == null || existing != component) {
                        // New or changed component — create fresh slot data
                        circuit.setComponent(i, component);
                    }
                    // If same component, keep existing rotation/lever/wall attachment state
                    if (component == RedstoneComponent.BUTTON) {
                        circuit.getSlotData(i).buttonDurationGameTicks = getButtonPulseDurationGameTicks(slotItem);
                    }
                }
            }
        }
        circuit.toStack(stack);
        return circuit;
    }


    /**
     * Checks if an item stack is a valid redstone component (vanilla items).
     *
     * @param stack item stack to inspect
     * @return whether its item maps to a circuit component
     */
    private boolean isRedstoneComponentItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return getComponentFromItem(stack) != null;
    }

    /**
     * Maps vanilla redstone items to RedstoneComponent enum values.
     * - Redstone Dust → Wire
     * - Repeater → Repeater
     * - Comparator → Comparator
     * - Redstone Torch → Torch
     * - Lever → Lever
     * - Vanilla buttons → Button
     * - Redstone Block → Redstone Block
     * - Signal Source → configurable analog source
     *
     * @param stack item stack to map
     * @return corresponding circuit component, or {@code null} when the item is unsupported
     */
    public static RedstoneComponent getComponentFromItem(ItemStack stack) {
        return switch (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()) {
            case "redstone", "redstone_wire" -> RedstoneComponent.WIRE;
            case "repeater" -> RedstoneComponent.REPEATER;
            case "comparator" -> RedstoneComponent.COMPARATOR;
            case "redstone_torch" -> RedstoneComponent.TORCH;
            case "lever" -> RedstoneComponent.LEVER;
            case "stone_button", "polished_blackstone_button", "oak_button", "spruce_button", "birch_button",
                 "jungle_button", "acacia_button", "dark_oak_button", "mangrove_button", "cherry_button",
                 "bamboo_button", "crimson_button", "warped_button" -> RedstoneComponent.BUTTON;
            case "observer" -> RedstoneComponent.OBSERVER;
            case "signal_source" -> RedstoneComponent.SIGNAL_SOURCE;
            case "block_detector" -> RedstoneComponent.BLOCK_DETECTOR;
            case "item_detector" -> RedstoneComponent.ITEM_DETECTOR;
            case "entity_detector" -> RedstoneComponent.ENTITY_DETECTOR;
            case "redstone_block" -> RedstoneComponent.REDSTONE_BLOCK;
            case "scrap_block" -> RedstoneComponent.WALL;
            default -> null;
        };
    }

    /** Returns the configured game-tick pulse duration associated with a button item stack.
     *
     * @param stack button item stack to inspect
     * @return stone-button duration for stone buttons, otherwise wooden-button duration
     */
    public static int getButtonPulseDurationGameTicks(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return switch (path) {
            case "stone_button", "polished_blackstone_button" -> RedstoneCircuit.STONE_BUTTON_DURATION_GAME_TICKS;
            default -> RedstoneCircuit.WOODEN_BUTTON_DURATION_GAME_TICKS;
        };
    }

}
