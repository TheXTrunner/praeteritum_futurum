package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.api.module.IModuleSettingMenu;
import com.thextrunner.praeteritum_futurum.api.module.ITextInputModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Simple container menu for modules that use text input configuration.
 * <p>
 * This menu holds only the module stack and block position — it has no inventory
 * slots. The corresponding {@link TextInputModuleScreen} provides the text input UI.
 * <p>
 * Third-party modders can use this menu type for any module implementing
 * {@link ITextInputModule}.
 */
public class TextInputModuleMenu extends BaseMachineContainerMenu implements IModuleSettingMenu {
    private final ItemStack moduleStack;
    private final int slotIndexInMachine;

    /** Creates the menu from the module stack, slot, and machine position sent by the server.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param extraData serialized module target data
     */
    public TextInputModuleMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, ItemStack.STREAM_CODEC.decode(extraData), extraData.readInt(), extraData.readBlockPos());
    }

    /** Creates the text-input menu for a specific installed module.
     *
     * @param containerId menu synchronization ID
     * @param playerInventory inventory belonging to the viewer
     * @param moduleStack configured module stack
     * @param slotIndexInMachine module grid slot
     * @param blockPos machine block position
     */
    public TextInputModuleMenu(int containerId, Inventory playerInventory, ItemStack moduleStack, int slotIndexInMachine, BlockPos blockPos) {
        super(ModMenuTypes.TEXT_INPUT_MODULE_MENU.get(), containerId, blockPos);
        this.moduleStack = moduleStack;
        this.slotIndexInMachine = slotIndexInMachine;
    }

    /** Rejects quick-move transfers because this configuration menu contains no item slots.
     *
     * @param player player requesting the transfer
     * @param index clicked menu slot index
     * @return empty stack because there are no transferable slots
     */
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        return ItemStack.EMPTY;
    }

    /** Returns the module stack targeted by this text-input menu.
     *
     * @return configured module stack
     */
    public ItemStack getModuleStack() {
        return moduleStack;
    }

    /** Returns the machine grid slot containing the configured module.
     *
     * @return module grid slot
     */
    public int getSlotIndexInMachine() {
        return slotIndexInMachine;
    }

    /** Checks whether a setting update targets this menu's machine, module slot, and item type.
     *
     * @param pos machine position supplied by the update
     * @param moduleSlot module grid slot supplied by the update
     * @param moduleItem module item expected by the update
     * @return whether the update identifies this menu's target
     */
    @Override
    public boolean matchesModuleSettingTarget(BlockPos pos, int moduleSlot, Item moduleItem) {
        return getBlockPos().equals(pos) && slotIndexInMachine == moduleSlot
                && moduleStack.getItem() == moduleItem;
    }

    /** Returns the module's text-input implementation.
     *
     * @return module text-input provider
     * @throws IllegalStateException if the configured item does not implement {@link ITextInputModule}
     */
    public ITextInputModule getTextInputModule() {
        if (moduleStack.getItem() instanceof ITextInputModule textModule) {
            return textModule;
        }
        throw new IllegalStateException("Module does not implement ITextInputModule");
    }
}
