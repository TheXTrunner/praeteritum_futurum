package com.thextrunner.praeteritum_futurum;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Mod configuration system using NeoForge's ModConfigSpec API.
 * <p>
 * This class defines all user-editable settings for the mod. Each config value
 * is a typed ModConfigSpec.*Value (BooleanValue, IntValue, DoubleValue, etc.)
 * that NeoForge automatically serializes to a TOML config file at:
 * <code>.minecraft/config/praeteritum_futurum-common.toml</code>
 * <p>
 * How it works:
 * 1. BUILDER is a fluent API that chains .comment() and .define() calls
 * 2. Each .define() call creates a typed config value with a name and default
 * 3. .build() at the end creates the final ModConfigSpec object
 * 4. The spec is registered in PraeteritumFuturumMod's constructor
 * <p>
 * Config categories are created with BUILDER.push("category_name") and closed
 * with BUILDER.pop(). Values in the same category appear grouped in the TOML file.
 */
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** Creates a configuration facade; its settings are exposed through static members. */
    public Config() {
    }

    // ========================================================================
    // General Settings
    // ========================================================================
    /** General player-facing mod options. */
    public static final class General {
        /** Creates an instance of the general settings category. */
        public General() {
        }
        static {
            BUILDER.translation("text.autoconfig.praeteritum_futurum.category.general")
                    .push("general");
        }

        /**
         * Whether the Yool wrench can rotate blocks.
         * <p>
         * When disabled, right-clicking with a Yool on directional blocks will have
         * no effect. This is useful for servers that want to prevent accidental
         * block rotation or for players who prefer manual rotation.
         */
        public static final ModConfigSpec.BooleanValue ENABLE_YOOL_ROTATION = BUILDER
                .comment(
                        "Enable the Yool wrench block rotation feature",
                        "When disabled, right-clicking with a Yool on directional blocks will do nothing"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.general.enableYoolRotation")
                .define("enableYoolRotation", true);

        static {
            BUILDER.pop();
        }
    }

    // ========================================================================
    // Machine Settings
    // ========================================================================
    /** Machine and module behavior options. */
    public static final class Machine {
        /** Creates an instance of the machine settings category. */
        public Machine() {
        }
        static {
            BUILDER.translation("text.autoconfig.praeteritum_futurum.category.machine")
                    .push("machine");
        }

        /**
         * Tick interval for IO module item transfers.
         * <p>
         * Controls how often IO modules attempt to pull/push items. A value of 1
         * means every tick. The default of 8 matches a hopper's 8-tick transfer cooldown
         * per adjacent inventory-module connection.
         * <p>
         * Higher values reduce server load but slow down item transfer rates.
         * For reference, Minecraft runs at 20 ticks per second, so:
         * - 1 = up to 20 transfer attempts/second
         * - 8 = up to 2.5 transfer attempts/second (hopper cadence; default)
         * - 20 = up to 1 transfer attempt/second
         */
        public static final ModConfigSpec.IntValue IO_TRANSFER_TICK_RATE = BUILDER
                .comment(
                        "How many ticks between IO module item transfer attempts",
                        "Higher values = slower transfers but less server load",
                        "Default: 8 (one transfer attempt every 8 ticks, like a hopper)",
                        "Range: 1-100"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.ioTransferTickRate")
                .defineInRange("ioTransferTickRate", 8, 1, 100);

        /**
         * Maximum repair cost threshold for the Anvil module.
         * <p>
         * In vanilla Minecraft, anvil operations with a repair cost above 40 are
         * marked as "Too Expensive" and cannot be performed. This config allows
         * the Anvil module to bypass that limit.
         * <p>
         * - 0 = no limit (default, allows any repair cost)
         * - 40 = vanilla behavior
         * - any positive value = custom threshold
         */
        public static final ModConfigSpec.IntValue ANVIL_MAX_REPAIR_COST = BUILDER
                .comment(
                        "Maximum repair cost for Anvil module operations",
                        "0 = no limit (default), 40 = vanilla behavior",
                        "Range: 0-100"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.anvilMaxRepairCost")
                .defineInRange("anvilMaxRepairCost", 0, 0, 100);

        /**
         * Enable verbose debug logging for machine modules.
         * <p>
         * When enabled, modules will log detailed information about their operations
         * to the server console/log files. This includes IO module transfers and network
         * packet handling.
         * <p>
         * WARNING: This generates a large amount of log output and should only be
         * enabled for debugging purposes. Keep this disabled on production servers.
         */
        public static final ModConfigSpec.BooleanValue ENABLE_DEBUG_LOGGING = BUILDER
                .comment(
                        "Enable verbose debug logging for all machine modules",
                        "Generates a large amount of log output — only enable for debugging",
                        "Default: false (disabled)"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.enableDebugLogging")
                .define("enableDebugLogging", false);

        /**
         * Tick interval for Redstone Module circuit evaluation.
         * <p>
         * Controls how often the Redstone Module evaluates its circuit logic.
         * A value of 1 means every tick. The default of 5 means the circuit
         * is evaluated every 5 ticks (4 times per second).
         * <p>
         * Higher values reduce server load but slow down redstone response time.
         */
        public static final ModConfigSpec.IntValue REDSTONE_EVALUATION_TICK_RATE = BUILDER
                .comment(
                        "How many ticks between Redstone Module circuit evaluations",
                        "Higher values = slower redstone response but less server load",
                        "Default: 5 (evaluates every 5 ticks, 4 times per second)",
                        "Range: 1-100"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.redstoneEvaluationTickRate")
                .defineInRange("redstoneEvaluationTickRate", 5, 1, 100);

        /**
         * Number of game ticks between Block Manipulator processing passes.
         * The default is 8 ticks; the accepted range is 1 to 100.
         */
        public static final ModConfigSpec.IntValue BLOCK_MODULE_TICK_RATE = BUILDER
                .comment(
                        "How many ticks between Block Manipulator operations",
                        "Higher values = slower operations but less server load",
                        "Default: 8",
                        "Range: 1-100"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.blockModuleTickRate")
                .defineInRange("blockModuleTickRate", 8, 1, 100);

        /**
         * Allows the Block Manipulator's final placement fallback to place a saved block state
         * without valid support. Disabled by default.
         */
        public static final ModConfigSpec.BooleanValue ALLOW_FLOATING_BLOCKS = BUILDER
                .comment(
                        "Allow the Block Manipulator to place blocks without valid support",
                        "When disabled, blocks that cannot survive at the target position are not placed",
                        "Default: false"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.allowFloatingBlocks")
                .define("allowFloatingBlocks", false);

        /** Maximum attraction distance available to a Feeder Module. */
        public static final ModConfigSpec.IntValue FEEDER_MAX_ATTRACTION_RANGE = BUILDER
                .comment(
                        "Maximum allowed attraction distance in blocks for Feeder Modules",
                        "Each Feeder Module can be configured to use a lower distance",
                        "Default: 24 blocks",
                        "Range: 4-64"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.feederAttractionRange")
                .defineInRange("feederAttractionRange", 24, 4, 64);

        /** Maximum item collection distance available to a Catcher Module. */
        public static final ModConfigSpec.IntValue CATCHER_MAX_ITEM_RANGE = BUILDER
                .comment(
                        "Maximum item collection distance in blocks for Catcher Modules",
                        "Each Catcher Module can be configured to use a lower distance",
                        "Default: 16 blocks",
                        "Range: 4-16"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.catcherMaxItemRange")
                .defineInRange("catcherMaxItemRange", 16, 4, 16);

        /** Maximum local count of each supported animal species for a Feeder Module. */
        public static final ModConfigSpec.IntValue FEEDER_POPULATION_LIMIT = BUILDER
                .comment(
                        "Maximum local count of each supported species for Feeder Modules",
                        "Babies count toward this limit; independent reproduction such as chicken eggs is not controlled",
                        "Default: 24",
                        "Range: 2-128"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.feederPopulationLimit")
                .defineInRange("feederPopulationLimit", 24, 2, 128);

        /** Tick interval between Feeder Module attraction and feeding checks. */
        public static final ModConfigSpec.IntValue FEEDER_TICK_RATE = BUILDER
                .comment(
                        "Ticks between Feeder Module attraction and feeding checks",
                        "Higher values reduce server load",
                        "Default: 8",
                        "Range: 1-100"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.feederTickRate")
                .defineInRange("feederTickRate", 8, 1, 100);

        /** Maximum attraction distance available to a Grinder Module. */
        public static final ModConfigSpec.IntValue GRINDER_MAX_ATTRACTION_RANGE = BUILDER
                .comment(
                        "Maximum allowed attraction distance in blocks for Grinder Modules",
                        "Each Grinder Module can be configured to use a lower distance",
                        "Default: 24 blocks",
                        "Range: 4-64"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.grinderAttractionRange")
                .defineInRange("grinderAttractionRange", 24, 4, 64);

        /** Tick interval between Grinder Module attraction, processing, and output checks. */
        public static final ModConfigSpec.IntValue GRINDER_TICK_RATE = BUILDER
                .comment(
                        "Ticks between Grinder Module attraction, processing, and output checks",
                        "Higher values reduce server load",
                        "Default: 20",
                        "Range: 1-100"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.machine.grinderTickRate")
                .defineInRange("grinderTickRate", 20, 1, 100);

        static {
            BUILDER.pop();
        }
    }

    // ========================================================================
    // Loot Settings
    // ========================================================================
    /** Mob loot options. */
    public static final class Loot {
        /** Creates an instance of the loot settings category. */
        public Loot() {
        }
        static {
            BUILDER.translation("text.autoconfig.praeteritum_futurum.category.loot")
                    .push("loot");
        }

        /**
         * Enable sand drops from Husks.
         * <p>
         * When enabled, Husks have a chance to drop sand on death, reflecting their
         * desert biome origin. This is analogous to how zombies drop rotten flesh.
         */
        public static final ModConfigSpec.BooleanValue ENABLE_HUSK_SAND_DROP = BUILDER
                .comment(
                        "Enable sand drops from Husks",
                        "Husks live in deserts, so sand is their biome signature drop",
                        "Default: true (enabled)"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.loot.enableHuskSandDrop")
                .define("enableHuskSandDrop", true);

        /**
         * Chance for Husks to drop sand (0.0 to 1.0).
         * <p>
         * This is checked per Husk death. A value of 0.025 means a 2.5% chance,
         * matching the rarity of iron/carrot/potato drops from Husks.
         */
        public static final ModConfigSpec.DoubleValue HUSK_SAND_DROP_CHANCE = BUILDER
                .comment(
                        "Chance for Husks to drop sand (0.0 to 1.0)",
                        "0.025 = 2.5% chance (matches iron/carrot/potato rarity)",
                        "0.0 = disabled, 1.0 = always drops",
                        "Range: 0.0-1.0"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropChance")
                .defineInRange("huskSandDropChance", 0.025, 0.0, 1.0);

        /**
         * Minimum sand count dropped by Husks.
         * <p>
         * When a Husk drops sand, it drops between min and max amount (inclusive).
         */
        public static final ModConfigSpec.IntValue HUSK_SAND_DROP_MIN = BUILDER
                .comment(
                        "Minimum sand count dropped by Husks",
                        "When a Husk drops sand, it drops between min and max amount",
                        "Range: 0-64"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMin")
                .defineInRange("huskSandDropMin", 0, 0, 64);

        /**
         * Maximum sand count dropped by Husks.
         * <p>
         * When a Husk drops sand, it drops between min and max amount (inclusive).
         */
        public static final ModConfigSpec.IntValue HUSK_SAND_DROP_MAX = BUILDER
                .comment(
                        "Maximum sand count dropped by Husks",
                        "When a Husk drops sand, it drops between min and max amount",
                        "Range: 0-64"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.loot.huskSandDropMax")
                .defineInRange("huskSandDropMax", 1, 0, 64);

        static {
            BUILDER.pop();
        }
    }

    // ========================================================================
    // World Generation Settings
    // ========================================================================
    /** World-generation options that affect newly created worlds. */
    public static final class WorldGen {
        /** Creates an instance of the world-generation settings category. */
        public WorldGen() {
        }
        static {
            BUILDER.translation("text.autoconfig.praeteritum_futurum.category.worldgen")
                    .push("worldgen");
        }

        /**
         * Multiplier for Ruined Outpost structure spawn rate.
         * <p>
         * This multiplier is intended to affect the spacing between structures in the world.
         * The base spacing is 34 chunks. The intended formula is:
         * <code>effectiveSpacing = baseSpacing / spawnRateMultiplier</code>
         * <p>
         * Examples:
         * - 1.0 = default spawn rate (spacing 34)
         * - 2.0 = twice as many structures (spacing 17)
         * - 0.5 = half as many structures (spacing 68)
         * - 0.0 = effectively disables structure spawning (spacing becomes very large)
         * <p>
         * The custom structure placement reads this multiplier when calculating
         * effective spacing.
         */
        public static final ModConfigSpec.DoubleValue STRUCTURE_SPAWN_RATE = BUILDER
                .comment(
                        "Multiplier for Ruined Outpost structure spawn rate",
                        "1.0 = default, 2.0 = twice as many, 0.5 = half as many, 0.0 = disabled",
                        "Range: 0.0-10.0",
                        "This setting only works at world creation!"
                )
                .translation("text.autoconfig.praeteritum_futurum.option.worldgen.ruinedOutpostSpawnRate")
                .defineInRange("ruinedOutpostSpawnRate", 1.0, 0.0, 10.0);

        static {
            BUILDER.pop();
        }
    }

    /**
     * Force initialization of all inner config classes so their static blocks
     * populate the BUILDER before we call .build(). Without this, the inner
     * classes are never loaded (Java loads inner classes lazily on first access),
     * and the spec is built empty — resulting in a blank config screen.
     */
    @SuppressWarnings("unused")
    private static final void initConfigClasses() {
        // Accessing a static field forces the inner class to initialize
        Object ignore = General.ENABLE_YOOL_ROTATION;
        ignore = Machine.IO_TRANSFER_TICK_RATE;
        ignore = Machine.ANVIL_MAX_REPAIR_COST;
        ignore = Machine.ENABLE_DEBUG_LOGGING;
        ignore = Machine.REDSTONE_EVALUATION_TICK_RATE;
        ignore = Machine.BLOCK_MODULE_TICK_RATE;
        ignore = Machine.ALLOW_FLOATING_BLOCKS;
        ignore = Machine.FEEDER_MAX_ATTRACTION_RANGE;
        ignore = Machine.FEEDER_POPULATION_LIMIT;
        ignore = Machine.FEEDER_TICK_RATE;
        ignore = Loot.ENABLE_HUSK_SAND_DROP;
        ignore = Loot.HUSK_SAND_DROP_CHANCE;
        ignore = Loot.HUSK_SAND_DROP_MIN;
        ignore = Loot.HUSK_SAND_DROP_MAX;
        ignore = WorldGen.STRUCTURE_SPAWN_RATE;
    }

    /**
     * The final built config spec — this is what gets registered with NeoForge.
     * Built after all inner class static blocks have run (ensured by initConfigClasses).
     */
    static final ModConfigSpec SPEC;
    static {
        initConfigClasses();
        SPEC = BUILDER.build();
    }

    // ========================================================================
    // Accessors keep callers independent of the nested config categories.
    // ========================================================================

    /**
     * Gets the configured I/O transfer tick rate.
     *
     * @return the number of game ticks between transfer attempts
     */
    public static int getIoTransferTickRate() {
        return Machine.IO_TRANSFER_TICK_RATE.get();
    }

    /**
     * Gets whether Yool rotation is enabled.
     *
     * @return whether the Yool can rotate supported blocks
     */
    public static boolean isYoolRotationEnabled() {
        return General.ENABLE_YOOL_ROTATION.get();
    }

    /**
     * Gets the structure spawn rate multiplier used by the custom placement type.
     *
     * @return the structure spawn rate multiplier
     */
    public static double getStructureSpawnRate() {
        return WorldGen.STRUCTURE_SPAWN_RATE.get();
    }

    /**
     * Gets the configured Anvil module maximum repair cost.
     *
     * @return the repair cost limit, where zero disables the limit
     */
    public static int getAnvilMaxRepairCost() {
        return Machine.ANVIL_MAX_REPAIR_COST.get();
    }

    /**
     * Gets whether debug logging is enabled.
     *
     * @return whether verbose machine logging is enabled
     */
    public static boolean isDebugLoggingEnabled() {
        return Machine.ENABLE_DEBUG_LOGGING.get();
    }

    /**
     * Gets whether Husk sand drops are enabled.
     *
     * @return whether Husks may drop sand
     */
    public static boolean isHuskSandDropEnabled() {
        return Loot.ENABLE_HUSK_SAND_DROP.get();
    }

    /**
     * Gets the configured Husk sand drop chance.
     *
     * @return the probability of a sand drop, from zero to one
     */
    public static double getHuskSandDropChance() {
        return Loot.HUSK_SAND_DROP_CHANCE.get();
    }

    /**
     * Gets the minimum number of sand items Husk can drop.
     *
     * @return the minimum sand drop count
     */
    public static int getHuskSandDropMin() {
        return Loot.HUSK_SAND_DROP_MIN.get();
    }

    /**
     * Gets the maximum number of sand items Husk can drop.
     *
     * @return the maximum sand drop count
     */
    public static int getHuskSandDropMax() {
        return Loot.HUSK_SAND_DROP_MAX.get();
    }

    /**
     * Gets the Redstone Module evaluation tick rate.
     *
     * @return the number of ticks between circuit evaluations
     */
    public static int getRedstoneEvaluationTickRate() {
        return Machine.REDSTONE_EVALUATION_TICK_RATE.get();
    }

    /** Gets the Block Manipulator processing interval.
     *
     * @return the number of ticks between processing passes
     */
    public static int getBlockModuleTickRate() {
        return Machine.BLOCK_MODULE_TICK_RATE.get();
    }

    /** Gets whether the Block Manipulator may place unsupported blocks as a fallback.
     *
     * @return whether unsupported blocks may be placed
     */
    public static boolean isAllowFloatingBlocks() {
        return Machine.ALLOW_FLOATING_BLOCKS.get();
    }
}
