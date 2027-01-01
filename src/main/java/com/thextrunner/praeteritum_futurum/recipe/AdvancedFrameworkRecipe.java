package com.thextrunner.praeteritum_futurum.recipe;

import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

/** Converts a Machine Framework item and Strange Artifact into an Advanced Framework item. */
public class AdvancedFrameworkRecipe extends CustomRecipe {
    /** Creates the recipe with the supplied crafting-book category.
     *
     * @param category category used by the recipe system
     */
    public AdvancedFrameworkRecipe(CraftingBookCategory category) {
        super(category);
    }

    /**
     * Checks for a Machine Framework stack and a Strange Artifact stack in separate occupied slots.
     * All other slots must be empty.
     *
     * @param input crafting grid to inspect
     * @param level world in which the recipe is being checked
     * @return whether the grid contains the required pair of items
     */
    @Override
    public boolean matches(@NotNull CraftingInput input, @NotNull Level level) {
        int machineFrameworks = 0;
        int strangeArtifacts = 0;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(ModItems.MACHINE_FRAMEWORK_ITEM.get())) {
                machineFrameworks++;
            } else if (stack.is(ModItems.STRANGE_ARTIFACT.get())) {
                strangeArtifacts++;
            } else {
                return false;
            }
        }
        return machineFrameworks == 1 && strangeArtifacts == 1;
    }

    /**
     * Creates an Advanced Framework and copies the input framework's block-entity data when present.
     *
     * @param input crafting grid containing the framework to upgrade
     * @param registries registry lookup supplied by the crafting system
     * @return the upgraded framework, or an empty stack if no Machine Framework is present
     */
    @Override
    public @NotNull ItemStack assemble(@NotNull CraftingInput input, HolderLookup.@NotNull Provider registries) {
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (!stack.is(ModItems.MACHINE_FRAMEWORK_ITEM.get())) {
                continue;
            }

            ItemStack advancedFramework = new ItemStack(ModItems.ADVANCED_FRAMEWORK_ITEM.get());
            CustomData blockEntityData = stack.get(DataComponents.BLOCK_ENTITY_DATA);
            if (blockEntityData != null) {
                advancedFramework.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(blockEntityData.copyTag()));
            }
            return advancedFramework;
        }
        return ItemStack.EMPTY;
    }

    /**
     * Requires a crafting grid with at least two slots for the two ingredients.
     *
     * @param width crafting-grid width
     * @param height crafting-grid height
     * @return whether the grid has at least two slots
     */
    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    /**
     * @return serializer registered for the Advanced Framework upgrade recipe
     */
    @Override
    public @NotNull RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.ADVANCED_FRAMEWORK.get();
    }
}