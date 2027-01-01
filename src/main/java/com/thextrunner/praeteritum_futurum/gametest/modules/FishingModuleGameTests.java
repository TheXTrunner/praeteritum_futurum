package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.entity.FishingVisualBobberEntity;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.fishing.FishingLootEngine;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.FishingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.FluidTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

/** GameTests for Fishing loot generation, routing, rod handling, and visual feedback. */
@PrefixGameTestTemplate(false)
public class FishingModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int FISHING_SLOT = 13;

    /** Creates the Fishing Module GameTest suite. */
    public FishingModuleGameTests() {
    }

    /** Checks source-water targeting and open-water validation against vanilla fishing rules.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingUsesSourceWaterAndVanillaOpenWaterConditions(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        BlockPos waterPos = createOpenWaterPool(helper, new BlockPos(8, 2, 8));
        if (!FishingLootEngine.isFishingWater((net.minecraft.server.level.ServerLevel) helper.getLevel(), waterPos)
                || !FishingLootEngine.isOpenWater((net.minecraft.server.level.ServerLevel) helper.getLevel(), waterPos)) {
            helper.fail("A broad source-water pool with clear space above should satisfy vanilla fishing conditions");
            return;
        }

        helper.getLevel().setBlock(waterPos.offset(2, 1, 2), Blocks.STONE.defaultBlockState(), 3);
        if (FishingLootEngine.isOpenWater((net.minecraft.server.level.ServerLevel) helper.getLevel(), waterPos)) {
            helper.fail("A solid block in the tested 5×5×4 open-water area should make the location non-open-water");
            return;
        }
        helper.succeed();
    }

    /** Checks Lure's seconds-based reduction is converted to ticks and the module minimum is preserved.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingLureReductionConvertsSecondsToTicks(GameTestHelper helper) {
        if (FishingLootEngine.calculateCatchCooldownTicks(300, 5.0F, 100) != 200
                || FishingLootEngine.calculateCatchCooldownTicks(600, 15.0F, 100) != 300
                || FishingLootEngine.calculateCatchCooldownTicks(100, 15.0F, 100) != 100) {
            helper.fail("Lure should reduce cooldown by 100 ticks per level without lowering the 100-tick minimum");
            return;
        }
        helper.succeed();
    }

    /** Prefers a farther open-water target but falls back when only a cramped source remains.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingPrefersOpenWaterTarget(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ServerLevel level = (ServerLevel) helper.getLevel();
        BlockPos origin = machine.getBlockPos();
        for (int dx = -FishingLootEngine.TARGET_RANGE; dx <= FishingLootEngine.TARGET_RANGE; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -FishingLootEngine.TARGET_RANGE; dz <= FishingLootEngine.TARGET_RANGE; dz++) {
                    BlockPos candidate = origin.offset(dx, dy, dz);
                    if (level.getFluidState(candidate).is(FluidTags.WATER)) {
                        level.setBlock(candidate, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }

        BlockPos crampedWater = helper.absolutePos(new BlockPos(4, 1, 1));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(crampedWater.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        level.setBlock(crampedWater, Blocks.WATER.defaultBlockState(), 3);
        BlockPos openWater = createOpenWaterPool(helper, new BlockPos(9, 1, 1));

        if (!FishingLootEngine.isFishingWater(level, crampedWater)
                || FishingLootEngine.isOpenWater(level, crampedWater)) {
            helper.fail("The nearer fixture must be eligible source water that fails the open-water condition");
            return;
        }
        if (!FishingLootEngine.isOpenWater(level, openWater)) {
            helper.fail("The farther fixture must satisfy the open-water condition");
            return;
        }
        if (!openWater.equals(FishingLootEngine.findWaterTarget(level, origin))) {
            helper.fail("Fishing should prefer the farther open-water target over nearer enclosed water");
            return;
        }

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlock(openWater.offset(dx, -1, dz), Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(openWater.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        if (!crampedWater.equals(FishingLootEngine.findWaterTarget(level, origin))) {
            helper.fail("Fishing should fall back to the nearest eligible source when no open-water target exists");
            return;
        }
        helper.succeed();
    }

    /** Moves a cached cramped-water fallback to an open-water target when one becomes available.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingCachedFallbackRechecksForOpenWater(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ServerLevel level = (ServerLevel) helper.getLevel();
        BlockPos origin = machine.getBlockPos();
        for (int dx = -FishingLootEngine.TARGET_RANGE; dx <= FishingLootEngine.TARGET_RANGE; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -FishingLootEngine.TARGET_RANGE; dz <= FishingLootEngine.TARGET_RANGE; dz++) {
                    BlockPos candidate = origin.offset(dx, dy, dz);
                    if (level.getFluidState(candidate).is(FluidTags.WATER)) {
                        level.setBlock(candidate, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }

        BlockPos crampedWater = helper.absolutePos(new BlockPos(4, 1, 1));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(crampedWater.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        level.setBlock(crampedWater, Blocks.WATER.defaultBlockState(), 3);

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        machine.getInventoryHandler().setStackInSlot(FISHING_SLOT, new ItemStack(Items.FISHING_ROD));
        fishing.tickModule(level, origin, machine, FISHING_SLOT, moduleStack);

        AABB searchBounds = new AABB(origin).inflate(16.0);
        FishingVisualBobberEntity bobber = level.getEntitiesOfClass(FishingVisualBobberEntity.class, searchBounds)
                .stream().filter(candidate -> candidate.getModuleSlot() == FISHING_SLOT).findFirst().orElse(null);
        if (bobber == null || !bobber.getWaterTarget().equals(crampedWater)) {
            helper.fail("With only cramped source water, Fishing should initially cache its nearest fallback target");
            return;
        }

        BlockPos openWater = createOpenWaterPool(helper, new BlockPos(9, 1, 1));
        if (!FishingLootEngine.isOpenWater(level, openWater)) {
            helper.fail("The newly added pool must satisfy the open-water condition");
            return;
        }

        for (int tick = 0; tick <= 100; tick++) {
            fishing.tickModule(level, origin, machine, FISHING_SLOT, moduleStack);
        }
        if (!bobber.getWaterTarget().equals(openWater)) {
            helper.fail("A cached cramped fallback should move to the available open-water target");
            return;
        }
        helper.succeed();
    }

    /** Checks vanilla catches route to output and the rod retains components while taking durability damage.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingRoutesVanillaLootAndPreservesRodComponentsAndDurability(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.set(DataComponents.CUSTOM_NAME, Component.literal("Test fishing rod"));
        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(FISHING_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, rod.copy());

        createOpenWaterPool(helper, new BlockPos(8, 2, 8));
        fishing.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT, moduleStack);
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));
        fishing.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));

        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(FISHING_SLOT);
        ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
        ItemStack storedRod = machine.getInventoryHandler().getStackInSlot(FISHING_SLOT);
        if (output.isEmpty()) {
            helper.fail("A valid fishing target should route its vanilla loot into the linked output inventory");
            return;
        }
        if (!storedRod.has(DataComponents.CUSTOM_NAME)
                || !Component.literal("Test fishing rod").equals(storedRod.get(DataComponents.CUSTOM_NAME))
                || storedRod.getDamageValue() != 1) {
            helper.fail("The stored fishing rod should retain its components and receive one point of fishing durability damage");
            return;
        }
        if (!machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()) {
            helper.fail("The rod should be transferred from its configured input inventory into the module");
            return;
        }
        helper.succeed();
    }

    /** Checks a Mending rod is repaired using experience from a connected Tank bank.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingMendingRodRepairsFromTankInputBank(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        int tankSlot = GridDirection.UP.getAdjacentSlotIndex(FISHING_SLOT);
        int connectedTankSlot = GridDirection.RIGHT.getAdjacentSlotIndex(tankSlot);
        int outputTankSlot = GridDirection.DOWN.getAdjacentSlotIndex(FISHING_SLOT);
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(connectedTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(outputTankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        if (fishing.getCycledMode(moduleStack, GridDirection.UP, false, machine, FISHING_SLOT)
                != FishingModuleItem.SlotMode.TANK_INPUT) {
            helper.fail("A Tank neighbor should cycle to the distinct Tank INPUT mode without consuming the rod-inventory INPUT limit");
            return;
        }
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.UP, FishingModuleItem.SlotMode.TANK_INPUT,
                fishing.getModuleConfigKey());
        if (fishing.getCycledMode(moduleStack, GridDirection.DOWN, false, machine, FISHING_SLOT)
                != FishingModuleItem.SlotMode.OUTPUT) {
            helper.fail("Fishing should allow one Tank INPUT independently from its Tank OUTPUT destination");
            return;
        }
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.DOWN, FishingModuleItem.SlotMode.OUTPUT,
                fishing.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(FISHING_SLOT, moduleStack);

        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.MENDING).orElseThrow(), 1);
        rod.setDamageValue(6);
        machine.getInventoryHandler().setStackInSlot(FISHING_SLOT, rod);

        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, tankSlot, tankStack);
        if (bank == null || bank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 100),
                IFluidHandler.FluidAction.EXECUTE) != 100) {
            helper.fail("The connected Tank bank should accept the repair XP before the Fishing tick");
            return;
        }
        IFluidHandler outputBank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, outputTankSlot,
                machine.getModuleHandler().getStackInSlot(outputTankSlot));
        if (outputBank == null || outputBank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 100),
                IFluidHandler.FluidAction.EXECUTE) != 100) {
            helper.fail("The catch-XP output Tank should be independent from the Mending input bank");
            return;
        }

        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));

        ItemStack repairedRod = machine.getInventoryHandler().getStackInSlot(FISHING_SLOT);
        FluidStack remainingExperience = bank.getFluidInTank(0);
        if (repairedRod.getDamageValue() != 0 || !remainingExperience.is(ModFluids.EXPERIENCE.get())
                || remainingExperience.getAmount() != 40 || outputBank.getFluidInTank(0).getAmount() != 100) {
            helper.fail("Mending should repair six damage for 60 mB and leave the other 40 mB in the connected Tank bank; damage="
                    + repairedRod.getDamageValue() + ", input fluid=" + remainingExperience.getAmount()
                    + ", output fluid=" + outputBank.getFluidInTank(0).getAmount());
            return;
        }
        helper.succeed();
    }

    /** Checks an unenchanted rod cannot consume experience from its linked Tank.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingRodWithoutMendingDoesNotDrainTankExperience(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        int tankSlot = GridDirection.UP.getAdjacentSlotIndex(FISHING_SLOT);
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.UP, FishingModuleItem.SlotMode.TANK_INPUT,
                fishing.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(FISHING_SLOT, moduleStack);

        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.setDamageValue(6);
        machine.getInventoryHandler().setStackInSlot(FISHING_SLOT, rod);
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, tankSlot, tankStack);
        if (bank == null || bank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 100),
                IFluidHandler.FluidAction.EXECUTE) != 100) {
            helper.fail("The Tank should contain XP before checking that an ordinary rod cannot spend it");
            return;
        }

        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));

        if (machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue() != 6
                || bank.getFluidInTank(0).getAmount() != 100) {
            helper.fail("A rod without Mending must remain damaged and must not consume Tank XP");
            return;
        }
        helper.succeed();
    }

    /** Checks sub-point XP is preserved and a fully repaired rod spends no Tank fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingMendingRodLeavesSubPointExperienceAndSkipsFullRod(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        int tankSlot = GridDirection.UP.getAdjacentSlotIndex(FISHING_SLOT);
        machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.UP, FishingModuleItem.SlotMode.TANK_INPUT,
                fishing.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(FISHING_SLOT, moduleStack);

        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.MENDING).orElseThrow(), 1);
        rod.setDamageValue(6);
        machine.getInventoryHandler().setStackInSlot(FISHING_SLOT, rod);
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(tankSlot);
        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, tankSlot, tankStack);
        if (bank == null || bank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 19),
                IFluidHandler.FluidAction.EXECUTE) != 19) {
            helper.fail("The Tank should accept sub-point experience fluid for the no-partial-XP check");
            return;
        }

        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));
        if (machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue() != 6
                || bank.getFluidInTank(0).getAmount() != 19) {
            helper.fail("Mending must not repair or drain a Tank bank that cannot cover a whole XP point");
            return;
        }

        bank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 1), IFluidHandler.FluidAction.EXECUTE);
        machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).setDamageValue(0);
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));
        if (machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue() != 0
                || bank.getFluidInTank(0).getAmount() != 20) {
            helper.fail("A fully repaired Mending rod must not spend any Tank experience");
            return;
        }
        helper.succeed();
    }

    /** Checks the rod's inline access and confirms the visual bobber does not run fishing logic.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingRodIsAccessibleAndVisualBobberDoesNotRunFishingLogic(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.set(DataComponents.CUSTOM_NAME, Component.literal("Accessible rod"));
        var rodHandler = fishing.getItemHandlerForSide(helper.getLevel(), machine.getBlockPos(), machine,
                FISHING_SLOT, moduleStack, Direction.NORTH);
        if (rodHandler == null || !rodHandler.isItemValid(0, rod)
                || rodHandler.isItemValid(0, new ItemStack(Items.COD))
                || fishing.getInventoryInteractionMode() != IModuleInventoryAccess.InteractionMode.INLINE_ONLY
                || !fishing.usesCenterSlot()
                || fishing.shouldHideSlot(FISHING_SLOT, FISHING_SLOT)
                || fishing.isInsideOverlay(8, 8, 0, 0)
                || !fishing.hidesSlotItemInMachineScreen(moduleStack, machine, FISHING_SLOT)
                || !fishing.isItemValidForInventorySlot(rod, machine, FISHING_SLOT)) {
            helper.fail("The fishing rod should be hidden outside the popup, whose center slot accepts rods only");
            return;
        }
        if (!rodHandler.insertItem(0, rod.copy(), false).isEmpty()) {
            helper.fail("The exposed fishing rod slot should accept a rod");
            return;
        }

        createOpenWaterPool(helper, new BlockPos(8, 2, 8));
        BlockPos waterPos = FishingLootEngine.findWaterTarget(
                (net.minecraft.server.level.ServerLevel) helper.getLevel(), machine.getBlockPos());
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));

        AABB searchBounds = new AABB(machine.getBlockPos()).inflate(16.0);
        var visualBobbers = helper.getLevel().getEntitiesOfClass(FishingVisualBobberEntity.class, searchBounds);
        if (visualBobbers.size() != 1) {
            helper.fail("Active fishing should show exactly one decorative bobber, found " + visualBobbers.size());
            return;
        }
        if (waterPos == null || visualBobbers.getFirst().blockPosition().distManhattan(waterPos) > 1) {
            helper.fail("Active fishing should show one decorative bobber at the selected water target");
            return;
        }
        if (!helper.getLevel().getEntitiesOfClass(FishingHook.class, searchBounds).isEmpty()) {
            helper.fail("Fishing visuals must not create a vanilla fishing bobber that can run fishing logic");
            return;
        }

        int catchCount = FishingModuleItem.getQueuedCatchCount(
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT), helper.getLevel().registryAccess());
        int rodDamage = machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue();
        visualBobbers.getFirst().tick();
        if (FishingModuleItem.getQueuedCatchCount(
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT), helper.getLevel().registryAccess()) != catchCount
                || machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue() != rodDamage) {
            helper.fail("Advancing the cosmetic bobber must not catch loot or damage the rod");
            return;
        }
        ItemStack retrievedRod = rodHandler.extractItem(0, 1, false);
        if (retrievedRod.isEmpty()
                || !Component.literal("Accessible rod").equals(retrievedRod.get(DataComponents.CUSTOM_NAME))
                || retrievedRod.getDamageValue() != rodDamage) {
            helper.fail("The stored fishing rod should remain retrievable from the module slot");
            return;
        }
        if (!rodHandler.insertItem(0, retrievedRod, false).isEmpty()
                || !Component.literal("Accessible rod").equals(
                machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).get(DataComponents.CUSTOM_NAME))) {
            helper.fail("Returning the rod through the popup slot should preserve its item components");
            return;
        }
        machine.getModuleHandler().setStackInSlot(FISHING_SLOT, ItemStack.EMPTY);
        visualBobbers.getFirst().tick();
        if (!visualBobbers.getFirst().isRemoved()) {
            helper.fail("The decorative bobber should remove itself when its Fishing Module is removed");
            return;
        }
        helper.succeed();
    }

    /** Checks the machine overview reports whether the selected Fishing target is open water.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingOverviewReportsOpenWaterStatus(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        List<Component> inactiveTooltip = fishing.getMachineOverviewTooltip(moduleStack, machine, FISHING_SLOT);
        if (!hasTranslation(inactiveTooltip.getLast(),
                "tooltip.praeteritum_futurum.module_status.fishing_target_none")) {
            helper.fail("Fishing overview should report when no target water is selected");
            return;
        }

        BlockPos waterTarget = createOpenWaterPool(helper, new BlockPos(5, 1, 1));
        machine.getInventoryHandler().setStackInSlot(FISHING_SLOT, new ItemStack(Items.FISHING_ROD));
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT, moduleStack);
        BlockPos selectedTarget = helper.getLevel()
                .getEntitiesOfClass(FishingVisualBobberEntity.class, new AABB(machine.getBlockPos()).inflate(16.0))
                .stream()
                .filter(bobber -> bobber.getMachinePos().equals(machine.getBlockPos())
                        && bobber.getModuleSlot() == FISHING_SLOT)
                .map(FishingVisualBobberEntity::getWaterTarget)
                .findFirst()
                .orElse(null);
        if (selectedTarget == null) {
            helper.fail("Active Fishing should publish its selected target through the visual bobber");
            return;
        }

        Component openWaterLine = fishing.getMachineOverviewTooltip(moduleStack, machine, FISHING_SLOT).getLast();
        if (!hasTranslation(openWaterLine,
                "tooltip.praeteritum_futurum.module_status.fishing_open_water")
                || !selectedTarget.equals(waterTarget)) {
            helper.fail("Fishing overview should report when its selected target passes the open-water check");
            return;
        }

        helper.getLevel().setBlock(selectedTarget.offset(2, 1, 2), Blocks.STONE.defaultBlockState(), 3);
        Component crampedWaterLine = fishing.getMachineOverviewTooltip(moduleStack, machine, FISHING_SLOT).getLast();
        if (!hasTranslation(crampedWaterLine,
                "tooltip.praeteritum_futurum.module_status.fishing_not_open_water")) {
            helper.fail("Fishing overview should report when its selected target no longer passes the open-water check");
            return;
        }
        helper.succeed();
    }

    /** Checks rod slot access is restricted to an open inline Fishing Module menu.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingRodInventorySlotRequiresOpenInlineMenu(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        configureFishing(machine, fishing);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(1, player.getInventory(), machine);
        var rodSlot = menu.slots.get(FISHING_SLOT);
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        if (rodSlot.mayPlace(rod) || rodSlot.mayPickup(player)) {
            helper.fail("The fishing rod slot must reject insertion and extraction while the inline menu is closed");
            return;
        }
        if (!menu.setActiveModuleSettingTarget(FISHING_SLOT) || !rodSlot.mayPlace(rod)) {
            helper.fail("Opening the Fishing Module inline menu should allow rod insertion in its center slot");
            return;
        }
        if (rodSlot.mayPlace(new ItemStack(Items.COD))) {
            helper.fail("The Fishing Module center slot should reject items other than fishing rods");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(FISHING_SLOT, rod.copy());
        if (!rodSlot.mayPickup(player)) {
            helper.fail("The Fishing Module center slot should allow rod extraction while its inline menu is open");
            return;
        }
        menu.clicked(FISHING_SLOT, 0, ClickType.PICKUP, player);
        if (!machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).isEmpty()
                || !menu.getCarried().is(Items.FISHING_ROD)) {
            helper.fail("Clicking the center slot should extract the rod without clearing its inline-menu access");
            return;
        }
        helper.succeed();
    }

    /** Checks the Jukebox uses shared module inventory access and only accepts music discs.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void jukeboxUsesSharedModuleInventoryAccess(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int jukeboxSlotIndex = 12;
        machine.getModuleHandler().setStackInSlot(jukeboxSlotIndex, new ItemStack(ModItems.JUKEBOX_MODULE.get()));
        var jukebox = ModItems.JUKEBOX_MODULE.get();
        ItemStack jukeboxStack = machine.getModuleHandler().getStackInSlot(jukeboxSlotIndex);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(1, player.getInventory(), machine);
        var discSlot = menu.slots.get(jukeboxSlotIndex);
        ItemStack disc = new ItemStack(Items.MUSIC_DISC_13);
        var discHandler = jukebox.getItemHandlerForSide(helper.getLevel(), machine.getBlockPos(), machine,
                jukeboxSlotIndex, jukeboxStack, Direction.NORTH);

        if (jukebox.getInventoryInteractionMode() != IModuleInventoryAccess.InteractionMode.INLINE_AND_DIRECT
                || discHandler == null || !discHandler.isItemValid(0, disc)
                || !discSlot.mayPlace(disc) || discSlot.mayPlace(new ItemStack(Items.COD))
                || !discSlot.mayPickup(player)) {
            helper.fail("Jukebox disc access should use the shared API and accept music discs only");
            return;
        }
        if (!menu.setActiveModuleSettingTarget(jukeboxSlotIndex)
                || !discSlot.mayPlace(disc) || discSlot.mayPlace(new ItemStack(Items.COD))) {
            helper.fail("The Jukebox popup center slot should keep the same disc-only filter");
            return;
        }
        helper.succeed();
    }

    /** Checks simultaneous Fishing Modules claim separate valid water targets.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingModulesUseDistinctWaterTargets(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        int firstSlot = 4;
        int secondSlot = FISHING_SLOT;
        configureFishing(machine, fishing, firstSlot);
        configureFishing(machine, fishing, secondSlot);
        machine.getInventoryHandler().setStackInSlot(firstSlot, new ItemStack(Items.FISHING_ROD));
        machine.getInventoryHandler().setStackInSlot(secondSlot, new ItemStack(Items.FISHING_ROD));
        createOpenWaterPool(helper, new BlockPos(8, 2, 8));

        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, secondSlot,
                machine.getModuleHandler().getStackInSlot(secondSlot));

        AABB searchBounds = new AABB(machine.getBlockPos()).inflate(16.0);
        var bobbers = helper.getLevel().getEntitiesOfClass(FishingVisualBobberEntity.class, searchBounds);
        if (bobbers.size() != 2) {
            helper.fail("Two active Fishing Modules should each have their own visual bobber");
            return;
        }
        FishingVisualBobberEntity firstBobber = bobbers.stream()
                .filter(bobber -> bobber.getModuleSlot() == firstSlot).findFirst().orElse(null);
        FishingVisualBobberEntity secondBobber = bobbers.stream()
                .filter(bobber -> bobber.getModuleSlot() == secondSlot).findFirst().orElse(null);
        if (firstBobber == null || secondBobber == null) {
            helper.fail("Each visual bobber should identify its Fishing Module slot");
            return;
        }
        if (firstBobber.getWaterTarget().equals(secondBobber.getWaterTarget())) {
            helper.fail("Each Fishing Module must claim a distinct source-water block");
            return;
        }
        if (!firstBobber.blockPosition().equals(firstBobber.getWaterTarget())
                || !secondBobber.blockPosition().equals(secondBobber.getWaterTarget())) {
            helper.fail("Each bobber should visually follow the water source claimed by its own module");
            return;
        }
        helper.succeed();
    }

    /** Checks a module waits until another source-water target becomes available.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingModulesWaitForAnUnclaimedWaterTarget(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        int firstSlot = 4;
        int secondSlot = FISHING_SLOT;
        configureFishing(machine, fishing, firstSlot);
        configureFishing(machine, fishing, secondSlot);
        machine.getInventoryHandler().setStackInSlot(firstSlot, new ItemStack(Items.FISHING_ROD));
        machine.getInventoryHandler().setStackInSlot(secondSlot, new ItemStack(Items.FISHING_ROD));

        BlockPos firstWater = helper.absolutePos(new BlockPos(8, 2, 8));
        helper.getLevel().setBlock(firstWater, Blocks.WATER.defaultBlockState(), 3);
        helper.getLevel().setBlock(firstWater.above(), Blocks.AIR.defaultBlockState(), 3);
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, secondSlot,
                machine.getModuleHandler().getStackInSlot(secondSlot));

        AABB searchBounds = new AABB(machine.getBlockPos()).inflate(16.0);
        var bobbers = helper.getLevel().getEntitiesOfClass(FishingVisualBobberEntity.class, searchBounds);
        if (bobbers.size() != 1 || bobbers.getFirst().getModuleSlot() != firstSlot
                || !bobbers.getFirst().getWaterTarget().equals(firstWater)) {
            helper.fail("A Fishing Module must wait when its only source-water block is claimed by another module; "
                    + "firstWater=" + firstWater + ", bobbers=" + bobbers.stream()
                    .map(bobber -> bobber.getModuleSlot() + "@" + bobber.getWaterTarget()).toList());
            return;
        }

        BlockPos secondWater = helper.absolutePos(new BlockPos(9, 2, 8));
        helper.getLevel().setBlock(secondWater, Blocks.WATER.defaultBlockState(), 3);
        helper.getLevel().setBlock(secondWater.above(), Blocks.AIR.defaultBlockState(), 3);
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, secondSlot,
                machine.getModuleHandler().getStackInSlot(secondSlot));
        bobbers = helper.getLevel().getEntitiesOfClass(FishingVisualBobberEntity.class, searchBounds);
        FishingVisualBobberEntity secondBobber = bobbers.stream()
                .filter(bobber -> bobber.getModuleSlot() == secondSlot).findFirst().orElse(null);
        if (bobbers.size() != 2 || secondBobber == null
                || !secondBobber.getWaterTarget().equals(secondWater)) {
            helper.fail("A waiting Fishing Module should claim the newly available source-water block");
            return;
        }
        helper.succeed();
    }

    /** Checks a full catch queue pauses fishing without damaging the rod or spawning hooks.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingDoesNotConsumeRodOrSpawnHooksWhenOutputQueueIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        FishingModuleItem.saveFishingRod(moduleStack, rod, helper.getLevel().registryAccess());
        ItemStackHandler fullBuffer = new ItemStackHandler(FishingModuleItem.OUTPUT_BUFFER_SIZE);
        for (int slot = 0; slot < fullBuffer.getSlots(); slot++) {
            fullBuffer.setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        FishingModuleItem.saveOutputBuffer(moduleStack, fullBuffer, helper.getLevel().registryAccess());
        machine.getModuleHandler().setStackInSlot(FISHING_SLOT, moduleStack);
        createOpenWaterPool(helper, new BlockPos(8, 2, 8));

        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));

        ItemStack storedRod = machine.getInventoryHandler().getStackInSlot(FISHING_SLOT);
        AABB searchBounds = new AABB(machine.getBlockPos()).inflate(16.0);
        if (storedRod.getDamageValue() != 0
                || !FishingModuleItem.loadFishingRod(machine.getModuleHandler().getStackInSlot(FISHING_SLOT),
                helper.getLevel().registryAccess()).isEmpty()
                || FishingModuleItem.getQueuedCatchCount(moduleStack, helper.getLevel().registryAccess())
                != FishingModuleItem.OUTPUT_BUFFER_SIZE * 64
                || !helper.getLevel().getEntitiesOfClass(FishingHook.class, searchBounds).isEmpty()) {
            helper.fail("A full queue must pause fishing without consuming the rod or leaving a hook entity");
            return;
        }
        helper.succeed();
    }

    /** Checks replacing the only water target does not reset the active catch cooldown.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fishingWaterReplacementDoesNotResetCatchCooldown(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        FishingModuleItem fishing = ModItems.FISHING_MODULE.get();
        ItemStack moduleStack = configureFishing(machine, fishing);
        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(FISHING_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.FISHING_ROD));
        BlockPos waterPos = helper.absolutePos(new BlockPos(8, 2, 8));
        ServerLevel serverLevel = (ServerLevel) helper.getLevel();
        BlockPos origin = machine.getBlockPos();
        for (int dx = -FishingLootEngine.TARGET_RANGE; dx <= FishingLootEngine.TARGET_RANGE; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -FishingLootEngine.TARGET_RANGE; dz <= FishingLootEngine.TARGET_RANGE; dz++) {
                    BlockPos candidate = origin.offset(dx, dy, dz);
                    if (serverLevel.getFluidState(candidate).is(net.minecraft.tags.FluidTags.WATER)) {
                        serverLevel.setBlock(candidate, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    serverLevel.setBlock(waterPos.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        helper.getLevel().setBlock(waterPos, Blocks.WATER.defaultBlockState(), 3);
        if (!FishingLootEngine.isFishingWater(
                (net.minecraft.server.level.ServerLevel) helper.getLevel(), waterPos)) {
            helper.fail("The cooldown test's water fixture must be a loaded source block at " + waterPos
                    + "; state=" + helper.getLevel().getBlockState(waterPos)
                    + ", fluid=" + helper.getLevel().getFluidState(waterPos)
                    + ", waterTag=" + helper.getLevel().getFluidState(waterPos).is(FluidTags.WATER)
                    + ", source=" + helper.getLevel().getFluidState(waterPos).isSource()
                    + ", surface=" + helper.getLevel().getBlockState(waterPos.above()));
            return;
        }

        fishing.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT, moduleStack);
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));
        int rodDamageAfterCatch = machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue();
        if (rodDamageAfterCatch != 1) {
            helper.fail("The single source-water target should produce an initial catch before testing its cooldown");
            return;
        }

        helper.getLevel().setBlock(waterPos, Blocks.AIR.defaultBlockState(), 3);
        fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                machine.getModuleHandler().getStackInSlot(FISHING_SLOT));
        helper.getLevel().setBlock(waterPos, Blocks.WATER.defaultBlockState(), 3);

        for (int tick = 0; tick < 30; tick++) {
            fishing.tickModule(helper.getLevel(), machine.getBlockPos(), machine, FISHING_SLOT,
                    machine.getModuleHandler().getStackInSlot(FISHING_SLOT));
        }

        if (machine.getInventoryHandler().getStackInSlot(FISHING_SLOT).getDamageValue() != rodDamageAfterCatch) {
            helper.fail("Removing and replacing the only water target must not shorten the active fishing cooldown");
            return;
        }
        helper.succeed();
    }

    /** Places the machine fixture and reports failure if its block entity is absent.
     *
     * @param helper active GameTest helper
     * @return placed machine, or {@code null} after recording a failure
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

    /** Installs Fishing in the suite's standard module slot with linked input and output inventories.
     *
     * @param machine machine receiving Fishing and its linked inventories
     * @param fishing Fishing Module implementation to install
     * @return installed Fishing Module stack
     */
    private static ItemStack configureFishing(MachineFrameworkBlockEntity machine, FishingModuleItem fishing) {
        return configureFishing(machine, fishing, FISHING_SLOT);
    }

    /** Installs Fishing and links adjacent inventories in its configured rod-input and catch-output directions.
     *
     * @param machine machine receiving Fishing and its linked inventories
     * @param fishing Fishing Module implementation to install
     * @param slotIndex module-grid slot for Fishing
     * @return installed Fishing Module stack
     */
    private static ItemStack configureFishing(MachineFrameworkBlockEntity machine, FishingModuleItem fishing,
                                              int slotIndex) {
        ItemStack moduleStack = new ItemStack(fishing);
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.LEFT, FishingModuleItem.SlotMode.INPUT,
                fishing.getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(moduleStack, GridDirection.RIGHT, FishingModuleItem.SlotMode.OUTPUT,
                fishing.getModuleConfigKey());
        machine.getModuleHandler().setStackInSlot(slotIndex, moduleStack);
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(slotIndex),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(slotIndex),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        return moduleStack;
    }

    /** Builds a 5-by-5, two-source-layer pool with two clear air layers above its center.
     *
     * @param helper GameTest access for translating and filling world positions
     * @param localWaterPos pool center relative to the test template
     * @return absolute position of the pool's center water block
     */
    private static BlockPos createOpenWaterPool(GameTestHelper helper, BlockPos localWaterPos) {
        BlockPos waterPos = helper.absolutePos(localWaterPos);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                helper.getLevel().setBlock(waterPos.offset(x, -1, z), Blocks.WATER.defaultBlockState(), 3);
                helper.getLevel().setBlock(waterPos.offset(x, 0, z), Blocks.WATER.defaultBlockState(), 3);
                helper.getLevel().setBlock(waterPos.offset(x, 1, z), Blocks.AIR.defaultBlockState(), 3);
                helper.getLevel().setBlock(waterPos.offset(x, 2, z), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        return waterPos;
    }

    /** Checks that a component uses the expected translation key and leading arguments.
     *
     * @param component component to inspect
     * @param key expected translation key
     * @param args expected leading translation arguments
     * @return whether the component matches the key and supplied argument prefix
     */
    private static boolean hasTranslation(Component component, String key, Object... args) {
        if (!(component.getContents() instanceof TranslatableContents contents) || !contents.getKey().equals(key)) {
            return false;
        }
        Object[] actualArgs = contents.getArgs();
        if (actualArgs.length < args.length) return false;
        for (int index = 0; index < args.length; index++) {
            if (!args[index].equals(actualArgs[index])) return false;
        }
        return true;
    }
}