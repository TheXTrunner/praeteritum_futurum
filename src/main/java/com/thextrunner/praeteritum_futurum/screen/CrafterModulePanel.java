package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/** Server-safe layout and slot policy for the Crafter's recipe and contents panel. */
public final class CrafterModulePanel implements ModulePanel {
    /** Panel state that displays recipe filters as ghost items. */
    public static final int RECIPE_STATE = 0;
    /** Panel state that exposes the Crafter's editable inventory slots. */
    public static final int CONTENTS_STATE = 1;
    /** Shared immutable panel definition used by Crafter modules. */
    public static final CrafterModulePanel INSTANCE = new CrafterModulePanel();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            PraeteritumFuturumMod.MODID, "crafter");

    private static final int PANEL_WIDTH = 140;
    private static final int PANEL_HEIGHT = 80;
    private static final int GRID_SIZE = CrafterModuleItem.GRID_SIZE;
    private static final int RESULT_SLOT = CrafterModuleItem.RESULT_SLOT;
    private static final int INVENTORY_SIZE = CrafterModuleItem.INVENTORY_SIZE;

    /** Keeps panel instances shared through {@link #INSTANCE}. */
    private CrafterModulePanel() {
    }

    /** Returns the stable registry ID used to associate this panel with a Crafter module.
     *
     * @return Crafter panel ID
     */
    @Override
    public ResourceLocation getId() {
        return ID;
    }

    /** Returns the panel rectangle relative to the machine configuration screen.
     *
     * @return panel bounds
     */
    @Override
    public Bounds getBounds() {
        return new Bounds(18, 2, PANEL_WIDTH, PANEL_HEIGHT);
    }

    /** Accepts only the recipe-filter and inventory-content panel states.
     *
     * @param state panel state value to validate
     * @return whether the state selects a supported Crafter view
     */
    @Override
    public boolean isValidState(int state) {
        return state == RECIPE_STATE || state == CONTENTS_STATE;
    }

    /** Creates the Crafter's recipe-grid and result menu slots using its guarded inventory view.
     *
     * @param context active module panel context
     * @return slot definitions in inventory order, with the result placed to the right of the grid
     */
    @Override
    public List<SlotDefinition> createMenuSlots(MenuContext context) {
        IItemHandlerModifiable handler = new CrafterMenuItemHandler(context);
        List<SlotDefinition> slots = new ArrayList<>(INVENTORY_SIZE);
        for (int cell = 0; cell < INVENTORY_SIZE; cell++) {
            int x = cell == RESULT_SLOT ? 120 : 30 + cell % 3 * 18;
            int y = cell == RESULT_SLOT ? 40 : 22 + cell / 3 * 18;
            slots.add(new SlotDefinition(cell, handler, cell, x, y));
        }
        return slots;
    }

    /** Enables editable menu slots only while the contents view is active.
     *
     * @param panelSlot slot index within this panel
     * @param state current panel state
     * @return whether the slot belongs to the Crafter inventory and is currently displayed
     */
    @Override
    public boolean isMenuSlotActive(int panelSlot, int state) {
        return state == CONTENTS_STATE && panelSlot >= 0 && panelSlot < INVENTORY_SIZE;
    }

    private static final class CrafterMenuItemHandler implements IItemHandlerModifiable {
        private final MenuContext context;

        /** Binds the Crafter slot view to the active configuration menu.
         *
         * @param context menu state used to resolve the module, permissions, and registries
         */
        private CrafterMenuItemHandler(MenuContext context) {
            this.context = context;
        }

        /** Returns the module inventory's fixed slot count.
         *
         * @return Crafter inventory slot count
         */
        @Override
        public int getSlots() {
            return INVENTORY_SIZE;
        }

        /** Reads a slot from the active Crafter inventory, or an empty stack if none is active.
         *
         * @param slot inventory slot index
         * @return current slot contents, or empty when no Crafter inventory is available
         */
        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStackHandler inventory = getInventory();
            return inventory == null ? ItemStack.EMPTY : inventory.getStackInSlot(slot);
        }

        /** Inserts only valid recipe ingredients into editable grid slots.
         *
         * @param slot inventory slot index
         * @param stack offered item stack
         * @param simulate whether to simulate without changing the inventory
         * @return uninserted remainder, or the original stack when insertion is not permitted
         */
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            ItemStackHandler inventory = getInventory();
            ItemStack moduleStack = getActiveModuleStack();
            if (slot < 0 || slot >= GRID_SIZE || !canEditContents(slot) || moduleStack.isEmpty()
                    || !CrafterModuleItem.acceptsIngredient(moduleStack, slot, stack, context.registries())
                    || inventory == null) {
                return stack;
            }
            return inventory.insertItem(slot, stack, simulate);
        }

        /** Extracts from an editable in-range Crafter inventory slot.
         *
         * @param slot inventory slot index
         * @param amount maximum amount to extract
         * @param simulate whether to simulate without changing the inventory
         * @return extracted stack, or empty when the slot is unavailable or not editable
         */
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStackHandler inventory = getInventory();
            if (slot < 0 || slot >= INVENTORY_SIZE || !canEditContents(slot) || inventory == null) {
                return ItemStack.EMPTY;
            }
            return inventory.extractItem(slot, amount, simulate);
        }

        /** Returns the active inventory's slot limit, or zero when no Crafter is selected.
         *
         * @param slot inventory slot index
         * @return item limit for that slot, or zero without an active inventory
         */
        @Override
        public int getSlotLimit(int slot) {
            ItemStackHandler inventory = getInventory();
            return inventory == null ? 0 : inventory.getSlotLimit(slot);
        }

        /** Checks the module's ingredient filter and the current configuration-edit permissions.
         *
         * @param slot inventory slot index
         * @param stack item stack to validate
         * @return whether this item can be placed in the editable recipe grid slot
         */
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            ItemStack moduleStack = getActiveModuleStack();
            return slot >= 0 && slot < GRID_SIZE && canEditContents(slot) && !moduleStack.isEmpty()
                    && CrafterModuleItem.acceptsIngredient(moduleStack, slot, stack, context.registries());
        }

        /** Replaces an in-range stack when the selected module still has an inventory.
         *
         * @param slot inventory slot index
         * @param stack replacement stack
         */
        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            ItemStackHandler inventory = getInventory();
            if (inventory != null && slot >= 0 && slot < INVENTORY_SIZE) {
                inventory.setStackInSlot(slot, stack);
            }
        }

        /** Checks that the slot is active in the panel and the player may edit module configuration.
         *
         * @param slot inventory slot index
         * @return whether menu operations may edit this slot
         */
        private boolean canEditContents(int slot) {
            int moduleSlot = context.getActiveModuleSlot();
            return slot >= 0 && slot < INVENTORY_SIZE && moduleSlot >= 0
                    && context.isModulePanelSlotActive(moduleSlot, slot)
                    && context.canEditConfiguration();
        }

        /** Returns the active stack only when it contains a Crafter Module.
         *
         * @return active Crafter stack, or empty for another item or no active module
         */
        private ItemStack getActiveModuleStack() {
            ItemStack moduleStack = context.getActiveModuleStack();
            return moduleStack.getItem() instanceof CrafterModuleItem ? moduleStack : ItemStack.EMPTY;
        }

        /** Resolves or creates the selected Crafter's persisted inventory handler.
         *
         * @return active Crafter inventory, or {@code null} when no Crafter module is selected
         */
        private ItemStackHandler getInventory() {
            int moduleSlot = context.getActiveModuleSlot();
            ItemStack moduleStack = getActiveModuleStack();
            if (moduleStack.isEmpty()) return null;
            CrafterModuleItem crafter = (CrafterModuleItem) moduleStack.getItem();
            return crafter.getOrCreateInventoryHandler(context, moduleSlot, moduleStack);
        }
    }
}