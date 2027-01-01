package com.thextrunner.praeteritum_futurum.module;

import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.inventory.SingleSlotItemHandler;
import com.thextrunner.praeteritum_futurum.item.custom.CatcherModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.module.links.ModuleFluidLinks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Handles entity attraction and storage for installed Catcher Modules. */
public final class CatcherEntityCollector {
    private static final int MAX_ITEM_ENTITIES_PER_FACE = 32;
    private static final int MAX_XP_ORBS_PER_FACE = 32;
    private static final int ITEM_ATTRACTION_INTERVAL = 2;
    private static final int ENTITY_MOTION_SYNC_INTERVAL = 4;
    private static final double XP_PICKUP_DISTANCE = 0.6D;
    private static final double ITEM_PICKUP_DISTANCE = 0.15D;
    private static final double ITEM_ATTRACTION_MAX_SPEED = 0.24D;

    /** Prevents construction of this stateless entity-collection utility. */
    private CatcherEntityCollector() {
    }

    /** Resolves enabled collection faces and performs the collection work enabled by the module mode.
     *
     * @param module installed Catcher Module implementation
     * @param level server level containing the machine and nearby entities
     * @param machinePos machine block position
     * @param blockEntity machine containing the module
     * @param slotIndex module-grid slot containing the Catcher Module
     * @param stack installed module stack
     */
    public static void tick(CatcherModuleItem module, ServerLevel level, BlockPos machinePos,
                            MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        CatcherModuleItem.CollectionMode mode = module.getCollectionMode(stack);
        module.validateDirectionConfig(stack, blockEntity, slotIndex);
        Map<GridDirection, ProcessingMode> linkModes = module.getSlotModes(stack);
        List<CatcherAnchor> anchors = getInputAnchors(machinePos, blockEntity, slotIndex, linkModes);
        if (anchors.isEmpty()) return;

        long gameTime = level.getGameTime();
        if (mode.collectsItems() && gameTime % ITEM_ATTRACTION_INTERVAL == 0) {
            collectItems(level, blockEntity, slotIndex, anchors, module.getItemRange(stack), linkModes);
        }
        if (mode.collectsExperience()) {
            attractAndCollectExperience(level, blockEntity, slotIndex, anchors, linkModes);
        }
    }

    /** Attracts nearby eligible item entities toward linked output inventories. */
    private static void collectItems(ServerLevel level, MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                     List<CatcherAnchor> anchors, int range,
                                     Map<GridDirection, ProcessingMode> linkModes) {
        List<Integer> inventorySlots = getAdjacentInventorySlots(blockEntity, slotIndex, linkModes);
        if (inventorySlots.isEmpty()) return;

        Set<Integer> processedEntities = new HashSet<>();
        for (CatcherAnchor anchor : anchors) {
            AABB area = new AABB(anchor.blockPos()).inflate(range);
            Vec3 center = Vec3.atCenterOf(anchor.blockPos());
            List<ItemEntity> itemEntities = level.getEntitiesOfClass(ItemEntity.class, area,
                    item -> item.distanceToSqr(center) <= (double) range * range);

            int candidatesAtFace = 0;
            for (ItemEntity itemEntity : itemEntities) {
                if (candidatesAtFace >= MAX_ITEM_ENTITIES_PER_FACE) break;
                if (!processedEntities.add(itemEntity.getId())) continue;
                candidatesAtFace++;
                if (!canCollectItem(blockEntity, itemEntity)) continue;
                insertItemEntity(level, blockEntity, slotIndex, inventorySlots, anchors, itemEntity);
            }
        }
    }

    /** Checks whether an item entity is available and owned by this machine, if it has an owner. */
    private static boolean canCollectItem(MachineFrameworkBlockEntity blockEntity, ItemEntity itemEntity) {
        if (itemEntity.isRemoved() || itemEntity.hasPickUpDelay()) return false;
        UUID itemOwner = itemEntity.getTarget();
        if (itemOwner == null) return true;
        String machineOwner = blockEntity.getOwnerUUID();
        return !machineOwner.isEmpty() && itemOwner.toString().equals(machineOwner);
    }

    /** Moves an eligible item toward a usable output and inserts it once it reaches an intake anchor. */
    private static boolean insertItemEntity(ServerLevel level, MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                            List<Integer> inventorySlots, List<CatcherAnchor> anchors,
                                            ItemEntity itemEntity) {
        ItemStack original = itemEntity.getItem();
        if (original.isEmpty()) return false;

        for (int outputSlot : inventorySlots) {
            if (FilterModuleItem.isItemBlockedByFilters(blockEntity, original, slotIndex, outputSlot)) continue;
            SingleSlotItemHandler output = new SingleSlotItemHandler(blockEntity.getInventoryHandler(), outputSlot);
            ItemStack simulatedRemainder = output.insertItem(0, original.copy(), true);
            if (simulatedRemainder.getCount() >= original.getCount()) continue;

            Vec3 target = anchors.stream()
                    .map(anchor -> getItemEntityTarget(anchor, itemEntity))
                    .min(Comparator.comparingDouble(anchor -> anchor.distanceToSqr(itemEntity.position())))
                    .orElse(null);
            if (target == null) return false;
            Vec3 towardTarget = target.subtract(itemEntity.position());
            double distanceSqr = towardTarget.lengthSqr();
            if (distanceSqr > ITEM_PICKUP_DISTANCE * ITEM_PICKUP_DISTANCE) {
                steerEntityTowardTarget(itemEntity, target, ITEM_ATTRACTION_MAX_SPEED, level.getGameTime());
                return true;
            }

            ItemStack remainder = output.insertItem(0, original.copy(), false);
            int insertedCount = original.getCount() - remainder.getCount();
            if (insertedCount <= 0) continue;

            if (remainder.isEmpty()) itemEntity.discard();
            else itemEntity.setItem(remainder);
            ModuleObserverEvents.recordSuccessfulEvent(blockEntity.getModuleHandler().getStackInSlot(slotIndex));
            blockEntity.setChanged();
            playPickupSound(level, BlockPos.containing(target), SoundEvents.ITEM_PICKUP, 0.2F);
            return true;
        }
        return false;
    }

    /** Attracts nearby XP orbs and stores an orb only when a linked Tank accepts its full value. */
    private static void attractAndCollectExperience(ServerLevel level, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex, List<CatcherAnchor> anchors,
                                                    Map<GridDirection, ProcessingMode> linkModes) {
        if (ModuleFluidLinks.resolveAdjacentTankSlots(blockEntity, slotIndex, linkModes).isEmpty()) return;
        Set<Integer> processedEntities = new HashSet<>();
        double followDistanceSqr = (double) CatcherModuleItem.MAX_XP_FOLLOW_DISTANCE
                * CatcherModuleItem.MAX_XP_FOLLOW_DISTANCE;
        Map<Integer, ExperienceOrb> nearbyOrbs = new HashMap<>();

        for (CatcherAnchor anchor : anchors) {
            Vec3 target = anchor.attractionTarget();
            AABB area = new AABB(target.x, target.y, target.z, target.x, target.y, target.z)
                    .inflate(CatcherModuleItem.MAX_XP_FOLLOW_DISTANCE);
            int candidatesAtFace = 0;
            for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, area)) {
                if (candidatesAtFace >= MAX_XP_ORBS_PER_FACE) break;
                if (!orb.isRemoved()) nearbyOrbs.putIfAbsent(orb.getId(), orb);
                candidatesAtFace++;
            }
        }

        for (ExperienceOrb orb : nearbyOrbs.values()) {
            if (!processedEntities.add(orb.getId())) continue;
            Vec3 target = anchors.stream()
                    .map(anchor -> getEntityTarget(anchor, orb))
                    .filter(anchor -> anchor.distanceToSqr(orb.position()) <= followDistanceSqr)
                    .min(Comparator.comparingDouble(anchor -> anchor.distanceToSqr(orb.position())))
                    .orElse(null);
            if (target == null) continue;

            FluidStack experience = new FluidStack(ModFluids.EXPERIENCE.get(), orb.getValue() * 20);
            if (!ModuleFluidLinks.canFillAdjacentTankModuleExact(
                    level, blockEntity, slotIndex, linkModes, experience)) continue;

            Vec3 towardTarget = target.subtract(orb.position());
            double distanceSqr = towardTarget.lengthSqr();
            if (distanceSqr <= XP_PICKUP_DISTANCE * XP_PICKUP_DISTANCE) {
                if (ModuleFluidLinks.fillAdjacentTankModuleExact(
                        level, blockEntity, slotIndex, linkModes, experience)) {
                    orb.discard();
                    ModuleObserverEvents.recordSuccessfulEvent(
                            blockEntity.getModuleHandler().getStackInSlot(slotIndex));
                    blockEntity.setChanged();
                    playPickupSound(level, BlockPos.containing(target), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.1F);
                }
                continue;
            }

            applyVanillaExperienceAttraction(orb, towardTarget, distanceSqr, level.getGameTime());
        }
    }

    /** Finds the adjacent Inventory Module slots configured as Catcher outputs. */
    private static List<Integer> getAdjacentInventorySlots(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                           Map<GridDirection, ProcessingMode> linkModes) {
        List<Integer> slots = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            ProcessingMode mode = linkModes.get(direction);
            if (adjacentSlot >= 0 && mode != null && mode.getRole() == ProcessingMode.Role.OUTPUT
                    && blockEntity.hasInventoryModule(adjacentSlot)) {
                slots.add(adjacentSlot);
            }
        }
        return slots;
    }

    /** Converts enabled input faces on linked I/O Modules into item and XP collection anchors. */
    private static List<CatcherAnchor> getInputAnchors(BlockPos machinePos,
                                                       MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                       Map<GridDirection, ProcessingMode> linkModes) {
        Set<Direction> inputDirections = new HashSet<>();
        Direction facing = blockEntity.getBlockState().getValue(MachineFrameworkBlock.FACING);
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            ProcessingMode linkMode = linkModes.get(direction);
            if (adjacentSlot < 0 || linkMode == null || linkMode.getRole() != ProcessingMode.Role.INPUT) continue;
            ItemStack ioStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;
            for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : ioModule.getFaceModes(ioStack).entrySet()) {
                if (entry.getValue() == IoModuleItem.FaceMode.INPUT || entry.getValue() == IoModuleItem.FaceMode.OPEN) {
                    inputDirections.add(entry.getKey().toWorldDirection(facing));
                }
            }
        }

        List<CatcherAnchor> anchors = new ArrayList<>(inputDirections.size());
        for (Direction direction : inputDirections) {
            BlockPos facePos = machinePos.relative(direction);
            Vec3 xpTarget = Vec3.atCenterOf(facePos);
            Vec3 itemIntakeTarget = Vec3.atCenterOf(machinePos).add(
                    direction.getStepX() * 0.5D,
                    direction.getStepY() * 0.5D,
                    direction.getStepZ() * 0.5D);
            anchors.add(new CatcherAnchor(facePos, xpTarget, itemIntakeTarget, direction));
        }
        return anchors;
    }

    /** Plays a pickup sound with a small randomized pitch variation. */
    private static void playPickupSound(ServerLevel level, BlockPos pos, SoundEvent sound, float volume) {
        float pitch = 0.8F + level.random.nextFloat() * 0.4F;
        level.playSound(null, pos, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Adjusts an anchor position to target the vertical center of an entity. */
    private static Vec3 getEntityTarget(CatcherAnchor anchor, Entity entity) {
        return anchor.attractionTarget().subtract(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
    }

    /** Chooses an intake point aligned with the machine face and item entity height. */
    private static Vec3 getItemEntityTarget(CatcherAnchor anchor, Entity entity) {
        Vec3 entityCenter = entity.position().add(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        Direction direction = anchor.direction();
        Vec3 faceCenter = anchor.itemIntakeTarget();
        double targetX = direction == Direction.DOWN ? entityCenter.x : faceCenter.x;
        double targetY = direction.getAxis() == Direction.Axis.Y
                ? faceCenter.y : entityCenter.y;
        double targetZ = direction == Direction.DOWN ? entityCenter.z : faceCenter.z;
        return new Vec3(targetX, targetY, targetZ).subtract(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
    }

    /** Applies bounded direct movement toward an item collection target. */
    private static void steerEntityTowardTarget(Entity entity, Vec3 target, double maximumSpeed, long gameTime) {
        Vec3 offset = target.subtract(entity.position());
        double distance = offset.length();
        if (distance < 1.0E-6D) return;

        double speed = Math.min(maximumSpeed, Math.max(0.06D, distance * 0.12D));
        Vec3 desiredVelocity = offset.scale(speed / distance);
        entity.setDeltaMovement(desiredVelocity);
        syncEntityMotion(entity, gameTime);
    }

    /** Applies a distance-scaled pull to an XP orb, matching its gradual attraction behavior. */
    private static void applyVanillaExperienceAttraction(ExperienceOrb orb, Vec3 towardTarget,
                                                         double distanceSqr, long gameTime) {
        double distance = Math.sqrt(distanceSqr);
        if (distance < 1.0E-6D) return;

        double pullStrength = 1.0D - distance / CatcherModuleItem.MAX_XP_FOLLOW_DISTANCE;
        if (pullStrength <= 0.0D) return;
        pullStrength *= pullStrength;
        orb.setDeltaMovement(orb.getDeltaMovement().add(
                towardTarget.scale(pullStrength * 0.1D / distance)));
        syncEntityMotion(orb, gameTime);
    }

    /** Marks moved entities for periodic motion synchronization to tracking clients. */
    private static void syncEntityMotion(Entity entity, long gameTime) {
        if (gameTime % ENTITY_MOTION_SYNC_INTERVAL == 0) {
            entity.hasImpulse = true;
        }
    }

    /** World positions used to attract entities to a configured machine face. */
    private record CatcherAnchor(BlockPos blockPos, Vec3 attractionTarget, Vec3 itemIntakeTarget,
                                 Direction direction) {
    }
}