package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.player.Player;

import java.util.Objects;

/**
 * Narrow context available when a module setting is read or updated. The shared packet handler
 * performs menu ownership, range, and machine-edit checks before invoking a writer; this context
 * gives module callbacks the player, target position, slot, and registry access without exposing
 * the concrete machine block entity.
 *
 * @param player player whose setting update or read is being processed
 * @param machinePos target machine position
 * @param moduleSlot target module grid slot
 * @param registries registry access for registry-aware values
 */
public record ModuleSettingContext(Player player, BlockPos machinePos, int moduleSlot,
                                   HolderLookup.Provider registries) {
    /** Validates that player, machine position, and registry access are available.
     *
     * @param player player whose setting update or read is being processed
     * @param machinePos target machine position
     * @param moduleSlot target module grid slot
     * @param registries registry access for registry-aware values
     * @throws NullPointerException if a required reference is {@code null}
     */
    public ModuleSettingContext {
        Objects.requireNonNull(player);
        Objects.requireNonNull(machinePos);
        Objects.requireNonNull(registries);
    }
}