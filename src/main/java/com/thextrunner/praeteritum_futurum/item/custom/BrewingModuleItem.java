package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverActionEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSoundHelper;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.util.BrewingRecipeItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Automates vanilla brewing-stand recipes using linked potion and ingredient inventories. */
public class BrewingModuleItem extends ProcessingModuleItem
        implements IModuleRedstoneControl, IModuleObserverActionEvents {
    /** Returns configured potion and ingredient directions for the machine overview. */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        return getConfiguredDirectionSummary(stack);
    }

    /** Returns the current fuel and brewing progress lines for the machine overview.
     *
     * @param stack installed Brewing module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @return localized burn and brew status lines
     */
    @Override
    protected List<Component> getMachineOverviewStatus(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                       int slotIndex) {
        return getBurnAndCookStatus(blockEntity, slotIndex);
    }

    /** Modes for potion inputs and ingredient inventories connected to the Brewing Module. */
    public enum SlotMode implements ProcessingMode {
        /** Ignores this grid direction. */
        DISABLED("D", 0xFF555555, "This slot is ignored", Role.DISABLED),
        /** Pulls potion items from the adjacent inventory. */
        POTION("P", 0xFF9933CC, "Use potion items from the adjacent inventory", Role.INPUT) {
            /** Returns the flow direction rendered for potion input links. */
            @Override public ModuleFlowIndicator.FlowDirection getFlowDirection() {
                return ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE;
            }
        },
        /** Pulls brewing ingredients from the adjacent inventory. */
        INGREDIENT("G", 0xFF33CC66, "Use ingredients from the adjacent inventory", Role.OTHER) {
            /** Returns the flow direction rendered for ingredient links. */
            @Override public ModuleFlowIndicator.FlowDirection getFlowDirection() {
                return ModuleFlowIndicator.FlowDirection.INTO_MODULE;
            }
        };

        private final String labelChar;
        private final int color;
        private final String description;
        private final Role role;

        /** Creates a brewing link mode with its label, color, description, and inventory role. */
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

    private static final String NBT_KEY = "BrewingModes";
    private static final int BREW_TIME = 200; // ticks per brew stage, matching vanilla

    /** Creates the Brewing Module item.
     *
     * @param properties item properties supplied during registration
     */
    public BrewingModuleItem(Properties properties) {
        super(properties);
    }

    /** Draws the Brewing Module face texture in its module-grid slot.
     *
     * @param graphics GUI graphics context
     * @param slot screen slot occupied by this module
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack, MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "textures/gui/container/brewing_module_overlay.png"),
                slot.x, slot.y,
                0.0f, 0.0f,
                16, 16,
                16, 16
        );
    }

    /** Draws the stored fuel and brew progress bars when machine state is available.
     *
     * @param graphics GUI graphics context
     * @param slotX left edge of the module slot
     * @param slotY top edge of the module slot
     * @param stack installed module stack
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     */
    @Override
    public void renderModuleStatusOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                          MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity != null) {
            int fuelTime = blockEntity.getModuleData(slotIndex, 0);
            int fuelTimeTotal = blockEntity.getModuleData(slotIndex, 1);
            int brewTime = blockEntity.getModuleData(slotIndex, 2);
            int brewTimeTotal = blockEntity.getModuleData(slotIndex, 3);

            renderInsetProgressBar(graphics, slotX + 3, slotY + 7, fuelTime, fuelTimeTotal, 0xFFFF6600);
            renderInsetProgressBar(graphics, slotX + 3, slotY + 8, brewTime, brewTimeTotal, 0xFF00FFCC);
        }
    }

    /** Returns the CustomData key that stores this module's direction modes. */
    @Override
    public String getModuleConfigKey() {
        return NBT_KEY;
    }

    /** Indicates that this module has no center configuration slot.
     *
     * @return {@code false}; fuel and ingredients use linked inventory slots
     */
    @Override
    public boolean hasConfigSlot() {
        return false; // No config slot needed - fuel and ingredient both use adjacent slots
    }

    /** Allows the three potion positions of a brewing batch to be linked.
     *
     * @return maximum potion input links
     */
    @Override
    public int getMaxInputs() {
        return 3; // 3 potion slots
    }

    /** Returns zero because potion outputs replace their input stacks in place.
     *
     * @return maximum separate output links
     */
    @Override
    public int getMaxOutputs() {
        return 0; // In-place brewing: potions transform in their slots
    }

    /**
     * Returns the maximum number of ingredient slots (always 1 for brewing).
     *
     * @return number of ingredient links supported
     */
    public int getMaxIngredients() {
        return 1;
    }

    /** Limits a linked ingredient inventory to one item per slot for queueing.
     *
     * @param blockEntity machine containing the module and inventory
     * @param moduleSlotIndex module-grid slot containing this module
     * @param inventorySlotIndex linked inventory module slot being queried
     * @return one for the ingredient link, or zero to use the default limit
     */
    @Override
    public int getInventorySlotLimit(MachineFrameworkBlockEntity blockEntity, int moduleSlotIndex, int inventorySlotIndex) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(blockEntity.getModuleHandler().getStackInSlot(moduleSlotIndex), NBT_KEY);

        for (GridDirection dir : GridDirection.VALUES) {
            int adjSlot = dir.getAdjacentSlotIndex(moduleSlotIndex, blockEntity.getGridRows());
            if (adjSlot < 0) continue;

            ItemStack adjModule = blockEntity.getModuleHandler().getStackInSlot(adjSlot);
            if (!adjModule.is(com.thextrunner.praeteritum_futurum.item.ModItems.INVENTORY_MODULE.get())) {
                continue;
            }

            ProcessingMode mode = modes.get(dir);
            if (mode == SlotMode.INGREDIENT && adjSlot == inventorySlotIndex) {
                return 1; // Limit ingredient slot to 1 item for proper queuing
            }
        }
        return 0; // Use default limit for non-ingredient slots
    }

    /** Lists disabled, potion-input, and ingredient-input modes supported by this module.
     *
     * @return supported direction modes
     */
    @Override
    public SlotMode[] getSupportedModes() {
        // POTION and INGREDIENT modes for brewing; no OUTPUT since brewing is in-place
        return new SlotMode[]{SlotMode.DISABLED, SlotMode.POTION, SlotMode.INGREDIENT};
    }

    /** Maps potion and ingredient modes to their respective configured link limits.
     *
     * @param mode mode whose limit is requested
     * @return maximum links for the mode, or the inherited default
     */
    @Override
    protected int getMaxForMode(ProcessingMode mode) {
        if (mode == SlotMode.POTION) return getMaxInputs();
        if (mode == SlotMode.INGREDIENT) return getMaxIngredients();
        return super.getMaxForMode(mode);
    }

    /** Advances fuel, brewing progress, and in-place potion transformations for one module tick.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing this module
     * @param stack installed module stack
     */
    @Override
    protected void processModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Map<GridDirection, ProcessingMode> modes = getSlotModes(stack, NBT_KEY);

        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        ItemStackHandler itemHandler = blockEntity.getInventoryHandler();

        // Resolve potion slots and ingredient slot by their dedicated modes
        List<Integer> potionSlots = new java.util.ArrayList<>();
        int ingredientSlot = -1;

        for (GridDirection dir : GridDirection.VALUES) {
            int adjSlot = dir.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjSlot < 0) continue;

            ItemStack adjModule = moduleHandler.getStackInSlot(adjSlot);
            if (!adjModule.is(com.thextrunner.praeteritum_futurum.item.ModItems.INVENTORY_MODULE.get())) {
                continue;
            }

            ProcessingMode mode = modes.get(dir);
            if (mode == SlotMode.POTION && potionSlots.size() < getMaxInputs()) {
                potionSlots.add(adjSlot);
            } else if (mode == SlotMode.INGREDIENT && ingredientSlot == -1) {
                ingredientSlot = adjSlot;
            }
        }

        // Auto-detect fuel: if ingredient slot has Blaze Powder and fuel is depleted, use it as fuel
        // This runs regardless of potion slot config so the module can fuel up even with minimal setup
        if (ingredientSlot >= 0) {
            ItemStack ingredientItem = itemHandler.getStackInSlot(ingredientSlot);
            if (!ingredientItem.isEmpty() && ingredientItem.is(Items.BLAZE_POWDER)) {
                int fuelTime = blockEntity.getModuleData(slotIndex, 0);
                if (fuelTime <= 0) {
                    itemHandler.extractItem(ingredientSlot, 1, false);
                    int fuelTimeNew = 20;
                    blockEntity.setModuleData(slotIndex, 0, fuelTimeNew);
                    blockEntity.setModuleData(slotIndex, 1, fuelTimeNew);
                    return;
                }
            }
        }

        // Need at least 3 potion slots and 1 ingredient slot for brewing
        if (potionSlots.size() < 3 || ingredientSlot == -1) {
            return;
        }

        // Get the item in the ingredient slot
        ItemStack ingredientItem = itemHandler.getStackInSlot(ingredientSlot);
        if (ingredientItem.isEmpty()) {
            return;
        }

        // Check fuel state
        int fuelTime = blockEntity.getModuleData(slotIndex, 0);
        int brewTime = blockEntity.getModuleData(slotIndex, 2);
        int brewTimeTotal = blockEntity.getModuleData(slotIndex, 3);

        if (brewTimeTotal <= 0) {
            brewTimeTotal = BREW_TIME;
            blockEntity.setModuleData(slotIndex, 3, brewTimeTotal);
        }

        boolean isBurning = fuelTime > 0;

        // If item is Blaze Powder, but we're already burning, treat it as a brewing ingredient (Strength potion)
        // This allows Blaze Powder to work as both fuel (when depleted) and ingredient (when burning)

        // Check if at least one potion has a valid recipe
        boolean anyValidRecipe = false;
        for (int inSlot : potionSlots) {
            ItemStack potion = itemHandler.getStackInSlot(inSlot);
            if (!potion.isEmpty() && hasBrewingRecipe(level, potion, ingredientItem)) {
                anyValidRecipe = true;
                break;
            }
        }

        // Brew potions in-place
        if (isBurning && anyValidRecipe) {
            // Increment brew timer once per tick for the entire batch
            brewTime++;
            blockEntity.setModuleData(slotIndex, 2, brewTime);

            if (brewTime >= brewTimeTotal) {
                // Batch complete: apply results to all potions with valid recipes
                boolean brewedAnyPotion = false;
                for (int inSlot : potionSlots) {
                    ItemStack potion = itemHandler.getStackInSlot(inSlot);
                    if (potion.isEmpty()) continue;
                    if (!hasBrewingRecipe(level, potion, ingredientItem)) continue;

                    ItemStack result = getBrewingResult(level, potion, ingredientItem);
                    if (result.isEmpty()) continue;

                    // Replace the input potion with the brewed result in the same slot (in-place)
                    itemHandler.setStackInSlot(inSlot, result.copy());
                    brewedAnyPotion = true;
                }

                // Consume one ingredient from the ingredient slot
                itemHandler.extractItem(ingredientSlot, 1, false);

                // Decrement fuel (one batch per brew cycle)
                fuelTime--;
                blockEntity.setModuleData(slotIndex, 0, fuelTime);

                // Reset brew timer and clear progress data
                blockEntity.setModuleData(slotIndex, 2, 0);
                GridModuleBase.clearSavedModuleChannels(stack);
                ModuleSoundHelper.play(level, pos, SoundEvents.BREWING_STAND_BREW);
                if (brewedAnyPotion) ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
            }
        } else if (isBurning && brewTime > 0) {
            brewTime = Math.max(0, brewTime - 2);
            blockEntity.setModuleData(slotIndex, 2, brewTime);
        }
    }

    /** Reads the potion registry holder stored in an item stack.
     *
     * @param stack potion item stack
     * @return its potion holder, or empty when no potion contents are present
     */
    private static Optional<Holder<Potion>> getPotionHolder(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return contents != null ? contents.potion() : Optional.empty();
    }

    /** Checks whether the input potion and ingredient form a supported brewing transformation.
     *
     * @param level world passed from the module processing context
     * @param inputPotion potion stack to transform
     * @param ingredient proposed brewing ingredient
     * @return whether a regular or splash/lingering conversion is available
     */
    private static boolean hasBrewingRecipe(Level level, ItemStack inputPotion, ItemStack ingredient) {
        if (inputPotion.isEmpty() || ingredient.isEmpty()) {
            return false;
        }

        // Splash conversion: any potion + gunpowder
        if (BrewingRecipeItem.isSplashConversion(ingredient)) {
            return inputPotion.is(Items.POTION) || inputPotion.is(Items.SPLASH_POTION) || inputPotion.is(Items.LINGERING_POTION);
        }

        // Lingering conversion: splash potion + dragon breath
        if (BrewingRecipeItem.isLingeringConversion(ingredient)) {
            return inputPotion.is(Items.SPLASH_POTION);
        }

        // Regular potion recipe
        return getPotionHolder(inputPotion).map(potion ->
                BrewingRecipeItem.hasRecipe(potion, ingredient)).orElse(false);
    }

    /** Builds the transformed potion stack for a supported ingredient.
     *
     * @param level world passed from the module processing context
     * @param inputPotion potion stack to transform
     * @param ingredient brewing ingredient
     * @return transformed potion stack, or empty when no output is available
     */
    private static ItemStack getBrewingResult(Level level, ItemStack inputPotion, ItemStack ingredient) {
        // Splash conversion: potion -> splash_potion
        if (BrewingRecipeItem.isSplashConversion(ingredient)) {
            Optional<Holder<Potion>> potionOpt = getPotionHolder(inputPotion);
            if (potionOpt.isEmpty()) return ItemStack.EMPTY;
            ItemStack result = new ItemStack(Items.SPLASH_POTION, 1);
            result.set(DataComponents.POTION_CONTENTS, new PotionContents(potionOpt, Optional.empty(), Collections.emptyList()));
            return result;
        }

        // Lingering conversion: splash_potion -> lingering_potion
        if (BrewingRecipeItem.isLingeringConversion(ingredient)) {
            Optional<Holder<Potion>> potionOpt = getPotionHolder(inputPotion);
            if (potionOpt.isEmpty()) return ItemStack.EMPTY;
            ItemStack result = new ItemStack(Items.LINGERING_POTION, 1);
            result.set(DataComponents.POTION_CONTENTS, new PotionContents(potionOpt, Optional.empty(), Collections.emptyList()));
            return result;
        }

        // Regular potion recipe: keep the same item type
        Holder<Potion> outputPotion = getPotionHolder(inputPotion)
                .map(potion -> BrewingRecipeItem.getOutput(potion, ingredient))
                .orElse(null);

        if (outputPotion == null) {
            return ItemStack.EMPTY;
        }

        ItemStack result = inputPotion.copy();
        result.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.of(outputPotion), Optional.empty(), Collections.emptyList()));
        return result;
    }
}
