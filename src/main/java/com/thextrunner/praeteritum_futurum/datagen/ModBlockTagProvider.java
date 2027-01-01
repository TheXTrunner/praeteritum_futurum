package com.thextrunner.praeteritum_futurum.datagen;

import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * Generates block tag JSON files for the mod's blocks.
 * <p>
 * Defines which blocks belong to mod-specific tags (e.g., salvage_blocks)
 * and registers blocks with vanilla mining tags (pickaxe-mineable, iron-tool-required).
 */
public class ModBlockTagProvider extends BlockTagsProvider {
    /** Creates the block tag provider.
     *
     * @param output generated-resource output location
     * @param lookupProvider asynchronous registry lookup used to resolve block holders
     * @param existingFileHelper helper for validating referenced resource files, when available
     */
    public ModBlockTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, PraeteritumFuturumMod.MODID, existingFileHelper);
    }

    /** Adds the mod's block tags and required mining-tool tags.
     *
     * @param provider registry lookup used while resolving tag entries
     */
    @Override
    protected void addTags(HolderLookup.@NotNull Provider provider) {
        this.tag(ModTags.Blocks.SALVAGE_BLOCKS).add(
                ModBlocks.SALVAGE_FRAMING.get(),
                ModBlocks.ADVANCED_SALVAGE.get()
        );

        // Only register the Machine Framework for pickaxe mining so it handles tool checks correctly
        this.tag(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE).add(
                ModBlocks.MACHINE_FRAMEWORK.get(),
                ModBlocks.ADVANCED_FRAMEWORK.get()
        );

        this.tag(net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL).add(
                ModBlocks.MACHINE_FRAMEWORK.get(),
                ModBlocks.ADVANCED_FRAMEWORK.get()
        );
    }
}