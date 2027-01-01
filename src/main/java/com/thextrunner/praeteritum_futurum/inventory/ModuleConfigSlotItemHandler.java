package com.thextrunner.praeteritum_futurum.inventory;

import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.function.IntUnaryOperator;

/**
 * GUI slot for module configuration in the machine config screen.
 * <p>
 * Extends SlotItemHandler to add validation: only machine modules can be placed,
 * and modules cannot be picked up if their corresponding inventory slot contains items.
 * Also delegates to the module's mayPickupModule method for additional checks.
 */
public class ModuleConfigSlotItemHandler extends SlotItemHandler {
    /** The machine framework block entity this slot belongs to. */
    private final MachineFrameworkBlockEntity blockEntity;

    /** The slot index in the machine's grid. */
    private final int slotIndex;

    /** Maps the visible slot index to the machine's global grid index. */
    private final IntUnaryOperator machineSlotIndex;

    /**
     * Creates a module config slot.
     *
     * @param blockEntity The machine framework block entity
     * @param index The slot index in the module handler
     * @param xPosition The X position in the GUI
     * @param yPosition The Y position in the GUI
     */
    public ModuleConfigSlotItemHandler(MachineFrameworkBlockEntity blockEntity, int index, int xPosition, int yPosition) {
        this(blockEntity, blockEntity.getModuleHandler(), index, xPosition, yPosition, ignored -> index);
    }

    /** Creates a module-config slot over a supplied handler and grid-index mapping.
     *
     * @param blockEntity machine whose configuration is edited by the slot
     * @param itemHandler backing module item handler
     * @param index slot index within the supplied handler
     * @param xPosition slot x coordinate in the GUI
     * @param yPosition slot y coordinate in the GUI
     * @param machineSlotIndex maps the handler slot index to its machine grid slot
     */
    public ModuleConfigSlotItemHandler(MachineFrameworkBlockEntity blockEntity, IItemHandler itemHandler, int index,
                                       int xPosition, int yPosition, IntUnaryOperator machineSlotIndex) {
        super(itemHandler, index, xPosition, yPosition);
        this.blockEntity = blockEntity;
        this.slotIndex = index;
        this.machineSlotIndex = machineSlotIndex;
    }

    /** Allows only machine-module items that the backing handler accepts. */
    @Override
    public boolean mayPlace(ItemStack stack) {
        return stack.is(ModTags.Items.MACHINE_MODULES) && super.mayPlace(stack);
    }

    /**
     * Checks if the module can be picked up from this slot.
     * Prevents pickup if the corresponding inventory slot contains items
     * or if the module itself disallows pickup.
     */
    @Override
    public boolean mayPickup(@NotNull Player player) {
        int slotIndex = machineSlotIndex.applyAsInt(this.slotIndex);
        if (!blockEntity.canEditConfiguration(player)) {
            return false;
        }
        if (blockEntity.hasModuleConfigViewers(slotIndex)) {
            return false;
        }
        // Check if the inventory slot is empty
        if (!blockEntity.getInventoryHandler().getStackInSlot(slotIndex).isEmpty()) {
            return false;
        }
        // Check if the module itself allows being picked up
        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
        if (!moduleStack.isEmpty() && moduleStack.getItem() instanceof BaseModuleItem baseModule) {
            return baseModule.mayPickupModule(blockEntity.getLevel(), blockEntity.getBlockPos(), blockEntity, slotIndex, moduleStack);
        }
        return true;
    }

    /** Limits a module configuration slot to one item. */
    @Override
    public int getMaxStackSize() {
        return 1;
    }
}