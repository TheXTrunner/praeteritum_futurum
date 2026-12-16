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

public final class CrafterModulePanel implements ModulePanel {
    public static final int RECIPE_STATE = 0;
    public static final int CONTENTS_STATE = 1;
    public static final CrafterModulePanel INSTANCE = new CrafterModulePanel();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            PraeteritumFuturumMod.MODID, "crafter");

    private static final int PANEL_WIDTH = 140;
    private static final int PANEL_HEIGHT = 80;
    private static final int GRID_SIZE = CrafterModuleItem.GRID_SIZE;
    private static final int RESULT_SLOT = CrafterModuleItem.RESULT_SLOT;
    private static final int INVENTORY_SIZE = CrafterModuleItem.INVENTORY_SIZE;

    private CrafterModulePanel() {
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(18, 2, PANEL_WIDTH, PANEL_HEIGHT);
    }

    @Override
    public boolean isValidState(int state) {
        return state == RECIPE_STATE || state == CONTENTS_STATE;
    }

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

    @Override
    public boolean isMenuSlotActive(int panelSlot, int state) {
        return state == CONTENTS_STATE && panelSlot >= 0 && panelSlot < INVENTORY_SIZE;
    }

    private static final class CrafterMenuItemHandler implements IItemHandlerModifiable {
        private final MenuContext context;

        private CrafterMenuItemHandler(MenuContext context) {
            this.context = context;
        }

        @Override
        public int getSlots() {
            return INVENTORY_SIZE;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStackHandler inventory = getInventory();
            return inventory == null ? ItemStack.EMPTY : inventory.getStackInSlot(slot);
        }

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

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStackHandler inventory = getInventory();
            if (slot < 0 || slot >= INVENTORY_SIZE || !canEditContents(slot) || inventory == null) {
                return ItemStack.EMPTY;
            }
            return inventory.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            ItemStackHandler inventory = getInventory();
            return inventory == null ? 0 : inventory.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            ItemStack moduleStack = getActiveModuleStack();
            return slot >= 0 && slot < GRID_SIZE && canEditContents(slot) && !moduleStack.isEmpty()
                    && CrafterModuleItem.acceptsIngredient(moduleStack, slot, stack, context.registries());
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            ItemStackHandler inventory = getInventory();
            if (inventory != null && slot >= 0 && slot < INVENTORY_SIZE) {
                inventory.setStackInSlot(slot, stack);
            }
        }

        private boolean canEditContents(int slot) {
            int moduleSlot = context.getActiveModuleSlot();
            return slot >= 0 && slot < INVENTORY_SIZE && moduleSlot >= 0
                    && context.isModulePanelSlotActive(moduleSlot, slot)
                    && context.canEditConfiguration();
        }

        private ItemStack getActiveModuleStack() {
            ItemStack moduleStack = context.getActiveModuleStack();
            return moduleStack.getItem() instanceof CrafterModuleItem ? moduleStack : ItemStack.EMPTY;
        }

        private ItemStackHandler getInventory() {
            int moduleSlot = context.getActiveModuleSlot();
            ItemStack moduleStack = getActiveModuleStack();
            if (moduleStack.isEmpty()) return null;
            CrafterModuleItem crafter = (CrafterModuleItem) moduleStack.getItem();
            return crafter.getOrCreateInventoryHandler(context, moduleSlot, moduleStack);
        }
    }
}