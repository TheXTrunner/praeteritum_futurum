package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.CyclingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverActionEvents;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket;
import com.thextrunner.praeteritum_futurum.screen.FeederModulePanel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Attracts nearby common livestock to an enabled output face and feeds them compatible food.
 */
public class FeederModuleItem extends LogisticsModuleItem
        implements IModulePanelProvider, IModuleAnalogOutput, IModuleRedstoneControl, IModuleObserverActionEvents {
    private static final String MODES_KEY = "FeederModes";
    private static final String IO_MODES_KEY = "FeederIoModes";
    private static final String SPECIES_MASK_KEY = "FeederSpeciesMask";
    private static final String ATTRACTION_RANGE_KEY = "FeederAttractionRange";
    /** Setting ID used to synchronize the enabled-species bit mask. */
    public static final ResourceLocation SPECIES_MASK_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "species_mask");
    /** Setting ID used to synchronize the per-Feeder attraction radius. */
    public static final ResourceLocation ATTRACTION_RANGE_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "attraction_range");
    /** Smallest attraction radius allowed for one Feeder Module. */
    public static final int MIN_ATTRACTION_RANGE = 4;

    /** Supported animal types that can be selected in a Feeder configuration. */
    public enum Species {
        /** Cow entities. */
        COW("cow", Cow.class, EntityType.COW),
        /** Pig entities. */
        PIG("pig", Pig.class, EntityType.PIG),
        /** Sheep entities. */
        SHEEP("sheep", Sheep.class, EntityType.SHEEP),
        /** Chicken entities. */
        CHICKEN("chicken", Chicken.class, EntityType.CHICKEN),
        /** Goat entities. */
        GOAT("goat", Goat.class, EntityType.GOAT),
        /** Rabbit entities. */
        RABBIT("rabbit", Rabbit.class, EntityType.RABBIT),
        /** Axolotl entities. */
        AXOLOTL("axolotl", Axolotl.class, EntityType.AXOLOTL);

        private final String id;
        private final Class<? extends Animal> animalClass;
        private final EntityType<? extends Animal> entityType;

        /** Associates a setting ID with the supported animal class and entity type.
         *
         * @param id stable species identifier used for localization
         * @param animalClass animal class matched by this species
         * @param entityType entity type used to create its configuration preview
         */
        Species(String id, Class<? extends Animal> animalClass, EntityType<? extends Animal> entityType) {
            this.id = id;
            this.animalClass = animalClass;
            this.entityType = entityType;
        }

        /** Returns this species' bit in the per-Feeder selection mask.
         *
         * @return the species selection bit
         */
        public int getMask() {
            return 1 << ordinal();
        }

        /** Returns the localized display name for this supported animal type.
         *
         * @return translated species name
         */
        public MutableComponent getDisplayName() {
            return Component.translatable("module." + PraeteritumFuturumMod.MODID
                    + ".feeder_module.species." + id);
        }

        /** Checks whether an animal is an instance of this species' supported animal class.
         *
         * @param animal animal to check
         * @return whether the animal matches this species
         */
        public boolean matches(Animal animal) {
            return animalClass.isInstance(animal);
        }

        /** Creates an entity instance used to preview this species in the configuration UI.
         *
         * @param level world used to create the preview entity
         * @return created animal, or {@code null} if the entity type cannot create one
         */
        public Animal createPreview(Level level) {
            return entityType.create(level);
        }
    }

    /** Bit mask containing every species supported by this module version. */
    public static final int ALL_SPECIES_MASK = (1 << Species.values().length) - 1;

    /** Describes whether an adjacent Inventory Module supplies food to the Feeder. */
    public enum InventoryMode implements CyclingMode<InventoryMode> {
        /** Do not use the adjacent inventory as a food source. */
        DISABLED("D", 0xFF555555),
        /** Pull compatible food from the adjacent inventory. */
        FOOD("F", 0xFF33CC33);

        private final String labelChar;
        private final int color;

        /** Creates an inventory-link mode.
         *
         * @param labelChar compact label shown on the module control
         * @param color ARGB color used for the control
         */
        InventoryMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label drawn on the adjacent-module control.
         *
         * @return the mode label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the ARGB color used to draw this mode.
         *
         * @return mode color
         */
        public int getColor() {
            return color;
        }

        /** Resolves a stored ordinal, treating invalid values as disabled.
         *
         * @param id saved mode ordinal
         * @return the matching mode or {@link #DISABLED}
         */
        public static InventoryMode fromId(int id) {
            return id >= 0 && id < values().length ? values()[id] : DISABLED;
        }

        /** {@inheritDoc} */
        @Override
        public InventoryMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** {@inheritDoc} */
        @Override
        public InventoryMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }
    }

    /** Describes whether an adjacent I/O Module contributes feeding faces. */
    public enum IoMode implements CyclingMode<IoMode> {
        /** Do not use open or output faces from the adjacent I/O Module. */
        DISABLED("D", 0xFF555555),
        /** Use open or output faces from the adjacent I/O Module as feeding points. */
        ENABLED("E", 0xFF3366CC);

        private final String labelChar;
        private final int color;

        /** Creates an I/O-link mode.
         *
         * @param labelChar compact label shown on the module control
         * @param color ARGB color used for the control
         */
        IoMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label drawn on the adjacent-module control.
         *
         * @return the mode label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the ARGB color used to draw this mode.
         *
         * @return mode color
         */
        public int getColor() {
            return color;
        }

        /** Resolves a stored ordinal, treating invalid values as disabled.
         *
         * @param id saved mode ordinal
         * @return the matching mode or {@link #DISABLED}
         */
        public static IoMode fromId(int id) {
            return id >= 0 && id < values().length ? values()[id] : DISABLED;
        }

        /** {@inheritDoc} */
        @Override
        public IoMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** {@inheritDoc} */
        @Override
        public IoMode previous() {
            return values()[(ordinal() - 1 + values().length) % values().length];
        }
    }

    private static final GameProfile FAKE_PLAYER_PROFILE = new GameProfile(
            UUID.nameUUIDFromBytes("praeteritum_futurum:feeder".getBytes(StandardCharsets.UTF_8)),
            "[Praeteritum Futurum]"
    );
    private static final double PATH_SPEED = 1.0D;
    private static final double FEEDING_DISTANCE_SQR = 4.0D;
    private final ModuleSetting<Integer> speciesMaskSetting = new ModuleSetting<>(SPECIES_MASK_SETTING_ID,
            Codec.INT,
            (stack, context) -> getSpeciesMask(stack),
            (stack, mask, context) -> mask >= 0 && (mask & ~ALL_SPECIES_MASK) == 0,
            (stack, mask, context) -> setSpeciesMask(stack, mask));
    private final ModuleSetting<Integer> attractionRangeSetting = new ModuleSetting<>(ATTRACTION_RANGE_SETTING_ID,
            Codec.INT,
            (stack, context) -> getAttractionRange(stack),
            (stack, range, context) -> range >= MIN_ATTRACTION_RANGE
                    && range <= Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get(),
            (stack, range, context) -> setAttractionRange(stack, range));

    /** Creates the Feeder Module item.
     *
     * @param properties item properties supplied by registration
     */
    public FeederModuleItem(Properties properties) {
        super(properties);
    }

    /** Reports fullness of the linked food-source inventories, not the number of animals nearby.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param moduleStack Feeder stack whose FOOD links are read
     * @return comparator fullness signal, or zero for an invalid machine slot
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return 0;
        return IModuleAnalogOutput.getItemHandlerSignal(blockEntity.getInventoryHandler(),
                findAdjacentInventorySlots(blockEntity, slotIndex, moduleStack));
    }

    /** Returns the shared inline configuration panel for Feeder settings.
     *
     * @return Feeder panel descriptor
     */
    @Override
    public ModulePanel getModulePanel() {
        return FeederModulePanel.INSTANCE;
    }

    /** Resolves this module's species and attraction-range setting descriptors by ID.
     *
     * @param id setting identifier to resolve
     * @return matching Feeder setting, or the superclass result for an unknown ID
     */
    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        if (SPECIES_MASK_SETTING_ID.equals(id)) return speciesMaskSetting;
        if (ATTRACTION_RANGE_SETTING_ID.equals(id)) return attractionRangeSetting;
        return super.getModuleSetting(id);
    }


    /** Checks whether the configured redstone mode allows the current input signal.
     *
     * @param stack Feeder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return whether the current input permits Feeder operation
     */
    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return getRedstoneControlMode(stack).allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
    }

    /** Reads the enabled-species bit mask; an unconfigured stack has no selected species.
     *
     * @param stack Feeder stack to inspect
     * @return bit mask containing the selected supported species
     */
    public int getSpeciesMask(ItemStack stack) {
        CompoundTag tag = getCustomTag(stack, SPECIES_MASK_KEY);
        return tag.contains("Mask") ? tag.getInt("Mask") & ALL_SPECIES_MASK : 0;
    }

    /** Returns the validated setting descriptor for the enabled-species mask.
     *
     * @return species-mask setting
     */
    public ModuleSetting<Integer> getSpeciesMaskSetting() {
        return speciesMaskSetting;
    }

    /** Reads the per-Feeder radius and clamps saved values to the current server-configured maximum.
     *
     * @param stack Feeder stack to inspect
     * @return effective attraction radius in blocks
     */
    public int getAttractionRange(ItemStack stack) {
        int maximumRange = Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get();
        CompoundTag tag = getCustomTag(stack, ATTRACTION_RANGE_KEY);
        int configuredRange = tag.contains("Range") ? tag.getInt("Range") : maximumRange;
        return Math.clamp(configuredRange, MIN_ATTRACTION_RANGE, maximumRange);
    }

    /** Returns the validated setting descriptor for the attraction radius.
     *
     * @return attraction-range setting
     */
    public ModuleSetting<Integer> getAttractionRangeSetting() {
        return attractionRangeSetting;
    }

    /**
     * Stores a per-module attraction range, clamped to the minimum and current server maximum.
     *
     * @param stack Feeder stack whose setting is changed
     * @param range requested radius in blocks
     */
    public void setAttractionRange(ItemStack stack, int range) {
        int boundedRange = Math.clamp(range, MIN_ATTRACTION_RANGE,
                Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get());
        modifyCustomData(stack, ATTRACTION_RANGE_KEY, tag -> tag.putInt("Range", boundedRange));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Stores only supported species bits and updates the stack's configured appearance.
     *
     * @param stack Feeder stack whose setting is changed
     * @param mask requested species bit mask
     */
    public void setSpeciesMask(ItemStack stack, int mask) {
        int normalizedMask = mask & ALL_SPECIES_MASK;
        modifyCustomData(stack, SPECIES_MASK_KEY, tag -> tag.putInt("Mask", normalizedMask));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Checks whether a species is selected on this Feeder stack.
     *
     * @param stack Feeder stack to inspect
     * @param species species to check
     * @return whether the species is enabled
     */
    public boolean isSpeciesEnabled(ItemStack stack, Species species) {
        return (getSpeciesMask(stack) & species.getMask()) != 0;
    }

    /** Changes one species bit without changing the selections for other species.
     *
     * @param stack Feeder stack whose setting is changed
     * @param species species to toggle
     * @param enabled whether the species should be selected
     */
    public void setSpeciesEnabled(ItemStack stack, Species species, boolean enabled) {
        int mask = getSpeciesMask(stack);
        setSpeciesMask(stack, enabled ? mask | species.getMask() : mask & ~species.getMask());
    }

    /**
     * Cancels selected animals' paths to this Feeder's feeding faces while redstone control pauses operation.
     * This input tick only clears navigation; normal feeding and attraction run from {@link #tickModule}.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine whose module links are inspected
     * @param slotIndex slot containing this Feeder
     * @param stack installed Feeder stack and its settings
     */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)
                || isRedstoneControlSatisfied(stack, blockEntity, slotIndex)) return;
        List<FeedPoint> feedPoints = findFeedPoints(serverLevel, pos, blockEntity, slotIndex, stack);
        if (feedPoints.isEmpty()) return;
        int attractionRange = getAttractionRange(stack);
        List<Animal> nearbyAnimals = serverLevel.getEntitiesOfClass(Animal.class,
                        new AABB(pos).inflate(attractionRange))
                .stream()
                .filter(Animal::isAlive)
                .filter(animal -> animal.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D,
                        pos.getZ() + 0.5D) <= attractionRange * attractionRange)
                .toList();
        stopAnimalsEnRouteToFeedPoints(nearbyAnimals, feedPoints, stack);
    }


    /**
     * Attracts eligible selected livestock and feeds at most one animal per configured processing interval.
     * Babies may be fed for growth at any population count; adults are fed only below the per-species cap.
     */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                           int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (serverLevel.getGameTime() % Config.Machine.FEEDER_TICK_RATE.get() != 0) return;

        List<Integer> inventorySlots = findAdjacentInventorySlots(blockEntity, slotIndex, stack);
        if (inventorySlots.isEmpty()) return;

        List<FeedPoint> feedPoints = findFeedPoints(serverLevel, pos, blockEntity, slotIndex, stack);
        if (feedPoints.isEmpty()) return;

        int attractionRange = getAttractionRange(stack);
        double attractionRangeSqr = attractionRange * attractionRange;
        List<Animal> nearbyAnimals = serverLevel.getEntitiesOfClass(Animal.class,
                        new AABB(pos).inflate(attractionRange))
                .stream()
                .filter(Animal::isAlive)
                .filter(animal -> animal.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D,
                        pos.getZ() + 0.5D) <= attractionRangeSqr)
                .toList();
        stopUnselectedAnimalsEnRoute(nearbyAnimals, feedPoints, stack);
        List<Animal> livestock = nearbyAnimals.stream()
                .filter(animal -> isSpeciesEnabled(stack, animal))
                .toList();
        if (livestock.isEmpty()) return;

        ItemStackHandler inventory = blockEntity.getInventoryHandler();
        int populationLimit = Config.Machine.FEEDER_POPULATION_LIMIT.get();

        for (FeedPoint feedPoint : feedPoints) {
            Animal readyAnimal = livestock.stream()
                    .filter(animal -> animal.isBaby() || animal.canFallInLove())
                    .filter(animal -> animal.distanceToSqr(feedPoint.position().getX() + 0.5D,
                            feedPoint.position().getY() + 0.5D,
                            feedPoint.position().getZ() + 0.5D) <= FEEDING_DISTANCE_SQR)
                    .filter(animal -> animal.isBaby()
                            || countSameSpecies(livestock, animal) < populationLimit)
                    .filter(animal -> findFoodSlot(blockEntity, slotIndex, animal, inventory, inventorySlots) >= 0)
                    .min(Comparator.comparingDouble(animal -> animal.distanceToSqr(
                            feedPoint.position().getX() + 0.5D,
                            feedPoint.position().getY() + 0.5D,
                            feedPoint.position().getZ() + 0.5D)))
                    .orElse(null);
            if (readyAnimal != null && feedAnimal(serverLevel, readyAnimal, inventory, inventorySlots,
                    blockEntity, slotIndex)) {
                ModuleObserverEvents.recordSuccessfulEvent(blockEntity, slotIndex);
                return;
            }
        }

        if (hasAnimalEnRoute(livestock, feedPoints)) return;

        Animal target = livestock.stream()
                .filter(animal -> animal.isBaby() || animal.canFallInLove())
                .filter(animal -> animal.isBaby()
                        || countSameSpecies(livestock, animal) < populationLimit)
                .filter(animal -> findFoodSlot(blockEntity, slotIndex, animal, inventory, inventorySlots) >= 0)
                .filter(animal -> !isAtAnyFeedPoint(animal, feedPoints))
                .min(Comparator.comparingDouble(animal -> closestFeedPoint(animal, feedPoints)
                        .distanceToSqr(animal.position())))
                .orElse(null);
        if (target == null) return;

        FeedPoint feedPoint = closestFeedPoint(target, feedPoints);
        BlockPos feedPosition = feedPoint.position();
        target.getNavigation().moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(),
                feedPosition.getZ() + 0.5D, PATH_SPEED);
    }

    /** Draws the Feeder's item overlay in its module slot. */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(
                ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/feeder_module_overlay.png"),
                slot.x, slot.y, 0.0f, 0.0f, 16, 16, 16, 16);
    }

    /** Checks the module slot, four directional controls, and close control for overlay hit testing.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @return whether the pointer is over an interactive overlay region
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)
                || isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY)
                || isCloseButton(mouseX, mouseY, slotX, slotY);
    }

    /** Indicates that this module's settings are edited in the machine overview overlay.
     *
     * @return always {@code true}
     */
    @Override
    public boolean opensInlineOverlay() {
        return true;
    }

    /** Lists module families that can provide food or configured feeding faces.
     *
     * @return Inventory and I/O module families
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.IO);
    }

    /** Checks whether either the FOOD inventory mode or I/O feeding-face mode is enabled in a direction.
     *
     * @param stack Feeder Module stack
     * @param direction adjacent grid direction
     * @return whether the direction has a non-disabled link mode
     */
    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection direction) {
        return getInventoryMode(stack, direction) != InventoryMode.DISABLED
                || getIoMode(stack, direction) != IoMode.DISABLED;
    }

    /** Disables both inventory and I/O link modes for the selected direction.
     *
     * @param stack Feeder Module stack to update
     * @param direction adjacent grid direction to clear
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     */
    @Override
    public void resetDirection(ItemStack stack, GridDirection direction,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        setInventoryMode(stack, direction, InventoryMode.DISABLED);
        setIoMode(stack, direction, IoMode.DISABLED);
    }

    /** Resets both link modes through {@link #resetDirection}.
     *
     * @param stack Feeder Module stack to update
     * @param direction adjacent grid direction to clear
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     */
    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection direction,
                                   MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        resetDirection(stack, direction, blockEntity, slotIndex);
    }

    /** Cycles the mode for the adjacent module family, with Shift cycling in reverse.
     *
     * @param stack Feeder Module stack to update
     * @param direction adjacent grid direction
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param shiftHeld whether to cycle backward
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (adjacentType == AdjacentModuleType.INVENTORY) {
            InventoryMode current = getInventoryMode(stack, direction);
            setInventoryMode(stack, direction, shiftHeld ? current.previous() : current.next());
        } else if (adjacentType == AdjacentModuleType.IO) {
            IoMode current = getIoMode(stack, direction);
            setIoMode(stack, direction, shiftHeld ? current.previous() : current.next());
        }
    }

    /** Validates links, toggles the selected neighboring mode, and sends the change to the server.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Feeder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param minecraft client instance used for input and click feedback
     */
    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack,
                                  MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
        if (isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)) {
            return;
        }

        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);
        GridDirection clickedDirection = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (clickedDirection == null) return;

        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, clickedDirection);
        if (adjacentType != AdjacentModuleType.INVENTORY && adjacentType != AdjacentModuleType.IO) return;

        boolean shiftHeld = isShiftHeld();
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        toggleDirectionMode(stack, clickedDirection, blockEntity, slotIndex, shiftHeld);
        PacketDistributor.sendToServer(new ServerboundToggleModuleDirectionPacket(
                slotIndex, clickedDirection, blockEntity.getBlockPos(), shiftHeld));
    }

    /** Draws the four adjacent-module mode controls and the center species-settings control. */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        int slotIndex = getOverlaySlotIndex();
        int centerX = slotX + 8;
        GridDirection[] directions = {GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT, GridDirection.RIGHT};
        int[] buttonX = {centerX, centerX, slotX - 10, slotX + 26};
        int[] buttonY = {slotY - 10, slotY + 26, slotY + 8, slotY + 8};

        for (int i = 0; i < directions.length; i++) {
            GridDirection direction = directions[i];
            if (slotIndex >= 0 && !hasAdjacentSlotStatic(slotIndex, direction)) continue;

            AdjacentModuleType adjacentType = slotIndex >= 0
                    ? getAdjacentModuleType(blockEntity, slotIndex, direction)
                    : AdjacentModuleType.NONE;
            if (adjacentType == AdjacentModuleType.INVENTORY) {
                InventoryMode mode = getInventoryMode(stack, direction);
                drawFeederButton(graphics, font, buttonX[i], buttonY[i], mode.getColor(), mode.getLabelChar());
            } else if (adjacentType == AdjacentModuleType.IO) {
                IoMode mode = getIoMode(stack, direction);
                drawFeederButton(graphics, font, buttonX[i], buttonY[i], mode.getColor(), mode.getLabelChar());
            } else {
                drawFeederButton(graphics, font, buttonX[i], buttonY[i],
                        InventoryMode.DISABLED.getColor(), InventoryMode.DISABLED.getLabelChar());
            }
        }

        drawFeederCenterButton(graphics, font, slotX, slotY, stack);
        drawCloseButton(graphics, font, slotX, slotY);
    }

    /** Summarizes configured links and the number of selected livestock species.
     *
     * @param stack Feeder Module stack to summarize
     * @return localized overview lines
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(getConfiguredDirectionSummary(stack));
        tooltip.add(Component.translatable("module.praeteritum_futurum.feeder_module.species.enabled_count",
                Integer.bitCount(getSpeciesMask(stack))).withStyle(ChatFormatting.GRAY));
        return tooltip;
    }

    /** Describes the center species control or the link mode under the pointer.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Feeder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return tooltip lines for the target under the pointer, or empty when no target applies
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)) {
            return List.of(Component.translatable("module.praeteritum_futurum.feeder_module.species.click_hint")
                    .withStyle(ChatFormatting.GRAY));
        }

        List<Component> baseTooltip = super.getCustomOverlayTooltip(mouseX, mouseY, slotX, slotY,
                stack, blockEntity, slotIndex);
        if (!baseTooltip.isEmpty()) return baseTooltip;

        GridDirection direction = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (direction == null) return List.of();

        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (adjacentType == AdjacentModuleType.IO) {
            IoMode mode = getIoMode(stack, direction);
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.grid_direction_io_connection",
                            gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                    tooltipValue("tooltip.praeteritum_futurum.label.io_link",
                            Component.translatable("module.praeteritum_futurum.feeder_module.io_mode."
                                    + mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()),
                    Component.translatable("module.praeteritum_futurum.feeder_module.io_mode."
                            + mode.name().toLowerCase(java.util.Locale.ROOT) + ".description")
                            .withStyle(ChatFormatting.GRAY),
                    tooltipHint("tooltip.praeteritum_futurum.cycle_hint")
            );
        }
        if (adjacentType != AdjacentModuleType.INVENTORY) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                            gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.no_compatible_adjacent_module")
                            .withStyle(ChatFormatting.RED)
            );
        }

        InventoryMode mode = getInventoryMode(stack, direction);
        return List.of(
                Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                        gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                tooltipValue("tooltip.praeteritum_futurum.feeder_module.source_mode",
                        Component.translatable("module.praeteritum_futurum.feeder_module.source_mode."
                                + mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()),
                Component.translatable("module.praeteritum_futurum.feeder_module.source_mode."
                        + mode.name().toLowerCase(java.util.Locale.ROOT) + ".description")
                        .withStyle(ChatFormatting.GRAY),
                tooltipHint("tooltip.praeteritum_futurum.cycle_hint")
        );
    }

    /** Shows food-inventory links and enabled I/O links that provide feeding faces.
     *
     * @param stack Feeder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return directional indicators for active adjacent links
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(
            ItemStack stack, MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) {
            return List.of();
        }

        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;
            ItemStack adjacentStack = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacentStack.is(ModItems.INVENTORY_MODULE.get())
                    && getInventoryMode(stack, direction) == InventoryMode.FOOD) {
                indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.INTO_MODULE,
                        ModuleFlowIndicator.Shape.ARROW, InventoryMode.FOOD.getColor()));
            } else if (adjacentStack.is(ModItems.IO_MODULE.get())
                    && getIoMode(stack, direction) == IoMode.ENABLED) {
                indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.NONE,
                        ModuleFlowIndicator.Shape.EFFECT_LINK, IoMode.ENABLED.getColor()));
            }
        }
        return indicators;
    }

    /** Returns the adjacent inventory mode, treating missing or invalid values as disabled.
     *
     * @param stack Feeder stack to inspect
     * @param direction adjacent grid direction
     * @return configured food-source mode
     */
    public InventoryMode getInventoryMode(ItemStack stack, GridDirection direction) {
        CompoundTag modes = getCustomTag(stack, MODES_KEY);
        return modes.contains(direction.nbtKey())
                ? InventoryMode.fromId(modes.getInt(direction.nbtKey()))
                : InventoryMode.DISABLED;
    }

    /** Stores whether the adjacent Inventory Module is an enabled food source.
     *
     * @param stack Feeder stack to update
     * @param direction adjacent grid direction
     * @param mode food-source mode to save
     */
    public void setInventoryMode(ItemStack stack, GridDirection direction, InventoryMode mode) {
        modifyCustomData(stack, MODES_KEY, tag -> tag.putInt(direction.nbtKey(), mode.ordinal()));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Returns the adjacent I/O-link mode, treating missing or invalid values as disabled.
     *
     * @param stack Feeder stack to inspect
     * @param direction adjacent grid direction
     * @return configured I/O-link mode
     */
    public IoMode getIoMode(ItemStack stack, GridDirection direction) {
        CompoundTag modes = getCustomTag(stack, IO_MODES_KEY);
        return modes.contains(direction.nbtKey())
                ? IoMode.fromId(modes.getInt(direction.nbtKey()))
                : IoMode.DISABLED;
    }

    /** Stores whether the adjacent I/O Module contributes its open or output faces as feed points.
     *
     * @param stack Feeder stack to update
     * @param direction adjacent grid direction
     * @param mode I/O-link mode to save
     */
    public void setIoMode(ItemStack stack, GridDirection direction, IoMode mode) {
        modifyCustomData(stack, IO_MODES_KEY, tag -> tag.putInt(direction.nbtKey(), mode.ordinal()));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Checks whether the stack stores any species, range, food-source, or I/O-link setting.
     *
     * @param stack Feeder stack to inspect
     * @return whether any non-default setting is stored
     */
    private boolean hasAnyConfig(ItemStack stack) {
        if (getSpeciesMask(stack) != 0
                || getCustomTag(stack, ATTRACTION_RANGE_KEY).contains("Range")) return true;
        for (GridDirection direction : GridDirection.VALUES) {
            if (getInventoryMode(stack, direction) != InventoryMode.DISABLED
                    || getIoMode(stack, direction) != IoMode.DISABLED) return true;
        }
        return false;
    }

    /** Draws one compact adjacent-module direction control using its mode color and label. */
    private void drawFeederButton(GuiGraphics graphics, Font font, int x, int y, int color, String label) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, color);
        graphics.drawCenteredString(font, label, x, y - 4, 0xFFFFFF);
    }

    /** Draws the center species-settings control, highlighting a custom species selection or explicitly saved range. */
    private void drawFeederCenterButton(GuiGraphics graphics, Font font, int slotX, int slotY, ItemStack stack) {
        boolean configured = getSpeciesMask(stack) != 0
                || getCustomTag(stack, ATTRACTION_RANGE_KEY).contains("Range");
        int backgroundColor = configured ? 0xFF4466AA : 0xFF666666;
        int borderColor = configured ? 0xFF88AAFF : 0xFF999999;
        graphics.fill(slotX, slotY, slotX + 16, slotY + 16, backgroundColor);
        graphics.fill(slotX, slotY, slotX + 16, slotY + 1, borderColor);
        graphics.fill(slotX, slotY, slotX + 1, slotY + 16, borderColor);
        graphics.fill(slotX, slotY + 15, slotX + 16, slotY + 16, 0xFF333333);
        graphics.fill(slotX + 15, slotY, slotX + 16, slotY + 16, 0xFF333333);
        graphics.drawCenteredString(font, "A", slotX + 8, slotY + 4, 0xFFFFFF);
    }

    /** Finds the adjacent Inventory Module slots explicitly linked as food sources. */
    private List<Integer> findAdjacentInventorySlots(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                      ItemStack stack) {
        List<Integer> inventorySlots = new ArrayList<>();
        for (GridDirection direction : GridDirection.getAdjacentDirectionsInSlotOrder(
                slotIndex, blockEntity.getGridRows())) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot >= 0 && getInventoryMode(stack, direction) == InventoryMode.FOOD
                    && blockEntity.getModuleHandler().getStackInSlot(adjacentSlot).is(ModItems.INVENTORY_MODULE.get())) {
                inventorySlots.add(adjacentSlot);
            }
        }
        return inventorySlots;
    }

    /**
     * Builds unique feed points from enabled linked I/O Modules' open or output faces.
     * Points are omitted when their world block has a collision shape.
     */
    private List<FeedPoint> findFeedPoints(ServerLevel level, BlockPos pos,
                                           MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Direction machineFacing = blockEntity.getBlockState().getValue(MachineFrameworkBlock.FACING);
        List<FeedPoint> feedPoints = new ArrayList<>();
        Set<BlockPos> feedPositions = new HashSet<>();
        ItemStackHandler moduleHandler = blockEntity.getModuleHandler();
        for (GridDirection direction : GridDirection.VALUES) {
            if (getIoMode(stack, direction) != IoMode.ENABLED) continue;
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;
            ItemStack ioStack = moduleHandler.getStackInSlot(adjacentSlot);
            if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;

            Map<RelativeSide, IoModuleItem.FaceMode> faceModes = ioModule.getFaceModes(ioStack);
            for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : faceModes.entrySet()) {
                IoModuleItem.FaceMode mode = entry.getValue();
                if (mode != IoModuleItem.FaceMode.OUTPUT && mode != IoModuleItem.FaceMode.OPEN) continue;

                BlockPos feedPosition = pos.relative(entry.getKey().toWorldDirection(machineFacing));
                if (feedPositions.add(feedPosition)
                        && level.getBlockState(feedPosition).getCollisionShape(level, feedPosition).isEmpty()) {
                    feedPoints.add(new FeedPoint(feedPosition));
                }
            }
        }
        return feedPoints;
    }

    /**
     * Invokes the animal's vanilla food interaction and consumes one stored item only when breeding or growth succeeds.
     * Baby growth receives an explicit particle effect to provide feedback for the automated interaction.
     */
    private boolean feedAnimal(ServerLevel level, Animal animal, ItemStackHandler inventory,
                               List<Integer> inventorySlots, MachineFrameworkBlockEntity blockEntity,
                               int feederSlot) {
        if (!animal.isAlive() || (!animal.isBaby() && (!animal.canFallInLove() || animal.isInLove()))) {
            return false;
        }

        int foodSlot = findFoodSlot(blockEntity, feederSlot, animal, inventory, inventorySlots);
        if (foodSlot < 0) return false;

        ItemStack storedFood = inventory.getStackInSlot(foodSlot);
        ItemStack requiredRemainder = animal instanceof Axolotl && storedFood.is(Items.TROPICAL_FISH_BUCKET)
                ? new ItemStack(Items.WATER_BUCKET) : ItemStack.EMPTY;
        int remainderSlot = requiredRemainder.isEmpty() ? -1
                : findRemainderSlot(blockEntity, feederSlot, foodSlot, storedFood,
                requiredRemainder, inventory, inventorySlots);
        if (!requiredRemainder.isEmpty() && remainderSlot < 0) return false;

        var fakePlayer = FakePlayerFactory.get(level, FAKE_PLAYER_PROFILE);
        InteractionHand hand = InteractionHand.MAIN_HAND;
        fakePlayer.setItemInHand(hand, storedFood.copyWithCount(1));
        boolean wasBaby = animal.isBaby();
        int ageBeforeFeeding = animal.getAge();
        boolean wasInLove = animal.isInLove();
        ItemStack interactionRemainder;
        try {
            var result = animal.mobInteract(fakePlayer, hand);
            interactionRemainder = fakePlayer.getItemInHand(hand).copy();
            boolean interactionSucceeded = wasBaby
                    ? animal.getAge() > ageBeforeFeeding
                    : !wasInLove && animal.isInLove();
            if (!result.consumesAction() || !interactionSucceeded) return false;
        } finally {
            fakePlayer.setItemInHand(hand, ItemStack.EMPTY);
        }

        storedFood.shrink(1);
        inventory.setStackInSlot(foodSlot, storedFood);
        if (!requiredRemainder.isEmpty()) {
            ItemStack remainder = interactionRemainder.isEmpty() ? requiredRemainder : interactionRemainder;
            ItemStack uninserted = inventory.insertItem(remainderSlot, remainder.copy(), false);
            if (!uninserted.isEmpty()) {
                level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level,
                        animal.getX(), animal.getY(), animal.getZ(), uninserted));
            }
        }
        if (wasBaby) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    animal.getX(), animal.getY() + animal.getBbHeight() * 0.65D, animal.getZ(),
                    8, 0.3D, 0.2D, 0.3D, 0.02D);
        }
        return true;
    }

    /** @return the first linked inventory slot containing food accepted by this animal, or {@code -1} */
    private int findFoodSlot(MachineFrameworkBlockEntity blockEntity, int feederSlot, Animal animal,
                             ItemStackHandler inventory, List<Integer> inventorySlots) {
        for (int slot : inventorySlots) {
            ItemStack food = inventory.getStackInSlot(slot);
            if (!food.isEmpty() && animal.isFood(food)
                    && !FilterModuleItem.isItemBlockedByFilters(blockEntity, food, feederSlot, slot)) return slot;
        }
        return -1;
    }

    /** Finds one linked slot that can accept the complete required remainder without bypassing filters.
     *
     * <p>The consumed input slot may be reused when its last item is the input and it accepts the remainder;
     * otherwise insertion is simulated in another linked slot.
     *
     * @param blockEntity machine containing the Feeder and linked inventories
     * @param feederSlot Feeder module slot used for filter checks
     * @param inputSlot inventory slot supplying the food
     * @param input current input stack
     * @param remainder complete item remainder that must be preserved
     * @param inventory machine inventory handler
     * @param inventorySlots linked inventory slots eligible for remainder storage
     * @return a linked slot that can hold the full remainder, or {@code -1} when none can
     */
    private int findRemainderSlot(MachineFrameworkBlockEntity blockEntity, int feederSlot, int inputSlot,
                                  ItemStack input, ItemStack remainder, ItemStackHandler inventory,
                                  List<Integer> inventorySlots) {
        for (int slot : inventorySlots) {
            if (FilterModuleItem.isItemBlockedByFilters(blockEntity, remainder, feederSlot, slot)) continue;
            if (slot == inputSlot && input.getCount() == 1) {
                int slotCapacity = Math.min(inventory.getSlotLimit(slot), remainder.getMaxStackSize());
                if (inventory.isItemValid(slot, remainder) && slotCapacity >= remainder.getCount()) return slot;
            } else if (inventory.insertItem(slot, remainder.copy(), true).isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    /** Checks whether any selected animal already owns a path to one of this Feeder's feed points. */
    private boolean hasAnimalEnRoute(List<Animal> livestock, List<FeedPoint> feedPoints) {
        for (Animal animal : livestock) {
            Path path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && feedPoints.stream().anyMatch(feedPoint -> feedPoint.position().equals(path.getTarget()))) {
                return true;
            }
        }
        return false;
    }

    /** @return whether the animal is within the interaction distance of any feed point */
    private boolean isAtAnyFeedPoint(Animal animal, List<FeedPoint> feedPoints) {
        return feedPoints.stream().anyMatch(feedPoint -> isAtFeedPoint(animal, feedPoint));
    }

    /** @return whether the animal is close enough to interact at this feed point */
    private boolean isAtFeedPoint(Animal animal, FeedPoint feedPoint) {
        BlockPos position = feedPoint.position();
        return animal.distanceToSqr(position.getX() + 0.5D, position.getY() + 0.5D,
                position.getZ() + 0.5D) <= FEEDING_DISTANCE_SQR;
    }

    /** Selects the nearest feed point; callers must provide a non-empty list. */
    private FeedPoint closestFeedPoint(Animal animal, List<FeedPoint> feedPoints) {
        return feedPoints.stream()
                .min(Comparator.comparingDouble(feedPoint -> feedPoint.distanceToSqr(animal.position())))
                .orElseThrow();
    }

    /** Counts all loaded animals of the same entity type in the current attraction-area snapshot. */
    private long countSameSpecies(List<Animal> livestock, Animal animal) {
        return livestock.stream().filter(other -> other.getType() == animal.getType()).count();
    }

    /** Resolves an animal to its supported species toggle and returns whether that toggle is enabled. */
    private boolean isSpeciesEnabled(ItemStack stack, Animal animal) {
        for (Species species : Species.values()) {
            if (species.matches(animal)) return isSpeciesEnabled(stack, species);
        }
        return false;
    }

    /** @return whether the animal belongs to one of the species this module can manage */
    private boolean isSupportedSpecies(Animal animal) {
        for (Species species : Species.values()) {
            if (species.matches(animal)) return true;
        }
        return false;
    }

    /** Stops supported animals whose existing path targets a feed point after they are deselected. */
    private void stopUnselectedAnimalsEnRoute(List<Animal> animals, List<FeedPoint> feedPoints, ItemStack stack) {
        for (Animal animal : animals) {
            if (!isSupportedSpecies(animal) || isSpeciesEnabled(stack, animal)) continue;
            Path path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && feedPoints.stream().anyMatch(feedPoint -> feedPoint.position().equals(path.getTarget()))) {
                animal.getNavigation().stop();
            }
        }
    }

    /** Stops selected animals from continuing toward the Feeder while redstone control is paused. */
    private void stopAnimalsEnRouteToFeedPoints(List<Animal> animals, List<FeedPoint> feedPoints, ItemStack stack) {
        for (Animal animal : animals) {
            if (!isSpeciesEnabled(stack, animal)) continue;
            Path path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && feedPoints.stream().anyMatch(point -> point.position().equals(path.getTarget()))) {
                animal.getNavigation().stop();
            }
        }
    }

    private record FeedPoint(BlockPos position) {
        /** Measures squared distance to the center of this feeding-face block.
         *
         * @param location world-space position to measure
         * @return squared Euclidean distance to the block center
         */
        private double distanceToSqr(net.minecraft.world.phys.Vec3 location) {
            return location.distanceToSqr(position.getX() + 0.5D, position.getY() + 0.5D,
                    position.getZ() + 0.5D);
        }
    }
}