package com.thextrunner.praeteritum_futurum.gametest.piston;

import com.thextrunner.praeteritum_futurum.accessor.PistonBlockEntityPatch;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTest for a Machine Framework moved through a remote chunk unload and reload. */
@PrefixGameTestTemplate(false)
public final class PistonChunkUnloadGameTests {
    private static final int MAX_CHUNK_WAIT_TICKS = 100;
    private static final int MAX_TRANSIT_WAIT_TICKS = 20;

    /** Prevents construction of this static GameTest suite. */
    private PistonChunkUnloadGameTests() {
    }

    /** Checks piston transit preserves machine data while its remote chunk unloads and reloads.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = "pistonunloadeddestinationgametests.empty", templateNamespace = PraeteritumFuturumMod.MODID,
            batch = "pistonChunkUnload",
            timeoutTicks = 360)
    public static void movingMachineSurvivesRemoteChunkUnloadAndReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos spawnChunk = new ChunkPos(level.getSharedSpawnPos());
        ChunkPos remoteChunk = new ChunkPos(spawnChunk.x + 64, spawnChunk.z + 64);
        BlockPos pistonPos = new BlockPos(remoteChunk.getMinBlockX() + 4, 80, remoteChunk.getMinBlockZ() + 4);
        BlockPos machinePos = pistonPos.east();
        BlockPos destinationPos = machinePos.east();
        RemotePistonContext context = new RemotePistonContext(remoteChunk, pistonPos, machinePos, destinationPos,
                null);

        level.setChunkForced(remoteChunk.x, remoteChunk.z, true);
        helper.runAfterDelay(1, () -> waitForRemoteChunk(helper, level, context, 0));
    }

    /** Waits for the remote chunk to load before preparing the piston scenario.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote piston
     * @param context remote piston and machine positions
     * @param waitedTicks elapsed checks while waiting for the chunk
     */
    private static void waitForRemoteChunk(GameTestHelper helper, ServerLevel level, RemotePistonContext context,
                                           int waitedTicks) {
        if (level.hasChunkAt(context.pistonPos())) {
            setUpAndExtendPiston(helper, level, context);
            return;
        }
        if (waitedTicks >= MAX_CHUNK_WAIT_TICKS) {
            failAndReleaseChunk(helper, level, context,
                    "The remote piston chunk did not load after being force-loaded");
            return;
        }
        helper.runAfterDelay(1, () -> waitForRemoteChunk(helper, level, context, waitedTicks + 1));
    }

    /** Places the piston and configured machine, records expected data, and powers the piston.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote piston
     * @param context remote piston and machine positions
     */
    private static void setUpAndExtendPiston(GameTestHelper helper, ServerLevel level, RemotePistonContext context) {
        level.setBlock(context.pistonPos().below(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(context.pistonPos(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(context.machinePos(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(context.destinationPos(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(context.pistonPos(), Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST), 3);
        level.setBlock(context.machinePos(), ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState()
                .setValue(MachineFrameworkBlock.FACING, Direction.NORTH), 3);

        BlockEntity blockEntity = level.getBlockEntity(context.machinePos());
        if (!(blockEntity instanceof MachineFrameworkBlockEntity machine)) {
            failAndReleaseChunk(helper, level, context,
                    "The remote Machine Framework block entity was not created");
            return;
        }
        machine.getModuleHandler().setStackInSlot(0, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
        context = context.withExpectedMachineData(machine.saveCustomOnly(level.registryAccess()));

        level.setBlock(context.pistonPos().below(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        RemotePistonContext configuredContext = context;
        helper.runAfterDelay(1, () -> waitForMovingMachine(helper, level, configuredContext, 0));
    }

    /** Waits for piston transit to begin, verifies carried data, then releases the remote chunk.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote piston
     * @param context remote piston and expected machine data
     * @param waitedTicks elapsed checks while waiting for transit
     */
    private static void waitForMovingMachine(GameTestHelper helper, ServerLevel level, RemotePistonContext context,
                                             int waitedTicks) {
        if (level.getBlockState(context.destinationPos()).is(Blocks.MOVING_PISTON)
                && level.getBlockEntity(context.destinationPos()) instanceof PistonMovingBlockEntity moving) {
            if (moving.getProgress(0.0F) >= 1.0F) {
                failAndReleaseChunk(helper, level, context,
                        "The remote moving-piston block entity was already at the end of its movement");
                return;
            }
            if (!(moving instanceof PistonBlockEntityPatch patch)
                    || !context.expectedMachineData().equals(patch.mte_getHeldBlockEntityData())) {
                failAndReleaseChunk(helper, level, context,
                        "The moving piston did not contain the expected Machine Framework data during transit");
                return;
            }

            level.setChunkForced(context.chunkPos().x, context.chunkPos().z, false);
            helper.runAfterDelay(1, () -> waitForRemoteChunkUnload(helper, level, context, 0));
            return;
        }
        if (waitedTicks >= MAX_TRANSIT_WAIT_TICKS) {
            failAndReleaseChunk(helper, level, context,
                    "The piston did not begin moving the remote Machine Framework: "
                            + describeState(level, context));
            return;
        }
        helper.runAfterDelay(1, () -> waitForMovingMachine(helper, level, context, waitedTicks + 1));
    }

    /** Waits for the released remote chunk to unload, then requests it again.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote piston
     * @param context remote chunk and machine positions
     * @param waitedTicks elapsed checks while waiting for unload
     */
    private static void waitForRemoteChunkUnload(GameTestHelper helper, ServerLevel level,
                                                  RemotePistonContext context, int waitedTicks) {
        if (!level.hasChunkAt(context.pistonPos())) {
            level.setChunkForced(context.chunkPos().x, context.chunkPos().z, true);
            helper.runAfterDelay(1, () -> waitForRemoteChunkReload(helper, level, context, 0));
            return;
        }
        if (waitedTicks >= MAX_CHUNK_WAIT_TICKS) {
            failAndReleaseChunk(helper, level, context,
                    "The remote chunk remained loaded after its force-load ticket was removed");
            return;
        }
        helper.runAfterDelay(1, () -> waitForRemoteChunkUnload(helper, level, context, waitedTicks + 1));
    }

    /** Waits for the force-loaded chunk to return before checking machine restoration.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote piston
     * @param context remote chunk and machine positions
     * @param waitedTicks elapsed checks while waiting for reload
     */
    private static void waitForRemoteChunkReload(GameTestHelper helper, ServerLevel level,
                                                  RemotePistonContext context, int waitedTicks) {
        if (level.hasChunkAt(context.pistonPos())) {
            helper.runAfterDelay(1, () -> waitForMachineRestoration(helper, level, context, 0));
            return;
        }
        if (waitedTicks >= MAX_CHUNK_WAIT_TICKS) {
            failAndReleaseChunk(helper, level, context,
                    "The remote chunk did not reload after its force-load ticket was restored");
            return;
        }
        helper.runAfterDelay(1, () -> waitForRemoteChunkReload(helper, level, context, waitedTicks + 1));
    }

    /** Advances moving piston entities until the machine is restored and its data is verified.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote piston
     * @param context remote piston and expected machine data
     * @param waitedTicks elapsed checks while waiting for completion
     */
    private static void waitForMachineRestoration(GameTestHelper helper, ServerLevel level,
                                                   RemotePistonContext context, int waitedTicks) {
        BlockEntity destinationEntity = level.getBlockEntity(context.destinationPos());
        if (destinationEntity instanceof PistonMovingBlockEntity moving) {
            if (!(moving instanceof PistonBlockEntityPatch patch)
                    || !context.expectedMachineData().equals(patch.mte_getHeldBlockEntityData())) {
                failAndReleaseChunk(helper, level, context,
                        "The reloaded moving piston lost or changed the Machine Framework data");
                return;
            }
            PistonMovingBlockEntity.tick(level, context.destinationPos(),
                    level.getBlockState(context.destinationPos()), moving);
        }

        BlockEntity sourceEntity = level.getBlockEntity(context.machinePos());
        if (sourceEntity instanceof PistonMovingBlockEntity sourceMoving) {
            PistonMovingBlockEntity.tick(level, context.machinePos(),
                    level.getBlockState(context.machinePos()), sourceMoving);
        }

        destinationEntity = level.getBlockEntity(context.destinationPos());
        if (destinationEntity instanceof MachineFrameworkBlockEntity movedMachine
                && level.getBlockState(context.destinationPos()).is(ModBlocks.MACHINE_FRAMEWORK.get())) {
            boolean sourceStillContainsMachine = level.getBlockState(context.machinePos())
                    .is(ModBlocks.MACHINE_FRAMEWORK.get());
            if (sourceStillContainsMachine || !hasExpectedMachineData(movedMachine)) {
                failAndReleaseChunk(helper, level, context,
                        "The machine did not finish in one location with its module and inventory intact: "
                                + describeState(level, context));
                return;
            }

            int restoredMachineCount = 0;
            for (BlockPos pos : new BlockPos[]{context.machinePos(), context.destinationPos()}) {
                if (level.getBlockState(pos).is(ModBlocks.MACHINE_FRAMEWORK.get())
                        && level.getBlockEntity(pos) instanceof MachineFrameworkBlockEntity) {
                    restoredMachineCount++;
                }
            }
            if (restoredMachineCount != 1) {
                failAndReleaseChunk(helper, level, context,
                        "The piston move should restore exactly one Machine Framework, found "
                                + restoredMachineCount);
                return;
            }
            completeTest(helper, level, context);
            return;
        }

        if (waitedTicks >= MAX_TRANSIT_WAIT_TICKS) {
            failAndReleaseChunk(helper, level, context,
                    "The reloaded piston did not restore the Machine Framework: "
                            + describeState(level, context));
            return;
        }
        helper.runAfterDelay(1, () -> waitForMachineRestoration(helper, level, context, waitedTicks + 1));
    }

    /** Checks the moved machine contains the Inventory Module and expected diamond stack.
     *
     * @param machine machine block entity to inspect
     * @return whether the module and inventory contents match the fixture setup
     */
    private static boolean hasExpectedMachineData(MachineFrameworkBlockEntity machine) {
        return machine.getModuleHandler().getStackInSlot(0).is(ModItems.INVENTORY_MODULE.get())
                && machine.getInventoryHandler().getStackInSlot(0).is(Items.DIAMOND)
                && machine.getInventoryHandler().getStackInSlot(0).getCount() == 7;
    }

    /** Releases the remote chunk ticket and marks the GameTest successful.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote chunk
     * @param context remote chunk whose force-load ticket is removed
     */
    private static void completeTest(GameTestHelper helper, ServerLevel level, RemotePistonContext context) {
        level.setChunkForced(context.chunkPos().x, context.chunkPos().z, false);
        helper.succeed();
    }

    /** Builds a diagnostic snapshot of piston, source, destination, and chunk-ticking state.
     *
     * @param level server world containing the remote piston
     * @param context positions included in the diagnostic
     * @return readable state summary for GameTest failure messages
     */
    private static String describeState(ServerLevel level, RemotePistonContext context) {
        BlockEntity destinationEntity = level.getBlockEntity(context.destinationPos());
        String machineData = destinationEntity instanceof MachineFrameworkBlockEntity machine
                ? ", module=" + machine.getModuleHandler().getStackInSlot(0)
                + ", inventory=" + machine.getInventoryHandler().getStackInSlot(0)
                : "";
        String movement = destinationEntity instanceof PistonMovingBlockEntity moving
                ? ", progress=" + moving.getProgress(0.0F) + "/" + moving.getProgress(1.0F)
                : "";
        return "piston=" + level.getBlockState(context.pistonPos())
                + ", source=" + level.getBlockState(context.machinePos())
                + ", destination=" + level.getBlockState(context.destinationPos())
                + ", destinationEntity=" + (destinationEntity == null
                ? "null" : destinationEntity.getClass().getName()) + machineData + movement
                + ", blockTicking=" + level.shouldTickBlocksAt(context.chunkPos().toLong());
    }

    /** Releases the remote chunk ticket before failing the GameTest.
     *
     * @param helper GameTest fixture and assertion context
     * @param level server world containing the remote chunk
     * @param context remote chunk whose force-load ticket is removed
     * @param message failure reason
     */
    private static void failAndReleaseChunk(GameTestHelper helper, ServerLevel level,
                                             RemotePistonContext context, String message) {
        level.setChunkForced(context.chunkPos().x, context.chunkPos().z, false);
        helper.fail(message);
    }

    /** Positions and expected saved data shared by asynchronous steps of the remote piston test.
     *
     * @param chunkPos remote chunk being unloaded and reloaded
     * @param pistonPos piston block position
     * @param machinePos original machine position
     * @param destinationPos piston destination position
     * @param expectedMachineData serialized machine contents expected during transit
     */
    private record RemotePistonContext(ChunkPos chunkPos, BlockPos pistonPos, BlockPos machinePos,
                                       BlockPos destinationPos,
                                       CompoundTag expectedMachineData) {
        /** Returns a copy of the context with the expected serialized machine data.
         *
         * @param data captured machine data used for later comparison
         * @return updated remote piston context
         */
        private RemotePistonContext withExpectedMachineData(CompoundTag data) {
            return new RemotePistonContext(chunkPos, pistonPos, machinePos, destinationPos, data);
        }
    }
}