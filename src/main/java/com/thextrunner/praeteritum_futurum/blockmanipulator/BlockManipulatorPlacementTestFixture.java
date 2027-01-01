package com.thextrunner.praeteritum_futurum.blockmanipulator;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Development-only write failure used to verify paired-placement rollback.
 */
public final class BlockManipulatorPlacementTestFixture {
    private static final ConcurrentMap<FailureKey, ForcedWriteFailure> FORCED_WRITE_FAILURES =
            new ConcurrentHashMap<>();

    /** Prevents construction of this development-only test fixture. */
    private BlockManipulatorPlacementTestFixture() {
    }

    /** Configures the next matching block-state write to fail during a placement test.
     *
     * @param level level receiving the test failure fixture
     * @param position position whose next state write is rejected
     * @param lifetimeTicks game ticks before the fixture expires
     */
    public static void failNextSetBlock(Level level, BlockPos position, long lifetimeTicks) {
        if (FMLEnvironment.production) {
            throw new IllegalStateException("Block Manipulator placement fixture is only available in development");
        }
        BlockPos immutablePosition = position.immutable();
        FORCED_WRITE_FAILURES.put(new FailureKey(level, immutablePosition),
                new ForcedWriteFailure(level.getGameTime() + lifetimeTicks, new AtomicInteger()));
    }

    /** Consumes and reports a configured failure for the requested write.
     *
     * @param level level containing the failure fixture
     * @param position target block position
     * @return whether this write should fail
     */
    public static boolean shouldFailSetBlock(Level level, BlockPos position) {
        if (FMLEnvironment.production) return false;
        FailureKey key = new FailureKey(level, position);
        ForcedWriteFailure active = FORCED_WRITE_FAILURES.get(key);
        if (active == null) return false;
        if (level.getGameTime() > active.expiresAt()) {
            FORCED_WRITE_FAILURES.remove(key, active);
            return false;
        }
        return active.failureCount().compareAndSet(0, 1);
    }

    /** Returns how many matching writes were rejected by the fixture.
     *
     * @param level level containing the failure fixture
     * @param position target block position
     * @return number of rejected matching writes, or zero when no fixture remains
     */
    public static int forcedFailureCount(Level level, BlockPos position) {
        ForcedWriteFailure active = FORCED_WRITE_FAILURES.get(new FailureKey(level, position));
        return active == null ? 0 : active.failureCount().get();
    }

    /** Removes the failure fixture for the supplied position.
     *
     * @param level level containing the failure fixture
     * @param position target block position
     */
    public static void clear(Level level, BlockPos position) {
        FORCED_WRITE_FAILURES.remove(new FailureKey(level, position));
    }

    private record FailureKey(Level level, BlockPos position) {
    }

    private record ForcedWriteFailure(long expiresAt, AtomicInteger failureCount) {
    }
}