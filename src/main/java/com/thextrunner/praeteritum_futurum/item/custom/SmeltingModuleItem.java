package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAmbientSound;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverActionEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.module.links.ModuleFluidLinks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Smelting Module — adds furnace smelting capability to the Machine Framework.
 * <p>
 * Extends ProcessingModuleItem to provide standard furnace-style smelting: takes an
 * input item and fuel, smelts over 200 ticks, and outputs the result. Supports three
 * slot modes: INPUT for items to smelt, FUEL for fuel items, and OUTPUT for results.
 * <p>
 * Renders a custom overlay showing burn time (orange bar) and cook progress (cyan bar).
 */
public class SmeltingModuleItem extends ProcessingModuleItem
        implements IModuleAmbientSound, IModuleRedstoneControl, IModuleObserverActionEvents {
    /** Returns the configured input, fuel, and output direction summary. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Shows the live burn and smelting progress percentages in the machine overview. */
    @Override
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        return getBurnAndCookStatus(blockEntity, slotIndex);
    }

    /** Direction modes for Smelting input, fuel, and result inventories. */
    public enum SlotMode implements ProcessingMode {
        /** Leaves an adjacent grid direction unused. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls smeltable input from the adjacent inventory. */
        INPUT("I", 0xFF3366CC, "Pull items from the adjacent inventory for processing", Role.INPUT),
        /** Pulls fuel from the adjacent inventory. */
        FUEL("F", 0xFFCC9933, "Use items from the adjacent inventory as fuel", Role.OTHER) {
            /** Marks fuel as traveling from the linked inventory into the module. */
            @Override public ModuleFlowIndicator.FlowDirection getFlowDirection() {
                return ModuleFlowIndicator.FlowDirection.INTO_MODULE;
            }
        },
        /** Routes smelted output to the adjacent inventory. */
        OUTPUT("O", 0xFFCC3333, "Send processed items to the adjacent inventory", Role.OUTPUT);

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a direction mode with its label, color, tooltip, and transfer role. */
        SlotMode(String labelChar, int color, String description, Role role) {
            this.labelChar = labelChar;
            this.color = color;
            this.description = description;
            this.role = role;
        }

        /** Returns the compact label displayed for this direction mode. */
        @Override public String getLabelChar() { return labelChar; }
        /** Returns the color used to render this direction mode. */
        @Override public int getColor() { return color; }
        /** Returns the user-facing explanation of this direction mode. */
        @Override public String getDescription() { return description; }
        /** Returns the transfer role used to select compatible adjacent inventories. */
        @Override public Role getRole() { return role; }
    }

    /** NBT key for storing the module's slot mode configuration. */
    private static final String NBT_KEY = "SmeltingModes";

    /**
     * Constructs the Smelting Module with the given properties.
     *
     * @param properties The item properties
     */
    public SmeltingModuleItem(Properties properties) {
        super(properties);
    }

    /** Allows adjacent Inventory and Tank Modules to provide processing inputs, fuel, and outputs. */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.TANK);
    }

    /** Limits this module to one linked Tank output for cooking experience. */
    @Override
    public int getMaxTankOutputs() {
        return 1;
    }

    /** Draws the furnace face overlay in the module's grid slot.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/smelting_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
    }

    /** Renders the module's current burn and smelting progress bars.
     *
     * @param graphics GUI graphics context
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the module
     */
    @Override
    public void renderModuleStatusOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                          MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity != null) {
            int burnTime = blockEntity.getModuleData(slotIndex, 0);
            int burnTimeTotal = blockEntity.getModuleData(slotIndex, 1);
            int cookTime = blockEntity.getModuleData(slotIndex, 2);
            int cookTimeTotal = blockEntity.getModuleData(slotIndex, 3);

            renderInsetProgressBar(graphics, slotX + 3, slotY + 7, burnTime, burnTimeTotal, 0xFFFF6600);
            renderInsetProgressBar(graphics, slotX + 3, slotY + 8, cookTime, cookTimeTotal, 0xFF00FFCC);
        }
    }

    /** Returns the stable CustomData key that stores this module's direction modes. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Requires one linked inventory for input items. */
    @Override
    public int getMaxInputs() {
        return 1;
    }

    /** Requires one linked inventory for smelted output. */
    @Override
    public int getMaxOutputs() {
        return 1;
    }

    /** Advances furnace-style smelting using adjacent input, fuel, and output inventories.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack with its direction configuration
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();

        int inputSlot = -1;
        int fuelSlot = -1;
        int outputSlot = -1;

        for (GridDirection dir : GridDirection.VALUES) {
            int adjSlot = dir.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjSlot < 0) continue;

            ItemStack adjModule = moduleHandler.getStackInSlot(adjSlot);
            if (!adjModule.is(ModItems.INVENTORY_MODULE.get())) {
                continue;
            }

            ProcessingMode mode = modes.get(dir);
            if (mode == SlotMode.INPUT && inputSlot == -1) {
                inputSlot = adjSlot;
            } else if (mode == SlotMode.FUEL && fuelSlot == -1) {
                fuelSlot = adjSlot;
            } else if (mode == SlotMode.OUTPUT && outputSlot == -1) {
                outputSlot = adjSlot;
            }
        }

        if (inputSlot == -1 || fuelSlot == -1 || outputSlot == -1) {
            return;
        }

        int burnTime = blockEntity.getModuleData(slotIndex, 0);
        int cookTime = blockEntity.getModuleData(slotIndex, 2);
        int cookTimeTotal = blockEntity.getModuleData(slotIndex, 3);
        if (cookTimeTotal <= 0) {
            cookTimeTotal = 200;
            blockEntity.setModuleData(slotIndex, 3, cookTimeTotal);
        }

        ItemStack inputStack = itemHandler.getStackInSlot(inputSlot);
        ItemStack fuelStack = itemHandler.getStackInSlot(fuelSlot);

        boolean isBurning = burnTime > 0;

        if (isBurning) {
            burnTime--;
            blockEntity.setModuleData(slotIndex, 0, burnTime);
        }

        SingleRecipeInput recipeInput = new SingleRecipeInput(inputStack);
        Optional<RecipeHolder<SmeltingRecipe>> recipe = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, recipeInput, level);

        boolean canSmelt = !inputStack.isEmpty() && recipe.isPresent();
        ItemStack result = canSmelt
                ? recipe.get().value().assemble(recipeInput, level.registryAccess())
                : ItemStack.EMPTY;
        ItemStack currentOutput = itemHandler.getStackInSlot(outputSlot);
        boolean hasSpace = canSmelt && !result.isEmpty() && (currentOutput.isEmpty()
                || (ItemStack.isSameItemSameComponents(currentOutput, result)
                && currentOutput.getCount() + result.getCount() <= currentOutput.getMaxStackSize()));

        if (!isBurning && hasSpace && !fuelStack.isEmpty()) {
            int fuelBurnTime = fuelStack.getBurnTime(RecipeType.SMELTING);
            if (fuelBurnTime > 0 && consumeFuel(itemHandler, fuelSlot)) {
                burnTime = fuelBurnTime;
                blockEntity.setModuleData(slotIndex, 0, burnTime);
                blockEntity.setModuleData(slotIndex, 1, fuelBurnTime);
                isBurning = true;
            }
        }

        if (isBurning && hasSpace) {
            cookTime++;
            blockEntity.setModuleData(slotIndex, 2, cookTime);
            if (cookTime >= cookTimeTotal) {
                blockEntity.setModuleData(slotIndex, 2, 0);
                itemHandler.extractItem(inputSlot, 1, false);
                if (currentOutput.isEmpty()) {
                    itemHandler.setStackInSlot(outputSlot, result.copy());
                } else {
                    currentOutput.grow(result.getCount());
                }

                ModuleFluidLinks.routeCookingExperience(level, pos, blockEntity, slotIndex, modes,
                        recipe.get().value().getExperience());

                GridModuleBase.clearSavedModuleChannels(stack);
                ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
            }
        } else if (cookTime > 0) {
            cookTime = Math.max(0, cookTime - 2);
            blockEntity.setModuleData(slotIndex, 2, cookTime);
        }
    }

    /** Plays a furnace crackle occasionally while the module has remaining burn time.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack
     */
    @Override
    public void tickAmbientSound(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                 int slotIndex, ItemStack stack) {
        if (blockEntity.getModuleData(slotIndex, 0) > 0) {
            ModuleSoundHelper.playRandomly(level, pos, SoundEvents.FURNACE_FIRE_CRACKLE, 200);
        }
    }

    /** Lists the disabled, input, fuel, and output link modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.INPUT, SlotMode.FUEL, SlotMode.OUTPUT};
    }

    /** Restricts fuel routing to one adjacent inventory while preserving base limits for other roles.
     *
     * @param mode direction mode whose maximum link count is requested
     * @return maximum supported links for the mode
     */
    @Override
    protected int getMaxForMode(ProcessingMode mode) {
        if (mode == SlotMode.FUEL) return 1;
        return super.getMaxForMode(mode);
    }

}