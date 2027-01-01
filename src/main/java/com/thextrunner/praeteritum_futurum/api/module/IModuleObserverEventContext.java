package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.world.item.ItemStack;

/** Minimal machine access required to record a committed module action for an Observer. */
public interface IModuleObserverEventContext {
    /** Returns the installed module stack at the requested grid slot, or {@link ItemStack#EMPTY}.
     *
     * @param moduleSlot machine grid slot to inspect
     * @return installed stack, or {@link ItemStack#EMPTY} when the slot has no module
     */
    ItemStack getObserverModuleStack(int moduleSlot);

    /** Marks the changed module stack and its machine for persistence and synchronization.
     *
     * @param moduleSlot machine grid slot whose module state changed
     */
    void markObserverModuleChanged(int moduleSlot);
}