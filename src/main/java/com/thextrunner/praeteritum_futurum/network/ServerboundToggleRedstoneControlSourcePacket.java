package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** Toggles an adjacent IO or Redstone Module as an independent control input.
 *
 * @param slotIndex module-grid slot containing the controlled module
 * @param direction neighboring grid direction whose signal selection changes
 * @param blockPos position of the Machine Framework
 */
public record ServerboundToggleRedstoneControlSourcePacket(
        int slotIndex, GridDirection direction, BlockPos blockPos) implements CustomPacketPayload {
    public static final Type<ServerboundToggleRedstoneControlSourcePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "toggle_redstone_control_source")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundToggleRedstoneControlSourcePacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.INT,
                    ServerboundToggleRedstoneControlSourcePacket::slotIndex,
                    ByteBufCodecs.INT.map(
                            id -> GridDirection.VALUES[Math.floorMod(id, GridDirection.VALUES.length)],
                            GridDirection::ordinal
                    ),
                    ServerboundToggleRedstoneControlSourcePacket::direction,
                    BlockPos.STREAM_CODEC,
                    ServerboundToggleRedstoneControlSourcePacket::blockPos,
                    ServerboundToggleRedstoneControlSourcePacket::new
            );

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<ServerboundToggleRedstoneControlSourcePacket> type() {
        return TYPE;
    }

    /** Toggles whether the selected adjacent module contributes to redstone control.
     *
     * @param packet control-source selection request
     * @param context server payload context
     */
    public static void handle(ServerboundToggleRedstoneControlSourcePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            ModulePacketHandler.handleAtBlock(player, packet.blockPos(), packet.slotIndex(),
                    item -> item instanceof BaseModuleItem module && module.supportsRedstoneControlSourceSelection(),
                    (blockEntity, stack) -> {
                        ((BaseModuleItem) stack.getItem()).toggleRedstoneControlSource(stack, blockEntity,
                                packet.slotIndex(), packet.direction());
                    },
                    "toggle redstone control source");
        });
    }
}