package com.thextrunner.praeteritum_futurum.item;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Checks whether a Framework item contains saved machine data for its tooltip. */
public final class MachineFrameworkItemTooltip {
    /** Prevents construction of this static tooltip helper. */
    private MachineFrameworkItemTooltip() {
    }

    /** Checks whether a standard or Advanced Framework item contains saved module or inventory data.
     * Legacy Block Manipulator item data is recognized for compatibility.
     *
     * @param stack item stack to inspect
     * @return whether the stack is a Framework item with saved machine contents
     */
    public static boolean hasSavedContents(ItemStack stack) {
        if (!stack.is(ModBlocks.MACHINE_FRAMEWORK.get().asItem())
                && !stack.is(ModBlocks.ADVANCED_FRAMEWORK.get().asItem())) {
            return false;
        }

        CustomData blockEntityData = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (containsMachineData(blockEntityData)) {
            return true;
        }

        // Continue recognizing older Block Manipulator items that stored the BE tag in CUSTOM_DATA.
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null
                && containsMachineData(customData.copyTag().getCompound("BlockEntityTag"));
    }

    /** Checks whether optional custom data contains a machine inventory or module entry.
     *
     * @param data custom data to inspect
     * @return whether the data contains saved machine contents
     */
    private static boolean containsMachineData(CustomData data) {
        return data != null && containsMachineData(data.copyTag());
    }

    /** Checks whether a compound tag contains serialized modules or inventory.
     *
     * @param tag compound tag to inspect
     * @return whether the tag contains saved machine contents
     */
    private static boolean containsMachineData(CompoundTag tag) {
        return tag.contains("Modules") || tag.contains("Inventory");
    }
}