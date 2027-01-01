package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.experience.GrindstoneExperienceRouting;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.module.links.ModuleFluidLinks;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Processes eligible equipment in a Grindstone and routes its experience to linked Tanks when available. */
public class GrindstoneModuleItem extends ProcessingModuleItem
        implements IModuleRedstoneControl, IModuleObserverOutput {
    /** Returns the configured inventory and Tank link summary for the machine overview. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Direction modes supported by the Grindstone's adjacent inventory and Tank links. */
    public enum SlotMode implements ProcessingMode {
        /** Leaves the adjacent grid direction unused. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls grindable items from an adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        /** Routes processed output to an inventory and experience to an adjacent Tank. */
        OUTPUT("O", 0xFFCC3333, "Send the result to an inventory; route XP to an adjacent Tank", Role.OUTPUT);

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

    private static final String NBT_KEY = "GrindstoneModes";

    /** Creates a Grindstone Module with the supplied item properties.
     *
     * @param properties item registration properties
     */
    public GrindstoneModuleItem(Properties properties) {
        super(properties);
    }

    /** Uses the successful-operation counter as the Observer output state. */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return ModuleObserverEvents.getCount(moduleStack);
    }

    /** Allows Inventory and Tank Modules to connect to this module. */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.TANK);
    }

    /** Draws the Grindstone face texture and inherited configuration-slot marker.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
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

    /** Allows one adjacent inventory for processed output.
     *
     * @return maximum output links
     */
    @Override
    public int getMaxOutputs() {
        return 1;
    }

    /** Allows one linked Tank to receive the Grindstone's experience reward.
     *
     * @return maximum Tank output links
     */
    @Override
    public int getMaxTankOutputs() {
        return 1;
    }

    /** Grinds eligible input equipment, routes the result, and sends XP to a linked Tank when configured.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with its link configuration
     */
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

        boolean hasTankOutput = !ModuleFluidLinks.resolveAdjacentTankSlots(blockEntity, slotIndex, modes).isEmpty();
        itemHandler.setStackInSlot(outSlot, resultStack);
        if (hasTankOutput) {
            GrindstoneExperienceRouting.runWithRouter(serverLevel, pos,
                    (rewardLevel, rewardPos, experiencePoints) -> {
                        if (experiencePoints <= 0 || experiencePoints > Integer.MAX_VALUE / 20) return false;
                        boolean filled = ModuleFluidLinks.fillAdjacentTankModuleExact(rewardLevel,
                                blockEntity, slotIndex, modes,
                                new FluidStack(ModFluids.EXPERIENCE.get(), experiencePoints * 20));
                        if (filled) blockEntity.setChanged();
                        return filled;
                    }, () -> menu.getSlot(GrindstoneMenu.RESULT_SLOT).onTake(processingPlayer, resultStack));
        } else {
            menu.getSlot(GrindstoneMenu.RESULT_SLOT).onTake(processingPlayer, resultStack);
        }
        for (int recipeInputSlot : recipeInputSlots) {
            itemHandler.extractItem(recipeInputSlot, 1, false);
        }
        ModuleObserverEvents.recordSuccessfulEvent(stack);
        blockEntity.setChanged();
        ModuleSoundHelper.play(level, pos, SoundEvents.GRINDSTONE_USE);
    }

    /** Lists the disabled, input, and output modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.OUTPUT};
    }
}