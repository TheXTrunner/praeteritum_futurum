package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.fluid.FluidContainerAdapters;
import com.thextrunner.praeteritum_futurum.api.fluid.IFluidTransferRecovery;
import com.thextrunner.praeteritum_futurum.api.module.IFluidHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.TankBankLayout;
import com.thextrunner.praeteritum_futurum.fluid.TankBankFluidHandler;
import com.thextrunner.praeteritum_futurum.inventory.SingleSlotItemHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.SoundAction;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Stores one fluid per Tank, groups adjacent same-fluid modules into banks, and routes compatible containers. */
public class TankModuleItem extends LogisticsModuleItem
        implements IFluidHandlerModule, IModuleInventoryAccess, IModuleTickHandler, IModuleAnalogOutput,
        IModuleObserverOutput {
    /** Fluid capacity of each individual Tank, in millibuckets. */
    public static final int CAPACITY = 8_960;
    private static final String TANK_DATA_KEY = "ExperienceTank";
    private static final String TRANSFER_RECOVERY_KEY = "FluidTransferRecovery";
    private static final int FLUID_WINDOW_SIZE = TankBankLayout.FLUID_WINDOW_SIZE;

    private record TankBankExposureSlot(int slot, int generation) {
    }

    private record TankBankExposureIdentity(List<TankBankExposureSlot> slots) {
    }

    /** Direction modes for linked container inventories around the Tank. */
    public enum SlotMode implements ProcessingMode {
        /** Leaves the adjacent inventory unused. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls fluid containers from the adjacent inventory for filling or draining. */
        INPUT("I", 0xFF3366CC, "Pull fluid containers from this inventory", Role.INPUT),
        /** Returns emptied or filled containers to the adjacent inventory. */
        OUTPUT("O", 0xFF33AA55, "Return emptied or filled containers to this inventory", Role.OUTPUT);

        private final String label;
        private final int color;
        private final String description;
        private final Role role;

        /** Stores the display and routing properties for a Tank direction mode.
         *
         * @param label short mode label
         * @param color packed ARGB display color
         * @param description user-facing mode description
         * @param role processing role used by link resolution
         */
        SlotMode(String label, int color, String description, Role role) {
            this.label = label;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the mode's compact panel label.
         * @return one-character label
         */
        @Override
        public String getLabelChar() {
            return label;
        }

        /** Returns the mode's panel color.
         * @return packed color value
         */
        @Override
        public int getColor() {
            return color;
        }

        /** Returns the user-facing description of this direction mode.
         * @return mode description
         */
        @Override
        public String getDescription() {
            return description;
        }

        /** Returns the processing role assigned to this direction mode.
         * @return input, output, or disabled role
         */
        @Override
        public Role getRole() {
            return role;
        }
    }

    /** Creates a Tank Module with the supplied item properties.
     *
     * @param properties item registration properties
     */
    public TankModuleItem(Item.Properties properties) {
        super(properties);
    }

    /** Reports the connected Tank bank's pooled comparator fullness.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @param moduleStack installed Tank Module stack
     * @return comparator signal from zero through fifteen
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (level == null || blockEntity == null || slotIndex < 0
                || slotIndex >= blockEntity.getModuleHandler().getSlots()) {
            return 0;
        }

        IFluidHandler bank = getTankBankHandler(level, blockEntity, slotIndex, moduleStack);
        if (bank == null || bank.getTanks() == 0) return 0;

        return getBankComparatorSignal(bank);
    }

    /** Encodes the bank's fluid identity and pooled comparator level for boundary Observers.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @param moduleStack installed Tank Module stack
     * @return stable signature for the bank's current fluid identity and fullness level
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        if (level == null || blockEntity == null || slotIndex < 0
                || slotIndex >= blockEntity.getModuleHandler().getSlots()) {
            return 0L;
        }

        IFluidHandler bank = getTankBankHandler(level, blockEntity, slotIndex, moduleStack);
        if (bank == null || bank.getTanks() == 0) return 0L;

        FluidStack fluid = bank.getFluidInTank(0);
        if (fluid.isEmpty()) return 0L;
        int comparatorLevel = getBankComparatorSignal(bank);
        int fluidIdentity = BuiltInRegistries.FLUID.getKey(fluid.getFluid()).hashCode();
        int componentIdentity = fluid.getComponents().hashCode();
        long identity = ((long) fluidIdentity << 32) | (componentIdentity & 0xFFFF_FFFFL);
        return 31L * identity + comparatorLevel;
    }

    /** Converts pooled fluid amount and capacity into a comparator signal.
     *
     * @param bank connected Tank bank handler
     * @return zero when empty or invalid, otherwise a fullness signal from one through fifteen
     */
    private static int getBankComparatorSignal(IFluidHandler bank) {
        FluidStack fluid = bank.getFluidInTank(0);
        int capacity = bank.getTankCapacity(0);
        if (fluid.isEmpty() || capacity <= 0) return 0;
        double fullness = Math.min(fluid.getAmount(), capacity) / (double) capacity;
        return Math.clamp((int) Math.floor(fullness * 14.0D) + 1, 0, 15);
    }

    /** Normalizes storage for the bank once per configured I/O transfer interval.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank modules
     * @param slotIndex module-grid slot containing this Tank
     * @param stack installed Tank Module stack
     */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
        List<Integer> bankSlots = getTankBankSlots(level, blockEntity, slotIndex);
        if (bankSlots.isEmpty() || slotIndex != bankSlots.stream().mapToInt(Integer::intValue).min().orElse(slotIndex)) {
            return;
        }
        compactTankBank(level, blockEntity, bankSlots);
    }

    /** Disables ordinary item transfer because this module moves fluids through container controls.
     *
     * @return {@link InteractionMode#NONE}
     */
    @Override
    public InteractionMode getInventoryInteractionMode() {
        return InteractionMode.NONE;
    }

    /** Declares that the center slot opens Tank container-transfer actions.
     *
     * @return always {@code true}
     */
    @Override
    public boolean usesCenterSlot() {
        return true;
    }

    /** Exposes no ordinary item inventory slots for the Tank module.
     *
     * @param blockEntity machine containing the module
     * @param moduleSlotIndex module-grid slot containing the Tank
     * @param inventorySlotIndex requested module inventory slot
     * @return zero because the Tank has no item inventory
     */
    @Override
    public int getInventorySlotLimit(MachineFrameworkBlockEntity blockEntity, int moduleSlotIndex,
                                     int inventorySlotIndex) {
        return 0;
    }

    /** Hides connected Tank slot contents while the default machine layout is shown.
     *
     * @param configuringSlotIndex module slot whose overlay is open
     * @param targetSlotIndex candidate slot to hide
     * @return whether the base module overlay covers that target
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.MACHINE_FRAMEWORK);
    }

    /** Hides connected Tank slot contents using a row-count grid layout.
     *
     * @param configuringSlotIndex module slot whose overlay is open
     * @param targetSlotIndex candidate slot to hide
     * @param gridRows machine grid row count
     * @return whether the base module overlay covers that target
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, int gridRows) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.forRows(gridRows));
    }

    /** Keeps the selected Tank slot visible while hiding other covered slots.
     *
     * @param configuringSlotIndex module slot whose overlay is open
     * @param targetSlotIndex candidate slot to hide
     * @param gridLayout machine tier grid layout
     * @return whether the target differs from the selected slot and is covered by the overlay
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, MachineGridLayout gridLayout) {
        return configuringSlotIndex != targetSlotIndex
                && super.shouldHideSlot(configuringSlotIndex, targetSlotIndex, gridLayout);
    }

    /** Tests whether the pointer is over the tank center, a direction control, or close control.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @return whether an interactive overlay element contains the pointer
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)
                || isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY)
                || isCloseButton(mouseX, mouseY, slotX, slotY);
    }

    /** Hides the stored fluid container item while the Tank's fluid overlay is shown.
     *
     * @param stack installed Tank Module stack
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this module
     * @return always {@code true}
     */
    @Override
    public boolean hidesSlotItemInMachineScreen(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                int slotIndex) {
        return true;
    }

    /** Allows removal only when the Tank is empty and has no queued transfer-recovery fluid.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Tank Module stack
     * @return whether the module can be picked up without discarding fluid
     */
    @Override
    public boolean mayPickupModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                   int slotIndex, ItemStack stack) {
        FluidTank tank = getTank(level, blockEntity, slotIndex, stack);
        return tank != null && tank.isEmpty() && !hasPendingTransferRecovery(stack);
    }

    /** Returns configured direction lines for the Tank overview.
     *
     * @param stack installed Tank Module stack
     * @return configured Inventory link summary
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Adds connected-bank fluid identity and amount to the machine overview.
     *
     * @param stack installed Tank Module stack
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @return configured direction lines followed by empty or stored-fluid status
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        List<Component> tooltip = new java.util.ArrayList<>(getConfiguredDirectionSummary(stack));
        IFluidHandler tank = blockEntity == null || blockEntity.getLevel() == null
                ? null : getTankBankHandler(blockEntity.getLevel(), blockEntity, slotIndex, stack);
        FluidStack fluid = tank == null || tank.getTanks() == 0 ? FluidStack.EMPTY : tank.getFluidInTank(0);
        int capacity = tank == null || tank.getTanks() == 0 ? CAPACITY : tank.getTankCapacity(0);
        if (fluid.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.praeteritum_futurum.tank.empty"));
            tooltip.add(Component.translatable("tooltip.praeteritum_futurum.tank.amount", 0, capacity));
            return tooltip;
        }

        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.tank.fluid",
                Component.translatable(fluid.getFluid().getFluidType().getDescriptionId())));
        tooltip.add(Component.translatable("tooltip.praeteritum_futurum.tank.amount",
                fluid.getAmount(), capacity));
        return tooltip;
    }

    /** Marks the Tank configured when its links or connected bank contain fluid.
     *
     * @param stack installed Tank Module stack
     * @param blockEntity machine containing the Tank, when available
     * @param slotIndex module-grid slot containing this Tank
     * @return whether the module has configured links or stored bank fluid
     */
    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        if (super.isMachineOverviewConfigured(stack, blockEntity, slotIndex)) return true;
        if (blockEntity == null || blockEntity.getLevel() == null) return false;
        IFluidHandler tank = getTankBankHandler(blockEntity.getLevel(), blockEntity, slotIndex, stack);
        return tank != null && tank.getTanks() > 0 && !tank.getFluidInTank(0).isEmpty();
    }

    /** Returns the Tank's disabled, input-container, and output-container link modes.
     *
     * @return supported direction modes
     */
    @Override
    public ProcessingMode[] getSupportedModes() {
        return SlotMode.values();
    }

    /** Lists adjacent Inventory Modules used for fluid-container routing.
     *
     * @return Inventory module type
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY);
    }

    /** Exposes the connected same-fluid bank through the module fluid capability.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @param stack installed Tank Module stack
     * @return connected bank handler, or {@code null} when the bank cannot be resolved
     */
    @Override
    public @Nullable IFluidHandler getFluidHandlerForModule(
            Level level,
            BlockPos pos,
            MachineFrameworkBlockEntity blockEntity,
            int slotIndex,
            ItemStack stack
    ) {
        return getTankBankHandler(level, blockEntity, slotIndex, stack);
    }

    /** Captures the connected Tank slots and their generations for capability validity checks.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @param stack installed Tank Module stack
     * @param side queried world side
     * @return bank membership identity, or {@code null} when no bank is available
     */
    @Override
    public @Nullable Object getFluidHandlerExposureIdentity(Level level, BlockPos pos,
                                                             MachineFrameworkBlockEntity blockEntity,
                                                             int slotIndex, ItemStack stack, Direction side) {
        List<Integer> bankSlots = getTankBankSlots(level, blockEntity, slotIndex);
        if (bankSlots.isEmpty()) return null;
        return new TankBankExposureIdentity(bankSlots.stream()
                .map(slot -> new TankBankExposureSlot(slot, blockEntity.getModuleFluidGeneration(slot)))
                .toList());
    }

    /** Validates that the queried Tank and every captured bank member still occupy their recorded slots.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine whose module grid is checked
     * @param slotIndex module-grid slot originally exposed
     * @param stack module stack originally exposed
     * @param side queried world side
     * @param exposureIdentity captured bank membership and generation data
     * @return whether the exposure still names the same installed Tank bank
     */
    @Override
    public boolean isFluidHandlerExposureValid(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex, ItemStack stack, Direction side,
                                               @Nullable Object exposureIdentity) {
        if (!(exposureIdentity instanceof TankBankExposureIdentity bankIdentity)
                || slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()
                || blockEntity.getModuleHandler().getStackInSlot(slotIndex) != stack) {
            return false;
        }
        for (TankBankExposureSlot bankSlot : bankIdentity.slots()) {
            int memberSlot = bankSlot.slot();
            if (memberSlot < 0 || memberSlot >= blockEntity.getModuleHandler().getSlots()
                    || blockEntity.getModuleFluidGeneration(memberSlot) != bankSlot.generation()
                    || !(blockEntity.getModuleHandler().getStackInSlot(memberSlot).getItem()
                    instanceof TankModuleItem)) {
                return false;
            }
        }
        return true;
    }

    /** Creates fallback storage callbacks bound to this Tank module's recovery data.
     *
     * @param level level providing registry access
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot that owns recovered fluid
     * @param stack installed Tank Module stack
     * @return recovery adapter for this Tank, or {@code null} when one cannot be provided
     */
    @Override
    public @Nullable IFluidTransferRecovery getFluidTransferRecoveryHandler(
            Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        return new IFluidTransferRecovery() {
            /** Checks whether the Tank recovery data can retain this complete fluid stack. */
            @Override
            public boolean canStore(FluidStack fluid) {
                return canStoreTransferRecovery(level, stack, fluid);
            }

            /** Persists the fluid in the owning module stack and marks its machine slot changed. */
            @Override
            public boolean store(FluidStack fluid) {
                return storeTransferRecovery(level, blockEntity, slotIndex, stack, fluid);
            }
        };
    }

    /** Creates the combined fluid handler for a connected same-fluid Tank bank.
     * The bank handler also applies adjacent fluid filters to fills.
     *
     * @param level world containing the machine
     * @param blockEntity machine containing the Tank Module
     * @param slotIndex Tank Module grid slot used as the bank entry point
     * @param moduleStack installed Tank Module stack
     * @return live bank handler, or {@code null} when the target is invalid or its tanks conflict
     */
    public static @Nullable IFluidHandler getTankBankHandler(Level level,
                                                               MachineFrameworkBlockEntity blockEntity,
                                                               int slotIndex, ItemStack moduleStack) {
        if (level == null || blockEntity == null || moduleStack.isEmpty()) return null;
        return getTankBankHandler(level, blockEntity, slotIndex, moduleStack,
                getTankBankSlots(level, blockEntity, slotIndex));
    }

    /** Builds a bank handler from an already-resolved set of member slots.
     *
     * @param level level containing the machine
     * @param blockEntity machine containing the Tank modules
     * @param slotIndex selected Tank slot used for per-module handler resolution
     * @param moduleStack selected Tank stack, which may be an override for the selected slot
     * @param bankSlots connected slots to include
     * @return filtered bank handler, or {@code null} when a member cannot be resolved
     */
    private static @Nullable IFluidHandler getTankBankHandler(Level level,
                                                               MachineFrameworkBlockEntity blockEntity,
                                                               int slotIndex, ItemStack moduleStack,
                                                               List<Integer> bankSlots) {
        if (level == null || blockEntity == null || moduleStack.isEmpty() || bankSlots.isEmpty()) return null;
        List<List<FluidTank>> tankRuns = getTankRuns(level, blockEntity, slotIndex, moduleStack, bankSlots);
        if (tankRuns == null || tankRuns.isEmpty()) return null;
        int[] filterSlots = bankSlots.stream().mapToInt(Integer::intValue).toArray();
        return new TankBankFluidHandler(tankRuns,
                fluid -> !FilterModuleItem.isFluidBlockedByFilters(blockEntity, fluid, filterSlots));
    }

    /** Resolves connected slots into horizontal rows of persistent FluidTank handlers.
     *
     * @param level level containing the machine
     * @param blockEntity machine containing the Tank modules
     * @param overrideSlot slot whose stack is supplied separately
     * @param overrideStack replacement stack for {@code overrideSlot}
     * @param bankSlots connected Tank module slots
     * @return tanks grouped by horizontal run, or {@code null} if any member is invalid
     */
    private static @Nullable List<List<FluidTank>> getTankRuns(Level level,
                                                                MachineFrameworkBlockEntity blockEntity,
                                                                int overrideSlot,
                                                                ItemStack overrideStack,
                                                                List<Integer> bankSlots) {
        List<List<FluidTank>> tankRuns = new ArrayList<>();
        for (List<Integer> horizontalRun : TankBankLayout.horizontalRuns(bankSlots, blockEntity.getGridLayout())) {
            List<FluidTank> runTanks = new ArrayList<>();
            for (int bankSlot : horizontalRun) {
                ItemStack bankStack = bankSlot == overrideSlot
                        ? overrideStack : blockEntity.getModuleHandler().getStackInSlot(bankSlot);
                FluidTank tank = getTank(level, blockEntity, bankSlot, bankStack);
                if (tank == null) return null;
                runTanks.add(tank);
            }
            if (!runTanks.isEmpty()) tankRuns.add(runTanks);
        }
        return tankRuns;
    }

    /** Rebalances connected same-fluid storage on the server when multiple Tanks are linked.
     *
     * @param level level containing the machine
     * @param blockEntity machine containing the Tank modules
     * @param bankSlots connected Tank module slots
     */
    private static void compactTankBank(Level level, MachineFrameworkBlockEntity blockEntity,
                                        List<Integer> bankSlots) {
        if (level.isClientSide || bankSlots.size() < 2) return;

        List<List<FluidTank>> tankRuns = getTankRuns(level, blockEntity, -1, ItemStack.EMPTY, bankSlots);
        if (tankRuns == null || tankRuns.isEmpty()) return;
        new TankBankFluidHandler(tankRuns, fluid -> true).normalizeStorage();
    }

    /** Returns the lowest grid slot in the Tank bank containing the supplied module.
     *
     * @param level world containing the machine
     * @param blockEntity machine containing the Tank Modules
     * @param slotIndex Tank Module grid slot
     * @return lowest connected Tank slot, or {@code slotIndex} when no bank resolves
     */
    public static int getTankBankIdentity(Level level, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return getTankBankSlots(level, blockEntity, slotIndex).stream()
                .min(Comparator.naturalOrder()).orElse(slotIndex);
    }

    /** Resolves sorted adjacent Tank slots that share the entry Tank's fluid identity.
     * A conflicting fluid bank remains accessible only from the queried slot.
     *
     * @param level world containing the machine
     * @param blockEntity machine containing the Tank Modules
     * @param slotIndex Tank Module grid slot used as the bank entry point
     * @return sorted connected bank slots, a singleton for a fluid conflict, or an empty list for invalid input
     */
    public static List<Integer> getTankBankSlots(Level level,
                                                  MachineFrameworkBlockEntity blockEntity,
                                                  int slotIndex) {
        if (level == null || blockEntity == null || slotIndex < 0
                || slotIndex >= blockEntity.getModuleHandler().getSlots()
                || !(blockEntity.getModuleHandler().getStackInSlot(slotIndex).getItem() instanceof TankModuleItem)) {
            return List.of();
        }

        Set<Integer> connectedSlots = new HashSet<>();
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        connectedSlots.add(slotIndex);
        pending.add(slotIndex);
        while (!pending.isEmpty()) {
            int currentSlot = pending.removeFirst();
            for (GridDirection direction : GridDirection.VALUES) {
                int adjacentSlot = direction.getAdjacentSlotIndex(currentSlot, blockEntity.getGridLayout());
                if (adjacentSlot < 0 || connectedSlots.contains(adjacentSlot)
                        || !(blockEntity.getModuleHandler().getStackInSlot(adjacentSlot).getItem()
                        instanceof TankModuleItem)) {
                    continue;
                }
                connectedSlots.add(adjacentSlot);
                pending.addLast(adjacentSlot);
            }
        }

        FluidStack bankFluid = FluidStack.EMPTY;
        for (int connectedSlot : connectedSlots) {
            ItemStack connectedStack = blockEntity.getModuleHandler().getStackInSlot(connectedSlot);
            FluidTank tank = getTank(level, blockEntity, connectedSlot, connectedStack);
            if (tank == null || tank.isEmpty()) continue;
            FluidStack stored = tank.getFluid();
            if (!bankFluid.isEmpty() && !FluidStack.isSameFluidSameComponents(bankFluid, stored)) {
                return List.of(slotIndex);
            }
            if (bankFluid.isEmpty()) bankFluid = stored.copy();
        }

        return connectedSlots.stream().sorted().toList();
    }

    /** Returns the live per-module Tank handler, creating or loading it when necessary.
     *
     * @param level world supplying registry access and side information
     * @param blockEntity machine that owns the Tank module slot
     * @param slotIndex Tank Module grid slot
     * @param moduleStack installed Tank Module stack
     * @return live Tank storage, or {@code null} when the target is invalid
     */
    public static @Nullable FluidTank getTank(Level level, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex, ItemStack moduleStack) {
        if (level == null || blockEntity == null || moduleStack.isEmpty()
                || !(moduleStack.getItem() instanceof TankModuleItem tankModule)) {
            return null;
        }
        FluidTank tank = (FluidTank) blockEntity.getOrCreateModuleFluidHandler(slotIndex, moduleStack,
                stack -> tankModule.createTank(level, blockEntity, slotIndex, stack));
        if (!level.isClientSide) {
            restorePendingTransferRecovery(level, blockEntity, slotIndex, moduleStack, tank);
        }
        return tank;
    }

    /** Checks whether a module stack can retain the complete fluid stack for transfer recovery.
     *
     * @param level world providing fluid registry access
     * @param moduleStack Tank Module stack that would own the recovery fluid
     * @param fluid complete fluid stack to retain
     * @return whether the existing recovery fluid is compatible and the combined amount fits
     */
    public static boolean canStoreTransferRecovery(Level level, ItemStack moduleStack, FluidStack fluid) {
        if (level == null || moduleStack.isEmpty() || fluid.isEmpty()) return false;
        CompoundTag recoveryTag = getCustomTag(moduleStack, TRANSFER_RECOVERY_KEY);
        if (recoveryTag.isEmpty()) return true;
        FluidStack existing = FluidStack.parseOptional(level.registryAccess(), recoveryTag.getCompound("Fluid"));
        return !existing.isEmpty() && FluidStack.isSameFluidSameComponents(existing, fluid)
                && (long) existing.getAmount() + fluid.getAmount() <= Integer.MAX_VALUE;
    }

    /** Stores fluid removed by an interrupted transfer in the owning Tank Module's recovery data.
     *
     * @param level server world providing fluid registry access
     * @param blockEntity machine containing the recovery Tank
     * @param moduleSlot Tank Module grid slot that owns the recovery data
     * @param moduleStack installed Tank Module stack
     * @param fluid complete fluid stack to preserve
     * @return whether the full stack was stored
     */
    public static boolean storeTransferRecovery(Level level, MachineFrameworkBlockEntity blockEntity,
                                                int moduleSlot, ItemStack moduleStack, FluidStack fluid) {
        if (level == null || blockEntity == null || level.isClientSide
                || !canStoreTransferRecovery(level, moduleStack, fluid)) return false;
        CompoundTag recoveryTag = getCustomTag(moduleStack, TRANSFER_RECOVERY_KEY);
        FluidStack existing = recoveryTag.isEmpty() ? FluidStack.EMPTY
                : FluidStack.parseOptional(level.registryAccess(), recoveryTag.getCompound("Fluid"));
        FluidStack combined = existing.isEmpty() ? fluid.copy()
                : existing.copyWithAmount(existing.getAmount() + fluid.getAmount());
        modifyCustomData(moduleStack, TRANSFER_RECOVERY_KEY,
                tag -> tag.put("Fluid", combined.saveOptional(level.registryAccess())));
        blockEntity.markModuleSlotChanged(moduleSlot);
        return true;
    }

    /** Checks whether the module stack contains fluid awaiting recovery into its Tank.
     *
     * @param moduleStack Tank Module stack to inspect
     * @return whether serialized transfer-recovery data is present
     */
    public static boolean hasPendingTransferRecovery(ItemStack moduleStack) {
        return !getCustomTag(moduleStack, TRANSFER_RECOVERY_KEY).isEmpty();
    }

    /** Moves compatible queued recovery fluid back into available Tank capacity and updates its remainder.
     *
     * @param level level providing registry access
     * @param blockEntity machine owning the Tank
     * @param moduleSlot Tank grid slot to mark changed
     * @param moduleStack installed Tank Module stack containing recovery data
     * @param tank persistent Tank handler receiving the recovered fluid
     */
    private static void restorePendingTransferRecovery(Level level, MachineFrameworkBlockEntity blockEntity,
                                                        int moduleSlot, ItemStack moduleStack, FluidTank tank) {
        CompoundTag recoveryTag = getCustomTag(moduleStack, TRANSFER_RECOVERY_KEY);
        if (recoveryTag.isEmpty()) return;
        FluidStack recovery = FluidStack.parseOptional(level.registryAccess(), recoveryTag.getCompound("Fluid"));
        if (recovery.isEmpty()) return;

        FluidStack stored = tank.getFluid();
        if (!stored.isEmpty() && !FluidStack.isSameFluidSameComponents(stored, recovery)) return;

        int room = Math.max(0, tank.getCapacity() - tank.getFluidAmount());
        int amount = Math.min(room, recovery.getAmount());
        if (amount <= 0) return;
        int inserted = tank.fill(recovery.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
        if (inserted <= 0) return;
        int remaining = recovery.getAmount() - inserted;
        modifyCustomData(moduleStack, TRANSFER_RECOVERY_KEY, tag -> {
            if (remaining <= 0) {
                tag.remove("Fluid");
            } else {
                tag.put("Fluid", recovery.copyWithAmount(remaining).saveOptional(level.registryAccess()));
            }
        });
        blockEntity.markModuleSlotChanged(moduleSlot);
    }

    /** Creates the per-module Tank wrapper that persists contents to the module stack.
     *
     * @param level level providing registry access
     * @param blockEntity machine owning the module slot
     * @param slotIndex module-grid slot containing this Tank
     * @param moduleStack installed Tank Module stack
     * @return persistent single-Tank storage
     */
    private FluidTank createTank(Level level, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack moduleStack) {
        return new StoredFluidTank(level, blockEntity, slotIndex, moduleStack);
    }

    /** Processes one compatible fluid-container transfer from adjacent input inventories per interval.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @param stack installed Tank Module stack
     */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                           int slotIndex, ItemStack stack) {
        int tickRate = Math.max(1, Config.getIoTransferTickRate());
        if (level.getGameTime() % tickRate != 0) return;

        IFluidHandler tank = getTankBankHandler(level, blockEntity, slotIndex, stack);
        if (tank == null) return;

        ModuleInventoryLinks.ResolvedIoSlots links = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack));
        if (links.inputs().isEmpty() || links.outputs().isEmpty()) return;

        for (int inputSlot : links.inputs()) {
            SingleSlotItemHandler input = new SingleSlotItemHandler(blockEntity.getInventoryHandler(), inputSlot);
            ItemStack inputStack = input.getStackInSlot(0);
            if (inputStack.isEmpty()
                    || FilterModuleItem.isItemBlockedByFilters(blockEntity, inputStack, slotIndex, inputSlot)) {
                continue;
            }
            if (processFluidContainer(blockEntity, slotIndex, tank, input, inputStack, links.outputs())) {
                return;
            }
        }
    }

    /** Transfers fluid between one input container and the connected Tank bank when a result can be routed.
     *
     * @param blockEntity machine containing the Tank and input slot
     * @param moduleSlot module-grid slot containing this Tank
     * @param tank connected Tank bank handler
     * @param input single-slot input handler
     * @param inputStack current source container stack
     * @param outputSlots candidate container-return slots
     * @return whether a fluid transfer committed
     */
    private boolean processFluidContainer(MachineFrameworkBlockEntity blockEntity, int moduleSlot,
                                          IFluidHandler tank, SingleSlotItemHandler input,
                                          ItemStack inputStack, List<Integer> outputSlots) {
        IFluidHandlerItem container = FluidContainerAdapters.getHandler(inputStack);
        if (container == null) return false;

        for (int tankIndex = 0; tankIndex < container.getTanks(); tankIndex++) {
            FluidStack contained = container.getFluidInTank(tankIndex);
            if (contained.isEmpty()) continue;

            int accepted = tank.fill(contained, IFluidHandler.FluidAction.SIMULATE);
            if (accepted <= 0) continue;
            FluidStack moved = container.drain(contained.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
            if (moved.getAmount() != accepted) continue;

            ItemStack result = container.getContainer();
            OutputTarget output = result.isEmpty() ? null
                    : findOutputTarget(blockEntity, moduleSlot, result, outputSlots);
            if (!result.isEmpty() && output == null) return false;
            return commitTransfer(blockEntity, tank, input, output, moved, result, true);
        }

        FluidStack tankFluid = tank.getFluidInTank(0);
        if (tankFluid.isEmpty()) return false;
        int accepted = container.fill(tankFluid, IFluidHandler.FluidAction.SIMULATE);
        if (accepted <= 0) return false;

        int filled = container.fill(tankFluid.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
        if (filled <= 0) return false;
        ItemStack result = container.getContainer();
        OutputTarget output = result.isEmpty() ? null
                : findOutputTarget(blockEntity, moduleSlot, result, outputSlots);
        if (!result.isEmpty() && output == null) return false;

        FluidStack drained = tank.drain(tankFluid.copyWithAmount(filled), IFluidHandler.FluidAction.SIMULATE);
        if (drained.getAmount() != filled) return false;
        return commitTransfer(blockEntity, tank, input, output, drained, result, false);
    }

    /** Transfers one container through the connected Tank bank without routing its result to a menu slot.
     *
     * @param blockEntity machine containing the Tank Module
     * @param moduleSlot Tank Module grid slot
     * @param inputStack single input container stack
     * @return returned container after a successful transfer, or empty when no transfer occurs
     */
    public Optional<ManualContainerResult> transferManualContainer(MachineFrameworkBlockEntity blockEntity,
                                                                    int moduleSlot, ItemStack inputStack) {
        List<ManualContainerResult> results = transferManualContainers(
                blockEntity, moduleSlot, inputStack.copyWithCount(1));
        return results.isEmpty() ? Optional.empty() : Optional.of(results.getFirst());
    }

    /** Processes held containers in order until one fails, returning each successful result.
     *
     * @param blockEntity machine containing the Tank Module
     * @param moduleSlot Tank Module grid slot
     * @param inputStack containers offered for transfer
     * @return result for each successfully transferred container, in processing order
     */
    public List<ManualContainerResult> transferManualContainers(MachineFrameworkBlockEntity blockEntity,
                                                                 int moduleSlot, ItemStack inputStack) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide || moduleSlot < 0
                || moduleSlot >= blockEntity.getModuleHandler().getSlots() || inputStack.isEmpty()) {
            return List.of();
        }
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        IFluidHandler tank = getTankBankHandler(level, blockEntity, moduleSlot, moduleStack);
        if (tank == null || tank.getTanks() == 0) return List.of();

        SoundEvent transferSound = getManualTransferSound(inputStack, tank.getFluidInTank(0));
        List<ManualContainerResult> results = new ArrayList<>();
        for (int containerIndex = 0; containerIndex < inputStack.getCount(); containerIndex++) {
            Optional<ItemStack> result = processManualContainer(tank, inputStack.copyWithCount(1));
            if (result.isEmpty()) break;
            results.add(new ManualContainerResult(result.get()));
        }
        if (!results.isEmpty()) {
            blockEntity.setChanged();
            if (transferSound != null) {
                playManualTransferSound(level, blockEntity.getBlockPos(), transferSound);
            }
        }
        return results;
    }

    /** Discards all stored fluid from the connected Tank bank when called on the server.
     *
     * @param blockEntity machine containing the Tank Module
     * @param moduleSlot Tank Module grid slot
     * @return whether stored fluid was fully drained and discarded
     */
    public boolean discardStoredFluid(MachineFrameworkBlockEntity blockEntity, int moduleSlot) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide || moduleSlot < 0
                || moduleSlot >= blockEntity.getModuleHandler().getSlots()) return false;
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        IFluidHandler tank = getTankBankHandler(level, blockEntity, moduleSlot, moduleStack);
        if (tank == null || tank.getTanks() == 0) return false;

        FluidStack stored = tank.getFluidInTank(0).copy();
        if (stored.isEmpty()) return false;
        FluidStack discarded = tank.drain(stored, IFluidHandler.FluidAction.EXECUTE);
        if (discarded.getAmount() != stored.getAmount()) {
            if (!discarded.isEmpty()) tank.fill(discarded, IFluidHandler.FluidAction.EXECUTE);
            return false;
        }
        blockEntity.setChanged();
        playManualTransferSound(level, blockEntity.getBlockPos(), getFluidContainerSound(stored, true));
        return true;
    }

    /** Selects a feedback sound from the held container and fluid being transferred.
     *
     * @param inputStack input container stack
     * @param storedFluid fluid currently stored by the Tank bank
     * @return matching bucket/bottle/XP sound, or {@code null} when no sound applies
     */
    public static SoundEvent getManualTransferSound(ItemStack inputStack, FluidStack storedFluid) {
        if (inputStack.is(Items.EXPERIENCE_BOTTLE)) return SoundEvents.EXPERIENCE_ORB_PICKUP;
        if (inputStack.is(Items.POTION) && !FluidContainerAdapters.getFirstFluid(inputStack).isEmpty()) {
            return SoundEvents.BOTTLE_EMPTY;
        }
        if (inputStack.is(Items.GLASS_BOTTLE)) {
            if (storedFluid.is(Tags.Fluids.EXPERIENCE)) return SoundEvents.EXPERIENCE_ORB_PICKUP;
            if (storedFluid.is(Fluids.WATER)) return SoundEvents.BOTTLE_FILL;
        }

        FluidStack containerFluid = FluidContainerAdapters.getFirstFluid(inputStack);
        if (!containerFluid.isEmpty()) return getFluidContainerSound(containerFluid, true);
        if (!storedFluid.isEmpty()) return getFluidContainerSound(storedFluid, false);
        return null;
    }

    /** Calculates randomized pitch for XP pickup feedback and the fixed pitch for other transfer sounds.
     *
     * @param soundEvent sound being played
     * @param randomValue random sample used for XP-orb pitch variation
     * @return resulting sound pitch
     */
    public static float getManualTransferPitch(SoundEvent soundEvent, float randomValue) {
        return soundEvent == SoundEvents.EXPERIENCE_ORB_PICKUP ? 0.8F + randomValue * 0.4F : 1.0F;
    }

    /** Plays randomized XP-orb pickup feedback at the supplied position.
     *
     * @param level world where the transfer occurred
     * @param pos transfer sound position
     */
    public static void playExperienceTransferSound(Level level, BlockPos pos) {
        playManualTransferSound(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP);
    }

    /** Plays a transfer sound with randomized pitch only for XP pickup feedback.
     *
     * @param level level where the transfer occurred
     * @param pos sound position
     * @param soundEvent sound to play
     */
    private static void playManualTransferSound(Level level, BlockPos pos, SoundEvent soundEvent) {
        float pitch = soundEvent == SoundEvents.EXPERIENCE_ORB_PICKUP
                ? getManualTransferPitch(soundEvent, level.random.nextFloat())
                : 1.0F;
        ModuleSoundHelper.play(level, pos, soundEvent, SoundSource.BLOCKS, 1.0F, pitch);
    }

    /** Selects a fluid-type sound for emptying or filling a compatible container.
     *
     * @param fluid transferred fluid
     * @param containerIsEmptied whether fluid leaves the container
     * @return fluid-specific sound when available, otherwise the bucket fallback
     */
    private static SoundEvent getFluidContainerSound(FluidStack fluid, boolean containerIsEmptied) {
        if (fluid.is(Tags.Fluids.EXPERIENCE)) return SoundEvents.EXPERIENCE_ORB_PICKUP;

        SoundAction action = containerIsEmptied ? SoundActions.BUCKET_EMPTY : SoundActions.BUCKET_FILL;
        SoundEvent fluidSound = fluid.getFluidType().getSound(fluid, action);
        if (fluidSound != null) return fluidSound;

        boolean lava = fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA);
        if (containerIsEmptied) {
            return lava ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY;
        }
        return lava ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL;
    }

    /** Transfers fluid between a single cursor container and the connected bank, restoring partial failures.
     *
     * @param tank connected Tank bank handler
     * @param inputStack one container stack to process
     * @return resulting container after a committed transfer, or empty when no safe transfer is possible
     */
    private Optional<ItemStack> processManualContainer(IFluidHandler tank, ItemStack inputStack) {
        IFluidHandlerItem container = FluidContainerAdapters.getHandler(inputStack);
        if (container == null) return Optional.empty();

        for (int tankIndex = 0; tankIndex < container.getTanks(); tankIndex++) {
            FluidStack contained = container.getFluidInTank(tankIndex);
            if (contained.isEmpty()) continue;

            int accepted = tank.fill(contained, IFluidHandler.FluidAction.SIMULATE);
            if (accepted <= 0) continue;
            FluidStack moved = container.drain(contained.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
            if (moved.getAmount() != accepted) continue;
            int inserted = tank.fill(moved, IFluidHandler.FluidAction.EXECUTE);
            if (inserted != moved.getAmount()) {
                if (inserted > 0) tank.drain(moved.copyWithAmount(inserted), IFluidHandler.FluidAction.EXECUTE);
                return Optional.empty();
            }
            return Optional.of(container.getContainer());
        }

        FluidStack tankFluid = tank.getFluidInTank(0);
        if (tankFluid.isEmpty()) return Optional.empty();
        int accepted = container.fill(tankFluid, IFluidHandler.FluidAction.SIMULATE);
        if (accepted <= 0) return Optional.empty();

        int filled = container.fill(tankFluid.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
        if (filled != accepted) return Optional.empty();
        FluidStack drained = tank.drain(tankFluid.copyWithAmount(filled), IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != filled) {
            if (!drained.isEmpty()) tank.fill(drained, IFluidHandler.FluidAction.EXECUTE);
            return Optional.empty();
        }

        return Optional.of(container.getContainer());
    }


    /** Finds the first unfiltered output slot that can accept the complete returned container.
     *
     * @param blockEntity machine containing the Tank and inventories
     * @param moduleSlot module-grid slot containing the Tank
     * @param result container stack to route
     * @param outputSlots candidate output inventory slots
     * @return destination slot and handler, or {@code null} when no output can accept the stack
     */
    private OutputTarget findOutputTarget(MachineFrameworkBlockEntity blockEntity, int moduleSlot,
                                          ItemStack result, List<Integer> outputSlots) {
        if (result.isEmpty()) return null;
        for (int outputSlot : outputSlots) {
            if (FilterModuleItem.isItemBlockedByFilters(blockEntity, result, moduleSlot, outputSlot)) continue;
            SingleSlotItemHandler output = new SingleSlotItemHandler(blockEntity.getInventoryHandler(), outputSlot);
            if (output.insertItem(0, result.copy(), true).isEmpty()) {
                return new OutputTarget(outputSlot, output);
            }
        }
        return null;
    }

    /** Commits fluid, returned-container output, and input consumption as one guarded operation.
     *
     * @param blockEntity machine whose inventory state changes
     * @param tank connected Tank bank handler
     * @param input input container handler
     * @param output reserved return-container destination, or {@code null} when no result is produced
     * @param fluid amount and identity moved by the transaction
     * @param result returned container stack
     * @param fillTank whether fluid moves into the Tank rather than out of it
     * @return whether all transaction steps committed
     */
    private boolean commitTransfer(MachineFrameworkBlockEntity blockEntity, IFluidHandler tank,
                                   SingleSlotItemHandler input, OutputTarget output,
                                   FluidStack fluid, ItemStack result, boolean fillTank) {
        int moved = fillTank
                ? tank.fill(fluid, IFluidHandler.FluidAction.EXECUTE)
                : tank.drain(fluid, IFluidHandler.FluidAction.EXECUTE).getAmount();
        if (moved != fluid.getAmount()) {
            if (fillTank && moved > 0) tank.drain(fluid.copyWithAmount(moved), IFluidHandler.FluidAction.EXECUTE);
            return false;
        }

        if (!result.isEmpty()) {
            ItemStack remainder = output.handler().insertItem(0, result.copy(), false);
            if (!remainder.isEmpty()) {
                rollbackFluid(tank, fluid, fillTank);
                return false;
            }
        }

        ItemStack extracted = input.extractItem(0, 1, false);
        if (extracted.isEmpty()) {
            if (output != null) output.handler().extractItem(0, result.getCount(), false);
            rollbackFluid(tank, fluid, fillTank);
            return false;
        }
        blockEntity.setChanged();
        return true;
    }

    /** Reverses the Tank-side fluid operation after a later container step fails.
     *
     * @param tank connected Tank bank handler
     * @param fluid fluid stack to reverse
     * @param filledTank whether the failed transaction had filled the Tank
     */
    private void rollbackFluid(IFluidHandler tank, FluidStack fluid, boolean filledTank) {
        if (filledTank) {
            tank.drain(fluid, IFluidHandler.FluidAction.EXECUTE);
        } else {
            tank.fill(fluid, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** Draws the connected bank's fluid fill and the Tank slot overlay texture.
     *
     * @param graphics machine configuration graphics
     * @param slot module-grid slot view
     * @param stack installed Tank Module stack
     * @param blockEntity machine containing the Tank
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        int slotIndex = getOverlaySlotIndex();
        if (blockEntity.getLevel() != null && slotIndex >= 0) {
            List<Integer> bankSlots = getTankBankSlots(blockEntity.getLevel(), blockEntity, slotIndex);
            IFluidHandler bank = getTankBankHandler(blockEntity.getLevel(), blockEntity, slotIndex, stack, bankSlots);
            if (bank != null && bank.getTanks() > 0) {
                FluidStack fluid = bank.getFluidInTank(0);
                int fluidHeight = getBankSlotFillHeight(fluid.getAmount(), slotIndex, bankSlots,
                        blockEntity.getGridLayout());
                if (fluidHeight > 0) {
                    int fluidY = slot.y + FLUID_WINDOW_SIZE - fluidHeight;
                    IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
                    ResourceLocation stillTexture = extensions.getStillTexture(fluid);
                    if (stillTexture != null) {
                        TextureAtlasSprite sprite = Minecraft.getInstance()
                                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(stillTexture);
                        int tint = extensions.getTintColor(fluid);
                        graphics.setColor(((tint >> 16) & 0xFF) / 255.0F,
                                ((tint >> 8) & 0xFF) / 255.0F,
                                (tint & 0xFF) / 255.0F,
                                ((tint >> 24) & 0xFF) / 255.0F);
                        try {
                            int spriteWidth = sprite.contents().width();
                            int spriteHeight = sprite.contents().height();
                            int textureWidth = Math.round(spriteWidth / (sprite.getU1() - sprite.getU0()));
                            int textureHeight = Math.round(spriteHeight / (sprite.getV1() - sprite.getV0()));
                            int textureVOffset = Math.round(spriteHeight
                                    * (FLUID_WINDOW_SIZE - fluidHeight) / (float) FLUID_WINDOW_SIZE);
                            graphics.blit(sprite.atlasLocation(), slot.x, fluidY, FLUID_WINDOW_SIZE, fluidHeight,
                                    sprite.getX(), sprite.getY() + textureVOffset, spriteWidth,
                                    spriteHeight - textureVOffset, textureWidth, textureHeight);
                        } finally {
                            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                        }
                    }
                }
            }
        }
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(
                        PraeteritumFuturumMod.MODID, "textures/gui/container/tank_module_overlay.png"),
                slot.x, slot.y, 0.0f, 0.0f, 16, 16, 16, 16
        );
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Adds the Tank's fluid-control marker after shared overlay controls are drawn.
     *
     * @param graphics machine configuration graphics
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Tank Module stack
     * @param blockEntity machine containing the Tank
     * @param font GUI font
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        super.renderCustomOverlay(graphics, slotX, slotY, stack, blockEntity, font);
        graphics.drawCenteredString(font, "F", slotX + 8, slotY + 4, 0xFFFFFFFF);
    }

    /** Describes the Tank's manual container-transfer and bank-discard controls when hovered.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Tank Module stack
     * @param blockEntity machine containing the Tank
     * @param slotIndex module-grid slot containing this Tank
     * @return Tank interaction hints or the inherited overlay tooltip
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.tank.container")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.tank.container_hint")
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("tooltip.praeteritum_futurum.tank.siphon_hint")
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("tooltip.praeteritum_futurum.tank.discard_hint")
                            .withStyle(ChatFormatting.RED)
            );
        }
        return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
    }

    /** Converts amount stored in one Tank to its overlay fill height.
     *
     * @param fluidAmount stored amount in millibuckets
     * @return fill height in pixels within the fluid window
     */
    public static int getFluidFillHeight(int fluidAmount) {
        return getFluidFillHeight(fluidAmount, CAPACITY);
    }

    /** Converts a fluid amount to a clamped overlay height using an explicit capacity.
     *
     * @param fluidAmount stored amount in millibuckets
     * @param capacity Tank capacity in millibuckets
     * @return fill height from zero through the fluid-window height
     */
    public static int getFluidFillHeight(int fluidAmount, int capacity) {
        return TankBankLayout.getFluidFillHeight(fluidAmount, capacity);
    }

    /** Calculates a member Tank's visible fill height within a bank using the standard grid layout.
     *
     * @param fluidAmount total fluid amount in the bank
     * @param slotIndex Tank module grid slot whose displayed level is requested
     * @param bankSlots connected Tank module slots
     * @return fill height for the requested member, or zero when it is not in the bank
     */
    public static int getBankSlotFillHeight(int fluidAmount, int slotIndex, List<Integer> bankSlots) {
        return getBankSlotFillHeight(fluidAmount, slotIndex, bankSlots, MachineGridLayout.MACHINE_FRAMEWORK);
    }

    /** Calculates a member Tank's visible fill height within a bank and machine grid layout.
     *
     * @param fluidAmount total fluid amount in the bank
     * @param slotIndex Tank module grid slot whose displayed level is requested
     * @param bankSlots connected Tank module slots
     * @param gridLayout machine tier layout used to group horizontal runs
     * @return fill height for the requested member, or zero when it is not in the bank
     */
    public static int getBankSlotFillHeight(int fluidAmount, int slotIndex, List<Integer> bankSlots,
                                            MachineGridLayout gridLayout) {
        return TankBankLayout.getBankSlotFillHeight(fluidAmount, slotIndex, bankSlots, gridLayout, CAPACITY);
    }

    /** Converts a stored amount into the vertical texture offset for the fluid overlay.
     *
     * @param fluidAmount stored amount in millibuckets
     * @return texture offset within the fluid sprite
     */
    public static int getFluidTextureVOffset(int fluidAmount) {
        return TankBankLayout.getFluidTextureVOffset(fluidAmount, CAPACITY);
    }

    /** Converts an amount and capacity into a vertical texture offset for the fluid overlay.
     *
     * @param fluidAmount stored amount in millibuckets
     * @param capacity Tank capacity in millibuckets
     * @return texture offset within the fluid sprite
     */
    public static int getFluidTextureVOffset(int fluidAmount, int capacity) {
        return TankBankLayout.getFluidTextureVOffset(fluidAmount, capacity);
    }

    /** Includes stored fluid and pending recovery fluid when checking for a configured-item marker.
     *
     * @param stack installed Tank Module stack
     * @param context item tooltip context
     * @return whether base links, Tank contents, or queued recovery data are configured
     */
    @Override
    protected boolean hasItemTooltipConfiguration(ItemStack stack, Item.TooltipContext context) {
        return super.hasItemTooltipConfiguration(stack, context)
                || !getCustomTag(stack, TANK_DATA_KEY).isEmpty()
                || hasPendingTransferRecovery(stack);
    }

    private record OutputTarget(int slot, SingleSlotItemHandler handler) {
    }

    /** Result of one successful manual container transfer.
     *
     * @param returnedContainer container returned after filling or draining
     */
    public record ManualContainerResult(ItemStack returnedContainer) {
    }

    private static final class StoredFluidTank extends FluidTank {
        private final Level level;
        private final MachineFrameworkBlockEntity blockEntity;
        private final int moduleSlot;
        private final ItemStack moduleStack;
        private boolean loading;

        /** Loads one Tank's saved fluid and binds later changes to its owning module slot.
         *
         * @param level level providing registry access
         * @param blockEntity machine owning this Tank
         * @param moduleSlot grid slot whose stack stores this Tank's contents
         * @param moduleStack installed Tank Module stack
         */
        private StoredFluidTank(Level level, MachineFrameworkBlockEntity blockEntity,
                                int moduleSlot, ItemStack moduleStack) {
            super(CAPACITY);
            this.level = level;
            this.blockEntity = blockEntity;
            this.moduleSlot = moduleSlot;
            this.moduleStack = moduleStack;
            this.loading = true;
            CompoundTag savedTank = getCustomTag(moduleStack, TANK_DATA_KEY);
            if (!savedTank.isEmpty()) readFromNBT(level.registryAccess(), savedTank);
            this.loading = false;
        }

        /** Persists fluid changes to the module stack unless the tank is still loading its saved state. */
        @Override
        protected void onContentsChanged() {
            if (loading) return;
            CompoundTag saved = writeToNBT(level.registryAccess(), new CompoundTag());
            modifyCustomData(moduleStack, TANK_DATA_KEY, tag -> {
                for (String key : new ArrayList<>(tag.getAllKeys())) tag.remove(key);
                for (String key : saved.getAllKeys()) {
                    tag.put(key, saved.get(key).copy());
                }
            });
            blockEntity.markModuleSlotChanged(moduleSlot);
        }
    }
}