package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.block.GridDirection;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.RelativeSide;
import com.thextrunner.praeteritum_futurum.block.custom.MachineFrameworkBlock;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.item.custom.BaseModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.EjectionModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import com.thextrunner.praeteritum_futurum.item.custom.IoModuleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@PrefixGameTestTemplate(false)
public class EjectionModuleGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionModuleRedstoneModesCycleAndDefaultToIgnore(GameTestHelper helper) {
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = new ItemStack(module);

        if (!module.supportsRedstoneControl()
                || module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.IGNORE) {
            helper.fail("Ejection should support redstone control and default to IGNORE");
            return;
        }

        module.cycleRedstoneControlMode(stack, false);
        if (module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.HIGH) {
            helper.fail("Normal cycling should advance IGNORE to repeated ejection while powered");
            return;
        }
        module.cycleRedstoneControlMode(stack, false);
        if (module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.LOW) {
            helper.fail("Normal cycling should advance HIGH to repeated ejection while unpowered");
            return;
        }
        module.cycleRedstoneControlMode(stack, false);
        if (module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.PULSE) {
            helper.fail("Normal cycling should advance LOW to pulse-triggered ejection");
            return;
        }
        module.cycleRedstoneControlMode(stack, true);
        if (module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.LOW) {
            helper.fail("Shift-cycling should move backward through ejection control modes");
            return;
        }
        module.cycleRedstoneControlMode(stack, true);
        module.cycleRedstoneControlMode(stack, true);
        if (module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.IGNORE) {
            helper.fail("Reverse cycling should wrap from HIGH back to IGNORE");
            return;
        }
        module.cycleRedstoneControlMode(stack, true);
        if (module.getRedstoneControlMode(stack) != BaseModuleItem.RedstoneControlMode.PULSE) {
            helper.fail("Reverse cycling from IGNORE should wrap to PULSE");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionRedstoneIndicatorReflectsRunPermission(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int ejectionSlot = 13;
        int redstoneSlot = 12;
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = new ItemStack(module);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, stack);
        machine.getModuleHandler().setStackInSlot(redstoneSlot, new ItemStack(ModItems.REDSTONE_MODULE.get()));

        module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.LOW);
        if (!module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("LOW mode should show active while its control signal is absent");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 15);
        module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.HIGH);
        if (!module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("HIGH mode should show active while its control signal is present");
            return;
        }

        module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.LOW);
        if (module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("LOW mode should show inactive while its control signal is present");
            return;
        }

        module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.PULSE);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        if (module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("PULSE mode should show inactive when no rising edge is queued");
            return;
        }

        machine.setModuleData(redstoneSlot, 3, 0);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        machine.setModuleData(redstoneSlot, 3, 15);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        machine.setModuleData(redstoneSlot, 3, 0);
        module.isRedstoneControlSatisfied(stack, machine, ejectionSlot);
        if (!module.isRedstoneControlIndicatorActive(stack, machine, ejectionSlot)) {
            helper.fail("PULSE mode should show active while an ejection pass is queued");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionDropSpawnsAtMachineFaceCenter(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        ItemStack stack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.HIGH);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, stack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIAMOND));

        waitForDropPosition(helper, machine, module, stack, ejectionSlot, 0);
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionOverlayDoesNotCoverSlotBelowDownButton(GameTestHelper helper) {
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        if (module.doesOverlayCoverSlot(0, 0, 0, 36)) {
            helper.fail("The Ejection overlay must not cover the slot below its DOWN button");
            return;
        }

        helper.succeed();
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionPulseModeQueuesOnePassPerRisingEdge(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return;
        }

        int ejectionSlot = 13;
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int dropSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);

        EjectionModuleItem ejectionModule = ModItems.EJECTION_MODULE.get();
        ItemStack ejectionStack = new ItemStack(ejectionModule);
        ejectionModule.setRedstoneControlMode(ejectionStack, BaseModuleItem.RedstoneControlMode.PULSE);
        ejectionModule.setInventoryMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.CATCH);
        ejectionModule.setInventoryMode(ejectionStack, GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        machine.getModuleHandler().setStackInSlot(catchSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
        machine.getModuleHandler().setStackInSlot(dropSlot, new ItemStack(ModItems.INVENTORY_MODULE.get()));

        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OPEN);
        machine.getModuleHandler().setStackInSlot(ioSlot, ioStack);
        machine.getInventoryHandler().setStackInSlot(dropSlot, new ItemStack(Items.COBBLESTONE, 64));

        Direction machineFacing = helper.getLevel().getBlockState(machinePos)
                .getValue(MachineFrameworkBlock.FACING);
        BlockPos leverPos = machinePos.relative(machineFacing);
        helper.getLevel().setBlock(leverPos.below(), Blocks.STONE.defaultBlockState(), 3);
        var unpoweredLever = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, false);
        helper.getLevel().setBlock(leverPos, unpoweredLever, 3);

        if (machine.getRedstoneInputSignal() != 0) {
            helper.fail("The OPEN I/O face should read the initially unpowered external lever as zero");
            return;
        }

        helper.runAfterDelay(2, () -> {
            helper.getLevel().setBlock(leverPos, unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
            helper.runAfterDelay(1, () -> {
                helper.getLevel().setBlock(leverPos, unpoweredLever, 3);
                helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                    if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 1)) {
                        helper.fail("A short rising-edge pulse should queue one ejection pass");
                        return;
                    }

                    helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                        if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 1)) {
                            helper.fail("A single pulse must not eject repeatedly after its pending pass is consumed");
                            return;
                        }

                        helper.getLevel().setBlock(leverPos,
                                unpoweredLever.setValue(LeverBlock.POWERED, true), 3);
                        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                            if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 2)) {
                                helper.fail("A new rising edge should queue exactly one more ejection pass");
                                return;
                            }

                            helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
                                if (!hasExpectedTransfer(machine, catchSlot, dropSlot, 2)) {
                                    helper.fail("Holding the signal on must not retrigger pulse-mode ejection");
                                    return;
                                }
                                helper.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void dispenseBucketRemainderReturnsToMachineInventory(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        machine.getModuleHandler().setStackInSlot(ejectionSlot,
                createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE));
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);

        Direction outputDirection = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
        BlockPos waterPos = machine.getBlockPos().relative(outputDirection);
        helper.getLevel().setBlock(waterPos, Blocks.WATER.defaultBlockState(), 3);
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.BUCKET, 2));

        waitForBucketDispense(helper, machine, inventorySlot, waterPos, ejectionSlot, 0);
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ejectionModuleFilterBlocksDisallowedDropItems(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot),
                createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.DIRT, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 64) {
                helper.fail("A filter beside the Ejection Module should block disallowed DROP items");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void ioFilterBlocksDisallowedEjectionItems(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int inventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DISPENSE);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, inventorySlot);
        machine.getModuleHandler().setStackInSlot(GridDirection.LEFT.getAdjacentSlotIndex(ioSlot),
                createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(inventorySlot, new ItemStack(Items.ARROW, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            if (machine.getInventoryHandler().getStackInSlot(inventorySlot).getCount() != 64) {
                helper.fail("A filter beside the selected IO Module should block disallowed DISPENSE items");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void inventoryFilterOnlyBlocksItsEjectionRoute(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int filteredInventorySlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        int allowedInventorySlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        EjectionModuleItem module = ModItems.EJECTION_MODULE.get();
        module.setInventoryMode(ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.DROP);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, filteredInventorySlot);
        installInventoryModule(machine, allowedInventorySlot);
        machine.getModuleHandler().setStackInSlot(GridDirection.RIGHT.getAdjacentSlotIndex(filteredInventorySlot),
                createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(filteredInventorySlot, new ItemStack(Items.DIRT, 64));
        machine.getInventoryHandler().setStackInSlot(allowedInventorySlot, new ItemStack(Items.STONE, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack filtered = machine.getInventoryHandler().getStackInSlot(filteredInventorySlot);
            ItemStack allowed = machine.getInventoryHandler().getStackInSlot(allowedInventorySlot);
            if (filtered.getCount() != 64 || allowed.getCount() >= 64) {
                helper.fail("An inventory-adjacent filter should block only its own ejection source route");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void catchInventoryFilterLeavesRejectedItemsInWorld(GameTestHelper helper) {
        MachineFrameworkBlockEntity machine = createEjectionMachine(helper);
        if (machine == null) return;

        int ejectionSlot = 13;
        int ioSlot = GridDirection.UP.getAdjacentSlotIndex(ejectionSlot);
        int catchSlot = GridDirection.LEFT.getAdjacentSlotIndex(ejectionSlot);
        int sourceSlot = GridDirection.DOWN.getAdjacentSlotIndex(ejectionSlot);
        ItemStack ejectionStack = createEjectionStack(GridDirection.DOWN, EjectionModuleItem.InventoryMode.DROP);
        ModItems.EJECTION_MODULE.get().setInventoryMode(
                ejectionStack, GridDirection.LEFT, EjectionModuleItem.InventoryMode.CATCH);
        machine.getModuleHandler().setStackInSlot(ejectionSlot, ejectionStack);
        installIoModule(machine, ioSlot);
        installInventoryModule(machine, catchSlot);
        installInventoryModule(machine, sourceSlot);
        machine.getModuleHandler().setStackInSlot(
                GridDirection.LEFT.getAdjacentSlotIndex(catchSlot), createWhitelistFilter(helper, Items.STONE));
        machine.getInventoryHandler().setStackInSlot(sourceSlot, new ItemStack(Items.DIRT, 64));

        helper.runAfterDelay(Config.getIoTransferTickRate() + 2, () -> {
            ItemStack source = machine.getInventoryHandler().getStackInSlot(sourceSlot);
            ItemStack caught = machine.getInventoryHandler().getStackInSlot(catchSlot);
            BlockPos machinePos = machine.getBlockPos();
            boolean dirtDropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(machinePos).inflate(16.0))
                    .stream()
                    .anyMatch(itemEntity -> itemEntity.getItem().is(Items.DIRT));
            if (source.getCount() >= 64 || !caught.isEmpty() || !dirtDropped) {
                helper.fail("A catch-slot filter should reject the item without swallowing its world drop");
                return;
            }
            helper.succeed();
        });
    }

    private static MachineFrameworkBlockEntity createEjectionMachine(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(machinePos, ModBlocks.MACHINE_FRAMEWORK.get().defaultBlockState(), 3);
        if (!(helper.getLevel().getBlockEntity(machinePos) instanceof MachineFrameworkBlockEntity machine)) {
            helper.fail("Machine framework block must create its block entity");
            return null;
        }
        return machine;
    }

    private static ItemStack createEjectionStack(GridDirection inventoryDirection,
                                                  EjectionModuleItem.InventoryMode mode) {
        ItemStack stack = new ItemStack(ModItems.EJECTION_MODULE.get());
        ModItems.EJECTION_MODULE.get().setInventoryMode(stack, inventoryDirection, mode);
        return stack;
    }

    private static void installIoModule(MachineFrameworkBlockEntity machine, int slot) {
        ItemStack ioStack = new ItemStack(ModItems.IO_MODULE.get());
        IoModuleItem.setFaceMode(ioStack, RelativeSide.FRONT, IoModuleItem.FaceMode.OUTPUT);
        machine.getModuleHandler().setStackInSlot(slot, ioStack);
    }

    private static void installInventoryModule(MachineFrameworkBlockEntity machine, int slot) {
        machine.getModuleHandler().setStackInSlot(slot, new ItemStack(ModItems.INVENTORY_MODULE.get()));
    }

    private static ItemStack createWhitelistFilter(GameTestHelper helper, Item allowedItem) {
        ItemStack filterStack = new ItemStack(ModItems.FILTER_MODULE.get());
        ItemStackHandler filterInventory = FilterModuleItem.getFilterInventory(
                filterStack, helper.getLevel().registryAccess());
        filterInventory.setStackInSlot(0, new ItemStack(allowedItem));
        FilterModuleItem.saveFilterInventory(filterStack, filterInventory, helper.getLevel().registryAccess());
        return filterStack;
    }

    private static boolean hasExpectedTransfer(MachineFrameworkBlockEntity machine,
                                               int catchSlot, int dropSlot, int expectedCount) {
        return machine.getInventoryHandler().getStackInSlot(catchSlot).getCount() == expectedCount
                && machine.getInventoryHandler().getStackInSlot(dropSlot).getCount() == 64 - expectedCount;
    }

    private static void waitForDropPosition(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                            EjectionModuleItem module, ItemStack stack, int ejectionSlot,
                                            int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            int tickRate = Config.getIoTransferTickRate();
            if (helper.getLevel().getGameTime() % tickRate != 0) {
                if (ticksWaited >= tickRate + 1) {
                    helper.fail("Could not reach an Ejection tick for the DROP position check");
                    return;
                }
                waitForDropPosition(helper, machine, module, stack, ejectionSlot, ticksWaited + 1);
                return;
            }

            module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.IGNORE);
            module.tickModule(helper.getLevel(), machine.getBlockPos(), machine, ejectionSlot, stack);
            module.setRedstoneControlMode(stack, BaseModuleItem.RedstoneControlMode.HIGH);

            ItemEntity droppedItem = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(machine.getBlockPos()).inflate(3.0))
                    .stream()
                    .filter(itemEntity -> itemEntity.getItem().is(Items.DIAMOND))
                    .findFirst()
                    .orElse(null);
            if (droppedItem == null) {
                helper.fail("The Ejection DROP path should create an item entity");
                return;
            }

            Direction direction = machine.getBlockState().getValue(MachineFrameworkBlock.FACING);
            double expectedX = machine.getBlockPos().getX() + 0.5 + direction.getStepX() * 0.5;
            double expectedY = machine.getBlockPos().getY() + 0.5 + direction.getStepY() * 0.5;
            double expectedZ = machine.getBlockPos().getZ() + 0.5 + direction.getStepZ() * 0.5;
            if (Math.abs(droppedItem.getX() - expectedX) > 1.0E-6
                    || Math.abs(droppedItem.getY() - expectedY) > 1.0E-6
                    || Math.abs(droppedItem.getZ() - expectedZ) > 1.0E-6) {
                helper.fail("Ejection DROP should spawn at " + expectedX + ", " + expectedY + ", " + expectedZ
                        + " but spawned at " + droppedItem.position());
                return;
            }

            double forwardSpeed = droppedItem.getDeltaMovement().x * direction.getStepX()
                    + droppedItem.getDeltaMovement().z * direction.getStepZ();
            double vanillaSpread = 0.0172275 * 6;
            if (forwardSpeed < 0.2 - vanillaSpread || forwardSpeed > 0.3 + vanillaSpread) {
                helper.fail("Ejection DROP forward velocity should use vanilla-style launch motion, got "
                        + forwardSpeed);
                return;
            }

            helper.succeed();
        });
    }

    private static void waitForBucketDispense(GameTestHelper helper, MachineFrameworkBlockEntity machine,
                                              int inventorySlot, BlockPos waterPos, int ejectionSlot,
                                              int ticksWaited) {
        helper.runAfterDelay(1, () -> {
            int waterBuckets = 0;
            for (int slot = 0; slot < machine.getInventoryHandler().getSlots(); slot++) {
                ItemStack stack = machine.getInventoryHandler().getStackInSlot(slot);
                if (stack.is(Items.WATER_BUCKET)) {
                    waterBuckets += stack.getCount();
                }
            }

            ItemStack remainingBuckets = machine.getInventoryHandler().getStackInSlot(inventorySlot);
            if (remainingBuckets.getCount() == 1 && waterBuckets == 1
                    && helper.getLevel().getBlockState(waterPos).isAir()) {
                machine.getModuleHandler().setStackInSlot(ejectionSlot, ItemStack.EMPTY);
                helper.succeed();
                return;
            }

            if (ticksWaited >= Config.getIoTransferTickRate() + 2) {
                helper.fail("Dispensing a bucket stack should pick up water and retain the filled bucket; remaining="
                        + remainingBuckets + ", waterBuckets=" + waterBuckets + ", target="
                        + helper.getLevel().getBlockState(waterPos) + ", fluid="
                        + helper.getLevel().getFluidState(waterPos));
                return;
            }

            waitForBucketDispense(helper, machine, inventorySlot, waterPos, ejectionSlot, ticksWaited + 1);
        });
    }
}