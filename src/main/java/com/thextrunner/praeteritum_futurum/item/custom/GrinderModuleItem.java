package com.thextrunner.praeteritum_futurum.item.custom;

import com.mojang.serialization.Codec;
import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.CyclingMode;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAnalogOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModuleObserverOutput;
import com.thextrunner.praeteritum_futurum.api.module.IModulePanelProvider;
import com.thextrunner.praeteritum_futurum.api.module.IModuleRedstoneControl;
import com.thextrunner.praeteritum_futurum.api.module.ModuleFlowIndicator;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanel;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSetting;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.network.ServerboundToggleModuleDirectionPacket;
import com.thextrunner.praeteritum_futurum.screen.GrinderModulePanel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Attracts selected adult livestock or processes selected hostile mobs at configured faces. Boundary Observers can
 * detect when its output queue becomes occupied or empties.
 */
public class GrinderModuleItem extends LogisticsModuleItem
        implements IModulePanelProvider, IModuleAnalogOutput, IModuleObserverOutput, IModuleRedstoneControl {
    private static final String INVENTORY_MODES_KEY = "GrinderInventoryModes";
    private static final String IO_MODES_KEY = "GrinderIoModes";
    private static final String SPECIES_MASK_KEY = "GrinderSpeciesMask";
    private static final String HOSTILE_TARGET_MASK_KEY = "GrinderHostileTargetMask";
    private static final String ATTRACTION_RANGE_KEY = "GrinderAttractionRange";
    private static final String ADULT_KEEP_COUNT_KEY = "GrinderAdultsToKeep";
    private static final String OUTPUT_BUFFER_KEY = "GrinderOutputBuffer";
    /** Number of persistent slots used to queue Grinder drops. */
    public static final int OUTPUT_BUFFER_SIZE = 27;
    /** Module-data channel that stores the operational-status ordinal. */
    public static final int STATUS_CHANNEL = 4;
    /** Module-data channel that stores the queued item count. */
    public static final int BACKLOG_CHANNEL = 5;
    /** Setting ID for the enabled livestock species bit mask. */
    public static final ResourceLocation SPECIES_MASK_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "grinder_species_mask");
    /** Setting ID for the attraction radius. */
    public static final ResourceLocation ATTRACTION_RANGE_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "grinder_attraction_range");
    /** Setting ID for the enabled hostile-target bit mask. */
    public static final ResourceLocation HOSTILE_TARGET_MASK_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "grinder_hostile_target_mask");
    /** Setting ID for the number of adults to leave per livestock species. */
    public static final ResourceLocation ADULT_KEEP_COUNT_SETTING_ID =
            ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID, "grinder_adults_to_keep");
    /** Smallest allowed per-module attraction radius. */
    public static final int MIN_ATTRACTION_RANGE = 4;
    /** Default number of adult animals of each selected species to leave alive. */
    public static final int DEFAULT_ADULT_KEEP_COUNT = 2;
    /** Largest allowed per-species adult reserve. */
    public static final int MAX_ADULT_KEEP_COUNT = 64;
    private static final double PROCESSING_DISTANCE_SQR = 4.0D;
    private static final double PATH_SPEED = 1.0D;
    private static final ThreadLocal<DropCaptureContext> ACTIVE_DROP_CAPTURE = new ThreadLocal<>();

    /** Livestock species that the Grinder can attract and process. */
    public enum Species {
        /** Selectable cow species. */
        COW("cow", Cow.class),
        /** Selectable pig species. */
        PIG("pig", Pig.class),
        /** Selectable sheep species. */
        SHEEP("sheep", Sheep.class),
        /** Selectable chicken species. */
        CHICKEN("chicken", Chicken.class),
        /** Selectable goat species. */
        GOAT("goat", Goat.class),
        /** Selectable rabbit species. */
        RABBIT("rabbit", Rabbit.class);

        private final String id;
        private final Class<? extends Animal> animalClass;

        /** Associates a stored/display ID with the animal class used for species matching.
         *
         * @param id translation-key suffix for the selectable species
         * @param animalClass animal class recognized as this species
         */
        Species(String id, Class<? extends Animal> animalClass) {
            this.id = id;
            this.animalClass = animalClass;
        }

        /** Returns this species' bit in the per-Grinder selection mask.
         *
         * @return one-hot mask for this species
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
                    + ".grinder_module.species." + id);
        }

        /** Checks whether the animal is an instance of this species' supported class.
         *
         * @param animal animal to classify
         * @return whether the animal matches this species
         */
        public boolean matches(Animal animal) {
            return animalClass.isInstance(animal);
        }
    }

    /** Explicitly selectable hostile mob types; selections are disabled by default. */
    public enum HostileTarget {
        /** Zombie processing target. */
        ZOMBIE("zombie", EntityType.ZOMBIE),
        /** Husk processing target. */
        HUSK("husk", EntityType.HUSK),
        /** Drowned processing target. */
        DROWNED("drowned", EntityType.DROWNED),
        /** Zombie villager processing target. */
        ZOMBIE_VILLAGER("zombie_villager", EntityType.ZOMBIE_VILLAGER),
        /** Skeleton processing target. */
        SKELETON("skeleton", EntityType.SKELETON),
        /** Stray processing target. */
        STRAY("stray", EntityType.STRAY),
        /** Wither skeleton processing target. */
        WITHER_SKELETON("wither_skeleton", EntityType.WITHER_SKELETON),
        /** Creeper processing target. */
        CREEPER("creeper", EntityType.CREEPER),
        /** Spider processing target. */
        SPIDER("spider", EntityType.SPIDER),
        /** Cave spider processing target. */
        CAVE_SPIDER("cave_spider", EntityType.CAVE_SPIDER),
        /** Enderman processing target. */
        ENDERMAN("enderman", EntityType.ENDERMAN),
        /** Witch processing target. */
        WITCH("witch", EntityType.WITCH),
        /** Slime processing target. */
        SLIME("slime", EntityType.SLIME),
        /** Magma cube processing target. */
        MAGMA_CUBE("magma_cube", EntityType.MAGMA_CUBE),
        /** Blaze processing target. */
        BLAZE("blaze", EntityType.BLAZE),
        /** Pillager processing target. */
        PILLAGER("pillager", EntityType.PILLAGER),
        /** Piglin brute processing target. */
        PIGLIN_BRUTE("piglin_brute", EntityType.PIGLIN_BRUTE),
        /** Vindicator processing target. */
        VINDICATOR("vindicator", EntityType.VINDICATOR),
        /** Evoker processing target. */
        EVOKER("evoker", EntityType.EVOKER),
        /** Vex processing target. */
        VEX("vex", EntityType.VEX),
        /** Ravager processing target. */
        RAVAGER("ravager", EntityType.RAVAGER),
        /** Phantom processing target. */
        PHANTOM("phantom", EntityType.PHANTOM),
        /** Silverfish processing target. */
        SILVERFISH("silverfish", EntityType.SILVERFISH),
        /** Endermite processing target. */
        ENDERMITE("endermite", EntityType.ENDERMITE),
        /** Shulker processing target. */
        SHULKER("shulker", EntityType.SHULKER),
        /** Ghast processing target. */
        GHAST("ghast", EntityType.GHAST),
        /** Guardian processing target. */
        GUARDIAN("guardian", EntityType.GUARDIAN),
        /** Elder guardian processing target. */
        ELDER_GUARDIAN("elder_guardian", EntityType.ELDER_GUARDIAN),
        /** Hoglin processing target. */
        HOGLIN("hoglin", EntityType.HOGLIN),
        /** Zoglin processing target. */
        ZOGLIN("zoglin", EntityType.ZOGLIN),
        /** Bogged processing target. */
        BOGGED("bogged", EntityType.BOGGED),
        /** Breeze processing target. */
        BREEZE("breeze", EntityType.BREEZE),
        /** Warden processing target. */
        WARDEN("warden", EntityType.WARDEN);

        private final String id;
        private final EntityType<? extends Mob> entityType;

        /** Associates a stable display ID with the exact entity type used for hostile selection.
         *
         * @param id translation-key suffix for the selectable target
         * @param entityType entity type recognized as this target
         */
        HostileTarget(String id, EntityType<? extends Mob> entityType) {
            this.id = id;
            this.entityType = entityType;
        }

        /** Returns this target's bit in the per-Grinder hostile-target mask.
         *
         * @return one-hot mask for this hostile target
         */
        public long getMask() {
            return 1L << ordinal();
        }

        /** Returns the localized display name for this hostile mob type.
         *
         * @return translated hostile-target name
         */
        public MutableComponent getDisplayName() {
            return Component.translatable("screen." + PraeteritumFuturumMod.MODID
                    + ".grinder.hostile." + id);
        }

        /** Checks whether the mob has the entity type represented by this target.
         *
         * @param mob mob to classify
         * @return whether the mob matches this target type
         */
        public boolean matches(Mob mob) {
            return mob.getType() == entityType;
        }
    }

    /** Bit mask containing every supported livestock species. */
    public static final int ALL_SPECIES_MASK = (1 << Species.values().length) - 1;
    /** Bit mask containing every supported hostile target. */
    public static final long ALL_HOSTILE_TARGET_MASK = (1L << HostileTarget.values().length) - 1L;

    /** Selects whether an adjacent Inventory Module is the Grinder's catch destination. */
    public enum InventoryMode implements CyclingMode<InventoryMode> {
        /** Leave the adjacent inventory unused for Grinder drops. */
        DISABLED("D", 0xFF555555),
        /** Send queued Grinder drops to the adjacent inventory. */
        CATCH("C", 0xFFCC9933);

        private final String labelChar;
        private final int color;

        /** Creates the inventory-link display data for one mode.
         *
         * @param labelChar compact label shown on the link control
         * @param color ARGB color used for the mode
         */
        InventoryMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label drawn on the adjacent-module control.
         *
         * @return one-character mode label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the ARGB color used to draw this mode.
         *
         * @return mode display color
         */
        public int getColor() {
            return color;
        }

        /** Resolves a stored ordinal, treating invalid values as disabled.
         *
         * @param id saved enum ordinal
         * @return matching mode, or {@link #DISABLED} when the ordinal is invalid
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

    /** Selects whether an adjacent I/O Module contributes open processing faces. */
    public enum IoMode implements CyclingMode<IoMode> {
        /** Ignore open faces on the adjacent I/O Module. */
        DISABLED("D", 0xFF555555),
        /** Use open faces on the adjacent I/O Module as processing points. */
        ENABLED("E", 0xFF3366CC);

        private final String labelChar;
        private final int color;

        /** Creates the I/O-link display data for one mode.
         *
         * @param labelChar compact label shown on the link control
         * @param color ARGB color used for the mode
         */
        IoMode(String labelChar, int color) {
            this.labelChar = labelChar;
            this.color = color;
        }

        /** Returns the compact label drawn on the adjacent-module control.
         *
         * @return one-character mode label
         */
        public String getLabelChar() {
            return labelChar;
        }

        /** Returns the ARGB color used to draw this mode.
         *
         * @return mode display color
         */
        public int getColor() {
            return color;
        }

        /** Resolves a stored ordinal, treating invalid values as disabled.
         *
         * @param id saved enum ordinal
         * @return matching mode, or {@link #DISABLED} when the ordinal is invalid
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

    /** Operational states displayed in the Grinder module overlay. */
    public enum OperationalStatus {
        /** No processing action is currently active. */
        READY(0, "ready", 0xFF55CC55),
        /** A selected target is being processed. */
        PROCESSING(1, "processing", 0xFF55AAFF),
        /** Output delivery is waiting for catch storage to become available. */
        WAITING_FOR_CATCH(2, "waiting_for_catch", 0xFFFFAA33),
        /** The internal output buffer cannot accept more produced drops. */
        OUTPUT_BLOCKED(3, "output_blocked", 0xFFFF5555),
        /** No valid open processing face is available. */
        NO_OPEN_FACE(4, "no_open_face", 0xFF999999),
        /** Redstone control is preventing new processing. */
        REDSTONE_PAUSED(5, "redstone_paused", 0xFFAA66FF),
        /** No livestock or hostile target type is selected. */
        NO_TARGETS(6, "no_targets", 0xFF999999);

        private final int id;
        private final String translationKey;
        private final int color;

        /** Defines the persisted status ID and its screen presentation.
         *
         * @param id stable value written to the machine's synchronized status channel
         * @param translationKey translation suffix for the status label
         * @param color ARGB color for the status marker
         */
        OperationalStatus(int id, String translationKey, int color) {
            this.id = id;
            this.translationKey = translationKey;
            this.color = color;
        }

        /** Returns the stable numeric ID stored in the Grinder's status channel.
         *
         * @return status ID
         */
        public int getId() {
            return id;
        }

        /** Returns the translation suffix used to display this operating status.
         *
         * @return translation-key suffix
         */
        public String getTranslationKey() {
            return translationKey;
        }

        /** Returns the tint used for this status indicator.
         *
         * @return ARGB display color
         */
        public int getColor() {
            return color;
        }

        /** Resolves a stored status ID, defaulting unknown values to {@link #READY}.
         *
         * @param id stored status ID
         * @return matching status or {@link #READY} for an unknown ID
         */
        public static OperationalStatus fromId(int id) {
            for (OperationalStatus status : values()) {
                if (status.id == id) return status;
            }
            return READY;
        }
    }

    private final ModuleSetting<Integer> speciesMaskSetting = new ModuleSetting<>(SPECIES_MASK_SETTING_ID,
            Codec.INT,
            (stack, context) -> getSpeciesMask(stack),
            (stack, mask, context) -> mask >= 0 && (mask & ~ALL_SPECIES_MASK) == 0,
            (stack, mask, context) -> setSpeciesMask(stack, mask));
    private final ModuleSetting<Integer> attractionRangeSetting = new ModuleSetting<>(ATTRACTION_RANGE_SETTING_ID,
            Codec.INT,
            (stack, context) -> getAttractionRange(stack),
            (stack, range, context) -> range >= MIN_ATTRACTION_RANGE
                    && range <= Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get(),
            (stack, range, context) -> setAttractionRange(stack, range));
    private final ModuleSetting<Long> hostileTargetMaskSetting = new ModuleSetting<>(HOSTILE_TARGET_MASK_SETTING_ID,
            Codec.LONG,
            (stack, context) -> getHostileTargetMask(stack),
            (stack, mask, context) -> mask >= 0 && (mask & ~ALL_HOSTILE_TARGET_MASK) == 0,
            (stack, mask, context) -> setHostileTargetMask(stack, mask));
    private final ModuleSetting<Integer> adultKeepCountSetting = new ModuleSetting<>(ADULT_KEEP_COUNT_SETTING_ID,
            Codec.INT,
            (stack, context) -> getAdultsToKeep(stack),
            (stack, count, context) -> count >= 0 && count <= MAX_ADULT_KEEP_COUNT,
            (stack, count, context) -> setAdultsToKeep(stack, count));

    /** Creates the Grinder Module item.
     *
     * @param properties item properties supplied by registration
     */
    public GrinderModuleItem(Properties properties) {
        super(properties);
    }

    /** Returns the Grinder's inline configuration panel descriptor.
     *
     * @return the shared Grinder panel descriptor
     */
    @Override
    public ModulePanel getModulePanel() {
        return GrinderModulePanel.INSTANCE;
    }

    /** Resolves a setting ID to the validated setting owned by this module.
     *
     * @param id setting identifier to resolve
     * @return this module's matching setting, or the superclass result for an unknown ID
     */
    @Override
    public ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        if (SPECIES_MASK_SETTING_ID.equals(id)) return speciesMaskSetting;
        if (ATTRACTION_RANGE_SETTING_ID.equals(id)) return attractionRangeSetting;
        if (HOSTILE_TARGET_MASK_SETTING_ID.equals(id)) return hostileTargetMaskSetting;
        if (ADULT_KEEP_COUNT_SETTING_ID.equals(id)) return adultKeepCountSetting;
        return super.getModuleSetting(id);
    }

    /** Returns the validated setting used to synchronize this Grinder's livestock selection.
     *
     * @return livestock-selection setting
     */
    public ModuleSetting<Integer> getSpeciesMaskSetting() {
        return speciesMaskSetting;
    }

    /** Returns the validated setting used to synchronize this Grinder's livestock attraction range.
     *
     * @return attraction-range setting
     */
    public ModuleSetting<Integer> getAttractionRangeSetting() {
        return attractionRangeSetting;
    }

    /** Returns the validated setting used to synchronize this Grinder's hostile-mob selection.
     *
     * @return hostile-target setting
     */
    public ModuleSetting<Long> getHostileTargetMaskSetting() {
        return hostileTargetMaskSetting;
    }

    /** Returns the validated setting used to synchronize the per-species adult reserve.
     *
     * @return adult-reserve setting
     */
    public ModuleSetting<Integer> getAdultsToKeepSetting() {
        return adultKeepCountSetting;
    }

    /** Reads the enabled livestock bit mask; an unconfigured stack has no selected species.
     *
     * @param stack Grinder Module stack to inspect
     * @return mask of selected livestock species, restricted to supported species bits
     */
    public int getSpeciesMask(ItemStack stack) {
        CompoundTag tag = getCustomTag(stack, SPECIES_MASK_KEY);
        return tag.contains("Mask") ? tag.getInt("Mask") & ALL_SPECIES_MASK : 0;
    }

    /** Stores only supported livestock bits and updates the stack's configured appearance.
     *
     * @param stack Grinder Module stack to update
     * @param mask requested livestock selection bits
     */
    public void setSpeciesMask(ItemStack stack, int mask) {
        modifyCustomData(stack, SPECIES_MASK_KEY, tag -> tag.putInt("Mask", mask & ALL_SPECIES_MASK));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Checks whether a livestock species is selected for attraction and processing.
     *
     * @param stack Grinder Module stack to inspect
     * @param species livestock species to check
     * @return whether the species is selected
     */
    public boolean isSpeciesEnabled(ItemStack stack, Species species) {
        return (getSpeciesMask(stack) & species.getMask()) != 0;
    }

    /** Changes one livestock selection while preserving the other selected species.
     *
     * @param stack Grinder Module stack to update
     * @param species livestock species to change
     * @param enabled whether to select the species
     */
    public void setSpeciesEnabled(ItemStack stack, Species species, boolean enabled) {
        int mask = getSpeciesMask(stack);
        setSpeciesMask(stack, enabled ? mask | species.getMask() : mask & ~species.getMask());
    }

    /** Reads the hostile-target bit mask; hostile types are opt-in and default to none.
     *
     * @param stack Grinder Module stack to inspect
     * @return mask of selected hostile targets, restricted to supported target bits
     */
    public long getHostileTargetMask(ItemStack stack) {
        CompoundTag tag = getCustomTag(stack, HOSTILE_TARGET_MASK_KEY);
        return tag.contains("Mask") ? tag.getLong("Mask") & ALL_HOSTILE_TARGET_MASK : 0L;
    }

    /** Stores only recognized hostile-target bits and updates the stack's configured appearance.
     *
     * @param stack Grinder Module stack to update
     * @param mask requested hostile-target selection bits
     */
    public void setHostileTargetMask(ItemStack stack, long mask) {
        modifyCustomData(stack, HOSTILE_TARGET_MASK_KEY,
                tag -> tag.putLong("Mask", mask & ALL_HOSTILE_TARGET_MASK));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Checks whether a hostile mob type is selected for processing.
     *
     * @param stack Grinder Module stack to inspect
     * @param target hostile target type to check
     * @return whether the target is selected
     */
    public boolean isHostileTargetEnabled(ItemStack stack, HostileTarget target) {
        return (getHostileTargetMask(stack) & target.getMask()) != 0L;
    }

    /** Changes one hostile-target selection while preserving the other selected targets.
     *
     * @param stack Grinder Module stack to update
     * @param target hostile target type to change
     * @param enabled whether to select the target
     */
    public void setHostileTargetEnabled(ItemStack stack, HostileTarget target, boolean enabled) {
        long mask = getHostileTargetMask(stack);
        setHostileTargetMask(stack, enabled ? mask | target.getMask() : mask & ~target.getMask());
    }

    /**
     * Reads this module's attraction radius, bounded by the current server maximum.
     * An unset range follows the maximum so existing stacks inherit later config changes.
     *
     * @param stack Grinder Module stack to inspect
     * @return configured radius clamped to the supported minimum and server maximum
     */
    public int getAttractionRange(ItemStack stack) {
        int maximumRange = Math.max(MIN_ATTRACTION_RANGE, Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get());
        CompoundTag tag = getCustomTag(stack, ATTRACTION_RANGE_KEY);
        int range = tag.contains("Range") ? tag.getInt("Range") : maximumRange;
        return Math.clamp(range, MIN_ATTRACTION_RANGE, maximumRange);
    }

    /** Stores a per-module radius clamped to the minimum and current server maximum.
     *
     * @param stack Grinder Module stack to update
     * @param range requested radius
     */
    public void setAttractionRange(ItemStack stack, int range) {
        int maximumRange = Math.max(MIN_ATTRACTION_RANGE, Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get());
        modifyCustomData(stack, ATTRACTION_RANGE_KEY,
                tag -> tag.putInt("Range", Math.clamp(range, MIN_ATTRACTION_RANGE, maximumRange)));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Returns the minimum number of adult animals of each selected species to leave in range.
     *
     * @param stack Grinder Module stack to inspect
     * @return configured adult reserve, clamped to supported bounds
     */
    public int getAdultsToKeep(ItemStack stack) {
        CompoundTag tag = getCustomTag(stack, ADULT_KEEP_COUNT_KEY);
        return Math.clamp(tag.contains("Count") ? tag.getInt("Count") : DEFAULT_ADULT_KEEP_COUNT,
                0, MAX_ADULT_KEEP_COUNT);
    }

    /** Stores the per-species adult reserve, bounded to the supported settings range.
     *
     * @param stack Grinder Module stack to update
     * @param count requested number of adults to leave
     */
    public void setAdultsToKeep(ItemStack stack, int count) {
        modifyCustomData(stack, ADULT_KEEP_COUNT_KEY,
                tag -> tag.putInt("Count", Math.clamp(count, 0, MAX_ADULT_KEEP_COUNT)));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Returns the adjacent inventory mode, treating missing or invalid values as disabled.
     *
     * @param stack Grinder Module stack to inspect
     * @param direction direction of the adjacent module
     * @return configured mode for the link
     */
    public InventoryMode getInventoryMode(ItemStack stack, GridDirection direction) {
        CompoundTag modes = getCustomTag(stack, INVENTORY_MODES_KEY);
        return modes.contains(direction.nbtKey())
                ? InventoryMode.fromId(modes.getInt(direction.nbtKey())) : InventoryMode.DISABLED;
    }

    /** Stores the catch/disabled mode for the inventory module in the given grid direction.
     *
     * @param stack Grinder Module stack to update
     * @param direction direction of the adjacent module
     * @param mode mode to store
     */
    public void setInventoryMode(ItemStack stack, GridDirection direction, InventoryMode mode) {
        modifyCustomData(stack, INVENTORY_MODES_KEY, tag -> tag.putInt(direction.nbtKey(), mode.ordinal()));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /** Returns the adjacent I/O-link mode, treating missing or invalid values as disabled.
     *
     * @param stack Grinder Module stack to inspect
     * @param direction direction of the adjacent I/O Module
     * @return configured mode for the link
     */
    public IoMode getIoMode(ItemStack stack, GridDirection direction) {
        CompoundTag modes = getCustomTag(stack, IO_MODES_KEY);
        return modes.contains(direction.nbtKey())
                ? IoMode.fromId(modes.getInt(direction.nbtKey())) : IoMode.DISABLED;
    }

    /** Stores whether the I/O module in the given grid direction supplies processing faces.
     *
     * @param stack Grinder Module stack to update
     * @param direction direction of the adjacent I/O Module
     * @param mode mode to store
     */
    public void setIoMode(ItemStack stack, GridDirection direction, IoMode mode) {
        modifyCustomData(stack, IO_MODES_KEY, tag -> tag.putInt(direction.nbtKey(), mode.ordinal()));
        updateStackSize(stack, hasAnyConfig(stack));
    }

    /**
     * Loads the persistent item-drop queue from the module stack.
     *
     * @param stack Grinder module stack containing serialized buffer data
     * @param registries registry lookup used by item-stack deserialization
     * @return a fresh 27-slot handler populated from the stack, or an empty handler if no data exists
     */
    public static ItemStackHandler loadOutputBuffer(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(OUTPUT_BUFFER_SIZE);
        CompoundTag stored = getCustomTag(stack, OUTPUT_BUFFER_KEY);
        if (!stored.isEmpty()) handler.deserializeNBT(registries, stored);
        return handler;
    }

    /**
     * Serializes the current item-drop queue back onto the module stack.
     *
     * @param stack Grinder module stack that owns the queue
     * @param handler current internal output buffer
     * @param registries registry lookup used by item-stack serialization
     */
    public static void saveOutputBuffer(ItemStack stack, ItemStackHandler handler,
                                        HolderLookup.Provider registries) {
        CompoundTag serialized = handler.serializeNBT(registries);
        modifyCustomData(stack, OUTPUT_BUFFER_KEY, tag -> {
            for (String key : serialized.getAllKeys()) {
                tag.put(key, java.util.Objects.requireNonNull(serialized.get(key)).copy());
            }
        });
        updateStackSize(stack, true);
    }

    /** Returns the number of items waiting in the Grinder's persistent output queue.
     *
     * @param stack Grinder Module stack to inspect
     * @param registries registry lookup used to deserialize the queued item stacks
     * @return total item count across all output-buffer slots
     */
    public static int getQueuedOutputItemCount(ItemStack stack, HolderLookup.Provider registries) {
        ItemStackHandler handler = loadOutputBuffer(stack, registries);
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            count += handler.getStackInSlot(slot).getCount();
        }
        return count;
    }

    /**
     * Reports fullness of the Grinder's internal queued-drop buffer as its comparator output.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex slot containing the Grinder
     * @param moduleStack installed Grinder stack whose buffer is measured
     * @return comparator-style fullness signal from 0 to 15
     */
    @Override
    public int getComparatorOutputSignal(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                         int slotIndex, ItemStack moduleStack) {
        return IModuleAnalogOutput.getItemHandlerSignal(loadOutputBuffer(moduleStack, level.registryAccess()));
    }

    /** Uses a binary Observer signature for whether the output queue is occupied.
     *
     * <p>Changes to the queued count while it remains nonzero do not create a new state signature.
     *
     * @param level world containing the machine
     * @param pos machine position
     * @param blockEntity machine containing this module
     * @param slotIndex installed module slot
     * @param moduleStack Grinder stack whose queued output is observed
     * @return {@code 1} while queued items remain, otherwise {@code 0}
     */
    @Override
    public long getObserverStateSignature(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                          int slotIndex, ItemStack moduleStack) {
        return getComparatorOutputSignal(level, pos, blockEntity, slotIndex, moduleStack) > 0 ? 1L : 0L;
    }


    /**
     * @return whether the current redstone input satisfies the Grinder's configured control mode
     */
    @Override
    public boolean isRedstoneControlIndicatorActive(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                    int slotIndex) {
        return getRedstoneControlMode(stack).allowsSignal(getRedstoneControlSignal(stack, blockEntity, slotIndex));
    }

    /** Draws the current operational-state marker and queued-drop fullness bar in the machine screen. */
    @Override
    public void renderModuleStatusOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                          MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        if (blockEntity == null) return;
        OperationalStatus status = OperationalStatus.fromId(blockEntity.getModuleData(slotIndex, STATUS_CHANNEL));
        int backlog = Math.max(0, blockEntity.getModuleData(slotIndex, BACKLOG_CHANNEL));
        graphics.fill(slotX + 1, slotY + 10, slotX + 6, slotY + 15, 0xFF171717);
        graphics.fill(slotX + 2, slotY + 11, slotX + 5, slotY + 14, status.getColor());
        if (backlog > 0) {
            graphics.fill(slotX + 1, slotY + 15, slotX + 15, slotY + 16, 0xFF252525);
            int fillWidth = Math.max(1, Math.min(13, (backlog * 13 + OUTPUT_BUFFER_SIZE * 64 - 1)
                    / (OUTPUT_BUFFER_SIZE * 64)));
            graphics.fill(slotX + 1, slotY + 15, slotX + 1 + fillWidth, slotY + 16, 0xFFFFAA33);
        }
    }

    /** Lazily loads or creates the Grinder's persistent internal output buffer.
     *
     * @param blockEntity machine containing the module
     * @param slotIndex module slot in the machine grid
     * @param stack installed Grinder Module stack
     * @param registries registry lookup used to load and save queued item stacks
     * @return the machine-cached output buffer
     */
    public ItemStackHandler getOrCreateOutputBuffer(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                                     ItemStack stack, HolderLookup.Provider registries) {
        return blockEntity.getOrCreateModuleInventoryHandler(slotIndex, stack, OUTPUT_BUFFER_SIZE, registries,
                moduleStack -> loadOutputBuffer(moduleStack, registries),
                (moduleStack, handler) -> saveOutputBuffer(moduleStack, handler, registries));
    }

    /**
     * Processes at most one eligible mob when a configured open face is reached, a catch link exists,
     * and the previous queue is empty. Livestock are attracted; hostile targets must be brought to the face
     * by the player's farm.
     */
    @Override
    public void tickModule(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                           int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)
                || serverLevel.getGameTime() % Config.Machine.GRINDER_TICK_RATE.get() != 0) return;

        List<GrindPoint> grindPoints = findGrindPoints(serverLevel, pos, blockEntity, slotIndex, stack);
        List<Animal> nearbyAnimals = grindPoints.isEmpty()
                ? List.of() : findNearbyAnimals(serverLevel, pos, getAttractionRange(stack));
        if (!grindPoints.isEmpty()) {
            stopUnselectedAnimalsEnRoute(nearbyAnimals, grindPoints, stack);
            stopAnimalsAtReserve(nearbyAnimals, grindPoints, stack);
        }

        ItemStackHandler outputBuffer = getOrCreateOutputBuffer(
                blockEntity, slotIndex, stack, serverLevel.registryAccess());
        List<Integer> catchSlots = findCatchSlots(blockEntity, slotIndex, stack);
        if (!isBufferEmpty(outputBuffer) || catchSlots.isEmpty()) return;

        if (grindPoints.isEmpty()) return;

        List<Animal> eligibleAnimals = nearbyAnimals.stream()
                .filter(animal -> !animal.isBaby() && isSpeciesEnabled(stack, animal))
                .filter(animal -> hasAdultsAboveReserve(animal, nearbyAnimals, stack))
                .toList();

        for (GrindPoint point : grindPoints) {
            Animal readyAnimal = eligibleAnimals.stream()
                    .filter(animal -> isAtGrindPoint(animal, point))
                    .min(Comparator.comparingDouble(animal -> point.distanceToSqr(animal.position())))
                    .orElse(null);
            if (readyAnimal != null) {
                processMob(serverLevel, readyAnimal, outputBuffer);
                updateOperationalStatus(blockEntity, slotIndex, OperationalStatus.PROCESSING, outputBuffer);
                return;
            }
        }

        Animal target = eligibleAnimals.stream()
                .min(Comparator.comparingDouble(animal -> closestGrindPoint(animal, grindPoints)
                        .distanceToSqr(animal.position())))
                .orElse(null);
        Mob readyHostile = findHostileAtGrindPoints(serverLevel, grindPoints, stack);
        if (readyHostile != null) {
            processMob(serverLevel, readyHostile, outputBuffer);
            updateOperationalStatus(blockEntity, slotIndex, OperationalStatus.PROCESSING, outputBuffer);
            return;
        }
        if (hasAnimalEnRoute(eligibleAnimals, grindPoints) || target == null) return;

        BlockPos targetPos = closestGrindPoint(target, grindPoints).position();
        target.getNavigation().moveTo(targetPos.getX() + 0.5D, targetPos.getY(),
                targetPos.getZ() + 0.5D, PATH_SPEED);
    }

    /** Flushes queued drops and refreshes status even when processing is paused by redstone. */
    @Override
    public void tickModuleInput(Level level, BlockPos pos, MachineFrameworkBlockEntity blockEntity,
                                int slotIndex, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel)
                || serverLevel.getGameTime() % Config.Machine.GRINDER_TICK_RATE.get() != 0) return;

        ItemStackHandler outputBuffer = getOrCreateOutputBuffer(
                blockEntity, slotIndex, stack, serverLevel.registryAccess());
        List<Integer> catchSlots = findCatchSlots(blockEntity, slotIndex, stack);
        if (!isBufferEmpty(outputBuffer) && !catchSlots.isEmpty()) {
            flushOutputBuffer(blockEntity, slotIndex, outputBuffer, catchSlots.get(0));
        }

        List<GrindPoint> grindPoints = findGrindPoints(serverLevel, pos, blockEntity, slotIndex, stack);
        if (!isRedstoneControlSatisfied(stack, blockEntity, slotIndex) && !grindPoints.isEmpty()) {
            stopAnimalsEnRoute(findNearbyAnimals(serverLevel, pos, getAttractionRange(stack)), grindPoints, stack);
        }

        OperationalStatus status;
        if (catchSlots.isEmpty()) {
            status = OperationalStatus.WAITING_FOR_CATCH;
        } else if (!isBufferEmpty(outputBuffer)) {
            status = OperationalStatus.OUTPUT_BLOCKED;
        } else if (!isRedstoneControlSatisfied(stack, blockEntity, slotIndex)) {
            status = OperationalStatus.REDSTONE_PAUSED;
        } else if (grindPoints.isEmpty()) {
            status = OperationalStatus.NO_OPEN_FACE;
        } else if (getSpeciesMask(stack) == 0 && getHostileTargetMask(stack) == 0) {
            status = OperationalStatus.NO_TARGETS;
        } else {
            status = OperationalStatus.READY;
        }
        updateOperationalStatus(blockEntity, slotIndex, status, outputBuffer);
    }

    /**
     * Kills one mob as a fake-player attack while scoping the drop event capture to this exact entity.
     * Experience remains handled by the normal world drop path.
     */
    private void processMob(ServerLevel level, Mob mob, ItemStackHandler outputBuffer) {
        DropCaptureContext previous = ACTIVE_DROP_CAPTURE.get();
        ACTIVE_DROP_CAPTURE.set(new DropCaptureContext(mob, outputBuffer));
        try {
            var grinderPlayer = FakePlayerFactory.getMinecraft(level);
            mob.hurt(level.damageSources().playerAttack(grinderPlayer), mob.getMaxHealth() + 1.0F);
        } finally {
            if (previous == null) ACTIVE_DROP_CAPTURE.remove();
            else ACTIVE_DROP_CAPTURE.set(previous);
        }
    }

    /**
     * Captures drops only for the mob currently being killed by this module.
     * If all drops do not fit in a temporary buffer, leaves the event untouched so nothing is lost.
     *
     * @param event living-entity drop event dispatched for the killed entity
     */
    public static void captureDrops(LivingDropsEvent event) {
        DropCaptureContext context = ACTIVE_DROP_CAPTURE.get();
        if (context == null || event.isCanceled() || event.getEntity() != context.target) return;

        ItemStackHandler staged = new ItemStackHandler(OUTPUT_BUFFER_SIZE);
        for (ItemEntity drop : event.getDrops()) {
            ItemStack item = drop.getItem();
            if (item.isEmpty()) continue;
            ItemStack remainder = item.copy();
            for (int slot = 0; slot < staged.getSlots() && !remainder.isEmpty(); slot++) {
                remainder = staged.insertItem(slot, remainder, false);
            }
            if (!remainder.isEmpty()) {
                return;
            }
        }

        for (int slot = 0; slot < OUTPUT_BUFFER_SIZE; slot++) {
            ItemStack item = staged.getStackInSlot(slot);
            if (!item.isEmpty()) context.outputBuffer.setStackInSlot(slot, item);
        }
        event.getDrops().clear();
        event.setCanceled(true);
    }

    /** Draws the Grinder-specific module-slot texture behind its configuration controls.
     *
     * @param graphics screen graphics
     * @param slot displayed module slot
     * @param stack Grinder Module stack
     * @param blockEntity machine containing the module
     */
    @Override
    public void renderModuleOverlay(GuiGraphics graphics, Slot slot, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity) {
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PraeteritumFuturumMod.MODID,
                        "textures/gui/container/grinder_module_overlay.png"),
                slot.x, slot.y, 0.0F, 0.0F, 16, 16, 16, 16);
    }

    /** Indicates that this module uses an inline panel instead of a separate configuration screen.
     *
     * @return always {@code true}
     */
    @Override
    public boolean opensInlineOverlay() {
        return true;
    }

    /** Lists the neighboring module families supported by Grinder links.
     *
     * @return Inventory and I/O module families
     */
    @Override
    public List<AdjacentModuleType> getAllowedAdjacentModuleTypes() {
        return List.of(AdjacentModuleType.INVENTORY, AdjacentModuleType.IO);
    }

    /** Checks whether either inventory routing or I/O processing-face routing is enabled in a direction.
     *
     * @param stack Grinder Module stack
     * @param direction neighboring grid direction
     * @return whether that direction stores a non-disabled link mode
     */
    @Override
    public boolean isDirectionConfigured(ItemStack stack, GridDirection direction) {
        return getInventoryMode(stack, direction) != InventoryMode.DISABLED
                || getIoMode(stack, direction) != IoMode.DISABLED;
    }

    /** Disables both supported link modes for the selected direction.
     *
     * @param stack Grinder Module stack to update
     * @param direction neighboring grid direction to clear
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     */
    @Override
    public void resetDirection(ItemStack stack, GridDirection direction,
                               MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        setInventoryMode(stack, direction, InventoryMode.DISABLED);
        setIoMode(stack, direction, IoMode.DISABLED);
    }

    /** Resets the direction using the same operation as {@link #resetDirection}.
     *
     * @param stack Grinder Module stack to update
     * @param direction neighboring grid direction to clear
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     */
    @Override
    public void resetDirectionMode(ItemStack stack, GridDirection direction,
                                   MachineFrameworkBlockEntity blockEntity, int slotIndex) {
        resetDirection(stack, direction, blockEntity, slotIndex);
    }

    /** Cycles the link mode for the module family currently adjacent in this direction.
     *
     * <p>Shift reverses the cycle; directions without an adjacent Inventory or I/O Module are unchanged.
     *
     * @param stack Grinder Module stack to update
     * @param direction neighboring grid direction
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param shiftHeld whether to cycle backward
     */
    @Override
    public void toggleDirectionMode(ItemStack stack, GridDirection direction,
                                    MachineFrameworkBlockEntity blockEntity, int slotIndex, boolean shiftHeld) {
        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (adjacentType == AdjacentModuleType.INVENTORY) {
            InventoryMode mode = getInventoryMode(stack, direction);
            setInventoryMode(stack, direction, shiftHeld ? mode.previous() : mode.next());
        } else if (adjacentType == AdjacentModuleType.IO) {
            IoMode mode = getIoMode(stack, direction);
            setIoMode(stack, direction, shiftHeld ? mode.previous() : mode.next());
        }
    }

    /** Handles clicks on adjacent-link controls and sends the selected direction change to the server.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Grinder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @param minecraft client instance used for input and click feedback
     */
    @Override
    public void handleCustomClick(double mouseX, double mouseY, int slotX, int slotY, ItemStack stack,
                                  MachineFrameworkBlockEntity blockEntity, int slotIndex, Minecraft minecraft) {
        if (isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)) return;
        validateAndSyncDirectionConfig(stack, blockEntity, slotIndex);
        GridDirection direction = getClickedDirection(
                slotX, slotY, mouseX, mouseY, slotIndex, blockEntity.getGridRows());
        if (direction == null) return;
        AdjacentModuleType adjacentType = getAdjacentModuleType(blockEntity, slotIndex, direction);
        if (adjacentType != AdjacentModuleType.INVENTORY && adjacentType != AdjacentModuleType.IO) return;

        boolean shiftHeld = isShiftHeld();
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        toggleDirectionMode(stack, direction, blockEntity, slotIndex, shiftHeld);
        PacketDistributor.sendToServer(new ServerboundToggleModuleDirectionPacket(
                slotIndex, direction, blockEntity.getBlockPos(), shiftHeld));
    }

    /** Checks the module slot, four link controls, and close control for overlay hit testing.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @return whether the pointer is over an interactive part of the overlay
     */
    @Override
    public boolean isInsideOverlay(double mouseX, double mouseY, int slotX, int slotY) {
        return isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)
                || isAnyDirectionButtonAt(mouseX, mouseY, slotX, slotY)
                || isCloseButton(mouseX, mouseY, slotX, slotY);
    }

    /** Shows link-mode controls for adjacent Inventory and I/O Modules, plus the center settings control.
     *
     * @param graphics screen graphics
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Grinder Module stack whose modes are displayed
     * @param blockEntity machine containing the module
     * @param font font used for labels
     */
    @Override
    public void renderCustomOverlay(GuiGraphics graphics, int slotX, int slotY, ItemStack stack,
                                    MachineFrameworkBlockEntity blockEntity, Font font) {
        int slotIndex = getOverlaySlotIndex();
        GridDirection[] directions = {GridDirection.UP, GridDirection.DOWN, GridDirection.LEFT, GridDirection.RIGHT};
        int centerX = slotX + 8;
        int[] buttonX = {centerX, centerX, slotX - 10, slotX + 26};
        int[] buttonY = {slotY - 10, slotY + 26, slotY + 8, slotY + 8};
        for (int i = 0; i < directions.length; i++) {
            GridDirection direction = directions[i];
            if (slotIndex >= 0 && !hasAdjacentSlotStatic(slotIndex, direction)) continue;
            AdjacentModuleType adjacentType = slotIndex >= 0
                    ? getAdjacentModuleType(blockEntity, slotIndex, direction) : AdjacentModuleType.NONE;
            if (adjacentType == AdjacentModuleType.INVENTORY) {
                InventoryMode mode = getInventoryMode(stack, direction);
                drawGrinderButton(graphics, font, buttonX[i], buttonY[i], mode.getColor(), mode.getLabelChar());
            } else if (adjacentType == AdjacentModuleType.IO) {
                IoMode mode = getIoMode(stack, direction);
                drawGrinderButton(graphics, font, buttonX[i], buttonY[i], mode.getColor(), mode.getLabelChar());
            } else {
                drawGrinderButton(graphics, font, buttonX[i], buttonY[i],
                        InventoryMode.DISABLED.getColor(), InventoryMode.DISABLED.getLabelChar());
            }
        }
        drawGrinderCenterButton(graphics, font, slotX, slotY, stack);
        drawCloseButton(graphics, font, slotX, slotY);
    }

    /** Builds the machine overview summary from configured links and target selections.
     *
     * @param stack Grinder Module stack to summarize
     * @return localized summary lines for links and enabled livestock/hostile targets
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(getConfiguredDirectionSummary(stack));
        tooltip.add(Component.translatable("module.praeteritum_futurum.grinder_module.species.enabled_count",
                Integer.bitCount(getSpeciesMask(stack)), Species.values().length)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("module.praeteritum_futurum.grinder_module.hostile.enabled_count",
                Long.bitCount(getHostileTargetMask(stack)), HostileTarget.values().length)
                .withStyle(ChatFormatting.GRAY));
        return tooltip;
    }

    /** Adds the current queued-item count to the static Grinder overview when machine context is available.
     *
     * @param stack Grinder Module stack to summarize
     * @param blockEntity machine containing the module, if available
     * @param slotIndex installed module slot
     * @return overview lines, including queued items when registry access is available
     */
    @Override
    public List<Component> getMachineOverviewTooltip(ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                     int slotIndex) {
        List<Component> tooltip = new ArrayList<>(getMachineOverviewTooltip(stack));
        if (blockEntity != null && blockEntity.getLevel() != null) {
            tooltip.add(Component.translatable("tooltip.praeteritum_futurum.module_status.queued_items",
                    getQueuedOutputItemCount(stack, blockEntity.getLevel().registryAccess())
            ).withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }

    /** Describes the clicked module slot or the adjacent link mode under the pointer.
     *
     * @param mouseX pointer X coordinate
     * @param mouseY pointer Y coordinate
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Grinder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return tooltip lines for the target under the pointer, or an empty list when none applies
     */
    @Override
    public List<Component> getCustomOverlayTooltip(double mouseX, double mouseY, int slotX, int slotY,
                                                   ItemStack stack, MachineFrameworkBlockEntity blockEntity,
                                                   int slotIndex) {
        if (isWithinBounds(mouseX, mouseY, slotX, slotY, 16, 16)) {
            return List.of(Component.translatable("module.praeteritum_futurum.grinder_module.species.click_hint")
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
                            Component.translatable("module.praeteritum_futurum.grinder_module.io_mode."
                                    + mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()),
                    Component.translatable("module.praeteritum_futurum.grinder_module.io_mode."
                            + mode.name().toLowerCase(java.util.Locale.ROOT) + ".description")
                            .withStyle(ChatFormatting.GRAY),
                    tooltipHint("tooltip.praeteritum_futurum.cycle_hint"));
        }
        if (adjacentType != AdjacentModuleType.INVENTORY) {
            return List.of(
                    Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                            gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.praeteritum_futurum.no_compatible_adjacent_module")
                            .withStyle(ChatFormatting.RED));
        }
        InventoryMode mode = getInventoryMode(stack, direction);
        return List.of(
                Component.translatable("tooltip.praeteritum_futurum.grid_direction_connection",
                        gridDirectionName(direction)).withStyle(ChatFormatting.AQUA),
                tooltipValue("tooltip.praeteritum_futurum.label.inventory_mode",
                        Component.translatable("module.praeteritum_futurum.grinder_module.inventory_mode."
                                + mode.name().toLowerCase(java.util.Locale.ROOT)), mode.getColor()),
                Component.translatable("module.praeteritum_futurum.grinder_module.inventory_mode."
                        + mode.name().toLowerCase(java.util.Locale.ROOT) + ".description")
                        .withStyle(ChatFormatting.GRAY),
                tooltipHint("tooltip.praeteritum_futurum.cycle_hint"));
    }

    /** Shows catch-output links and enabled I/O processing-face links in the machine overview.
     *
     * @param stack Grinder Module stack
     * @param blockEntity machine containing the module
     * @param slotIndex installed module slot
     * @return directional indicators for configured adjacent links
     */
    @Override
    public List<ModuleFlowIndicator> getModuleFlowIndicators(ItemStack stack,
                                                              MachineFrameworkBlockEntity blockEntity,
                                                              int slotIndex) {
        if (blockEntity == null || slotIndex < 0 || slotIndex >= blockEntity.getGridSize()) return List.of();
        List<ModuleFlowIndicator> indicators = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacentSlot = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacentSlot < 0) continue;
            ItemStack adjacent = blockEntity.getModuleHandler().getStackInSlot(adjacentSlot);
            if (adjacent.is(ModItems.INVENTORY_MODULE.get())
                    && getInventoryMode(stack, direction) == InventoryMode.CATCH) {
                indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.OUT_OF_MODULE,
                        ModuleFlowIndicator.Shape.ARROW, InventoryMode.CATCH.getColor()));
            } else if (adjacent.getItem() instanceof IoModuleItem
                    && getIoMode(stack, direction) == IoMode.ENABLED) {
                indicators.add(new ModuleFlowIndicator(direction, ModuleFlowIndicator.FlowDirection.NONE,
                        ModuleFlowIndicator.Shape.EFFECT_LINK, IoMode.ENABLED.getColor()));
            }
        }
        return indicators;
    }

    /** Returns the maximum number of linked catch inventories this Grinder drains into.
     *
     * @return currently supported linked catch-inventory limit
     */
    public int getMaxCatchSlots() {
        return 1;
    }

    /** Builds active {@code CATCH} inventory links, up to the configured catch-slot limit. */
    private List<Integer> findCatchSlots(MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        List<Integer> slots = new ArrayList<>();
        for (GridDirection direction : GridDirection.VALUES) {
            int adjacent = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacent >= 0 && getInventoryMode(stack, direction) == InventoryMode.CATCH
                    && blockEntity.getModuleHandler().getStackInSlot(adjacent).is(ModItems.INVENTORY_MODULE.get())) {
                slots.add(adjacent);
                if (slots.size() >= getMaxCatchSlots()) break;
            }
        }
        return slots;
    }

    /** Finds collision-free world positions exposed by enabled adjacent I/O Modules' {@code OPEN} faces. */
    private List<GrindPoint> findGrindPoints(ServerLevel level, BlockPos pos,
                                             MachineFrameworkBlockEntity blockEntity, int slotIndex, ItemStack stack) {
        Direction machineFacing = blockEntity.getBlockState().getValue(MachineFrameworkBlock.FACING);
        ItemStackHandler modules = blockEntity.getModuleHandler();
        List<GrindPoint> points = new ArrayList<>();
        Set<BlockPos> positions = new HashSet<>();
        for (GridDirection direction : GridDirection.VALUES) {
            if (getIoMode(stack, direction) != IoMode.ENABLED) continue;
            int adjacent = direction.getAdjacentSlotIndex(slotIndex, blockEntity.getGridRows());
            if (adjacent < 0) continue;
            ItemStack ioStack = modules.getStackInSlot(adjacent);
            if (!(ioStack.getItem() instanceof IoModuleItem ioModule)) continue;
            for (Map.Entry<RelativeSide, IoModuleItem.FaceMode> entry : ioModule.getFaceModes(ioStack).entrySet()) {
                IoModuleItem.FaceMode mode = entry.getValue();
                if (mode != IoModuleItem.FaceMode.OPEN) continue;
                BlockPos point = pos.relative(entry.getKey().toWorldDirection(machineFacing));
                if (positions.add(point)
                        && level.getBlockState(point).getCollisionShape(level, point).isEmpty()) {
                    points.add(new GrindPoint(point));
                }
            }
        }
        return points;
    }

    /**
     * Moves queued stacks into the linked catch inventory, preserving any remainder and respecting Filters.
     */
    private void flushOutputBuffer(MachineFrameworkBlockEntity blockEntity, int grinderSlot,
                                   ItemStackHandler outputBuffer, int catchSlot) {
        ItemStackHandler machineInventory = blockEntity.getInventoryHandler();
        for (int bufferSlot = 0; bufferSlot < outputBuffer.getSlots(); bufferSlot++) {
            ItemStack pending = outputBuffer.getStackInSlot(bufferSlot);
            if (pending.isEmpty() || FilterModuleItem.isItemBlockedByFilters(
                    blockEntity, pending, grinderSlot, catchSlot)) continue;
            ItemStack remainder = machineInventory.insertItem(catchSlot, pending.copy(), false);
            outputBuffer.setStackInSlot(bufferSlot, remainder);
        }
    }

    /** @return whether the internal drop queue contains no stacks */
    private boolean isBufferEmpty(ItemStackHandler buffer) {
        for (int i = 0; i < buffer.getSlots(); i++) {
            if (!buffer.getStackInSlot(i).isEmpty()) return false;
        }
        return true;
    }

    /** Checks whether an eligible animal already has an active navigation path to a processing point. */
    private boolean hasAnimalEnRoute(List<Animal> animals, List<GrindPoint> points) {
        for (Animal animal : animals) {
            var path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && points.stream().anyMatch(point -> point.position().equals(path.getTarget()))) return true;
        }
        return false;
    }

    /** @return whether the mob is close enough to be processed at this point */
    private boolean isAtGrindPoint(Mob mob, GrindPoint point) {
        return point.distanceToSqr(mob.position()) <= PROCESSING_DISTANCE_SQR;
    }

    /** Selects the nearest processing point; callers must provide a non-empty list. */
    private GrindPoint closestGrindPoint(Mob mob, List<GrindPoint> points) {
        return points.stream().min(Comparator.comparingDouble(point -> point.distanceToSqr(mob.position())))
                .orElseThrow();
    }

    /** Finds the nearest selected hostile mob already within processing distance of an open face. */
    private Mob findHostileAtGrindPoints(ServerLevel level, List<GrindPoint> points, ItemStack stack) {
        List<Mob> candidates = new ArrayList<>();
        for (GrindPoint point : points) {
            candidates.addAll(level.getEntitiesOfClass(Mob.class, new AABB(point.position()).inflate(2.0D))
                    .stream()
                    .filter(Mob::isAlive)
                    .filter(mob -> isHostileTargetEnabled(stack, mob))
                    .filter(mob -> isAtGrindPoint(mob, point))
                    .toList());
        }
        return candidates.stream()
                .min(Comparator.comparingDouble(mob -> closestGrindPoint(mob, points)
                        .distanceToSqr(mob.position())))
                .orElse(null);
    }

    /** Tests whether a supported animal type is selected on this Grinder.
     *
     * @param stack Grinder Module stack
     * @param animal animal to classify
     * @return whether the matching supported species is enabled; false for unsupported animals
     */
    private boolean isSpeciesEnabled(ItemStack stack, Animal animal) {
        for (Species species : Species.values()) {
            if (species.matches(animal)) return isSpeciesEnabled(stack, species);
        }
        return false;
    }

    /** Checks whether the nearby adult count for the candidate's species strictly exceeds its reserve.
     *
     * @param candidate animal whose species reserve is checked
     * @param nearbyAnimals animals in the current attraction-radius scan
     * @param stack Grinder Module stack containing the reserve setting
     * @return whether that species has more adults nearby than the configured keep count
     */
    private boolean hasAdultsAboveReserve(Animal candidate, List<Animal> nearbyAnimals, ItemStack stack) {
        Species candidateSpecies = findSpecies(candidate);
        if (candidateSpecies == null) return false;
        long adultCount = nearbyAnimals.stream()
                .filter(animal -> !animal.isBaby() && candidateSpecies.matches(animal))
                .count();
        return adultCount > getAdultsToKeep(stack);
    }

    /** Resolves an animal to the supported livestock species used by Grinder settings.
     *
     * @param animal animal to classify
     * @return matching species, or {@code null} when the animal is unsupported
     */
    private Species findSpecies(Animal animal) {
        for (Species species : Species.values()) {
            if (species.matches(animal)) return species;
        }
        return null;
    }

    /** Tests whether a mob's exact entity type is a selected supported hostile target.
     *
     * @param stack Grinder Module stack
     * @param mob mob to classify
     * @return whether its supported target is enabled; false for unlisted types
     */
    private boolean isHostileTargetEnabled(ItemStack stack, Mob mob) {
        for (HostileTarget target : HostileTarget.values()) {
            if (target.matches(mob)) return isHostileTargetEnabled(stack, target);
        }
        return false;
    }

    /** Returns loaded, live animals within the configured spherical attraction radius. */
    private List<Animal> findNearbyAnimals(ServerLevel level, BlockPos pos, int range) {
        double rangeSqr = range * range;
        return level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(range))
                .stream()
                .filter(Animal::isAlive)
                .filter(animal -> animal.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D,
                        pos.getZ() + 0.5D) <= rangeSqr)
                .toList();
    }

    /** Checks whether an animal belongs to one of the selectable livestock species.
     *
     * @param animal animal to classify
     * @return whether a supported species matches
     */
    private boolean isSupportedSpecies(Animal animal) {
        for (Species species : Species.values()) {
            if (species.matches(animal)) return true;
        }
        return false;
    }

    /** Stops supported adults of unselected species whose active path ends at a Grinder point.
     *
     * @param animals nearby animals considered during this tick
     * @param grindPoints valid processing points
     * @param stack Grinder Module stack containing species selection
     */
    private void stopUnselectedAnimalsEnRoute(List<Animal> animals, List<GrindPoint> grindPoints, ItemStack stack) {
        for (Animal animal : animals) {
            if (animal.isBaby() || !isSupportedSpecies(animal) || isSpeciesEnabled(stack, animal)) continue;
            var path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && grindPoints.stream().anyMatch(point -> point.position().equals(path.getTarget()))) {
                animal.getNavigation().stop();
            }
        }
    }

    /** Stops selected adult livestock already navigating to one of the supplied processing points.
     *
     * @param animals nearby animals considered during this tick
     * @param grindPoints valid processing points
     * @param stack Grinder Module stack containing species selection
     */
    private void stopAnimalsEnRoute(List<Animal> animals, List<GrindPoint> grindPoints, ItemStack stack) {
        for (Animal animal : animals) {
            if (animal.isBaby() || !isSpeciesEnabled(stack, animal)) continue;
            var path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && grindPoints.stream().anyMatch(point -> point.position().equals(path.getTarget()))) {
                animal.getNavigation().stop();
            }
        }
    }

    /** Stops selected adults en route when their species has reached its configured keep count.
     *
     * @param animals nearby animals used to count adults by species
     * @param grindPoints valid processing points
     * @param stack Grinder Module stack containing species and reserve settings
     */
    private void stopAnimalsAtReserve(List<Animal> animals, List<GrindPoint> grindPoints, ItemStack stack) {
        for (Animal animal : animals) {
            if (animal.isBaby() || !isSpeciesEnabled(stack, animal)
                    || hasAdultsAboveReserve(animal, animals, stack)) continue;
            var path = animal.getNavigation().getPath();
            if (path != null && animal.getNavigation().isInProgress()
                    && grindPoints.stream().anyMatch(point -> point.position().equals(path.getTarget()))) {
                animal.getNavigation().stop();
            }
        }
    }

    /** Publishes status and queued item count through the module's synchronized display channels. */
    private void updateOperationalStatus(MachineFrameworkBlockEntity blockEntity, int slotIndex,
                                         OperationalStatus status, ItemStackHandler outputBuffer) {
        blockEntity.setModuleData(slotIndex, STATUS_CHANNEL, status.getId());
        blockEntity.setModuleData(slotIndex, BACKLOG_CHANNEL, getBufferedItemCount(outputBuffer));
    }

    /** Counts item quantities, rather than occupied slots, for the Grinder backlog display. */
    private int getBufferedItemCount(ItemStackHandler outputBuffer) {
        int itemCount = 0;
        for (int slot = 0; slot < outputBuffer.getSlots(); slot++) {
            itemCount += outputBuffer.getStackInSlot(slot).getCount();
        }
        return itemCount;
    }

    /** Checks whether any target, range, reserve, or adjacent-link setting has been stored.
     *
     * @param stack Grinder Module stack to inspect
     * @return whether the module should be represented as configured
     */
    private boolean hasAnyConfig(ItemStack stack) {
        if (getSpeciesMask(stack) != 0 || getHostileTargetMask(stack) != 0
                || getCustomTag(stack, ATTRACTION_RANGE_KEY).contains("Range")
                || getCustomTag(stack, ADULT_KEEP_COUNT_KEY).contains("Count")) {
            return true;
        }
        for (GridDirection direction : GridDirection.VALUES) {
            if (getInventoryMode(stack, direction) != InventoryMode.DISABLED
                    || getIoMode(stack, direction) != IoMode.DISABLED) return true;
        }
        return false;
    }

    /** Draws a bordered directional link control with its mode color and one-character label.
     *
     * @param graphics screen graphics
     * @param font font used for the label
     * @param x control center X coordinate
     * @param y control center Y coordinate
     * @param color mode fill color
     * @param label compact link-mode label
     */
    private void drawGrinderButton(GuiGraphics graphics, Font font, int x, int y, int color, String label) {
        graphics.fill(x - 8, y - 8, x + 8, y + 8, 0xFF888888);
        graphics.fill(x - 7, y - 7, x + 7, y + 7, color);
        graphics.drawCenteredString(font, label, x, y - 4, 0xFFFFFFFF);
    }

    /** Draws the center configuration control, highlighting selected targets and target-related settings.
     *
     * <p>Directional link modes do not affect this highlight.
     *
     * @param graphics screen graphics
     * @param font font used for the center label
     * @param slotX module slot screen X coordinate
     * @param slotY module slot screen Y coordinate
     * @param stack Grinder Module stack supplying the target configuration
     */
    private void drawGrinderCenterButton(GuiGraphics graphics, Font font, int slotX, int slotY, ItemStack stack) {
        boolean configured = getSpeciesMask(stack) != 0
                || getHostileTargetMask(stack) != 0
                || getCustomTag(stack, ATTRACTION_RANGE_KEY).contains("Range")
                || getCustomTag(stack, ADULT_KEEP_COUNT_KEY).contains("Count");
        int background = configured ? 0xFF4466AA : 0xFF666666;
        int border = configured ? 0xFF88AAFF : 0xFF999999;
        graphics.fill(slotX, slotY, slotX + 16, slotY + 16, background);
        graphics.fill(slotX, slotY, slotX + 16, slotY + 1, border);
        graphics.fill(slotX, slotY, slotX + 1, slotY + 16, border);
        graphics.fill(slotX, slotY + 15, slotX + 16, slotY + 16, 0xFF333333);
        graphics.fill(slotX + 15, slotY, slotX + 16, slotY + 16, 0xFF333333);
        graphics.drawCenteredString(font, "G", slotX + 8, slotY + 4, 0xFFFFFFFF);
    }

    private record GrindPoint(BlockPos position) {
        /** Measures squared distance to the center of this processing-point block.
         *
         * @param location world-space position to measure
         * @return squared Euclidean distance to the block center
         */
        private double distanceToSqr(Vec3 location) {
            return location.distanceToSqr(position.getX() + 0.5D, position.getY() + 0.5D,
                    position.getZ() + 0.5D);
        }
    }

    private static final class DropCaptureContext {
        private final Mob target;
        private final ItemStackHandler outputBuffer;

        /** Creates the event-scoped destination used to capture one mob's drops.
         *
         * @param target mob whose drops are being redirected
         * @param outputBuffer Grinder queue receiving those drops
         */
        private DropCaptureContext(Mob target, ItemStackHandler outputBuffer) {
            this.target = target;
            this.outputBuffer = outputBuffer;
        }
    }
}