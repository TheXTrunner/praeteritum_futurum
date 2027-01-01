package com.thextrunner.praeteritum_futurum.block.entity;

import com.mojang.logging.LogUtils;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.api.fluid.IFluidTransferRecovery;
import com.thextrunner.praeteritum_futurum.api.module.IItemHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IFluidHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMachineLifecycle;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMachineRedstone;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverEventContext;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.inventory.SingleSlotItemHandler;
import com.thextrunner.praeteritum_futurum.fluid.FluidTransfer;
import com.thextrunner.praeteritum_futurum.fluid.MachineFluidHandler;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.*;
import com.thextrunner.praeteritum_futurum.screen.MachineConfigMenu;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Block Entity for the Machine Framework — the central data container for all machine state.
 * <p>
 * Stores and manages:
 * <ul>
 *   <li>27 or 54 module slots (tier-specific 3×9 or 6×9 grid) with their item stacks</li>
 *   <li>Matching inventory slots, one per grid position</li>
 *   <li>Per-slot status channels for module progress data</li>
 *   <li>Owner UUID and public/private access control</li>
 *   <li>Module-owned objects and cleanup actions</li>
 * </ul>
 * <p>
 * Server-side IO transfers and processing run through this block entity. Its client tick dispatches
 * optional ambient-sound callbacks for installed modules. The server tick method ({@link #serverTick})
 * orchestrates the processing cycle: pull → module input → process → push.
 * <p>
 * Implements {@link MenuProvider} so players can open the machine's GUI screens.
 */
public class MachineFrameworkBlockEntity extends BlockEntity
        implements MenuProvider, IModuleObserverEventContext {

    /** Logger for machine diagnostics and optional debug output. */
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Default tier layout: 3×9 = 27 module slots. */
    public static final MachineGridLayout MACHINE_FRAMEWORK_LAYOUT = MachineGridLayout.MACHINE_FRAMEWORK;

    /** Advanced Framework layout: 6×9 = 54 module slots. */
    public static final MachineGridLayout ADVANCED_FRAMEWORK_LAYOUT = MachineGridLayout.ADVANCED_FRAMEWORK;

    /** @deprecated Use {@link MachineGridLayout#MACHINE_FRAMEWORK} or the placed machine's layout. */
    @Deprecated
    public static final int GRID_SIZE = MACHINE_FRAMEWORK_LAYOUT.slotCount();

    /** @deprecated Use {@link MachineGridLayout#ADVANCED_FRAMEWORK} or the placed machine's layout. */
    @Deprecated
    public static final int ADVANCED_GRID_SIZE = ADVANCED_FRAMEWORK_LAYOUT.slotCount();

    /** Number of generic status channels per slot. Processing modules use channels 0-3 for progress; I/O modules use channels 0-5 for per-face redstone signals. */
    public static final int NUM_CHANNELS = 6;

    /** @deprecated Use the placed machine's {@link MachineGridLayout#columns()}. */
    @Deprecated
    public static final int GRID_WIDTH = MachineGridLayout.STANDARD_COLUMN_COUNT;

    /** @deprecated Use {@link MachineGridLayout#MACHINE_FRAMEWORK} or the placed machine's layout. */
    @Deprecated
    public static final int GRID_ROWS = 3;

    /**
     * Per-slot status channel data: one six-channel array per module position.
     * <p>
     * Safe future-proofing hook: these channels store custom states, progress values,
     * or fluid levels for current and upcoming processing modules.
     * <ul>
     *   <li>Channel 0: Progress / Burn Time</li>
     *   <li>Channel 1: Max Progress / Burn Time Total / Wear</li>
     *   <li>Channel 2: Secondary Progress / Fluid / Energy Level</li>
     *   <li>Channel 3: Secondary Max / Capacity / Extra State</li>
     *   <li>Channel 4-5: Additional module-specific state</li>
     *   <li>I/O module redstone signals: FRONT, BACK, LEFT, RIGHT, UP, DOWN map to channels 0-5</li>
     * </ul>
     */
    private final MachineGridLayout gridLayout;
    private final int gridSize;
    private final int[][] moduleData;

    /** UUID of the player who placed this machine framework. Empty string = unknown (old machines). */
    private String ownerUUID = "";

    /** Display-only name of the owner; access checks always use {@link #ownerUUID}. */
    private String ownerName = "";

    /** Whether the machine permits public interaction and Blueprint use. Default: true. */
    private boolean isPublic = true;

    /** Whether the machine contents have been captured by a dropped block item. */
    private boolean contentsStoredInItem;


    /**
     * Maps module slot indices to clean up runnables registered by modules.
     * When the machine is destroyed, all registered cleanups are executed.
     * This allows modules to manage their own lifecycle (e.g., stopping sounds)
     * without the block entity knowing about module-specific state.
     */
    private final Map<Integer, Runnable> moduleCleanups = new HashMap<>();

    /**
     * Maps module slot indices to module-owned objects. Modules use this to store
     * references that need to persist across ticks (e.g., song players, timers).
     * The block entity does not interpret these objects — they belong entirely to the module.
     */
    private final Map<Integer, Object> moduleObjects = new HashMap<>();

    /** Shared server-side handlers for inventories stored inside module item stacks. */
    private final Map<Integer, ModuleInventoryCache> moduleInventories = new HashMap<>();

    /** Shared fluid handlers for module-owned tanks stored on installed module stacks. */
    private final Map<Integer, ModuleFluidHandlerCache> moduleFluidHandlers = new HashMap<>();

    /** Generation counters invalidate cached module inventories when a module is removed. */
    private final int[] moduleInventoryGenerations;

    /** Generation counters invalidate cached fluid handlers when a module stack changes. */
    private final int[] moduleFluidGenerations;

    /** Rotating start position for input I/O modules, preventing fixed slot-order priority. */
    private int nextInputIoStartIndex;

    /** Next adjacent destination to try for each I/O module and external input face. */
    private final int[][] nextInputDestinationIndices;

    /** Tracks players currently viewing module configuration menus. */
    private final ModuleConfigViewerTracker moduleConfigViewers = new ModuleConfigViewerTracker();

    /** Groups per-module fluid handlers or handlers explicitly shared by multiple module slots. */
    private record FluidHandlerExposureKey(int moduleSlot, Object sharedIdentity) {
    }

    private record FluidHandlerExposureSnapshot(int moduleSlot, IFluidHandlerModule module,
                                                ItemStack moduleStack, Direction side,
                                                Object identity, int generation) {
        /**
         * Checks that this exposed capability still belongs to the same installed module generation.
         * The module may also revoke an exposure whose own side-specific state has changed.
         *
         * @param machine machine whose current module and exposure state are checked
         * @return whether the captured fluid-handler exposure remains valid
         */
        private boolean isCurrent(MachineFrameworkBlockEntity machine) {
            if (moduleSlot < 0 || moduleSlot >= machine.moduleHandler.getSlots()
                    || machine.moduleHandler.getStackInSlot(moduleSlot) != moduleStack
                    || machine.moduleFluidGenerations[moduleSlot] != generation) {
                return false;
            }
            return module.isFluidHandlerExposureValid(machine.level, machine.worldPosition, machine,
                    moduleSlot, moduleStack, side, identity);
        }
    }

    private record IoFluidFaceRoute(int moduleSlot, ItemStack moduleStack, RelativeSide side) {
        /**
         * Resolves the route only while the captured I/O module remains installed in its slot.
         *
         * @param machine machine containing the I/O module
         * @return current I/O module, or {@code null} if the captured route is stale
         */
        private @Nullable IoModuleItem getCurrentModule(MachineFrameworkBlockEntity machine) {
            if (moduleSlot < 0 || moduleSlot >= machine.moduleHandler.getSlots()
                    || machine.moduleHandler.getStackInSlot(moduleSlot) != moduleStack
                    || !(moduleStack.getItem() instanceof IoModuleItem ioModule)) {
                return null;
            }
            return ioModule;
        }

        /**
         * Checks whether this route still refers to an installed I/O module.
         *
         * @param machine machine containing the route
         * @return whether the captured I/O module is still installed
         */
        private boolean isInstalled(MachineFrameworkBlockEntity machine) {
            return getCurrentModule(machine) != null;
        }

        /**
         * Checks whether the current face mode allows fluid insertion through this route.
         *
         * @param machine machine containing the route
         * @return whether the face is in {@code INPUT} or {@code OPEN} mode
         */
        private boolean allowsFill(MachineFrameworkBlockEntity machine) {
            IoModuleItem current = getCurrentModule(machine);
            if (current == null) return false;
            IoModuleItem.FaceMode mode = current.getFaceModes(moduleStack).get(side);
            return mode == IoModuleItem.FaceMode.INPUT || mode == IoModuleItem.FaceMode.OPEN;
        }

        /**
         * Checks whether the current face mode allows fluid extraction through this route.
         *
         * @param machine machine containing the route
         * @return whether the face is in {@code OUTPUT} or {@code OPEN} mode
         */
        private boolean allowsDrain(MachineFrameworkBlockEntity machine) {
            IoModuleItem current = getCurrentModule(machine);
            if (current == null) return false;
            IoModuleItem.FaceMode mode = current.getFaceModes(moduleStack).get(side);
            return mode == IoModuleItem.FaceMode.OUTPUT || mode == IoModuleItem.FaceMode.OPEN;
        }
    }

    private record ModuleInventoryCache(Item item, int generation, ItemStackHandler handler) {
    }

    private record ModuleFluidHandlerCache(ItemStack moduleStack, int generation, IFluidHandler handler) {
    }

    /**
     * Stores an arbitrary object owned by a module at the given slot index.
     * Used to persist references across ticks without the block entity knowing their type.
     * Passing {@code null} removes the stored object.
     *
     * @param slotIndex module slot that owns the object
     * @param object module-owned runtime object, or {@code null} to clear it
     */
    public void setModuleObject(int slotIndex, Object object) {
        if (object == null) {
            moduleObjects.remove(slotIndex);
        } else {
            moduleObjects.put(slotIndex, object);
        }
    }

    /**
     * Retrieves a module-owned object by slot index and checks that it has the expected type.
     *
     * @param slotIndex the module-owned storage key
     * @param objectType the expected object type
     * @param <T> expected stored-object type
     * @return the stored object, or {@code null} if no object is stored
     * @throws ClassCastException if the stored object is not an instance of {@code objectType}
     */
    public <T> T getModuleObject(int slotIndex, Class<T> objectType) {
        return objectType.cast(moduleObjects.get(slotIndex));
    }

    /**
     * Returns the shared handler for an inventory stored in a module stack.
     * Separate players' menus must use the same server-side handler so a slot cannot be
     * transferred twice from independent snapshots.
     * Invalid slots or a mismatched installed module use the supplied loader without caching.
     *
     * @param moduleSlot module grid slot that owns the inventory
     * @param moduleStack expected installed module stack
     * @param slotCount number of slots required by the inventory
     * @param registries registry lookup used for NBT serialization
     * @param loader creates and loads the inventory handler from a module stack
     * @param saver persists handler changes back onto the module stack
     * @return the shared live handler for this installed module, or an uncached loaded handler for an invalid target
     */
    public ItemStackHandler getOrCreateModuleInventoryHandler(int moduleSlot, ItemStack moduleStack, int slotCount,
                                                               HolderLookup.Provider registries,
                                                               Function<ItemStack, ItemStackHandler> loader,
                                                               BiConsumer<ItemStack, ItemStackHandler> saver) {
        if (moduleSlot < 0 || moduleSlot >= gridSize || slotCount < 0) {
            return loader.apply(moduleStack);
        }

        ItemStack currentModule = moduleHandler.getStackInSlot(moduleSlot);
        if (currentModule.isEmpty() || currentModule != moduleStack) return loader.apply(moduleStack);

        int generation = moduleInventoryGenerations[moduleSlot];
        ModuleInventoryCache cached = moduleInventories.get(moduleSlot);
        if (cached != null && cached.item() == currentModule.getItem()
                && cached.generation() == generation && cached.handler().getSlots() == slotCount) {
            return cached.handler();
        }

        Item expectedItem = currentModule.getItem();
        boolean[] initializing = {true};
        ItemStackHandler handler = new ItemStackHandler(slotCount) {
            /** Persists live inventory changes only while the same module cache generation is installed.
             *
             * @param slot changed inventory slot
             */
            @Override
            protected void onContentsChanged(int slot) {
                if (initializing[0] || level == null || level.isClientSide
                        || moduleInventoryGenerations[moduleSlot] != generation) {
                    return;
                }

                ItemStack liveModule = moduleHandler.getStackInSlot(moduleSlot);
                if (liveModule.isEmpty() || liveModule.getItem() != expectedItem) return;
                saver.accept(liveModule, this);
                markModuleSlotChanged(moduleSlot);
            }
        };
        handler.deserializeNBT(registries, loader.apply(currentModule).serializeNBT(registries));
        initializing[0] = false;
        moduleInventories.put(moduleSlot, new ModuleInventoryCache(expectedItem, generation, handler));
        return handler;
    }

    /**
     * Returns the shared live fluid handler stored by an installed module stack.
     * The cache is invalidated whenever the module slot changes so a replacement Tank cannot
     * accidentally keep using the previous module's fluid contents.
     *
     * @param moduleSlot module grid slot that owns the fluid handler
     * @param moduleStack expected installed module stack
     * @param loader creates the handler from the module stack when no valid cached handler exists
     * @return shared live handler for a valid installed module, or an uncached handler for an invalid target
     */
    public IFluidHandler getOrCreateModuleFluidHandler(int moduleSlot, ItemStack moduleStack,
                                                        Function<ItemStack, IFluidHandler> loader) {
        if (moduleSlot < 0 || moduleSlot >= gridSize) return loader.apply(moduleStack);

        ItemStack currentModule = moduleHandler.getStackInSlot(moduleSlot);
        if (currentModule.isEmpty() || currentModule != moduleStack) return loader.apply(moduleStack);

        int generation = moduleFluidGenerations[moduleSlot];
        ModuleFluidHandlerCache cached = moduleFluidHandlers.get(moduleSlot);
        if (cached != null && cached.moduleStack() == currentModule && cached.generation() == generation) {
            return cached.handler();
        }

        IFluidHandler handler = loader.apply(currentModule);
        moduleFluidHandlers.put(moduleSlot,
                new ModuleFluidHandlerCache(currentModule, generation, handler));
        return handler;
    }

    /**
     * Registers a player as viewing a module's configuration menu.
     *
     * @param slotIndex configured module's grid slot
     * @param player viewer to register
     * @return whether the viewer is registered after this call; invalid targets return {@code false}
     */
    public boolean addModuleConfigViewer(int slotIndex, Player player) {
        if (slotIndex < 0 || slotIndex >= gridSize || player == null
                || moduleHandler.getStackInSlot(slotIndex).isEmpty()) {
            return false;
        }
        moduleConfigViewers.add(slotIndex, player.getUUID());
        return true;
    }

    /** Removes a player's configuration-viewer registration, if present.
     *
     * @param slotIndex configured module's grid slot
     * @param player viewer whose registration is removed
     */
    public void removeModuleConfigViewer(int slotIndex, Player player) {
        if (player == null) return;
        moduleConfigViewers.remove(slotIndex, player.getUUID());
    }

    /** Checks whether a player is registered as viewing a module's configuration.
     *
     * @param slotIndex configured module's grid slot
     * @param player player to check
     * @return whether the player is registered for the slot
     */
    public boolean hasModuleConfigViewer(int slotIndex, Player player) {
        return player != null && moduleConfigViewers.contains(slotIndex, player.getUUID());
    }

    /** Checks whether at least one player is registered as viewing a module's configuration.
     *
     * @param slotIndex configured module's grid slot
     * @return whether the slot has any registered viewers
     */
    public boolean hasModuleConfigViewers(int slotIndex) {
        return moduleConfigViewers.hasViewers(slotIndex);
    }

    /** Marks module-stack changes for persistence and sends the current machine data to tracking clients.
     *
     * @param slotIndex grid slot whose module data changed
     */
    public void markModuleSlotChanged(int slotIndex) {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    /**
     * Registers a cleanup action for a module slot. Called when the machine is destroyed.
     * Modules should use this to stop any ongoing operations (sounds, timers, etc.).
     * A later registration for the same slot replaces the earlier action.
     *
     * @param slotIndex module slot that owns the cleanup action
     * @param cleanup action to run when module-owned runtime state is cleared
     */
    public void registerModuleCleanup(int slotIndex, Runnable cleanup) {
        moduleCleanups.put(slotIndex, cleanup);
    }

    /**
     * Runs all registered module cleanups and clears them.
     * Called when the machine block is destroyed.
     */
    public void runAllModuleCleanups() {
        for (Map.Entry<Integer, Runnable> entry : moduleCleanups.entrySet()) {
            try {
                entry.getValue().run();
            } catch (Exception e) {
                LOGGER.error("Module cleanup failed for slot {} at machine {}", entry.getKey(), worldPosition, e);
            }
        }
        moduleCleanups.clear();
        moduleObjects.clear();
    }

    /**
     * Retrieves the numerical value stored in a specific status channel for a given module slot.
     *
     * @param slot The module slot index (0-26)
     * @param channel The status channel index (0-5)
     * @return The stored value, or 0 if out of bounds
     */
    public int getModuleData(int slot, int channel) {
        if (slot < 0 || slot >= gridSize || channel < 0 || channel >= NUM_CHANNELS) return 0;
        return moduleData[slot][channel];
    }

    /**
     * Gets the redstone signal emitted toward a world direction by configured I/O modules that are
     * currently adjacent to a Redstone Module. I/O output is weak power only; the machine does not
     * directly power the neighboring block.
     *
     * @param worldDirection direction from the machine toward the queried world side
     * @return strongest stored signal on connected I/O modules' matching side, clamped to 0-15
     */
    public int getRedstoneOutputSignal(Direction worldDirection) {
        if (worldDirection == null) return 0;
        BlockState state = getBlockState();
        Direction machineFacing = state.hasProperty(MachineFrameworkBlock.FACING)
                ? state.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;
        RelativeSide side = RelativeSide.fromWorldDirection(worldDirection, machineFacing);
        int channel = IoModuleItem.getRedstoneSignalChannel(side);
        int strongestSignal = 0;

        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack stack = moduleHandler.getStackInSlot(slot);
            if (!(stack.getItem() instanceof IoModuleItem ioModule)) continue;

            IoModuleItem.FaceMode mode = ioModule.getFaceModes(stack)
                    .getOrDefault(side, IoModuleItem.FaceMode.DISABLED);
            if (mode != IoModuleItem.FaceMode.OUTPUT && mode != IoModuleItem.FaceMode.OPEN) continue;

            boolean connectedToRedstoneModule = false;
            for (GridDirection direction : GridDirection.VALUES) {
                int adjacentSlot = BaseModuleItem.getAdjacentSlotIndex(slot, direction, this);
                if (adjacentSlot >= 0 && moduleHandler.getStackInSlot(adjacentSlot).getItem()
                        instanceof IModuleMachineRedstone) {
                    connectedToRedstoneModule = true;
                    break;
                }
            }
            if (connectedToRedstoneModule) {
                strongestSignal = Math.max(strongestSignal, getModuleData(slot, channel));
            }
        }

        return Math.clamp(strongestSignal, 0, 15);
    }

    /**
     * Reads the strongest world redstone signal on faces configured as INPUT or OPEN.
     * This is the machine-wide input bus used by opted-in module controls. Redstone circuits
     * use the slot-specific overload so inputs stay associated with their adjacent I/O modules.
     *
     * @return strongest enabled world input signal, clamped to 0-15
     */
    public int getRedstoneInputSignal() {
        var level = getLevel();
        if (level == null) return 0;

        BlockState state = getBlockState();
        Direction machineFacing = state.hasProperty(MachineFrameworkBlock.FACING)
                ? state.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;
        int strongestInput = 0;

        for (RelativeSide side : RelativeSide.values()) {
            IoModuleItem.FaceMode mode = getEffectiveFaceMode(side);
            if (mode != IoModuleItem.FaceMode.INPUT && mode != IoModuleItem.FaceMode.OPEN) continue;

            Direction worldDirection = side.toWorldDirection(machineFacing);
            BlockPos sourcePos = worldPosition.relative(worldDirection);
            BlockState sourceState = level.getBlockState(sourcePos);
            int signal = level.getSignal(sourcePos, getWorldInputSignalDirection(sourceState, worldDirection));
            strongestInput = Math.max(strongestInput, Math.clamp(signal, 0, 15));
        }

        return strongestInput;
    }

    /**
     * Reads the strongest world redstone signal enabled by one specific I/O module.
     * Unlike {@link #getRedstoneInputSignal()}, this does not merge face modes from other I/O modules.
     *
     * @param ioModuleSlot the module-grid slot containing the I/O module
     * @return the strongest signal on that module's INPUT or OPEN faces
     */
    public int getRedstoneInputSignal(int ioModuleSlot) {
        return getRedstoneInputSignal(ioModuleSlot, false);
    }

    /**
     * Reads circuit input from one specific I/O module, preserving comparator strength while
     * excluding weak outside dust so it cannot feed itself back through an I/O face configured as OPEN.
     *
     * @param ioModuleSlot the module-grid slot containing the I/O module
     * @return the strongest circuit-input signal on that module's INPUT or OPEN faces
     */
    public int getStrongRedstoneInputSignal(int ioModuleSlot) {
        return getRedstoneInputSignal(ioModuleSlot, true);
    }

    /**
     * Reads strong circuit input from one specific world-facing side of an I/O Module.
     *
     * @param ioModuleSlot the module-grid slot containing the I/O module
     * @param side the world-facing side to read, relative to the machine
     * @return the signal on that side's INPUT or OPEN face
     */
    public int getStrongRedstoneInputSignal(int ioModuleSlot, RelativeSide side) {
        return side == null ? 0 : getRedstoneInputSignal(ioModuleSlot, true, side);
    }

    /**
     * Reads enabled input faces from one I/O Module, optionally using strong-input rules.
     * Strong-only reads ignore redstone dust and preserve comparator output strength.
     *
     * @param ioModuleSlot module-grid slot containing the I/O Module
     * @param strongOnly whether to ignore weak dust power and accept strong inputs
     * @return strongest accepted input signal, clamped to 0-15
     */
    private int getRedstoneInputSignal(int ioModuleSlot, boolean strongOnly) {
        return getRedstoneInputSignal(ioModuleSlot, strongOnly, null);
    }

    /**
     * Reads enabled input faces from one I/O Module, optionally restricted to one relative side.
     * Strong-only reads ignore redstone dust and preserve comparator output strength.
     *
     * @param ioModuleSlot module-grid slot containing the I/O Module
     * @param strongOnly whether to ignore weak dust power and accept strong inputs
     * @param onlySide relative I/O face to inspect, or {@code null} to inspect every enabled face
     * @return strongest accepted input signal, clamped to 0-15
     */
    private int getRedstoneInputSignal(int ioModuleSlot, boolean strongOnly, RelativeSide onlySide) {
        var level = getLevel();
        if (level == null || ioModuleSlot < 0 || ioModuleSlot >= moduleHandler.getSlots()) return 0;

        ItemStack ioStack = moduleHandler.getStackInSlot(ioModuleSlot);
        if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) return 0;

        BlockState state = getBlockState();
        Direction machineFacing = state.hasProperty(MachineFrameworkBlock.FACING)
                ? state.getValue(MachineFrameworkBlock.FACING)
                : Direction.NORTH;
        int strongestInput = 0;
        for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : ioModule.getFaceModes(ioStack).entrySet()) {
            if (onlySide != null && entry.getKey() != onlySide) continue;
            IoModuleItem.FaceMode mode = entry.getValue();
            if (mode != IoModuleItem.FaceMode.INPUT && mode != IoModuleItem.FaceMode.OPEN) continue;

            Direction worldDirection = entry.getKey().toWorldDirection(machineFacing);
            BlockPos neighborPos = worldPosition.relative(worldDirection);
            BlockState neighborState = level.getBlockState(neighborPos);
            int signal;
            if (strongOnly && neighborState.getBlock() instanceof RedStoneWireBlock) {
                signal = 0;
            } else if (strongOnly && neighborState.is(Blocks.COMPARATOR)) {
                signal = level.getSignal(neighborPos,
                        getWorldInputSignalDirection(neighborState, worldDirection));
            } else {
                Direction signalDirection = getWorldInputSignalDirection(neighborState, worldDirection);
                signal = strongOnly
                        ? level.getDirectSignal(neighborPos, signalDirection)
                        : level.getSignal(neighborPos, signalDirection);
            }
            strongestInput = Math.max(strongestInput, Math.clamp(signal, 0, 15));
        }

        return strongestInput;
    }

    /**
     * Chooses the direction passed to Minecraft's signal query for a source adjacent to the machine.
     * Directional components and attached controls use the machine-facing side; other sources use the opposite side.
     *
     * @param sourceState state of the adjacent signal source
     * @param worldDirection direction from the machine toward that source
     * @return side of the source to inspect for its output signal
     */
    private static Direction getWorldInputSignalDirection(BlockState sourceState, Direction worldDirection) {
        // These directional sources emit toward the machine-facing side used by signal queries;
        // buttons and levers strongly power the block they are attached to.
        return sourceState.is(Blocks.REPEATER) || sourceState.is(Blocks.COMPARATOR) ||
                sourceState.getBlock() instanceof ButtonBlock || sourceState.getBlock() instanceof LeverBlock
                ? worldDirection
                : worldDirection.getOpposite();
    }

    /**
     * Updates a specific status channel for a given module slot, syncs the block entity, and notifies neighbors.
     * Neighbor notifications allow changes to configure redstone outputs to be observed by world components.
     *
     * @param slot The module slot index (0-26)
     * @param channel The status channel index (0-5)
     * @param value The new value to store
     */
    public void setModuleData(int slot, int channel, int value) {
        if (slot >= 0 && slot < gridSize && channel >= 0 && channel < NUM_CHANNELS) {
            if (moduleData[slot][channel] != value) {
                moduleData[slot][channel] = value;
                setChanged();
                notifyRedstoneOutputNeighbors();
            }
        }
    }

    /** Notifies nearby redstone components after output data is restored without changing its value. */
    public void notifyRedstoneOutputNeighbors() {
        if (level == null || level.isClientSide()) return;
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, 3);
        level.updateNeighborsAt(worldPosition, state.getBlock());
    }

    /**
     * Handler managing the 27 module slots within the machine framework.
     * Validates that only machine modules can be inserted, initializes IO module defaults,
     * and saves processing data when modules are extracted.
     */
    private final ItemStackHandler moduleHandler;

    /**
     * Handler managing the internal item inventory slots corresponding to each grid position.
     * Each slot's stack limit can be overridden by installed modules via BaseModuleItem.getInventorySlotLimit().
     */
    private final ItemStackHandler inventoryHandler;

    /**
     * Constructs a new Machine Framework block entity.
     *
     * @param pos The block position
     * @param state The block state
     */
    public MachineFrameworkBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_FRAMEWORK_BE.get(), pos, state);
        this.gridLayout = state.getBlock() instanceof MachineFrameworkBlock machineBlock
                ? machineBlock.getGridLayout() : MACHINE_FRAMEWORK_LAYOUT;
        this.gridSize = gridLayout.slotCount();
        this.moduleData = new int[gridSize][NUM_CHANNELS];
        this.moduleInventoryGenerations = new int[gridSize];
        this.moduleFluidGenerations = new int[gridSize];
        this.nextInputDestinationIndices = new int[gridSize][Direction.values().length];
        this.moduleHandler = createModuleHandler();
        this.inventoryHandler = createInventoryHandler();
    }

    /** Creates the machine-grid handler with module validation and extraction lifecycle behavior.
     *
     * @return configured handler for installed module stacks
     */
    private ItemStackHandler createModuleHandler() {
        return new ItemStackHandler(gridSize) {
            /** Invalidates cached module handlers and viewers, then synchronizes the changed grid slot.
             *
             * @param slot changed module grid slot
             */
            @Override
            protected void onContentsChanged(int slot) {
                ItemStack current = getStackInSlot(slot);
                ModuleFluidHandlerCache cachedFluid = moduleFluidHandlers.get(slot);
                if (cachedFluid != null && (current.isEmpty() || cachedFluid.moduleStack() != current)) {
                    moduleFluidHandlers.remove(slot);
                    moduleFluidGenerations[slot]++;
                }
                ModuleInventoryCache cached = moduleInventories.get(slot);
                if (cached != null && (current.isEmpty() || current.getItem() != cached.item())) {
                    moduleInventories.remove(slot);
                    moduleInventoryGenerations[slot]++;
                }
                if (current.isEmpty()) moduleConfigViewers.clearSlot(slot);
                markModuleSlotChanged(slot);
            }

            /** Accepts only items registered as machine modules.
             *
             * @param slot module grid slot being validated
             * @param stack candidate item stack
             * @return whether the stack is a registered machine module
             */
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return stack.is(ModTags.Items.MACHINE_MODULES);
            }

            /** Limits each machine grid position to one installed module.
             *
             * @param slot module grid slot
             * @return one item
             */
            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            /** Initializes missing I/O and filter module data before inserting, then validates the module.
             *
             * @param slot destination module grid slot
             * @param stack candidate module stack
             * @param simulate whether to simulate without changing the handler
             * @return uninserted remainder of the candidate stack
             */
            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (!isItemValid(slot, stack)) return stack;

                if (stack.is(ModItems.IO_MODULE.get()) && !stack.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA)) {
                    ItemStack singleModule = stack.copyWithCount(1);
                    for (RelativeSide side : RelativeSide.values()) {
                        IoModuleItem.setFaceMode(singleModule, side, IoModuleItem.FaceMode.DISABLED);
                    }
                    return super.insertItem(slot, singleModule, simulate);
                }

                if (stack.is(ModItems.FILTER_MODULE.get()) && !stack.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA)) {
                    ItemStack singleModule = stack.copyWithCount(1);
                    singleModule.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY);
                    singleModule.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
                    return super.insertItem(slot, singleModule, simulate);
                }

                return super.insertItem(slot, stack, simulate);
            }

            /** Saves module channel data on real extraction and clears the grid's channel values.
             *
             * @param slot module grid slot to extract from
             * @param amount maximum amount to extract
             * @param simulate whether to simulate without changing the handler
             * @return extracted stack, or an empty stack when nothing can be removed
             */
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                ItemStack extracted = super.extractItem(slot, amount, simulate);

                if (!simulate && !extracted.isEmpty()) {
                    if (extracted.getItem() instanceof GridModuleBase gridModule) {
                        gridModule.saveModuleChannelsOnPickup(MachineFrameworkBlockEntity.this, slot, extracted);
                    } else if (extracted.is(ModTags.Items.PROCESSING_MODULES)) {
                        GridModuleBase.saveModuleChannels(MachineFrameworkBlockEntity.this, slot, extracted);
                    }

                    for (int ch = 0; ch < NUM_CHANNELS; ch++) {
                        setModuleData(slot, ch, 0);
                    }
                }

                return extracted;
            }
        };
    }

    /** Creates the paired item inventory handler and delegates slot limits to installed modules.
     *
     * @return configured handler for machine inventory contents
     */
    private ItemStackHandler createInventoryHandler() {
        return new ItemStackHandler(gridSize) {
            /** Persists inventory changes and notifies the module paired with this slot.
             *
             * @param slot changed inventory slot
             */
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                if (slot >= 0 && slot < moduleHandler.getSlots()) {
                    ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
                    if (moduleStack.getItem() instanceof IModuleInventoryAccess module) {
                        module.onPairedItemSlotChanged(MachineFrameworkBlockEntity.this, slot);
                    }
                }
            }

            /** Uses the first installed module-provided positive limit, or the handler default.
             *
             * @param slot inventory slot whose limit is requested
             * @return module-provided limit or the default item-handler limit
             */
            @Override
            public int getSlotLimit(int slot) {
                for (int i = 0; i < moduleHandler.getSlots(); i++) {
                    ItemStack moduleStack = moduleHandler.getStackInSlot(i);
                    if (moduleStack.getItem() instanceof BaseModuleItem module) {
                        int limit = module.getInventorySlotLimit(MachineFrameworkBlockEntity.this, i, slot);
                        if (limit > 0) {
                            return limit;
                        }
                    }
                }
                return super.getSlotLimit(slot);
            }
        };
    }

    /** Returns the live module slot item handler for this machine tier.
     *
     * @return handler storing the installed module stacks
     */
    public ItemStackHandler getModuleHandler() {
        return moduleHandler;
    }

    /** Returns the number of module positions in this machine's tier.
     *
     * @return machine grid slot count
     */
    public int getGridSize() {
        return gridSize;
    }

    /** Returns the row count in this machine's module grid.
     *
     * @return machine grid row count
     */
    public int getGridRows() {
        return gridLayout.rows();
    }

    /** Returns the fluid-handler cache generation for a module slot.
     *
     * @param moduleSlot module grid slot to inspect
     * @return current generation, or {@code -1} when the slot is outside the fluid-generation array
     */
    public int getModuleFluidGeneration(int moduleSlot) {
        return moduleSlot < 0 || moduleSlot >= moduleFluidGenerations.length
                ? -1 : moduleFluidGenerations[moduleSlot];
    }

    /** Returns the module stack used by observer-state comparisons, or empty for an invalid slot.
     *
     * @param moduleSlot module grid slot to inspect
     * @return current module stack or {@link ItemStack#EMPTY}
     */
    @Override
    public ItemStack getObserverModuleStack(int moduleSlot) {
        return moduleSlot < 0 || moduleSlot >= moduleHandler.getSlots()
                ? ItemStack.EMPTY : moduleHandler.getStackInSlot(moduleSlot);
    }

    /** Marks an installed module as changed after an observer-relevant state transition.
     *
     * @param moduleSlot changed module grid slot
     */
    @Override
    public void markObserverModuleChanged(int moduleSlot) {
        if (moduleSlot >= 0 && moduleSlot < moduleHandler.getSlots()) markModuleSlotChanged(moduleSlot);
    }

    /** Returns the immutable module-grid layout for this machine tier.
     *
     * @return machine grid layout
     */
    public MachineGridLayout getGridLayout() {
        return gridLayout;
    }

    /** Runs installed module hooks before this un-stored machine and its contents are removed.
     *
     * @param serverLevel server world performing the removal
     */
    public void runModuleRemovalHooks(ServerLevel serverLevel) {
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleMachineLifecycle lifecycle) {
                lifecycle.onBeforeMachineRemoval(serverLevel, worldPosition, this, slot, moduleStack);
            }
        }
    }

    /** Dispatches the regular redstone circuit update to installed modules that provide one.
     *
     * @param level world containing the machine
     * @param machinePos machine block position
     */
    public void tickModuleRedstoneCircuits(Level level, BlockPos machinePos) {
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleMachineRedstone redstoneModule) {
                redstoneModule.tickMachineRedstone(level, machinePos, this, slot, moduleStack);
            }
        }
    }

    /** Notifies installed redstone modules after a neighboring block update.
     *
     * @param level world containing the machine
     * @param machinePos machine block position
     */
    public void notifyModuleRedstoneNeighborChanged(Level level, BlockPos machinePos) {
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleMachineRedstone redstoneModule) {
                redstoneModule.onMachineRedstoneNeighborChanged(level, machinePos, this, slot, moduleStack);
            }
        }
    }

    /** Dispatches a scheduled server tick to installed redstone modules.
     *
     * @param level server world containing the machine
     * @param machinePos machine block position
     */
    public void tickScheduledModuleRedstoneCircuits(ServerLevel level, BlockPos machinePos) {
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleMachineRedstone redstoneModule) {
                redstoneModule.onMachineRedstoneScheduledTick(level, machinePos, this, slot, moduleStack);
            }
        }
    }

    /** Sets the owner UUID when the block is first placed.
     *
     * @param uuid owner UUID string, or an empty string when the machine has no recorded owner
     */
    public void setOwnerUUID(String uuid) {
        this.ownerUUID = uuid;
    }

    /** Sets the display-only owner name. The UUID remains the authority for access checks.
     *
     * @param name display name stored with the machine
     */
    public void setOwnerName(String name) {
        this.ownerName = name;
    }

    /** Returns the owner UUID, which may be empty for old or unowned machines.
     *
     * @return stored owner UUID string
     */
    public String getOwnerUUID() {
        return ownerUUID;
    }

    /** Returns the stored owner name, or an empty string when it is unknown.
     *
     * @return display-only owner name
     */
    public String getOwnerName() {
        return ownerName;
    }

    /** Checks whether the given player is the recorded owner of this machine.
     *
     * @param player player to compare with the stored owner identity
     * @return whether the player matches the non-empty owner UUID
     */
    public boolean isOwnedBy(Player player) {
        return player != null && !ownerUUID.isEmpty() && player.getUUID().toString().equals(ownerUUID);
    }

    /** Checks whether a player may collect this machine using the Yool.
     *
     * @param player player attempting to collect the machine
     * @return whether the machine is public or the player has private access
     */
    public boolean canBePickedUpByYool(Player player) {
        return isPublic || hasPrivateAccess(player);
    }

    /** Checks whether a Block Manipulator may collect this machine.
     *
     * @return whether this machine is public
     */
    public boolean canBePickedUpByBlockManipulator() {
        return isPublic;
    }

    /** Checks whether a player may change the machine's public/private setting.
     *
     * @param player player attempting to change access
     * @return whether the player is the owner or a server operator
     */
    public boolean canChangeAccess(Player player) {
        return hasPrivateAccess(player);
    }

    /** Returns whether the machine is public for Blueprint operations and automated pickup.
     *
     * @return whether public access is enabled
     */
    public boolean isPublic() {
        return isPublic;
    }

    /** Toggles the public/private state and persists the change. */
    public void togglePublic() {
        this.isPublic = !this.isPublic;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /**
     * Returns whether the player may make changes to this machine through its menus.
     * Public machines allow these changes from any player; private machines allow them only
     * for the owner and server operators. Machine menus apply separate rules for operational item-slot transfers.
     *
     * @param player player attempting to change machine configuration
     * @return whether the player may edit the configuration
     */
    public boolean canEditConfiguration(Player player) {
        return isPublic || hasPrivateAccess(player);
    }

    /** Checks whether a player has the owner or operator privileges used for private-machine actions.
     *
     * @param player player requesting access
     * @return whether the player owns the machine or is a server operator
     */
    private boolean hasPrivateAccess(Player player) {
        return isOwnedBy(player) || isServerOperator(player);
    }

    /** Checks operator status on the player's current server level.
     *
     * @param player player to check
     * @return whether the player is a server operator
     */
    private boolean isServerOperator(Player player) {
        return player != null && player.level() instanceof ServerLevel serverLevel
                && serverLevel.getServer().getPlayerList().isOp(player.getGameProfile());
    }

    /**
     * Checks whether the given player is allowed to modify this machine with a blueprint.
     * Returns true if the machine is public, or the player is its owner or a server operator.
     *
     * @param player The player attempting to modify the machine
     * @return True if the player has permission
     */
    public boolean canModify(Player player) {
        return isPublic || hasPrivateAccess(player);
    }

    /** Returns the live internal inventory item handler for this machine tier.
     *
     * @return handler storing the machine's inventory contents
     */
    public ItemStackHandler getInventoryHandler() {
        return inventoryHandler;
    }

    /**
     * Checks if the module at the given slot is an Inventory module.
     *
     * @param slotIndex The module slot index (0-26)
     * @return True if an Inventory module is installed at that slot
     */
    public boolean hasInventoryModule(int slotIndex) {
        ItemStack stack = moduleHandler.getStackInSlot(slotIndex);
        return stack.getItem() instanceof InventoryModuleItem;
    }

    /** Returns whether the module at this slot exposes an inventory slot to players in the machine UI.
     *
     * @param slotIndex module grid slot to inspect
     * @return whether the installed module exposes player inventory interaction
     */
    public boolean hasModuleInventoryAccess(int slotIndex) {
        ItemStack stack = moduleHandler.getStackInSlot(slotIndex);
        return stack.getItem() instanceof IModuleInventoryAccess module
                && module.getInventoryInteractionMode() != IModuleInventoryAccess.InteractionMode.NONE;
    }

    /** Creates the block-entity update packet used to synchronize this machine with tracking clients. */
    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Builds the client update tag from the machine's complete saved state.
     *
     * @param registries registry access used when serializing item stacks
     * @return update tag containing the machine state
     */
    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    /** Returns the translated block name used for menus opened from this machine tier.
     *
     * @return display-name component for the block state owning this entity
     */
    @Override
    public @NotNull Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    /**
     * Creates the main machine config menu (opened with Yool).
     * This is the MenuProvider implementation used when the player opens the config screen.
     */
    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, @NotNull Inventory playerInventory, @NotNull Player player) {
        return new MachineConfigMenu(containerId, playerInventory, this);
    }

    /**
     * Creates the machine info menu (opened by right-clicking without an item).
     * Shows a read-only view of the machine's current state.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param player player opening the menu
     * @return machine information menu
     */
    public AbstractContainerMenu createInfoMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineInfoMenu(containerId, playerInventory, this);
    }

    /**
     * Saves all machine state to NBT for persistence.
     * Stores modules, inventory, module data channels, owner identity, and public flag.
     */
    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Modules", moduleHandler.serializeNBT(registries));
        tag.put("Inventory", inventoryHandler.serializeNBT(registries));

        int[] flatData = new int[gridSize * NUM_CHANNELS];
        for (int i = 0; i < gridSize; i++) {
            System.arraycopy(moduleData[i], 0, flatData, i * NUM_CHANNELS, NUM_CHANNELS);
        }
        tag.putIntArray("ModuleData", flatData);

        tag.putString("OwnerUUID", ownerUUID);
        tag.putString("OwnerName", ownerName);
        tag.putBoolean("IsPublic", isPublic);
    }

    /** Loads handler NBT using this machine tier's current grid size.
     *
     * @param handler destination handler to populate
     * @param savedHandler saved item-handler data
     * @param registries registry access required to deserialize item stacks
     */
    private void deserializeHandler(ItemStackHandler handler, CompoundTag savedHandler,
                                    HolderLookup.@NotNull Provider registries) {
        CompoundTag handlerData = savedHandler.copy();
        handlerData.putInt("Size", gridSize);
        handler.deserializeNBT(registries, handlerData);
    }

    /**
     * Loads all machine state from NBT data.
     * Restores modules, inventory, module data channels, owner identity, and public flag.
     */
    @Override
    public void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Modules")) {
            deserializeHandler(moduleHandler, tag.getCompound("Modules"), registries);
        }
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleMachineLifecycle lifecycle) {
                lifecycle.migrateLegacyMachineData(tag, moduleStack);
            }
        }
        if (tag.contains("Inventory")) {
            deserializeHandler(inventoryHandler, tag.getCompound("Inventory"), registries);
        }
        if (tag.contains("ModuleData")) {
            int[] flatData = tag.getIntArray("ModuleData");
            for (int i = 0; i < Math.min(flatData.length, gridSize * NUM_CHANNELS); i++) {
                moduleData[i / NUM_CHANNELS][i % NUM_CHANNELS] = flatData[i];
            }
        }
        if (tag.contains("OwnerUUID")) {
            ownerUUID = tag.getString("OwnerUUID");
        }
        ownerName = tag.contains("OwnerName") ? tag.getString("OwnerName") : "";
        if (tag.contains("IsPublic")) {
            isPublic = tag.getBoolean("IsPublic");
        }
    }

    /**
     * Marks this machine as being picked up into a block item, preventing its contents from also dropping loose.
     */
    public void markContentsStoredInItem() {
        contentsStoredInItem = true;
    }

    /**
     * Whether this machine's contents have already been captured by its dropped block item.
     *
     * @return whether the machine contents are stored in the item
     */
    public boolean areContentsStoredInItem() {
        return contentsStoredInItem;
    }

    /**
     * Calculates adjacent grid slot indices in machine-grid reading order (top-to-bottom,
     * then left-to-right). Used by modules to find neighboring inventories and other modules.
     *
     * @param slotIndex The slot index in this machine's grid
     * @return Array of adjacent slot indices in ascending grid order
     */
    public int[] getAdjacentSlots(int slotIndex) {
        List<Integer> neighbors = new ArrayList<>();
        for (GridDirection direction : gridLayout.getAdjacentDirectionsInSlotOrder(slotIndex)) {
            neighbors.add(gridLayout.getAdjacentSlotIndex(slotIndex, direction));
        }
        return neighbors.stream().mapToInt(i -> i).toArray();
    }

    /**
     * Resolves the effective IO face mode for a given relative side by combining
     * the face modes from all installed modules. If conflicting modes are detected
     * (e.g., INPUT and OUTPUT), the result is OPEN (both directions).
     *
     * @param side The relative side to check
     * @return The combined face mode (DISABLED, INPUT, OUTPUT, or OPEN)
     */
    public IoModuleItem.FaceMode getEffectiveFaceMode(RelativeSide side) {
        IoModuleItem.FaceMode resolvedMode = IoModuleItem.FaceMode.DISABLED;

        for (int i = 0; i < this.getModuleHandler().getSlots(); i++) {
            ItemStack stack = this.getModuleHandler().getStackInSlot(i);
            if (stack.getItem() instanceof BaseModuleItem baseModule) {
                Map<RelativeSide, IoModuleItem.FaceMode> modes = baseModule.getFaceModes(stack);
                IoModuleItem.FaceMode mode = modes.get(side);

                if (mode == null || mode == IoModuleItem.FaceMode.DISABLED) {
                    continue;
                }

                resolvedMode = combineFaceModes(resolvedMode, mode);
            }
        }
        return resolvedMode;
    }

    /**
     * Combines two face modes according to IO priority rules.
     * OPEN takes precedence over everything. Conflicting INPUT/OUTPUT resolves to OPEN.
     *
     * @param current The current resolved mode
     * @param incoming The new mode to combine
     * @return The combined mode
     */
    private IoModuleItem.FaceMode combineFaceModes(IoModuleItem.FaceMode current, IoModuleItem.FaceMode incoming) {
        if (current == incoming) {
            return current;
        }
        if (current == IoModuleItem.FaceMode.DISABLED) {
            return incoming;
        }
        if (incoming == IoModuleItem.FaceMode.DISABLED) {
            return current;
        }
        return IoModuleItem.FaceMode.OPEN;
    }

    /** Calls installed modules' optional ambient-sound callbacks on the logical client.
     *
     * @param level world containing the machine
     * @param blockPos machine block position
     * @param state current machine block state
     * @param blockEntity machine whose modules receive the tick
     */
    public static void clientTick(Level level, BlockPos blockPos, BlockState state,
                                  MachineFrameworkBlockEntity blockEntity) {
        MachineFrameworkTicker.clientTick(level, blockPos, blockEntity);
    }

    /**
     * Server-side tick logic running every game tick to process modules and handle item transfers
     * according to their configurations.
     * <p>
     * The tick runs these phases:
     * 1. Pull: IO modules pull items from external inventories into the machine
     * 2. Module work: participating modules collect input, then process if their redstone gate allows it
     * 3. Push: IO modules push items from the machine to external inventories
     * <p>
     * I/O transfers (phases 1 and 3) respect Config.Machine.IO_TRANSFER_TICK_RATE. Module ticks are
     * visited every game tick, but redstone-controlled modules are skipped when their policy denies operation.
     * Redstone circuits are evaluated together on their own configured cadence and scheduled component ticks.
     *
     * @param level world containing the machine
     * @param blockPos machine block position
     * @param state current machine block state
     * @param blockEntity machine whose modules and transfers are processed
     */
    public static void serverTick(
            net.minecraft.world.level.Level level,
            BlockPos blockPos,
            BlockState state,
            MachineFrameworkBlockEntity blockEntity
    ) {
        MachineFrameworkTicker.serverTick(level, blockPos, blockEntity);
    }

    /** Visits installed I/O modules in rotating order and runs their input-transfer callbacks.
     *
     * @param level world containing the machine
     * @param blockPos machine block position
     */
    void tickInputIoModules(Level level, BlockPos blockPos) {
        List<Integer> ioModuleSlots = new ArrayList<>();
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            if (moduleHandler.getStackInSlot(slot).getItem() instanceof IModuleIoHandler) {
                ioModuleSlots.add(slot);
            }
        }
        if (ioModuleSlots.isEmpty()) {
            nextInputIoStartIndex = 0;
            return;
        }

        int startIndex = Math.floorMod(nextInputIoStartIndex, ioModuleSlots.size());
        for (int offset = 0; offset < ioModuleSlots.size(); offset++) {
            int slot = ioModuleSlots.get((startIndex + offset) % ioModuleSlots.size());
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleIoHandler ioModule) {
                ioModule.tickInputs(level, blockPos, this, slot, moduleStack);
            }
        }
        nextInputIoStartIndex = (startIndex + 1) % ioModuleSlots.size();
    }

    /** Runs server-tick lifecycle callbacks for installed modules.
     *
     * @param level server world containing the machine
     * @param blockPos machine block position
     */
    void tickModuleLifecycles(ServerLevel level, BlockPos blockPos) {
        for (int slot = 0; slot < moduleHandler.getSlots(); slot++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleMachineLifecycle lifecycle) {
                lifecycle.onMachineServerTick(level, blockPos, this, slot, moduleStack);
            }
        }
    }

    /**
     * Pulls items from an external inventory into adjacent modules.
     * Supports both Inventory modules (pulls into their inventory slot) and
     * any module that exposes an item handler via {@link BaseModuleItem#getItemHandlerForSide}
     * (e.g., Jukebox Module pulls into its own slot).
     *
     * @param moduleSlot I/O module grid slot initiating the pull
     * @param side world direction from the machine toward the source inventory
     */
    public void pullItemsFromSide(int moduleSlot, Direction side) {
        if (level == null) return;
        if (moduleSlot < 0 || moduleSlot >= gridSize) return;

        BlockPos sourcePos = worldPosition.relative(side);

        // Do not interact with inventories outside the active block-ticking area.
        boolean sourceChunkTicking = level instanceof ServerLevel serverLevel
                && serverLevel.shouldTickBlocksAt(sourcePos);
        if (!sourceChunkTicking) {
            if (Config.isDebugLoggingEnabled()) {
                LOGGER.warn("[IO PULL] pos={}, from={}, chunkTicking=false — skipping capability lookup",
                        worldPosition, sourcePos);
            }
            return;
        }

        IItemHandler sourceHandler = MachineInventoryTransfer.resolveAdjacentInventory(
                level, sourcePos, side.getOpposite());
        if (sourceHandler == null) return;

        int[] adjacentIndices = getAdjacentSlots(moduleSlot);
        if (adjacentIndices.length == 0) return;
        int sideIndex = side.ordinal();
        int startIndex = Math.floorMod(nextInputDestinationIndices[moduleSlot][sideIndex], adjacentIndices.length);
        for (int offset = 0; offset < adjacentIndices.length; offset++) {
            int destinationIndex = (startIndex + offset) % adjacentIndices.length;
            int adj = adjacentIndices[destinationIndex];
            // Guard against out-of-bounds adjacent slot indices (e.g. from corrupted NBT data)
            if (adj < 0 || adj >= gridSize) continue;

            ItemStack adjModule = moduleHandler.getStackInSlot(adj);

            // Inventory modules: pull into their corresponding inventory slot
            if (adjModule.is(ModItems.INVENTORY_MODULE.get())) {
                IItemHandler targetHandler = new SingleSlotItemHandler(inventoryHandler, adj);
                int transferred = MachineInventoryTransfer.transferItems(this, sourceHandler, targetHandler,
                        moduleSlot, adj);
                if (transferred > 0) {
                    nextInputDestinationIndices[moduleSlot][sideIndex] = (destinationIndex + 1)
                            % adjacentIndices.length;
                }
                if (Config.isDebugLoggingEnabled() && transferred > 0) {
                    LOGGER.info("[IO PULL] pos={}, from={}, chunkTicking={}, transferred {} items",
                            worldPosition, sourcePos, sourceChunkTicking, transferred);
                }
                continue;
            }

            // Other modules: pull into their exposed item handler (e.g., Jukebox Module)
            if (adjModule.getItem() instanceof com.thextrunner.praeteritum_futurum.api.module.IItemHandlerModule itemHandlerModule) {
                IItemHandlerModifiable targetHandler = itemHandlerModule.getItemHandlerForSide(
                        level, worldPosition, this, adj, adjModule, side
                );
                if (targetHandler != null) {
                    int transferred = MachineInventoryTransfer.transferItems(this, sourceHandler, targetHandler,
                            moduleSlot, adj);
                    if (transferred > 0) {
                        nextInputDestinationIndices[moduleSlot][sideIndex] = (destinationIndex + 1)
                                % adjacentIndices.length;
                    }
                    if (Config.isDebugLoggingEnabled() && transferred > 0) {
                        LOGGER.info("[IO PULL] pos={}, from={}, toModule={}, transferred {} items",
                                worldPosition, sourcePos, BuiltInRegistries.ITEM.getKey(adjModule.getItem()), transferred);
                    }
                }
            }
        }
    }

    /** Pulls fluid from an adjacent external handler into a linked Tank Module.
     *
     * @param ioModuleSlot I/O Module grid slot initiating the pull
     * @param side world direction from the machine toward the fluid source
     * @return amount transferred in millibuckets, or zero when no transfer occurs
     */
    public int pullFluidsFromSide(int ioModuleSlot, Direction side) {
        if (level == null || ioModuleSlot < 0 || ioModuleSlot >= gridSize) return 0;

        BlockPos sourcePos = worldPosition.relative(side);
        if (!(level instanceof ServerLevel serverLevel) || !serverLevel.shouldTickBlocksAt(sourcePos)) return 0;

        IFluidHandler sourceHandler = level.getCapability(
                Capabilities.FluidHandler.BLOCK, sourcePos, side.getOpposite());
        if (sourceHandler == null) return 0;

        int[] adjacentIndices = getAdjacentSlots(ioModuleSlot);
        if (adjacentIndices.length == 0) return 0;
        int sideIndex = side.ordinal();
        int startIndex = Math.floorMod(nextInputDestinationIndices[ioModuleSlot][sideIndex], adjacentIndices.length);
        for (int offset = 0; offset < adjacentIndices.length; offset++) {
            int destinationIndex = (startIndex + offset) % adjacentIndices.length;
            int tankSlot = adjacentIndices[destinationIndex];
            if (tankSlot < 0 || tankSlot >= gridSize) continue;

            ItemStack tankModule = moduleHandler.getStackInSlot(tankSlot);
            if (!(tankModule.getItem() instanceof IFluidHandlerModule fluidModule)) continue;
            IFluidHandler destination = fluidModule.getFluidHandlerForModule(
                    level, worldPosition, this, tankSlot, tankModule);
            IFluidTransferRecovery recovery = fluidModule.getFluidTransferRecoveryHandler(
                    level, worldPosition, this, tankSlot, tankModule);
            if (recovery == null) continue;
            int transferred = FluidTransfer.transfer(sourceHandler, destination, 1_000,
                    recovery,
                    "I/O pull machine=" + worldPosition + " face=" + side + " source=" + sourcePos
                            + " tankSlot=" + tankSlot);
            if (transferred > 0) {
                nextInputDestinationIndices[ioModuleSlot][sideIndex] = (destinationIndex + 1)
                        % adjacentIndices.length;
                return transferred;
            }
        }
        return 0;
    }

    /**
     * Pushes items from adjacent modules out to an external inventory.
     * Supports both Inventory modules (pushes from their inventory slot) and
     * any module that exposes an item handler via {@link BaseModuleItem#getItemHandlerForSide}
     * (e.g., Jukebox Module pushes from its own slot).
     *
     * @param moduleSlot I/O module grid slot initiating the push
     * @param side world direction from the machine toward the target inventory
     */
    public void pushItemsToSide(int moduleSlot, Direction side) {
        if (level == null) return;
        if (moduleSlot < 0 || moduleSlot >= gridSize) return;

        BlockPos targetPos = worldPosition.relative(side);
        boolean targetChunkTicking = level instanceof ServerLevel serverLevel
                && serverLevel.shouldTickBlocksAt(targetPos);

        if (!targetChunkTicking) {
            if (Config.isDebugLoggingEnabled()) {
                LOGGER.warn("[IO PUSH] pos={}, to={}, chunkTicking=false — skipping capability lookup",
                        worldPosition, targetPos);
            }
            return;
        }

        IItemHandler targetHandler = MachineInventoryTransfer.resolveAdjacentInventory(
                level, targetPos, side.getOpposite());
        if (targetHandler == null) return;

        int[] adjacentIndices = getAdjacentSlots(moduleSlot);
        for (int adj : adjacentIndices) {
            // Guard against out-of-bounds adjacent slot indices (e.g. from corrupted NBT data)
            if (adj < 0 || adj >= gridSize) continue;

            ItemStack adjModule = moduleHandler.getStackInSlot(adj);

            // Inventory modules: push from their corresponding inventory slot
            if (adjModule.is(ModItems.INVENTORY_MODULE.get())) {
                IItemHandler sourceHandler = new SingleSlotItemHandler(inventoryHandler, adj);
                int before = countItems(inventoryHandler);
                MachineInventoryTransfer.transferItems(this, sourceHandler, targetHandler, moduleSlot, adj);
                int after = countItems(inventoryHandler);
                if (Config.isDebugLoggingEnabled() && before > after) {
                    LOGGER.info("[IO PUSH] pos={}, to={}, chunkTicking={}, transferred {} items",
                            worldPosition, targetPos, targetChunkTicking, before - after);
                }
                continue;
            }

            // Other modules: push from their exposed item handler (e.g., Jukebox Module)
            if (adjModule.getItem() instanceof com.thextrunner.praeteritum_futurum.api.module.IItemHandlerModule itemHandlerModule) {
                IItemHandlerModifiable sourceHandler = itemHandlerModule.getItemHandlerForSide(
                        level, worldPosition, this, adj, adjModule, side
                );
                if (sourceHandler != null) {
                    int before = countItems(sourceHandler);
                    MachineInventoryTransfer.transferItems(this, sourceHandler, targetHandler, moduleSlot, adj);
                    int after = countItems(sourceHandler);
                    if (Config.isDebugLoggingEnabled() && before > after) {
                        LOGGER.info("[IO PUSH] pos={}, to={}, fromModule={}, transferred {} items",
                                worldPosition, targetPos, BuiltInRegistries.ITEM.getKey(adjModule.getItem()), before - after);
                    }
                }
            }
        }
    }

    /** Pushes fluid from an adjacent linked Tank Module to an external handler.
     *
     * @param ioModuleSlot I/O Module grid slot initiating the push
     * @param side world direction from the machine toward the fluid destination
     * @return amount transferred in millibuckets, or zero when no transfer occurs
     */
    public int pushFluidsToSide(int ioModuleSlot, Direction side) {
        if (level == null || ioModuleSlot < 0 || ioModuleSlot >= gridSize) return 0;

        BlockPos targetPos = worldPosition.relative(side);
        if (!(level instanceof ServerLevel serverLevel) || !serverLevel.shouldTickBlocksAt(targetPos)) return 0;

        IFluidHandler targetHandler = level.getCapability(
                Capabilities.FluidHandler.BLOCK, targetPos, side.getOpposite());
        if (targetHandler == null) return 0;

        for (int tankSlot : getAdjacentSlots(ioModuleSlot)) {
            if (tankSlot < 0 || tankSlot >= gridSize) continue;

            ItemStack tankModule = moduleHandler.getStackInSlot(tankSlot);
            if (!(tankModule.getItem() instanceof IFluidHandlerModule fluidModule)) continue;
            IFluidHandler source = fluidModule.getFluidHandlerForModule(
                    level, worldPosition, this, tankSlot, tankModule);
            IFluidTransferRecovery recovery = fluidModule.getFluidTransferRecoveryHandler(
                    level, worldPosition, this, tankSlot, tankModule);
            if (recovery == null) continue;
            int transferred = FluidTransfer.transfer(source, targetHandler, 1_000,
                    recovery,
                    "I/O push machine=" + worldPosition + " face=" + side + " target=" + targetPos
                            + " tankSlot=" + tankSlot);
            if (transferred > 0) return transferred;
        }
        return 0;
    }


    /**
     * Exposes the combined item handlers for external automation and pipe connections on a world direction.
     * Each installed module implementing {@link IItemHandlerModule} contributes its handler for that side.
     *
     * @param side world-facing direction requested by the external automation
     * @return combined handlers exposed on this side, or {@code null} if none are available
     */
    public IItemHandler getItemHandlerForSide(Direction side) {
        if (side == null || level == null) return null;

        List<IItemHandlerModifiable> targetHandlers = new ArrayList<>();

        for (int i = 0; i < moduleHandler.getSlots(); i++) {
            ItemStack moduleStack = moduleHandler.getStackInSlot(i);
            if (moduleStack.getItem() instanceof IItemHandlerModule itemHandlerModule) {
                IItemHandlerModifiable handler = itemHandlerModule.getItemHandlerForSide(
                        level, worldPosition, this, i, moduleStack, side);
                if (handler != null) {
                    targetHandlers.add(handler);
                }
            }
        }

        if (targetHandlers.isEmpty()) {
            return null;
        }

        return new CombinedInvWrapper(targetHandlers.toArray(new IItemHandlerModifiable[0]));
    }

    /** Exposes unique module fluid views through enabled I/O face fluid permissions.
     *
     * @param side world-facing direction requested by external automation
     * @return combined side-filtered fluid handler, or {@code null} when no storage is exposed
     */
    public @Nullable IFluidHandler getFluidHandlerForSide(Direction side) {
        if (side == null || level == null) return null;

        Direction facing = getBlockState().hasProperty(MachineFrameworkBlock.FACING)
                ? getBlockState().getValue(MachineFrameworkBlock.FACING) : Direction.NORTH;
        RelativeSide relativeSide = RelativeSide.fromWorldDirection(side, facing);
        Map<FluidHandlerExposureKey, SidedFluidHandlerAccess> handlersByIdentity = new LinkedHashMap<>();

        for (int ioSlot = 0; ioSlot < moduleHandler.getSlots(); ioSlot++) {
            ItemStack ioStack = moduleHandler.getStackInSlot(ioSlot);
            if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;
            IoModuleItem.FaceMode mode = ioModule.getFaceModes(ioStack).get(relativeSide);
            if (mode == null || mode == IoModuleItem.FaceMode.DISABLED) continue;

            for (int tankSlot : getAdjacentSlots(ioSlot)) {
                if (tankSlot < 0 || tankSlot >= gridSize) continue;
                ItemStack moduleStack = moduleHandler.getStackInSlot(tankSlot);
                if (!(moduleStack.getItem() instanceof IFluidHandlerModule fluidModule)) continue;
                Object sharedIdentity = fluidModule.getFluidHandlerExposureIdentity(
                        level, worldPosition, this, tankSlot, moduleStack, side);
                FluidHandlerExposureKey exposureKey = sharedIdentity == null
                        ? new FluidHandlerExposureKey(tankSlot, null)
                        : new FluidHandlerExposureKey(-1, sharedIdentity);
                SidedFluidHandlerAccess access = handlersByIdentity.get(exposureKey);
                if (access == null) {
                    IFluidHandler handler = fluidModule.getFluidHandlerForSide(
                            level, worldPosition, this, tankSlot, moduleStack, side);
                    if (handler == null) continue;
                    access = new SidedFluidHandlerAccess(handler);
                    handlersByIdentity.put(exposureKey, access);
                }
                access.addExposure(new FluidHandlerExposureSnapshot(tankSlot, fluidModule, moduleStack,
                        side, sharedIdentity, moduleFluidGenerations[tankSlot]));
                access.addIoRoute(new IoFluidFaceRoute(ioSlot, ioStack, relativeSide));
            }
        }

        if (handlersByIdentity.isEmpty()) return null;
        List<IFluidHandler> handlers = new ArrayList<>();
        for (SidedFluidHandlerAccess access : handlersByIdentity.values()) {
            handlers.add(new MachineFluidHandler(List.of(access.handler), () -> access.isCurrent(this),
                    () -> access.allowsFill(this), () -> access.allowsDrain(this)));
        }
        return new MachineFluidHandler(handlers, true, true);
    }

    /**
     * Aggregates one exposed fluid handler with every module exposure and I/O route that grants access to it.
     * Each operation rechecks these captured relationships so stale capabilities cannot bypass changed links.
     */
    private static final class SidedFluidHandlerAccess {
        private final IFluidHandler handler;
        private final List<FluidHandlerExposureSnapshot> exposures = new ArrayList<>();
        private final List<IoFluidFaceRoute> ioRoutes = new ArrayList<>();

        /** Starts an aggregate access record for one exposed fluid handler instance.
         *
         * @param handler handler shared by one or more module exposures and I/O routes
         */
        private SidedFluidHandlerAccess(IFluidHandler handler) {
            this.handler = handler;
        }

        /** Adds a captured module exposure that must remain valid for this access view.
         *
         * @param exposure module slot, item, side, identity, and generation snapshot
         */
        private void addExposure(FluidHandlerExposureSnapshot exposure) {
            exposures.add(exposure);
        }

        /** Adds an I/O face route that may grant access to this handler.
         *
         * @param route I/O module and relative face snapshot
         */
        private void addIoRoute(IoFluidFaceRoute route) {
            ioRoutes.add(route);
        }

        /**
         * Validates every captured module exposure and requires at least one route to remain installed.
         *
         * @param machine machine whose current modules are checked
         * @return whether this shared handler still has a valid module exposure and I/O route
         */
        private boolean isCurrent(MachineFrameworkBlockEntity machine) {
            if (exposures.isEmpty() || ioRoutes.isEmpty()) return false;
            for (FluidHandlerExposureSnapshot exposure : exposures) {
                if (!exposure.isCurrent(machine)) return false;
            }
            return ioRoutes.stream().anyMatch(route -> route.isInstalled(machine));
        }

        /**
         * Allows filling when any still-installed route grants input access.
         *
         * @param machine machine whose route permissions are checked
         * @return whether fluid may be inserted through this exposure
         */
        private boolean allowsFill(MachineFrameworkBlockEntity machine) {
            return isCurrent(machine) && ioRoutes.stream().anyMatch(route -> route.allowsFill(machine));
        }

        /**
         * Allows draining when any still-installed route grants output access.
         *
         * @param machine machine whose route permissions are checked
         * @return whether fluid may be extracted through this exposure
         */
        private boolean allowsDrain(MachineFrameworkBlockEntity machine) {
            return isCurrent(machine) && ioRoutes.stream().anyMatch(route -> route.allowsDrain(machine));
        }
    }

    /** Counts the items held across all slots in an item handler.
     *
     * @param handler item handler whose contents are counted
     * @return total item count across its slots
     */
    @NotNull
    private static int countItems(IItemHandler handler) {
        int count = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            count += handler.getStackInSlot(i).getCount();
        }
        return count;
    }
}
