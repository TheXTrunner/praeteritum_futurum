package com.thextrunner.praeteritum_futurum.api.forester;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Registry of tree-shape definitions used by the Forester Module. */
public final class ForesterTreeRegistry {
    public static final int HARD_MAX_HORIZONTAL_RADIUS = 32;
    public static final int HARD_MAX_VERTICAL_DISTANCE = 128;
    public static final int HARD_MAX_LEAF_SEARCH_RADIUS = 6;
    public static final int HARD_MAX_LOG_BLOCKS = 2048;
    public static final int HARD_MAX_TOTAL_BLOCKS = 8192;

    private static final Map<ResourceLocation, ForesterTreeDefinition> DEFINITIONS = new LinkedHashMap<>();

    private ForesterTreeRegistry() {
    }

    /**
     * Registers a definition used to recognize a tree candidate. Register definitions during mod initialization.
     * Registering the same instance again is harmless; a different definition using the same ID is an error.
     *
     * @throws IllegalArgumentException if the definition's scan bounds exceed the hard safety limits
     * @throws IllegalStateException if a different definition is already registered for the ID
     */
    public static synchronized void register(ResourceLocation id, ForesterTreeDefinition definition) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(definition, "definition");
        validateBounds(definition);

        ForesterTreeDefinition existing = DEFINITIONS.putIfAbsent(id, definition);
        if (existing != null && existing != definition) {
            throw new IllegalStateException("A Forester tree definition is already registered for " + id);
        }
    }

    /** Returns an immutable snapshot of definitions in registration order. */
    public static synchronized List<ForesterTreeDefinition> getDefinitions() {
        return List.copyOf(DEFINITIONS.values());
    }

    private static void validateBounds(ForesterTreeDefinition definition) {
        if (definition.maximumHorizontalRadius() < 1
                || definition.maximumHorizontalRadius() > HARD_MAX_HORIZONTAL_RADIUS) {
            throw new IllegalArgumentException("Forester tree horizontal radius must be between 1 and "
                    + HARD_MAX_HORIZONTAL_RADIUS);
        }
        if (definition.maximumVerticalDistance() < 1
                || definition.maximumVerticalDistance() > HARD_MAX_VERTICAL_DISTANCE) {
            throw new IllegalArgumentException("Forester tree vertical distance must be between 1 and "
                    + HARD_MAX_VERTICAL_DISTANCE);
        }
        if (definition.maximumLeafSearchRadius() < 1
                || definition.maximumLeafSearchRadius() > HARD_MAX_LEAF_SEARCH_RADIUS) {
            throw new IllegalArgumentException("Forester tree leaf search radius must be between 1 and "
                    + HARD_MAX_LEAF_SEARCH_RADIUS);
        }
        if (definition.maximumLogBlocks() < 1 || definition.maximumLogBlocks() > HARD_MAX_LOG_BLOCKS) {
            throw new IllegalArgumentException("Forester tree log limit must be between 1 and "
                    + HARD_MAX_LOG_BLOCKS);
        }
        if (definition.maximumTotalBlocks() < definition.maximumLogBlocks()
                || definition.maximumTotalBlocks() > HARD_MAX_TOTAL_BLOCKS) {
            throw new IllegalArgumentException("Forester tree block limit must be at least its log limit and at most "
                    + HARD_MAX_TOTAL_BLOCKS);
        }
    }
}