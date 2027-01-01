package com.thextrunner.praeteritum_futurum.inventory;

import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.function.IntUnaryOperator;

/**
 * GUI slot for inventory items in the machine config screen.
 * <p>
 * Extends SlotItemHandler to check whether the corresponding grid position
 * has an Inventory module or a module implementing {@link IModuleInventoryAccess}. Only those
 * slots allow placing and picking up items, preventing interaction with empty grid positions.
 */
public class ModuleAwareSlotItemHandler extends SlotItemHandler {
    /** The machine framework block entity this slot belongs to. */
    private final MachineFrameworkBlockEntity blockEntity;

    /** The slot index in the machine's grid. */
    private final int slotIndex;

    /** Maps the visible slot index to the machine's global grid index. */
    private final IntUnaryOperator machineSlotIndex;

    /**
     * Creates a module-aware inventory slot.
     *
     * @param blockEntity The machine framework block entity
     * @param index The slot index in the inventory handler
     * @param xPosition The X position in the GUI
     * @param yPosition The Y position in the GUI
     */
    public ModuleAwareSlotItemHandler(MachineFrameworkBlockEntity blockEntity, int index, int xPosition, int yPosition) {
        this(blockEntity, blockEntity.getInventoryHandler(), index, xPosition, yPosition, ignored -> index);
    }

    /** Creates a module-aware slot over a supplied item handler and grid-index mapping.
     *
     * @param blockEntity machine that owns the module and inventory grid
     * @param itemHandler backing item handler shown by the slot
     * @param index slot index within the supplied handler
     * @param xPosition slot x coordinate in the GUI
     * @param yPosition slot y coordinate in the GUI
     * @param machineSlotIndex maps the handler slot index to its machine grid slot
     */
    public ModuleAwareSlotItemHandler(MachineFrameworkBlockEntity blockEntity, IItemHandler itemHandler, int index,
                                      int xPosition, int yPosition, IntUnaryOperator machineSlotIndex) {
        super(itemHandler, index, xPosition, yPosition);
        this.blockEntity = blockEntity;
        this.slotIndex = index;
        this.machineSlotIndex = machineSlotIndex;
    }

    /**
     * Checks if an item can be placed in this slot.
     * Only allows placement if an Inventory module or {@link IModuleInventoryAccess} module is installed
     * at the corresponding grid position.
     *
     * @param stack stack the player is attempting to place
     * @return whether the installed module accepts the stack for this inventory slot
     */
    @Override
    public boolean mayPlace(@NotNull ItemStack stack) {
        int globalSlot = machineSlotIndex.applyAsInt(slotIndex);
        if (blockEntity.hasInventoryModule(globalSlot)) {
            return super.mayPlace(stack);
        }
        if (!blockEntity.hasModuleInventoryAccess(globalSlot)) return false;

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(globalSlot);
        return moduleStack.getItem() instanceof IModuleInventoryAccess inventoryAccess
                && inventoryAccess.isItemValidForInventorySlot(stack, blockEntity, globalSlot)
                && super.mayPlace(stack);
    }

    /**
     * Checks if an item can be picked up from this slot.
     * Only allows pickup from slots with an Inventory module or {@link IModuleInventoryAccess} module.
     *
     * @param player player attempting to pick up the stack
     * @return whether this machine slot exposes an inventory
     */
    @Override
    public boolean mayPickup(@NotNull Player player) {
        int globalSlot = machineSlotIndex.applyAsInt(slotIndex);
        // Allow pickup from Inventory modules and any module that exposes its own item handler
        return blockEntity.hasInventoryModule(globalSlot) || blockEntity.hasModuleInventoryAccess(globalSlot);
    }
}