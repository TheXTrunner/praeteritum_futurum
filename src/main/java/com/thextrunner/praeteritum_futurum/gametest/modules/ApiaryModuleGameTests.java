package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.api.module.ProcessingMode;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.ApiaryBeeHome;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ApiaryModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.mixin.BeeAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** GameTests for Apiary configuration, bee storage, honey production, and cleanup. */
@PrefixGameTestTemplate(false)
public class ApiaryModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int CENTER_MODULE_SLOT = 13;

    /** Creates the stateless GameTest suite instance. */
    public ApiaryModuleGameTests() {
    }

    /** Verifies Apiary direction modes and per-mode link limits.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void apiaryHasProcessingDirectionConfiguration(GameTestHelper helper) {
        ApiaryModuleItem apiary = ModItems.APIARY_MODULE.get();
        ItemStack stack = new ItemStack(apiary);
        ProcessingMode[] modes = apiary.getSupportedModes();
        if (modes.length != 3 || modes[0] != ApiaryModuleItem.SlotMode.DISABLED
                || modes[1] != ApiaryModuleItem.SlotMode.INPUT
                || modes[2] != ApiaryModuleItem.SlotMode.OUTPUT) {
            helper.fail("Apiary should expose the standard disabled, input, and output processing modes");
            return;
        }
        if (apiary.getMaxInputs() != 2 || apiary.getMaxOutputs() != 2) {
            helper.fail("Apiary should allow up to two configured input and output inventories");
            return;
        }

        ProcessingModuleItem.setSlotMode(stack, GridDirection.LEFT, ApiaryModuleItem.SlotMode.INPUT,
                apiary.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(stack, GridDirection.RIGHT, ApiaryModuleItem.SlotMode.OUTPUT,
                apiary.getModuleConfigKey());
        if (apiary.getSlotModes(stack).get(GridDirection.LEFT) != ApiaryModuleItem.SlotMode.INPUT
                || apiary.getSlotModes(stack).get(GridDirection.RIGHT) != ApiaryModuleItem.SlotMode.OUTPUT) {
            helper.fail("Apiary should save and load configured input and output directions");
            return;
        }
        helper.succeed();
    }

    /** Verifies blueprints preserve configuration without copying stored bees or honey.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void apiaryBlueprintDoesNotCopyStoredBeesOrHoney(GameTestHelper helper) {
        ApiaryModuleItem apiary = ModItems.APIARY_MODULE.get();
        ItemStack stack = new ItemStack(apiary);
        CompoundTag apiaryData = new CompoundTag();
        ListTag bees = new ListTag();
        bees.add(new CompoundTag());
        apiaryData.put("Bees", bees);
        apiaryData.putInt("HoneyLevel", 4);
        CompoundTag moduleData = new CompoundTag();
        moduleData.put(ApiaryModuleItem.APIARY_DATA_KEY, apiaryData);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(moduleData));
        ProcessingModuleItem.setSlotMode(stack, GridDirection.LEFT, ApiaryModuleItem.SlotMode.INPUT,
                apiary.getModuleConfigKey());

        CompoundTag blueprintData = apiary.getBlueprintData(stack);
        ItemStack blueprintStack = new ItemStack(apiary);
        blueprintStack.set(DataComponents.CUSTOM_DATA, CustomData.of(blueprintData));
        if (blueprintData.contains(ApiaryModuleItem.APIARY_DATA_KEY)
                || ApiaryModuleItem.getApiaryBeeCount(blueprintStack) != 0
                || ApiaryModuleItem.getApiaryHoneyLevel(blueprintStack) != 0
                || apiary.getSlotModes(blueprintStack).get(GridDirection.LEFT) != ApiaryModuleItem.SlotMode.INPUT) {
            helper.fail("Blueprints should retain Apiary configuration without cloning its bees or honey");
            return;
        }
        helper.succeed();
    }

    /** Verifies legacy machine-owned Apiary state migrates once into the module stack.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void apiaryMigratesLegacyMachineDataOnce(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        MachineFrameworkBlockEntity machine = createApiaryMachine(helper, machinePos);
        if (machine == null) return;

        CompoundTag legacyData = new CompoundTag();
        legacyData.put("Modules", machine.getModuleHandler().serializeNBT(helper.getLevel().registryAccess()));
        ListTag legacyBees = new ListTag();
        CompoundTag occupant = new CompoundTag();
        occupant.put("Bee", new CompoundTag());
        occupant.putLong("EnteredAt", 123L);
        legacyBees.add(occupant);
        legacyData.put("ApiaryBees", legacyBees);
        legacyData.putInt("ApiaryHoneyLevel", 4);

        machine.loadAdditional(legacyData, helper.getLevel().registryAccess());
        int apiarySlot = CENTER_MODULE_SLOT - 1;
        ItemStack apiaryStack = machine.getModuleHandler().getStackInSlot(apiarySlot);
        if (ApiaryModuleItem.getApiaryBeeCount(apiaryStack) != 1) {
            helper.fail("migrated bees=" + ApiaryModuleItem.getApiaryBeeCount(apiaryStack));
            return;
        }
        if (ApiaryModuleItem.getApiaryHoneyLevel(apiaryStack) != 4) {
            helper.fail("migrated honey=" + ApiaryModuleItem.getApiaryHoneyLevel(apiaryStack));
            return;
        }
        if (legacyData.contains("ApiaryBees") || legacyData.contains("ApiaryHoneyLevel")) {
            helper.fail("legacy Apiary keys were not removed");
            return;
        }

        ApiaryModuleItem.setApiaryHoneyLevel(apiaryStack, 2);
        legacyData.put("Modules", machine.getModuleHandler().serializeNBT(helper.getLevel().registryAccess()));
        machine.loadAdditional(legacyData, helper.getLevel().registryAccess());
        ItemStack reloadedStack = machine.getModuleHandler().getStackInSlot(apiarySlot);
        if (ApiaryModuleItem.getApiaryBeeCount(reloadedStack) != 1
                || ApiaryModuleItem.getApiaryHoneyLevel(reloadedStack) != 2) {
            helper.fail("A later load must not reapply stale machine-owned Apiary state");
            return;
        }
        helper.succeed();
    }

    /** Verifies an OPEN I/O face alone is not registered as a vanilla bee home.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void openIoFaceDoesNotMakeMachineAVanillaBeeHome(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(CENTER_MODULE_SLOT, ioStack);
        if (machine.getEffectiveFaceMode(RelativeSide.FRONT) != IoModuleItem.FaceMode.OPEN) {
            helper.fail("The machine should have an OPEN front IO face for the bee-home compatibility check");
            return;
        }

        if (level.getPoiManager().getType(machinePos).isPresent()) {
            helper.fail("An OPEN IO face should not register the machine as a vanilla point of interest");
            return;
        }
        if (level.getBlockEntity(machinePos) instanceof BeehiveBlockEntity) {
            helper.fail("The Machine Framework should not be mistaken for a vanilla beehive block entity");
            return;
        }

        helper.succeed();
    }

    /** Verifies a returning bee can be stored at a configured open Apiary entrance.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void apiaryStoresBeeAtConfiguredOpenFace(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        MachineFrameworkBlockEntity machine = createApiaryMachine(helper, machinePos);
        if (machine == null) return;
        Direction front = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);

        Bee bee = EntityType.BEE.create(level);
        if (bee == null) {
            helper.fail("Could not create bee for Apiary home test");
            return;
        }
        bee.setHivePos(machinePos);
        ((BeeAccessor) bee).praeteritumFuturum$setHasNectar(true);
        bee.moveTo(machinePos.getX() + 0.5D + front.getStepX(), machinePos.getY() + 0.5D,
                machinePos.getZ() + 0.5D + front.getStepZ(), 0.0F, 0.0F);
        level.addFreshEntity(bee);

        if (!ApiaryBeeHome.tryEnter(bee)) {
            helper.fail("Apiary should accept a returning bee positioned at its configured OPEN entrance; pos="
                    + bee.blockPosition() + ", home=" + bee.getHivePos() + ", nectar=" + bee.hasNectar());
            return;
        }
        int apiarySlot = ApiaryBeeHome.getApiaryModuleSlot(machine);
        if (bee.isAlive() || apiarySlot < 0
                || ApiaryModuleItem.getApiaryBeeCount(machine.getModuleHandler().getStackInSlot(apiarySlot)) != 1) {
            helper.fail("Apiary should store and remove a bee accepted at its configured OPEN entrance");
            return;
        }
        ItemStack apiaryStack = machine.getModuleHandler().getStackInSlot(apiarySlot);
        CustomData moduleData = apiaryStack.get(DataComponents.CUSTOM_DATA);
        if (moduleData == null
                || moduleData.copyTag().getCompound("ApiaryData").getList("Bees", CompoundTag.TAG_COMPOUND).size() != 1) {
            helper.fail("The Apiary module should store the bee data on its own item stack");
            return;
        }
        helper.succeed();
    }

    /** Verifies a bee can navigate to and enter through the configured open Apiary face.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 300,
            batch = "apiaryBeeNavigation")
    public static void returningBeeNavigatesToOpenApiaryFace(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        MachineFrameworkBlockEntity machine = createApiaryMachine(helper, machinePos);
        if (machine == null) return;
        Direction front = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos beePos = machinePos.relative(front, 4);
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos routePos = machinePos.relative(front, distance);
            level.setBlock(routePos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(routePos.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }

        Bee bee = EntityType.BEE.create(level);
        if (bee == null) {
            helper.fail("Could not create bee for Apiary navigation test");
            return;
        }
        bee.setHivePos(machinePos);
        ((BeeAccessor) bee).praeteritumFuturum$setHasNectar(true);
        bee.moveTo(beePos.getX() + 0.5D, beePos.getY() + 0.5D, beePos.getZ() + 0.5D, 0.0F, 0.0F);
        level.addFreshEntity(bee);

        helper.runAfterDelay(200, () -> {
            int apiarySlot = ApiaryBeeHome.getApiaryModuleSlot(machine);
            int beeCount = apiarySlot < 0 ? 0
                    : ApiaryModuleItem.getApiaryBeeCount(machine.getModuleHandler().getStackInSlot(apiarySlot));
            if (beeCount != 1 || bee.isAlive()) {
                var path = bee.getNavigation().getPath();
                helper.fail("A returning bee should navigate to and enter through the configured OPEN Apiary face; "
                        + "stored=" + beeCount + ", alive=" + bee.isAlive()
                        + ", pos=" + bee.blockPosition() + ", rawHome="
                        + ((BeeAccessor) bee).praeteritumFuturum$getHivePos() + ", pathHome=" + bee.getHivePos()
                        + ", nectar=" + bee.hasNectar() + ", wantsHome="
                        + ((BeeAccessor) bee).praeteritumFuturum$wantsToEnterHive()
                        + ", path=" + (path == null ? null : path.getTarget()));
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies a stored bee exits through an open face after its occupation interval.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 700)
    public static void apiaryReleasesBeeThroughOpenFaceAfterHiveRest(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        MachineFrameworkBlockEntity machine = createApiaryMachine(helper, machinePos);
        if (machine == null) return;
        long previousDayTime = level.getDayTime();
        level.setDayTime(6_000L);
        Direction front = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);

        Bee bee = EntityType.BEE.create(level);
        if (bee == null) {
            helper.fail("Could not create bee for Apiary release test");
            return;
        }
        bee.setHivePos(machinePos);
        bee.moveTo(machinePos.getX() + 0.5D + front.getStepX(), machinePos.getY() + 0.5D,
                machinePos.getZ() + 0.5D + front.getStepZ(), 0.0F, 0.0F);
        int apiarySlot = ApiaryBeeHome.getApiaryModuleSlot(machine);
        if (apiarySlot < 0 || !ApiaryModuleItem.storeBee(machine, apiarySlot, bee)) {
            helper.fail("Apiary should store a bee before testing its release interval");
            return;
        }
        ItemStack apiaryStack = machine.getModuleHandler().getStackInSlot(apiarySlot);
        ApiaryModuleItem.setStoredApiaryBeeEnteredAt(apiaryStack, 0,
                level.getGameTime() - BeehiveBlockEntity.MIN_OCCUPATION_TICKS_NECTARLESS - 1L);
        MachineFrameworkBlockEntity.serverTick(level, machinePos, level.getBlockState(machinePos), machine);
        level.setDayTime(previousDayTime);

        if (ApiaryModuleItem.getApiaryBeeCount(apiaryStack) != 0) {
            helper.fail("A mature occupant should leave the Apiary through its OPEN face in daylight");
            return;
        }
        if (level.getEntitiesOfClass(Bee.class, new AABB(machinePos).inflate(4.0D)).isEmpty()) {
            helper.fail("The stored bee should be restored into the world outside its OPEN face");
            return;
        }
        helper.succeed();
    }

    /** Verifies breaking a machine releases its stored bees into the world.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void breakingMachineReleasesStoredBees(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        MachineFrameworkBlockEntity machine = createApiaryMachine(helper, machinePos);
        if (machine == null) return;
        Direction front = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);

        Bee bee = EntityType.BEE.create(level);
        if (bee == null) {
            helper.fail("Could not create bee for Apiary block-removal test");
            return;
        }
        bee.moveTo(machinePos.getX() + 0.5D + front.getStepX(), machinePos.getY() + 0.5D,
                machinePos.getZ() + 0.5D + front.getStepZ(), 0.0F, 0.0F);
        int apiarySlot = ApiaryBeeHome.getApiaryModuleSlot(machine);
        if (apiarySlot < 0 || !ApiaryModuleItem.storeBee(machine, apiarySlot, bee)) {
            helper.fail("Apiary should store a bee before testing machine removal");
            return;
        }

        level.destroyBlock(machinePos, false);
        if (!level.getEntitiesOfClass(Bee.class, new AABB(machinePos).inflate(4.0D)).isEmpty()) {
            helper.succeed();
            return;
        }
        helper.fail("Breaking a machine should release its stored bee instead of deleting it");
    }

    /** Verifies a full Apiary consumes a glass bottle and routes a honey bottle to output.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 40)
    public static void apiaryBottlesFullHoneyIntoOutputInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createProcessingApiaryMachine(helper, Items.GLASS_BOTTLE);
        if (machine == null) return;

        helper.runAfterDelay(5, () -> {
            ItemStack input = machine.getInventoryHandler().getStackInSlot(CENTER_MODULE_SLOT - 1);
            ItemStack output = machine.getInventoryHandler().getStackInSlot(CENTER_MODULE_SLOT + 1);
            ItemStack apiaryStack = machine.getModuleHandler().getStackInSlot(CENTER_MODULE_SLOT);
            CustomData moduleData = apiaryStack.get(DataComponents.CUSTOM_DATA);
            int honeyLevel = moduleData == null ? 0
                    : moduleData.copyTag().getCompound("ApiaryData").getInt("HoneyLevel");
            if (!input.isEmpty() || !output.is(Items.HONEY_BOTTLE) || output.getCount() != 1 || honeyLevel != 0) {
                helper.fail("A full Apiary should consume one glass bottle and output one honey bottle");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies harvesting a full Apiary with shears produces three honeycombs and one damage.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 40)
    public static void apiaryUsesShearsForThreeHoneycombs(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createProcessingApiaryMachine(helper, Items.SHEARS);
        if (machine == null) return;

        helper.runAfterDelay(5, () -> {
            ItemStack input = machine.getInventoryHandler().getStackInSlot(CENTER_MODULE_SLOT - 1);
            ItemStack output = machine.getInventoryHandler().getStackInSlot(CENTER_MODULE_SLOT + 1);
            ItemStack apiaryStack = machine.getModuleHandler().getStackInSlot(CENTER_MODULE_SLOT);
            CustomData moduleData = apiaryStack.get(DataComponents.CUSTOM_DATA);
            int honeyLevel = moduleData == null ? 0
                    : moduleData.copyTag().getCompound("ApiaryData").getInt("HoneyLevel");
            if (!input.is(Items.SHEARS) || input.getDamageValue() != 1
                    || !output.is(Items.HONEYCOMB) || output.getCount() != 3 || honeyLevel != 0) {
                helper.fail("A full Apiary should damage shears once and output three honeycombs");
                return;
            }
            helper.succeed();
        });
    }

    /** Verifies a full output inventory prevents honey harvesting and preserves its input.
     *
     * @param helper active GameTest helper
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 40)
    public static void apiaryDoesNotHarvestWhenOutputIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createProcessingApiaryMachine(helper, Items.GLASS_BOTTLE);
        if (machine == null) return;
        machine.getInventoryHandler().setStackInSlot(CENTER_MODULE_SLOT + 1,
                new ItemStack(Items.HONEYCOMB, 64));

        helper.runAfterDelay(5, () -> {
            ItemStack input = machine.getInventoryHandler().getStackInSlot(CENTER_MODULE_SLOT - 1);
            ItemStack output = machine.getInventoryHandler().getStackInSlot(CENTER_MODULE_SLOT + 1);
            ItemStack apiaryStack = machine.getModuleHandler().getStackInSlot(CENTER_MODULE_SLOT);
            if (!input.is(Items.GLASS_BOTTLE) || !output.is(Items.HONEYCOMB) || output.getCount() != 64
                    || ApiaryModuleItem.getApiaryHoneyLevel(apiaryStack) != 5) {
                helper.fail("The Apiary should keep its honey and input bottle when no output space is available");
                return;
            }
            helper.succeed();
        });
    }

    /** Creates a machine configured with an Apiary, adjacent input/output inventories, and full honey.
     *
     * @param helper active GameTest helper
     * @param inputItem item placed in the Apiary input inventory
     * @return configured machine, or {@code null} if its block entity could not be created
     */
    private static MachineFrameworkBlockEntity createProcessingApiaryMachine(GameTestHelper helper, net.minecraft.world.item.Item inputItem) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }

        ItemStack apiaryStack = new ItemStack(ModItems.APIARY_MODULE.get());
        CompoundTag apiaryData = new CompoundTag();
        apiaryData.putInt("HoneyLevel", 5);
        CompoundTag moduleData = new CompoundTag();
        moduleData.put("ApiaryData", apiaryData);
        apiaryStack.set(DataComponents.CUSTOM_DATA, CustomData.of(moduleData));
        ProcessingModuleItem.setSlotMode(apiaryStack, GridDirection.LEFT, ApiaryModuleItem.SlotMode.INPUT,
                ModItems.APIARY_MODULE.get().getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(apiaryStack, GridDirection.RIGHT, ApiaryModuleItem.SlotMode.OUTPUT,
                ModItems.APIARY_MODULE.get().getModuleConfigKey());

        machine.getModuleHandler().setStackInSlot(CENTER_MODULE_SLOT, apiaryStack);
        machine.getModuleHandler().setStackInSlot(CENTER_MODULE_SLOT - 1,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(CENTER_MODULE_SLOT + 1,
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getInventoryHandler().setStackInSlot(CENTER_MODULE_SLOT - 1, new ItemStack(inputItem));
        return machine;
    }

    /** Creates a machine with an Apiary module and a clear OPEN front face.
     *
     * @param helper active GameTest helper
     * @param machinePos absolute position where the machine is created
     * @return configured machine, or {@code null} if its block entity could not be created
     */
    private static MachineFrameworkBlockEntity createApiaryMachine(GameTestHelper helper, BlockPos machinePos) {
        var level = helper.getLevel();
        level.setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(CENTER_MODULE_SLOT, ioStack);
        machine.getModuleHandler().setStackInSlot(CENTER_MODULE_SLOT - 1,
                new ItemStack(ModItems.APIARY_MODULE.get()));
        Direction front = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        level.setBlock(machinePos.relative(front), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        return machine;
    }
}