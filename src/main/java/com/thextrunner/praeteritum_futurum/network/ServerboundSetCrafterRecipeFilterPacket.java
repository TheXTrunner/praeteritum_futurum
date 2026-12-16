package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.item.custom.CrafterModuleItem;
import com.thextrunner.praeteritum_futurum.screen.CrafterModulePanel;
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
 * Updates one ghost ingredient filter on a Crafter Module's active Recipe panel.
 * The server derives the filter item from the player's carried stack and validates the machine,
 * module slot, panel state, and cell before applying the change.
 *
 * @param blockPos position of the Machine Framework block
 * @param moduleSlot index of the Crafter Module in the machine grid
 * @param cell zero-based recipe-grid cell to update
 * @param clear whether to clear the filter instead of using the carried item
 */
public record ServerboundSetCrafterRecipeFilterPacket(BlockPos blockPos, int moduleSlot, int cell, boolean clear)
        implements CustomPacketPayload {
    /** Network payload type for Crafter recipe-filter updates. */
    public static final Type<ServerboundSetCrafterRecipeFilterPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "set_crafter_recipe_filter"));

    /** Codec for encoding and decoding recipe-filter update payloads. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetCrafterRecipeFilterPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundSetCrafterRecipeFilterPacket::blockPos,
                    ByteBufCodecs.VAR_INT, ServerboundSetCrafterRecipeFilterPacket::moduleSlot,
                    ByteBufCodecs.VAR_INT, ServerboundSetCrafterRecipeFilterPacket::cell,
                    ByteBufCodecs.BOOL, ServerboundSetCrafterRecipeFilterPacket::clear,
                    ServerboundSetCrafterRecipeFilterPacket::new);

    /**
     * Returns this payload's registered type.
     *
     * @return the Crafter recipe-filter payload type
     */
    @Override
    public @NotNull Type<ServerboundSetCrafterRecipeFilterPacket> type() {
        return TYPE;
    }

    /**
     * Validates and applies this request on the server thread.
     *
     * @param packet decoded recipe-filter update request
     * @param context network context providing the requesting player and server executor
     */
    public static void handle(ServerboundSetCrafterRecipeFilterPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ModulePacketHandler.MachineMenuContext machineContext =
                    ModulePacketHandler.getOpenMachineMenuContext(player, packet.blockPos());
            if (machineContext == null || packet.cell() < 0 || packet.cell() >= CrafterModuleItem.GRID_SIZE) {
                return;
            }

            MachineInfoMenu menu = machineContext.menu();
            boolean correctMenu = menu.getActiveModulePanelSlot() == packet.moduleSlot()
                    && menu.getActiveModulePanelState() == CrafterModulePanel.RECIPE_STATE;
            if (!correctMenu) return;

            var blockEntity = machineContext.blockEntity();
            if (!blockEntity.canEditConfiguration(player)
                    || packet.moduleSlot() < 0 || packet.moduleSlot() >= blockEntity.getModuleHandler().getSlots()) {
                return;
            }

            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(packet.moduleSlot());
            if (!(moduleStack.getItem() instanceof CrafterModuleItem)) return;
            ItemStack filter = packet.clear() || player.containerMenu.getCarried().isEmpty()
                    ? ItemStack.EMPTY
                    : player.containerMenu.getCarried().copyWithCount(1);
            CrafterModuleItem.setRecipeFilter(moduleStack, packet.cell(), filter, player.registryAccess());
            blockEntity.markModuleSlotChanged(packet.moduleSlot());
            player.level().sendBlockUpdated(packet.blockPos(), blockEntity.getBlockState(), blockEntity.getBlockState(), 3);
            player.containerMenu.broadcastChanges();
        });
    }
}