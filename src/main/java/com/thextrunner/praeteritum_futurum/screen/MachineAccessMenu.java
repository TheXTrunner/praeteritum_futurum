package com.thextrunner.praeteritum_futurum.screen;

import net.minecraft.core.BlockPos;

interface MachineAccessMenu {
    BlockPos getBlockPos();

    boolean isPublicForDisplay();

    boolean canChangeAccessForDisplay();
}