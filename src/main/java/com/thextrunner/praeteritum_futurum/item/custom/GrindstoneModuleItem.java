package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class GrindstoneModuleItem extends ProcessingModuleItem implements IModuleRedstoneControl {
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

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

    private static final String NBT_KEY = "GrindstoneModes";

    public GrindstoneModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/grindstone_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
        super.renderModuleOverlay(graphics, slot, stack, blockEntity);
    }

    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    @Override
    public int getMaxInputs() {
        return 3;
    }

    @Override
    public int getMaxOutputs() {
        return 1;
    }

    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, modes);

        List<Integer> inputSlots = resolved.inputs().stream().limit(3).toList();
        List<Integer> outputSlots = resolved.outputs().stream().limit(1).toList();

        if (inputSlots.isEmpty() || outputSlots.isEmpty()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();
        List<Integer> recipeInputSlots = new ArrayList<>(2);

        for (int slot : inputSlots) {
            ItemStack candidate = itemHandler.getStackInSlot(slot);
            if (!candidate.isEmpty()
                    && (candidate.isDamageableItem() || EnchantmentHelper.hasAnyEnchantments(candidate))) {
                recipeInputSlots.add(slot);
                if (recipeInputSlots.size() == 2) break;
            }
        }

        if (recipeInputSlots.isEmpty()) return;

        int outSlot = outputSlots.getFirst();
        if (!itemHandler.getStackInSlot(outSlot).isEmpty()) return;

        var processingPlayer = FakePlayerFactory.getMinecraft(serverLevel);
        GrindstoneMenu menu = new GrindstoneMenu(0, processingPlayer.getInventory(), ContainerLevelAccess.create(level, pos));
        menu.getSlot(GrindstoneMenu.INPUT_SLOT).set(itemHandler.getStackInSlot(recipeInputSlots.get(0)).copy());
        if (recipeInputSlots.size() > 1) {
            menu.getSlot(GrindstoneMenu.ADDITIONAL_SLOT).set(itemHandler.getStackInSlot(recipeInputSlots.get(1)).copy());
        }

        ItemStack resultStack = menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem().copy();
        if (resultStack.isEmpty()) return;

        itemHandler.setStackInSlot(outSlot, resultStack);
        menu.getSlot(GrindstoneMenu.RESULT_SLOT).onTake(processingPlayer, resultStack);
        for (int recipeInputSlot : recipeInputSlots) {
            itemHandler.extractItem(recipeInputSlot, 1, false);
        }
        ModuleSoundHelper.play(level, pos, SoundEvents.GRINDSTONE_USE);
    }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }
}