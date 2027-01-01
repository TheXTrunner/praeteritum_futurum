package com.thextrunner.praeteritum_futurum.module.links;

import com.thextrunner.praeteritum_futurum.api.module.IFluidHandlerModule;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Resolves fluid links between modules and routes recipe experience to adjacent Tanks. */
public final class ModuleFluidLinks {
    /** Prevents construction of this static fluid-link helper. */
    private ModuleFluidLinks() {
    }

    /** Resolves adjacent Tank Modules whose direction mode has the default output role.
     *
     * @param blockEntity machine containing the module grid
     * @param moduleSlot module grid slot whose neighbors are inspected
     * @param modes configured direction modes for that module
     * @return adjacent Tank module slots in grid-direction iteration order
     */
    public static List<Integer> resolveAdjacentTankSlots(MachineFrameworkBlockEntity blockEntity, int moduleSlot,
                                                          Map<GridDirection, ProcessingMode> modes) {
        return resolveAdjacentTankSlots(blockEntity, moduleSlot, modes, ProcessingMode.Role.OUTPUT);
    }

    /** Resolves adjacent Tank Modules whose direction mode has the requested role.
     *
     * @param blockEntity machine containing the module grid
     * @param moduleSlot module grid slot whose neighbors are inspected
     * @param modes configured direction modes for that module
     * @param requiredRole role required for a direction to be included
     * @return adjacent Tank module slots in grid-direction iteration order
     */
    public static List<Integer> resolveAdjacentTankSlots(MachineFrameworkBlockEntity blockEntity, int moduleSlot,
                                                          Map<GridDirection, ProcessingMode> modes,
                                                          ProcessingMode.Role requiredRole) {
        List<Integer> tankSlots = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(moduleSlot, blockEntity.getGridRows());
            if (adjacentSlot < 0 || !BaseModuleItem.getAdjacentModuleType(blockEntity, moduleSlot, direction)
                    .equals(BaseModuleItem.AdjacentModuleType.TANK)) {
                continue;
            }
            ProcessingMode mode = modes.get(direction);
            if (mode == null || mode.getRole() != requiredRole) continue;
            tankSlots.add(adjacentSlot);
        }
        return tankSlots;
    }

    /** Fills the first eligible adjacent Tank that can accept the complete fluid stack.
     * Partial execution is rolled back and reported as failure.
     *
     * @param level world containing the machine
     * @param blockEntity machine containing the source module and linked Tanks
     * @param moduleSlot module grid slot whose configured links are used
     * @param modes configured direction modes for that module
     * @param resource complete fluid stack to insert
     * @return whether one linked Tank accepted the entire stack
     */
    public static boolean fillAdjacentTankModuleExact(Level level, MachineFrameworkBlockEntity blockEntity,
                                                       int moduleSlot, Map<GridDirection, ProcessingMode> modes,
                                                       FluidStack resource) {
        if (resource.isEmpty()) return false;
        for (int tankSlot : resolveAdjacentTankSlots(blockEntity, moduleSlot, modes)) {
            if (fillTankExact(level, blockEntity, tankSlot, resource)) return true;
        }
        return false;
    }

    /** Simulates whether an eligible adjacent Tank can accept the complete fluid stack.
     *
     * @param level world containing the machine
     * @param blockEntity machine containing the source module and linked Tanks
     * @param moduleSlot module grid slot whose configured links are used
     * @param modes configured direction modes for that module
     * @param resource fluid stack whose complete amount must fit
     * @return whether a linked Tank can accept the full stack without changing storage
     */
    public static boolean canFillAdjacentTankModuleExact(Level level, MachineFrameworkBlockEntity blockEntity,
                                                          int moduleSlot, Map<GridDirection, ProcessingMode> modes,
                                                          FluidStack resource) {
        if (resource.isEmpty()) return false;
        for (int tankSlot : resolveAdjacentTankSlots(blockEntity, moduleSlot, modes)) {
            ItemStack tankStack = blockEntity.getModuleHandler().getStackInSlot(tankSlot);
            if (!(tankStack.getItem() instanceof IFluidHandlerModule fluidModule)) continue;
            IFluidHandler tank = fluidModule.getFluidHandlerForModule(
                    level, blockEntity.getBlockPos(), blockEntity, tankSlot, tankStack);
            if (tank != null && tank.fill(resource, IFluidHandler.FluidAction.SIMULATE) == resource.getAmount()) {
                return true;
            }
        }
        return false;
    }

    /** Attempts an all-or-nothing fill of one Tank module.
     *
     * @param level world containing the machine
     * @param blockEntity machine containing the Tank
     * @param tankSlot Tank module grid slot
     * @param resource complete fluid stack to insert
     * @return whether the Tank accepted the full stack
     */
    private static boolean fillTankExact(Level level, MachineFrameworkBlockEntity blockEntity,
                                         int tankSlot, FluidStack resource) {
        ItemStack tankStack = blockEntity.getModuleHandler().getStackInSlot(tankSlot);
        if (!(tankStack.getItem() instanceof IFluidHandlerModule fluidModule)) return false;

        IFluidHandler tank = fluidModule.getFluidHandlerForModule(
                level, blockEntity.getBlockPos(), blockEntity, tankSlot, tankStack);
        if (tank == null || tank.fill(resource, IFluidHandler.FluidAction.SIMULATE) != resource.getAmount()) {
            return false;
        }

        int filled = tank.fill(resource, IFluidHandler.FluidAction.EXECUTE);
        if (filled == resource.getAmount()) return true;
        if (filled > 0) tank.drain(resource.copyWithAmount(filled), IFluidHandler.FluidAction.EXECUTE);
        return false;
    }

    /** Stores recipe experience as fluid in a linked Tank, or awards an experience orb when it cannot.
     *
     * @param level world where the recipe completed
     * @param pos position where fallback experience is awarded
     * @param blockEntity machine containing the processing module and linked Tanks
     * @param moduleSlot processing module grid slot
     * @param modes configured direction modes for that module
     * @param recipeExperience experience amount reported by the completed recipe
     */
    public static void routeCookingExperience(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                              int moduleSlot, Map<GridDirection, ProcessingMode> modes,
                                              float recipeExperience) {
        if (!(level instanceof ServerLevel serverLevel) || recipeExperience <= 0.0F) return;

        int fluidAmount = Math.round(recipeExperience * 20.0F);
        if (fluidAmount > 0 && fillAdjacentTankModuleExact(level, blockEntity, moduleSlot, modes,
                new FluidStack(ModFluids.EXPERIENCE.get(), fluidAmount))) {
            return;
        }

        int orbExperience = (int) Math.floor(recipeExperience);
        float fractionalExperience = recipeExperience - orbExperience;
        if (fractionalExperience > 0.0F && serverLevel.getRandom().nextFloat() < fractionalExperience) {
            orbExperience++;
        }
        if (orbExperience > 0) {
            ExperienceOrb.award(serverLevel, Vec3.atCenterOf(pos), orbExperience);
        }
    }
}