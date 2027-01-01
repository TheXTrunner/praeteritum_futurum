package com.thextrunner.praeteritum_futurum.mixin;

import com.thextrunner.praeteritum_futurum.experience.GrindstoneExperienceRouting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Allows a scoped Grindstone operation to handle its own experience-orb award. */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin {
    /** Routes an eligible Grindstone reward and cancels the vanilla orb award when handled.
     *
     * @param level server world where experience is awarded
     * @param position reward position
     * @param amount reward amount in XP points
     * @param callback callback cancelled when the active router accepts the reward
     */
    @Inject(method = "award", at = @At("HEAD"), cancellable = true)
    private static void routeGrindstoneExperience(ServerLevel level, Vec3 position, int amount,
                                                   CallbackInfo callback) {
        if (GrindstoneExperienceRouting.tryRoute(level, position, amount)) {
            callback.cancel();
        }
    }
}