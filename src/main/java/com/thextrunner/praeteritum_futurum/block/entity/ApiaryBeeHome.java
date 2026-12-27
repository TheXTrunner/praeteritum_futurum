package com.thextrunner.praeteritum_futurum.block.entity;

import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.mixin.BeeAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Custom home checks and lifecycle for bees using an Apiary module. */
public final class ApiaryBeeHome {
    private static final int HOME_SEARCH_RADIUS = 10;
    private static final long DAY_LENGTH = 24_000L;
    private static final long NIGHT_START = 12_000L;
    private static final int MIN_NECTAR_OCCUPATION_TICKS = 2_400;
    private static final double ENTRANCE_REACH_SQR = 4.0D;

    private ApiaryBeeHome() {
    }

    public static boolean isValidHome(Level level, BlockPos pos) {
        if (pos == null) return false;
        if (!(level.getBlockEntity(pos) instanceof MachineFrameworkBlockEntity machine)) return false;
        int moduleSlot = machine.getApiaryModuleSlot();
        return moduleSlot >= 0
                && ApiaryModuleItem.getApiaryBeeCount(machine.getModuleHandler().getStackInSlot(moduleSlot))
                < BeehiveBlockEntity.MAX_OCCUPANTS
                && !getOpenEntrances(machine).isEmpty();
    }

    public static MachineFrameworkBlockEntity getMachineForHivePosition(Level level, BlockPos hivePos) {
        if (hivePos == null || level.getBlockEntity(hivePos) instanceof BeehiveBlockEntity) return null;
        if (level.getBlockEntity(hivePos) instanceof MachineFrameworkBlockEntity machine) return machine;

        for (Direction direction : Direction.values()) {
            BlockPos machinePos = hivePos.relative(direction);
            if (level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine
                    && getOpenEntrances(machine).contains(direction.getOpposite())) {
                return machine;
            }
        }
        return null;
    }

    public static boolean isValidHomeAtHivePosition(Level level, BlockPos hivePos) {
        MachineFrameworkBlockEntity machine = getMachineForHivePosition(level, hivePos);
        return machine != null && isValidHome(level, machine.getBlockPos());
    }

    public static boolean tryEnter(Bee bee) {
        BlockPos homePos = ((BeeAccessor) bee).praeteritumFuturum$getHivePos();
        MachineFrameworkBlockEntity machine = getMachineForHivePosition(bee.level(), homePos);
        if (!(bee.level() instanceof ServerLevel)
                || !bee.hasHive()
                || machine == null
                || !isValidHome(bee.level(), machine.getBlockPos())
                || !((BeeAccessor) bee).praeteritumFuturum$wantsToEnterHive()) {
            return false;
        }

        boolean nearOpenEntrance = getOpenEntrances(machine).stream()
                .map(machine.getBlockPos()::relative)
                .anyMatch(entrancePos -> bee.distanceToSqr(entrancePos.getX() + 0.5D,
                        entrancePos.getY() + 0.5D, entrancePos.getZ() + 0.5D) <= ENTRANCE_REACH_SQR);
        int moduleSlot = machine.getApiaryModuleSlot();
        return nearOpenEntrance && moduleSlot >= 0 && ApiaryModuleItem.storeBee(machine, moduleSlot, bee);
    }

    public static void tickMachine(ServerLevel level, BlockPos pos, MachineFrameworkBlockEntity machine) {
        for (int moduleSlot = 0; moduleSlot < machine.getModuleHandler().getSlots(); moduleSlot++) {
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(moduleSlot);
            if (!moduleStack.is(ModItems.APIARY_MODULE.get())) continue;

            List<Direction> openEntrances = getOpenEntrances(machine);
            int beeCount = ApiaryModuleItem.getApiaryBeeCount(moduleStack);
            if (level.getGameTime() % 20L == 0L && beeCount < BeehiveBlockEntity.MAX_OCCUPANTS
                    && !openEntrances.isEmpty()) {
                AABB searchArea = new AABB(pos).inflate(HOME_SEARCH_RADIUS);
                level.getEntitiesOfClass(Bee.class, searchArea).stream()
                        .filter(Bee::isAlive)
                        .filter(bee -> !bee.hasHive())
                        .forEach(bee -> bee.setHivePos(pos));
            }

            if (openEntrances.isEmpty() || !isDaylightAndClear(level, pos)) continue;
            for (int index = 0; index < beeCount; index++) {
                CompoundTag occupant = ApiaryModuleItem.getStoredApiaryBee(moduleStack, index);
                long minimumOccupation = occupant.getCompound("Bee").getBoolean("HasNectar")
                        ? MIN_NECTAR_OCCUPATION_TICKS
                        : BeehiveBlockEntity.MIN_OCCUPATION_TICKS_NECTARLESS;
                if (level.getGameTime() - occupant.getLong("EnteredAt") < minimumOccupation) continue;

                for (Direction direction : openEntrances) {
                    if (ApiaryModuleItem.releaseBee(level, machine, moduleSlot, index, direction)) return;
                }
            }
        }
    }

    public static void releaseStoredBeesBeforeRemoval(ServerLevel level, MachineFrameworkBlockEntity machine) {
        for (int moduleSlot = 0; moduleSlot < machine.getModuleHandler().getSlots(); moduleSlot++) {
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(moduleSlot);
            if (!moduleStack.is(ModItems.APIARY_MODULE.get())) continue;

            List<Direction> exitDirections = new ArrayList<>(getOpenEntrances(machine));
            for (Direction direction : Direction.values()) {
                if (!exitDirections.contains(direction)) exitDirections.add(direction);
            }
            for (int beeIndex = ApiaryModuleItem.getApiaryBeeCount(moduleStack) - 1; beeIndex >= 0; beeIndex--) {
                for (Direction direction : exitDirections) {
                    BlockPos exitPos = machine.getBlockPos().relative(direction);
                    if (!level.getBlockState(exitPos).getCollisionShape(level, exitPos).isEmpty()) continue;
                    if (ApiaryModuleItem.releaseBee(level, machine, moduleSlot, beeIndex, direction)) break;
                }
            }
        }
    }

    private static boolean isDaylightAndClear(ServerLevel level, BlockPos pos) {
        return Math.floorMod(level.getDayTime(), DAY_LENGTH) < NIGHT_START
                && !level.isRainingAt(pos.above());
    }

    private static List<Direction> getOpenEntrances(MachineFrameworkBlockEntity machine) {
        Level level = machine.getLevel();
        if (level == null) return List.of();
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        return Arrays.stream(RelativeSide.values())
                .filter(side -> machine.getEffectiveFaceMode(side) == IoModuleItem.FaceMode.OPEN)
                .map(side -> side.toWorldDirection(facing))
                .filter(direction -> level.getBlockState(machine.getBlockPos().relative(direction))
                        .getCollisionShape(level, machine.getBlockPos().relative(direction)).isEmpty())
                .toList();
    }
}