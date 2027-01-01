package com.thextrunner.praeteritum_futurum.datagen;

import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.ModTags;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.IModuleFamily;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFamily;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * Generates item tag JSON files for all mod items.
 * <p>
 * Defines the module tag hierarchy:
 * <ul>
 *   <li>machine_modules: all modules (parent tag)</li>
 *   <li>logistics_modules: modules declared as {@link ModuleFamily#LOGISTICS}</li>
 *   <li>configurable_modules: modules with a config screen</li>
 *   <li>redstone_control_modules: registered modules that declare the redstone-control capability</li>
 *   <li>processing_modules: modules declared as {@link ModuleFamily#PROCESSING}</li>
 *   <li>blueprints: the Blueprint utility item</li>
 * </ul>
 */
public class ModItemTagProvider extends ItemTagsProvider {
    /** Creates the item tag provider.
     *
     * @param output generated-resource output location
     * @param lookupProvider asynchronous registry lookup used to resolve item holders
     * @param blockTagLookup asynchronous lookup for generated block tags
     * @param existingFileHelper helper for validating referenced resource files, when available
     */
    public ModItemTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, CompletableFuture<TagLookup<Block>> blockTagLookup, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, blockTagLookup, PraeteritumFuturumMod.MODID, existingFileHelper);
    }

    /** Generates the module-family, capability, and Blueprint item tags.
     *
     * @param provider registry lookup used while resolving tag entries
     */
    @Override
    protected void addTags(HolderLookup.@NotNull Provider provider) {
        this.tag(ModTags.Items.MACHINE_MODULES).add(
                ModItems.INVENTORY_MODULE.get(),
                ModItems.TANK_MODULE.get(),
                ModItems.CATCHER_MODULE.get(),
                ModItems.IO_MODULE.get(),
                ModItems.FILTER_MODULE.get(),
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get(),
                ModItems.STONECUTTER_MODULE.get(),
                ModItems.CRAFTER_MODULE.get(),
                ModItems.COMPOSTER_MODULE.get(),
                ModItems.GRINDSTONE_MODULE.get(),
                ModItems.CARTOGRAPHY_MODULE.get(),
                ModItems.ANVIL_MODULE.get(),
                ModItems.BREWING_MODULE.get(),
                ModItems.EJECTION_MODULE.get(),
                ModItems.FEEDER_MODULE.get(),
                ModItems.APIARY_MODULE.get(),
                ModItems.FORESTER_MODULE.get(),
                ModItems.FISHING_MODULE.get(),
                ModItems.GRINDER_MODULE.get(),
                ModItems.BLOCK_MANIPULATOR_MODULE.get(),
                ModItems.JUKEBOX_MODULE.get(),
                ModItems.REDSTONE_MODULE.get()
        );

        this.tag(ModTags.Items.LOGISTICS_MODULES).add(getItemsInFamily(ModuleFamily.LOGISTICS));

        this.tag(ModTags.Items.CONFIGURABLE_MODULES).add(
                ModItems.IO_MODULE.get(),
                ModItems.FILTER_MODULE.get(),
                ModItems.TANK_MODULE.get(),
                ModItems.CATCHER_MODULE.get(),
                ModItems.APIARY_MODULE.get(),
                ModItems.FORESTER_MODULE.get(),
                ModItems.FISHING_MODULE.get(),
                ModItems.SMELTING_MODULE.get(),
                ModItems.BLAST_MODULE.get(),
                ModItems.SMOKER_MODULE.get(),
                ModItems.STONECUTTER_MODULE.get(),
                ModItems.CRAFTER_MODULE.get(),
                ModItems.COMPOSTER_MODULE.get(),
                ModItems.GRINDSTONE_MODULE.get(),
                ModItems.CARTOGRAPHY_MODULE.get(),
                ModItems.ANVIL_MODULE.get(),
                ModItems.BREWING_MODULE.get(),
                ModItems.EJECTION_MODULE.get(),
                ModItems.GRINDER_MODULE.get(),
                ModItems.BLOCK_MANIPULATOR_MODULE.get(),
                ModItems.JUKEBOX_MODULE.get(),
                ModItems.REDSTONE_MODULE.get()
        );

        this.tag(ModTags.Items.REDSTONE_CONTROL_MODULES).add(ModItems.ITEMS.getEntries().stream()
                .map(entry -> entry.get())
                .filter(item -> {
                    if (!(item instanceof IModuleRedstoneControl capability)) return false;
                    var modes = capability.getRedstoneControlModes();
                    return modes != null && modes.length > 0;
                })
                .toArray(net.minecraft.world.item.Item[]::new));

        this.tag(ModTags.Items.PROCESSING_MODULES).add(getItemsInFamily(ModuleFamily.PROCESSING));

        this.tag(ModTags.Items.BLUEPRINTS).add(
                ModItems.BLUEPRINT.get()
        );
    }

    /** Collects registered module items that declare the requested family.
     *
     * @param family module family to collect
     * @return matching registered module items
     */
    private static Item[] getItemsInFamily(ModuleFamily family) {
        return ModItems.ITEMS.getEntries().stream()
                .map(entry -> entry.get())
                .filter(IModuleFamily.class::isInstance)
                .map(IModuleFamily.class::cast)
                .filter(module -> module.getModuleFamily() == family)
                .map(Item.class::cast)
                .toArray(Item[]::new);
    }
}