package com.thextrunner.praeteritum_futurum.blockmanipulator;

import com.thextrunner.praeteritum_futurum.Config;
import net.minecraft.world.level.Level;

/** Limits verbose Block Manipulator diagnostics to one operation window about every 100 ticks. */
final class BlockManipulatorDebugLogging {

    private static final long SAMPLE_INTERVAL_TICKS = 100;

    /** Prevents construction of this static logging helper. */
    private BlockManipulatorDebugLogging() {
    }

    /** Returns whether debug logging is enabled and this tick falls inside the sampled window. */
    static boolean shouldLog(Level level) {
        if (!Config.isDebugLoggingEnabled()) {
            return false;
        }

        int operationInterval = Config.getBlockModuleTickRate();
        return Math.floorMod(level.getGameTime(), SAMPLE_INTERVAL_TICKS) < operationInterval;
    }
}