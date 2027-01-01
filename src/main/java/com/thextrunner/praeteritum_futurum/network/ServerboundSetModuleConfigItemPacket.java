package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.item.custom.GridModuleBase;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Packet sent when the player sets a config/filter item for a processing module.
 * <p>
 * Flow: Player places an item in the config slot of the module screen → client sends this packet
 * → server stores the item reference in the module's NBT data.
 * <p>
 * Used by processing modules (Smelting, Stonecutter) to remember which item to process,
 * and by filter modules to remember which item to allow/block.
 *
 * @param slotIndex module-grid slot containing the configurable module
 * @param targetItem item selected as its configuration target
 * @param blockPos position of the Machine Framework
 */
public record ServerboundSetModuleConfigItemPacket(int slotIndex, ItemStack targetItem, BlockPos blockPos) implements CustomPacketPayload {
    public static final Type<ServerboundSetModuleConfigItemPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "set_module_config_item"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetModuleConfigItemPacket> STREAM_CODEC = StreamCodec.composite(
            net.minecraft.network.codec.ByteBufCodecs.INT, ServerboundSetModuleConfigItemPacket::slotIndex,
            ItemStack.OPTIONAL_STREAM_CODEC, ServerboundSetModuleConfigItemPacket::targetItem,
            BlockPos.STREAM_CODEC, ServerboundSetModuleConfigItemPacket::blockPos,
            ServerboundSetModuleConfigItemPacket::new
    );

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Encodes the selected item as the module's validated setting update.
     *
     * @param packet configuration-item update request
     * @param context server payload context
     */
    public static void handle(ServerboundSetModuleConfigItemPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            ModulePacketHandler.applySettingUpdate(player, packet.blockPos(), packet.slotIndex(), (stack, registries) -> {
                if (stack.getItem() instanceof GridModuleBase gridModule) {
                    var setting = gridModule.getConfigItemSetting();
                    if (setting != null) {
                        return new ModulePacketHandler.SettingUpdate(
                                setting.id(), setting.encodeValue(packet.targetItem(), registries));
                    }
                }
                return null;
            });
        });
    }
}