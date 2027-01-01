package com.thextrunner.praeteritum_futurum.entity;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** A non-interactive bobber display with no vanilla fishing-hook lifecycle. */
public class FishingVisualBobberEntity extends Entity {
    private static final double WATER_SURFACE_HEIGHT = 0.96D;
    private static final EntityDataAccessor<BlockPos> MACHINE_POS =
            SynchedEntityData.defineId(FishingVisualBobberEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> MODULE_SLOT =
            SynchedEntityData.defineId(FishingVisualBobberEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> WATER_POS =
            SynchedEntityData.defineId(FishingVisualBobberEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Boolean> BITING =
            SynchedEntityData.defineId(FishingVisualBobberEntity.class, EntityDataSerializers.BOOLEAN);

    /** Creates a non-physical visual bobber entity.
     *
     * @param entityType registered visual bobber entity type
     * @param level level in which the visual is spawned
     */
    public FishingVisualBobberEntity(EntityType<? extends FishingVisualBobberEntity> entityType, Level level) {
        super(entityType, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** Defines the synchronized owner, module slot, water target, and bite state. */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(MACHINE_POS, BlockPos.ZERO);
        builder.define(MODULE_SLOT, -1);
        builder.define(WATER_POS, BlockPos.ZERO);
        builder.define(BITING, false);
    }

    /** This transient visual has no additional persistent data to load. */
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    /** This transient visual has no additional persistent data to save. */
    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** Associates the visual with its owning machine, module slot, and water target.
     *
     * @param machinePos owning Machine Framework position
     * @param moduleSlot Fishing Module slot in that machine
     * @param waterPos source-water position being represented
     */
    public void initialize(BlockPos machinePos, int moduleSlot, BlockPos waterPos) {
        entityData.set(MACHINE_POS, machinePos);
        entityData.set(MODULE_SLOT, moduleSlot);
        setWaterTarget(waterPos);
    }

    /** Returns the owning Machine Framework position.
     *
     * @return machine block position
     */
    public BlockPos getMachinePos() {
        return entityData.get(MACHINE_POS);
    }

    /** Returns the owning Fishing Module slot.
     *
     * @return module slot index
     */
    public int getModuleSlot() {
        return entityData.get(MODULE_SLOT);
    }

    /** Returns the source-water position currently represented by this visual.
     *
     * @return target water position
     */
    public BlockPos getWaterTarget() {
        return entityData.get(WATER_POS);
    }

    /** Moves the visual to a new source-water position.
     *
     * @param waterPos new target position
     */
    public void setWaterTarget(BlockPos waterPos) {
        if (!waterPos.equals(entityData.get(WATER_POS))) {
            entityData.set(WATER_POS, waterPos);
        }
        setPos(waterPos.getX() + 0.5D, waterPos.getY() + WATER_SURFACE_HEIGHT, waterPos.getZ() + 0.5D);
    }

    /** Updates whether the bobber should show its brief bite animation.
     *
     * @param biting whether the bite animation is active
     */
    public void setBiting(boolean biting) {
        if (entityData.get(BITING) != biting) {
            entityData.set(BITING, biting);
        }
    }

    /** Animates the visual at its water target and removes it if its owning module is gone. */
    @Override
    public void tick() {
        xo = getX();
        yo = getY();
        zo = getZ();
        tickCount++;

        if (!level().isClientSide && !hasFishingModule()) {
            discard();
            return;
        }

        BlockPos waterPos = entityData.get(WATER_POS);
        double bob = Math.sin(tickCount * 0.16D) * 0.035D;
        if (entityData.get(BITING)) {
            bob -= 0.12D;
        }
        setPos(waterPos.getX() + 0.5D, waterPos.getY() + WATER_SURFACE_HEIGHT + bob, waterPos.getZ() + 0.5D);

        if (level() instanceof ServerLevel serverLevel && tickCount % 15 == 0) {
            serverLevel.sendParticles(ParticleTypes.BUBBLE,
                    waterPos.getX() + 0.5D, waterPos.getY() + 0.8D, waterPos.getZ() + 0.5D,
                    1, 0.08D, 0.02D, 0.08D, 0.01D);
        }
    }

    /** Keeps the visual bobber from being targeted or interacted with as a fishing hook. */
    @Override
    public boolean isPickable() {
        return false;
    }

    /** Checks that the owning machine still contains the referenced Fishing Module. */
    private boolean hasFishingModule() {
        BlockPos machinePos = entityData.get(MACHINE_POS);
        int moduleSlot = entityData.get(MODULE_SLOT);
        if (!(level().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)
                || moduleSlot < 0 || moduleSlot >= machine.getModuleHandler().getSlots()) {
            return false;
        }
        return machine.getModuleHandler().getStackInSlot(moduleSlot).is(ModItems.FISHING_MODULE.get());
    }
}