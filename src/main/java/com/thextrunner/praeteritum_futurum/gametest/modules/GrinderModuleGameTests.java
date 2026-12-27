package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.api.module.RedstoneControlMode;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.api.module.ModuleSettingContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@PrefixGameTestTemplate(false)
public class GrinderModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int GRINDER_SLOT = 13;

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void grinderSettingsDefaultAndPersistPerModule(GameTestHelper helper) {
        ItemStack firstStack = new ItemStack(ModItems.GRINDER_MODULE.get());
        ItemStack secondStack = new ItemStack(ModItems.GRINDER_MODULE.get());
        GrinderModuleItem grinder = ModItems.GRINDER_MODULE.get();
        int maximumRange = Config.Machine.GRINDER_MAX_ATTRACTION_RANGE.get();

        if (grinder.getSpeciesMask(firstStack) != 0
                || grinder.getHostileTargetMask(firstStack) != 0
                || grinder.getAttractionRange(firstStack) != maximumRange
                || grinder.getAdultsToKeep(firstStack) != GrinderModuleItem.DEFAULT_ADULT_KEEP_COUNT
                || grinder.getInventoryMode(firstStack, GridDirection.LEFT) != GrinderModuleItem.InventoryMode.DISABLED) {
            helper.fail("Grinder defaults should select no targets, use the server range, keep two adults, and disable links");
            return;
        }

        grinder.setSpeciesEnabled(firstStack, GrinderModuleItem.Species.COW, true);
        grinder.setHostileTargetEnabled(firstStack, GrinderModuleItem.HostileTarget.ZOMBIE, true);
        grinder.setHostileTargetEnabled(firstStack, GrinderModuleItem.HostileTarget.WARDEN, true);
        grinder.setAttractionRange(firstStack, Math.max(GrinderModuleItem.MIN_ATTRACTION_RANGE, maximumRange - 4));
        grinder.setAdultsToKeep(firstStack, 5);
        grinder.setInventoryMode(firstStack, GridDirection.LEFT, GrinderModuleItem.InventoryMode.CATCH);
        ItemStack savedCopy = firstStack.copy();
        if (!grinder.isSpeciesEnabled(firstStack, GrinderModuleItem.Species.COW)
                || grinder.getAttractionRange(savedCopy) != grinder.getAttractionRange(firstStack)
                || !grinder.isHostileTargetEnabled(savedCopy, GrinderModuleItem.HostileTarget.ZOMBIE)
                || !grinder.isHostileTargetEnabled(savedCopy, GrinderModuleItem.HostileTarget.WARDEN)
                || grinder.getAdultsToKeep(savedCopy) != 5
                || grinder.getInventoryMode(savedCopy, GridDirection.LEFT) != GrinderModuleItem.InventoryMode.CATCH
                || grinder.isSpeciesEnabled(secondStack, GrinderModuleItem.Species.COW)
                || grinder.getAttractionRange(secondStack) != maximumRange
                || grinder.getAdultsToKeep(secondStack) != GrinderModuleItem.DEFAULT_ADULT_KEEP_COUNT) {
            helper.fail("Grinder settings should persist on their own module stack");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotProcessAnyMobUntilTargetsAreSelected(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper, false);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Cow cow = createCow(helper, processPosition);
        Mob zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (cow == null || zombie == null) {
            helper.fail("Could not create mobs for Grinder default-selection test");
            return;
        }
        zombie.setNoAi(true);
        zombie.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(zombie);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        GrinderModuleItem grinder = (GrinderModuleItem) grinderStack.getItem();
        grinder.setAdultsToKeep(grinderStack, 0);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);

        runAtNextModuleTick(helper, machine, () -> {
            if (!cow.isAlive() || !zombie.isAlive()) {
                helper.fail("An unconfigured Grinder should not attract or process livestock or hostile mobs");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void bulkLivestockSelectionPreservesHostileTargets(GameTestHelper helper) {
        GrinderModuleItem grinder = ModItems.GRINDER_MODULE.get();
        ItemStack stack = new ItemStack(grinder);
        grinder.setHostileTargetEnabled(stack, GrinderModuleItem.HostileTarget.ZOMBIE, true);

        grinder.setSpeciesMask(stack, 0);
        if (grinder.getSpeciesMask(stack) != 0
                || !grinder.isHostileTargetEnabled(stack, GrinderModuleItem.HostileTarget.ZOMBIE)) {
            helper.fail("Clearing livestock selections should not change hostile target selections");
            return;
        }

        grinder.setSpeciesMask(stack, GrinderModuleItem.ALL_SPECIES_MASK);
        if (grinder.getSpeciesMask(stack) != GrinderModuleItem.ALL_SPECIES_MASK
                || !grinder.isHostileTargetEnabled(stack, GrinderModuleItem.HostileTarget.ZOMBIE)) {
            helper.fail("Selecting all livestock should preserve hostile target selections");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void validatesAdultReserveSettingBounds(GameTestHelper helper) {
        GrinderModuleItem grinder = ModItems.GRINDER_MODULE.get();
        ItemStack stack = new ItemStack(grinder);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ModuleSettingContext context = new ModuleSettingContext(player,
                helper.absolutePos(new BlockPos(1, 1, 1)), GRINDER_SLOT, helper.getLevel().registryAccess());
        var setting = grinder.getAdultsToKeepSetting();
        boolean acceptedValid = setting.applyEncodedValue(stack, setting.encodeValue(7, context.registries()), context);
        boolean acceptedTooHigh = setting.applyEncodedValue(stack,
                setting.encodeValue(GrinderModuleItem.MAX_ADULT_KEEP_COUNT + 1, context.registries()), context);
        boolean acceptedNegative = setting.applyEncodedValue(stack, setting.encodeValue(-1, context.registries()), context);
        if (!acceptedValid || acceptedTooHigh || acceptedNegative || grinder.getAdultsToKeep(stack) != 7) {
            helper.fail("Adult reserve settings should accept values from zero through the maximum and reject larger values");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void reportsBlockedOutputBacklog(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(catchSlot, new ItemStack(Items.DIRT, 64));
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ItemStackHandler buffer = ModItems.GRINDER_MODULE.get().getOrCreateOutputBuffer(
                machine, GRINDER_SLOT, grinderStack, helper.getLevel().registryAccess());
        buffer.setStackInSlot(0, new ItemStack(Items.BEEF, 3));

        runAtNextModuleTick(helper, machine, () -> {
            if (machine.getModuleData(GRINDER_SLOT, 4) != 3 || machine.getModuleData(GRINDER_SLOT, 5) != 3) {
                helper.fail("Grinder should report blocked output and the exact number of queued items");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void grinderRedstonePausesProcessingButStillDrainsBacklog(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        GrinderModuleItem grinder = (GrinderModuleItem) grinderStack.getItem();
        grinder.setRedstoneControlMode(grinderStack, RedstoneControlMode.HIGH);
        grinder.setHostileTargetEnabled(grinderStack, GrinderModuleItem.HostileTarget.ZOMBIE, true);
        ItemStackHandler buffer = grinder.getOrCreateOutputBuffer(
                machine, GRINDER_SLOT, grinderStack, helper.getLevel().registryAccess());
        buffer.setStackInSlot(0, new ItemStack(Items.BEEF, 3));

        Mob zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (zombie == null) {
            helper.fail("Could not create zombie for Grinder redstone-control test");
            return;
        }
        zombie.setNoAi(true);
        zombie.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(zombie);

        runAtNextModuleTick(helper, machine, () -> {
            if (!zombie.isAlive()
                    || !machine.getInventoryHandler().getStackInSlot(
                            GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT)).is(Items.BEEF)
                    || machine.getModuleData(GRINDER_SLOT, 4) != 5
                    || machine.getModuleData(GRINDER_SLOT, 5) != 0) {
                helper.fail("Redstone should pause Grinder processing while its queued output continues to drain");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processesSelectedZombieAtConfiguredFaceAndLeavesExperienceInWorld(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Mob zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (zombie == null) {
            helper.fail("Could not create zombie for Grinder hostile-target test");
            return;
        }
        zombie.setNoAi(true);
        zombie.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(zombie);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ModItems.GRINDER_MODULE.get().setHostileTargetEnabled(
                grinderStack, GrinderModuleItem.HostileTarget.ZOMBIE, true);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);

        runAtNextModuleTick(helper, machine, () -> {
            boolean experienceDropped = !helper.getLevel().getEntitiesOfClass(ExperienceOrb.class,
                    new net.minecraft.world.phys.AABB(machine.getBlockPos()).inflate(4.0D)).isEmpty();
            if (zombie.isAlive() || !experienceDropped) {
                helper.fail("Grinder should process a selected hostile mob at its face and leave XP in the world");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotProcessMobAtOutputFace(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(GRINDER_SLOT);
        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(ioSlot);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);

        Mob zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (zombie == null) {
            helper.fail("Could not create zombie for Grinder output-face test");
            return;
        }
        zombie.setNoAi(true);
        zombie.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(zombie);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ModItems.GRINDER_MODULE.get().setHostileTargetEnabled(
                grinderStack, GrinderModuleItem.HostileTarget.ZOMBIE, true);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);

        runAtNextModuleTick(helper, machine, () -> {
            if (!zombie.isAlive()) {
                helper.fail("Grinder must only process mobs at OPEN faces, not OUTPUT faces");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotProcessUnselectedHostileMob(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Mob zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (zombie == null) {
            helper.fail("Could not create zombie for Grinder target-filter test");
            return;
        }
        zombie.setNoAi(true);
        zombie.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(zombie);

        runAtNextModuleTick(helper, machine, () -> {
            if (!zombie.isAlive()) {
                helper.fail("Hostile mob types should be ignored until explicitly selected");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotAttractSelectedHostileMobs(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos zombiePosition = processPosition.relative(facing, 4);
        Mob zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (zombie == null) {
            helper.fail("Could not create zombie for Grinder attraction test");
            return;
        }
        zombie.setNoAi(true);
        zombie.moveTo(zombiePosition.getX() + 0.5D, zombiePosition.getY(),
                zombiePosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(zombie);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ModItems.GRINDER_MODULE.get().setHostileTargetEnabled(
                grinderStack, GrinderModuleItem.HostileTarget.ZOMBIE, true);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);

        runAtNextModuleTick(helper, machine, () -> {
            if (!zombie.isAlive() || zombie.getNavigation().getPath() != null) {
                helper.fail("Selected hostile mobs should not be lured toward Grinder processing faces");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, batch = "grinderCowDeselection")
    public static void stopsLuringCowWhenSpeciesIsDeselected(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos cowPosition = processPosition.relative(facing, 3);
        for (int distance = 0; distance <= 3; distance++) {
            BlockPos corridorPosition = processPosition.relative(facing, distance);
            helper.getLevel().setBlock(corridorPosition, Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.above(), Blocks.AIR.defaultBlockState(), 3);
            helper.getLevel().setBlock(corridorPosition.below(), Blocks.STONE.defaultBlockState(), 3);
        }
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Grinder deselection test");
            return;
        }
        cow.moveTo(cowPosition.getX() + 0.5D, cowPosition.getY(), cowPosition.getZ() + 0.5D,
                0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);
        cow.setOnGround(true);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        GrinderModuleItem grinder = (GrinderModuleItem) grinderStack.getItem();
        // The cow is four blocks away horizontally and half a block below the machine's query center.
        grinder.setAttractionRange(grinderStack, GrinderModuleItem.MIN_ATTRACTION_RANGE + 1);
        ModItems.GRINDER_MODULE.get().setAdultsToKeep(grinderStack, 0);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);

        int tickRate = Config.Machine.GRINDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            cow.getNavigation().stop();
            grinder.tickModule(helper.getLevel(), machine.getBlockPos(), machine, GRINDER_SLOT, grinderStack);
            var path = cow.getNavigation().getPath();
            if (path == null || !processPosition.equals(path.getTarget())) {
                helper.fail("Grinder should initially lure the selected cow to its configured face; "
                        + describeLureState(helper, machine, cow, processPosition));
                return;
            }

            grinder.setSpeciesEnabled(grinderStack, GrinderModuleItem.Species.COW, false);
            machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);
            grinder.tickModule(helper.getLevel(), machine.getBlockPos(), machine, GRINDER_SLOT, grinderStack);
            if (cow.getNavigation().isInProgress()) {
                helper.fail("Grinder should stop luring the cow after its species is deselected; "
                        + describeLureState(helper, machine, cow, processPosition));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void preservesDefaultAdultReservePerSpecies(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ModItems.GRINDER_MODULE.get().setAttractionRange(grinderStack,
                GrinderModuleItem.MIN_ATTRACTION_RANGE);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Direction side = machine.getBlockState().getValue(MachineFrameworkBlock.FACING).getClockWise();
        Cow firstCow = createCow(helper, processPosition);
        Cow secondCow = createCow(helper, processPosition.relative(side));
        if (firstCow == null || secondCow == null) {
            helper.fail("Could not create cows for Grinder adult-reserve test");
            return;
        }

        runAfterNextModuleTick(helper, () -> {
            if (!firstCow.isAlive() || !secondCow.isAlive()) {
                helper.fail("The default reserve should leave two adult cows of the selected species alive");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void processesLivestockOnlyAbovePerSpeciesAdultReserve(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Direction side = machine.getBlockState().getValue(MachineFrameworkBlock.FACING).getClockWise();
        Cow firstCow = createCow(helper, processPosition);
        Cow secondCow = createCow(helper, processPosition.relative(side));
        Cow thirdCow = createCow(helper, processPosition.relative(side.getOpposite()));
        if (firstCow == null || secondCow == null || thirdCow == null) {
            helper.fail("Could not create cows for Grinder adult-reserve test");
            return;
        }

        runAfterNextModuleTick(helper, () -> {
            long livingCows = java.util.stream.Stream.of(firstCow, secondCow, thirdCow)
                    .filter(Cow::isAlive).count();
            if (livingCows != 2) {
                helper.fail("With three adults and a reserve of two, the Grinder should process exactly one cow; "
                        + livingCows + " test cows remain alive");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void capturesAdultCowDropsAndWaitsForCatchSpace(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(catchSlot, new ItemStack(Items.DIRT, 64));

        BlockPos processPosition = setClearProcessPosition(helper, machine);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ModItems.GRINDER_MODULE.get().setAdultsToKeep(grinderStack, 0);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for Grinder drop-capture test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            ItemStackHandler buffer = GrinderModuleItem.loadOutputBuffer(grinderStack, helper.getLevel().registryAccess());
            boolean beefQueued = hasItem(buffer, Items.BEEF);
            boolean beefDropped = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(machine.getBlockPos()).inflate(4.0D))
                    .stream().anyMatch(entity -> entity.getItem().is(Items.BEEF));
            boolean experienceDropped = !helper.getLevel().getEntitiesOfClass(ExperienceOrb.class,
                    new net.minecraft.world.phys.AABB(machine.getBlockPos()).inflate(4.0D)).isEmpty();
            if (cow.isAlive() || !beefQueued || beefDropped
                    || !experienceDropped
                    || machine.getInventoryHandler().getStackInSlot(catchSlot).getCount() != 64) {
                helper.fail("Grinder should queue the adult cow's item drops, leave XP in the world, and hold items while CATCH is full");
                return;
            }

            machine.getInventoryHandler().setStackInSlot(catchSlot, ItemStack.EMPTY);
            runAtNextModuleTick(helper, machine, () -> {
                ItemStack caught = machine.getInventoryHandler().getStackInSlot(catchSlot);
                if (!caught.is(Items.BEEF) && !caught.is(Items.LEATHER)) {
                    helper.fail("Grinder should move one of the cow's queued drop types into the configured CATCH slot when space opens");
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void doesNotProcessAnimalsWithoutCatchInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ModItems.GRINDER_MODULE.get().setInventoryMode(
                grinderStack, GridDirection.DOWN, GrinderModuleItem.InventoryMode.DISABLED);
        machine.getModuleHandler().setStackInSlot(catchSlot, ItemStack.EMPTY);
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) {
            helper.fail("Could not create cow for missing catch inventory test");
            return;
        }
        cow.setNoAi(true);
        cow.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);

        runAtNextModuleTick(helper, machine, () -> {
            if (!cow.isAlive()) {
                helper.fail("Grinder must not kill animals unless a CATCH inventory is linked");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void queuesDifferentDropTypesUntilCatchSlotIsCleared(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT);
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ItemStackHandler buffer = ModItems.GRINDER_MODULE.get().getOrCreateOutputBuffer(
                machine, GRINDER_SLOT, grinderStack, helper.getLevel().registryAccess());
        buffer.setStackInSlot(0, new ItemStack(Items.BEEF, 2));
        buffer.setStackInSlot(1, new ItemStack(Items.LEATHER));

        runAtNextModuleTick(helper, machine, () -> {
            if (!machine.getInventoryHandler().getStackInSlot(catchSlot).is(Items.BEEF)
                    || !hasItem(GrinderModuleItem.loadOutputBuffer(grinderStack,
                            helper.getLevel().registryAccess()), Items.LEATHER)) {
                helper.fail("Grinder should deliver one item type and retain other types in its internal queue");
                return;
            }
            runAtNextModuleTick(helper, machine, () -> {
                if (!machine.getInventoryHandler().getStackInSlot(catchSlot).is(Items.BEEF)
                        || !hasItem(GrinderModuleItem.loadOutputBuffer(grinderStack,
                                helper.getLevel().registryAccess()), Items.LEATHER)) {
                    helper.fail("Grinder should wait while its catch slot still contains the previous item type");
                    return;
                }
                machine.getInventoryHandler().setStackInSlot(catchSlot, ItemStack.EMPTY);
                runAtNextModuleTick(helper, machine, () -> {
                    if (!machine.getInventoryHandler().getStackInSlot(catchSlot).is(Items.LEATHER)
                            || hasAnyItem(GrinderModuleItem.loadOutputBuffer(grinderStack,
                                    helper.getLevel().registryAccess()))) {
                        helper.fail("Grinder should deliver the next queued type after the catch slot is emptied");
                        return;
                    }
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void preservesQueuedDropsAcrossMachineSaveAndReload(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT);
        machine.getInventoryHandler().setStackInSlot(catchSlot, new ItemStack(Items.DIRT, 64));

        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ItemStackHandler buffer = ModItems.GRINDER_MODULE.get().getOrCreateOutputBuffer(
                machine, GRINDER_SLOT, grinderStack, helper.getLevel().registryAccess());
        buffer.setStackInSlot(0, new ItemStack(Items.BEEF, 2));
        buffer.setStackInSlot(1, new ItemStack(Items.LEATHER));

        var level = helper.getLevel();
        BlockEntity savedMachine = BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(),
                machine.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        if (!(savedMachine instanceof MachineFrameworkBlockEntity restoredMachine)) {
            helper.fail("A saved Grinder machine should load as a Machine Framework block entity");
            return;
        }
        level.setBlockEntity(restoredMachine);

        ItemStack restoredGrinderStack = restoredMachine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        ItemStackHandler restoredBuffer = GrinderModuleItem.loadOutputBuffer(
                restoredGrinderStack, level.registryAccess());
        if (!restoredMachine.getInventoryHandler().getStackInSlot(catchSlot).is(Items.DIRT)
                || restoredMachine.getInventoryHandler().getStackInSlot(catchSlot).getCount() != 64
                || !restoredBuffer.getStackInSlot(0).is(Items.BEEF)
                || restoredBuffer.getStackInSlot(0).getCount() != 2
                || !restoredBuffer.getStackInSlot(1).is(Items.LEATHER)
                || restoredBuffer.getStackInSlot(1).getCount() != 1) {
            helper.fail("Machine save/reload should preserve the blocked catch slot and every queued Grinder drop");
            return;
        }

        restoredMachine.getInventoryHandler().setStackInSlot(catchSlot, ItemStack.EMPTY);
        runAtNextModuleTick(helper, restoredMachine, () -> {
            ItemStack caughtBeef = restoredMachine.getInventoryHandler().getStackInSlot(catchSlot);
            ItemStackHandler remainingBuffer = GrinderModuleItem.loadOutputBuffer(
                    restoredMachine.getModuleHandler().getStackInSlot(GRINDER_SLOT), level.registryAccess());
            if (!caughtBeef.is(Items.BEEF) || caughtBeef.getCount() != 2
                    || !hasItem(remainingBuffer, Items.LEATHER)) {
                helper.fail("The restored Grinder should deliver the first queued type and retain the next type");
                return;
            }

            restoredMachine.getInventoryHandler().setStackInSlot(catchSlot, ItemStack.EMPTY);
            runAtNextModuleTick(helper, restoredMachine, () -> {
                ItemStack caughtLeather = restoredMachine.getInventoryHandler().getStackInSlot(catchSlot);
                ItemStackHandler drainedBuffer = GrinderModuleItem.loadOutputBuffer(
                        restoredMachine.getModuleHandler().getStackInSlot(GRINDER_SLOT), level.registryAccess());
                if (!caughtLeather.is(Items.LEATHER) || hasAnyItem(drainedBuffer)) {
                    helper.fail("The restored Grinder should deliver the remaining type and empty its queue");
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void leavesBabyAnimalsAlive(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        BlockPos processPosition = setClearProcessPosition(helper, machine);
        Cow calf = EntityType.COW.create(helper.getLevel());
        if (calf == null) {
            helper.fail("Could not create calf for Grinder adult-only test");
            return;
        }
        calf.setBaby(true);
        calf.setNoAi(true);
        calf.moveTo(processPosition.getX() + 0.5D, processPosition.getY(),
                processPosition.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(calf);

        runAtNextModuleTick(helper, machine, () -> {
            if (!calf.isAlive()) {
                helper.fail("Grinder must not process baby animals");
                return;
            }
            helper.succeed();
        });
    }

    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        return createMachine(helper, true);
    }

    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper, boolean selectAllLivestock) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }

        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(GRINDER_SLOT);
        int catchSlot = GridDirection.DOWN.getAdjacentSlotIndex(GRINDER_SLOT);
        ItemStack grinderStack = new ItemStack(ModItems.GRINDER_MODULE.get());
        if (selectAllLivestock) {
            ModItems.GRINDER_MODULE.get().setSpeciesMask(grinderStack, GrinderModuleItem.ALL_SPECIES_MASK);
        }
        ModItems.GRINDER_MODULE.get().setIoMode(grinderStack, GridDirection.UP, GrinderModuleItem.IoMode.ENABLED);
        ModItems.GRINDER_MODULE.get().setInventoryMode(
                grinderStack, GridDirection.DOWN, GrinderModuleItem.InventoryMode.CATCH);
        machine.getModuleHandler().setStackInSlot(GRINDER_SLOT, grinderStack);
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getModuleHandler().setStackInSlot(catchSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        return machine;
    }

    private static BlockPos setClearProcessPosition(GameTestHelper helper, MachineFrameworkBlockEntity machine) {
        Direction facing = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos processPosition = machine.getBlockPos().relative(facing);
        setClearAnimalPosition(helper, processPosition);
        return processPosition;
    }

    private static Cow createCow(GameTestHelper helper, BlockPos position) {
        setClearAnimalPosition(helper, position);
        Cow cow = EntityType.COW.create(helper.getLevel());
        if (cow == null) return null;
        cow.setNoAi(true);
        cow.moveTo(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(cow);
        return cow;
    }

    private static void setClearAnimalPosition(GameTestHelper helper, BlockPos position) {
        helper.getLevel().setBlock(position, Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(position.above(), Blocks.AIR.defaultBlockState(), 3);
        helper.getLevel().setBlock(position.below(), Blocks.STONE.defaultBlockState(), 3);
    }

    private static String describeLureState(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                             Cow targetCow, BlockPos processPosition) {
        ItemStack grinderStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
        GrinderModuleItem grinder = (GrinderModuleItem) grinderStack.getItem();
        int range = grinder.getAttractionRange(grinderStack);
        var nearbyCows = helper.getLevel().getEntitiesOfClass(Cow.class,
                        new AABB(machine.getBlockPos()).inflate(range)).stream()
                .map(cow -> cow.blockPosition() + " path="
                        + (cow.getNavigation().getPath() == null ? null : cow.getNavigation().getPath().getTarget())
                        + " inProgress=" + cow.getNavigation().isInProgress())
                .toList();
        var path = targetCow.getNavigation().getPath();
        return "targetCowPos=" + targetCow.blockPosition()
                + ", expectedTarget=" + processPosition
                + ", targetPath=" + (path == null ? null : path.getTarget())
                + ", targetPathInProgress=" + targetCow.getNavigation().isInProgress()
                + ", attractionRange=" + range
                + ", speciesMask=" + grinder.getSpeciesMask(grinderStack)
                + ", nearbyCows=" + nearbyCows;
    }

    private static boolean hasItem(ItemStackHandler handler, net.minecraft.world.item.Item item) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (handler.getStackInSlot(i).is(item)) return true;
        }
        return false;
    }

    private static boolean hasAnyItem(ItemStackHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) return true;
        }
        return false;
    }

    private static void runAtNextModuleTick(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                            Runnable assertion) {
        int tickRate = Config.Machine.GRINDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, () -> {
            ItemStack moduleStack = machine.getModuleHandler().getStackInSlot(GRINDER_SLOT);
            GrinderModuleItem grinder = (GrinderModuleItem) moduleStack.getItem();
            grinder.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, GRINDER_SLOT, moduleStack);
            if (grinder.isRedstoneControlSatisfied(moduleStack, machine, GRINDER_SLOT)) {
                grinder.tickModule(helper.getLevel(), machine.getBlockPos(), machine, GRINDER_SLOT, moduleStack);
            }
            assertion.run();
        });
    }

    private static void runAfterNextModuleTick(GameTestHelper helper, Runnable assertion) {
        int tickRate = Config.Machine.GRINDER_TICK_RATE.get();
        long remainder = Math.floorMod(helper.getLevel().getGameTime(), tickRate);
        int delay = (int) (tickRate - remainder);
        helper.runAfterDelay(delay, assertion);
    }
}