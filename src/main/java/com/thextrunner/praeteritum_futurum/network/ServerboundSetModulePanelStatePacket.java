package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanelRegistry;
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
 * Requests opening or closing a module-provided inline panel in the Machine Framework menu.
 * Opening is accepted only for an installed module with a registered panel and valid panel state;
 * closing deactivates the panel only when the requested module is currently active.
 *
 * @param blockPos position of the Machine Framework block
 * @param moduleSlot index of the panel-providing module in the machine grid
 * @param open whether to activate or close the panel
 * @param state panel-defined state to activate when opening
 */
public record ServerboundSetModulePanelStatePacket(BlockPos blockPos, int moduleSlot, boolean open, int state)
        implements CustomPacketPayload {
    /** Network payload type for module-panel state requests. */
    public static final Type<ServerboundSetModulePanelStatePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "set_module_panel_state"));

    /** Codec for encoding and decoding module-panel state requests. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetModulePanelStatePacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundSetModulePanelStatePacket::blockPos,
                    ByteBufCodecs.VAR_INT, ServerboundSetModulePanelStatePacket::moduleSlot,
                    ByteBufCodecs.BOOL, ServerboundSetModulePanelStatePacket::open,
                    ByteBufCodecs.VAR_INT, ServerboundSetModulePanelStatePacket::state,
                    ServerboundSetModulePanelStatePacket::new);

    /**
     * Returns this payload's registered type.
     *
     * @return the module-panel state payload type
     */
    @Override
    public @NotNull Type<ServerboundSetModulePanelStatePacket> type() {
        return TYPE;
    }

    /**
     * Validates and applies the panel state request on the server thread.
     *
     * @param packet decoded panel state request
     * @param context network context providing the requesting player and server executor
     */
    public static void handle(ServerboundSetModulePanelStatePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!packet.open()) {
                MachineInfoMenu menu = ModulePacketHandler.getOpenMachineMenu(player, packet.blockPos());
                if (menu == null) return;
                menu.setModulePanelState(packet.moduleSlot(), false, packet.state());
                return;
            }

            ModulePacketHandler.MachineMenuContext machineContext =
                    ModulePacketHandler.getOpenMachineMenuContext(player, packet.blockPos());
            if (machineContext == null
                    || packet.moduleSlot() < 0
                    || packet.moduleSlot() >= machineContext.blockEntity().getGridSize()) {
                return;
            }
            MachineInfoMenu menu = machineContext.menu();
            MachineFrameworkBlockEntity blockEntity = machineContext.blockEntity();
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(packet.moduleSlot());
            if (!(moduleStack.getItem() instanceof IModulePanelProvider provider)) {
                return;
            }
            ModulePanel panel = ModulePanelRegistry.get(provider.getModulePanel().getId());
            if (panel == null || !panel.isValidState(packet.state())) return;
            menu.setModulePanelState(packet.moduleSlot(), true, packet.state());
        });
    }
}