package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.ModuleObserverEvents;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FeederModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

/** GameTests for Feeder configuration, livestock behavior, and resource routing. */
@PrefixGameTestTemplate(false)
public class FeederModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int FEEDER_SLOT = 13;
    private static final int TEST_ATTRACTION_RANGE = 7;

    /** Creates the GameTest suite instance. */
    public FeederModuleGameTests() {
    }

    /** Checks that inventory and I/O link settings are stored per stack and default to disabled.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederLinksAreStoredPerModuleAndDefaultDisabled(GameTestHelper helper) {
        ItemStack firstFeeder = new ItemStack(ModItems.FEEDER_MODULE.get());
        ItemStack secondFeeder = new ItemStack(ModItems.FEEDER_MODULE.get());
        FeederModuleItem feederModule = (FeederModuleItem) firstFeeder.getItem();
        feederModule.setInventoryMode(firstFeeder, GridDirection.LEFT, FeederModuleItem.InventoryMode.FOOD);
        feederModule.setIoMode(firstFeeder, GridDirection.RIGHT, FeederModuleItem.IoMode.ENABLED);

        if (feederModule.getInventoryMode(firstFeeder, GridDirection.LEFT) != FeederModuleItem.InventoryMode.FOOD
                || feederModule.getInventoryMode(secondFeeder, GridDirection.LEFT)
                != FeederModuleItem.InventoryMode.DISABLED
                || feederModule.getIoMode(firstFeeder, GridDirection.RIGHT) != FeederModuleItem.IoMode.ENABLED
                || feederModule.getIoMode(secondFeeder, GridDirection.RIGHT) != FeederModuleItem.IoMode.DISABLED) {
            helper.fail("Feeder inventory and I/O links should persist independently and default to disabled");
            return;
        }
        helper.succeed();
    }

    /** Verifies that all species start disabled and selections persist independently per stack.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederSpeciesSelectionsDefaultDisabledAndPersistPerModule(GameTestHelper helper) {
        ItemStack firstFeeder = new ItemStack(ModItems.FEEDER_MODULE.get());
        ItemStack secondFeeder = new ItemStack(ModItems.FEEDER_MODULE.get());
        FeederModuleItem feederModule = (FeederModuleItem) firstFeeder.getItem();

        if (feederModule.getSpeciesMask(firstFeeder) != 0
                || feederModule.getSpeciesMask(secondFeeder) != 0
                || feederModule.isSpeciesEnabled(firstFeeder, FeederModuleItem.Species.COW)
                || feederModule.isSpeciesEnabled(firstFeeder, FeederModuleItem.Species.AXOLOTL)
                || feederModule.isSpeciesEnabled(secondFeeder, FeederModuleItem.Species.COW)) {
            helper.fail("Feeder species should all be disabled by default");
            return;
        }

        feederModule.setSpeciesEnabled(firstFeeder, FeederModuleItem.Species.COW, true);
        feederModule.setSpeciesEnabled(firstFeeder, FeederModuleItem.Species.AXOLOTL, true);
        ItemStack savedCopy = firstFeeder.copy();
        if (!feederModule.isSpeciesEnabled(firstFeeder, FeederModuleItem.Species.COW)
                || !feederModule.isSpeciesEnabled(firstFeeder, FeederModuleItem.Species.AXOLOTL)
                || feederModule.isSpeciesEnabled(firstFeeder, FeederModuleItem.Species.PIG)
                || feederModule.isSpeciesEnabled(secondFeeder, FeederModuleItem.Species.COW)
                || feederModule.getSpeciesMask(savedCopy) != feederModule.getSpeciesMask(firstFeeder)) {
            helper.fail("Species toggles should persist independently on each Feeder module stack");
            return;
        }
        helper.succeed();
    }

    /** Ensures an unconfigured Feeder neither attracts nor feeds an otherwise eligible cow.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotFeedUntilSpeciesIsSelected(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2, false);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Feeder default-selection test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(
                    GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT));
            if (cow.isInLove() || cow.getNavigation().isInProgress() || remainingFood.getCount() != 2) {
                helper.fail("An unconfigured Feeder should not feed or attract livestock");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks that attraction range defaults to the server maximum and persists per Feeder stack.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederAttractionRangesDefaultToMaximumAndPersistPerModule(GameTestHelper helper) {
        ItemStack firstFeeder = new ItemStack(ModItems.FEEDER_MODULE.get());
        ItemStack secondFeeder = new ItemStack(ModItems.FEEDER_MODULE.get());
        FeederModuleItem feederModule = (FeederModuleItem) firstFeeder.getItem();
        int maximumRange = Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get();
        int configuredRange = Math.max(FeederModuleItem.MIN_ATTRACTION_RANGE, maximumRange - 8);

        if (feederModule.getAttractionRange(firstFeeder) != maximumRange
                || feederModule.getAttractionRange(secondFeeder) != maximumRange) {
            helper.fail("Feeder attraction range should default to the configured server maximum");
            return;
        }

        feederModule.setAttractionRange(firstFeeder, configuredRange);
        ItemStack savedCopy = firstFeeder.copy();
        if (feederModule.getAttractionRange(firstFeeder) != configuredRange
                || feederModule.getAttractionRange(savedCopy) != configuredRange
                || feederModule.getAttractionRange(secondFeeder) != maximumRange) {
            helper.fail("Feeder attraction range should persist independently on each module stack");
            return;
        }
        helper.succeed();
    }

    /** Verifies that unpowered HIGH redstone control pauses livestock attraction and feeding.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void redstoneHighPausesFeeding(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        FeederModuleItem feeder = (FeederModuleItem) feederStack.getItem();
        feeder.setRedstoneControlMode(feederStack, RedstoneControlMode.HIGH);
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Feeder redstone-control test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(
                    GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT));
            if (cow.isInLove() || remainingFood.getCount() != 2) {
                helper.fail("Feeder should not attract or feed livestock when HIGH redstone control is unpowered");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks that a ready adult cow is fed at the configured I/O face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feedsReadyAdultCowAtConfiguredFace(GameTestHelper helper) {
        feedsReadyAdultAnimal(helper, EntityType.COW, Items.WHEAT, "cow");
    }

    /** Checks that a ready adult pig is fed carrots.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feedsReadyAdultPigWithCarrots(GameTestHelper helper) {
        feedsReadyAdultAnimal(helper, EntityType.PIG, Items.CARROT, "pig");
    }

    /** Checks that a ready adult sheep is fed wheat.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feedsReadyAdultSheepWithWheat(GameTestHelper helper) {
        feedsReadyAdultAnimal(helper, EntityType.SHEEP, Items.WHEAT, "sheep");
    }

    /** Checks that a ready adult goat is fed wheat.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feedsReadyAdultGoatWithWheat(GameTestHelper helper) {
        feedsReadyAdultAnimal(helper, EntityType.GOAT, Items.WHEAT, "goat");
    }

    /** Checks that a ready adult rabbit is fed carrots.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feedsReadyAdultRabbitWithCarrots(GameTestHelper helper) {
        feedsReadyAdultAnimal(helper, EntityType.RABBIT, Items.CARROT, "rabbit");
    }

    /** Checks that a ready adult chicken is fed seeds.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feedsReadyAdultChickenWithSeeds(GameTestHelper helper) {
        feedsReadyAdultAnimal(helper, EntityType.CHICKEN, Items.WHEAT_SEEDS, "chicken");
    }

    /** Verifies that tropical fish buckets breed Axolotls and return an empty water bucket.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederBreedsAxolotlAndReturnsWaterBucket(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        int foodSlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(foodSlot, new ItemStack(Items.TROPICAL_FISH_BUCKET));
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Axolotl axolotl = EntityType.AXOLOTL.create(helper.getLevel());
        if (axolotl == null) {
            helper.fail("Could not create Axolotl for Feeder bucket-remainder test");
            return;
        }
        axolotl.setNoAi(true);
        axolotl.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(axolotl);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainder = machine.getInventoryHandler().getStackInSlot(foodSlot);
            if (!axolotl.isInLove() || !remainder.is(Items.WATER_BUCKET) || remainder.getCount() != 1
                    || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(FEEDER_SLOT)) != 1L) {
                helper.fail("A successful Axolotl feeding should consume one fish bucket and store its water-bucket remainder; "
                        + "inLove=" + axolotl.isInLove() + ", remainder=" + remainder);
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures stacked fish buckets are not consumed when no linked inventory can accept the remainder.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederDoesNotConsumeStackedFishBucketsWithoutRemainderSpace(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        FeederModuleItem feeder = (FeederModuleItem) feederStack.getItem();
        int foodSlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(foodSlot,
                new ItemStack(Items.TROPICAL_FISH_BUCKET, 2));
        for (GridDirection direction : List.of(GridDirection.LEFT, GridDirection.RIGHT)) {
            int inventorySlot = direction.getAdjacentSlotIndex(FEEDER_SLOT);
            feeder.setInventoryMode(feederStack, direction, FeederModuleItem.InventoryMode.FOOD);
            machine.getModuleHandler().setStackInSlot(inventorySlot,
                    new ItemStack(ModItems.INVENTORY_MODULE.get()));
            machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.COBBLESTONE, 64));
        }

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Axolotl axolotl = EntityType.AXOLOTL.create(helper.getLevel());
        if (axolotl == null) {
            helper.fail("Could not create Axolotl for full-remainder-storage test");
            return;
        }
        axolotl.setNoAi(true);
        axolotl.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(axolotl);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(foodSlot);
            if (axolotl.isInLove() || !remainingFood.is(Items.TROPICAL_FISH_BUCKET)
                    || remainingFood.getCount() != 2
                    || ModuleObserverEvents.getCount(machine.getModuleHandler().getStackInSlot(FEEDER_SLOT)) != 0L) {
                helper.fail("The Feeder must leave stacked fish buckets and the Axolotl unchanged when no FOOD slot accepts the water bucket");
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures a rejected Axolotl interaction leaves its tropical fish bucket untouched.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederDoesNotConsumeFishBucketWhenAxolotlInteractionFails(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        int foodSlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(foodSlot, new ItemStack(Items.TROPICAL_FISH_BUCKET));
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Axolotl axolotl = new InteractionRejectingAxolotl(helper.getLevel());
        axolotl.setNoAi(true);
        axolotl.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(axolotl);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(foodSlot);
            if (axolotl.isInLove() || !remainingFood.is(Items.TROPICAL_FISH_BUCKET)
                    || remainingFood.getCount() != 1) {
                helper.fail("A rejected Axolotl interaction must not consume the fish bucket or return a water bucket");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies a filter rejecting the water-bucket remainder prevents Axolotl breeding.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederDoesNotBreedAxolotlWhenFilterBlocksWaterBucket(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        int foodSlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(foodSlot, new ItemStack(Items.TROPICAL_FISH_BUCKET));
        int filterSlot = GridDirection.RIGHT.getAdjacentSlotIndex(FEEDER_SLOT);
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterInventory = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterInventory.setStackInSlot(0, new ItemStack(Items.TROPICAL_FISH_BUCKET));
        FilterModuleItem.saveFilterInventory(filterStack, filterInventory, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(filterSlot, filterStack);

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Axolotl axolotl = EntityType.AXOLOTL.create(helper.getLevel());
        if (axolotl == null) {
            helper.fail("Could not create Axolotl for filtered-remainder test");
            return;
        }
        axolotl.setNoAi(true);
        axolotl.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(axolotl);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(foodSlot);
            if (axolotl.isInLove() || !remainingFood.is(Items.TROPICAL_FISH_BUCKET)
                    || remainingFood.getCount() != 1) {
                helper.fail("A filter that accepts fish buckets but rejects water buckets must prevent Axolotl feeding");
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures ordinary fish entities are not treated as breedable Feeder livestock.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void feederDoesNotTreatOrdinaryFishAsBreedableAnimals(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        int foodSlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(foodSlot, new ItemStack(Items.TROPICAL_FISH_BUCKET));
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Cod cod = EntityType.COD.create(helper.getLevel());
        if (cod == null) {
            helper.fail("Could not create cod for ordinary-fish exclusion test");
            return;
        }
        cod.setNoAi(true);
        cod.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cod);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(foodSlot);
            if (!cod.isAlive() || !remainingFood.is(Items.TROPICAL_FISH_BUCKET)
                    || remainingFood.getCount() != 1) {
                helper.fail("Ordinary fish must not be handled as breedable Feeder animals");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks that deselected species are not attracted or fed.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotFeedDisabledSpecies(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        FeederModuleItem feederModule = (FeederModuleItem) feederStack.getItem();
        feederModule.setSpeciesEnabled(feederStack, FeederModuleItem.Species.COW, false);
        machine.getModuleHandler().setStackInSlot(FEEDER_SLOT, feederStack);

        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for disabled-species test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(
                    GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT));
            if (cow.isInLove() || remainingFood.getCount() != 2) {
                helper.fail("Feeder should ignore disabled species and leave their food untouched");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies that an eligible cow receives a navigation path to the configured feeding face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, batch = "feederCowAttraction")
    public static void attractsCowToConfiguredFace(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos cowPosition = feedPosition.relative(facing, 3);
        for (int distance = 0; distance <= 3; distance++) {
            BlockPos corridorPosition = feedPosition.relative(facing, distance);
            helper.getLevel().setBlock(corridorPosition, Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.above(), Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.below(), Blocks.STONE.defaultBlockState(), 3);
        }
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Feeder Module attraction test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(cowPosition.getX() + 0.5D, cowPosition.getY(), cowPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);
        cow.setOnGround(true);

        int tickRate = Config.Machine.FEEDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            cow.getNavigation().stop();
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
            ((FeederModuleItem) moduleStack.getItem()).tickModule(helper.getLevel(),
                    machine.getBlockPos(), machine, FEEDER_SLOT, moduleStack);
            Path path = cow.getNavigation().getPath();
            if (path == null || !feedPosition.equals(path.getTarget())) {
                helper.fail("Feeder Module should path an eligible cow to the configured I/O face; expected="
                        + feedPosition + ", target=" + (path == null ? null : path.getTarget()) + ", state="
                        + describeAttractionState(machine, cow, GridDirection.DOWN, Items.WHEAT));
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures a cow's path is canceled after its species is deselected.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, batch = "feederCowDeselection")
    public static void stopsLuringCowWhenSpeciesIsDeselected(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos cowPosition = feedPosition.relative(facing, 3);
        for (int distance = 0; distance <= 3; distance++) {
            BlockPos corridorPosition = feedPosition.relative(facing, distance);
            helper.getLevel().setBlock(corridorPosition, Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.above(), Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.below(), Blocks.STONE.defaultBlockState(), 3);
        }
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Feeder deselection test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(cowPosition.getX() + 0.5D, cowPosition.getY(), cowPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);
        cow.setOnGround(true);

        int tickRate = Config.Machine.FEEDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
            FeederModuleItem feederModule = (FeederModuleItem) feederStack.getItem();
            cow.getNavigation().stop();
            feederModule.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FEEDER_SLOT, feederStack);
            Path path = cow.getNavigation().getPath();
            if (path == null || !feedPosition.equals(path.getTarget())) {
                helper.fail("Feeder should initially lure a selected cow to its configured face; state="
                        + describeAttractionState(machine, cow, GridDirection.DOWN, Items.WHEAT));
                return;
            }

            feederModule.setSpeciesEnabled(feederStack, FeederModuleItem.Species.COW, false);
            machine.getModuleHandler().setStackInSlot(FEEDER_SLOT, feederStack);
            feederModule.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FEEDER_SLOT, feederStack);
            if (cow.getNavigation().isInProgress()) {
                helper.fail("Feeder should stop luring a cow after its species is deselected");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies that an eligible chicken is attracted to its configured feeding face.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, batch = "feederChickenAttraction")
    public static void attractsChickenWithSeedsToConfiguredFace(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.WHEAT_SEEDS, 2));
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos chickenPosition = feedPosition.relative(facing, 4);
        for (int distance = 0; distance <= 4; distance++) {
            BlockPos corridorPosition = feedPosition.relative(facing, distance);
            helper.getLevel().setBlock(corridorPosition, Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.above(), Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.below(), Blocks.STONE.defaultBlockState(), 3);
        }
        Chicken chicken = EntityType.CHICKEN.create(helper.getLevel());
        if (chicken == null) {
            helper.fail("Could not create chicken for Feeder Module attraction test");
            return;
        }
        chicken.moveTo(chickenPosition.getX() + 0.5D, chickenPosition.getY(), chickenPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(chicken);
        chicken.setOnGround(true);

        int tickRate = Config.Machine.FEEDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            chicken.getNavigation().stop();
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
            ((FeederModuleItem) moduleStack.getItem()).tickModule(helper.getLevel(),
                    machine.getBlockPos(), machine, FEEDER_SLOT, moduleStack);
            Path path = chicken.getNavigation().getPath();
            if (path == null || !feedPosition.equals(path.getTarget())) {
                helper.fail("Feeder Module should path an eligible chicken to the configured I/O face; expected="
                        + feedPosition + ", target=" + (path == null ? null : path.getTarget()) + ", state="
                        + describeAttractionState(machine, chicken, GridDirection.DOWN, Items.WHEAT_SEEDS));
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures animals outside the per-module attraction radius are not given a path.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotAttractAnimalsBeyondItsConfiguredRange(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        FeederModuleItem feederModule = (FeederModuleItem) feederStack.getItem();
        feederModule.setAttractionRange(feederStack, FeederModuleItem.MIN_ATTRACTION_RANGE);
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        int distance = FeederModuleItem.MIN_ATTRACTION_RANGE + 1;
        BlockPos cowPosition = feedPosition.relative(facing, distance);
        for (int step = 0; step <= distance; step++) {
            BlockPos corridorPosition = feedPosition.relative(facing, step);
            helper.getLevel().setBlock(corridorPosition, Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.above(), Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.below(), Blocks.STONE.defaultBlockState(), 3);
        }
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Feeder Module range test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(cowPosition.getX() + 0.5D, cowPosition.getY(), cowPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        int tickRate = Config.Machine.FEEDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            cow.getNavigation().stop();
            feederModule.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FEEDER_SLOT, feederStack);
            Path path = cow.getNavigation().getPath();
            if (path != null && path.getTarget() != null) {
                helper.fail("Feeder should not attract livestock outside its configured range; target="
                        + path.getTarget());
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies that a baby cow can grow even when the adult population is at its limit.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void babyCowGrowsEvenAtPopulationLimit(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        int populationLimit = Config.Machine.FEEDER_POPULATION_LIMIT.get();
        for (int i = 0; i < populationLimit - 1; i++) {
            Cow adult = EntityType.COW.create(helper.getLevel());
            if (adult == null) {
                helper.fail("Could not create adult cow for Feeder Module population-limit test");
                return;
            }
            adult.setNoAi(true);
            adult.moveTo(feedPosition.getX() + 4 + i % 4, feedPosition.getY(),
                    feedPosition.getZ() + i / 4, 0.0F, 0.0F);
            helper.getLevel().addFreshEntity(adult);
        }

        Cow calf = EntityType.COW.create(helper.getLevel());
        if (calf == null) {
            helper.fail("Could not create calf for Feeder Module baby test");
            return;
        }
        calf.setBaby(true);
        calf.setNoAi(true);
        calf.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(calf);
        int ageBeforeFeeding = calf.getAge();

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(
                    GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT));
            if (calf.getAge() <= ageBeforeFeeding + 1_000
                    || remainingFood.getCount() >= 2) {
                helper.fail("Feeder Module should consume compatible food and accelerate baby growth; age="
                        + ageBeforeFeeding + "->" + calf.getAge() + ", baby=" + calf.isBaby()
                        + ", wheat=" + remainingFood.getCount());
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures a disabled adjacent inventory link is not used as a food source.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotUseDisabledAdjacentInventorySource(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        int disabledInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        int enabledInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getModuleHandler().setStackInSlot(enabledInventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(enabledInventorySlot, new ItemStack(Items.WHEAT, 1));
        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        FeederModuleItem feederModule = (FeederModuleItem) feederStack.getItem();
        feederModule.setInventoryMode(feederStack, GridDirection.DOWN, FeederModuleItem.InventoryMode.DISABLED);
        feederModule.setInventoryMode(feederStack, GridDirection.LEFT, FeederModuleItem.InventoryMode.FOOD);

        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Feeder Module inventory-source test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            if (!cow.isInLove()
                    || machine.getInventoryHandler().getStackInSlot(disabledInventorySlot).getCount() != 1
                    || !machine.getInventoryHandler().getStackInSlot(enabledInventorySlot).isEmpty()) {
                helper.fail("Feeder should consume food from enabled links and leave disabled links untouched; cowInLove="
                        + cow.isInLove() + ", disabledFood="
                        + machine.getInventoryHandler().getStackInSlot(disabledInventorySlot)
                        + ", enabledFood="
                        + machine.getInventoryHandler().getStackInSlot(enabledInventorySlot)
                        + ", state=" + describeAttractionState(machine, cow, GridDirection.LEFT, Items.WHEAT));
                return;
            }
            helper.succeed();
        });
    }

    /** Ensures a disabled adjacent I/O link does not expose its faces as feeding points.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotUseDisabledAdjacentIoSource(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        ((FeederModuleItem) feederStack.getItem()).setIoMode(
                feederStack, GridDirection.UP, FeederModuleItem.IoMode.DISABLED);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for disabled I/O link test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            if (cow.isInLove() || machine.getInventoryHandler().getStackInSlot(
                    GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT)).getCount() != 1) {
                helper.fail("Feeder should ignore OUTPUT/OPEN faces from a disabled I/O link");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks that the configured population cap prevents feeding additional adult cows.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void respectsConfiguredPopulationLimit(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 1);
        if (machine == null) return;

        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        int populationLimit = Config.Machine.FEEDER_POPULATION_LIMIT.get();
        int sideLength = (int) Math.ceil(Math.sqrt(populationLimit + 1));
        for (int i = 0; i <= populationLimit; i++) {
            Cow cow = EntityType.COW.create(helper.getLevel());
            if (cow == null) {
                helper.fail("Could not create cow for Feeder Module population-limit test");
                return;
            }
            cow.setNoAi(true);
            int column = i % sideLength;
            int row = i / sideLength;
            double x = feedPosition.getX() + 0.5D + (column - (sideLength - 1) / 2.0D) * 2.0D;
            double z = feedPosition.getZ() + 0.5D + (row - (sideLength - 1) / 2.0D) * 2.0D;
            BlockPos spawnBlock = BlockPos.containing(x, feedPosition.getY(), z);
            helper.getLevel().setBlock(spawnBlock, Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(spawnBlock.above(), Blocks.AIR.defaultBlockState(), 3);
            cow.moveTo(x, feedPosition.getY(), z, 0.0F, 0.0F);
            helper.getLevel().addFreshEntity(cow);
        }

        runAtNextModuleTick(helper, machine, () -> {
            List<Cow> nearbyCows = helper.getLevel().getEntitiesOfClass(Cow.class,
                    new net.minecraft.world.phys.AABB(machine.getBlockPos()).inflate(
                            Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get())).stream()
                    .filter(cow -> cow.distanceToSqr(machine.getBlockPos().getX() + 0.5D,
                            machine.getBlockPos().getY() + 0.5D,
                            machine.getBlockPos().getZ() + 0.5D)
                            <= Math.pow(Config.Machine.FEEDER_MAX_ATTRACTION_RANGE.get(), 2))
                    .toList();
            if (nearbyCows.size() <= populationLimit) {
                helper.fail("Population-limit test setup must keep more cows in range than the configured cap; found "
                        + nearbyCows.size() + " with limit " + populationLimit);
                return;
            }
            long inLove = nearbyCows.stream().filter(Cow::isInLove).count();
            int remainingFood = machine.getInventoryHandler().getStackInSlot(
                    GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT)).getCount();
            if (inLove > 0 || remainingFood != 1) {
                helper.fail("Feeder should stop adult breeding at the configured per-species limit; observed "
                        + nearbyCows.size() + " cows, " + inLove + " in love, " + remainingFood + " food remaining, "
                        + "configured limit " + populationLimit);
                return;
            }
            helper.succeed();
        });
    }

    /** Reuses the adult-feeding scenario for one supported species and checks breeding state plus one item consumed.
     *
     * @param helper GameTest access and assertion context
     * @param animalType supported animal entity type to create
     * @param food compatible food item to place in the linked Inventory Module
     * @param animalName readable species label for failure messages
     */
    private static void feedsReadyAdultAnimal(GameTestHelper helper, EntityType<? extends Animal> animalType,
                                              Item food, String animalName) {
        MachineFrameworkBlockEntity machine = createMachine(helper, 2);
        if (machine == null) return;

        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(food, 2));
        BlockPos feedPosition = setClearFeedPosition(helper, machine);
        Animal animal = animalType.create(helper.getLevel());
        if (animal == null) {
            helper.fail("Could not create " + animalName + " for Feeder Module test");
            return;
        }
        animal.setNoAi(true);
        animal.moveTo(feedPosition.getX() + 0.5D, feedPosition.getY(), feedPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(animal);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStack remainingFood = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (!animal.isInLove() || remainingFood.getCount() != 1) {
                helper.fail("Feeder should consume one compatible item and start vanilla breeding for a ready adult "
                        + animalName);
                return;
            }
            helper.succeed();
        });
    }

    /** Creates the standard Feeder fixture with all supported species selected.
     *
     * @param helper GameTest access and failure reporting
     * @param foodCount number of wheat items placed in the linked food inventory
     * @return configured machine, or {@code null} after recording a test failure
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper, int foodCount) {
        return createMachine(helper, foodCount, true);
    }

    /** Places a machine with a Feeder, enabled open-face I/O link, and linked food inventory.
     *
     * @param helper GameTest access and failure reporting
     * @param foodCount number of wheat items placed in the linked food inventory
     * @param selectAllSpecies whether to enable every supported species in the Feeder settings
     * @return configured machine, or {@code null} after recording a test failure
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper, int foodCount,
                                                               boolean selectAllSpecies) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }

        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(FEEDER_SLOT);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(FEEDER_SLOT);
        ItemStack feederStack = new ItemStack(ModItems.FEEDER_MODULE.get());
        if (selectAllSpecies) {
            ((FeederModuleItem) feederStack.getItem()).setSpeciesMask(
                    feederStack, FeederModuleItem.ALL_SPECIES_MASK);
        }
        ((FeederModuleItem) feederStack.getItem()).setInventoryMode(
                feederStack, GridDirection.DOWN, FeederModuleItem.InventoryMode.FOOD);
        ((FeederModuleItem) feederStack.getItem()).setIoMode(
                feederStack, GridDirection.UP, FeederModuleItem.IoMode.ENABLED);
        // Keep this fixture from attracting animals placed in neighboring GameTest structures.
        ((FeederModuleItem) feederStack.getItem()).setAttractionRange(feederStack, TEST_ATTRACTION_RANGE);
        machine.getModuleHandler().setStackInSlot(FEEDER_SLOT, feederStack);
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(inventorySlot,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.WHEAT, foodCount));
        return machine;
    }

    /** Formats machine links, food selection, animal state, distance, and current navigation target for diagnostics.
     *
     * @param machine machine containing the Feeder fixture
     * @param animal animal whose readiness and path are reported
     * @param foodDirection direction of the Inventory Module under inspection
     * @param foodItem food type whose acceptance is reported
     * @return diagnostic summary suitable for GameTest failure messages
     */
    private static String describeAttractionState(MachineFrameworkBlockEntity machine, Animal animal,
                                                  GridDirection foodDirection, Item foodItem) {
        ItemStack feederStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
        FeederModuleItem feeder = (FeederModuleItem) feederStack.getItem();
        int foodSlot = foodDirection.getAdjacentSlotIndex(FEEDER_SLOT);
        ItemStack foodStack = machine.getInventoryHandler().getStackInSlot(foodSlot);
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(FEEDER_SLOT);
        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(ioSlot);
        Path path = animal.getNavigation().getPath();
        return "alive=" + animal.isAlive()
                + ", canFallInLove=" + animal.canFallInLove()
                + ", isBaby=" + animal.isBaby()
                + ", distance=" + animal.distanceToSqr(machine.getBlockPos().getX() + 0.5D,
                machine.getBlockPos().getY() + 0.5D, machine.getBlockPos().getZ() + 0.5D)
                + ", attractionRange=" + feeder.getAttractionRange(feederStack)
                + ", speciesMask=" + feeder.getSpeciesMask(feederStack)
                + ", inventoryMode=" + feeder.getInventoryMode(feederStack, foodDirection)
                + ", food=" + foodStack + ", acceptsFood=" + animal.isFood(new ItemStack(foodItem))
                + ", ioMode=" + feeder.getIoMode(feederStack, GridDirection.UP)
                + ", ioFaces=" + ((IoModuleItem) ioStack.getItem()).getFaceModes(ioStack)
                + ", path=" + (path == null ? null : path.getTarget());
    }

    /** Clears and returns the block directly in front of the machine as an open feed position.
     *
     * @param helper GameTest access for world changes
     * @param machine machine whose facing determines the feed position
     * @return cleared adjacent block position
     */
    private static BlockPos setClearFeedPosition(GameTestHelper helper, MachineFrameworkBlockEntity machine) {
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos feedPosition = machine.getBlockPos().relative(facing);
        helper.getLevel().setBlock(feedPosition, Blocks.AIR.defaultBlockState(), 3);
        return feedPosition;
    }

    /** Schedules one Feeder input tick and, when permitted by redstone, one normal module tick.
     *
     * <p>The callback is run after the configured Feeder interval; tests using this helper validate module
     * processing directly and do not depend on an animal completing its navigation path first.
     *
     * @param helper GameTest access for current time and delayed callbacks
     * @param machine machine containing the Feeder
     * @param assertion assertion to run after the module tick callbacks
     */
    private static void runAtNextModuleTick(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                            Runnable assertion) {
        int tickRate = Config.Machine.FEEDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(FEEDER_SLOT);
            FeederModuleItem feeder = (FeederModuleItem) moduleStack.getItem();
            feeder.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, FEEDER_SLOT, moduleStack);
            if (feeder.isRedstoneControlSatisfied(moduleStack, machine, FEEDER_SLOT)) {
                feeder.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FEEDER_SLOT, moduleStack);
            }
            assertion.run();
        });
    }

    /** Axolotl fixture that declines every interaction, used to prove a rejected feed consumes no food.
     */
    private static final class InteractionRejectingAxolotl extends Axolotl {
        /** Creates the rejecting test entity in the supplied level.
         *
         * @param level world that owns the test entity
         */
        private InteractionRejectingAxolotl(net.minecraft.world.level.Level level) {
            super(EntityType.AXOLOTL, level);
        }

        /** Rejects the automated interaction without changing the entity's feeding state.
         *
         * @param player fake player attempting the feed
         * @param hand hand containing the test food
         * @return {@link InteractionResult#PASS}
         */
        @Override
        public InteractionResult mobInteract(Player player, InteractionHand hand) {
            return InteractionResult.PASS;
        }
    }
}