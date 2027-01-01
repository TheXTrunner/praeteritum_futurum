package com.thextrunner.praeteritum_futurum.gametest.piston;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Development-only seams for simulating unavailable piston positions and another mod allowing
 * a block entity to move, without changing production piston behavior.
 */
public final class PistonAbortTestFixture {
    private static volatile ForcedDestination forcedDestination;
    private static volatile ForcedDestruction forcedDestruction;
    private static volatile ForcedPushableBlockEntity forcedPushableBlockEntity;

    /** Prevents construction of this test-only fixture. */
    private PistonAbortTestFixture() {
    }

    /** Marks one destination as unavailable to piston preflight for a limited time.
     *
     * @param level world containing the destination
     * @param destination position treated as unavailable
     * @param lifetimeTicks game ticks until the simulated condition expires
     * @throws IllegalStateException when called in a production environment
     */
    public static synchronized void forceUnloadedDestination(Level level, BlockPos destination, long lifetimeTicks) {
        if (FMLEnvironment.production) {
            throw new IllegalStateException("Piston abort fixture is only available in development environments");
        }
        forcedDestination = new ForcedDestination(level, destination.immutable(),
                level.getGameTime() + lifetimeTicks, new AtomicInteger());
    }

    /** Checks whether a position matches the active simulated-unloaded destination.
     *
     * @param level world performing the check
     * @param pos position being checked
     * @return whether the position is currently forced unavailable
     */
    public static boolean isForcedUnloaded(Level level, BlockPos pos) {
        ForcedDestination active = forcedDestination;
        if (FMLEnvironment.production || active == null) {
            return false;
        }
        if (active.level() != level || level.getGameTime() > active.expiresAt()) {
            clear(active);
            return false;
        }
        if (!active.destination().equals(pos)) {
            return false;
        }
        active.checks().incrementAndGet();
        return true;
    }

    /** Returns the number of times the active forced destination was checked.
     *
     * @param level world associated with the fixture
     * @param destination simulated-unloaded position
     * @return matching check count, or zero when no matching fixture is active
     */
    public static int destinationCheckCount(Level level, BlockPos destination) {
        ForcedDestination active = forcedDestination;
        if (active == null || active.level() != level || !active.destination().equals(destination)) {
            return 0;
        }
        return active.checks().get();
    }

    /** Marks one destruction position as unavailable to piston preflight for a limited time.
     *
     * @param level world containing the position
     * @param position position treated as unavailable for destruction checks
     * @param lifetimeTicks game ticks until the simulated condition expires
     * @throws IllegalStateException when called in a production environment
     */
    public static synchronized void forceUnloadedDestructionPosition(
            Level level, BlockPos position, long lifetimeTicks) {
        if (FMLEnvironment.production) {
            throw new IllegalStateException("Piston abort fixture is only available in development environments");
        }
        forcedDestruction = new ForcedDestruction(level, position.immutable(),
                level.getGameTime() + lifetimeTicks, new AtomicInteger());
    }

    /** Checks whether a position matches the active simulated-unloaded destruction position.
     *
     * @param level world performing the check
     * @param pos position being checked
     * @return whether the position is currently forced unavailable for destruction
     */
    public static boolean isForcedUnloadedDestructionPosition(Level level, BlockPos pos) {
        ForcedDestruction active = forcedDestruction;
        if (FMLEnvironment.production || active == null) {
            return false;
        }
        if (active.level() != level || level.getGameTime() > active.expiresAt()) {
            clear(active);
            return false;
        }
        if (!active.position().equals(pos)) {
            return false;
        }
        active.checks().incrementAndGet();
        return true;
    }

    /** Returns the number of times the active destruction position was checked.
     *
     * @param level world associated with the fixture
     * @param position simulated-unloaded destruction position
     * @return matching check count, or zero when no matching fixture is active
     */
    public static int destructionCheckCount(Level level, BlockPos position) {
        ForcedDestruction active = forcedDestruction;
        if (active == null || active.level() != level || !active.position().equals(position)) {
            return 0;
        }
        return active.checks().get();
    }

    /** Temporarily marks a block entity position as pushable for piston preflight tests.
     *
     * @param level world containing the block entity position
     * @param position position treated as movable
     * @param lifetimeTicks game ticks until the simulated condition expires
     * @throws IllegalStateException when called in a production environment
     */
    public static synchronized void forcePushableBlockEntity(Level level, BlockPos position, long lifetimeTicks) {
        if (FMLEnvironment.production) {
            throw new IllegalStateException("Piston test fixture is only available in development environments");
        }
        forcedPushableBlockEntity = new ForcedPushableBlockEntity(level, position.immutable(),
                level.getGameTime() + lifetimeTicks, new AtomicInteger());
    }

    /** Checks whether a position matches the active simulated-pushable block entity.
     *
     * @param level world performing the check
     * @param pos position being checked
     * @return whether the position is currently forced pushable
     */
    public static boolean isForcedPushableBlockEntity(Level level, BlockPos pos) {
        ForcedPushableBlockEntity active = forcedPushableBlockEntity;
        if (FMLEnvironment.production || active == null) {
            return false;
        }
        if (active.level() != level || level.getGameTime() > active.expiresAt()) {
            clear(active);
            return false;
        }
        if (!active.position().equals(pos)) {
            return false;
        }
        active.checks().incrementAndGet();
        return true;
    }

    /** Returns the number of times the active simulated-pushable position was checked.
     *
     * @param level world associated with the fixture
     * @param position simulated-pushable block entity position
     * @return matching check count, or zero when no matching fixture is active
     */
    public static int pushabilityCheckCount(Level level, BlockPos position) {
        ForcedPushableBlockEntity active = forcedPushableBlockEntity;
        if (active == null || active.level() != level || !active.position().equals(position)) {
            return 0;
        }
        return active.checks().get();
    }

    /** Clears the forced-pushable condition when it matches the supplied world and position.
     *
     * @param level world associated with the fixture
     * @param position simulated-pushable position to clear
     */
    public static synchronized void clearForcedPushableBlockEntity(Level level, BlockPos position) {
        ForcedPushableBlockEntity active = forcedPushableBlockEntity;
        if (active != null && active.level() == level && active.position().equals(position)) {
            forcedPushableBlockEntity = null;
        }
    }

    /** Clears the forced destruction-position condition when it matches the supplied target.
     *
     * @param level world associated with the fixture
     * @param position simulated-unloaded position to clear
     */
    public static synchronized void clearDestructionPosition(Level level, BlockPos position) {
        ForcedDestruction active = forcedDestruction;
        if (active != null && active.level() == level && active.position().equals(position)) {
            forcedDestruction = null;
        }
    }

    /** Clears the forced destination condition when it matches the supplied world and target.
     *
     * @param level world associated with the fixture
     * @param destination simulated-unloaded position to clear
     */
    public static synchronized void clear(Level level, BlockPos destination) {
        ForcedDestination active = forcedDestination;
        if (active != null && active.level() == level && active.destination().equals(destination)) {
            forcedDestination = null;
        }
    }

    /** Clears the destination fixture only if it is still the expected fixture instance.
     *
     * @param expected fixture instance whose expired condition is being cleared
     */
    private static synchronized void clear(ForcedDestination expected) {
        if (forcedDestination == expected) {
            forcedDestination = null;
        }
    }

    /** Clears the destruction fixture only if it is still the expected fixture instance.
     *
     * @param expected fixture instance whose expired condition is being cleared
     */
    private static synchronized void clear(ForcedDestruction expected) {
        if (forcedDestruction == expected) {
            forcedDestruction = null;
        }
    }

    /** Clears the pushable block entity fixture only if it is still the expected instance.
     *
     * @param expected fixture instance whose expired condition is being cleared
     */
    private static synchronized void clear(ForcedPushableBlockEntity expected) {
        if (forcedPushableBlockEntity == expected) {
            forcedPushableBlockEntity = null;
        }
    }

    private record ForcedDestination(Level level, BlockPos destination, long expiresAt, AtomicInteger checks) {
    }

    private record ForcedDestruction(Level level, BlockPos position, long expiresAt, AtomicInteger checks) {
    }

    private record ForcedPushableBlockEntity(Level level, BlockPos position, long expiresAt, AtomicInteger checks) {
    }
}
