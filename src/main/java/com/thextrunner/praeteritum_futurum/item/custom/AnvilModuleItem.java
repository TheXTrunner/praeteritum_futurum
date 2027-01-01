package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.MachineFluidHandler;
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
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Applies anvil operations to linked items, charging XP fluid from linked Tank Modules when required. */
public class AnvilModuleItem extends ProcessingModuleItem
        implements IConfigurableModule, ITextInputModule, IModuleRedstoneControl, IModuleObserverOutput {

    /** Direction modes supported by Anvil input and output links. */
    public enum SlotMode implements ProcessingMode {
        /** Ignores this grid direction. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls items from inventories or experience fluid from an adjacent Tank. */
        INPUT("I", 0xFF3366CC, "Pull items from inventories or XP from adjacent Tanks", Role.INPUT),
        /** Sends processed items to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a link mode with its display label, color, description, and transfer role. */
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
        /** Returns the role used to resolve compatible adjacent inventories. */
        @Override public Role getRole() { return role; }
    }

    private static final String NBT_KEY = "AnvilModes";

    /** Creates the Anvil Module item.
     *
     * @param properties item properties supplied during registration
     */
    public AnvilModuleItem(Properties properties) {
        super(properties);
    }

    /** Uses the successful-operation counter as the Observer output state. */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return ModuleObserverEvents.getCount(moduleStack);
    }

    /** Resolves module settings from both the base configuration and text-input contracts. */
    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        ModuleSetting<?> setting = super.getModuleSetting(id);
        return setting != null ? setting : ITextInputModule.super.getModuleSetting(id);
    }

    /** Draws the Anvil face texture and inherited configuration-slot marker.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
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

    /** Returns the CustomData key that stores this module's direction modes. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Allows up to three adjacent input inventories.
     *
     * @return maximum input links
     */
    @Override
    public int getMaxInputs() {
        return 3;
    }

    /** Allows one Tank input for experience fluid used to pay anvil costs.
     *
     * @return maximum Tank input links
     */
    @Override
    public int getMaxTankInputs() {
        return 1;
    }

    /** Allows one adjacent inventory for repaired or combined output.
     *
     * @return maximum output links
     */
    @Override
    public int getMaxOutputs() {
        return 1;
    }

    /** Allows Inventory and Tank Modules to connect to this module. */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.TANK);
    }

    /** Restricts Tank links to input mode while retaining base mode rules for other module types.
     *
     * @param mode configured direction mode
     * @param type type of adjacent module
     * @return whether the mode is valid for the adjacent module type
     */
    @Override
    protected boolean isModeAllowedForAdjacentModuleType(ProcessingMode mode, AdjacentModuleType type) {
        if (type == AdjacentModuleType.TANK) return mode == SlotMode.INPUT;
        return super.isModeAllowedForAdjacentModuleType(mode, type);
    }

    /** Exposes the center slot as the module's name configuration control. */
    @Override
    public boolean hasConfigSlot() {
        return true;
    }

    /** Uses the center slot for inline name entry rather than a stored target item. */
    @Override
    public boolean usesCenterSlot() {
        return true; // ghost target item slot
    }

    /** Leaves center-slot click handling to the inline text-input panel.
     *
     * @return {@code false} to prevent the default item-slot click behavior
     */
    @Override
    public boolean useDefaultConfigSlotClick() {
        return false; // Text input panel is handled by MachineInfoScreen for ITextInputModule
    }

    /** Renders direction controls and the center control used to rename anvil results.
     *
     * @param graphics GUI graphics context
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param font font used for the control label
     */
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

    /** Shows a tooltip for the center name-entry control, then delegates other hover points.
     *
     * @param mouseX cursor x-coordinate
     * @param mouseY cursor y-coordinate
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return tooltip lines for the hovered control
     */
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

    /** Returns the configured directions and the current output-name setting. */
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

    /** Treats a configured output name as module configuration for overview display.
     *
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return whether the module has visible direction or name configuration
     */
    @Override
    public boolean isMachineOverviewConfigured(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                               int slotIndex) {
        return super.isMachineOverviewConfigured(stack, blockEntity, slotIndex)
                || !getExistingText(stack).isEmpty();
    }

    /** Delegates direction-control clicks; the machine screen handles center-slot text entry.
     *
     * @param mouseX cursor x-coordinate
     * @param mouseY cursor y-coordinate
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param minecraft active client instance
     */
    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
        // Center config slot click is handled by MachineInfoScreen for ITextInputModule —
        // it opens the inline text input panel directly. This method is only called
        // for clicks outside the center slot (direction buttons U/D/L/R).
        super.handleCustomClick(mouseX, mouseY, slotX, slotY, stack, blockEntity, slotIndex, minecraft);
    }

    // --- ITextInputModule implementation ---

    /** Returns the localized title for the anvil output-name input. */
    @Override
    public Component getTextInputLabel() {
        return Component.translatable("screen.praeteritum_futurum.anvil_name_input.title");
    }

    /** Returns the localized hint shown in the anvil output-name input. */
    @Override
    public Component getTextInputHint() {
        return Component.translatable("screen.praeteritum_futurum.anvil_name_input.hint");
    }

    /** Reads the custom output name stored on the module stack.
     *
     * @param stack installed module stack
     * @return saved name, or an empty string when no name is configured
     */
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

    /** Saves or removes the custom output name in the module stack's CustomData.
     *
     * @param stack installed module stack to update
     * @param text new output name, or empty to clear it
     */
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

    /** Builds a name tag display stack for the configured output name.
     *
     * @param stack installed module stack
     * @param registries registry access available to the menu
     * @return a named tag for a configured name, or empty when no name is set
     */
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

    /** Lists the disabled, input, and output modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }

    /** Applies a valid anvil operation, consuming linked XP fluid and inputs only when output can be committed.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with link and output-name configuration
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ModuleInventoryLinks.ResolvedIoSlots resolved = ModuleInventoryLinks.resolveAdjacentIoSlots(
                blockEntity, slotIndex, modes);

        List<Integer> inputSlots = resolved.inputs();
        List<Integer> outputSlots = resolved.outputs();
        List<IFluidHandler> tankInputs = resolveAdjacentTankInputs(level, blockEntity, slotIndex, modes);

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
        ItemStack mainItemSnapshot = mainItem.copy();
        ItemStack secondItemSnapshot = secondItem.copy();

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

            long requiredFluidLong = (long) menu.getCost() * 20L;
            if (requiredFluidLong > Integer.MAX_VALUE) return;
            int xpFluidCost = (int) requiredFluidLong;
            XpPayment payment = xpFluidCost == 0 ? null : findXpPayment(tankInputs, xpFluidCost);
            if (xpFluidCost > 0 && payment == null) return;

            int mainItemCost = Math.max(1, result.getCount());
            int secondItemCost = secondSlot == -1 ? 0 : Math.max(1, menu.repairItemCountCost);
            if (mainItem.getCount() < mainItemCost
                    || (secondSlot != -1 && secondItem.getCount() < secondItemCost)) return;

            int outputSlot = -1;
            for (int outSlot : outputSlots) {
                if (outSlot == mainSlot || outSlot == secondSlot) continue;
                if (itemHandler.insertItem(outSlot, result.copy(), true).isEmpty()) {
                    outputSlot = outSlot;
                    break;
                }
            }

            if (outputSlot == -1) return;

            FluidStack drainedExperience = FluidStack.EMPTY;
            if (payment != null) {
                FluidStack simulatedDrain = payment.handler().drain(
                        payment.fluid(), IFluidHandler.FluidAction.SIMULATE);
                if (simulatedDrain.getAmount() != xpFluidCost) return;
                drainedExperience = payment.handler().drain(payment.fluid(), IFluidHandler.FluidAction.EXECUTE);
                if (drainedExperience.getAmount() != xpFluidCost) {
                    if (!drainedExperience.isEmpty()) {
                        payment.handler().fill(drainedExperience, IFluidHandler.FluidAction.EXECUTE);
                    }
                    return;
                }
            }

            ItemStack outputBefore = itemHandler.getStackInSlot(outputSlot).copy();
            ItemStack outputRemainder = itemHandler.insertItem(outputSlot, result.copy(), false);
            if (!outputRemainder.isEmpty()) {
                int insertedAmount = result.getCount() - outputRemainder.getCount();
                if (insertedAmount > 0) itemHandler.extractItem(outputSlot, insertedAmount, false);
                if (!drainedExperience.isEmpty()) {
                    payment.handler().fill(drainedExperience, IFluidHandler.FluidAction.EXECUTE);
                }
                return;
            }

            ItemStack removedMain = itemHandler.extractItem(mainSlot, mainItemCost, false);
            ItemStack removedSecond = secondSlot == -1 ? ItemStack.EMPTY
                    : itemHandler.extractItem(secondSlot, secondItemCost, false);
            if (removedMain.getCount() != mainItemCost
                    || (secondSlot != -1 && removedSecond.getCount() != secondItemCost)) {
                itemHandler.setStackInSlot(mainSlot, mainItemSnapshot);
                if (secondSlot != -1) itemHandler.setStackInSlot(secondSlot, secondItemSnapshot);
                itemHandler.setStackInSlot(outputSlot, outputBefore);
                if (!drainedExperience.isEmpty()) {
                    payment.handler().fill(drainedExperience, IFluidHandler.FluidAction.EXECUTE);
                }
                return;
            }
            ModuleSoundHelper.play(level, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS,
                    1.0F, 0.9F + level.random.nextFloat() * 0.1F);
            ModuleObserverEvents.recordSuccessfulEvent(stack);
            blockEntity.setChanged();
        } finally {
            processingPlayer.getAbilities().instabuild = previousInstabuild;
        }
    }

    /** Resolves distinct linked Tank banks configured as inputs, avoiding duplicate bank handlers.
     *
     * @param level world used to resolve Tank banks
     * @param blockEntity machine containing the Tank links
     * @param slotIndex module-grid slot containing this module
     * @param modes configured direction modes
     * @return fluid handlers for the linked Tank banks
     */
    private List<IFluidHandler> resolveAdjacentTankInputs(Level level, MachineFrameworkBlockEntity blockEntity,
                                                          int slotIndex, Map<GridDirection, ProcessingMode> modes) {
        List<IFluidHandler> tanks = new ArrayList<>();
        List<Integer> bankIdentities = new ArrayList<>();
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            ProcessingMode mode = modes.get(direction);
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (mode != SlotMode.INPUT || adjacentSlot < 0
                    || !(blockEntity.getModuleHandler().getStackInSlot(adjacentSlot).getItem()
                    instanceof TankModuleItem)) continue;

            int bankIdentity = TankModuleItem.getTankBankIdentity(level, blockEntity, adjacentSlot);
            if (bankIdentities.contains(bankIdentity)) continue;
            bankIdentities.add(bankIdentity);
            IFluidHandler tank = TankModuleItem.getTankBankHandler(level, blockEntity, adjacentSlot,
                    blockEntity.getModuleHandler().getStackInSlot(adjacentSlot));
            if (tank != null) tanks.add(tank);
        }
        return tanks;
    }

    /** Finds a same-fluid Tank group that can simulate the requested XP-fluid payment.
     *
     * @param tanks linked Tank handlers to inspect
     * @param fluidAmount required fluid amount in millibuckets
     * @return handler and fluid payment when fully available, otherwise {@code null}
     */
    private XpPayment findXpPayment(List<IFluidHandler> tanks, int fluidAmount) {
        for (IFluidHandler source : tanks) {
            FluidStack fluid = source.getTanks() == 0 ? FluidStack.EMPTY : source.getFluidInTank(0);
            if (fluid.isEmpty() || !fluid.is(Tags.Fluids.EXPERIENCE)) continue;

            List<IFluidHandler> matchingTanks = new ArrayList<>();
            for (IFluidHandler tank : tanks) {
                FluidStack stored = tank.getTanks() == 0 ? FluidStack.EMPTY : tank.getFluidInTank(0);
                if (!stored.isEmpty() && FluidStack.isSameFluidSameComponents(fluid, stored)) {
                    matchingTanks.add(tank);
                }
            }
            IFluidHandler handler = new MachineFluidHandler(matchingTanks, false, true);
            FluidStack payment = fluid.copyWithAmount(fluidAmount);
            if (handler.drain(payment, IFluidHandler.FluidAction.SIMULATE).getAmount() == fluidAmount) {
                return new XpPayment(handler, payment);
            }
        }
        return null;
    }

    private record XpPayment(IFluidHandler handler, FluidStack fluid) {}

    /** Checks whether every enchantment in the source stack can be applied to the target. */
    private boolean supportsAllEnchantments(ItemStack target, ItemStack source) {
        for (var enchantment : EnchantmentHelper.getEnchantmentsForCrafting(source).entrySet()) {
            if (!target.supportsEnchantment(enchantment.getKey())) return false;
        }
        return true;
    }

}
