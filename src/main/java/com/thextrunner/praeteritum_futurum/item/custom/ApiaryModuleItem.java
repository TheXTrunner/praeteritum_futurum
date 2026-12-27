package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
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
public class ApiaryModuleItem extends ProcessingModuleItem implements IModuleObserverOutput, IModuleRedstoneControl {
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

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

    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getApiaryHoneyLevel(moduleStack) >= 5 ? 1L : 0L;
    }

    private static final String NBT_KEY = "ApiaryModes";
    public static final String APIARY_DATA_KEY = "ApiaryData";
    private static final String BEES_KEY = "Bees";
    private static final String HONEY_LEVEL_KEY = "HoneyLevel";

    public enum SlotMode implements ProcessingMode {
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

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

    public ApiaryModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/apiary_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    @Override
    public int getMaxInputs() {
        return 2;
    }

    @Override
    public int getMaxOutputs() {
        return 2;
    }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    @Override
    public CompoundTag getBlueprintData(ItemStack stack) {
        CompoundTag blueprintData = super.getBlueprintData(stack);
        if (blueprintData != null) blueprintData.remove(APIARY_DATA_KEY);
        return blueprintData;
    }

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

    private static int findOutputSlot(ItemStackHandler inventory, java.util.List<Integer> outputSlots,
                                      ItemStack result) {
        for (int outputSlot : outputSlots) {
            if (inventory.insertItem(outputSlot, result.copy(), true).isEmpty()) return outputSlot;
        }
        return -1;
    }

    private static void damageShears(ItemStackHandler inventory, int inputSlot, ItemStack shears) {
        ItemStack damagedShears = shears.copy();
        if (damagedShears.getDamageValue() + 1 >= damagedShears.getMaxDamage()) {
            damagedShears.shrink(1);
        } else {
            damagedShears.setDamageValue(damagedShears.getDamageValue() + 1);
        }
        inventory.setStackInSlot(inputSlot, damagedShears);
    }

    /** Returns the number of bees saved on this Apiary module stack. */
    public static int getApiaryBeeCount(ItemStack stack) {
        return getApiaryData(stack).getList(BEES_KEY, CompoundTag.TAG_COMPOUND).size();
    }

    /** Returns a copy of the saved bee occupant record at the specified index. */
    public static CompoundTag getStoredApiaryBee(ItemStack stack, int index) {
        ListTag bees = getApiaryData(stack).getList(BEES_KEY, CompoundTag.TAG_COMPOUND);
        return bees.getCompound(index).copy();
    }

    /** Updates a stored bee's entry time, primarily for controlled lifecycle checks. */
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

    /** Returns the honey stored on this Apiary module, clamped to vanilla's five-level range. */
    public static int getApiaryHoneyLevel(ItemStack stack) {
        return Math.clamp(getApiaryData(stack).getInt(HONEY_LEVEL_KEY), 0, 5);
    }

    /** Sets the Apiary module's stored honey level. */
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

    /** Saves a bee's complete entity data on the module and removes the live entity from the world. */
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

    /** Releases one stored bee through the supplied Apiary opening. */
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

    /** Imports the short-lived block-entity-owned state from Apiary development builds. */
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

    private static CompoundTag getApiaryData(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null ? new CompoundTag() : customData.copyTag().getCompound(APIARY_DATA_KEY);
    }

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