package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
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
 * Synchronizes which inline module is the current target for server-authorized setting updates.
 * A module slot of {@code -1} clears the target when the settings overlay closes.
 *
 * @param blockPos position of the Machine Framework block
 * @param moduleSlot target module-grid index, or {@code -1} to clear the target
 */
public record ServerboundSetModuleSettingTargetPacket(BlockPos blockPos, int moduleSlot)
        implements CustomPacketPayload {
    /** Network payload type for active module-setting target updates. */
    public static final Type<ServerboundSetModuleSettingTargetPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "set_module_setting_target"));

    /** Codec for encoding and decoding active setting-target updates. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetModuleSettingTargetPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundSetModuleSettingTargetPacket::blockPos,
                    ByteBufCodecs.VAR_INT, ServerboundSetModuleSettingTargetPacket::moduleSlot,
                    ServerboundSetModuleSettingTargetPacket::new);

    /**
     * Returns this payload's registered type.
     *
     * @return the module-setting target payload type
     */
    @Override
    public @NotNull Type<ServerboundSetModuleSettingTargetPacket> type() {
        return TYPE;
    }

    /**
     * Validates and updates the active setting target on the server thread.
     *
     * @param packet decoded setting-target request
     * @param context network context providing the requesting player and server executor
     */
    public static void handle(ServerboundSetModuleSettingTargetPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            MachineInfoMenu menu = ModulePacketHandler.getOpenMachineMenu(player, packet.blockPos());
            if (menu == null) return;
            if (packet.moduleSlot() == -1) {
                menu.setActiveModuleSettingTarget(-1);
                return;
            }
            ModulePacketHandler.MachineMenuContext machineContext =
                    ModulePacketHandler.resolveMachineMenuContext(player, menu);
            if (machineContext == null || !machineContext.blockEntity().canEditConfiguration(player)
                    || packet.moduleSlot() < 0
                    || packet.moduleSlot() >= machineContext.blockEntity().getGridSize()) {
                return;
            }
            ItemStack stack = machineContext.blockEntity().getModuleHandler().getStackInSlot(packet.moduleSlot());
            if (stack.isEmpty()) return;
            menu.setActiveModuleSettingTarget(packet.moduleSlot());
        });
    }
}