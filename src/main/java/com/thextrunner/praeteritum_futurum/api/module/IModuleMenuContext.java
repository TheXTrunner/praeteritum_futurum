package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The menu operations exposed to module-owned container callbacks.
 * <p>
 * This contract lets menu providers work with the shared module-config host without depending
 * on its concrete implementation. The returned slots are live menu slots; callers may update
 * their contents but must not add or remove entries from the list.
 */
public interface IModuleMenuContext {
    /**
     * Returns the live stack installed in the module slot being configured.
     * Callers should not retain the stack beyond the menu operation that uses it.
     */
    ItemStack getModuleStack();

    /** @return the configured module's slot index in the Machine Framework grid */
    int getSlotIndexInMachine();

    /** @return the world position of the Machine Framework */
    BlockPos getBlockPos();

    /** Returns the live menu slots; callers must not add or remove entries. */
    List<Slot> getSlots();

    /** @return the number of leading slots owned by this module-config menu */
    int getModuleSlotCount();

    /** @return the stack currently carried by the menu, or an empty stack */
    ItemStack getCarried();

    /** Synchronizes the menu's current slot and data state with its viewers. */
    void broadcastChanges();

    /** Runs the host menu's normal slot-click handling. */
    void handleVanillaClick(int slotId, int button, ClickType clickType, Player player);

    /** Runs the host menu's normal quick-move handling. */
    ItemStack handleVanillaQuickMove(Player player, int index);
}