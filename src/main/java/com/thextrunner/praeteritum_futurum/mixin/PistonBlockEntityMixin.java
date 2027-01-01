package com.thextrunner.praeteritum_futurum.mixin;

import com.mojang.logging.LogUtils;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.accessor.PistonBlockEntityPatch;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.slf4j.Logger;

/**
 * Mixin that stores a copy of Machine Framework block-entity data on a
 * {@link PistonMovingBlockEntity} and restores it to the moved machine when movement completes.
 */
@Mixin(value = PistonMovingBlockEntity.class)
public abstract class PistonBlockEntityMixin extends BlockEntity implements PistonBlockEntityPatch {

    @Unique
    private static final Logger MTE_LOGGER = LogUtils.getLogger();

    @Unique
    private CompoundTag mte_heldBlockEntityData;

    /** Initializes the moving block entity base for the piston mixin target.
     *
     * @param type target block entity type
     * @param pos moving block entity position
     * @param state moving piston block state
     */
    protected PistonBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Attaches a defensive copy of machine data to this moving-piston block entity. */
    @Override
    public void mte_setHeldBlockEntityData(CompoundTag data) {
        this.mte_heldBlockEntityData = data == null ? null : data.copy();
    }

    /** Returns a defensive copy of the attached machine data, if present. */
    @Override
    public CompoundTag mte_getHeldBlockEntityData() {
        return this.mte_heldBlockEntityData == null ? null : this.mte_heldBlockEntityData.copy();
    }

    /** Persists the saved machine data so a moving piston can survive chunk saves. */
    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void mte_saveHeldData(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (this.mte_heldBlockEntityData != null) {
            tag.put("MteHeldBlockEntityData", this.mte_heldBlockEntityData.copy());
        }
    }

    /** Restores the saved payload when a moving-piston block entity is loaded. */
    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void mte_loadHeldData(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        this.mte_heldBlockEntityData = tag.contains("MteHeldBlockEntityData", CompoundTag.TAG_COMPOUND)
                ? tag.getCompound("MteHeldBlockEntityData").copy()
                : null;
    }

    /** Attempts to restore attached machine data after the moving piston finishes its final tick.
     *
     * @param ci callback for the target method
     */
    @Inject(method = "finalTick()V", at = @At("TAIL"))
    private void mte_restoreHeldData(CallbackInfo ci) {
        mte_restoreHeldData((PistonMovingBlockEntity) (Object) this);
    }

    /** Retries restoration after a moving-piston tick, when its destination may now be in place.
     *
     * @param level world containing the moving piston
     * @param pos moving-piston block position
     * @param state moving-piston block state
     * @param moving moving-piston block entity carrying the saved payload
     * @param ci callback for the target tick method
     */
    @Inject(
            method = "tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/piston/PistonMovingBlockEntity;)V",
            at = @At("TAIL")
    )
    private static void mte_restoreHeldDataAfterTick(Level level, BlockPos pos, BlockState state, PistonMovingBlockEntity moving, CallbackInfo ci) {
        mte_restoreHeldData(moving);
    }

    /** Applies a carried machine payload when the moving piston has reached a machine block entity.
     * Client worlds, absent payloads, and destinations that have not settled into a machine are left untouched.
     *
     * @param moving moving-piston block entity that carries the serialized machine data
     */
    @Unique
    private static void mte_restoreHeldData(PistonMovingBlockEntity moving) {
        if (!(moving instanceof PistonBlockEntityPatch patch)) return;
        CompoundTag data = patch.mte_getHeldBlockEntityData();
        Level level = moving.getLevel();
        if (level == null || level.isClientSide) return;
        if (data == null) {
            return;
        }
        BlockEntity target = level.getBlockEntity(moving.getBlockPos());
        if (target instanceof MachineFrameworkBlockEntity machine) {
            target.loadCustomOnly(data, level.registryAccess());
            target.setChanged();
            machine.notifyRedstoneOutputNeighbors();
            mte_logDebug("[PISTON DEBUG] Restored machine at {}: dataKeys={}, modules={}, inventory={}, owner={}, public={}",
                    moving.getBlockPos(), data.getAllKeys(), occupied(machine.getModuleHandler()), occupied(machine.getInventoryHandler()),
                    machine.getOwnerUUID(), machine.isPublic());
        } else if (!(target instanceof PistonMovingBlockEntity)) {
            mte_logDebug("[PISTON DEBUG] Could not restore machine at {}: target={}, targetState={}, dataKeys={}",
                    moving.getBlockPos(), target == null ? "null" : target.getClass().getName(),
                    level.getBlockState(moving.getBlockPos()), data.getAllKeys());
        }
    }

    /** Logs a piston payload diagnostic message only when debug logging is enabled.
     *
     * @param message log message, optionally containing placeholders
     * @param args values substituted into the message placeholders
     */
    @Unique
    private static void mte_logDebug(String message, Object... args) {
        if (Config.isDebugLoggingEnabled()) {
            MTE_LOGGER.info(message, args);
        }
    }

    /** Counts the occupied slots in an item handler.
     *
     * @param handler inventory to inspect
     * @return number of slots containing a non-empty stack
     */
    @Unique
    private static int occupied(net.neoforged.neoforge.items.ItemStackHandler handler) {
        int count = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) count++;
        }
        return count;
    }
}
