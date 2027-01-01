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
     *
     * @return live installed module stack
     */
    ItemStack getModuleStack();

    /** Returns the configured module's slot index in the machine grid.
     *
     * @return configured module slot index
     */
    int getSlotIndexInMachine();

    /** Returns the world position of the machine containing the module.
     *
     * @return machine block position
     */
    BlockPos getBlockPos();

    /** Returns the live menu slots; callers must not add or remove entries.
     *
     * @return live menu slot list
     */
    List<Slot> getSlots();

    /** Returns the number of leading slots owned by this module-config menu.
     *
     * @return module-specific slot count
     */
    int getModuleSlotCount();

    /** Returns the stack currently carried by the menu.
     *
     * @return carried stack, or an empty stack when the cursor is clear
     */
    ItemStack getCarried();

    /** Synchronizes the menu's current slot and data state with its viewers. */
    void broadcastChanges();

    /** Runs the host menu's normal slot-click handling.
     *
     * @param slotId clicked menu slot, or a negative ID for an outside click
     * @param button mouse button or click-specific button value
     * @param clickType kind of inventory click
     * @param player player performing the click
     */
    void handleVanillaClick(int slotId, int button, ClickType clickType, Player player);

    /** Runs the host menu's normal quick-move handling.
     *
     * @param player player performing the transfer
     * @param index clicked menu slot index
     * @return original stack when a move occurs, or an empty stack when nothing moves
     */
    ItemStack handleVanillaQuickMove(Player player, int index);
}