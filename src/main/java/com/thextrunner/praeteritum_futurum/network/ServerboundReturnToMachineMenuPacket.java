package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Packet sent when the player closes a module config screen and returns to the main machine menu.
 * <p>
 * Flow: Player clicks the back button in a module config screen → client sends this packet
 * → server re-opens the MachineInfoMenu for the machine at the given position.
 * <p>
 * This ensures the player returns to the correct machine even if they moved while
 * the module config screen was open.
 *
 * @param blockPos position of the Machine Framework menu to reopen
 */
public record ServerboundReturnToMachineMenuPacket(BlockPos blockPos) implements CustomPacketPayload {
    public static final Type<ServerboundReturnToMachineMenuPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "return_to_machine")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundReturnToMachineMenuPacket> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, ServerboundReturnToMachineMenuPacket::blockPos,
                    ServerboundReturnToMachineMenuPacket::new);

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<ServerboundReturnToMachineMenuPacket> type() {
        return TYPE;
    }

    /** Reopens the matching machine menu when the player remains in interaction range.
     *
     * @param packet return request with the target machine position
     * @param context server payload context
     */
    public static void handle(ServerboundReturnToMachineMenuPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            if (!ModulePacketHandler.isWithinMachineInteractionRange(player, packet.blockPos())) {
                PraeteritumFuturumMod.LOGGER.warn("Player {} tried to return to machine menu from too far away at {}", player.getName().getString(), packet.blockPos());
                return;
            }
            BlockEntity blockEntity = player.level().getBlockEntity(packet.blockPos());
            if (blockEntity instanceof MachineFrameworkBlockEntity frameworkEntity) {
                player.openMenu(new net.minecraft.world.MenuProvider() {
                    /** Returns the machine's display name for the reopened menu. */
                    @Override
                    public @NotNull net.minecraft.network.chat.Component getDisplayName() {
                        return frameworkEntity.getDisplayName();
                    }

                    /** Creates the machine information menu for the returning player. */
                    @Override
                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int containerId, net.minecraft.world.entity.player.@NotNull Inventory playerInventory, net.minecraft.world.entity.player.@NotNull Player player) {
                        return frameworkEntity.createInfoMenu(containerId, playerInventory, player);
                    }
                }, buf -> {
                    buf.writeBlockPos(packet.blockPos());
                    buf.writeVarInt(-1);
                });
            }
        });
    }
}