package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleMachineLifecycle;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.ApiaryBeeHome;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

/** Apiary processing module with configurable adjacent inventory inputs and outputs. */
public class ApiaryModuleItem extends ProcessingModuleItem
        implements IModuleObserverOutput, IModuleRedstoneControl, IModuleMachineLifecycle {
    /** Returns configured input and output directions for the machine overview. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Shows the number of stored bees and the current honey level in the machine overview.
     *
     * @param stack installed Apiary module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return localized status lines
     */
    @Override
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        return List.of(
                Component.translatable("tooltip.praeteritum_futurum.module_status.apiary_bees",
                        getApiaryBeeCount(stack), net.minecraft.world.level.block.entity.BeehiveBlockEntity.MAX_OCCUPANTS)
                        .withStyle(net.minecraft.ChatFormatting.GRAY),
                Component.translatable("tooltip.praeteritum_futurum.module_status.apiary_honey",
                        getApiaryHoneyLevel(stack), 5).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** Signals the Observer when stored honey reaches the harvest-ready level.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param moduleStack installed Apiary module stack
     * @return ready or not-ready honey state
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getApiaryHoneyLevel(moduleStack) >= 5 ? 1L : 0L;
    }

    private static final String NBT_KEY = "ApiaryModes";
    /** CustomData key containing bees and honey stored on this module item. */
    public static final String APIARY_DATA_KEY = "ApiaryData";
    private static final String BEES_KEY = "Bees";
    private static final String HONEY_LEVEL_KEY = "HoneyLevel";

    /** Direction modes supported by Apiary input and output links. */
    public enum SlotMode implements ProcessingMode {
        /** Ignores this grid direction. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls items from the adjacent inventory for honey processing. */
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        /** Sends honey products to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a link mode with its label, color, description, and inventory role. */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the compact label displayed for this link mode. */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the color used to render this link mode. */
        @Override public int getColor() { return color; }
        /** Returns the user-facing explanation of this link mode. */
        @Override public String getDescription() { return description; }
        /** Returns the role used when resolving adjacent inventories. */
        @Override public Role getRole() { return role; }
    }

    /** Creates the Apiary Module item.
     *
     * @param properties item properties supplied during registration
     */
    public ApiaryModuleItem(Properties properties) {
        super(properties);
    }

    /** Draws the Apiary texture and inherited configuration marker in the module slot.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/apiary_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    /** Returns the CustomData key that stores direction modes for this module. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Allows two adjacent Inventory Modules to supply Apiary inputs.
     *
     * @return maximum input links
     */
    @Override
    public int getMaxInputs() {
        return 2;
    }

    /** Allows two adjacent Inventory Modules to receive Apiary products.
     *
     * @return maximum output links
     */
    @Override
    public int getMaxOutputs() {
        return 2;
    }

    /** Ticks the machine's Apiary lifecycle when this is its selected Apiary module.
     *
     * @param level server world containing the machine
     * @param machinePos machine position
     * @param machine machine containing the Apiary module
     * @param moduleSlot grid slot containing this module
     * @param moduleStack installed Apiary module stack
     */
    @Override
    public void onMachineServerTick(ServerLevel level, BlockPos machinePos, MachineFrameworkBlockEntity machine,
                                    int moduleSlot, ItemStack moduleStack) {
        if (ApiaryBeeHome.getApiaryModuleSlot(machine) == moduleSlot) {
            ApiaryBeeHome.tickMachine(level, machinePos, machine);
        }
    }

    /** Releases stored bees before the machine and its module data are removed.
     *
     * @param level server world containing the machine
     * @param machinePos machine position
     * @param machine machine being removed
     * @param moduleSlot grid slot containing this module
     * @param moduleStack installed Apiary module stack
     */
    @Override
    public void onBeforeMachineRemoval(ServerLevel level, BlockPos machinePos, MachineFrameworkBlockEntity machine,
                                       int moduleSlot, ItemStack moduleStack) {
        ApiaryBeeHome.releaseStoredBeesBeforeRemoval(level, machine, moduleSlot, moduleStack);
    }

    /** Moves legacy Apiary state from machine-level data onto this module stack.
     *
     * @param legacyMachineData saved machine data to migrate
     * @param moduleStack Apiary module receiving the saved bees and honey
     */
    @Override
    public void migrateLegacyMachineData(CompoundTag legacyMachineData, ItemStack moduleStack) {
        if (!legacyMachineData.contains("ApiaryBees", CompoundTag.TAG_LIST)
                && !legacyMachineData.contains("ApiaryHoneyLevel")) return;
        importLegacyData(moduleStack, legacyMachineData.getList("ApiaryBees", CompoundTag.TAG_COMPOUND),
                legacyMachineData.getInt("ApiaryHoneyLevel"));
        legacyMachineData.remove("ApiaryBees");
        legacyMachineData.remove("ApiaryHoneyLevel");
    }

    /** Lists the disabled, input, and output modes supported by the Apiary.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    /** Excludes live bee and honey state from a copied module configuration.
     *
     * @param stack Apiary module stack to serialize into a blueprint
     * @return blueprint-safe CustomData, or {@code null} when no data exists
     */
    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData != null) blueprintData.remove(APIARY_DATA_KEY);
        return blueprintData;
    }

    /** Harvests ready honey into linked output inventories when a suitable tool is available.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed Apiary module stack
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack stack) {
        if (level.isClientSide || getApiaryHoneyLevel(stack) < 5) return;

        ModuleInventoryLinks.ResolvedIoSlots ioSlots = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, getSlotModes(stack));
        if (ioSlots.inputs().isEmpty() || ioSlots.outputs().isEmpty()) return;

        ItemStackHandler inventory = blockEntity.getInventoryHandler();
        for (int inputSlot : ioSlots.inputs()) {
            ItemStack tool = inventory.getStackInSlot(inputSlot);
            ItemStack result;
            boolean bottleHarvest;
            if (tool.is(Items.GLASS_BOTTLE)) {
                result = new ItemStack(Items.HONEY_BOTTLE);
                bottleHarvest = true;
            } else if (tool.is(Items.SHEARS)) {
                result = new ItemStack(Items.HONEYCOMB, 3);
                bottleHarvest = false;
            } else {
                continue;
            }

            int outputSlot = findOutputSlot(inventory, ioSlots.outputs(), result);
            if (outputSlot < 0) continue;

            inventory.insertItem(outputSlot, result, false);
            if (bottleHarvest) {
                inventory.extractItem(inputSlot, 1, false);
            } else {
                damageShears(inventory, inputSlot, tool);
            }

            setApiaryHoneyLevel(stack, 0);
            blockEntity.markModuleSlotChanged(slotIndex);
            ModuleSoundHelper.play(level, pos,
                    bottleHarvest ? SoundEvents.BOTTLE_FILL : SoundEvents.BEEHIVE_SHEAR,
                    SoundSource.BLOCKS, bottleHarvest ? 1.0F : 0.8F,
                    bottleHarvest ? 1.0F : 0.8F + level.random.nextFloat() * 0.2F);
            return;
        }
    }

    /** Finds the first output slot that can accept the complete result stack.
     *
     * @param inventory machine inventory handler
     * @param outputSlots linked output slot indices
     * @param result item stack to insert
     * @return compatible output slot, or {@code -1} if none can accept the result
     */
    private static int findOutputSlot(ItemStackHandler inventory, java.util.List<Integer> outputSlots,
                                      ItemStack result) {
        for (int outputSlot : outputSlots) {
            if (inventory.insertItem(outputSlot, result.copy(), true).isEmpty()) return outputSlot;
        }
        return -1;
    }

    /** Applies one point of durability damage to shears, removing them if they break.
     *
     * @param inventory machine inventory handler
     * @param inputSlot slot containing the shears
     * @param shears current shears stack
     */
    private static void damageShears(ItemStackHandler inventory, int inputSlot, ItemStack shears) {
        ItemStack damagedShears = shears.copy();
        if (damagedShears.getDamageValue() + 1 >= damagedShears.getMaxDamage()) {
            damagedShears.shrink(1);
        } else {
            damagedShears.setDamageValue(damagedShears.getDamageValue() + 1);
        }
        inventory.setStackInSlot(inputSlot, damagedShears);
    }

    /** Returns the number of bees saved on this Apiary module stack.
     *
     * @param stack Apiary module stack
     * @return number of stored bee records
     */
    public static int getApiaryBeeCount(ItemStack stack) {
        return getApiaryData(stack).getList(BEES_KEY, CompoundTag.TAG_COMPOUND).size();
    }

    /** Returns a copy of the saved bee occupant record at the specified index.
     *
     * @param stack Apiary module stack
     * @param index stored bee index
     * @return detached occupant record
     */
    public static CompoundTag getStoredApiaryBee(ItemStack stack, int index) {
        ListTag bees = getApiaryData(stack).getList(BEES_KEY, CompoundTag.TAG_COMPOUND);
        return bees.getCompound(index).copy();
    }

    /** Updates a stored bee's entry time, primarily for controlled lifecycle checks.
     *
     * @param stack Apiary module stack
     * @param index stored bee index
     * @param enteredAt game time when the bee entered
     */
    public static void setStoredApiaryBeeEnteredAt(ItemStack stack, int index, long enteredAt) {
        CompoundTag apiaryData = getApiaryData(stack);
        ListTag bees = apiaryData.getList(BEES_KEY, CompoundTag.TAG_COMPOUND);
        if (index < 0 || index >= bees.size()) return;
        CompoundTag occupant = bees.getCompound(index).copy();
        occupant.putLong("EnteredAt", enteredAt);
        bees.set(index, occupant);
        apiaryData.put(BEES_KEY, bees);
        setApiaryData(stack, apiaryData);
    }

    /** Returns the honey stored on this Apiary module, clamped to vanilla's five-level range.
     *
     * @param stack Apiary module stack
     * @return stored honey level from zero to five
     */
    public static int getApiaryHoneyLevel(ItemStack stack) {
        return Math.clamp(getApiaryData(stack).getInt(HONEY_LEVEL_KEY), 0, 5);
    }

    /** Sets the Apiary module's stored honey level, clamped to zero through five.
     *
     * @param stack Apiary module stack
     * @param honeyLevel requested stored honey level
     */
    public static void setApiaryHoneyLevel(ItemStack stack, int honeyLevel) {
        CompoundTag apiaryData = getApiaryData(stack);
        honeyLevel = Math.clamp(honeyLevel, 0, 5);
        if (honeyLevel == 0) {
            apiaryData.remove(HONEY_LEVEL_KEY);
        } else {
            apiaryData.putInt(HONEY_LEVEL_KEY, honeyLevel);
        }
        setApiaryData(stack, apiaryData);
    }

    /** Saves a bee's complete entity data on the module and removes the live entity from the world.
     *
     * @param machine machine containing the Apiary module
     * @param moduleSlot grid slot containing the Apiary module
     * @param bee live bee being stored
     * @return whether the bee was stored
     */
    public static boolean storeBee(MachineFrameworkBlockEntity machine, int moduleSlot, Bee bee) {
        ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(moduleSlot);
        if (getApiaryBeeCount(moduleStack) >= net.minecraft.world.level.block.entity.BeehiveBlockEntity.MAX_OCCUPANTS
                || !(machine.getLevel() instanceof ServerLevel serverLevel)) {
            return false;
        }

        CompoundTag beeData = bee.saveWithoutId(new CompoundTag());
        beeData.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(bee.getType()).toString());
        CompoundTag occupant = new CompoundTag();
        occupant.put("Bee", beeData);
        occupant.putLong("EnteredAt", serverLevel.getGameTime());

        CompoundTag apiaryData = getApiaryData(moduleStack);
        ListTag bees = apiaryData.getList(BEES_KEY, CompoundTag.TAG_COMPOUND);
        bees.add(occupant);
        apiaryData.put(BEES_KEY, bees);
        setApiaryData(moduleStack, apiaryData);
        machine.markModuleSlotChanged(moduleSlot);
        bee.discard();
        ModuleSoundHelper.play(serverLevel, machine.getBlockPos(), SoundEvents.BEEHIVE_ENTER,
                SoundSource.BLOCKS,
                0.75F, 0.7F + serverLevel.random.nextFloat() * 0.1F);
        return true;
    }

    /** Releases one stored bee through the supplied Apiary opening.
     *
     * @param level server level where the bee is recreated
     * @param machine machine containing the Apiary module
     * @param moduleSlot grid slot containing the Apiary module
     * @param occupantIndex stored bee record index
     * @param exitDirection direction of the opening used for release
     * @return whether the stored bee was recreated and removed from the module
     */
    public static boolean releaseBee(ServerLevel level, MachineFrameworkBlockEntity machine, int moduleSlot,
                                     int occupantIndex, Direction exitDirection) {
        ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(moduleSlot);
        if (occupantIndex < 0 || occupantIndex >= getApiaryBeeCount(moduleStack)) return false;

        CompoundTag apiaryData = getApiaryData(moduleStack);
        ListTag bees = apiaryData.getList(BEES_KEY, CompoundTag.TAG_COMPOUND);
        CompoundTag occupant = bees.getCompound(occupantIndex);
        CompoundTag beeData = occupant.getCompound("Bee").copy();
        var entity = EntityType.loadEntityRecursive(beeData, level, loaded -> loaded);
        if (!(entity instanceof Bee bee)) return false;

        BlockPos exitPos = machine.getBlockPos().relative(exitDirection);
        bee.moveTo(exitPos.getX() + 0.5D, exitPos.getY() + 0.1D, exitPos.getZ() + 0.5D, 0.0F, 0.0F);
        bee.setHivePos(exitPos);
        bee.setStayOutOfHiveCountdown(400);
        if (!level.addFreshEntity(bee)) return false;

        if (bee.hasNectar()) {
            bee.dropOffNectar();
            int honeyIncrease = level.random.nextFloat() < 0.01F ? 2 : 1;
            apiaryData.putInt(HONEY_LEVEL_KEY,
                    Math.min(5, getApiaryHoneyLevel(moduleStack) + honeyIncrease));
        }
        bees.remove(occupantIndex);
        apiaryData.put(BEES_KEY, bees);
        setApiaryData(moduleStack, apiaryData);
        machine.markModuleSlotChanged(moduleSlot);
        ModuleSoundHelper.play(level, machine.getBlockPos(), SoundEvents.BEEHIVE_EXIT,
                SoundSource.BLOCKS,
                0.75F, 0.9F + level.random.nextFloat() * 0.2F);
        return true;
    }

    /** Imports the short-lived block-entity-owned state from Apiary development builds.
     *
     * @param stack Apiary module stack receiving the migrated data
     * @param bees legacy saved bee records
     * @param honeyLevel legacy stored honey level
     */
    public static void importLegacyData(ItemStack stack, ListTag bees, int honeyLevel) {
        CompoundTag apiaryData = getApiaryData(stack);
        if (!bees.isEmpty()) {
            ListTag copy = new ListTag();
            for (int index = 0; index < bees.size(); index++) copy.add(bees.getCompound(index).copy());
            apiaryData.put(BEES_KEY, copy);
        }
        if (honeyLevel > 0) apiaryData.putInt(HONEY_LEVEL_KEY, Math.min(5, honeyLevel));
        setApiaryData(stack, apiaryData);
    }

    /** Returns a detached Apiary-specific data compound from the module stack.
     *
     * @param stack Apiary module stack
     * @return copy of its Apiary data, or an empty compound when absent
     */
    private static CompoundTag getApiaryData(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null ? new CompoundTag() : customData.copyTag().getCompound(APIARY_DATA_KEY);
    }

    /** Replaces the Apiary-specific compound while preserving other module CustomData.
     *
     * @param stack Apiary module stack being updated
     * @param apiaryData new Apiary data compound
     */
    private static void setApiaryData(ItemStack stack, CompoundTag apiaryData) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag root = customData == null ? new CompoundTag() : customData.copyTag();
        if (apiaryData.isEmpty()) {
            root.remove(APIARY_DATA_KEY);
        } else {
            root.put(APIARY_DATA_KEY, apiaryData);
        }
        if (root.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        }
    }
}