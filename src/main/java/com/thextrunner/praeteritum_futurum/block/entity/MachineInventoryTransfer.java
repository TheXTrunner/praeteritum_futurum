package com.thextrunner.praeteritum_futurum.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared capability lookup and item-transfer operations used by machine I/O modules.
 */
final class MachineInventoryTransfer {
    /** Prevents instances of this static transfer helper. */
    private MachineInventoryTransfer() {
    }

    /**
     * Finds an automation inventory at the given adjacent block position, preferring a block capability.
     * If none exists, one alive entity in that block volume is randomly selected from those exposing
     * the automation item-handler capability.
     *
     * @param level world containing the adjacent position
     * @param adjacentPos position to inspect
     * @param blockAccessSide side from which to query the capability
     * @return the block handler or one qualifying entity handler, or {@code null} when none is available
     */
    @Nullable
    static IItemHandler resolveAdjacentInventory(Level level, BlockPos adjacentPos, Direction blockAccessSide) {
        IItemHandler blockHandler = level.getCapability(
                Capabilities.ItemHandler.BLOCK,
                adjacentPos,
                blockAccessSide
        );
        if (blockHandler != null) return blockHandler;

        List<IItemHandler> entityHandlers = new ArrayList<>();
        for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(adjacentPos), Entity::isAlive)) {
            IItemHandler entityHandler = entity.getCapability(
                    Capabilities.ItemHandler.ENTITY_AUTOMATION,
                    blockAccessSide
            );
            if (entityHandler != null) {
                entityHandlers.add(entityHandler);
            }
        }

        if (entityHandlers.isEmpty()) return null;
        return entityHandlers.get(level.random.nextInt(entityHandlers.size()));
    }

    /**
     * Transfers at most one item from the first source slot that can insert into the target, honoring filters
     * linked to both the I/O module and adjacent module.
     *
     * @param machine machine whose module links define filter behavior and whose state changes on transfer
     * @param source handler to extract items from
     * @param target handler to insert items into
     * @param ioModuleSlot grid slot of the I/O module performing the transfer
     * @param targetSlotIndex grid slot of the adjacent module whose filter context applies
     * @return number of items moved, or {@code 0} when no item could be transferred
     */
    static int transferItems(MachineFrameworkBlockEntity machine, IItemHandler source, IItemHandler target,
                             int ioModuleSlot, int targetSlotIndex) {
        for (int i = 0; i < source.getSlots(); i++) {
            ItemStack extracted = source.extractItem(i, 1, true);

            if (!extracted.isEmpty()) {
                if (ModuleItemFilterResolver.isItemBlocked(machine, extracted, ioModuleSlot, targetSlotIndex)) {
                    continue;
                }

                ItemStack remainder = extracted.copy();

                for (int j = 0; j < target.getSlots(); j++) {
                    remainder = target.insertItem(j, remainder, false);
                    if (remainder.isEmpty()) break;
                }

                int moved = extracted.getCount() - remainder.getCount();
                if (moved > 0) {
                    source.extractItem(i, moved, false);
                    machine.setChanged();
                    return moved;
                }
            }
        }
        return 0;
    }
}