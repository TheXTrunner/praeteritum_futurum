package com.thextrunner.praeteritum_futurum.fluid;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.fluid.FluidContainerAdapters;
import com.thextrunner.praeteritum_futurum.api.fluid.IFluidContainerAdapter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import org.jetbrains.annotations.Nullable;

/** Supplies item fluid handlers for vanilla Glass Bottles, water Potions, and Experience Bottles. */
public final class VanillaFluidContainerAdapter implements IFluidContainerAdapter {
    /** Amount of mod Experience fluid represented by one Experience Bottle, in millibuckets. */
    private static final int EXPERIENCE_BOTTLE_AMOUNT = 140;
    /** Amount of Water represented by one plain water Potion, in millibuckets. */
    private static final int WATER_BOTTLE_AMOUNT = 250;

    /** Prevents construction of this stateless adapter outside its registration point. */
    private VanillaFluidContainerAdapter() {
    }

    /** Registers the fallback adapter for supported vanilla bottle containers. */
    public static void register() {
        FluidContainerAdapters.register(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "vanilla_bottles"),
                new VanillaFluidContainerAdapter());
    }

    /** Creates a fluid capability for the vanilla bottle types supported by this adapter.
     *
     * @param container bottle stack to inspect and wrap
     * @return bottle fluid handler, or {@code null} for unsupported stacks
     */
    @Override
    public @Nullable IFluidHandlerItem createHandler(ItemStack container) {
        if (container.is(Items.GLASS_BOTTLE) || container.is(Items.EXPERIENCE_BOTTLE)
                || isWaterBottle(container)) {
            return new BottleFluidHandler(container);
        }
        return null;
    }

    /** Checks whether a stack is an unmodified water Potion accepted by this adapter.
     *
     * @param stack item stack to inspect
     * @return whether the stack is a plain water Potion without custom color or effects
     */
    private static boolean isWaterBottle(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return stack.is(Items.POTION) && contents != null && contents.is(Potions.WATER)
                && contents.customColor().isEmpty() && contents.customEffects().isEmpty();
    }

    /** Creates a plain vanilla water Potion stack for filling a Glass Bottle.
     *
     * @return one water Potion item stack
     */
    private static ItemStack createWaterBottle() {
        ItemStack waterBottle = new ItemStack(Items.POTION);
        waterBottle.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
        return waterBottle;
    }

    /** Fluid capability view that mutates a bottle into or out of a supported filled state. */
    private static final class BottleFluidHandler implements IFluidHandlerItem {
        private ItemStack container;

        /** Wraps the defensive stack supplied by the adapter lookup.
         *
         * @param container bottle stack owned by this handler
         */
        private BottleFluidHandler(ItemStack container) {
            this.container = container;
        }

        /** Reports the single fluid compartment represented by a vanilla bottle.
         *
         * @return one
         */
        @Override
        public int getTanks() {
            return 1;
        }

        /** Returns the fluid represented by the bottle, or empty for an unfilled container.
         *
         * @param tank compartment index
         * @return bottle fluid for index zero, or empty for invalid/unfilled compartments
         */
        @Override
        public FluidStack getFluidInTank(int tank) {
            if (tank != 0) return FluidStack.EMPTY;
            if (container.is(Items.EXPERIENCE_BOTTLE)) {
                return new FluidStack(ModFluids.EXPERIENCE.get(), EXPERIENCE_BOTTLE_AMOUNT);
            }
            if (isWaterBottle(container)) return new FluidStack(Fluids.WATER, WATER_BOTTLE_AMOUNT);
            return FluidStack.EMPTY;
        }

        /** Returns the capacity of the bottle's single compartment.
         *
         * @param tank compartment index
         * @return supported bottle amount, or zero for an invalid index
         */
        @Override
        public int getTankCapacity(int tank) {
            if (tank != 0) return 0;
            if (container.is(Items.EXPERIENCE_BOTTLE)) return EXPERIENCE_BOTTLE_AMOUNT;
            return WATER_BOTTLE_AMOUNT;
        }

        /** Checks whether this Glass Bottle can hold the requested fluid.
         *
         * @param tank compartment index
         * @param fluid fluid to validate
         * @return whether index zero can hold Water or this mod's Experience fluid
         */
        @Override
        public boolean isFluidValid(int tank, FluidStack fluid) {
            if (tank != 0 || !container.is(Items.GLASS_BOTTLE)) return false;
            return fluid.is(Fluids.WATER) || fluid.is(ModFluids.EXPERIENCE.get());
        }

        /** Fills an empty Glass Bottle when the complete bottle amount is available.
         *
         * @param resource fluid offered to the bottle
         * @param action simulation or execution mode
         * @return amount accepted, zero when unsupported or insufficient
         */
        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !isFluidValid(0, resource)) return 0;
            boolean experience = resource.is(ModFluids.EXPERIENCE.get());
            int amount = experience ? EXPERIENCE_BOTTLE_AMOUNT : WATER_BOTTLE_AMOUNT;
            if (resource.getAmount() < amount) return 0;
            if (action.execute()) {
                container = experience ? new ItemStack(Items.EXPERIENCE_BOTTLE) : createWaterBottle();
            }
            return amount;
        }

        /** Drains the complete matching bottle contents when the requested stack is large enough.
         *
         * @param resource requested fluid and minimum amount
         * @param action simulation or execution mode
         * @return drained bottle contents, or empty when the request cannot be met
         */
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return FluidStack.EMPTY;
            FluidStack contained = getFluidInTank(0);
            if (contained.isEmpty() || !FluidStack.isSameFluidSameComponents(contained, resource)
                    || resource.getAmount() < contained.getAmount()) {
                return FluidStack.EMPTY;
            }
            if (action.execute()) container = new ItemStack(Items.GLASS_BOTTLE);
            return contained.copy();
        }

        /** Drains the complete bottle contents when the maximum amount is sufficient.
         *
         * @param maxDrain maximum amount requested
         * @param action simulation or execution mode
         * @return drained bottle contents, or empty when the request is too small
         */
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            FluidStack contained = getFluidInTank(0);
            if (contained.isEmpty() || maxDrain < contained.getAmount()) return FluidStack.EMPTY;
            if (action.execute()) container = new ItemStack(Items.GLASS_BOTTLE);
            return contained.copy();
        }

        /** Returns a defensive copy of the handler's current bottle stack.
         *
         * @return current container stack
         */
        @Override
        public ItemStack getContainer() {
            return container.copy();
        }
    }
}