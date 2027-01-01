package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.api.fluid.FluidContainerAdapters;
import com.thextrunner.praeteritum_futurum.api.module.IModuleInventoryAccess;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.ExperienceSiphonItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.ProcessingModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.TankModuleItem;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.fluid.FluidTransfer;
import com.thextrunner.praeteritum_futurum.screen.MachineInfoMenu;
import com.thextrunner.praeteritum_futurum.network.ServerboundTankModuleActionPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.concurrent.atomic.AtomicReference;

/** GameTests for Tank bank storage, container transfers, XP conversion, fluid recovery, and I/O integration. */
@PrefixGameTestTemplate(false)
public class TankModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";
    private static final int TANK_SLOT = 13;

    /** Creates the Tank Module GameTest suite. */
    public TankModuleGameTests() {
    }

    /** Checks Tank and Filter container adapters choose the lexically first matching registered adapter.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankAndFilterUseDeterministicallySelectedFluidContainerAdapters(GameTestHelper helper) {
        FluidContainerAdapters.register(
                ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "gametest_adapter_z"),
                container -> container.is(Items.BOWL)
                        ? new ConsumingBowlFluidHandler(container, 750, Fluids.WATER) : null);
        FluidContainerAdapters.register(
                ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "gametest_adapter_a"),
                container -> container.is(Items.BOWL)
                        ? new ConsumingBowlFluidHandler(container, 333, Fluids.WATER) : null);

        FluidStack sampled = FilterModuleItem.sampleFluidFromContainer(new ItemStack(Items.BOWL));
        if (sampled.getAmount() != 333 || !sampled.is(Fluids.WATER)) {
            helper.fail("Filter sampling should select the lexically first matching adapter, independent of registration order");
            return;
        }

        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.BOWL, 2));

        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER);
        if (!transferred || tank.getFluidAmount() != 333
                || !menu.getCarried().is(Items.BOWL) || menu.getCarried().getCount() != 1) {
            helper.fail("A registered consumable container should transfer fluid and decrement the held stack; tank="
                    + tank.getFluidAmount() + " mB, carried=" + menu.getCarried());
            return;
        }
        helper.succeed();
    }

    /** Checks other tagged experience fluids remain filterable but cannot be converted by a vanilla Glass Bottle.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void taggedExperienceFluidStaysFilterableButCannotFillVanillaBottle(GameTestHelper helper) {
        Fluid otherExperienceFluid = ModFluids.FLOWING_EXPERIENCE.get();
        FluidStack alternateSample = new FluidStack(otherExperienceFluid, 140);
        if (!alternateSample.is(Tags.Fluids.EXPERIENCE)) {
            helper.fail("The alternate experience fluid should be included in the shared experience tag");
            return;
        }

        FluidContainerAdapters.register(
                ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "gametest_tagged_experience_container"),
                container -> container.is(Items.BUNDLE)
                        ? new ConsumingBowlFluidHandler(container, 140, otherExperienceFluid) : null);
        FluidStack sampled = FilterModuleItem.sampleFluidFromContainer(new ItemStack(Items.BUNDLE));
        if (sampled.getFluid() != otherExperienceFluid || sampled.getAmount() != 140) {
            helper.fail("Filter sampling should retain the identity and amount of another tagged experience fluid");
            return;
        }

        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(alternateSample, IFluidHandler.FluidAction.EXECUTE);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.GLASS_BOTTLE));
        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER);
        if (transferred || tank.getFluidAmount() != alternateSample.getAmount()
                || !tank.getFluid().is(otherExperienceFluid) || !menu.getCarried().is(Items.GLASS_BOTTLE)) {
            helper.fail("A Glass Bottle must not convert or drain another tagged experience fluid; tank="
                    + tank.getFluid() + ", carried=" + menu.getCarried());
            return;
        }
        helper.succeed();
    }

    /** Checks Tank overlay fluid height and sprite offset scale with stored amount and clamp at capacity.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankOverlayFillHeightTracksStoredAmount(GameTestHelper helper) {
        if (TankModuleItem.getFluidFillHeight(0) != 0
                || TankModuleItem.getFluidFillHeight(TankModuleItem.CAPACITY / 2) != 8
                || TankModuleItem.getFluidFillHeight(1) != 1
                || TankModuleItem.getFluidFillHeight(TankModuleItem.CAPACITY) != 16
                || TankModuleItem.getFluidFillHeight(TankModuleItem.CAPACITY * 2) != 16) {
            helper.fail("Tank overlay fill height should scale with stored fluid and stay within the full 16-pixel slot");
            return;
        }
        if (TankModuleItem.getFluidTextureVOffset(TankModuleItem.CAPACITY / 2) != 8
                || TankModuleItem.getFluidTextureVOffset(1) != 15
                || TankModuleItem.getFluidTextureVOffset(TankModuleItem.CAPACITY) != 0) {
            helper.fail("Tank overlay should crop the fluid sprite from its lower edge as the tank fills");
            return;
        }
        helper.succeed();
    }

    /** Checks legacy connected-bank contents normalize into the lowest occupied Tank slots.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void legacyTankBankContentsCompactIntoLowestTank(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int upperSlot = TANK_SLOT;
        int lowerSlot = GridDirection.DOWN.getAdjacentSlotIndex(upperSlot, machine.getGridRows());
        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        machine.getModuleHandler().setStackInSlot(upperSlot, new ItemStack(tankModule));
        machine.getModuleHandler().setStackInSlot(lowerSlot, new ItemStack(tankModule));
        FluidTank upperTank = TankModuleItem.getTank(helper.getLevel(), machine, upperSlot,
                machine.getModuleHandler().getStackInSlot(upperSlot));
        FluidTank lowerTank = TankModuleItem.getTank(helper.getLevel(), machine, lowerSlot,
                machine.getModuleHandler().getStackInSlot(lowerSlot));
        upperTank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2), IFluidHandler.FluidAction.EXECUTE);

        if (!(tankModule instanceof IModuleTickHandler moduleTick)) {
            helper.fail("Tank Modules should compact saved bank contents during the server module-input phase");
            return;
        }
        moduleTick.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, upperSlot,
                machine.getModuleHandler().getStackInSlot(upperSlot));

        if (!upperTank.isEmpty() || lowerTank.getFluidAmount() != TankModuleItem.CAPACITY / 2
                || !lowerTank.getFluid().is(Fluids.WATER)) {
            helper.fail("Legacy fluid stored in an upper Tank should move into the lowest Tank without loss");
            return;
        }
        helper.succeed();
    }

    /** Checks legacy horizontal Tank contents normalize to the shared bank fill level.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void legacyHorizontalTankContentsNormalizeToSharedLevel(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int leftSlot = TANK_SLOT;
        int rightSlot = GridDirection.RIGHT.getAdjacentSlotIndex(leftSlot, machine.getGridRows());
        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        machine.getModuleHandler().setStackInSlot(leftSlot, new ItemStack(tankModule));
        machine.getModuleHandler().setStackInSlot(rightSlot, new ItemStack(tankModule));
        FluidTank leftTank = TankModuleItem.getTank(helper.getLevel(), machine, leftSlot,
                machine.getModuleHandler().getStackInSlot(leftSlot));
        FluidTank rightTank = TankModuleItem.getTank(helper.getLevel(), machine, rightSlot,
                machine.getModuleHandler().getStackInSlot(rightSlot));
        leftTank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        rightTank.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);

        if (!(tankModule instanceof IModuleTickHandler moduleTick)) {
            helper.fail("Tank Modules should normalize older bank contents during the server module-input phase");
            return;
        }
        moduleTick.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, leftSlot,
                machine.getModuleHandler().getStackInSlot(leftSlot));

        int expectedEach = (TankModuleItem.CAPACITY + 1_000) / 2;
        if (leftTank.getFluidAmount() != expectedEach || rightTank.getFluidAmount() != expectedEach
                || leftTank.getFluidAmount() + rightTank.getFluidAmount() != TankModuleItem.CAPACITY + 1_000) {
            helper.fail("Legacy same-row Tank contents should equalize without changing the bank total: left="
                    + leftTank.getFluidAmount() + ", right=" + rightTank.getFluidAmount());
            return;
        }
        helper.succeed();
    }

    /** Checks the Experience Siphon does not add a custom item tooltip.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void experienceSiphonAddsNoItemTooltip(GameTestHelper helper) {
        java.util.List<Component> tooltip = new java.util.ArrayList<>();
        ModItems.EXPERIENCE_SIPHON.get().appendHoverText(new ItemStack(ModItems.EXPERIENCE_SIPHON.get()),
                Item.TooltipContext.of(helper.getLevel().registryAccess()), tooltip,
                net.minecraft.world.item.TooltipFlag.NORMAL);
        if (!tooltip.isEmpty()) {
            helper.fail("Experience Siphon instructions should stay on the Tank control instead of the item tooltip");
            return;
        }
        helper.succeed();
    }

    /** Checks a connected bank fills its lowest row first regardless of which Tank receives the fill call.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void connectedTankBankFillsFromTheLowestRowRegardlessOfEntryPoint(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int upperLeftSlot = TANK_SLOT;
        int upperRightSlot = GridDirection.RIGHT.getAdjacentSlotIndex(upperLeftSlot, machine.getGridRows());
        int lowerLeftSlot = GridDirection.DOWN.getAdjacentSlotIndex(upperLeftSlot, machine.getGridRows());
        int lowerRightSlot = GridDirection.RIGHT.getAdjacentSlotIndex(lowerLeftSlot, machine.getGridRows());
        int[] tankSlots = {upperLeftSlot, upperRightSlot, lowerLeftSlot, lowerRightSlot};
        for (int tankSlot : tankSlots) {
            machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        }

        IFluidHandler upperRightBank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, upperRightSlot,
                machine.getModuleHandler().getStackInSlot(upperRightSlot));
        IFluidHandler upperLeftBank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, upperLeftSlot,
                machine.getModuleHandler().getStackInSlot(upperLeftSlot));
        if (upperRightBank == null || upperLeftBank == null
                || upperRightBank.getTankCapacity(0) != TankModuleItem.CAPACITY * 4
                || TankModuleItem.getTankBankSlots(helper.getLevel(), machine, upperLeftSlot).size() != 4) {
            helper.fail("Four connected Tanks should form one bank regardless of which member is accessed");
            return;
        }

        int firstFill = TankModuleItem.CAPACITY / 2;
        int secondFill = TankModuleItem.CAPACITY;
        if (upperRightBank.fill(new FluidStack(Fluids.WATER, firstFill), IFluidHandler.FluidAction.SIMULATE)
                    != firstFill
                || machineTankAmount(helper, machine, tankSlots[2]) != 0
                || machineTankAmount(helper, machine, tankSlots[3]) != 0
                || upperRightBank.fill(new FluidStack(Fluids.WATER, firstFill), IFluidHandler.FluidAction.EXECUTE)
                    != firstFill
                || upperLeftBank.fill(new FluidStack(Fluids.WATER, secondFill), IFluidHandler.FluidAction.EXECUTE)
                    != secondFill) {
            helper.fail("Tank-bank fill simulation should be side-effect free and execution should accept the full amount");
            return;
        }

        int[] expectedAmounts = {0, 0, TankModuleItem.CAPACITY * 3 / 4, TankModuleItem.CAPACITY * 3 / 4};
        int[] expectedStoredFillHeights = {0, 0, 12, 12};
        int[] expectedBankFillHeights = {0, 0, 12, 12};
        int bankAmount = TankModuleItem.CAPACITY + TankModuleItem.CAPACITY / 2;
        java.util.List<Integer> bankSlots = TankModuleItem.getTankBankSlots(
                helper.getLevel(), machine, upperLeftSlot);
        for (int index = 0; index < tankSlots.length; index++) {
            int tankSlot = tankSlots[index];
            FluidTank tank = TankModuleItem.getTank(helper.getLevel(), machine, tankSlot,
                    machine.getModuleHandler().getStackInSlot(tankSlot));
            if (tank == null || tank.getFluidAmount() != expectedAmounts[index]
                    || TankModuleItem.getFluidFillHeight(tank.getFluidAmount(), tank.getCapacity())
                    != expectedStoredFillHeights[index]
                    || TankModuleItem.getBankSlotFillHeight(bankAmount, tankSlot, bankSlots)
                    != expectedBankFillHeights[index]) {
                helper.fail("Fluid should be evenly stored across the lowest horizontal run: slot="
                        + tankSlot + ", expected=" + expectedAmounts[index]
                        + ", actual=" + (tank == null ? -1 : tank.getFluidAmount()));
                return;
            }
        }

        int overflowFill = TankModuleItem.CAPACITY;
        if (upperRightBank.fill(new FluidStack(Fluids.WATER, overflowFill), IFluidHandler.FluidAction.EXECUTE)
                != overflowFill) {
            helper.fail("A full lower row should overflow into the connected row above");
            return;
        }

        int[] overflowAmounts = {TankModuleItem.CAPACITY / 4, TankModuleItem.CAPACITY / 4,
                TankModuleItem.CAPACITY, TankModuleItem.CAPACITY};
        for (int index = 0; index < tankSlots.length; index++) {
            if (machineTankAmount(helper, machine, tankSlots[index]) != overflowAmounts[index]) {
                helper.fail("Once the bottom row is full, overflow should be evenly stored in the upper row");
                return;
            }
        }

        FluidStack drained = upperRightBank.drain(TankModuleItem.CAPACITY / 4, IFluidHandler.FluidAction.EXECUTE);
        if (!drained.is(Fluids.WATER) || drained.getAmount() != TankModuleItem.CAPACITY / 4
                || machineTankAmount(helper, machine, upperLeftSlot) != TankModuleItem.CAPACITY / 8
                || machineTankAmount(helper, machine, upperRightSlot) != TankModuleItem.CAPACITY / 8
                || machineTankAmount(helper, machine, lowerLeftSlot) != TankModuleItem.CAPACITY
                || machineTankAmount(helper, machine, lowerRightSlot) != TankModuleItem.CAPACITY) {
            helper.fail("Draining the upper run should preserve an even level before reaching the row below");
            return;
        }

        drained = upperRightBank.drain(TankModuleItem.CAPACITY / 4, IFluidHandler.FluidAction.EXECUTE);
        if (!drained.is(Fluids.WATER) || drained.getAmount() != TankModuleItem.CAPACITY / 4
                || machineTankAmount(helper, machine, upperLeftSlot) != 0
                || machineTankAmount(helper, machine, upperRightSlot) != 0
                || machineTankAmount(helper, machine, lowerLeftSlot) != TankModuleItem.CAPACITY
                || machineTankAmount(helper, machine, lowerRightSlot) != TankModuleItem.CAPACITY) {
            helper.fail("Draining the remainder of an upper run should leave the lower run untouched");
            return;
        }

        drained = upperRightBank.drain(TankModuleItem.CAPACITY / 2, IFluidHandler.FluidAction.EXECUTE);
        FluidTank lowerRightTank = TankModuleItem.getTank(helper.getLevel(), machine, lowerRightSlot,
                machine.getModuleHandler().getStackInSlot(lowerRightSlot));
        if (!drained.is(Fluids.WATER) || drained.getAmount() != TankModuleItem.CAPACITY / 2
                || lowerRightTank == null || lowerRightTank.getFluidAmount() != TankModuleItem.CAPACITY * 3 / 4
                || machineTankAmount(helper, machine, lowerLeftSlot) != TankModuleItem.CAPACITY * 3 / 4
                || upperLeftBank.getFluidInTank(0).getAmount() != TankModuleItem.CAPACITY * 3 / 2) {
            helper.fail("Draining a lower run should leave its horizontal Tanks at the same level and conserve fluid");
            return;
        }
        helper.succeed();
    }

    /** Checks incomplete Tank rows share a level according to each row's own capacity.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void incompleteTankRowsShareLevelByTheirOwnCapacity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int upperSlot = TANK_SLOT;
        int lowerLeftSlot = GridDirection.DOWN.getAdjacentSlotIndex(upperSlot, machine.getGridRows());
        int lowerRightSlot = GridDirection.RIGHT.getAdjacentSlotIndex(lowerLeftSlot, machine.getGridRows());
        int[] tankSlots = {upperSlot, lowerLeftSlot, lowerRightSlot};
        for (int tankSlot : tankSlots) {
            machine.getModuleHandler().setStackInSlot(tankSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        }
        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, upperSlot,
                machine.getModuleHandler().getStackInSlot(upperSlot));
        FluidStack firstFill = new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY);
        if (bank == null || bank.fill(firstFill, IFluidHandler.FluidAction.EXECUTE) != firstFill.getAmount()
                || machineTankAmount(helper, machine, lowerLeftSlot) != TankModuleItem.CAPACITY / 2
                || machineTankAmount(helper, machine, lowerRightSlot) != TankModuleItem.CAPACITY / 2
                || machineTankAmount(helper, machine, upperSlot) != 0) {
            helper.fail("An incomplete horizontal row should distribute fluid evenly across its installed Tanks");
            return;
        }
        if (bank.fill(firstFill, IFluidHandler.FluidAction.EXECUTE) != firstFill.getAmount()
                || machineTankAmount(helper, machine, lowerLeftSlot) != TankModuleItem.CAPACITY
                || machineTankAmount(helper, machine, lowerRightSlot) != TankModuleItem.CAPACITY
                || machineTankAmount(helper, machine, upperSlot) != 0) {
            helper.fail("An incomplete lower row should fill to capacity before upper Tanks receive overflow");
            return;
        }
        if (bank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2),
                IFluidHandler.FluidAction.EXECUTE) != TankModuleItem.CAPACITY / 2
                || machineTankAmount(helper, machine, upperSlot) != TankModuleItem.CAPACITY / 2) {
            helper.fail("Fluid above the lower-row capacity should rise into the Tank installed above");
            return;
        }
        helper.succeed();
    }

    /** Checks horizontal Tank bank distribution and fluid identity survive machine save and reload.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void horizontalTankDistributionSurvivesSaveReload(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int leftSlot = TANK_SLOT;
        int rightSlot = GridDirection.RIGHT.getAdjacentSlotIndex(leftSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(leftSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(rightSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        IFluidHandler bank = TankModuleItem.getTankBankHandler(helper.getLevel(), machine, leftSlot,
                machine.getModuleHandler().getStackInSlot(leftSlot));
        int amount = TankModuleItem.CAPACITY + 1;
        if (bank == null || bank.fill(new FluidStack(Fluids.WATER, amount), IFluidHandler.FluidAction.EXECUTE) != amount
                || machineTankAmount(helper, machine, leftSlot) != TankModuleItem.CAPACITY / 2 + 1
                || machineTankAmount(helper, machine, rightSlot) != TankModuleItem.CAPACITY / 2) {
            helper.fail("Odd fluid remainders should be stored in the leftmost Tank in a horizontal run");
            return;
        }

        BlockEntity savedMachine = BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(),
                machine.saveWithFullMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        if (!(savedMachine instanceof MachineFrameworkBlockEntity restoredMachine)) {
            helper.fail("A balanced Tank bank should reload as a Machine Framework block entity");
            return;
        }
        helper.getLevel().setBlockEntity(restoredMachine);
        int restoredLeft = machineTankAmount(helper, restoredMachine, leftSlot);
        int restoredRight = machineTankAmount(helper, restoredMachine, rightSlot);
        if (restoredLeft != TankModuleItem.CAPACITY / 2 + 1
                || restoredRight != TankModuleItem.CAPACITY / 2
                || restoredLeft + restoredRight != amount) {
            helper.fail("Equalized horizontal Tank contents should survive save and reload: left=" + restoredLeft
                    + ", right=" + restoredRight + ", expected total=" + amount);
            return;
        }
        helper.succeed();
    }

    /** Checks vertically conflicting Tank fluids remain independent and render their own fill heights.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void conflictingVerticalTanksRenderTheirOwnFluidLevels(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int upperSlot = TANK_SLOT;
        int lowerSlot = GridDirection.DOWN.getAdjacentSlotIndex(upperSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(upperSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(lowerSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        TankModuleItem.getTank(helper.getLevel(), machine, upperSlot,
                machine.getModuleHandler().getStackInSlot(upperSlot))
                .fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY / 2), IFluidHandler.FluidAction.EXECUTE);
        TankModuleItem.getTank(helper.getLevel(), machine, lowerSlot,
                machine.getModuleHandler().getStackInSlot(lowerSlot))
                .fill(new FluidStack(Fluids.LAVA, TankModuleItem.CAPACITY / 4), IFluidHandler.FluidAction.EXECUTE);

        IModuleTickHandler moduleTick = (IModuleTickHandler) ModItems.TANK_MODULE.get();
        moduleTick.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, upperSlot,
                machine.getModuleHandler().getStackInSlot(upperSlot));
        moduleTick.tickModuleInput(helper.getLevel(), machine.getBlockPos(), machine, lowerSlot,
                machine.getModuleHandler().getStackInSlot(lowerSlot));

        int upperHeight = getTankSlotFillHeight(helper, machine, upperSlot);
        int lowerHeight = getTankSlotFillHeight(helper, machine, lowerSlot);
        if (TankModuleItem.getTankBankSlots(helper.getLevel(), machine, upperSlot).size() != 1
                || TankModuleItem.getTankBankSlots(helper.getLevel(), machine, lowerSlot).size() != 1
                || upperHeight != 8 || lowerHeight != 4
                || TankModuleItem.getBankSlotFillHeight(TankModuleItem.CAPACITY / 2, upperSlot,
                        TankModuleItem.getTankBankSlots(helper.getLevel(), machine, upperSlot)) != 8
                || TankModuleItem.getBankSlotFillHeight(TankModuleItem.CAPACITY / 4, lowerSlot,
                        TankModuleItem.getTankBankSlots(helper.getLevel(), machine, lowerSlot)) != 4) {
            helper.fail("Conflicting adjacent Tank fluids should render as separate single-Tank fill levels");
            return;
        }
        helper.succeed();
    }

    /** Checks shift-click center actions map to batch transfer and empty-cursor shift-right-click discards the bank.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankCenterButtonMapsShiftClicksToBatchOrDiscard(GameTestHelper helper) {
        if (ServerboundTankModuleActionPacket.getCenterButtonAction(1, true, ItemStack.EMPTY)
                    != ServerboundTankModuleActionPacket.Action.DISCARD
                || ServerboundTankModuleActionPacket.getCenterButtonAction(1, false, ItemStack.EMPTY) != null
                || ServerboundTankModuleActionPacket.getCenterButtonAction(0, true, ItemStack.EMPTY) != null
                || ServerboundTankModuleActionPacket.getCenterButtonAction(1, true, new ItemStack(Items.GLASS_BOTTLE))
                != ServerboundTankModuleActionPacket.Action.BATCH_TRANSFER
                || ServerboundTankModuleActionPacket.getCenterButtonAction(0, true, new ItemStack(Items.GLASS_BOTTLE))
                != ServerboundTankModuleActionPacket.Action.BATCH_TRANSFER
                || ServerboundTankModuleActionPacket.getCenterButtonAction(0, false, new ItemStack(Items.GLASS_BOTTLE))
                != ServerboundTankModuleActionPacket.Action.TRANSFER
                || ServerboundTankModuleActionPacket.getCenterButtonAction(2, true, new ItemStack(Items.GLASS_BOTTLE)) != null
                || ServerboundTankModuleActionPacket.getCenterButtonAction(0, false,
                        new ItemStack(ModItems.EXPERIENCE_SIPHON.get()))
                        != ServerboundTankModuleActionPacket.Action.DEPOSIT_EXPERIENCE
                || ServerboundTankModuleActionPacket.getCenterButtonAction(1, false,
                        new ItemStack(ModItems.EXPERIENCE_SIPHON.get()))
                        != ServerboundTankModuleActionPacket.Action.WITHDRAW_EXPERIENCE
                || ServerboundTankModuleActionPacket.getCenterButtonAction(0, true,
                        new ItemStack(ModItems.EXPERIENCE_SIPHON.get()))
                        != ServerboundTankModuleActionPacket.Action.BATCH_DEPOSIT_EXPERIENCE
                || ServerboundTankModuleActionPacket.getCenterButtonAction(1, true,
                        new ItemStack(ModItems.EXPERIENCE_SIPHON.get()))
                        != ServerboundTankModuleActionPacket.Action.BATCH_WITHDRAW_EXPERIENCE) {
            helper.fail("Shift-click with containers should batch transfer while empty-cursor shift-right-click discards");
            return;
        }
        helper.succeed();
    }

    /** Checks normal Siphon clicks conserve total XP while moving a fixed point-sized amount.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void experienceSiphonNormalClicksConservePlayerAndTankExperience(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.giveExperiencePoints(50);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(ModItems.EXPERIENCE_SIPHON.get()));

        boolean deposited = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.DEPOSIT_EXPERIENCE);
        if (!deposited || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 43
                || tank.getFluidAmount() != 140) {
            helper.fail("A normal Siphon deposit should move exactly 7 XP points into 140 mB; player="
                    + ExperienceSiphonItem.getCurrentExperiencePoints(player) + ", tank=" + tank.getFluidAmount());
            return;
        }

        boolean withdrew = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.WITHDRAW_EXPERIENCE);
        if (!withdrew || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 50 || !tank.isEmpty()) {
            helper.fail("A normal Siphon withdrawal should return the same 7 XP points and empty the bank");
            return;
        }
        helper.succeed();
    }

    /** Checks batch deposits stop at connected Tank bank capacity without losing player XP.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void experienceSiphonBatchDepositStopsAtTankBankCapacity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 8_000), IFluidHandler.FluidAction.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.giveExperiencePoints(500);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(ModItems.EXPERIENCE_SIPHON.get()));

        boolean deposited = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.BATCH_DEPOSIT_EXPERIENCE);
        if (!deposited || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 452
                || tank.getFluidAmount() != TankModuleItem.CAPACITY) {
            helper.fail("Batch deposit should stop at the Tank capacity and preserve untransferred player XP; player="
                    + ExperienceSiphonItem.getCurrentExperiencePoints(player) + ", tank=" + tank.getFluidAmount());
            return;
        }
        helper.succeed();
    }

    /** Checks batch withdrawal preserves sub-point fluid and correctly applies player level progress.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void experienceSiphonBatchWithdrawalKeepsSubPointFluidAndHandlesLevelProgress(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 350), IFluidHandler.FluidAction.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.giveExperiencePoints(352);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(ModItems.EXPERIENCE_SIPHON.get()));

        boolean withdrew = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.BATCH_WITHDRAW_EXPERIENCE);
        if (!withdrew || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 369
                || tank.getFluidAmount() != 10) {
            helper.fail("Batch withdrawal should move whole XP points across level progress and leave sub-point fluid; player="
                    + ExperienceSiphonItem.getCurrentExperiencePoints(player) + ", tank=" + tank.getFluidAmount());
            return;
        }
        helper.succeed();
    }

    /** Checks Siphon deposits respect Tank filters and withdraw only this mod's Experience fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void experienceSiphonRespectsTankFiltersAndOnlyConvertsModExperienceFluid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        int filterSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(filterSlot, new ItemStack(ModItems.FILTER_MODULE.get()));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.giveExperiencePoints(50);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(ModItems.EXPERIENCE_SIPHON.get()));
        boolean filteredDeposit = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.DEPOSIT_EXPERIENCE);
        if (filteredDeposit || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 50 || !tank.isEmpty()) {
            helper.fail("The default empty whitelist filter should reject Siphon deposits without consuming player XP; "
                    + "action=" + filteredDeposit + ", player="
                    + ExperienceSiphonItem.getCurrentExperiencePoints(player) + ", tank=" + tank.getFluidAmount());
            return;
        }

        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 140), IFluidHandler.FluidAction.EXECUTE);
        boolean filteredWithdrawal = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.WITHDRAW_EXPERIENCE);
        if (!filteredWithdrawal || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 57 || !tank.isEmpty()) {
            helper.fail("Fluid filters must not block withdrawals from the Tank");
            return;
        }

        tank.fill(new FluidStack(ModFluids.FLOWING_EXPERIENCE.get(), 140), IFluidHandler.FluidAction.EXECUTE);
        boolean alternateWithdrawal = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.WITHDRAW_EXPERIENCE);
        if (alternateWithdrawal || ExperienceSiphonItem.getCurrentExperiencePoints(player) != 57
                || tank.getFluidAmount() != 140) {
            helper.fail("Siphon withdrawals must not convert another tagged XP fluid or lose its identity");
            return;
        }
        helper.succeed();
    }

    /** Checks manual Tank transfers select bucket, bottle, and XP feedback sounds with matching pitch ranges.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankManualTransfersSelectMatchingVanillaSounds(GameTestHelper helper) {
        FluidStack water = new FluidStack(Fluids.WATER, 1000);
        FluidStack lava = new FluidStack(Fluids.LAVA, 1000);
        FluidStack experience = new FluidStack(ModFluids.EXPERIENCE.get(), 140);
        ItemStack waterBottle = createWaterPotion();

        if (TankModuleItem.getManualTransferSound(new ItemStack(Items.WATER_BUCKET), FluidStack.EMPTY)
                    != SoundEvents.BUCKET_EMPTY
                || TankModuleItem.getManualTransferSound(new ItemStack(Items.LAVA_BUCKET), FluidStack.EMPTY)
                != SoundEvents.BUCKET_EMPTY_LAVA
                || TankModuleItem.getManualTransferSound(new ItemStack(Items.BUCKET), water)
                != SoundEvents.BUCKET_FILL
                || TankModuleItem.getManualTransferSound(new ItemStack(Items.BUCKET), lava)
                != SoundEvents.BUCKET_FILL_LAVA
                || TankModuleItem.getManualTransferSound(new ItemStack(Items.EXPERIENCE_BOTTLE), FluidStack.EMPTY)
                != SoundEvents.EXPERIENCE_ORB_PICKUP
                || TankModuleItem.getManualTransferSound(new ItemStack(Items.GLASS_BOTTLE), experience)
                != SoundEvents.EXPERIENCE_ORB_PICKUP
                || TankModuleItem.getManualTransferSound(waterBottle, FluidStack.EMPTY) != SoundEvents.BOTTLE_EMPTY
                || TankModuleItem.getManualTransferSound(new ItemStack(Items.GLASS_BOTTLE), water)
                != SoundEvents.BOTTLE_FILL
                || TankModuleItem.getManualTransferPitch(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.0F) != 0.8F
                || TankModuleItem.getManualTransferPitch(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F) != 1.0F
                || TankModuleItem.getManualTransferPitch(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F) != 1.2F
                || TankModuleItem.getManualTransferPitch(SoundEvents.BUCKET_EMPTY, 0.0F) != 1.0F
                || TankModuleItem.getManualTransferPitch(SoundEvents.BUCKET_FILL_LAVA, 1.0F) != 1.0F) {
            helper.fail("Tank container sounds should match the moved fluid and whether its container fills or empties");
            return;
        }
        helper.succeed();
    }

    /** Checks a Tank containing fluid cannot be collected by a player or Block Manipulator.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankCannotBePickedUpWhileItContainsFluid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, tankStack);
        tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        if (!tankModule.mayPickupModule(helper.getLevel(), machine.getBlockPos(), machine, TANK_SLOT, tankStack)) {
            helper.fail("An empty Tank Module should be removable");
            return;
        }

        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        if (tankModule.mayPickupModule(helper.getLevel(), machine.getBlockPos(), machine, TANK_SLOT, tankStack)) {
            helper.fail("A Tank Module should not be removable while it contains fluid");
            return;
        }

        tank.drain(1000, IFluidHandler.FluidAction.EXECUTE);
        if (!tankModule.mayPickupModule(helper.getLevel(), machine.getBlockPos(), machine, TANK_SLOT, tankStack)) {
            helper.fail("An emptied Tank Module should become removable again");
            return;
        }
        helper.succeed();
    }

    /** Checks adjacent same-fluid Tanks expose one bank with shared capacity and access.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void adjacentTanksShareCapacityAndFluidAccess(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstSlot = TANK_SLOT;
        int secondSlot = GridDirection.RIGHT.getAdjacentSlotIndex(firstSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(firstSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack firstStack = machine.getModuleHandler().getStackInSlot(firstSlot);
        ItemStack secondStack = machine.getModuleHandler().getStackInSlot(secondSlot);
        FluidTank firstTank = TankModuleItem.getTank(helper.getLevel(), machine, firstSlot, firstStack);
        FluidTank secondTank = TankModuleItem.getTank(helper.getLevel(), machine, secondSlot, secondStack);
        firstTank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY), IFluidHandler.FluidAction.EXECUTE);

        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, secondSlot, secondStack);
        FluidStack extraWater = new FluidStack(Fluids.WATER, 1_000);
        if (bank == null || bank.getTankCapacity(0) != TankModuleItem.CAPACITY * 2
                || bank.getFluidInTank(0).getAmount() != TankModuleItem.CAPACITY
                || bank.fill(extraWater, IFluidHandler.FluidAction.EXECUTE) != extraWater.getAmount()
                || firstTank.getFluidAmount() != (TankModuleItem.CAPACITY + extraWater.getAmount()) / 2
                || secondTank.getFluidAmount() != (TankModuleItem.CAPACITY + extraWater.getAmount()) / 2
                || bank.getFluidInTank(0).getAmount() != TankModuleItem.CAPACITY + extraWater.getAmount()
                || TankModuleItem.getFluidFillHeight(bank.getFluidInTank(0).getAmount(),
                bank.getTankCapacity(0)) != 8) {
            helper.fail("Adjacent Tanks should expose their combined capacity and fill the shared bank across modules");
            return;
        }
        helper.succeed();
    }

    /** Checks bank simulations leave storage unchanged and executed fills/drains conserve total fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    /** Checks bank simulations leave storage unchanged and executed fills/drains conserve total fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankBankSimulationIsSideEffectFreeAndTransfersConserveFluid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstSlot = TANK_SLOT;
        int secondSlot = GridDirection.RIGHT.getAdjacentSlotIndex(firstSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(firstSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank firstTank = TankModuleItem.getTank(helper.getLevel(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        FluidTank secondTank = TankModuleItem.getTank(helper.getLevel(), machine, secondSlot,
                machine.getModuleHandler().getStackInSlot(secondSlot));
        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        if (bank == null) {
            helper.fail("Connected Tank Modules should expose a shared fluid bank");
            return;
        }
        FluidStack initial = new FluidStack(Fluids.WATER, 350);
        FluidStack addition = new FluidStack(Fluids.WATER, 500);
        firstTank.fill(initial, IFluidHandler.FluidAction.EXECUTE);

        FluidStack firstBeforeFillSimulation = firstTank.getFluid().copy();
        FluidStack secondBeforeFillSimulation = secondTank.getFluid().copy();
        FluidStack bankBeforeFillSimulation = bank.getFluidInTank(0).copy();
        if (bank.fill(addition, IFluidHandler.FluidAction.SIMULATE) != addition.getAmount()
                || !sameFluidAndAmount(firstBeforeFillSimulation, firstTank.getFluid())
                || !sameFluidAndAmount(secondBeforeFillSimulation, secondTank.getFluid())
                || !sameFluidAndAmount(bankBeforeFillSimulation, bank.getFluidInTank(0))) {
            helper.fail("A simulated bank fill should report capacity without changing any connected Tank");
            return;
        }

        if (bank.fill(addition, IFluidHandler.FluidAction.EXECUTE) != addition.getAmount()
                || firstTank.getFluidAmount() + secondTank.getFluidAmount() != 850
                || bank.getFluidInTank(0).getAmount() != 850
                || !bank.getFluidInTank(0).is(Fluids.WATER)) {
            helper.fail("An executed bank fill should add exactly the accepted fluid while preserving identity");
            return;
        }

        FluidStack drainRequest = new FluidStack(Fluids.WATER, 600);
        FluidStack firstBeforeDrainSimulation = firstTank.getFluid().copy();
        FluidStack secondBeforeDrainSimulation = secondTank.getFluid().copy();
        FluidStack bankBeforeDrainSimulation = bank.getFluidInTank(0).copy();
        FluidStack simulatedDrain = bank.drain(drainRequest, IFluidHandler.FluidAction.SIMULATE);
        if (!simulatedDrain.is(Fluids.WATER) || simulatedDrain.getAmount() != drainRequest.getAmount()
                || !sameFluidAndAmount(firstBeforeDrainSimulation, firstTank.getFluid())
                || !sameFluidAndAmount(secondBeforeDrainSimulation, secondTank.getFluid())
                || !sameFluidAndAmount(bankBeforeDrainSimulation, bank.getFluidInTank(0))) {
            helper.fail("A simulated bank drain should return the available amount without changing any Tank");
            return;
        }

        FluidStack drained = bank.drain(drainRequest, IFluidHandler.FluidAction.EXECUTE);
        if (!drained.is(Fluids.WATER) || drained.getAmount() != drainRequest.getAmount()
                || firstTank.getFluidAmount() + secondTank.getFluidAmount() != 250
                || bank.getFluidInTank(0).getAmount() != 250) {
            helper.fail("Executed bank fill and drain should conserve the exact total fluid amount");
            return;
        }
        helper.succeed();
    }

    // Simulation safety and adversarial fluid-handler transfer recovery.
    /** Checks simulated container fills and drains leave both the item and fluid contents unchanged.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidContainerSimulationPreservesContainerAndFluidState(GameTestHelper helper) {
        ItemStack experienceBottle = new ItemStack(Items.EXPERIENCE_BOTTLE);
        IFluidHandlerItem bottleHandler = FluidContainerAdapters.getHandler(experienceBottle);
        if (bottleHandler == null) {
            helper.fail("The vanilla experience bottle adapter should provide a fluid handler");
            return;
        }

        ItemStack bottleBefore = bottleHandler.getContainer();
        FluidStack bottleFluidBefore = bottleHandler.getFluidInTank(0).copy();
        FluidStack simulatedBottleDrain = bottleHandler.drain(140, IFluidHandler.FluidAction.SIMULATE);
        if (!simulatedBottleDrain.is(ModFluids.EXPERIENCE.get()) || simulatedBottleDrain.getAmount() != 140
                || !ItemStack.isSameItemSameComponents(bottleBefore, bottleHandler.getContainer())
                || !sameFluidAndAmount(bottleFluidBefore, bottleHandler.getFluidInTank(0))) {
            helper.fail("Simulating an XP bottle drain should not change its item or fluid contents");
            return;
        }

        ItemStack glassBottle = new ItemStack(Items.GLASS_BOTTLE);
        IFluidHandlerItem glassBottleHandler = FluidContainerAdapters.getHandler(glassBottle);
        if (glassBottleHandler == null) {
            helper.fail("The vanilla glass bottle adapter should provide a fluid handler");
            return;
        }
        ItemStack emptyBottleBefore = glassBottleHandler.getContainer();
        FluidStack emptyBottleFluidBefore = glassBottleHandler.getFluidInTank(0).copy();
        FluidStack experience = new FluidStack(ModFluids.EXPERIENCE.get(), 140);
        if (glassBottleHandler.fill(experience, IFluidHandler.FluidAction.SIMULATE) != 140
                || !ItemStack.isSameItemSameComponents(emptyBottleBefore, glassBottleHandler.getContainer())
                || !sameFluidAndAmount(emptyBottleFluidBefore, glassBottleHandler.getFluidInTank(0))) {
            helper.fail("Simulating a glass bottle fill should not change its item or fluid contents");
            return;
        }
        helper.succeed();
    }

    /** Checks partial third-party rollback fluid is retained in Tank recovery storage without loss.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void thirdPartyPartialRollbackIsCapturedForRecovery(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        TestFluidHandler source = new TestFluidHandler(componentWater(1_000),
                1_000, 250, 1_000, true, false);
        TestFluidHandler destination = new TestFluidHandler(FluidStack.EMPTY, 1_000, 400, 0, true, false);

        int transferred = FluidTransfer.transfer(source, destination, 1_000, new FluidTransfer.RecoveryHandler() {
            /** Uses the real Tank recovery preflight to ensure its persisted buffer can accept rollback fluid.
             *
             * @param fluid fluid whose recovery capacity is being checked
             * @return whether the Tank can reserve storage for the fluid
             */
            @Override
            public boolean canStore(FluidStack fluid) {
                return TankModuleItem.canStoreTransferRecovery(helper.getLevel(), tankStack, fluid);
            }

            /** Persists rollback fluid in this test machine's Tank recovery buffer.
             *
             * @param fluid fluid that could not be restored to the source
             * @return whether the Tank accepted the recovery data
             */
            @Override
            public boolean store(FluidStack fluid) {
                return TankModuleItem.storeTransferRecovery(helper.getLevel(), machine, TANK_SLOT, tankStack, fluid);
            }
        }, "Tank GameTest partial rollback");
        FluidTank recoveryTank = getTank(helper, machine, tankStack);
        if (transferred != 400 || source.getFluidInTank(0).getAmount() != 250
                || destination.getFluidInTank(0).getAmount() != 400
                || !sameFluidAndAmount(componentWater(350), recoveryTank.getFluid())
                || TankModuleItem.hasPendingTransferRecovery(tankStack)
                || source.getFluidInTank(0).getAmount() + destination.getFluidInTank(0).getAmount()
                + recoveryTank.getFluidAmount() != 1_000) {
            helper.fail("A partial third-party rollback should retain the exact remainder for recovery");
            return;
        }
        helper.succeed();
    }

    /** Checks fluid removed before a source handler throws is preserved in the recovery store.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferRecoversWhenSourceThrowsAfterDraining(GameTestHelper helper) {
        TestFluidHandler source = new TestFluidHandler(new FluidStack(Fluids.WATER, 1_000),
                1_000, 1_000, 1_000, false, true);
        TestFluidHandler destination = new TestFluidHandler(FluidStack.EMPTY, 1_000, 1_000, 0);
        AtomicReference<FluidStack> recovered = new AtomicReference<>(FluidStack.EMPTY);
        int transferred = FluidTransfer.transfer(source, destination, 1_000, new FluidTransfer.RecoveryHandler() {
            /** Accepts recovery unconditionally so the test can inspect the amount saved after a thrown drain.
             *
             * @param fluid fluid proposed for recovery
             * @return always {@code true}
             */
            @Override
            public boolean canStore(FluidStack fluid) {
                return true;
            }

            /** Captures a copy of the recovered stack for post-transfer assertions.
             *
             * @param fluid fluid to capture
             * @return always {@code true}
             */
            @Override
            public boolean store(FluidStack fluid) {
                recovered.set(fluid.copy());
                return true;
            }
        }, "Tank GameTest throwing source drain");
        if (transferred != 0 || !source.getFluidInTank(0).isEmpty()
                || !sameFluidAndAmount(new FluidStack(Fluids.WATER, 1_000), recovered.get())) {
            helper.fail("A source that throws after draining should leave the removed fluid in recovery escrow");
            return;
        }
        helper.succeed();
    }

    /** Checks transfer accounting uses the observed source decrease rather than a false returned amount.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferUsesObservedSourceDrainWhenReturnAmountIsWrong(GameTestHelper helper) {
        AdversarialFluidHandler source = new AdversarialFluidHandler(componentWater(1_000),
                1_000, 600, 300, 1_000, 1_000, 1_000, false, false);
        AdversarialFluidHandler destination = new AdversarialFluidHandler(FluidStack.EMPTY,
                1_000, 1_000, 1_000, 1_000, 1_000, 1_000, false, false);
        AtomicReference<FluidStack> recovery = new AtomicReference<>(FluidStack.EMPTY);

        int transferred = FluidTransfer.transfer(source, destination, 1_000,
                createRecoveryBuffer(recovery), "Tank GameTest source return mismatch");
        FluidStack sourceFluid = source.getFluidInTank(0);
        FluidStack destinationFluid = destination.getFluidInTank(0);
        if (transferred != 600 || !sameFluidAndAmount(componentWater(400), sourceFluid)
                || !sameFluidAndAmount(componentWater(600), destinationFluid) || !recovery.get().isEmpty()
                || sourceFluid.getAmount() + destinationFluid.getAmount() != 1_000) {
            helper.fail("Transfer should use the observable source decrease, preserving fluid components and amount");
            return;
        }
        helper.succeed();
    }

    /** Checks a reported drain without source mutation is rejected to avoid creating duplicate fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferRejectsReportedDrainWithoutObservedRemoval(GameTestHelper helper) {
        AdversarialFluidHandler source = new AdversarialFluidHandler(componentWater(1_000),
                1_000, 0, 500, 1_000, 1_000, 1_000, false, false);
        AdversarialFluidHandler destination = new AdversarialFluidHandler(FluidStack.EMPTY,
                1_000, 1_000, 1_000, 1_000, 1_000, 1_000, false, false);
        AtomicReference<FluidStack> recovery = new AtomicReference<>(FluidStack.EMPTY);

        int transferred = FluidTransfer.transfer(source, destination, 1_000,
                createRecoveryBuffer(recovery), "Tank GameTest source reports drain without mutation");
        if (transferred != 0 || !sameFluidAndAmount(componentWater(1_000), source.getFluidInTank(0))
                || !destination.getFluidInTank(0).isEmpty() || !recovery.get().isEmpty()) {
            helper.fail("A reported drain with no observable source decrease must not duplicate fluid at destination");
            return;
        }
        helper.succeed();
    }

    /** Checks transfer accounting uses the observed destination increase rather than a false returned amount.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferUsesObservedDestinationFillWhenReturnAmountIsWrong(GameTestHelper helper) {
        AdversarialFluidHandler source = new AdversarialFluidHandler(componentWater(1_000),
                1_000, 600, 600, 1_000, 1_000, 1_000, false, false);
        AdversarialFluidHandler destination = new AdversarialFluidHandler(FluidStack.EMPTY,
                1_000, 1_000, 1_000, 1_000, 400, 600, false, false);
        AtomicReference<FluidStack> recovery = new AtomicReference<>(FluidStack.EMPTY);

        int transferred = FluidTransfer.transfer(source, destination, 1_000,
                createRecoveryBuffer(recovery), "Tank GameTest destination return mismatch");
        FluidStack sourceFluid = source.getFluidInTank(0);
        FluidStack destinationFluid = destination.getFluidInTank(0);
        if (transferred != 400 || !sameFluidAndAmount(componentWater(600), sourceFluid)
                || !sameFluidAndAmount(componentWater(400), destinationFluid) || !recovery.get().isEmpty()
                || sourceFluid.getAmount() + destinationFluid.getAmount() != 1_000) {
            helper.fail("Transfer should roll back the destination's unaccepted amount without losing components");
            return;
        }
        helper.succeed();
    }

    /** Checks destination fluid observed before a handler throws is reconciled without duplication.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferReconcilesDestinationMutationBeforeThrowing(GameTestHelper helper) {
        AdversarialFluidHandler source = new AdversarialFluidHandler(componentWater(1_000),
                1_000, 600, 600, 1_000, 1_000, 1_000, false, false);
        AdversarialFluidHandler destination = new AdversarialFluidHandler(FluidStack.EMPTY,
                1_000, 1_000, 1_000, 1_000, 400, 400, false, true);
        AtomicReference<FluidStack> recovery = new AtomicReference<>(FluidStack.EMPTY);

        int transferred = FluidTransfer.transfer(source, destination, 1_000,
                createRecoveryBuffer(recovery), "Tank GameTest destination throw after mutation");
        FluidStack sourceFluid = source.getFluidInTank(0);
        FluidStack destinationFluid = destination.getFluidInTank(0);
        if (transferred != 400 || !sameFluidAndAmount(componentWater(600), sourceFluid)
                || !sameFluidAndAmount(componentWater(400), destinationFluid) || !recovery.get().isEmpty()
                || sourceFluid.getAmount() + destinationFluid.getAmount() != 1_000) {
            helper.fail("A destination exception after partial acceptance should reconcile actual state and roll back");
            return;
        }
        helper.succeed();
    }

    /** Checks an observed partial source drain is saved to recovery when the source subsequently throws.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferStoresObservedPartialDrainAfterSourceThrows(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        AdversarialFluidHandler source = new AdversarialFluidHandler(componentWater(1_000),
                1_000, 600, 250, 1_000, 1_000, 1_000, true, false);
        AdversarialFluidHandler destination = new AdversarialFluidHandler(FluidStack.EMPTY,
                1_000, 1_000, 1_000, 1_000, 1_000, 1_000, false, false);

        int transferred = FluidTransfer.transfer(source, destination, 1_000, new FluidTransfer.RecoveryHandler() {
            /** Uses the real Tank recovery preflight for an observed partial drain that later throws.
             *
             * @param fluid fluid whose recovery capacity is being checked
             * @return whether the Tank can reserve storage for the fluid
             */
            @Override
            public boolean canStore(FluidStack fluid) {
                return TankModuleItem.canStoreTransferRecovery(helper.getLevel(), tankStack, fluid);
            }

            /** Persists the removed remainder in the Tank's recovery buffer.
             *
             * @param fluid observed removed fluid to preserve
             * @return whether the Tank accepted the recovery data
             */
            @Override
            public boolean store(FluidStack fluid) {
                return TankModuleItem.storeTransferRecovery(helper.getLevel(), machine, TANK_SLOT, tankStack, fluid);
            }
        }, "Tank GameTest partial source throw");
        FluidStack sourceFluid = source.getFluidInTank(0);
        FluidStack recoveredFluid = getTank(helper, machine, tankStack).getFluid();
        if (transferred != 0 || !destination.getFluidInTank(0).isEmpty()
                || !sameFluidAndAmount(componentWater(400), sourceFluid)
                || !sameFluidAndAmount(componentWater(600), recoveredFluid)
                || sourceFluid.getAmount() + recoveredFluid.getAmount() != 1_000) {
            helper.fail("A throwing source's observable partial drain should be durably recovered with components");
            return;
        }
        helper.succeed();
    }

    /** Checks transfer simulation refuses to drain a source when recovery storage cannot accept the risk.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void fluidTransferDoesNotDrainWhenRecoveryStorageIsUnavailable(GameTestHelper helper) {
        TestFluidHandler source = new TestFluidHandler(new FluidStack(Fluids.WATER, 1_000), 1_000, 1_000, 1_000);
        TestFluidHandler destination = new TestFluidHandler(FluidStack.EMPTY, 1_000, 400, 0);
        int transferred = FluidTransfer.transfer(source, destination, 1_000, new FluidTransfer.RecoveryHandler() {
            /** Rejects all recovery reservations so transfer preflight must leave the source untouched.
             *
             * @param fluid fluid proposed for recovery
             * @return always {@code false}
             */
            @Override
            public boolean canStore(FluidStack fluid) {
                return false;
            }

            /** Rejects storage because this fixture has no recovery capacity.
             *
             * @param fluid fluid proposed for recovery
             * @return always {@code false}
             */
            @Override
            public boolean store(FluidStack fluid) {
                return false;
            }
        }, "Tank GameTest unavailable recovery");
        if (transferred != 0 || source.getFluidInTank(0).getAmount() != 1_000
                || !destination.getFluidInTank(0).isEmpty()) {
            helper.fail("Fluid transfer must not start when its recovery escrow cannot accept a rollback");
            return;
        }
        helper.succeed();
    }

    // Tank recovery persistence, shared-bank capabilities, and filter behavior.
    /** Checks pending recovery fluid survives item save/load and restores after incompatible Tank fluid is removed.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankTransferRecoverySurvivesItemSaveAndResumesAfterFluidConflictClears(
            GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.EXECUTE);

        if (!TankModuleItem.storeTransferRecovery(helper.getLevel(), machine, TANK_SLOT, tankStack,
                componentWater(350))) {
            helper.fail("The Tank should retain a recovery fluid that conflicts with its current contents");
            return;
        }
        ItemStack serialized = ItemStack.parseOptional(helper.getLevel().registryAccess(),
                (net.minecraft.nbt.CompoundTag) tankStack.save(helper.getLevel().registryAccess()));
        FluidTank restored = TankModuleItem.getTank(helper.getLevel(), machine, TANK_SLOT, serialized);
        if (restored == null || !restored.getFluid().is(Fluids.LAVA) || restored.getFluidAmount() != 500
                || !TankModuleItem.hasPendingTransferRecovery(serialized)) {
            helper.fail("Tank recovery data and the existing fluid should both survive module-item serialization");
            return;
        }

        restored.drain(500, IFluidHandler.FluidAction.EXECUTE);
        FluidTank recoveredTank = TankModuleItem.getTank(helper.getLevel(), machine, TANK_SLOT, serialized);
        if (recoveredTank == null || !sameFluidAndAmount(componentWater(350), recoveredTank.getFluid())
                || TankModuleItem.hasPendingTransferRecovery(serialized)) {
            helper.fail("Recovery fluid should move back into the Tank once its conflicting fluid has drained");
            return;
        }
        helper.succeed();
    }

    /** Checks adjacent Tanks containing different fluids remain separate handlers and capacities.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void adjacentTanksWithDifferentFluidsRemainIndependent(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int waterSlot = TANK_SLOT;
        int lavaSlot = GridDirection.RIGHT.getAdjacentSlotIndex(waterSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(waterSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(lavaSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank waterTank = TankModuleItem.getTank(helper.getLevel(), machine, waterSlot,
                machine.getModuleHandler().getStackInSlot(waterSlot));
        FluidTank lavaTank = TankModuleItem.getTank(helper.getLevel(), machine, lavaSlot,
                machine.getModuleHandler().getStackInSlot(lavaSlot));
        waterTank.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        lavaTank.fill(new FluidStack(Fluids.LAVA, 2_000), IFluidHandler.FluidAction.EXECUTE);

        IFluidHandler waterBank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, waterSlot,
                machine.getModuleHandler().getStackInSlot(waterSlot));
        IFluidHandler lavaBank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, lavaSlot,
                machine.getModuleHandler().getStackInSlot(lavaSlot));
        if (waterBank == null || lavaBank == null
                || waterBank.getTankCapacity(0) != TankModuleItem.CAPACITY
                || lavaBank.getTankCapacity(0) != TankModuleItem.CAPACITY
                || !waterBank.getFluidInTank(0).is(Fluids.WATER)
                || !lavaBank.getFluidInTank(0).is(Fluids.LAVA)
                || waterBank.fill(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.SIMULATE) != 0
                || lavaBank.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.SIMULATE) != 0) {
            helper.fail("Adjacent Tanks with conflicting fluids must remain isolated without mixing or shared capacity");
            return;
        }
        helper.succeed();
    }

    /** Checks a horizontal chain of same-fluid Tanks pools capacity across every connected module.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void connectedTankChainPoolsAllCapacity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int middleSlot = TANK_SLOT;
        int lastSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getModuleHandler().setStackInSlot(firstSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(middleSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(lastSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        FluidTank firstTank = TankModuleItem.getTank(helper.getLevel(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        firstTank.fill(new FluidStack(Fluids.LAVA, TankModuleItem.CAPACITY), IFluidHandler.FluidAction.EXECUTE);

        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, lastSlot,
                machine.getModuleHandler().getStackInSlot(lastSlot));
        FluidStack addedLava = new FluidStack(Fluids.LAVA, TankModuleItem.CAPACITY + 500);
        if (bank == null || bank.getTankCapacity(0) != TankModuleItem.CAPACITY * 3
                || bank.fill(addedLava, IFluidHandler.FluidAction.EXECUTE) != addedLava.getAmount()
                || bank.getFluidInTank(0).getAmount() != TankModuleItem.CAPACITY * 2 + 500) {
            helper.fail("A connected chain should pool every Tank, including modules beyond the first neighbor");
            return;
        }
        helper.succeed();
    }

    /** Checks Advanced Framework Tank banks connect across their expanded row-major grid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void advancedFrameworkTanksShareAcrossGridRows(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.ADVANCED_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Advanced Framework should create its shared machine block entity");
            return;
        }

        int upperSlot = 18;
        int lowerSlot = 27;
        machine.getModuleHandler().setStackInSlot(upperSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(lowerSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, upperSlot,
                machine.getModuleHandler().getStackInSlot(upperSlot));
        if (bank == null || bank.getTankCapacity(0) != TankModuleItem.CAPACITY * 2) {
            helper.fail("Tank banking should follow the continuous Advanced Framework grid across rows 2 and 3");
            return;
        }
        helper.succeed();
    }

    /** Checks an I/O fluid capability exposes one connected Tank bank rather than duplicate member handlers.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioCapabilityExposesConnectedTankBankOnlyOnce(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int ioSlot = TANK_SLOT;
        int leftTank = GridDirection.LEFT.getAdjacentSlotIndex(ioSlot);
        int upperTank = GridDirection.UP.getAdjacentSlotIndex(ioSlot);
        int connectorTank = GridDirection.LEFT.getAdjacentSlotIndex(upperTank);
        machine.getModuleHandler().setStackInSlot(leftTank, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(upperTank, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(connectorTank, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);

        IFluidHandler machineCapability = machine.getFluidHandlerForSide(Direction.NORTH);
        if (machineCapability == null || machineCapability.getTanks() != 1
                || machineCapability.getTankCapacity(0) != TankModuleItem.CAPACITY * 3) {
            helper.fail("An I/O face should expose a connected Tank bank once, not once per adjacent Tank");
            return;
        }
        helper.succeed();
    }

    /** Checks a cached I/O fluid handler stops working after its face closes or its Tank is replaced.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void staleIoFluidCapabilityStopsAfterFaceChangeAndTankReplacement(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int ioSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);

        IFluidHandler cachedView = machine.getFluidHandlerForSide(Direction.NORTH);
        FluidStack water = new FluidStack(Fluids.WATER, 100);
        if (cachedView == null || cachedView.fill(water, IFluidHandler.FluidAction.SIMULATE) != 100) {
            helper.fail("The configured input face should initially expose the Tank bank");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.DISABLED);
        if (cachedView.fill(water, IFluidHandler.FluidAction.EXECUTE) != 0) {
            helper.fail("A cached fluid view must stop accepting fluid when its I/O face is disabled");
            return;
        }

        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);
        ItemStack previousTank = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        if (cachedView.fill(water, IFluidHandler.FluidAction.EXECUTE) != 0
                || !TankModuleItem.getTank(helper.getLevel(), machine, TANK_SLOT, previousTank).isEmpty()) {
            helper.fail("A stale fluid view must not mutate a Tank module after it has been replaced");
            return;
        }

        IFluidHandler freshView = machine.getFluidHandlerForSide(Direction.NORTH);
        if (freshView == null || freshView.fill(water, IFluidHandler.FluidAction.EXECUTE) != 100) {
            helper.fail("A fresh capability query should expose the replacement Tank");
            return;
        }
        helper.succeed();
    }

    /** Checks connected Tank bank capacity and pooled contents survive machine save and reload.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void connectedTankBankCapacityAndContentsSurviveSaveReload(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int firstSlot = TANK_SLOT;
        int secondSlot = GridDirection.DOWN.getAdjacentSlotIndex(firstSlot, machine.getGridRows());
        machine.getModuleHandler().setStackInSlot(firstSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(secondSlot, new ItemStack(ModItems.TANK_MODULE.get()));
        IFluidHandler bank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), machine.getBlockPos(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        FluidStack water = new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY + 1_040);
        if (bank == null || bank.fill(water, IFluidHandler.FluidAction.EXECUTE) != water.getAmount()) {
            helper.fail("The connected bank should accept fluid across both Tank modules before saving");
            return;
        }

        FluidTank firstTank = TankModuleItem.getTank(helper.getLevel(), machine, firstSlot,
                machine.getModuleHandler().getStackInSlot(firstSlot));
        FluidTank secondTank = TankModuleItem.getTank(helper.getLevel(), machine, secondSlot,
                machine.getModuleHandler().getStackInSlot(secondSlot));
        if (firstTank == null || secondTank == null || firstTank.getFluidAmount() != 1_040
                || secondTank.getFluidAmount() != TankModuleItem.CAPACITY) {
            helper.fail("A vertical Tank bank should store the full lower Tank before the upper Tank");
            return;
        }

        BlockEntity savedMachine = BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(),
                machine.saveWithFullMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        if (!(savedMachine instanceof MachineFrameworkBlockEntity restoredMachine)) {
            helper.fail("A saved Tank bank should reload as a Machine Framework block entity");
            return;
        }
        helper.getLevel().setBlockEntity(restoredMachine);

        IFluidHandler restoredBank = ModItems.TANK_MODULE.get().getFluidHandlerForModule(
                helper.getLevel(), restoredMachine.getBlockPos(), restoredMachine, secondSlot,
                restoredMachine.getModuleHandler().getStackInSlot(secondSlot));
        FluidTank restoredUpperTank = TankModuleItem.getTank(helper.getLevel(), restoredMachine, firstSlot,
                restoredMachine.getModuleHandler().getStackInSlot(firstSlot));
        FluidTank restoredLowerTank = TankModuleItem.getTank(helper.getLevel(), restoredMachine, secondSlot,
                restoredMachine.getModuleHandler().getStackInSlot(secondSlot));
        FluidStack drained = restoredBank == null ? FluidStack.EMPTY
                : restoredBank.drain(water.getAmount(), IFluidHandler.FluidAction.EXECUTE);
        if (restoredBank == null || restoredBank.getTankCapacity(0) != TankModuleItem.CAPACITY * 2
                || restoredUpperTank == null || restoredLowerTank == null
                || restoredUpperTank.getFluidAmount() != 0 || restoredLowerTank.getFluidAmount() != 0
                || drained.getAmount() != water.getAmount() || !drained.is(Fluids.WATER)) {
            helper.fail("Tank bank data should survive save and reload: capacity="
                    + (restoredBank == null ? -1 : restoredBank.getTankCapacity(0))
                    + ", upper=" + (restoredUpperTank == null ? -1 : restoredUpperTank.getFluidAmount())
                    + ", lower=" + (restoredLowerTank == null ? -1 : restoredLowerTank.getFluidAmount())
                    + ", drained=" + drained.getAmount() + " " + drained.getFluid());
            return;
        }
        helper.succeed();
    }

    /** Checks held water containers transfer through the center control without paired menu slots.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankCenterTapTransfersHeldWaterContainersWithoutPairedSlot(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(tankModule));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        if (!tankModule.usesCenterSlot()
                || tankModule.getInventoryInteractionMode() != IModuleInventoryAccess.InteractionMode.NONE
                || tankModule.isItemValidForInventorySlot(new ItemStack(Items.WATER_BUCKET), machine, TANK_SLOT)
                || tankModule.getInventorySlotLimit(machine, TANK_SLOT, TANK_SLOT) != 0
                || tankModule.getCustomOverlayTooltip(8, 8, 0, 0,
                new ItemStack(tankModule), machine, TANK_SLOT).size() < 3) {
            helper.fail("Tank center control should accept direct interactions, not expose a paired item slot");
            return;
        }

        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        if (!ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER)
                || getTank(helper, machine, tankStack).getFluidAmount() != 1000
                || !menu.getCarried().is(Items.BUCKET)
                || !machine.getInventoryHandler().getStackInSlot(TANK_SLOT).isEmpty()) {
            helper.fail("Tapping the center with a Water Bucket should fill the Tank and return a Bucket to the cursor");
            return;
        }

        if (!ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER)
                || getTank(helper, machine, tankStack).getFluidAmount() != 0
                || !menu.getCarried().is(Items.WATER_BUCKET)
                || !machine.getInventoryHandler().getStackInSlot(TANK_SLOT).isEmpty()) {
            helper.fail("Tapping with the returned Bucket should drain the Tank and return a Water Bucket");
            return;
        }
        helper.succeed();
    }

    /** Checks batch center actions transfer held XP bottles in both directions and return matching containers.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankShiftClickBatchTransfersHeldContainers(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);

        menu.setCarried(new ItemStack(Items.EXPERIENCE_BOTTLE, 3));
        if (!ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.BATCH_TRANSFER)
                || tank.getFluidAmount() != 420 || !menu.getCarried().isEmpty()
                || countInventoryItems(player, Items.GLASS_BOTTLE) != 3) {
            helper.fail("Shift-click should empty every held XP Bottle into the Tank and return three Glass Bottles; tank="
                    + tank.getFluidAmount() + " mB, carried=" + menu.getCarried()
                    + ", glass bottles=" + countInventoryItems(player, Items.GLASS_BOTTLE));
            return;
        }

        menu.setCarried(new ItemStack(Items.GLASS_BOTTLE, 3));
        if (!ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.BATCH_TRANSFER)
                || tank.getFluidAmount() != 0 || !menu.getCarried().isEmpty()
                || countInventoryItems(player, Items.EXPERIENCE_BOTTLE) != 3) {
            helper.fail("Shift-click should fill all three held Glass Bottles and return three XP Bottles; tank="
                    + tank.getFluidAmount() + " mB, carried=" + menu.getCarried()
                    + ", XP bottles=" + countInventoryItems(player, Items.EXPERIENCE_BOTTLE));
            return;
        }
        helper.succeed();
    }

    /** Checks a shift-click batch stops at remaining Tank capacity and returns only completed containers.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankShiftClickBatchStopsAtAvailableCapacity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), TankModuleItem.CAPACITY - 140),
                IFluidHandler.FluidAction.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.EXPERIENCE_BOTTLE, 3));

        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.BATCH_TRANSFER);
        if (!transferred || tank.getFluidAmount() != TankModuleItem.CAPACITY
                || !menu.getCarried().is(Items.EXPERIENCE_BOTTLE) || menu.getCarried().getCount() != 2
                || countInventoryItems(player, Items.GLASS_BOTTLE) != 1) {
            helper.fail("A batch should stop at Tank capacity, return only completed containers, and leave the rest held; "
                    + "tank=" + tank.getFluidAmount() + " mB, carried=" + menu.getCarried()
                    + ", glass bottles=" + countInventoryItems(player, Items.GLASS_BOTTLE));
            return;
        }
        helper.succeed();
    }

    /** Checks a full player inventory drops every returned batch container instead of losing it.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankShiftClickBatchDropsAllOutputWhenPlayerInventoryIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (int inventorySlot = 0; inventorySlot < player.getInventory().items.size(); inventorySlot++) {
            player.getInventory().items.set(inventorySlot, new ItemStack(Items.COBBLESTONE, 64));
        }
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.EXPERIENCE_BOTTLE, 3));

        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.BATCH_TRANSFER);
        int droppedBuckets = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4.0))
                .stream().filter(entity -> entity.getItem().is(Items.GLASS_BOTTLE))
                .mapToInt(entity -> entity.getItem().getCount()).sum();
        if (!transferred || tank.getFluidAmount() != 420 || !menu.getCarried().isEmpty() || droppedBuckets != 3) {
            helper.fail("A full player inventory should not prevent batch transfer or lose returned Glass Bottles; tank="
                    + tank.getFluidAmount() + " mB, carried=" + menu.getCarried()
                    + ", dropped glass bottles=" + droppedBuckets);
            return;
        }
        helper.succeed();
    }

    /** Checks a Glass Bottle filled from Tank water returns as a Water Bottle on the cursor.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankManualGlassBottleFillsFromWaterAndReturnsToPlayer(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.GLASS_BOTTLE));

        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER);

        if (!transferred || tank.getFluidAmount() != 0 || !isWaterBottle(menu.getCarried())
                || !machine.getInventoryHandler().getStackInSlot(TANK_SLOT).isEmpty()) {
            helper.fail("A center tap with a Glass Bottle should immediately take 250 mB and return a Water Bottle; "
                    + "tank=" + tank.getFluidAmount() + " mB, carried=" + menu.getCarried());
            return;
        }
        helper.succeed();
    }

    /** Checks a Water Bottle drains its contents into the Tank and returns an empty Glass Bottle.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankManualWaterBottleReturnsGlassBottleToPlayer(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(createWaterPotion());

        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER);

        if (!transferred || tank.getFluidAmount() != 250 || !tank.getFluid().is(Fluids.WATER)
                || !menu.getCarried().is(Items.GLASS_BOTTLE)
                || !machine.getInventoryHandler().getStackInSlot(TANK_SLOT).isEmpty()) {
            helper.fail("A center tap with a Water Bottle should add 250 mB and return a Glass Bottle; "
                    + "tank=" + tank.getFluidAmount() + " mB, carried=" + menu.getCarried());
            return;
        }
        helper.succeed();
    }

    /** Checks manual bottle transfers drop the returned container if the player's inventory is full.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankManualBottleTransferDropsOutputWhenPlayerInventoryIsFull(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (int inventorySlot = 0; inventorySlot < player.getInventory().items.size(); inventorySlot++) {
            player.getInventory().items.set(inventorySlot, new ItemStack(Items.COBBLESTONE, 64));
        }
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.GLASS_BOTTLE, 2));

        boolean transferred = ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER);

        boolean droppedWaterBottle = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                        player.getBoundingBox().inflate(4.0))
                .stream().anyMatch(entity -> isWaterBottle(entity.getItem()));
        if (!transferred || tank.getFluidAmount() != 0 || !menu.getCarried().is(Items.GLASS_BOTTLE)
                || menu.getCarried().getCount() != 1
                || !machine.getInventoryHandler().getStackInSlot(TANK_SLOT).isEmpty() || !droppedWaterBottle) {
            helper.fail("A completed manual bottle transfer should drop its result when inventory is full; tank="
                    + tank.getFluidAmount() + " mB, carried=" + menu.getCarried()
                    + ", droppedWaterBottle=" + droppedWaterBottle);
            return;
        }
        helper.succeed();
    }

    /** Checks the Tank center control tooltip always explains its transfer and discard actions.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankCenterControlAlwaysExplainsTransferAndDiscard(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(tankModule));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        int emptyTooltipLines = tankModule.getCustomOverlayTooltip(8, 8, 0, 0,
                tankStack, machine, TANK_SLOT).size();
        if (emptyTooltipLines < 3) {
            helper.fail("The Tank center control should explain container transfer and deliberate discard");
            return;
        }

        machine.getInventoryHandler().setStackInSlot(TANK_SLOT, new ItemStack(Items.WATER_BUCKET));
        if (tankModule.getCustomOverlayTooltip(8, 8, 0, 0, tankStack, machine, TANK_SLOT).size() != emptyTooltipLines
                || !tankModule.hidesSlotItemInMachineScreen(tankStack, machine, TANK_SLOT)) {
            helper.fail("The Tank center control should not display or depend on an item in its paired slot");
            return;
        }
        helper.succeed();
    }

    /** Checks a center-button transfer consumes its carried container so automation cannot process it again.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 120)
    public static void tankCenterTapLeavesNoContainerForAutomationToReprocess(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(ModItems.TANK_MODULE.get()));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        if (!ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER)) {
            helper.fail("The direct center transfer should accept a Water Bucket");
            return;
        }

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            FluidTank tank = getTank(helper, machine, tankStack);
            if (tank.getFluidAmount() != 1000 || !tank.getFluid().is(Fluids.WATER)
                    || !menu.getCarried().is(Items.BUCKET)
                    || !machine.getInventoryHandler().getStackInSlot(TANK_SLOT).isEmpty()) {
                helper.fail("Manual results should stay with the player and not be reprocessed from the paired slot");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks the center control rejects incompatible or unfillable containers without consuming them.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankCenterSlotRejectsIncompatibleAndUnfillableContainers(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(tankModule));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.BUCKET));
        if (ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER)
                || !menu.getCarried().is(Items.BUCKET)) {
            helper.fail("An empty Bucket should remain held when the Tank is empty");
            return;
        }

        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        menu.setCarried(new ItemStack(Items.LAVA_BUCKET));
        if (ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER)
                || !menu.getCarried().is(Items.LAVA_BUCKET) || tank.getFluidAmount() != 1000) {
            helper.fail("A Lava Bucket should remain unchanged when the Tank contains water");
            return;
        }

        tank.fill(new FluidStack(Fluids.WATER, TankModuleItem.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        if (ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.TRANSFER)
                || !menu.getCarried().is(Items.WATER_BUCKET) || tank.getFluidAmount() != TankModuleItem.CAPACITY) {
            helper.fail("A full Tank should leave the held Water Bucket and stored fluid unchanged");
            return;
        }
        helper.succeed();
    }

    /** Checks discard requires an empty cursor and clears the connected bank's stored fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankDiscardRequiresEmptyCursorAndClearsStoredFluid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        TankModuleItem tankModule = ModItems.TANK_MODULE.get();
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, new ItemStack(tankModule));
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MachineInfoMenu menu = new MachineInfoMenu(0, player.getInventory(), machine, TANK_SLOT);
        menu.setCarried(new ItemStack(Items.COBBLESTONE));

        if (ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.DISCARD)
                || tank.getFluidAmount() != 500 || !tank.getFluid().is(Fluids.LAVA)
                || !menu.getCarried().is(Items.COBBLESTONE)) {
            helper.fail("Discard must not happen while the player is carrying an item");
            return;
        }

        menu.setCarried(ItemStack.EMPTY);
        if (!ServerboundTankModuleActionPacket.executeAction(player, menu, machine, TANK_SLOT,
                ServerboundTankModuleActionPacket.Action.DISCARD)
                || !tank.isEmpty()
                || !tankModule.mayPickupModule(helper.getLevel(), machine.getBlockPos(), machine, TANK_SLOT, tankStack)) {
            helper.fail("An empty-cursor discard should clear the Tank and make the empty module removable");
            return;
        }
        helper.succeed();
    }


    /** Checks a Tank accepts tagged Experience fluid to capacity and persists it in the module stack.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankStoresTaggedExperienceFluidAndPersistsItOnModuleStack(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, tankStack);
        tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        FluidStack fullTank = new FluidStack(ModFluids.EXPERIENCE.get(), TankModuleItem.CAPACITY);
        if (tank.getCapacity() != TankModuleItem.CAPACITY
                || !ModFluids.EXPERIENCE.get().is(Tags.Fluids.EXPERIENCE)
                || !ModFluids.FLOWING_EXPERIENCE.get().is(Tags.Fluids.EXPERIENCE)
                || tank.fill(fullTank, IFluidHandler.FluidAction.EXECUTE) != TankModuleItem.CAPACITY) {
            helper.fail("Tank Module should accept tagged XP fluid up to its configured capacity");
            return;
        }

        ItemStack restoredStack = tankStack.copy();
        FluidTank restored = TankModuleItem.getTank(helper.getLevel(), machine, TANK_SLOT, restoredStack);
        if (restored == null || restored.getFluidAmount() != TankModuleItem.CAPACITY
                || !restored.getFluid().is(ModFluids.EXPERIENCE.get())) {
            helper.fail("Experience fluid should survive copying the Tank Module item stack");
            return;
        }
        helper.succeed();
    }

    /** Checks a Tank stores one arbitrary fluid identity, rejects mixing, and persists the stored fluid.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankStoresOneArbitraryFluidTypeAndPersistsItsIdentity(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, tankStack);
        tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        FluidStack water = new FluidStack(Fluids.WATER, 1000);
        if (tank.fill(water, IFluidHandler.FluidAction.EXECUTE) != 1000
                || tank.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.SIMULATE) != 0) {
            helper.fail("A Tank should accept water and refuse to mix lava into the stored water");
            return;
        }

        ItemStack savedStack = tankStack.copy();
        FluidTank restored = TankModuleItem.getTank(helper.getLevel(), machine, TANK_SLOT, savedStack);
        if (restored == null || restored.getFluidAmount() != 1000 || !restored.getFluid().is(Fluids.WATER)) {
            helper.fail("Water identity and amount should survive saving the Tank Module stack");
            return;
        }

        if (tank.drain(1000, IFluidHandler.FluidAction.EXECUTE).getAmount() != 1000
                || tank.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE) != 1000
                || !tank.getFluid().is(Fluids.LAVA)) {
            helper.fail("An emptied Tank should accept lava after storing water");
            return;
        }
        helper.succeed();
    }

    // Automated linked-inventory container processing.
    /** Checks automated Tank processing drains a Water Bucket and routes the empty Bucket to output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankDrainsWaterBucketAndReturnsEmptyBucketToOutput(GameTestHelper helper) {
        tankDrainsBucketAndReturnsEmptyBucket(helper, Items.WATER_BUCKET, Fluids.WATER);
    }

    /** Checks automated Tank processing drains a Lava Bucket and routes the empty Bucket to output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankDrainsLavaBucketAndReturnsEmptyBucketToOutput(GameTestHelper helper) {
        tankDrainsBucketAndReturnsEmptyBucket(helper, Items.LAVA_BUCKET, Fluids.LAVA);
    }

    /** Runs the common automated bucket-drain scenario for a selected vanilla fluid.
     *
     * @param helper GameTest fixture and assertion context
     * @param inputBucket bucket containing the fluid to drain
     * @param fluid expected fluid stored in the Tank
     */
    private static void tankDrainsBucketAndReturnsEmptyBucket(GameTestHelper helper, Item inputBucket, Fluid fluid) {
        MachineFrameworkBlockEntity machine = createConfiguredTank(helper);
        if (machine == null) return;

        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(inputBucket));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack remainingInput = machine.getInventoryHandler().getStackInSlot(inputSlot);
            ItemStack returnedBucket = machine.getInventoryHandler().getStackInSlot(outputSlot);
            FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
            if (!remainingInput.isEmpty() || !returnedBucket.is(Items.BUCKET)
                    || tank.getFluidAmount() != 1000 || !tank.getFluid().is(fluid)) {
                helper.fail("Draining a fluid bucket should store its fluid and return an empty Bucket");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks automated Tank processing fills a Water Bucket from stored Water and routes it to output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankFillsWaterBucketFromStoredWaterAndReturnsItToOutput(GameTestHelper helper) {
        tankFillsBucketFromStoredFluidAndReturnsItToOutput(helper, Items.WATER_BUCKET, Fluids.WATER);
    }

    /** Checks automated Tank processing fills a Lava Bucket from stored Lava and routes it to output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankFillsLavaBucketFromStoredLavaAndReturnsItToOutput(GameTestHelper helper) {
        tankFillsBucketFromStoredFluidAndReturnsItToOutput(helper, Items.LAVA_BUCKET, Fluids.LAVA);
    }

    /** Runs the common automated bucket-fill scenario for a selected fluid and output bucket.
     *
     * @param helper GameTest fixture and assertion context
     * @param outputBucket expected filled bucket item
     * @param fluid stored fluid supplied by the Tank
     */
    private static void tankFillsBucketFromStoredFluidAndReturnsItToOutput(GameTestHelper helper,
                                                                            Item outputBucket, Fluid fluid) {
        MachineFrameworkBlockEntity machine = createConfiguredTank(helper);
        if (machine == null) return;

        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.BUCKET));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        tank.fill(new FluidStack(fluid, 1000), IFluidHandler.FluidAction.EXECUTE);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack remainingInput = machine.getInventoryHandler().getStackInSlot(inputSlot);
            ItemStack returnedContainer = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (!remainingInput.isEmpty() || !returnedContainer.is(outputBucket)
                    || !tank.isEmpty()) {
                helper.fail("Filling an empty Bucket should consume 1,000 mB and return the matching fluid bucket");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks automated Tank processing drains Experience Bottles and returns empty Glass Bottles to output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankDrainsExperienceBottleAndReturnsGlassBottleToOutput(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createConfiguredTank(helper);
        if (machine == null) return;

        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.EXPERIENCE_BOTTLE, 2));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack remainingInput = machine.getInventoryHandler().getStackInSlot(inputSlot);
            ItemStack returnedBottle = machine.getInventoryHandler().getStackInSlot(outputSlot);
            FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
            int processedBottles = returnedBottle.is(Items.GLASS_BOTTLE) ? returnedBottle.getCount() : 0;
            if (remainingInput.getCount() + processedBottles != 2
                    || processedBottles <= 0 || tank.getFluidAmount() != processedBottles * 140) {
                ItemStack tankModule = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
                var modes = ModItems.TANK_MODULE.get().getSlotModes(tankModule);
                var links = com.thextrunner.praeteritum_futurum.item.custom.ModuleInventoryLinks
                        .resolveAdjacentIoSlots(machine, TANK_SLOT, modes);
                helper.fail("Tank container transfer state: input=" + remainingInput + ", output=" + returnedBottle
                        + ", fluid=" + tank.getFluidAmount() + ", modes=" + modes
                        + ", inputLinks=" + links.inputs() + ", outputLinks=" + links.outputs());
                return;
            }
            helper.succeed();
        });
    }

    /** Checks a blocked empty-bottle output preserves the Experience Bottle and leaves Tank fluid unchanged.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankDoesNotConsumeBottleWhenRemainderOutputIsBlocked(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createConfiguredTank(helper);
        if (machine == null) return;

        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.EXPERIENCE_BOTTLE));
        machine.getInventoryHandler().setStackInSlot(outputSlot, new ItemStack(Items.COBBLESTONE, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack input = machine.getInventoryHandler().getStackInSlot(inputSlot);
            FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
            if (!input.is(Items.EXPERIENCE_BOTTLE) || input.getCount() != 1 || tank.getFluidAmount() != 0) {
                helper.fail("A blocked Glass Bottle output must prevent XP bottle consumption and tank filling");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks stored Experience fluid fills a Glass Bottle and returns an Experience Bottle to output.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankFillsGlassBottleFromStoredExperienceFluid(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createConfiguredTank(helper);
        if (machine == null) return;

        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.GLASS_BOTTLE));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 140), IFluidHandler.FluidAction.EXECUTE);

        runAtTransferTick(helper, () -> {
            MachineFrameworkBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(),
                    machine.getBlockState(), machine);
            ItemStack input = machine.getInventoryHandler().getStackInSlot(inputSlot);
            ItemStack output = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (!input.isEmpty() || !output.is(Items.EXPERIENCE_BOTTLE) || output.getCount() != 1
                    || tank.getFluidAmount() != 0) {
                helper.fail("Tank OUTPUT should fill the input Glass Bottle, return an XP bottle, and drain 140 mB");
                return;
            }
            helper.succeed();
        });
    }

    /** Checks linked inventories exchange Water Bottles and Glass Bottles with the Tank using 250 mB amounts.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE, timeoutTicks = 120)
    public static void tankProcessesWaterBottlesThroughLinkedInventories(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createConfiguredTank(helper);
        if (machine == null) return;

        int inputSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        int outputSlot = GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT);
        machine.getInventoryHandler().setStackInSlot(inputSlot, new ItemStack(Items.GLASS_BOTTLE));
        FluidTank tank = getTank(helper, machine, machine.getModuleHandler().getStackInSlot(TANK_SLOT));
        tank.fill(new FluidStack(Fluids.WATER, 500), IFluidHandler.FluidAction.EXECUTE);

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack filledBottle = machine.getInventoryHandler().getStackInSlot(outputSlot);
            if (!machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                    || !isWaterBottle(filledBottle) || tank.getFluidAmount() != 250) {
                helper.fail("A linked Glass Bottle should become a Water Bottle while consuming 250 mB; output="
                        + filledBottle + ", tank=" + tank.getFluidAmount() + " mB");
                return;
            }

            machine.getInventoryHandler().setStackInSlot(outputSlot, ItemStack.EMPTY);
            machine.getInventoryHandler().setStackInSlot(inputSlot, createWaterPotion());
            runAtTransferTick(helper, () -> {
                MachineFrameworkBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(),
                        machine.getBlockState(), machine);
                ItemStack returnedBottle = machine.getInventoryHandler().getStackInSlot(outputSlot);
                if (!machine.getInventoryHandler().getStackInSlot(inputSlot).isEmpty()
                        || !returnedBottle.is(Items.GLASS_BOTTLE) || tank.getFluidAmount() != 500) {
                    helper.fail("A linked Water Bottle should add 250 mB and return a Glass Bottle; output="
                            + returnedBottle + ", tank=" + tank.getFluidAmount() + " mB");
                    return;
                }
                helper.succeed();
            });
        });
    }

    // External fluid capabilities, machine I/O transfers, and overview feedback.
    /** Checks an INPUT I/O face exposes fluid fill access without allowing drains.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void configuredInputIoFaceExposesFillOnlyFluidCapability(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        int ioSlot = GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT);
        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, tankStack);
        machine.getModuleHandler().setStackInSlot(ioSlot, new ItemStack(ModItems.IO_MODULE.get()));
        ItemStack ioStack = machine.getModuleHandler().getStackInSlot(ioSlot);
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.INPUT);

        IFluidHandler handler = machine.getFluidHandlerForSide(Direction.NORTH);
        FluidStack experience = new FluidStack(ModFluids.EXPERIENCE.get(), 100);
        if (handler == null || handler.fill(experience, IFluidHandler.FluidAction.EXECUTE) != 100
                || !handler.drain(100, IFluidHandler.FluidAction.SIMULATE).isEmpty()) {
            helper.fail("An INPUT face should expose a fill-only Tank Module handler");
            return;
        }
        helper.succeed();
    }

    /** Checks the machine overview tooltip shows the Tank's fluid identity and stored amount.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void tankOverviewTooltipShowsFluidAndAmount(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return;

        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, tankStack);
        tankStack = machine.getModuleHandler().getStackInSlot(TANK_SLOT);
        FluidTank tank = getTank(helper, machine, tankStack);
        tank.fill(new FluidStack(ModFluids.EXPERIENCE.get(), 600), IFluidHandler.FluidAction.EXECUTE);

        String tooltip = String.join(" ", ModItems.TANK_MODULE.get()
                .getMachineOverviewTooltip(tankStack, machine, TANK_SLOT).stream()
                .map(Component::getString).toList());
        if (!tooltip.contains("Experience") || !tooltip.contains("600 / " + TankModuleItem.CAPACITY + " mB")) {
            helper.fail("Tank overview tooltip should show the fluid name and amount, found: " + tooltip);
            return;
        }
        helper.succeed();
    }

    /** Checks configured I/O faces transfer this mod's Experience fluid between machines.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void configuredIoFacesTransferExperienceFluidBetweenMachines(GameTestHelper helper) {
        configuredIoFacesTransferFluidBetweenMachines(helper, new FluidStack(ModFluids.EXPERIENCE.get(), 500));
    }

    /** Checks configured I/O faces transfer Water between machines.
     *
     * @param helper GameTest fixture and assertion context
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void configuredIoFacesTransferWaterBetweenMachines(GameTestHelper helper) {
        configuredIoFacesTransferFluidBetweenMachines(helper, new FluidStack(Fluids.WATER, 500));
    }

    /** Builds a source and destination machine with reciprocal I/O face modes and verifies lossless transfer.
     *
     * @param helper GameTest access and assertion context
     * @param fluid fluid stack offered by the source Tank
     */
    private static void configuredIoFacesTransferFluidBetweenMachines(GameTestHelper helper, FluidStack fluid) {
        BlockPos sourcePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos destinationPos = sourcePos.east();
        helper.getLevel().setBlock(sourcePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        helper.getLevel().setBlock(destinationPos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(sourcePos) instanceof MachineFrameworkBlockEntity sourceMachine)
                || !(helper.getLevel().getBlockEntity(destinationPos)
                instanceof MachineFrameworkBlockEntity destinationMachine)) {
            helper.fail("Both machines should create their block entities");
            return;
        }

        int ioSlot = TANK_SLOT;
        int sourceTankSlot = GridDirection.LEFT.getAdjacentSlotIndex(ioSlot);
        int destinationTankSlot = GridDirection.RIGHT.getAdjacentSlotIndex(ioSlot);
        ItemStack sourceTankStack = new ItemStack(ModItems.TANK_MODULE.get());
        ItemStack destinationTankStack = new ItemStack(ModItems.TANK_MODULE.get());
        sourceMachine.getModuleHandler().setStackInSlot(sourceTankSlot, sourceTankStack);
        destinationMachine.getModuleHandler().setStackInSlot(destinationTankSlot, destinationTankStack);

        ItemStack sourceIoStack = new ItemStack(ModItems.IO_MODULE.get());
        ItemStack destinationIoStack = new ItemStack(ModItems.IO_MODULE.get());
        Direction sourceFacing = sourceMachine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        Direction destinationFacing = destinationMachine.getBlockState().getValue(
                com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock.FACING);
        IoModuleItem.setFaceMode(sourceIoStack,
                RelativeSide.fromWorldDirection(Direction.EAST, sourceFacing), IoModuleItem.FaceMode.OUTPUT);
        IoModuleItem.setFaceMode(destinationIoStack,
                RelativeSide.fromWorldDirection(Direction.WEST, destinationFacing), IoModuleItem.FaceMode.INPUT);
        sourceMachine.getModuleHandler().setStackInSlot(ioSlot, sourceIoStack);
        destinationMachine.getModuleHandler().setStackInSlot(ioSlot, destinationIoStack);

        FluidTank sourceTank = TankModuleItem.getTank(helper.getLevel(), sourceMachine, sourceTankSlot,
                sourceMachine.getModuleHandler().getStackInSlot(sourceTankSlot));
        FluidTank destinationTank = TankModuleItem.getTank(helper.getLevel(), destinationMachine,
                destinationTankSlot, destinationMachine.getModuleHandler().getStackInSlot(destinationTankSlot));
        sourceTank.fill(fluid, IFluidHandler.FluidAction.EXECUTE);

        IFluidHandler sourceCapability = sourceMachine.getFluidHandlerForSide(Direction.EAST);
        IFluidHandler destinationCapability = destinationMachine.getFluidHandlerForSide(Direction.WEST);
        IFluidHandler worldDestinationCapability = helper.getLevel().getCapability(
                Capabilities.FluidHandler.BLOCK, destinationPos, Direction.WEST);
        FluidStack sourceBeforeSimulation = sourceTank.getFluid().copy();
        FluidStack destinationBeforeSimulation = destinationTank.getFluid().copy();
        if (sourceCapability == null || destinationCapability == null
                || worldDestinationCapability == null
                || sourceCapability.drain(500, IFluidHandler.FluidAction.SIMULATE).getAmount() != 500
                || worldDestinationCapability.fill(fluid, IFluidHandler.FluidAction.SIMULATE) != fluid.getAmount()
                || !sameFluidAndAmount(sourceBeforeSimulation, sourceTank.getFluid())
                || !sameFluidAndAmount(destinationBeforeSimulation, destinationTank.getFluid())) {
            helper.fail("Configured OUTPUT/INPUT faces should expose drain/fill fluid handlers; source="
                    + sourceCapability + ", destination=" + destinationCapability
                    + ", worldDestination=" + worldDestinationCapability);
            return;
        }

        runAtTransferTick(helper, () -> {
            MachineFrameworkBlockEntity.serverTick(helper.getLevel(), sourcePos,
                    helper.getLevel().getBlockState(sourcePos), sourceMachine);
            if (sourceTank.getFluidAmount() + destinationTank.getFluidAmount() != fluid.getAmount()
                    || !sourceTank.isEmpty()
                    || !sameFluidAndAmount(fluid, destinationTank.getFluid())) {
                helper.fail("Configured I/O faces should transfer fluid without loss; source="
                        + "source=" + sourceTank.getFluidAmount()
                        + ", destination=" + destinationTank.getFluidAmount());
                return;
            }
            helper.succeed();
        });
    }

    /** Creates a machine with a Tank configured for a left-side Inventory input and right-side output.
     *
     * @param helper GameTest access and failure reporting
     * @return configured machine, or {@code null} after recording a test failure
     */
    private static MachineFrameworkBlockEntity createConfiguredTank(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createMachine(helper);
        if (machine == null) return null;

        ItemStack tankStack = new ItemStack(ModItems.TANK_MODULE.get());
        ProcessingModuleItem.setSlotMode(tankStack, GridDirection.LEFT, TankModuleItem.SlotMode.INPUT,
                ModItems.TANK_MODULE.get().getModuleConfigKey());
        ProcessingModuleItem.setSlotMode(tankStack, GridDirection.RIGHT, TankModuleItem.SlotMode.OUTPUT,
                ModItems.TANK_MODULE.get().getModuleConfigKey());
        if (ModItems.TANK_MODULE.get().getSlotModes(tankStack).get(GridDirection.LEFT)
                != TankModuleItem.SlotMode.INPUT
                || ModItems.TANK_MODULE.get().getSlotModes(tankStack).get(GridDirection.RIGHT)
                != TankModuleItem.SlotMode.OUTPUT) {
            helper.fail("Tank Module should read its configured input and output directions");
            return null;
        }
        machine.getModuleHandler().setStackInSlot(TANK_SLOT, tankStack);
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(TANK_SLOT),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(TANK_SLOT),
                new ItemStack(ModItems.INVENTORY_MODULE.get()));
        return machine;
    }

    /** Places the common test machine at the template's local {@code (1, 1, 1)} position.
     *
     * @param helper GameTest access and failure reporting
     * @return created machine entity, or {@code null} after recording a test failure
     */
    private static MachineFrameworkBlockEntity createMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine Framework should create its block entity");
            return null;
        }
        return machine;
    }

    /** Resolves the runtime tank belonging to the configured Tank Module slot.
     *
     * @param helper GameTest access for world and registry data
     * @param machine machine containing the Tank Module
     * @param tankStack Tank Module stack whose storage is resolved
     * @return runtime fluid tank, or {@code null} if the stack cannot be resolved
     */
    private static FluidTank getTank(GameTestHelper helper, MachineFrameworkBlockEntity machine, ItemStack tankStack) {
        return TankModuleItem.getTank(helper.getLevel(), machine, TANK_SLOT, tankStack);
    }

    /** Reads one module's stored fluid amount, returning {@code -1} when it has no Tank handler.
     *
     * @param helper GameTest access for world and registry data
     * @param machine machine containing the module slot
     * @param slotIndex module slot to inspect
     * @return stored millibuckets, or {@code -1} when the slot has no Tank handler
     */
    private static int machineTankAmount(GameTestHelper helper, MachineFrameworkBlockEntity machine, int slotIndex) {
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), machine, slotIndex,
                machine.getModuleHandler().getStackInSlot(slotIndex));
        return tank == null ? -1 : tank.getFluidAmount();
    }

    /** Converts a Tank slot's stored amount and capacity to the module overlay's fill-height value.
     *
     * @param helper GameTest access for world and registry data
     * @param machine machine containing the module slot
     * @param slotIndex Tank module slot to inspect
     * @return fill height in pixels within the fluid window, or {@code -1} when the slot has no Tank handler
     */
    private static int getTankSlotFillHeight(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                             int slotIndex) {
        ItemStack tankStack = machine.getModuleHandler().getStackInSlot(slotIndex);
        FluidTank tank = TankModuleItem.getTank(helper.getLevel(), machine, slotIndex, tankStack);
        if (tank == null) return -1;
        return TankModuleItem.getFluidFillHeight(tank.getFluidAmount(), tank.getCapacity());
    }

    /** Compares fluid identity, data components, and amount, treating two empty stacks as equal.
     *
     * @param expected expected fluid stack
     * @param actual actual fluid stack
     * @return whether both stacks are empty or have matching fluid components and amount
     */
    private static boolean sameFluidAndAmount(FluidStack expected, FluidStack actual) {
        if (expected.isEmpty() || actual.isEmpty()) return expected.isEmpty() && actual.isEmpty();
        return expected.getAmount() == actual.getAmount()
                && FluidStack.isSameFluidSameComponents(expected, actual);
    }

    /** Creates water carrying test custom data so transfers can assert component preservation.
     *
     * @param amount amount of water in millibuckets
     * @return component-tagged water stack
     */
    private static FluidStack componentWater(int amount) {
        CompoundTag customData = new CompoundTag();
        customData.putString("TestComponent", "recovery-preserved");
        FluidStack fluid = new FluidStack(Fluids.WATER, amount);
        fluid.set(DataComponents.CUSTOM_DATA, CustomData.of(customData));
        return fluid;
    }

    /** Creates an in-memory recovery store that merges matching fluid components without integer overflow.
     *
     * @param recovery reference holding the currently recovered stack
     * @return recovery adapter that rejects incompatible stacks or overflowing totals
     */
    private static FluidTransfer.RecoveryHandler createRecoveryBuffer(AtomicReference<FluidStack> recovery) {
        return new FluidTransfer.RecoveryHandler() {
            /** Accepts empty recovery state or matching fluid components without overflowing the total amount. */
            @Override
            public boolean canStore(FluidStack fluid) {
                FluidStack current = recovery.get();
                return current.isEmpty() || FluidStack.isSameFluidSameComponents(current, fluid)
                        && (long) current.getAmount() + fluid.getAmount() <= Integer.MAX_VALUE;
            }

            /** Merges an accepted fluid stack into the recovery reference. */
            @Override
            public boolean store(FluidStack fluid) {
                if (!canStore(fluid)) return false;
                FluidStack current = recovery.get();
                recovery.set(current.isEmpty() ? fluid.copy()
                        : current.copyWithAmount(current.getAmount() + fluid.getAmount()));
                return true;
            }
        };
    }

    /** Creates a potion stack whose potion-content component identifies it as a water bottle.
     *
     * @return water potion item stack
     */
    private static ItemStack createWaterPotion() {
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS,
                new PotionContents(java.util.Optional.of(Potions.WATER), java.util.Optional.empty(), java.util.List.of()));
        return potion;
    }

    /** Checks the potion item and its component rather than relying on item identity alone.
     *
     * @param stack item stack to inspect
     * @return whether the stack is a water potion
     */
    private static boolean isWaterBottle(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return stack.is(Items.POTION) && contents != null && contents.is(Potions.WATER);
    }

    /** Sums matching item counts in the player's main inventory list.
     *
     * @param player player whose inventory is inspected
     * @param item item type to count
     * @return total matching stack count
     */
    private static int countInventoryItems(Player player, Item item) {
        return player.getInventory().items.stream()
                .filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount)
                .sum();
    }

    /** Defers the assertion action until world time aligns with the configured I/O transfer interval.
     *
     * @param helper GameTest access for current time and delayed callbacks
     * @param action action to run as soon as game time aligns with the transfer interval
     */
    private static void runAtTransferTick(GameTestHelper helper, Runnable action) {
        int tickRate = Math.max(1, Config.getIoTransferTickRate());
        if (helper.getLevel().getGameTime() % tickRate == 0) {
            action.run();
        } else {
            helper.runAfterDelay(1, () -> runAtTransferTick(helper, action));
        }
    }

    /** Test item-fluid handler that contains one fixed fluid amount and consumes its container on a full drain.
     * It rejects fills and partial drains to model a single-use container adapter.
     */
    private static final class ConsumingBowlFluidHandler implements IFluidHandlerItem {
        private ItemStack container;
        private final int amount;
        private final Fluid fluid;

        /** Creates the test container with its fixed contents.
         *
         * @param container item stack returned until the contents are drained
         * @param amount fixed contained amount
         * @param fluid contained fluid type
         */
        private ConsumingBowlFluidHandler(ItemStack container, int amount, Fluid fluid) {
            this.container = container;
            this.amount = amount;
            this.fluid = fluid;
        }

        /** Exposes the single fixed-content tank unless the container has already been consumed. */
        @Override
        public int getTanks() {
            return 1;
        }

        /** Reports the fixed contents only for the sole tank index and an unconsumed container. */
        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 && !container.isEmpty()
                    ? new FluidStack(fluid, amount) : FluidStack.EMPTY;
        }

        /** Uses the contained amount as capacity for the valid tank index. */
        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? amount : 0;
        }

        /** Rejects fills because this fixture models a drain-only container. */
        @Override
        public boolean isFluidValid(int tank, FluidStack fluid) {
            return false;
        }

        /** Rejects all fills because this fixture starts filled and is intentionally drain-only. */
        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        /** Drains only a complete matching contents stack; execution consumes the container item.
         *
         * @param resource requested fluid identity and minimum amount
         * @param action simulation or execution mode
         * @return the complete contained stack, or empty when it does not match or fit the request
         */
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidStack contained = getFluidInTank(0);
            if (contained.isEmpty() || !FluidStack.isSameFluidSameComponents(contained, resource)
                    || resource.getAmount() < contained.getAmount()) {
                return FluidStack.EMPTY;
            }
            if (action.execute()) container = ItemStack.EMPTY;
            return contained;
        }

        /** Drains only when the requested maximum covers all contents; execution consumes the container item.
         *
         * @param maxDrain maximum requested drain amount
         * @param action simulation or execution mode
         * @return complete contained stack, or empty when contents are absent or the request is partial
         */
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            FluidStack contained = getFluidInTank(0);
            if (contained.isEmpty() || maxDrain < contained.getAmount()) return FluidStack.EMPTY;
            if (action.execute()) container = ItemStack.EMPTY;
            return contained;
        }

        /** Returns the current container stack, which becomes empty after an executed full drain. */
        @Override
        public ItemStack getContainer() {
            return container.copy();
        }
    }

    /** Test handler with separate simulated and executed amounts and optional post-mutation exceptions.
     * It models partial acceptance/draining and verifies recovery when a capability throws after changing state.
     */
    private static final class TestFluidHandler implements IFluidHandler {
        private FluidStack fluid;
        private final int simulatedAmount;
        private final int executedFillAmount;
        private final int executedDrainAmount;
        private final boolean throwAfterFill;
        private final boolean throwAfterDrain;

        /** Creates a handler that uses the same accepted/drained limits for simulation and execution.
         *
         * @param initialFluid initial stored fluid
         * @param simulatedAmount maximum amount reported by simulation
         * @param executedFillAmount maximum amount accepted during an executing fill
         * @param executedDrainAmount maximum amount removed during an executing drain
         */
        private TestFluidHandler(FluidStack initialFluid, int simulatedAmount,
                                 int executedFillAmount, int executedDrainAmount) {
            this(initialFluid, simulatedAmount, executedFillAmount, executedDrainAmount, false, false);
        }

        /** Creates a handler with independently configured simulation, execution, and failure behavior.
         *
         * @param initialFluid initial stored fluid
         * @param simulatedAmount maximum amount reported by simulated fills and drains
         * @param executedFillAmount maximum amount accepted by an executing fill
         * @param executedDrainAmount maximum amount removed by an executing drain
         * @param throwAfterFill whether to throw after an executing fill mutates stored fluid
         * @param throwAfterDrain whether to throw after an executing drain mutates stored fluid
         */
        private TestFluidHandler(FluidStack initialFluid, int simulatedAmount,
                                 int executedFillAmount, int executedDrainAmount,
                                 boolean throwAfterFill, boolean throwAfterDrain) {
            this.fluid = initialFluid.copy();
            this.simulatedAmount = simulatedAmount;
            this.executedFillAmount = executedFillAmount;
            this.executedDrainAmount = executedDrainAmount;
            this.throwAfterFill = throwAfterFill;
            this.throwAfterDrain = throwAfterDrain;
        }

        /** Exposes one test tank. */
        @Override
        public int getTanks() {
            return 1;
        }

        /** Returns a copy of the stored fluid for the only tank index. */
        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? fluid.copy() : FluidStack.EMPTY;
        }

        /** Reports the fixture tank capacity, independent of stored amount. */
        @Override
        public int getTankCapacity(int tank) {
            return 2_000;
        }

        /** Accepts fills only at the sole tank index; fluid identity is checked during mutation. */
        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0;
        }

        /** Simulates against the configured simulation limit; execution mutates up to its execution limit.
         *
         * <p>The configured failure can occur after mutation, allowing tests to verify observed-state recovery.
         *
         * @param resource offered fluid
         * @param action simulation or execution mode
         * @return accepted amount for the selected mode
         */
        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return 0;
            int amount = action.simulate() ? Math.min(resource.getAmount(), simulatedAmount)
                    : Math.min(resource.getAmount(), executedFillAmount);
            if (!action.simulate() && amount > 0) {
                if (fluid.isEmpty()) fluid = resource.copyWithAmount(amount);
                else if (FluidStack.isSameFluidSameComponents(fluid, resource)) fluid.grow(amount);
                else return 0;
                if (throwAfterFill) throw new IllegalStateException("Test handler throws after fill");
            }
            return amount;
        }

        /** Drains matching fluid up to the configured per-mode limit and may throw after executing the mutation.
         *
         * @param resource requested fluid identity and maximum amount
         * @param action simulation or execution mode
         * @return drained stack, or empty when fluid identity does not match
         */
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(fluid, resource)) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }

        /** Drains up to the requested amount using the same simulated/executed limits and failure option.
         *
         * @param maxDrain maximum requested amount
         * @param action simulation or execution mode
         * @return drained stack, or empty when no fluid is available
         */
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (fluid.isEmpty() || maxDrain <= 0) return FluidStack.EMPTY;
            int amount = Math.min(Math.min(fluid.getAmount(), maxDrain),
                    action.simulate() ? simulatedAmount : executedDrainAmount);
            FluidStack drained = fluid.copyWithAmount(amount);
            if (!action.simulate()) {
                fluid.shrink(amount);
                if (fluid.isEmpty()) fluid = FluidStack.EMPTY;
                if (throwAfterDrain) throw new IllegalStateException("Test handler throws after drain");
            }
            return drained;
        }
    }

    /** Test handler whose simulated, executed, and reported transfer amounts can disagree independently.
     * It can also throw after applying an execution mutation to exercise observed-state reconciliation.
     */
    private static final class AdversarialFluidHandler implements IFluidHandler {
        private FluidStack fluid;
        private final int simulatedDrainAmount;
        private final int executedDrainAmount;
        private final int reportedDrainAmount;
        private final int simulatedFillAmount;
        private final int executedFillAmount;
        private final int reportedFillAmount;
        private final boolean throwAfterDrain;
        private final boolean throwAfterFill;

        /** Configures the handler's observed mutations, reported return values, and post-mutation failures.
         *
         * @param initialFluid initial stored fluid
         * @param simulatedDrainAmount maximum amount removed in simulated drains
         * @param executedDrainAmount amount actually removed in executing drains
         * @param reportedDrainAmount amount returned by a successful executing drain
         * @param simulatedFillAmount maximum amount accepted in simulated fills
         * @param executedFillAmount amount actually accepted in executing fills
         * @param reportedFillAmount amount returned by an executing fill
         * @param throwAfterDrain whether an executing drain throws after mutating stored fluid
         * @param throwAfterFill whether an executing fill throws after mutating stored fluid
         */
        private AdversarialFluidHandler(FluidStack initialFluid, int simulatedDrainAmount,
                                        int executedDrainAmount, int reportedDrainAmount,
                                        int simulatedFillAmount, int executedFillAmount, int reportedFillAmount,
                                        boolean throwAfterDrain, boolean throwAfterFill) {
            this.fluid = initialFluid.copy();
            this.simulatedDrainAmount = simulatedDrainAmount;
            this.executedDrainAmount = executedDrainAmount;
            this.reportedDrainAmount = reportedDrainAmount;
            this.simulatedFillAmount = simulatedFillAmount;
            this.executedFillAmount = executedFillAmount;
            this.reportedFillAmount = reportedFillAmount;
            this.throwAfterDrain = throwAfterDrain;
            this.throwAfterFill = throwAfterFill;
        }

        /** Exposes the adversarial handler as a single tank. */
        @Override
        public int getTanks() {
            return 1;
        }

        /** Returns a defensive copy of stored fluid for the valid tank index. */
        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? fluid.copy() : FluidStack.EMPTY;
        }

        /** Reports capacity only for the valid tank index. */
        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? 10_000 : 0;
        }

        /** Accepts nonempty fluid only when it matches the tank's existing fluid identity and components. */
        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && !stack.isEmpty()
                    && (fluid.isEmpty() || FluidStack.isSameFluidSameComponents(fluid, stack));
        }

        /** Mutates by the executed acceptance limit but can return a deliberately different reported amount.
         *
         * <p>Simulation uses its own limit and never mutates; execution may throw after changing the stored stack.
         *
         * @param resource offered fluid
         * @param action simulation or execution mode
         * @return simulated acceptance or the configured reported execution amount
         */
        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource)) return 0;
            int currentAmount = fluid.getAmount();
            int limit = action.simulate() ? simulatedFillAmount : executedFillAmount;
            int amount = Math.min(Math.min(resource.getAmount(), limit), getTankCapacity(0) - currentAmount);
            if (action.simulate()) return amount;

            if (amount > 0) {
                if (fluid.isEmpty()) fluid = resource.copyWithAmount(amount);
                else fluid.grow(amount);
            }
            if (throwAfterFill) throw new IllegalStateException("Test handler throws after fill mutation");
            return reportedFillAmount;
        }

        /** Requires matching fluid identity, then delegates the requested amount to {@link #drainAmount}.
         *
         * @param resource fluid identity and maximum requested amount
         * @param action simulation or execution mode
         * @return drained fluid, potentially with a configured return amount differing from the mutation
         */
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(fluid, resource)) return FluidStack.EMPTY;
            return drainAmount(resource.getAmount(), action);
        }

        /** Drains up to the requested amount, with separate observed and returned values for execution.
         *
         * @param maxDrain maximum requested amount
         * @param action simulation or execution mode
         * @return simulated amount or configured execution return value
         */
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (fluid.isEmpty() || maxDrain <= 0) return FluidStack.EMPTY;
            return drainAmount(maxDrain, action);
        }

        /** Applies the configured drain mutation and can report a different amount or throw afterward.
         *
         * @param requested requested drain amount
         * @param action simulation or execution mode
         * @return simulated contents or the configured reported amount after execution
         */
        private FluidStack drainAmount(int requested, FluidAction action) {
            int limit = action.simulate() ? simulatedDrainAmount : executedDrainAmount;
            int amount = Math.min(Math.min(requested, limit), fluid.getAmount());
            FluidStack drained = fluid.copyWithAmount(amount);
            if (action.simulate()) return drained;

            if (amount > 0) {
                fluid.shrink(amount);
                if (fluid.isEmpty()) fluid = FluidStack.EMPTY;
            }
            if (throwAfterDrain) throw new IllegalStateException("Test handler throws after drain mutation");
            return amount == 0 ? FluidStack.EMPTY : drained.copyWithAmount(reportedDrainAmount);
        }
    }
}