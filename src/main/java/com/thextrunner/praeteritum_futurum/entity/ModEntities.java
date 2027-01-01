package com.thextrunner.praeteritum_futurum.entity;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** Registers custom entity types used by the mod. */
public class ModEntities {
    /** Creates the entity registration holder. */
    public ModEntities() {
    }

    /** Deferred registry containing the mod's entity types. */
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, PraeteritumFuturumMod.MODID);

    /** Client-only visual bobber entity used to represent Fishing Module activity. */
    public static final Supplier<EntityType<FishingVisualBobberEntity>> FISHING_VISUAL_BOBBER =
            ENTITY_TYPES.register("fishing_visual_bobber", () -> EntityType.Builder
                    .of(FishingVisualBobberEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(3)
                    .noSave()
                    .noSummon()
                    .build("fishing_visual_bobber"));

    /** Attaches the entity type registry to the mod event bus.
     *
     * @param eventBus mod event bus receiving the entity registrations
     */
    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}