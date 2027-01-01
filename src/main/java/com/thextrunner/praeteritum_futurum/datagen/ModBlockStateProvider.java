package com.thextrunner.praeteritum_futurum.datagen;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Generates block state and block model JSON files for the mod's blocks.
 * <p>
 * Registers simple blocks with automatic item models. The Machine Framework tiers
 * use hand-crafted blockstates and models in src/main/resources/ and are not
 * generated here.
 */
public class ModBlockStateProvider extends BlockStateProvider {
    /** Creates the block state and block model provider.
     *
     * @param output generated-resource output location
     * @param existingFileHelper helper for validating referenced resource files
     */
    public ModBlockStateProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, PraeteritumFuturumMod.MODID, existingFileHelper);
    }

    /** Registers block states and generated models for blocks managed by data generation. */
    @Override
    protected void registerStatesAndModels() {
        // Registers standard simple blocks with automatic item models
        simpleBlockWithItem(ModBlocks.SALVAGE_FRAMING.get(), cubeAll(ModBlocks.SALVAGE_FRAMING.get()));
        simpleBlockWithItem(ModBlocks.ADVANCED_SALVAGE.get(), cubeAll(ModBlocks.ADVANCED_SALVAGE.get()));
        simpleBlockWithItem(ModBlocks.SCRAP_BLOCK.get(), cubeAll(ModBlocks.SCRAP_BLOCK.get()));

        // Machine Frameworks use hand-crafted blockstates, block models, and item models
        // in src/main/resources/ - not generated here
    }
}