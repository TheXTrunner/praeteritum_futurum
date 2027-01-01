package com.thextrunner.praeteritum_futurum.fluid;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Registers the Experience fluid type and its source/flowing fluid variants. */
public final class ModFluids {
    /** Deferred registry containing the mod's fluid types. */
    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.FLUID_TYPES, PraeteritumFuturumMod.MODID);
    /** Deferred registry containing the mod's fluid variants. */
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(
            Registries.FLUID, PraeteritumFuturumMod.MODID);

    /** Experience fluid type with the mod's non-interactive fluid properties. */
    public static final DeferredHolder<FluidType, FluidType> EXPERIENCE_TYPE = FLUID_TYPES.register(
            "experience", () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid.praeteritum_futurum.experience")
                    .density(1000)
                    .viscosity(1000)
                    .temperature(300)
                    .canSwim(false)
                    .canDrown(false)
                    .canPushEntity(false)
                    .canExtinguish(false)
                    .canHydrate(false)));

    /** Source variant of the mod's Experience fluid. */
    public static final DeferredHolder<Fluid, Fluid> EXPERIENCE = FLUIDS.register(
            "experience", () -> new BaseFlowingFluid.Source(FluidProperties.EXPERIENCE));
    /** Flowing variant of the mod's Experience fluid. */
    public static final DeferredHolder<Fluid, Fluid> FLOWING_EXPERIENCE = FLUIDS.register(
            "flowing_experience", () -> new BaseFlowingFluid.Flowing(FluidProperties.EXPERIENCE));

    /** Prevents construction of this static registry holder. */
    private ModFluids() {
    }

    /** Attaches both fluid registries to the mod event bus.
     *
     * @param modEventBus mod event bus receiving the fluid and fluid-type registrations
     */
    public static void register(IEventBus modEventBus) {
        FLUID_TYPES.register(modEventBus);
        FLUIDS.register(modEventBus);
    }

    private static final class FluidProperties {
        /** Shared flowing-fluid properties connecting the source and flowing variants. */
        private static final BaseFlowingFluid.Properties EXPERIENCE =
                new BaseFlowingFluid.Properties(ModFluids.EXPERIENCE_TYPE,
                        ModFluids.EXPERIENCE, ModFluids.FLOWING_EXPERIENCE)
                        .tickRate(20);
    }
}