package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Transfers player experience points to or from a linked Tank Module's experience fluid. */
public class ExperienceSiphonItem extends Item {
    /** Maximum XP point transfer for a non-batch use. */
    public static final int EXPERIENCE_PER_CLICK = 7;
    /** Experience fluid volume used to represent one XP point. */
    public static final int MILLIBUCKETS_PER_POINT = 20;
    private static final int MAX_EXPERIENCE_LEVEL_WITH_INT_TOTAL = 21_863;

    /** Creates a non-stackable Experience Siphon.
     *
     * @param properties item properties supplied by registration
     */
    public ExperienceSiphonItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** Transfers experience between a player and the Tank Module in the selected machine slot.
     *
     * @param player player whose XP is transferred
     * @param blockEntity machine containing the target Tank Module
     * @param moduleSlot selected module slot
     * @param deposit whether to move XP from the player into the Tank; false withdraws from the Tank
     * @param batch whether to transfer as many whole XP points as capacity allows instead of the click limit
     * @return whether a transfer completed successfully
     */
    public boolean transferExperience(Player player, MachineFrameworkBlockEntity blockEntity, int moduleSlot,
                                      boolean deposit, boolean batch) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide || moduleSlot < 0
                || moduleSlot >= blockEntity.getModuleHandler().getSlots()) {
            return false;
        }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        if (!(moduleStack.getItem() instanceof TankModuleItem)) return false;
        IFluidHandler bank = TankModuleItem.getTankBankHandler(level, blockEntity, moduleSlot, moduleStack);
        if (bank == null || bank.getTanks() == 0) return false;

        boolean transferred = deposit
                ? depositExperience(player, bank, batch)
                : withdrawExperience(player, bank, batch);
        if (transferred) {
            blockEntity.setChanged();
            TankModuleItem.playExperienceTransferSound(level, blockEntity.getBlockPos());
        }
        return transferred;
    }

    /** Deposits whole XP points after simulating the Tank bank's accepted fluid amount.
     *
     * @param player player supplying the XP
     * @param bank target Tank bank
     * @param batch whether to bypass the per-click point limit
     * @return whether any XP was deposited
     */
    private static boolean depositExperience(Player player, IFluidHandler bank, boolean batch) {
        int playerExperience = getCurrentExperiencePoints(player);
        int freeCapacity = Math.max(0, bank.getTankCapacity(0) - bank.getFluidInTank(0).getAmount());
        int requestedPoints = Math.min(playerExperience, freeCapacity / MILLIBUCKETS_PER_POINT);
        if (!batch) requestedPoints = Math.min(EXPERIENCE_PER_CLICK, requestedPoints);
        if (requestedPoints <= 0) return false;

        FluidStack requested = new FluidStack(ModFluids.EXPERIENCE.get(),
                requestedPoints * MILLIBUCKETS_PER_POINT);
        int simulatedAmount = bank.fill(requested, IFluidHandler.FluidAction.SIMULATE);
        int acceptedPoints = Math.min(requestedPoints, simulatedAmount / MILLIBUCKETS_PER_POINT);
        if (acceptedPoints <= 0) return false;

        int amount = acceptedPoints * MILLIBUCKETS_PER_POINT;
        int filled = bank.fill(requested.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
        if (filled != amount) {
            if (filled > 0) bank.drain(new FluidStack(ModFluids.EXPERIENCE.get(), filled),
                    IFluidHandler.FluidAction.EXECUTE);
            return false;
        }

        player.giveExperiencePoints(-acceptedPoints);
        return true;
    }

    /** Withdraws whole XP points after simulating the Tank bank's drainable amount.
     *
     * @param player player receiving the XP
     * @param bank source Tank bank
     * @param batch whether to bypass the per-click point limit
     * @return whether any XP was withdrawn
     */
    private static boolean withdrawExperience(Player player, IFluidHandler bank, boolean batch) {
        FluidStack stored = bank.getFluidInTank(0);
        FluidStack experienceFluid = new FluidStack(ModFluids.EXPERIENCE.get(), 1);
        if (!FluidStack.isSameFluidSameComponents(stored, experienceFluid)) return false;

        int playerExperience = getCurrentExperiencePoints(player);
        int playerCapacity = (int) Math.max(0L, (long) Integer.MAX_VALUE - playerExperience);
        int availablePoints = stored.getAmount() / MILLIBUCKETS_PER_POINT;
        int requestedPoints = Math.min(availablePoints, playerCapacity);
        if (!batch) requestedPoints = Math.min(EXPERIENCE_PER_CLICK, requestedPoints);
        if (requestedPoints <= 0) return false;

        int amount = requestedPoints * MILLIBUCKETS_PER_POINT;
        FluidStack simulated = bank.drain(experienceFluid.copyWithAmount(amount), IFluidHandler.FluidAction.SIMULATE);
        int drainedPoints = Math.min(requestedPoints, simulated.getAmount() / MILLIBUCKETS_PER_POINT);
        if (drainedPoints <= 0) return false;

        amount = drainedPoints * MILLIBUCKETS_PER_POINT;
        FluidStack drained = bank.drain(experienceFluid.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != amount
                || !FluidStack.isSameFluidSameComponents(experienceFluid, drained)) {
            if (!drained.isEmpty()) bank.fill(drained, IFluidHandler.FluidAction.EXECUTE);
            return false;
        }

        player.giveExperiencePoints(drainedPoints);
        return true;
    }

    /** Computes the player's cumulative XP points from their level and progress bar.
     *
     * @param player player whose current XP is measured
     * @return cumulative XP points, saturated at {@link Integer#MAX_VALUE}
     */
    public static int getCurrentExperiencePoints(Player player) {
        int level = Math.max(0, player.experienceLevel);
        if (level > MAX_EXPERIENCE_LEVEL_WITH_INT_TOTAL) return Integer.MAX_VALUE;
        long pointsAtLevel = getExperienceForLevel(level);
        int pointsToNextLevel = Math.max(0, player.getXpNeededForNextLevel());
        float progress = Math.max(0.0F, Math.min(1.0F, player.experienceProgress));
        long pointsInBar = Math.round((double) progress * pointsToNextLevel);
        return (int) Math.min(Integer.MAX_VALUE, pointsAtLevel + pointsInBar);
    }

    /** Returns the cumulative XP threshold at the start of the specified level.
     *
     * @param level non-negative player level
     * @return XP points required to reach the level
     */
    private static long getExperienceForLevel(int level) {
        if (level <= 15) return (long) level * (level + 6L);
        if (level <= 30) return (5L * level * level - 81L * level + 720L) / 2L;
        return (9L * level * level - 325L * level + 4_440L) / 2L;
    }
}