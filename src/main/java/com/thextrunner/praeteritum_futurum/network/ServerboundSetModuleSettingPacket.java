package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Sends an encoded setting value to the setting declared by the module installed in the target slot.
 * The server resolves the setting from the installed item and applies the shared authorization and
 * validation path; the client-provided value is never trusted directly.
 *
 * @param blockPos target machine position
 * @param moduleSlot target module-grid slot
 * @param settingId module-declared setting identity
 * @param value encoded setting value payload
 */
public record ServerboundSetModuleSettingPacket(
        BlockPos blockPos, int moduleSlot, ResourceLocation settingId, CompoundTag value) implements CustomPacketPayload {
    public static final Type<ServerboundSetModuleSettingPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "set_module_setting"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetModuleSettingPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundSetModuleSettingPacket::blockPos,
                    ByteBufCodecs.VAR_INT, ServerboundSetModuleSettingPacket::moduleSlot,
                    ResourceLocation.STREAM_CODEC, ServerboundSetModuleSettingPacket::settingId,
                    ByteBufCodecs.COMPOUND_TAG, ServerboundSetModuleSettingPacket::value,
                    ServerboundSetModuleSettingPacket::new);

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<ServerboundSetModuleSettingPacket> type() {
        return TYPE;
    }

    /**
     * Enqueues the setting update on the server thread.
     *
     * @param packet received update payload
     * @param context NeoForge payload handling context
     */
    public static void handle(ServerboundSetModuleSettingPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                ModulePacketHandler.applySettingUpdate(player, packet.blockPos(), packet.moduleSlot(),
                        packet.settingId(), packet.value());
            }
        });
    }
}