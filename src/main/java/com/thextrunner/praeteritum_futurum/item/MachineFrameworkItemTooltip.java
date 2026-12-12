package com.thextrunner.praeteritum_futurum.item;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Checks whether a Machine Framework item contains saved machine data for its tooltip. */
public final class MachineFrameworkItemTooltip {
    private MachineFrameworkItemTooltip() {
    }

    public static boolean hasSavedContents(ItemStack stack) {
        if (!stack.is(ModBlocks.MACHINE_FRAMEWORK.get().asItem())) {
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

    private static boolean containsMachineData(CustomData data) {
        return data != null && containsMachineData(data.copyTag());
    }

    private static boolean containsMachineData(CompoundTag tag) {
        return tag.contains("Modules") || tag.contains("Inventory");
    }
}