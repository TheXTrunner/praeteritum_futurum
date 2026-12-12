package com.thextrunner.praeteritum_futurum.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.util.Lazy;
import org.lwjgl.glfw.GLFW;

/**
 * Client-only key mapping for configuring Redstone Module components without locking inventory actions.
 */
@EventBusSubscriber(modid = PraeteritumFuturumMod.MODID, value = Dist.CLIENT)
public final class RedstoneKeyMappings {
    public static final Lazy<KeyMapping> CONFIGURE_COMPONENT = Lazy.of(() -> new KeyMapping(
            "key.praeteritum_futurum.configure_redstone_component",
            KeyConflictContext.GUI,
            KeyModifier.NONE,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            "key.categories.praeteritum_futurum"
    ));

    private RedstoneKeyMappings() {
    }

    public static boolean isConfigureComponentDown() {
        KeyMapping keyMapping = CONFIGURE_COMPONENT.get();
        if (keyMapping.isUnbound()) return false;

        InputConstants.Key key = keyMapping.getKey();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            Minecraft minecraft = Minecraft.getInstance();
            return InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key.getValue());
        }
        return keyMapping.isDown();
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(CONFIGURE_COMPONENT.get());
    }
}