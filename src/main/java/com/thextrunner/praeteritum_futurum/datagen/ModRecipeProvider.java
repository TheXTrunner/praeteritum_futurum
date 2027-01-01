package com.thextrunner.praeteritum_futurum.datagen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.recipe.AdvancedFrameworkRecipe;
import com.thextrunner.praeteritum_futurum.recipe.DataCleaningRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.IConditionBuilder;
import org.jetbrains.annotations.NotNull;
import java.util.concurrent.CompletableFuture;

/**
 * Generates recipe JSON files for all mod recipes.
 * <p>
 * Defines crafting recipes for all mod items including tools, modules, and materials.
 * Also registers the custom DataCleaningRecipe (special recipe type) for clearing
 * module and blueprint configuration data.
 * <p>
 * Recipe patterns follow a consistent theme: modules are crafted by surrounding
 * their corresponding vanilla block with refined scrap, while tools use salvage scrap.
 */
public class ModRecipeProvider extends RecipeProvider implements IConditionBuilder {
    /** Creates the recipe provider with access to registries needed by recipe generation.
     *
     * @param output generated-resource output location
     * @param registries asynchronous registry lookup for recipe conditions and values
     */
    public ModRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    /** Emits the mod's shaped, shapeless, and special crafting recipes.
     *
     * @param recipeOutput destination for generated recipes
     */
    @Override
    protected void buildRecipes(@NotNull RecipeOutput recipeOutput) {
        // Anomaly Compass: Resonates with ancient tech signals.
        // Lore: Quartz acts as a frequency conductor, while Amethyst focuses and amplifies subtle energy signatures.
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.ANOMALY_COMPASS.get())
                .define('C', Items.COMPASS)
                .define('Q', Items.QUARTZ)
                .define('A', Items.AMETHYST_SHARD)
                .pattern("QAQ")
                .pattern("ACA")
                .pattern("QAQ")
                .unlockedBy("has_compass", has(Items.COMPASS))
                .save(recipeOutput);

        // Yool (Wrench): Y-shape made of salvage scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.YOOL.get())
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .pattern("S S")
                .pattern(" S ")
                .pattern(" S ")
                .unlockedBy("has_salvage_scrap", has(ModItems.SALVAGE_SCRAP.get()))
                .save(recipeOutput);

        // Experience Siphon: diamond focus framed by lapis and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.EXPERIENCE_SIPHON.get())
                .define('D', Items.DIAMOND)
                .define('L', Items.LAPIS_LAZULI)
                .define('R', ModItems.REFINED_SCRAP.get())
                .pattern("DRD")
                .pattern("RLR")
                .pattern("DRD")
                .unlockedBy("has_diamond", has(Items.DIAMOND))
                .save(recipeOutput);

        // Machine Framework: Strange artifact center, salvage scrap corners, refined scrap sides
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.MACHINE_FRAMEWORK_ITEM.get())
                .define('A', ModItems.STRANGE_ARTIFACT.get())
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .pattern("SRS")
                .pattern("RAR")
                .pattern("SRS")
                .unlockedBy("has_strange_artifact", has(ModItems.STRANGE_ARTIFACT.get()))
                .save(recipeOutput);

        SpecialRecipeBuilder.special(AdvancedFrameworkRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(
                        PraeteritumFuturumMod.MODID, "advanced_framework"));

        // Inventory Module: Chest surrounded by salvage scrap (outputs 27)
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.INVENTORY_MODULE.get(), 27)
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .define('C', Items.CHEST)
                .pattern("SSS")
                .pattern("SCS")
                .pattern("SSS")
                .unlockedBy("has_salvage_scrap", has(ModItems.SALVAGE_SCRAP.get()))
                .save(recipeOutput);

        // Tank Module: Cauldron surrounded by salvage scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.TANK_MODULE.get())
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .define('C', Items.CAULDRON)
                .pattern("SSS")
                .pattern("SCS")
                .pattern("SSS")
                .unlockedBy("has_salvage_scrap", has(ModItems.SALVAGE_SCRAP.get()))
                .save(recipeOutput);

        // Catcher Module: Hopper with refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.CATCHER_MODULE.get(),5)
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('H', Items.HOPPER)
                .pattern(" R ")
                .pattern("RHR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // IO Module: Hopper with salvage scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.IO_MODULE.get(),5)
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .define('H', Items.HOPPER)
                .pattern(" S ")
                .pattern("SHS")
                .pattern(" S ")
                .unlockedBy("has_salvage_scrap", has(ModItems.SALVAGE_SCRAP.get()))
                .save(recipeOutput);

        // Filter Module: Iron bars and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.FILTER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('I', Items.IRON_BARS)
                .pattern(" R ")
                .pattern("RIR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Smelting Module: Furnace and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.SMELTING_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('F', Items.FURNACE)
                .pattern(" R ")
                .pattern("RFR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Blast Module: Blast furnace and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.BLAST_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('B', Items.BLAST_FURNACE)
                .pattern(" R ")
                .pattern("RBR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Smoker Module: Smoker and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.SMOKER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('S', Items.SMOKER)
                .pattern(" R ")
                .pattern("RSR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Stonecutter Module: Stonecutter and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.STONECUTTER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('S', Items.STONECUTTER)
                .pattern(" R ")
                .pattern("RSR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Crafter Module: vanilla Crafter and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.CRAFTER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('C', Items.CRAFTER)
                .pattern(" R ")
                .pattern("RCR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Composter Module: Composter and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.COMPOSTER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('C', Items.COMPOSTER)
                .pattern(" R ")
                .pattern("RCR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Grindstone Module: Grindstone and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.GRINDSTONE_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('G', Items.GRINDSTONE)
                .pattern(" R ")
                .pattern("RGR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Cartography Module: Cartography table and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.CARTOGRAPHY_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('C', Items.CARTOGRAPHY_TABLE)
                .pattern(" R ")
                .pattern("RCR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Anvil Module: Anvil and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.ANVIL_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('A', Items.ANVIL)
                .pattern(" R ")
                .pattern("RAR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Brewing Module: Brewing stand and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.BREWING_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('B', Items.BREWING_STAND)
                .pattern(" R ")
                .pattern("RBR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Ejection Module: Dispenser and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.EJECTION_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('D', Items.DISPENSER)
                .pattern(" R ")
                .pattern("RDR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Feeder Module: Hay bale and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.FEEDER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('H', Items.HAY_BLOCK)
                .pattern(" R ")
                .pattern("RHR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Apiary Module: Beehive and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.APIARY_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('H', Items.BEEHIVE)
                .pattern(" R ")
                .pattern("RHR")
                .pattern(" R ")
                .unlockedBy("has_beehive", has(Items.BEEHIVE))
                .save(recipeOutput);

        // Forester Module: an iron axe reinforced with refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.FORESTER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('A', Items.IRON_AXE)
                .pattern(" R ")
                .pattern("RAR")
                .pattern(" R ")
                .unlockedBy("has_iron_axe", has(Items.IRON_AXE))
                .save(recipeOutput);

        // Grinder Module: iron sword and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.GRINDER_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('S', Items.IRON_SWORD)
                .pattern(" R ")
                .pattern("RSR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.FISHING_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('B', Items.BARREL)
                .pattern(" R ")
                .pattern("RBR")
                .pattern(" R ")
                .unlockedBy("has_barrel", has(Items.BARREL))
                .save(recipeOutput);

        // Jukebox Module: Jukebox and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.JUKEBOX_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('J', Items.JUKEBOX)
                .pattern(" R ")
                .pattern("RJR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Block Manipulator: Piston and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.BLOCK_MANIPULATOR_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('P', Items.PISTON)
                .pattern(" R ")
                .pattern("RPR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Redstone Module: Comparator and refined scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.REDSTONE_MODULE.get())
                .define('R', ModItems.REFINED_SCRAP.get())
                .define('C', Items.COMPARATOR)
                .pattern(" R ")
                .pattern("RCR")
                .pattern(" R ")
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Signal Source: comparator calibrated with quartz and redstone dust
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.SIGNAL_SOURCE.get())
                .define('Q', Items.QUARTZ)
                .define('R', Items.REDSTONE)
                .define('C', Items.COMPARATOR)
                .pattern(" Q ")
                .pattern("RCR")
                .pattern(" R ")
                .unlockedBy("has_comparator", has(Items.COMPARATOR))
                .save(recipeOutput);

        // Block Detector: observer calibrated with quartz and redstone dust
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.BLOCK_DETECTOR.get())
                .define('O', Items.OBSERVER)
                .define('Q', Items.QUARTZ)
                .define('R', Items.REDSTONE)
                .pattern(" Q ")
                .pattern("ROR")
                .pattern(" Q ")
                .unlockedBy("has_observer", has(Items.OBSERVER))
                .save(recipeOutput);

        // Item Detector: hopper calibrated with quartz and redstone dust
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.ITEM_DETECTOR.get())
                .define('H', Items.HOPPER)
                .define('Q', Items.QUARTZ)
                .define('R', Items.REDSTONE)
                .pattern(" Q ")
                .pattern("RHR")
                .pattern(" Q ")
                .unlockedBy("has_hopper", has(Items.HOPPER))
                .save(recipeOutput);

        // Entity Detector: target sensor calibrated with an observer and redstone dust
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.ENTITY_DETECTOR.get())
                .define('O', Items.OBSERVER)
                .define('Q', Items.ENDER_EYE)
                .define('R', Items.REDSTONE)
                .pattern(" Q ")
                .pattern("ROR")
                .pattern(" Q ")
                .unlockedBy("has_observer", has(Items.OBSERVER))
                .save(recipeOutput);

        // Unified Data Cleaning Recipe for modules and blueprints
        SpecialRecipeBuilder.special(DataCleaningRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "data_cleaning"));

        // Salvage Cutter: Diamond sword and salvage scrap
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.SALVAGE_CUTTER.get())
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .define('P', Items.DIAMOND_SWORD)
                .pattern("S S")
                .pattern(" P ")
                .pattern("S S")
                .unlockedBy("has_salvage_scrap", has(ModItems.SALVAGE_SCRAP.get()))
                .save(recipeOutput);

        // Blueprint: 1 Refined Scrap + 1 Paper (Shapeless)
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.BLUEPRINT.get())
                .requires(Items.PAPER)
                .requires(ModItems.REFINED_SCRAP.get())
                .unlockedBy("has_refined_scrap", has(ModItems.REFINED_SCRAP.get()))
                .save(recipeOutput);

        // Scrap Block: 9 Salvage Scrap → 1 Scrap Block (compact form)
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.SCRAP_BLOCK_ITEM.get())
                .define('S', ModItems.SALVAGE_SCRAP.get())
                .pattern("SSS")
                .pattern("SSS")
                .pattern("SSS")
                .unlockedBy("has_salvage_scrap", has(ModItems.SALVAGE_SCRAP.get()))
                .save(recipeOutput);

        // Scrap Block → 9 Salvage Scrap (reversible)
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.SALVAGE_SCRAP.get(), 9)
                .define('B', ModItems.SCRAP_BLOCK_ITEM.get())
                .pattern("B  ")
                .unlockedBy("has_scrap_block", has(ModItems.SCRAP_BLOCK_ITEM.get()))
                .save(recipeOutput);
    }
}