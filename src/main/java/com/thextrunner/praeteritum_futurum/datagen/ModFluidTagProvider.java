package com.thextrunner.praeteritum_futurum.datagen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.FluidTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.Tags;

import java.util.concurrent.CompletableFuture;

/** Generates tags shared by the source and flowing variants of mod fluids. */
public class ModFluidTagProvider extends FluidTagsProvider {
    /** Creates the fluid tag provider.
     *
     * @param output generated-resource output location
     * @param lookupProvider asynchronous registry lookup used to resolve fluid holders
     * @param existingFileHelper helper for validating referenced resource files
     */
    public ModFluidTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                               ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, PraeteritumFuturumMod.MODID, existingFileHelper);
    }

    /** Adds the shared tag containing the source and flowing Experience fluid variants.
     *
     * @param lookupProvider registry lookup used while resolving fluid tag entries
     */
    @Override
    protected void addTags(HolderLookup.Provider lookupProvider) {
        tag(Tags.Fluids.EXPERIENCE).add(ModFluids.EXPERIENCE.get(), ModFluids.FLOWING_EXPERIENCE.get());
    }
}