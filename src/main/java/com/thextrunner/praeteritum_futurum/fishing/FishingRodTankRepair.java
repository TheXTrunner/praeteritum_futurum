package com.thextrunner.praeteritum_futurum.fishing;

import com.thextrunner.praeteritum_futurum.api.module.IFluidHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.module.links.ModuleFluidLinks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Map;

/** Repairs damaged Mending fishing rods using experience fluid from linked Tank Modules. */
public final class FishingRodTankRepair {
    private static final int MILLIBUCKETS_PER_EXPERIENCE_POINT = 20;

    /** Prevents construction of this stateless rod-repair utility. */
    private FishingRodTankRepair() {
    }

    /** Spends whole experience points from the first usable input Tank to repair the rod.
     *
     * @param level server level containing the machine
     * @param blockEntity machine containing the rod and linked Tanks
     * @param slotIndex grid slot containing the Fishing Module
     * @param linkModes configured grid links for the module
     * @param machineInventory paired machine inventory used to save the repaired rod
     * @param rod current rod stack to repair
     */
    public static void repairFromTank(ServerLevel level, MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                      Map<GridDirection, ProcessingMode> linkModes,
                                      ItemStackHandler machineInventory, ItemStack rod) {
        int currentDamage = rod.getDamageValue();
        if (currentDamage <= 0 || !EnchantmentHelper.getEnchantmentsForCrafting(rod).keySet().stream()
                .anyMatch(enchantment -> enchantment.is(Enchantments.MENDING))) {
            return;
        }

        for (int tankSlot : ModuleFluidLinks.resolveAdjacentTankSlots(
                blockEntity, slotIndex, linkModes, ProcessingMode.Role.INPUT)) {
            ItemStack tankStack = blockEntity.getModuleHandler().getStackInSlot(tankSlot);
            if (!(tankStack.getItem() instanceof IFluidHandlerModule fluidModule)) continue;
            IFluidHandler tank = fluidModule.getFluidHandlerForModule(
                    level, blockEntity.getBlockPos(), blockEntity, tankSlot, tankStack);
            if (tank == null || tank.getTanks() == 0) continue;

            FluidStack storedExperience = tank.getFluidInTank(0);
            if (storedExperience.isEmpty() || !storedExperience.is(Tags.Fluids.EXPERIENCE)) continue;

            int availableXpPoints = storedExperience.getAmount() / MILLIBUCKETS_PER_EXPERIENCE_POINT;
            int xpPointsToSpend = 0;
            int durabilityToRepair = 0;
            for (int xpPoints = 1; xpPoints <= availableXpPoints; xpPoints++) {
                int repairInput = (int) (xpPoints * rod.getXpRepairRatio());
                if (repairInput <= 0) continue;
                int repairPotential = EnchantmentHelper.modifyDurabilityToRepairFromXp(level, rod, repairInput);
                int actualRepair = Math.min(currentDamage, repairPotential);
                if (actualRepair <= durabilityToRepair) continue;

                xpPointsToSpend = xpPoints;
                durabilityToRepair = actualRepair;
                if (durabilityToRepair == currentDamage) break;
            }
            if (xpPointsToSpend <= 0 || durabilityToRepair <= 0) continue;

            FluidStack payment = storedExperience.copyWithAmount(
                    xpPointsToSpend * MILLIBUCKETS_PER_EXPERIENCE_POINT);
            FluidStack simulatedDrain = tank.drain(payment, IFluidHandler.FluidAction.SIMULATE);
            if (!FluidStack.isSameFluidSameComponents(payment, simulatedDrain)
                    || simulatedDrain.getAmount() != payment.getAmount()) continue;

            FluidStack drained = tank.drain(payment, IFluidHandler.FluidAction.EXECUTE);
            if (!FluidStack.isSameFluidSameComponents(payment, drained)
                    || drained.getAmount() != payment.getAmount()) {
                if (!drained.isEmpty()) tank.fill(drained, IFluidHandler.FluidAction.EXECUTE);
                continue;
            }

            ItemStack repairedRod = rod.copy();
            repairedRod.setDamageValue(currentDamage - durabilityToRepair);
            machineInventory.setStackInSlot(slotIndex, repairedRod);
            return;
        }
    }
}