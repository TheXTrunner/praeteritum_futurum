package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Utilities for modules whose Observer output represents successful completed actions. */
public final class ModuleObserverEvents {
    /** Custom data key storing the successful-action counter on a module stack. */
    public static final String EVENT_COUNT_KEY = "PraeteritumFuturumObserverEvents";

    /** Prevents construction of this static Observer event helper. */
    private ModuleObserverEvents() {}

    /** Returns the number of successful actions recorded on this module stack.
     *
     * @param moduleStack module stack whose event counter is read
     * @return recorded event count, or zero when no counter is present
     */
    public static long getCount(ItemStack moduleStack) {
        CustomData customData = moduleStack.get(DataComponents.CUSTOM_DATA);
        return customData == null ? 0L : customData.copyTag().getLong(EVENT_COUNT_KEY);
    }

    /** Records one committed action so an adjacent Observer can detect it.
     *
     * @param moduleStack module stack whose successful-action counter is incremented
     */
    public static void recordSuccessfulEvent(ItemStack moduleStack) {
        CustomData customData = moduleStack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = customData == null ? new CompoundTag() : customData.copyTag();
        long count = tag.getLong(EVENT_COUNT_KEY);
        tag.putLong(EVENT_COUNT_KEY, count == Long.MAX_VALUE ? 0L : count + 1L);
        moduleStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Records one committed action on an installed module and marks its machine data dirty.
     *
     * @param context machine access used to resolve and mark the installed module
     * @param slotIndex installed module's grid slot
     */
    public static void recordSuccessfulEvent(IModuleObserverEventContext context, int slotIndex) {
        if (context == null || slotIndex < 0) return;
        ItemStack moduleStack = context.getObserverModuleStack(slotIndex);
        if (moduleStack.isEmpty()) return;
        recordSuccessfulEvent(moduleStack);
        context.markObserverModuleChanged(slotIndex);
    }
}