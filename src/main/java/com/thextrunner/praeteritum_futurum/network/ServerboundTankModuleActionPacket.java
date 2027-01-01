package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ExperienceSiphonItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/** Serverbound request to perform a validated manual Tank transfer or XP operation.
 *
 * @param blockPos machine block position
 * @param moduleSlot Tank Module grid slot
 * @param actionId serialized {@link Action} identifier
 */
public record ServerboundTankModuleActionPacket(BlockPos blockPos, int moduleSlot, int actionId)
        implements CustomPacketPayload {
    public static final Type<ServerboundTankModuleActionPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "tank_module_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundTankModuleActionPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundTankModuleActionPacket::blockPos,
                    ByteBufCodecs.VAR_INT, ServerboundTankModuleActionPacket::moduleSlot,
                    ByteBufCodecs.VAR_INT, ServerboundTankModuleActionPacket::actionId,
                    ServerboundTankModuleActionPacket::new);

    /** Manual action identifiers accepted by the Tank configuration center control. */
    public enum Action {
        /** Transfers one compatible container. */
        TRANSFER(0),
        /** Discards the connected Tank bank while the cursor is empty. */
        DISCARD(1),
        /** Transfers as many compatible containers as possible. */
        BATCH_TRANSFER(2),
        /** Deposits player XP using the Experience Siphon. */
        DEPOSIT_EXPERIENCE(3),
        /** Withdraws player XP using the Experience Siphon. */
        WITHDRAW_EXPERIENCE(4),
        /** Deposits as much player XP as the connected Tank bank can accept. */
        BATCH_DEPOSIT_EXPERIENCE(5),
        /** Withdraws as much XP as the player can receive from the connected Tank bank. */
        BATCH_WITHDRAW_EXPERIENCE(6);

        private final int id;

        /** Associates an action with its serialized packet ID.
         *
         * @param id stable action ID sent by the client
         */
        Action(int id) {
            this.id = id;
        }

        /** Returns the stable serialized action ID.
         *
         * @return action ID
         */
        public int id() {
            return id;
        }

        /** Resolves a serialized action ID.
         *
         * @param id received action ID
         * @return matching action, or {@code null} when the ID is unknown
         */
        public static Action fromId(int id) {
            for (Action action : values()) {
                if (action.id == id) return action;
            }
            return null;
        }
    }

    /** Maps a center-control mouse click and carried item to a Tank action.
     *
     * @param button mouse button number
     * @param shiftHeld whether Shift is held
     * @param carried cursor stack
     * @return selected action, or {@code null} when the click has no supported action
     */
    public static Action getCenterButtonAction(int button, boolean shiftHeld, ItemStack carried) {
        if (carried.isEmpty()) {
            return button == 1 && shiftHeld ? Action.DISCARD : null;
        }
        if (button != 0 && button != 1) return null;
        if (carried.is(ModItems.EXPERIENCE_SIPHON.get())) {
            if (button == 0) return shiftHeld ? Action.BATCH_DEPOSIT_EXPERIENCE : Action.DEPOSIT_EXPERIENCE;
            return shiftHeld ? Action.BATCH_WITHDRAW_EXPERIENCE : Action.WITHDRAW_EXPERIENCE;
        }
        return shiftHeld ? Action.BATCH_TRANSFER : Action.TRANSFER;
    }

    /** Returns the registered payload discriminator for this packet. */
    @Override
    public @NotNull Type<ServerboundTankModuleActionPacket> type() {
        return TYPE;
    }

    /** Resolves the sender's open Machine Info menu and applies a validated Tank action.
     *
     * @param packet requested Tank action and target
     * @param context network context providing the sender and server work queue
     */
    public static void handle(ServerboundTankModuleActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ModulePacketHandler.MachineMenuContext machineContext =
                    ModulePacketHandler.getOpenMachineMenuContext(player, packet.blockPos());
            Action action = Action.fromId(packet.actionId());
            if (machineContext == null || action == null) return;
            if (executeAction(player, machineContext.menu(), machineContext.blockEntity(), packet.moduleSlot(), action)) {
                machineContext.menu().broadcastChanges();
            }
        });
    }

    /** Applies a Tank action after checking menu target, edit permission, slot, and carried item.
     *
     * @param player player requesting the operation
     * @param menu open Machine Info menu
     * @param blockEntity machine containing the Tank Module
     * @param moduleSlot Tank Module grid slot
     * @param action requested manual action
     * @return whether the action completed and menu state should be synchronized
     */
    public static boolean executeAction(Player player, MachineInfoMenu menu,
                                        MachineFrameworkBlockEntity blockEntity, int moduleSlot, Action action) {
        if (menu.getBlockEntity() != blockEntity || menu.getActiveModuleSettingTarget() != moduleSlot
                || !blockEntity.canEditConfiguration(player) || moduleSlot < 0
                || moduleSlot >= blockEntity.getGridSize()) {
            return false;
        }

        ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(moduleSlot);
        if (!(moduleStack.getItem() instanceof TankModuleItem tankModule)) return false;

        if (action == Action.DISCARD) {
            return menu.getCarried().isEmpty() && tankModule.discardStoredFluid(blockEntity, moduleSlot);
        }

        ItemStack carried = menu.getCarried();
        if (isExperienceAction(action)) {
            if (!carried.is(ModItems.EXPERIENCE_SIPHON.get())) return false;
            boolean deposit = action == Action.DEPOSIT_EXPERIENCE || action == Action.BATCH_DEPOSIT_EXPERIENCE;
            boolean batch = action == Action.BATCH_DEPOSIT_EXPERIENCE || action == Action.BATCH_WITHDRAW_EXPERIENCE;
            return ModItems.EXPERIENCE_SIPHON.get().transferExperience(
                    player, blockEntity, moduleSlot, deposit, batch);
        }
        if (carried.isEmpty()) return false;
        if (carried.is(ModItems.EXPERIENCE_SIPHON.get())) return false;
        if (action == Action.BATCH_TRANSFER) {
            List<TankModuleItem.ManualContainerResult> results =
                    tankModule.transferManualContainers(blockEntity, moduleSlot, carried);
            if (results.isEmpty()) return false;

            int transferred = results.size();
            menu.setCarried(transferred >= carried.getCount()
                    ? ItemStack.EMPTY : carried.copyWithCount(carried.getCount() - transferred));
            giveBatchOutputs(player, results);
            return true;
        }

        var result = tankModule.transferManualContainer(blockEntity, moduleSlot, carried);
        if (result.isEmpty()) return false;
        ItemStack returnedContainer = result.get().returnedContainer();

        if (carried.getCount() == 1) {
            menu.setCarried(returnedContainer);
        } else {
            ItemStack remaining = carried.copy();
            remaining.shrink(1);
            menu.setCarried(remaining);
            if (!returnedContainer.isEmpty()) {
                ItemStack overflow = returnedContainer.copy();
                player.getInventory().add(overflow);
                if (!overflow.isEmpty()) player.drop(overflow, false);
            }
        }
        return true;
    }

    /** Checks whether the action transfers player experience rather than item containers.
     *
     * @param action action to inspect
     * @return whether the action is an XP deposit or withdrawal
     */
    private static boolean isExperienceAction(Action action) {
        return action == Action.DEPOSIT_EXPERIENCE || action == Action.WITHDRAW_EXPERIENCE
                || action == Action.BATCH_DEPOSIT_EXPERIENCE || action == Action.BATCH_WITHDRAW_EXPERIENCE;
    }

    /** Merges returned containers into player inventory and drops any remainder.
     *
     * @param player player receiving container outputs
     * @param results completed batch transfer results
     */
    private static void giveBatchOutputs(Player player, List<TankModuleItem.ManualContainerResult> results) {
        List<ItemStack> outputStacks = new ArrayList<>();
        for (TankModuleItem.ManualContainerResult transfer : results) {
            ItemStack result = transfer.returnedContainer();
            if (result.isEmpty()) continue;
            ItemStack remaining = result.copy();
            for (ItemStack output : outputStacks) {
                if (!ItemStack.isSameItemSameComponents(output, remaining)) continue;
                int moved = Math.min(remaining.getCount(), output.getMaxStackSize() - output.getCount());
                if (moved <= 0) continue;
                output.grow(moved);
                remaining.shrink(moved);
                if (remaining.isEmpty()) break;
            }
            while (!remaining.isEmpty()) {
                int moved = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                outputStacks.add(remaining.copyWithCount(moved));
                remaining.shrink(moved);
            }
        }

        for (ItemStack output : outputStacks) {
            player.getInventory().add(output);
            if (!output.isEmpty()) player.drop(output, false);
        }
    }

}