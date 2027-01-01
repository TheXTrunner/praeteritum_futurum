package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.screen.BaseMachineContainerMenu;
import com.thextrunner.praeteritum_futurum.screen.MachineConfigMenu;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Packet sent when the player toggles the public/private lock on a Machine Framework.
 * <p>
 * Flow: Player clicks the lock button in either machine screen → client sends this packet
 * → server toggles the isPublic flag and updates every open machine screen.
 *
 * @param blockPos position of the Machine Framework whose access mode is toggled
 */
public record ServerboundToggleMachinePublicPacket(BlockPos blockPos) implements CustomPacketPayload {
    public static final Type<ServerboundToggleMachinePublicPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "toggle_machine_public")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundToggleMachinePublicPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            ServerboundToggleMachinePublicPacket::blockPos,
            ServerboundToggleMachinePublicPacket::new
    );

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<ServerboundToggleMachinePublicPacket> type() {
        return TYPE;
    }

    /**
     * Handles the packet on the server side, toggling the public/private state.
     * Validates that the player is within reach distance of the target block.
     *
     * @param packet access-mode toggle request
     * @param context server payload context
     */
    public static void handle(ServerboundToggleMachinePublicPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof BaseMachineContainerMenu menu)
                    || (!(menu instanceof MachineInfoMenu) && !(menu instanceof MachineConfigMenu))
                    || !menu.getBlockPos().equals(packet.blockPos())) {
                return;
            }
            if (!ModulePacketHandler.isWithinMachineInteractionRange(player, packet.blockPos())) {
                PraeteritumFuturumMod.LOGGER.warn("Player {} tried to toggle machine public from too far away at {}", player.getName().getString(), packet.blockPos());
                return;
            }
            if (player.level().getBlockEntity(packet.blockPos()) instanceof MachineFrameworkBlockEntity blockEntity) {
                if (blockEntity.canChangeAccess(player)) {
                    blockEntity.togglePublic();
                    if (player.level() instanceof ServerLevel serverLevel) {
                        for (ServerPlayer viewer : serverLevel.players()) {
                            if (viewer.containerMenu instanceof BaseMachineContainerMenu openMenu
                                    && (openMenu instanceof MachineInfoMenu || openMenu instanceof MachineConfigMenu)
                                    && openMenu.getBlockPos().equals(packet.blockPos())) {
                                openMenu.broadcastChanges();
                            }
                        }
                    }
                }
            }
        });
    }
}
