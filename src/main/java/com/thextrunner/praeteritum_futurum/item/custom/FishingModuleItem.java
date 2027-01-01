package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IFluidHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.entity.FishingVisualBobberEntity;
import com.thextrunner.praeteritum_futurum.entity.ModEntities;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.fishing.FishingRodTankRepair;
import com.thextrunner.praeteritum_futurum.fishing.FishingLootEngine;
import com.thextrunner.praeteritum_futurum.inventory.FilteredSingleSlotItemHandler;
import com.thextrunner.praeteritum_futurum.module.links.ModuleFluidLinks;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Produces vanilla fishing loot from nearby open water and routes it into linked inventories. */
public class FishingModuleItem extends LogisticsModuleItem
        implements IModuleAnalogOutput, IModuleObserverOutput, IModuleRedstoneControl {
    /** Number of persisted queue slots used for catches awaiting output routing. */
    public static final int OUTPUT_BUFFER_SIZE = 9;
    private static final String MODE_KEY = "FishingModes";
    private static final String ROD_KEY = "FishingRod";
    private static final String OUTPUT_BUFFER_KEY = "FishingOutputBuffer";
    private static final int MIN_CATCH_TICKS = 100;
    private static final int MAX_CATCH_TICKS = 600;
    private static final int WATER_RETRY_TICKS = 20;
    private static final int WATER_TARGET_REFRESH_TICKS = 100;

    /** Assigns an input, Tank XP input, output, or disabled role to an adjacent link. */
    public enum SlotMode implements ProcessingMode {
        /** Ignore the adjacent module. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pull fishing rods from the adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull fishing rods from this inventory", Role.INPUT),
        /** Draw experience from the adjacent Tank to repair a Mending rod. */
        TANK_INPUT("I", 0xFF3366CC, "Use XP from this Tank to repair a Mending fishing rod", Role.INPUT),
        /** Send catches to an inventory or route experience to a Tank. */
        OUTPUT("O", 0xFFCC3333, "Send catches to this inventory or XP to a linked Tank", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Defines one Fishing link role and its panel presentation.
         *
         * @param labelChar compact mode label
         * @param color packed color used by the panel
         * @param description user-facing mode description
         * @param role processing role assigned to the link
         */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the mode's compact panel label.
         * @return one-character label
         */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the mode's panel color.
         * @return packed color value
         */
        @Override public int getColor() { return color; }
        /** Returns the mode's user-facing description.
         * @return mode description
         */
        @Override public String getDescription() { return description; }
        /** Returns the processing role assigned to this mode.
         * @return input, output, or disabled role
         */
        @Override public Role getRole() { return role; }
    }

    private static final class FishingRuntime {
        private int cooldown;
        private int biteTicks;
        private int waterTargetRefreshTicks;
        private FishingVisualBobberEntity visualBobber;
        private @Nullable BlockPos waterTarget;
    }

    /** Creates the Fishing Module item.
     *
     * @param properties item properties supplied by registration
     */
    public FishingModuleItem(Properties properties) {
        super(properties);
    }

    /** Lists Inventory and Tank modules used for rods, catches, or Tank experience.
     *
     * @return allowed adjacent module types
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.TANK);
    }

    /** Allows one Tank output link for catch experience.
     *
     * @return maximum Tank output count
     */
    @Override
    public int getMaxTankOutputs() {
        return 1;
    }

    /** Allows one Tank input link for Mending-rod repair experience.
     *
     * @return maximum Tank input count
     */
    @Override
    public int getMaxTankInputs() {
        return 1;
    }

    /** Restricts Tank links to XP-input and catch-XP-output modes.
     *
     * @param mode proposed processing mode
     * @param type adjacent module type
     * @return whether the mode is valid for this adjacent module type
     */
    @Override
    protected boolean isModeAllowedForAdjacentModuleType(ProcessingMode mode, AdjacentModuleType type) {
        if (type == AdjacentModuleType.TANK) {
            return mode == SlotMode.TANK_INPUT || mode == SlotMode.OUTPUT;
        }
        return super.isModeAllowedForAdjacentModuleType(mode, type);
    }

    /** Returns the saved key used for the Fishing module's directional link modes.
     *
     * @return mode configuration key
     */
    @Override
    public String getModuleConfigKey() {
        return MODE_KEY;
    }

    /** Allows one adjacent inventory input for a fishing rod.
     *
     * @return maximum Inventory input count
     */
    @Override
    public int getMaxInputs() {
        return 1;
    }

    /** Allows up to two adjacent Inventory output links for catch routing.
     *
     * @return maximum Inventory output count
     */
    @Override
    public int getMaxOutputs() {
        return 2;
    }

    /** Returns all Fishing link modes, including Tank-specific XP routes.
     *
     * @return disabled, input, Tank input, and output modes
     */
    @Override
    public ProcessingMode[] getSupportedModes() {
        return SlotMode.values();
    }

    /** Restricts rod access to the Fishing module's inline overlay.
     *
     * @return inline-only interaction mode
     */
    @Override
    public IModuleInventoryAccess.InteractionMode getInventoryInteractionMode() {
        return IModuleInventoryAccess.InteractionMode.INLINE_ONLY;
    }

    /** Declares that the center slot opens the rod configuration overlay.
     *
     * @return always {@code true}
     */
    @Override
    public boolean usesCenterSlot() {
        return true;
    }

    /** Hides other grid slots covered by the Fishing overlay using the default tier layout.
     *
     * @param configuringSlotIndex module slot whose overlay is open
     * @param targetSlotIndex candidate slot to hide
     * @return whether the base overlay covers the target slot
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.MACHINE_FRAMEWORK);
    }

    /** Hides covered slots using a machine grid specified by row count.
     *
     * @param configuringSlotIndex module slot whose overlay is open
     * @param targetSlotIndex candidate slot to hide
     * @param gridRows machine grid row count
     * @return whether the base overlay covers the target slot
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, int gridRows) {
        return shouldHideSlot(configuringSlotIndex, targetSlotIndex, MachineGridLayout.forRows(gridRows));
    }

    /** Keeps the selected module visible while hiding other covered slots in the given layout.
     *
     * @param configuringSlotIndex module slot whose overlay is open
     * @param targetSlotIndex candidate slot to hide
     * @param gridLayout machine tier grid layout
     * @return whether the target differs from the selected slot and is covered
     */
    @Override
    public boolean shouldHideSlot(int configuringSlotIndex, int targetSlotIndex, MachineGridLayout gridLayout) {
        return configuringSlotIndex != targetSlotIndex
                && super.shouldHideSlot(configuringSlotIndex, targetSlotIndex, gridLayout);
    }

    /** Tests whether the pointer is over a direction control or the close button.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @return whether the pointer is over an interactive overlay control
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY)
                || isCloseButton(mouseX, mouseY, slotX, slotY);
    }

    /** Expands overlay hit testing by one pixel to keep its tooltip reachable at edges.
     *
     * @param mouseX pointer x coordinate
     * @param mouseY pointer y coordinate
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @return whether the pointer or a neighboring pixel falls inside the overlay
     */
    @Override
    public boolean isPointInOverlayForTooltip(double mouseX, double mouseY, int slotX, int slotY) {
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetY = -1; offsetY <= 1; offsetY++) {
                if (isPointInOverlay(mouseX + offsetX, mouseY + offsetY, slotX, slotY)) return true;
            }
        }
        return false;
    }

    /** Accepts fishing rods as the module's single operational inventory item.
     *
     * @param stack candidate item stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the stack is a fishing rod
     */
    @Override
    public boolean isItemValidForInventorySlot(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        return stack.is(Items.FISHING_ROD);
    }

    /** Limits the operational slot to one fishing rod and exposes no other item slots.
     *
     * @param blockEntity machine containing the module
     * @param moduleSlotIndex module-grid slot containing the Fishing Module
     * @param inventorySlotIndex requested machine inventory slot
     * @return one for the module's paired inventory slot, otherwise zero
     */
    @Override
    public int getInventorySlotLimit(MachineFrameworkBlockEntity blockEntity, int moduleSlotIndex,
                                     int inventorySlotIndex) {
        return moduleSlotIndex == inventorySlotIndex ? 1 : 0;
    }

    /** Exposes a filtered single-slot view of the paired rod inventory slot.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Fishing Module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Fishing Module stack
     * @param side queried world side
     * @return filtered rod-slot handler
     */
    @Override
    public @Nullable IItemHandlerModifiable getItemHandlerForSide(
            Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex,
            ItemStack stack, Direction side) {
        return new FilteredSingleSlotItemHandler(blockEntity.getInventoryHandler(), slotIndex,
                candidate -> isItemValidForInventorySlot(candidate, blockEntity, slotIndex));
    }

    /** Returns the static Fishing Module summary for the machine overview.
     *
     * @param stack installed Fishing Module stack
     * @return summary line describing the module's automated fishing behavior
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return List.of(Component.translatable("tooltip.praeteritum_futurum.fishing_module.summary"));
    }

    /** Adds whether the synchronized target water currently satisfies the open-water check.
     *
     * @param stack installed Fishing Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this Fishing Module
     * @return summary and open-water status, or a no-target status when no bobber is active
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        Component targetStatus = Component.translatable(
                "tooltip.praeteritum_futurum.module_status.fishing_target_none").withStyle(ChatFormatting.GRAY);
        Level level = blockEntity == null ? null : blockEntity.getLevel();
        if (level != null) {
            BlockPos machinePos = blockEntity.getBlockPos();
            FishingVisualBobberEntity bobber = level
                    .getEntitiesOfClass(FishingVisualBobberEntity.class,
                            new AABB(machinePos).inflate(FishingLootEngine.TARGET_RANGE, 2,
                                    FishingLootEngine.TARGET_RANGE))
                    .stream()
                    .filter(candidate -> candidate.getMachinePos().equals(machinePos)
                            && candidate.getModuleSlot() == slotIndex)
                    .findFirst()
                    .orElse(null);
            if (bobber != null) {
                boolean openWater = FishingLootEngine.isOpenWater(level, bobber.getWaterTarget());
                targetStatus = Component.translatable(openWater
                                ? "tooltip.praeteritum_futurum.module_status.fishing_open_water"
                                : "tooltip.praeteritum_futurum.module_status.fishing_not_open_water")
                        .withStyle(openWater ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
            }
        }
        return List.of(getMachineOverviewTooltip(stack).getFirst(), targetStatus);
    }

    /** Draws the Fishing rod overlay texture before shared module indicators.
     *
     * @param graphics machine configuration graphics
     * @param slot module-grid slot view
     * @param stack installed Fishing Module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/fishing_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Renders the fishing rod currently installed in the module's paired inventory slot.
     *
     * @param graphics machine configuration graphics
     * @param slotX module slot x coordinate
     * @param slotY module slot y coordinate
     * @param stack installed Fishing Module stack
     * @param blockEntity machine containing the module
     * @param font GUI font
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        super.renderCustomOverlay(graphics, slotX, slotY, stack, blockEntity, font);

        int slotIndex = getOverlaySlotIndex();
        if (slotIndex < 0 || slotIndex >= blockEntity.getInventoryHandler().getSlots()) return;

        ItemStack rod = blockEntity.getInventoryHandler().getStackInSlot(slotIndex);
        if (!rod.isEmpty()) {
            graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0xFF888888);
            graphics.renderItem(rod, slotX, slotY);
            graphics.renderItemDecorations(font, rod, slotX, slotY);
        }
    }

    /** Hides the paired rod item underneath the custom rod overlay.
     *
     * @param stack installed Fishing Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return always {@code true}
     */
    @Override
    public boolean hidesSlotItemInMachineScreen(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                int slotIndex) {
        return true;
    }

    /** Reports fullness of the persisted catch-output queue to adjacent comparators.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Fishing Module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Fishing Module stack
     * @return item-handler fullness signal for queued catches
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return IModuleAnalogOutput.getItemHandlerSignal(loadOutputBuffer(
                moduleStack, level.registryAccess()));
    }

    /** Signals whether the persistent catch queue is occupied for boundary Observer checks.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Fishing Module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Fishing Module stack
     * @return one when queued catches exist, otherwise zero
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getQueuedCatchCount(moduleStack, level.registryAccess()) > 0 ? 1L : 0L;
    }

    /** Excludes the dedicated rod and queued catches from copied Blueprint settings.
     *
     * @param stack Fishing Module stack being serialized
     * @return Blueprint data without operational rod or output-buffer contents
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData != null) {
            blueprintData.remove(ROD_KEY);
            blueprintData.remove(OUTPUT_BUFFER_KEY);
        }
        return blueprintData;
    }

    /** Flushes queued catches, migrates or pulls a rod, and stops visuals when redstone disables work.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Fishing Module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Fishing Module stack
     */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!isRedstoneControlSatisfied(stack, blockEntity, slotIndex)) {
            FishingRuntime runtime = blockEntity.getModuleObject(slotIndex, FishingRuntime.class);
            if (runtime != null) stopVisualBobber(runtime);
        }

        ItemStackHandler outputBuffer = getOrCreateOutputBuffer(
                blockEntity, slotIndex, stack, serverLevel.registryAccess());
        List<Integer> outputSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack)).outputs();
        ItemStackHandler machineInventory = blockEntity.getInventoryHandler();
        for (int bufferSlot = 0; bufferSlot < outputBuffer.getSlots(); bufferSlot++) {
            ItemStack pending = outputBuffer.getStackInSlot(bufferSlot);
            if (pending.isEmpty()) continue;
            ItemStack remainder = pending.copy();
            for (int outputSlot : outputSlots) {
                if (FilterModuleItem.isItemBlockedByFilters(blockEntity, remainder, slotIndex, outputSlot)) continue;
                remainder = machineInventory.insertItem(outputSlot, remainder, false);
                if (remainder.isEmpty()) break;
            }
            outputBuffer.setStackInSlot(bufferSlot, remainder);
        }

        migrateLegacyRod(stack, machineInventory, slotIndex, serverLevel.registryAccess());
        if (!machineInventory.getStackInSlot(slotIndex).isEmpty()) return;
        List<Integer> inputSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack)).inputs();
        for (int inputSlot : inputSlots) {
            ItemStack available = machineInventory.getStackInSlot(inputSlot);
            if (!available.is(Items.FISHING_ROD)
                    || FilterModuleItem.isItemBlockedByFilters(blockEntity, available, slotIndex, inputSlot)) {
                continue;
            }
            ItemStack rod = available.copyWithCount(1);
            available.shrink(1);
            machineInventory.setStackInSlot(inputSlot, available);
            machineInventory.setStackInSlot(slotIndex, rod);
            return;
        }
    }

    /** Drives one machine-side fishing attempt and commits catches into the persisted output buffer.
     *
     * @param level level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the Fishing Module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Fishing Module stack
     */
    @Override
    protected void tickGridModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                  int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        FishingRuntime runtime = blockEntity.getModuleObject(slotIndex, FishingRuntime.class);
        if (runtime == null) {
            runtime = new FishingRuntime();
            FishingRuntime cleanupRuntime = runtime;
            blockEntity.setModuleObject(slotIndex, runtime);
            blockEntity.registerModuleCleanup(slotIndex, () -> stopVisualBobber(cleanupRuntime));
        }

        ModuleInventoryLinks.ResolvedIoSlots links = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack));
        if (links.outputs().isEmpty()) {
            stopVisualBobber(runtime);
            return;
        }

        ItemStackHandler machineInventory = blockEntity.getInventoryHandler();
        migrateLegacyRod(stack, machineInventory, slotIndex, serverLevel.registryAccess());
        ItemStack rod = machineInventory.getStackInSlot(slotIndex);
        if (rod.isEmpty()) {
            stopVisualBobber(runtime);
            return;
        }
        FishingRodTankRepair.repairFromTank(
                serverLevel, blockEntity, slotIndex, getSlotModes(stack), machineInventory, rod);
        rod = machineInventory.getStackInSlot(slotIndex);

        ItemStackHandler outputBuffer = getOrCreateOutputBuffer(
                blockEntity, slotIndex, stack, serverLevel.registryAccess());
        if (!hasEmptySlot(outputBuffer)) {
            stopVisualBobber(runtime);
            return;
        }

        BlockPos waterPos = findWaterTargetForModule(serverLevel, pos, blockEntity, slotIndex, runtime);
        if (waterPos == null) {
            runtime.waterTarget = null;
            stopVisualBobber(runtime);
            return;
        }
        runtime.waterTarget = waterPos;

        FishingVisualBobberEntity visualBobber = getOrCreateVisualBobber(
                serverLevel, pos, slotIndex, waterPos, runtime);
        if (visualBobber == null) {
            runtime.cooldown = WATER_RETRY_TICKS;
            return;
        }
        if (runtime.biteTicks > 0) runtime.biteTicks--;
        visualBobber.setBiting(runtime.biteTicks > 0);

        if (runtime.cooldown > 0) {
            runtime.cooldown--;
            return;
        }

        FishingLootEngine.Catch fishingCatch = FishingLootEngine.rollCatch(serverLevel, rod, waterPos);
        if (fishingCatch.items().isEmpty() || !planCatchInsertion(outputBuffer, fishingCatch.items())) {
            runtime.cooldown = WATER_RETRY_TICKS;
            return;
        }

        ItemStackHandler plannedBuffer = copyHandler(outputBuffer);
        for (ItemStack caught : fishingCatch.items()) {
            ItemStack remainder = caught.copy();
            for (int bufferSlot = 0; bufferSlot < plannedBuffer.getSlots() && !remainder.isEmpty(); bufferSlot++) {
                remainder = plannedBuffer.insertItem(bufferSlot, remainder, false);
            }
        }
        for (int bufferSlot = 0; bufferSlot < outputBuffer.getSlots(); bufferSlot++) {
            outputBuffer.setStackInSlot(bufferSlot, plannedBuffer.getStackInSlot(bufferSlot).copy());
        }

        ItemStack damagedRod = rod.copy();
        int rodDamage = EnchantmentHelper.processDurabilityChange(serverLevel, damagedRod, 1);
        if (rodDamage > 0) {
            int damage = damagedRod.getDamageValue() + rodDamage;
            if (damage >= damagedRod.getMaxDamage()) {
                damagedRod = ItemStack.EMPTY;
            } else {
                damagedRod.setDamageValue(damage);
            }
            machineInventory.setStackInSlot(slotIndex, damagedRod);
        }

        visualBobber.setBiting(true);
        runtime.biteTicks = 12;
        serverLevel.sendParticles(ParticleTypes.SPLASH,
                waterPos.getX() + 0.5D, waterPos.getY() + 1.0D, waterPos.getZ() + 0.5D,
                8, 0.18D, 0.03D, 0.18D, 0.02D);
        serverLevel.playSound(null, waterPos, SoundEvents.FISHING_BOBBER_SPLASH,
                SoundSource.NEUTRAL, 0.7F, 0.9F + serverLevel.getRandom().nextFloat() * 0.2F);

        for (int i = 0; i < fishingCatch.items().size(); i++) {
            int experiencePoints = serverLevel.getRandom().nextInt(6) + 1;
            FluidStack experienceFluid = new FluidStack(ModFluids.EXPERIENCE.get(), experiencePoints * 20);
            if (!ModuleFluidLinks.fillAdjacentTankModuleExact(
                    serverLevel, blockEntity, slotIndex, getSlotModes(stack), experienceFluid)) {
                ExperienceOrb orb = new ExperienceOrb(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5,
                        pos.getZ() + 0.5, experiencePoints);
                serverLevel.addFreshEntity(orb);
            }
        }

        int baseWait = serverLevel.getRandom().nextInt(MIN_CATCH_TICKS, MAX_CATCH_TICKS + 1);
        runtime.cooldown = FishingLootEngine.calculateCatchCooldownTicks(
                baseWait, fishingCatch.lureReduction(), MIN_CATCH_TICKS);
    }

    /** Reuses or spawns the visual bobber associated with a machine slot and water target.
     *
     * @param level server level receiving the entity
     * @param machinePos machine position used to identify the visual bobber
     * @param moduleSlot module-grid slot owning the fishing runtime
     * @param waterPos selected source-water target
     * @param runtime transient module state holding the visual entity
     * @return active visual bobber, or {@code null} when the new entity cannot be added
     */
    private static FishingVisualBobberEntity getOrCreateVisualBobber(ServerLevel level, BlockPos machinePos,
                                                                        int moduleSlot, BlockPos waterPos,
                                                                        FishingRuntime runtime) {
        FishingVisualBobberEntity bobber = runtime.visualBobber;
        if (bobber == null || bobber.isRemoved()) {
            bobber = new FishingVisualBobberEntity(ModEntities.FISHING_VISUAL_BOBBER.get(), level);
            bobber.initialize(machinePos, moduleSlot, waterPos);
            if (!level.addFreshEntity(bobber)) return null;
            runtime.visualBobber = bobber;
            level.playSound(null, waterPos, SoundEvents.FISHING_BOBBER_THROW,
                    SoundSource.NEUTRAL, 0.35F, 1.0F);
        } else {
            bobber.setWaterTarget(waterPos);
        }
        return bobber;
    }

    /** Reuses a valid unclaimed target briefly or periodically searches again for a better open-water target.
     *
     * @param level server level containing candidate water
     * @param pos machine position used as the search origin
     * @param blockEntity machine whose Fishing Modules claim targets
     * @param slotIndex module-grid slot being assigned a target
     * @param runtime transient state containing this module's previous target
     * @return available fishing-water position, or {@code null} when none is found
     */
    private static @Nullable BlockPos findWaterTargetForModule(ServerLevel level, BlockPos pos,
                                                                MachineFrameworkBlockEntity blockEntity,
                                                                int slotIndex, FishingRuntime runtime) {
        Set<BlockPos> claimedWater = new HashSet<>();
        for (int otherSlot = 0; otherSlot < slotIndex; otherSlot++) {
            ItemStack otherModuleStack = blockEntity.getModuleHandler().getStackInSlot(otherSlot);
            if (!(otherModuleStack.getItem() instanceof FishingModuleItem otherFishingModule)
                    || !otherFishingModule.canClaimWaterTarget(level, pos, blockEntity, otherSlot, otherModuleStack)) {
                continue;
            }

            FishingRuntime otherRuntime = blockEntity.getModuleObject(otherSlot, FishingRuntime.class);
            if (otherRuntime != null && otherRuntime.waterTarget != null
                    && FishingLootEngine.isFishingWater(level, otherRuntime.waterTarget)) {
                claimedWater.add(otherRuntime.waterTarget);
            }
        }

        if (runtime.waterTarget != null && !claimedWater.contains(runtime.waterTarget)
                && FishingLootEngine.isFishingWater(level, runtime.waterTarget)
                && runtime.waterTargetRefreshTicks > 0) {
            runtime.waterTargetRefreshTicks--;
            return runtime.waterTarget;
        }

        BlockPos target = FishingLootEngine.findWaterTarget(level, pos, claimedWater);
        runtime.waterTargetRefreshTicks = target == null ? 0 : WATER_TARGET_REFRESH_TICKS;
        return target;
    }

    /** Checks whether this earlier Fishing Module is actively eligible to reserve its current target.
     *
     * @param level server level containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the candidate module
     * @param slotIndex candidate module-grid slot
     * @param moduleStack installed candidate Fishing Module stack
     * @return whether its rod, redstone gate, output route, and output-buffer space permit fishing
     */
    private boolean canClaimWaterTarget(ServerLevel level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                        int slotIndex, ItemStack moduleStack) {
        if (!shouldParticipateInModuleTick(level, pos, blockEntity, slotIndex, moduleStack)
                || !isRedstoneControlSatisfied(moduleStack, blockEntity, slotIndex)
                || !blockEntity.getInventoryHandler().getStackInSlot(slotIndex).is(Items.FISHING_ROD)
                || ModuleInventoryLinks.resolveAdjacentIoSlots(blockEntity, slotIndex,
                getSlotModes(moduleStack)).outputs().isEmpty()) {
            return false;
        }

        return hasEmptySlot(loadOutputBuffer(moduleStack, level.registryAccess()));
    }

    /** Discards this module's visual bobber and clears its transient reference.
     *
     * @param runtime transient Fishing Module state
     */
    private static void stopVisualBobber(FishingRuntime runtime) {
        if (runtime.visualBobber != null) {
            runtime.visualBobber.discard();
            runtime.visualBobber = null;
        }
    }

    /** Loads the legacy dedicated rod field from a module stack, if present.
     *
     * @param stack Fishing Module stack
     * @param registries registry access used to deserialize the rod
     * @return the stored fishing rod or an empty stack
     */
    public static ItemStack loadFishingRod(ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag storedRod = getCustomTag(stack, ROD_KEY);
        return storedRod.isEmpty() ? ItemStack.EMPTY : ItemStack.parseOptional(registries, storedRod);
    }

    /** Saves or clears the legacy dedicated rod field on the module stack.
     *
     * @param stack Fishing Module stack to update
     * @param rod rod to store, or empty to clear the field
     * @param registries registry access used to serialize the rod
     */
    public static void saveFishingRod(ItemStack stack, ItemStack rod, HolderLookup.Provider registries) {
        modifyCustomData(stack, ROD_KEY, tag -> {
            for (String key : tag.getAllKeys().toArray(String[]::new)) {
                tag.remove(key);
            }
            if (!rod.isEmpty()) tag.merge((CompoundTag) rod.save(registries));
        });
        updateStackSize(stack, true);
    }

    /** Moves an old stack-embedded rod into the paired machine inventory slot when that slot is empty.
     *
     * @param moduleStack Fishing Module stack containing legacy rod data
     * @param inventory machine inventory receiving the rod
     * @param slotIndex paired machine inventory slot
     * @param registries registry access used to deserialize and clear the saved rod
     */
    private static void migrateLegacyRod(ItemStack moduleStack, ItemStackHandler inventory, int slotIndex,
                                         HolderLookup.Provider registries) {
        ItemStack legacyRod = loadFishingRod(moduleStack, registries);
        if (legacyRod.isEmpty() || !legacyRod.is(Items.FISHING_ROD)
                || !inventory.getStackInSlot(slotIndex).isEmpty()) return;
        inventory.setStackInSlot(slotIndex, legacyRod);
        saveFishingRod(moduleStack, ItemStack.EMPTY, registries);
    }

    /** Loads catches queued on the Fishing Module stack.
     *
     * @param stack Fishing Module stack
     * @param registries registry access used to deserialize queued item data
     * @return a handler containing the persisted output buffer
     */
    public static ItemStackHandler loadOutputBuffer(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(OUTPUT_BUFFER_SIZE);
        CompoundTag stored = getCustomTag(stack, OUTPUT_BUFFER_KEY);
        if (!stored.isEmpty()) handler.deserializeNBT(registries, stored);
        return handler;
    }

    /** Counts all item units currently stored in the output buffer.
     *
     * @param stack Fishing Module stack
     * @param registries registry access used to load queued items
     * @return total item count across all output slots
     */
    public static int getQueuedCatchCount(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = loadOutputBuffer(stack, registries);
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            count += handler.getStackInSlot(slot).getCount();
        }
        return count;
    }

    /** Persists the catch output buffer on the module stack.
     *
     * @param stack Fishing Module stack to update
     * @param handler queue contents to serialize
     * @param registries registry access used to serialize queued items
     */
    public static void saveOutputBuffer(ItemStack stack, ItemStackHandler handler,
                                        HolderLookup.Provider registries) {
        CompoundTag serialized = handler.serializeNBT(registries);
        modifyCustomData(stack, OUTPUT_BUFFER_KEY, tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, java.util.Objects.requireNonNull(serialized.get(key)).copy());
            }
        });
        updateStackSize(stack, true);
    }

    /** Resolves the cached handler that persists catches on this Fishing Module stack.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Fishing Module stack
     * @param registries registry access used to load and save catch stacks
     * @return cached persistent catch buffer
     */
    private ItemStackHandler getOrCreateOutputBuffer(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                      ItemStack stack, HolderLookup.Provider registries) {
        return blockEntity.getOrCreateModuleInventoryHandler(slotIndex, stack, OUTPUT_BUFFER_SIZE, registries,
                moduleStack -> loadOutputBuffer(moduleStack, registries),
                (moduleStack, handler) -> saveOutputBuffer(moduleStack, handler, registries));
    }

    /** Checks for at least one fully empty output-buffer slot.
     *
     * @param handler catch output buffer
     * @return whether a slot is empty
     */
    private static boolean hasEmptySlot(ItemStackHandler handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (handler.getStackInSlot(slot).isEmpty()) return true;
        }
        return false;
    }

    /** Simulates inserting the complete catch list into a copy of the output buffer.
     *
     * @param outputBuffer current persisted catch queue
     * @param catches generated item stacks to reserve space for
     * @return whether every catch fits without changing the original buffer
     */
    private static boolean planCatchInsertion(ItemStackHandler outputBuffer, List<ItemStack> catches) {
        ItemStackHandler planned = copyHandler(outputBuffer);
        for (ItemStack caught : catches) {
            ItemStack remainder = caught.copy();
            for (int slot = 0; slot < planned.getSlots() && !remainder.isEmpty(); slot++) {
                remainder = planned.insertItem(slot, remainder, false);
            }
            if (!remainder.isEmpty()) return false;
        }
        return true;
    }

    /** Creates a detached handler copy containing the same slot stacks.
     *
     * @param source handler to copy
     * @return independent handler with copied stack contents
     */
    private static ItemStackHandler copyHandler(ItemStackHandler source) {
        ItemStackHandler copy = new ItemStackHandler(source.getSlots());
        for (int slot = 0; slot < source.getSlots(); slot++) {
            copy.setStackInSlot(slot, source.getStackInSlot(slot).copy());
        }
        return copy;
    }
}