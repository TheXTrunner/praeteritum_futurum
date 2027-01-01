package com.thextrunner.praeteritum_futurum.item.custom;

import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import com.thextrunner.praeteritum_futurum.client.tooltip.BlueprintTooltipHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Blueprint — a utility item that copies and pastes Machine Framework configurations.
 * <p>
 * Usage:
 * <ul>
 *   <li>Shift + Right-Click a configured machine to copy its module layout to the blueprint</li>
 *   <li>Right-Click an empty machine to paste the saved configuration</li>
 * </ul>
 * <p>
 * When pasting in Survival, the blueprint consumes clean modules and every redstone
 * component stored inside its Redstone Modules. Creative players pay no material cost.
 * The target machine must be empty and the player must have permission. A crafting table
 * recipe clears the blueprint's data.
 * <p>
 * Stores module types and their CustomData in its own NBT under "BlueprintLayout".
 * The normal tooltip shows compact counts; holding Shift lists only missing materials.
 */
public class BlueprintItem extends Item {
    private static final int MAX_MODULE_SLOT_COUNT = MachineGridLayout.ADVANCED_FRAMEWORK.slotCount();
    private static final String BLUEPRINT_LAYOUT_KEY = "BlueprintLayout";

    /** Materials required to install a blueprint, separated into clean modules and circuit parts.
     *
     * @param modules counts of required module items, which must be clean
     * @param components counts of embedded components consumed from module configurations
     */
    public record MaterialRequirements(Map<Item, Integer> modules, Map<Item, Integer> components) {}

    /**
     * Constructs the Blueprint item with the given properties.
     *
     * @param properties The item properties (typically stacksTo(1))
     */
    public BlueprintItem(Properties properties) {
        super(properties);
    }

    /**
     * Handles right-clicking a block with the blueprint.
     * Shift + Right-Click copies the machine's configuration.
     * Right-Click pastes the saved configuration to an empty machine.
     */
    @Override
    public @NotNull InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack blueprintStack = context.getItemInHand();

        if (player == null) return InteractionResult.PASS;

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MachineFrameworkBlockEntity machine)) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            boolean isSneaking = player.isShiftKeyDown();

            if (isSneaking) {
                copyMachineToBlueprint(machine, blueprintStack, player);
            } else {
                pasteBlueprintToMachine(machine, blueprintStack, player);
            }
        }

        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** Copies occupied module slots and blueprint-safe module data onto the item.
     *
     * @param machine configured machine to copy
     * @param blueprint blueprint stack receiving the layout
     * @param player player receiving the result message
     */
    private void copyMachineToBlueprint(MachineFrameworkBlockEntity machine, ItemStack blueprint, Player player) {
        ListTag slotList = new ListTag();
        int moduleCount = 0;

        for (int i = 0; i < machine.getGridSize(); i++) {
            ItemStack module = machine.getModuleHandler().getStackInSlot(i);
            if (!module.isEmpty()) {
                moduleCount++;
                CompoundTag slotTag = new CompoundTag();
                slotTag.putInt("Slot", i);
                slotTag.putString("Item", BuiltInRegistries.ITEM.getKey(module.getItem()).toString());

                CustomData customData = module.get(DataComponents.CUSTOM_DATA);
                if (customData != null && module.getItem() instanceof BaseModuleItem baseModule) {
                    CompoundTag cleanTag = baseModule.getBlueprintData(module);
                    if (cleanTag != null && !cleanTag.isEmpty()) {
                        slotTag.put("CustomData", cleanTag);
                    }
                }

                slotList.add(slotTag);
            }
        }

        if (moduleCount == 0) {
            player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.empty_machine")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        CustomData.update(DataComponents.CUSTOM_DATA, blueprint, tag -> tag.put(BLUEPRINT_LAYOUT_KEY, slotList));

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.8F, 1.2F);
        player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.copied", moduleCount)
                .withStyle(ChatFormatting.GREEN), true);
    }

    /** Validates permissions, target state, layout, and materials before installing a saved layout.
     *
     * @param machine empty target machine
     * @param blueprint blueprint stack containing the saved layout
     * @param player player applying the layout
     */
    private void pasteBlueprintToMachine(MachineFrameworkBlockEntity machine, ItemStack blueprint, Player player) {
        // Check ownership — only the owner (or ops) can paste blueprints on a private machine
        if (!machine.canModify(player)) {
            player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.machine_locked")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        CustomData customData = blueprint.get(DataComponents.CUSTOM_DATA);
        if (customData == null || !customData.copyTag().contains(BLUEPRINT_LAYOUT_KEY, Tag.TAG_LIST)) {
            player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.blank")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        boolean hasModulesInstalled = false;
        for (int i = 0; i < machine.getGridSize(); i++) {
            if (!machine.getModuleHandler().getStackInSlot(i).isEmpty()) {
                hasModulesInstalled = true;
                break;
            }
        }

        if (hasModulesInstalled) {
            player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.target_not_empty")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        ListTag slotList = customData.copyTag().getList(BLUEPRINT_LAYOUT_KEY, Tag.TAG_COMPOUND);
        if (slotList.isEmpty()) return;

        MaterialRequirements requirements = getMaterialRequirements(
                slotList, player.registryAccess(), machine.getGridSize());
        if (requirements == null) {
            player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.invalid")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        if (!player.isCreative()) {
            Map<Item, Integer> missing = getMissingMaterials(requirements,
                    countItemsInInventory(player), countCleanModulesInInventory(player));
            if (!missing.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.missing_materials")
                        .append(Component.literal(" ")).append(formatMaterials(missing))
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
        }

        if (!player.isCreative()) {
            consumeMaterials(player, requirements);
        }

        for (int i = 0; i < slotList.size(); i++) {
            CompoundTag slotTag = slotList.getCompound(i);
            int slotIndex = slotTag.getInt("Slot");
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(slotTag.getString("Item")));

            ItemStack newModuleStack = new ItemStack(item);
            if (slotTag.contains("CustomData")) {
                CompoundTag moduleData = slotTag.getCompound("CustomData").copy();
                if (item instanceof RedstoneModuleItem redstoneModule) {
                    ItemStack dataCarrier = new ItemStack(redstoneModule);
                    dataCarrier.set(DataComponents.CUSTOM_DATA, CustomData.of(moduleData));
                    moduleData = redstoneModule.getBlueprintData(dataCarrier);
                }
                newModuleStack.set(DataComponents.CUSTOM_DATA, CustomData.of(moduleData));
                newModuleStack.set(DataComponents.MAX_STACK_SIZE, 1);
            }

            machine.getModuleHandler().setStackInSlot(slotIndex, newModuleStack);
        }

        // Force container synchronization so client UI menus update instantly without reopening
        machine.setChanged();
        Level level = machine.getLevel();
        if (level != null) {
            BlockState state = level.getBlockState(machine.getBlockPos());
            level.sendBlockUpdated(machine.getBlockPos(), state, state, 3);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.containerMenu.broadcastChanges();
            }
        }

        player.level().playSound(null, machine.getBlockPos(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.1F);
        player.displayClientMessage(Component.translatable("message.praeteritum_futurum.blueprint.applied")
                .withStyle(ChatFormatting.GREEN), true);
    }

    /** Counts modules and embedded Redstone components required by a saved layout.
     *
     * @param slotList serialized blueprint slots
     * @param registries registry access used to decode and inspect modules
     * @return material counts, or {@code null} if the layout contains invalid slot or item data
     */
    public static MaterialRequirements getMaterialRequirements(ListTag slotList, HolderLookup.Provider registries) {
        return getMaterialRequirements(slotList, registries, MAX_MODULE_SLOT_COUNT);
    }

    /** Counts materials in a blueprint while validating against a specific machine grid size.
     *
     * @param slotList serialized blueprint slots
     * @param registries registry access used to decode and inspect modules
     * @param moduleSlotCount number of valid slots in the target machine grid
     * @return material counts, or {@code null} if the layout contains invalid data
     */
    public static MaterialRequirements getMaterialRequirements(
            ListTag slotList, HolderLookup.Provider registries, int moduleSlotCount) {
        Map<Item, Integer> modules = new HashMap<>();
        Map<Item, Integer> components = new HashMap<>();
        Set<Integer> occupiedSlots = new HashSet<>();

        for (int i = 0; i < slotList.size(); i++) {
            CompoundTag slotTag = slotList.getCompound(i);
            if (!slotTag.contains("Slot", Tag.TAG_INT) || !slotTag.contains("Item", Tag.TAG_STRING)) return null;

            int slotIndex = slotTag.getInt("Slot");
            ResourceLocation itemId = ResourceLocation.tryParse(slotTag.getString("Item"));
            if (slotIndex < 0 || slotIndex >= moduleSlotCount || !occupiedSlots.add(slotIndex)
                    || itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
                return null;
            }

            Item moduleItem = BuiltInRegistries.ITEM.get(itemId);
            if (!(moduleItem instanceof BaseModuleItem)) return null;
            modules.merge(moduleItem, 1, Integer::sum);

            if (moduleItem instanceof RedstoneModuleItem && slotTag.contains("CustomData", Tag.TAG_COMPOUND)) {
                ItemStack moduleStack = new ItemStack(moduleItem);
                moduleStack.set(DataComponents.CUSTOM_DATA, CustomData.of(slotTag.getCompound("CustomData")));
                ItemStackHandler redstoneInventory = RedstoneModuleItem.getRedstoneInventory(moduleStack, registries);
                for (int componentSlot = 0; componentSlot < redstoneInventory.getSlots(); componentSlot++) {
                    ItemStack componentStack = redstoneInventory.getStackInSlot(componentSlot);
                    if (!componentStack.isEmpty()) {
                        components.merge(componentStack.getItem(), componentStack.getCount(), Integer::sum);
                    }
                }
            }
        }

        return new MaterialRequirements(modules, components);
    }

    /** Calculates material shortages, requiring modules to be clean before installation.
     *
     * @param requirements materials required by the blueprint
     * @param availableItems counts of ordinary available items
     * @param availableCleanModules counts of available clean module items
     * @return positive shortage count for each unavailable or insufficient material
     */
    public static Map<Item, Integer> getMissingMaterials(MaterialRequirements requirements,
                                                          Map<Item, Integer> availableItems,
                                                          Map<Item, Integer> availableCleanModules) {
        Map<Item, Integer> requiredItems = new HashMap<>(requirements.modules());
        requirements.components().forEach((item, count) -> requiredItems.merge(item, count, Integer::sum));
        Map<Item, Integer> missing = new HashMap<>();

        for (Map.Entry<Item, Integer> entry : requiredItems.entrySet()) {
            Item item = entry.getKey();
            int available = requirements.modules().containsKey(item)
                    ? availableCleanModules.getOrDefault(item, 0)
                    : availableItems.getOrDefault(item, 0);
            int shortage = entry.getValue() - available;
            if (shortage > 0) missing.put(item, shortage);
        }
        return missing;
    }

    /** Counts all item stacks in the player's inventory by item type.
     *
     * @param player player whose inventory is inspected
     * @return total item counts keyed by item
     */
    static Map<Item, Integer> countItemsInInventory(Player player) {
        Map<Item, Integer> itemCounts = new HashMap<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) itemCounts.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return itemCounts;
    }

    /** Counts only unconfigured module stacks in the player's inventory.
     *
     * @param player player whose inventory is inspected
     * @return clean module counts keyed by item
     */
    static Map<Item, Integer> countCleanModulesInInventory(Player player) {
        Map<Item, Integer> cleanCounts = new HashMap<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && isCleanModule(stack)) {
                cleanCounts.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return cleanCounts;
    }

    /** Removes the required clean modules and embedded components from a player's inventory.
     *
     * @param player player paying the material cost
     * @param requirements validated blueprint material requirements
     */
    private void consumeMaterials(Player player, MaterialRequirements requirements) {
        requirements.modules().forEach((item, count) -> consumeItems(player, item, count, true));
        requirements.components().forEach((item, count) ->
                consumeItems(player, item, count, requirements.modules().containsKey(item)));
        player.getInventory().setChanged();
    }

    /** Consumes up to the requested count of an item, optionally requiring clean module stacks.
     *
     * @param player player whose inventory supplies the items
     * @param targetItem required item type
     * @param count number of items to consume
     * @param cleanModulesOnly whether stacks with CustomData are excluded
     */
    private void consumeItems(Player player, Item targetItem, int count, boolean cleanModulesOnly) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(targetItem) && (!cleanModulesOnly || isCleanModule(stack))) {
                int consumed = Math.min(count, stack.getCount());
                stack.shrink(consumed);
                count -= consumed;
                if (count == 0) return;
            }
        }
    }

    /** Checks whether a module stack has no CustomData configuration.
     *
     * @param stack module stack to inspect
     * @return whether the stack is clean
     */
    static boolean isCleanModule(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null || customData.copyTag().isEmpty();
    }

    /** Formats a sorted list of item counts for a missing-materials message.
     *
     * @param materials item counts to display
     * @return localized component listing each item and count
     */
    private static Component formatMaterials(Map<Item, Integer> materials) {
        var formatted = Component.empty();
        boolean first = true;
        for (Map.Entry<Item, Integer> entry : materials.entrySet().stream()
                .sorted(java.util.Comparator.comparing(entry -> entry.getKey().getDescriptionId()))
                .toList()) {
            if (!first) formatted.append(", ");
            formatted.append(Component.translatable("message.praeteritum_futurum.blueprint.material_entry",
                    entry.getValue(), new ItemStack(entry.getKey()).getHoverName()));
            first = false;
        }
        return formatted;
    }

    /** Adds the blueprint layout summary and context-sensitive missing-material hints.
     *
     * @param stack blueprint item stack being described
     * @param context tooltip registry and item context
     * @param tooltipComponents lines to append to
     * @param tooltipFlag tooltip display flags
     */
    @Override
    public void appendHoverText(@NotNull ItemStack stack, Item.@NotNull TooltipContext context, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag tooltipFlag) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null && customData.copyTag().contains(BLUEPRINT_LAYOUT_KEY, Tag.TAG_LIST)) {
            ListTag slotList = customData.copyTag().getList(BLUEPRINT_LAYOUT_KEY, Tag.TAG_COMPOUND);
            MaterialRequirements requirements = context.registries() == null
                    ? null : getMaterialRequirements(slotList, context.registries());

            if (requirements == null) {
                tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.invalid_data")
                        .withStyle(ChatFormatting.RED));
            } else {
                int moduleCount = requirements.modules().values().stream().mapToInt(Integer::intValue).sum();
                int componentCount = requirements.components().values().stream().mapToInt(Integer::intValue).sum();
                tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.summary",
                        moduleCount, componentCount).withStyle(ChatFormatting.GRAY));
                tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.shift_missing")
                        .withStyle(ChatFormatting.DARK_GRAY));
                tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.right_click_apply")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            if (requirements != null && FMLEnvironment.dist == Dist.CLIENT) {
                BlueprintTooltipHelper.appendMissingMaterials(tooltipComponents, player -> getMissingMaterials(
                        requirements, countItemsInInventory(player), countCleanModulesInInventory(player)));
            }
            tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.reset_recipe")
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.empty_status")
                    .withStyle(ChatFormatting.GRAY));
            tooltipComponents.add(Component.translatable("tooltip.praeteritum_futurum.blueprint.shift_copy")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }

        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }
}