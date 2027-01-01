package com.thextrunner.praeteritum_futurum.client.jei;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.recipe.AdvancedFrameworkRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/** Supplies JEI with the ingredient and result display for the data-preserving Advanced Framework recipe. */
@JeiPlugin
public final class AdvancedFrameworkJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(
            PraeteritumFuturumMod.MODID, "jei_plugin");

    /** Returns the stable identifier used by JEI to register this plugin. */
    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return UID;
    }

    /** Registers the dynamic recipe with JEI's standard crafting category. */
    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        registration.getCraftingCategory().addExtension(AdvancedFrameworkRecipe.class,
                new ICraftingCategoryExtension<>() {
                    /** Includes this special recipe even though JEI's default crafting handler omits it. */
                    @Override
                    public boolean isHandled(RecipeHolder<AdvancedFrameworkRecipe> recipeHolder) {
                        return true;
                    }

                    /** Displays the shapeless inputs and the plain Advanced Framework output. */
                    @Override
                    public void setRecipe(RecipeHolder<AdvancedFrameworkRecipe> recipeHolder,
                                          IRecipeLayoutBuilder builder,
                                          ICraftingGridHelper craftingGridHelper,
                                          IFocusGroup focuses) {
                        List<List<ItemStack>> inputs = List.of(
                                List.of(new ItemStack(ModItems.MACHINE_FRAMEWORK_ITEM.get())),
                                List.of(new ItemStack(ModItems.STRANGE_ARTIFACT.get())));
                        craftingGridHelper.createAndSetInputs(builder, inputs, 0, 0);
                        craftingGridHelper.createAndSetOutputs(builder,
                                List.of(new ItemStack(ModItems.ADVANCED_FRAMEWORK_ITEM.get())));
                    }
                });
    }
}