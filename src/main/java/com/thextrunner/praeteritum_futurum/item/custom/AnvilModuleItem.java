package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AnvilModuleItem extends ProcessingModuleItem
        implements IConfigurableModule, ITextInputModule, IModuleRedstoneControl {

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

    private static final String NBT_KEY = "AnvilModes";

    public AnvilModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        ModuleSetting<?> setting = super.getModuleSetting(id);
        return setting != null ? setting : ITextInputModule.super.getModuleSetting(id);
    }

    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/anvil_module_overlay.png"),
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
    public boolean hasConfigSlot() {
        return true;
    }

    @Override
    public boolean usesCenterSlot() {
        return true; // ghost target item slot
    }

    @Override
    public boolean useDefaultConfigSlotClick() {
        return false; // Text input panel is handled by MachineInfoScreen for ITextInputModule
    }

    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, net.minecraft.client.gui.Font font) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, getModuleConfigKey());
        drawDirectionButtons(graphics, font, slotX, slotY, blockEntity, modes);

        // Center slot — renders as a button that opens the name input panel
        String name = getExistingText(stack);
        boolean hasName = !name.isEmpty();

        // Button background: blue when name is set, gray when empty
        int bgColor = hasName ? 0xFF4466AA : 0xFF666666;
        int borderColor = hasName ? 0xFF88AAFF : 0xFF999999;
        graphics.fill(slotX, slotY, slotX + 16, slotY + 16, bgColor);
        graphics.fill(slotX, slotY, slotX + 16, slotY + 1, borderColor);
        graphics.fill(slotX, slotY, slotX + 1, slotY + 16, borderColor);
        graphics.fill(slotX, slotY + 15, slotX + 16, slotY + 16, 0xFF333333);
        graphics.fill(slotX + 15, slotY, slotX + 16, slotY + 16, 0xFF333333);

        // Label: "A" for anvil
        graphics.drawCenteredString(font, "A", slotX + 8, slotY + 4, 0xFFFFFF);

        drawCloseButton(graphics, font, slotX, slotY);
    }

    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
            return List.of(Component.translatable("tooltip.praeteritum_futurum.edit_anvil_name")
                    .withStyle(ChatFormatting.GRAY));
        }
        return super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex);
    }

    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        String name = getExistingText(stack);
        List<Component> tooltip = new ArrayList<>(getConfiguredDirectionSummary(stack));
        tooltip.add(tooltipValue("tooltip.praeteritum_futurum.label.rename_items_to",
                name.isEmpty() ? Component.translatable("tooltip.praeteritum_futurum.not_set")
                        : Component.literal(name),
                name.isEmpty() ? 0xFF888888 : 0xFF88AAFF));
        return tooltip;
    }

    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        return super.isMachineOverviewConfigured(stack, blockEntity, slotIndex)
                || !getExistingText(stack).isEmpty();
    }

    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
        // Center config slot click is handled by MachineInfoScreen for ITextInputModule —
        // it opens the inline text input panel directly. This method is only called
        // for clicks outside the center slot (direction buttons U/D/L/R).
        super.handleCustomClick(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex, minecraft);
    }

    // --- ITextInputModule implementation ---

    @Override
    public Component getTextInputLabel() {
        return Component.translatable("screen.praeteritum_futurum.anvil_name_input.title");
    }

    @Override
    public Component getTextInputHint() {
        return Component.translatable("screen.praeteritum_futurum.anvil_name_input.hint");
    }

    @Override
    public String getExistingText(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains("CustomName")) {
                return tag.getString("CustomName");
            }
        }
        return "";
    }

    @Override
    public void setText(ItemStack stack, String text) {
        if (text.isEmpty()) {
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            if (customData != null) {
                CompoundTag tag = customData.copyTag();
                tag.remove("CustomName");
                if (tag.isEmpty()) {
                    stack.remove(DataComponents.CUSTOM_DATA);
                } else {
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                }
            }
        } else {
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            CompoundTag tag = customData != null ? customData.copyTag() : new CompoundTag();
            tag.putString("CustomName", text);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    // --- IConfigurableModule implementation (no-op — inline panel handles text input) ---
    // The MachineInfoScreen handles text input inline for ITextInputModule implementations.

    // --- Config slot display for inline overlay ---

    @Override
    public ItemStack getConfigSlotItem(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        String text = getExistingText(stack);
        if (!text.isEmpty()) {
            ItemStack nameTag = new ItemStack(Items.NAME_TAG);
            nameTag.set(DataComponents.CUSTOM_NAME, Component.literal(text));
            return nameTag;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, modes);

        List<Integer> inputSlots = resolved.inputs();
        List<Integer> outputSlots = resolved.outputs();

        if (inputSlots.isEmpty() || outputSlots.isEmpty() || !(level instanceof ServerLevel serverLevel)) return;

        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();

        ItemStack mainItem = ItemStack.EMPTY;
        ItemStack secondItem = ItemStack.EMPTY;
        int mainSlot = -1;
        int secondSlot = -1;

        for (int inSlot : inputSlots) {
            ItemStack stackInSlot = itemHandler.getStackInSlot(inSlot);
            if (stackInSlot.isEmpty()) continue;

            if (mainItem.isEmpty()) {
                mainItem = stackInSlot;
                mainSlot = inSlot;
            } else if (secondItem.isEmpty()) {
                secondItem = stackInSlot;
                secondSlot = inSlot;
                break;
            }
        }

        if (mainItem.isEmpty()) return;

        int maxRepairCost = Config.getAnvilMaxRepairCost();
        var processingPlayer = FakePlayerFactory.getMinecraft(serverLevel);
        boolean previousInstabuild = processingPlayer.getAbilities().instabuild;
        // A zero limit explicitly allows operations beyond vanilla's survival cost cap.
        processingPlayer.getAbilities().instabuild = maxRepairCost == 0;
        try {
            if (maxRepairCost == 0 && !secondItem.is(Items.ENCHANTED_BOOK)
                    && !supportsAllEnchantments(mainItem, secondItem)) return;

            AnvilMenu menu = new AnvilMenu(0, processingPlayer.getInventory(), ContainerLevelAccess.create(level, pos));
            menu.getSlot(AnvilMenu.INPUT_SLOT).set(mainItem.copy());
            if (!secondItem.isEmpty()) {
                menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(secondItem.copy());
            }

            String customNameText = getExistingText(stack);
            if (!customNameText.isEmpty()) {
                menu.setItemName(customNameText);
            }

            ItemStack result = menu.getSlot(AnvilMenu.RESULT_SLOT).getItem().copy();
            if (result.isEmpty()) return;

            int repairCost = result.getOrDefault(DataComponents.REPAIR_COST, 0);
            if (maxRepairCost > 0 && repairCost > maxRepairCost) return;

            boolean stored = false;
            for (int outSlot : outputSlots) {
                if (outSlot == mainSlot || outSlot == secondSlot) continue;

                ItemStack currentOut = itemHandler.getStackInSlot(outSlot);
                if (currentOut.isEmpty()) {
                    itemHandler.setStackInSlot(outSlot, result.copy());
                    stored = true;
                    break;
                }
                if (ItemStack.isSameItemSameComponents(currentOut, result)
                        && currentOut.getCount() + result.getCount() <= currentOut.getMaxStackSize()) {
                    currentOut.grow(result.getCount());
                    stored = true;
                    break;
                }
            }

            if (!stored) return;

            itemHandler.extractItem(mainSlot, Math.max(1, result.getCount()), false);
            if (secondSlot != -1) {
                itemHandler.extractItem(secondSlot, Math.max(1, menu.repairItemCountCost), false);
            }
            ModuleSoundHelper.play(level, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS,
                    1.0F, 0.9F + level.random.nextFloat() * 0.1F);
        } finally {
            processingPlayer.getAbilities().instabuild = previousInstabuild;
        }
    }

    private boolean supportsAllEnchantments(ItemStack target, ItemStack source) {
        for (var enchantment : EnchantmentHelper.getEnchantmentsForCrafting(source).entrySet()) {
            if (!target.supportsEnchantment(enchantment.getKey())) return false;
        }
        return true;
    }

}
