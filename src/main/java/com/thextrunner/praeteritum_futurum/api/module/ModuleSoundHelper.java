package com.thextrunner.praeteritum_futurum.api.module;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

/** Shared sound playback helpers for module actions and client-side ambient sounds. */
public final class ModuleSoundHelper {
    private ModuleSoundHelper() {
    }

    /** Plays a block-category sound at the machine with default volume and pitch. */
    public static void play(Level level, BlockPos pos, SoundEvent soundEvent) {
        play(level, pos, soundEvent, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    /** Plays a local block-category sound with a one-in-N chance on the logical client. */
    public static void playRandomly(Level level, BlockPos pos, SoundEvent soundEvent, int oneIn) {
        playRandomly(level, pos, soundEvent, SoundSource.BLOCKS, 1.0F, 1.0F, oneIn);
    }

    /** Plays a local sound with a one-in-N chance on the logical client. */
    public static void playRandomly(Level level, BlockPos pos, SoundEvent soundEvent, SoundSource source,
                                    float volume, float pitch, int oneIn) {
        if (oneIn <= 0 || !level.isClientSide() || level.random.nextInt(oneIn) != 0) return;
        level.playLocalSound(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                soundEvent, source, volume, pitch, false);
    }

    /** Plays the supplied sound at the machine, doing nothing on the logical client. */
    public static void play(Level level, BlockPos pos, SoundEvent soundEvent, SoundSource source,
                            float volume, float pitch) {
        if (level.isClientSide()) return;
        level.playSound(null, pos, soundEvent, source, volume, pitch);
    }
}