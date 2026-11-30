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

    private BlockManipulatorPlacementTestFixture() {
    }

    /** Configures one development-only {@code setBlock} failure at the position before expiry. */
    public static void failNextSetBlock(Level level, BlockPos position, long lifetimeTicks) {
        if (FMLEnvironment.production) {
            throw new IllegalStateException("Block Manipulator placement fixture is only available in development");
        }
        BlockPos immutablePosition = position.immutable();
        FORCED_WRITE_FAILURES.put(new FailureKey(level, immutablePosition),
                new ForcedWriteFailure(level.getGameTime() + lifetimeTicks, new AtomicInteger()));
    }

    /** Returns true once for a configured position, allowing a test to force one write to fail. */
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

    /** Returns how many configured failures have been consumed for the position. */
    public static int forcedFailureCount(Level level, BlockPos position) {
        ForcedWriteFailure active = FORCED_WRITE_FAILURES.get(new FailureKey(level, position));
        return active == null ? 0 : active.failureCount().get();
    }

    /** Removes any pending forced failure for the specified position. */
    public static void clear(Level level, BlockPos position) {
        FORCED_WRITE_FAILURES.remove(new FailureKey(level, position));
    }

    private record FailureKey(Level level, BlockPos position) {
    }

    private record ForcedWriteFailure(long expiresAt, AtomicInteger failureCount) {
    }
}