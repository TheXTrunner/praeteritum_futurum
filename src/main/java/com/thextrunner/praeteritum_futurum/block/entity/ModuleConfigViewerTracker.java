package com.thextrunner.praeteritum_futurum.block.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tracks which players currently have a module configuration open for each machine slot. */
final class ModuleConfigViewerTracker {
    private final Map<Integer, Set<UUID>> viewersBySlot = new HashMap<>();

    /** Records a player's configuration view for a module slot.
     *
     * @param slotIndex configured module's grid slot
     * @param playerId UUID of the viewing player
     */
    void add(int slotIndex, UUID playerId) {
        viewersBySlot.computeIfAbsent(slotIndex, ignored -> new HashSet<>()).add(playerId);
    }

    /** Removes a player's configuration view and drops the slot entry when it has no viewers.
     *
     * @param slotIndex configured module's grid slot
     * @param playerId UUID of the player whose view is closing
     */
    void remove(int slotIndex, UUID playerId) {
        Set<UUID> viewers = viewersBySlot.get(slotIndex);
        if (viewers == null) return;
        viewers.remove(playerId);
        if (viewers.isEmpty()) viewersBySlot.remove(slotIndex);
    }

    /** Checks whether a player is recorded as viewing a module configuration.
     *
     * @param slotIndex configured module's grid slot
     * @param playerId UUID of the player to check
     * @return whether that player is registered for the slot
     */
    boolean contains(int slotIndex, UUID playerId) {
        Set<UUID> viewers = viewersBySlot.get(slotIndex);
        return viewers != null && viewers.contains(playerId);
    }

    /** Checks whether any player is viewing a module configuration for a slot.
     *
     * @param slotIndex configured module's grid slot
     * @return whether the slot has at least one recorded viewer
     */
    boolean hasViewers(int slotIndex) {
        Set<UUID> viewers = viewersBySlot.get(slotIndex);
        return viewers != null && !viewers.isEmpty();
    }

    /** Removes all viewer records for a module slot.
     *
     * @param slotIndex module grid slot whose viewers should be cleared
     */
    void clearSlot(int slotIndex) {
        viewersBySlot.remove(slotIndex);
    }
}