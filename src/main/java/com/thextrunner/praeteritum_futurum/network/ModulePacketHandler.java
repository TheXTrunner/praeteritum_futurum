package com.thextrunner.praeteritum_futurum.network;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingMenu;
import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingProvider;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSettingContext;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Shared handler utility for serverbound packets that modify module stack NBT.
 * <p>
 * Most module config packets follow the same pattern:
 * <ol>
 *   <li>Validate the player is within reach distance and may configure the private machine</li>
 *   <li>Find the Machine Framework block entity at the target position</li>
 *   <li>Get the module stack from the specified slot</li>
 *   <li>Optionally check the module item type</li>
 *   <li>Modify the stack's CustomData (NBT)</li>
 *   <li>Write the modified stack back to the moduleHandler</li>
 *   <li>Mark the block entity as changed for persistence</li>
 * </ol>
 * <p>
 * This utility encapsulates steps 1-3 and 6-7, leaving steps 4-5 (type check and
 * modification) to the caller. Each packet's {@code handle()} method becomes a single
 * call to this utility instead of 15+ lines of boilerplate.
 */
public final class ModulePacketHandler {
    private static final double MAX_MACHINE_INTERACTION_DISTANCE_SQR = 64.0;

    /**
     * Builds a module setting update from the validated installed stack.
     * Returning {@code null} rejects the update without invoking a setting writer.
     */
    @FunctionalInterface
    public interface SettingUpdateFactory {
        /** Creates the encoded update for the installed module.
         *
         * @param moduleStack validated installed module stack
         * @param registries registry access used to encode the setting value
         * @return encoded setting update, or {@code null} to reject the request
         */
        @Nullable SettingUpdate create(ItemStack moduleStack, HolderLookup.Provider registries);
    }

    /** Encoded module setting update prepared by a {@link SettingUpdateFactory}.
     *
     * @param settingId stable ID of the setting to update
     * @param value encoded value supplied to the setting writer
     */
    public record SettingUpdate(ResourceLocation settingId, CompoundTag value) {
    }

    /** Prevents construction of this static packet-validation utility. */
    private ModulePacketHandler() {
        // Utility class, no instantiation
    }

    /**
     * Checks whether a player is within the Machine Framework's existing interaction range.
     * The range is measured from the center of the target block and includes the exact boundary.
     *
     * @param player player sending the request
     * @param blockPos target Machine Framework position
     * @return whether the player is within eight blocks of the target block center
     */
    public static boolean isWithinMachineInteractionRange(Player player, BlockPos blockPos) {
        return player.distanceToSqr(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5)
                <= MAX_MACHINE_INTERACTION_DISTANCE_SQR;
    }

    /**
     * Finds the nearby Machine Framework menu targeting the requested block.
     * This checks menu ownership and the existing eight-block interaction range only; callers must
     * still validate edit permissions and any module- or action-specific requirements.
     *
     * @param player player sending the request
     * @param blockPos requested Machine Framework block position
     * @return the matching active menu, or {@code null} if the player is too far away or has another menu open
     */
    @Nullable
    public static MachineInfoMenu getOpenMachineMenu(Player player, BlockPos blockPos) {
        if (!isWithinMachineInteractionRange(player, blockPos)) {
            return null;
        }
        if (player.containerMenu instanceof MachineInfoMenu menu && menu.getBlockPos().equals(blockPos)) {
            return menu;
        }
        return null;
    }

    /** The matching open machine menu and its current world block entity.
     *
     * @param menu active menu for the target machine
     * @param blockEntity live block entity backing that menu
     */
    public record MachineMenuContext(MachineInfoMenu menu, MachineFrameworkBlockEntity blockEntity) {
    }

    /**
     * Resolves the nearby menu and current machine block entity for an inline module packet.
     * This intentionally does not apply edit permission or packet-specific validation.
     *
     * @param player player sending the request
     * @param blockPos requested Machine Framework block position
     * @return the matching menu and live block entity, or {@code null} if either is unavailable
     */
    @Nullable
    public static MachineMenuContext getOpenMachineMenuContext(Player player, BlockPos blockPos) {
        MachineInfoMenu menu = getOpenMachineMenu(player, blockPos);
        return menu == null ? null : resolveMachineMenuContext(player, menu);
    }

    /** Resolves the live block entity for a menu already validated by {@link #getOpenMachineMenu}. */
    @Nullable
    static MachineMenuContext resolveMachineMenuContext(Player player, MachineInfoMenu menu) {
        if (player.containerMenu != menu) {
            return null;
        }
        if (player.level().getBlockEntity(menu.getBlockPos()) instanceof MachineFrameworkBlockEntity blockEntity) {
            return new MachineMenuContext(menu, blockEntity);
        }
        return null;
    }

    /**
     * Handles a serverbound packet that modifies a module stack's NBT.
     * <p>
     * Validates the player's distance and configuration permission, finds the block entity,
     * retrieves the module stack, runs the provided modifier, writes the stack back, and marks the block entity dirty.
     *
     * @param player the server player sending the packet
     * @param blockPos the position of the Machine Framework block
     * @param slotIndex the module slot index
     * @param stackModifier the action to perform on the module stack (e.g., toggle a flag, set a value)
     * @param actionName short description for the warning log if the player is too far
     */
    public static void handleAtBlock(ServerPlayer player, BlockPos blockPos, int slotIndex,
                                     Consumer<ItemStack> stackModifier, String actionName) {
        if (!isWithinMachineInteractionRange(player, blockPos)) {
            PraeteritumFuturumMod.LOGGER.warn("Player {} tried to {} from too far away at {}",
                    player.getName().getString(), actionName, blockPos);
            return;
        }
        if (player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity) {
            if (!blockEntity.canEditConfiguration(player)) return;
            if (slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()) return;
            ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
            stackModifier.accept(stack);
            blockEntity.getModuleHandler().setStackInSlot(slotIndex, stack);
            blockEntity.setChanged();
        }
    }

    /**
     * Handles a serverbound packet that modifies a module stack's NBT, with a type check.
     * <p>
     * Same as {@link #handleAtBlock} but additionally checks that the module stack's item
     * matches the provided predicate before running the modifier.
     *
     * @param player the server player sending the packet
     * @param blockPos the position of the Machine Framework block
     * @param slotIndex the module slot index
     * @param typeCheck predicate to validate the module item type (e.g., {@code BaseModuleItem.class::isInstance})
     * @param stackModifier the action to perform on the module stack
     * @param actionName short description for the warning log if the player is too far
     */
    public static void handleAtBlock(ServerPlayer player, BlockPos blockPos, int slotIndex,
                                     Predicate<Item> typeCheck,
                                     Consumer<ItemStack> stackModifier, String actionName) {
        handleAtBlock(player, blockPos, slotIndex, typeCheck,
                (blockEntity, stack) -> stackModifier.accept(stack), actionName);
    }

    /**
     * Handles a serverbound module mutation and passes the validated machine block entity to the modifier.
     * <p>
     * This is useful when the mutation needs machine context; the callback receives the same block entity
     * whose permissions, slot bounds, and module stack were validated here.
     *
     * @param player the server player sending the packet
     * @param blockPos the position of the Machine Framework block
     * @param slotIndex the module slot index
     * @param typeCheck predicate to validate the module item type
     * @param stackModifier mutation using the validated machine and module stack
     * @param actionName short description for the warning log if the player is too far
     */
    public static void handleAtBlock(ServerPlayer player, BlockPos blockPos, int slotIndex,
                                     Predicate<Item> typeCheck,
                                     BiConsumer<MachineFrameworkBlockEntity, ItemStack> stackModifier,
                                     String actionName) {
        handleAtBlock(player, blockPos, slotIndex, typeCheck, blockEntity -> true, stackModifier, actionName);
    }

    /**
     * Handles a serverbound module mutation with an additional machine-level validation rule.
     * <p>
     * On success, returns the validated machine after the updated module stack has been stored.
     * This lets callers perform follow-up work against the same machine without another lookup.
     *
     * @param player the server player sending the packet
     * @param blockPos the position of the Machine Framework block
     * @param slotIndex the module slot index
     * @param typeCheck predicate to validate the module item type
     * @param machineCheck additional machine validation, such as confirming an active config viewer
     * @param stackModifier mutation using the validated machine and module stack
     * @param actionName short description for the warning log if the player is too far
     * @return the validated machine after a successful mutation, or {@code null} if validation fails
     */
    @Nullable
    public static MachineFrameworkBlockEntity handleAtBlock(
            ServerPlayer player, BlockPos blockPos, int slotIndex, Predicate<Item> typeCheck,
            Predicate<MachineFrameworkBlockEntity> machineCheck,
            BiConsumer<MachineFrameworkBlockEntity, ItemStack> stackModifier, String actionName) {
        if (!isWithinMachineInteractionRange(player, blockPos)) {
            PraeteritumFuturumMod.LOGGER.warn("Player {} tried to {} from too far away at {}",
                    player.getName().getString(), actionName, blockPos);
            return null;
        }
        if (player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity) {
            if (!blockEntity.canEditConfiguration(player)) return null;
            if (slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()) return null;
            if (!machineCheck.test(blockEntity)) return null;
            ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
            if (!stack.isEmpty() && typeCheck.test(stack.getItem())) {
                stackModifier.accept(blockEntity, stack);
                blockEntity.getModuleHandler().setStackInSlot(slotIndex, stack);
                blockEntity.setChanged();
                return blockEntity;
            }
        }
        return null;
    }

    /**
     * Resolves and applies a module-declared setting from a serverbound update.
     * The active menu must implement {@link IModuleSettingMenu} and authorize this exact
     * machine, slot, and item. This method also checks reach, machine edit permission,
     * setting identity, payload decoding, and module-specific validation. Rejected updates
     * are ignored without invoking the setting writer; successful updates are persisted and
     * synchronized through the machine block entity.
     *
     * @param player player requesting the update
     * @param blockPos target machine position
     * @param slotIndex target module-grid slot
     * @param settingId module-declared setting identity
     * @param value encoded setting value payload
     */
    public static void applySettingUpdate(
            Player player, BlockPos blockPos, int slotIndex, ResourceLocation settingId, CompoundTag value) {
        applySettingUpdate(player, blockPos, slotIndex,
                (moduleStack, registries) -> new SettingUpdate(settingId, value));
    }

    /**
     * Resolves and applies a module-declared setting after the common machine, permission, and active-menu checks.
     * The factory receives the validated installed stack, avoiding a separate untrusted world lookup in legacy
     * setting packets that derive their setting from the module type.
     *
     * @param player player requesting the update
     * @param blockPos target machine position
     * @param slotIndex target module-grid slot
     * @param updateFactory creates the setting identity and encoded value from the authorized module stack
     */
    public static void applySettingUpdate(
            Player player, BlockPos blockPos, int slotIndex, SettingUpdateFactory updateFactory) {
        if (!isWithinMachineInteractionRange(player, blockPos)) {
            PraeteritumFuturumMod.LOGGER.warn("Player {} tried to update module setting from too far away at {}",
                    player.getName().getString(), blockPos);
            return;
        }
        if (!(player.level().getBlockEntity(blockPos) instanceof MachineFrameworkBlockEntity blockEntity)
                || !blockEntity.canEditConfiguration(player)
                || slotIndex < 0 || slotIndex >= blockEntity.getModuleHandler().getSlots()) {
            return;
        }

        ItemStack stack = blockEntity.getModuleHandler().getStackInSlot(slotIndex);
        if (stack.isEmpty() || !(stack.getItem() instanceof IModuleSettingProvider provider)
                || !ownsSettingMenu(player, blockPos, slotIndex, stack.getItem())) {
            return;
        }

        SettingUpdate update;
        try {
            update = updateFactory.create(stack, player.registryAccess());
        } catch (RuntimeException exception) {
            PraeteritumFuturumMod.LOGGER.warn("Failed to prepare module setting update at {}", blockPos, exception);
            return;
        }
        if (update == null) return;

        ModuleSetting<?> setting = provider.getModuleSetting(update.settingId());
        if (setting == null) {
            return;
        }

        boolean applied;
        try {
            applied = setting.applyEncodedValue(stack, update.value(),
                    new ModuleSettingContext(player, blockPos, slotIndex, player.registryAccess()));
        } catch (RuntimeException exception) {
            PraeteritumFuturumMod.LOGGER.warn("Failed to apply module setting {} at {}", update.settingId(), blockPos, exception);
            return;
        }
        if (!applied) {
            return;
        }

        blockEntity.getModuleHandler().setStackInSlot(slotIndex, stack);
        blockEntity.markModuleSlotChanged(slotIndex);
        player.level().sendBlockUpdated(blockPos, blockEntity.getBlockState(), blockEntity.getBlockState(), 3);
        player.containerMenu.broadcastChanges();
    }

    /** Checks whether the active menu authorizes setting updates for this exact installed module.
     *
     * @param player player whose active menu is checked
     * @param blockPos target machine position
     * @param slotIndex target module-grid slot
     * @param moduleItem item currently installed in that slot
     * @return whether the menu matches the requested machine, slot, and module item
     */
    private static boolean ownsSettingMenu(Player player, BlockPos blockPos, int slotIndex, Item moduleItem) {
        return player.containerMenu instanceof IModuleSettingMenu menu
                && menu.matchesModuleSettingTarget(blockPos, slotIndex, moduleItem);
    }
}
