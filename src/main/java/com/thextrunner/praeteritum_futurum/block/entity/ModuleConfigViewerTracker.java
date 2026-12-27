package com.thextrunner.praeteritum_futurum.block.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class ModuleConfigViewerTracker {
    private final Map<Integer, Set<UUID>> viewersBySlot = new HashMap<>();

    void add(int slotIndex, UUID playerId) {
        viewersBySlot.computeIfAbsent(slotIndex, ignored -> new HashSet<>()).add(playerId);
    }

    void remove(int slotIndex, UUID playerId) {
        Set<UUID> viewers = viewersBySlot.get(slotIndex);
        if (viewers == null) return;
        viewers.remove(playerId);
        if (viewers.isEmpty()) viewersBySlot.remove(slotIndex);
    }

    boolean contains(int slotIndex, UUID playerId) {
        Set<UUID> viewers = viewersBySlot.get(slotIndex);
        return viewers != null && viewers.contains(playerId);
    }

    boolean hasViewers(int slotIndex) {
        Set<UUID> viewers = viewersBySlot.get(slotIndex);
        return viewers != null && !viewers.isEmpty();
    }

    void clearSlot(int slotIndex) {
        viewersBySlot.remove(slotIndex);
    }
}