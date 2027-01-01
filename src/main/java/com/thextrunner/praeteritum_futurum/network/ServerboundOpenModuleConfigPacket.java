package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IConfigurableModule;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.screen.GenericModuleConfigMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Packet sent when the player opens a module's configuration screen.
 * <p>
 * Flow: Player right-clicks a module in the machine menu → client sends this packet
 * → server checks if the module implements IConfigurableModule and opens the appropriate screen.
 * <p>
 * This is the generic entry point for all module config screens — the module itself
 * decides what screen to open via its IConfigurableModule.openConfiguration() method.
 *
 * @param slotIndex module-grid slot containing the requested module
 * @param blockPos position of the Machine Framework
 */
public record ServerboundOpenModuleConfigPacket(int slotIndex, BlockPos blockPos) implements CustomPacketPayload {
    public static final Type<ServerboundOpenModuleConfigPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "open_module_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundOpenModuleConfigPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            ServerboundOpenModuleConfigPacket::slotIndex,
            BlockPos.STREAM_CODEC,
            ServerboundOpenModuleConfigPacket::blockPos,
            ServerboundOpenModuleConfigPacket::new
    );

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Validates the requested module and opens its configuration on the server.
     *
     * @param packet request identifying the module to configure
     * @param context server payload context
     */
    public static void handle(ServerboundOpenModuleConfigPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                if (!ModulePacketHandler.isWithinMachineInteractionRange(serverPlayer, packet.blockPos())) {
                    PraeteritumFuturumMod.LOGGER.warn("Player {} tried to open module config from too far away at {}", serverPlayer.getName().getString(), packet.blockPos());
                    return;
                }
                if (serverPlayer.level().getBlockEntity(packet.blockPos()) instanceof MachineFrameworkBlockEntity be) {
                    if (packet.slotIndex() < 0 || packet.slotIndex() >= be.getModuleHandler().getSlots()) return;
                    if (serverPlayer.containerMenu instanceof GenericModuleConfigMenu menu
                            && menu.matchesModule(packet.blockPos(), packet.slotIndex())) {
                        return;
                    }
                    ItemStack moduleStack = be.getModuleHandler().getStackInSlot(packet.slotIndex);
                    if (moduleStack.getItem() instanceof IConfigurableModule configurable) {
                        configurable.openConfiguration(serverPlayer, moduleStack, packet.slotIndex, packet.blockPos());
                    }
                }
            }
        });
    }
}