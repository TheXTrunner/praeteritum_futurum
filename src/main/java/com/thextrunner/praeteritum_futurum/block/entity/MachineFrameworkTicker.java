package com.thextrunner.praeteritum_futurum.block.entity;

import com.thextrunner.praeteritum_futurum.Config;
import com.thextrunner.praeteritum_futurum.api.module.IModuleAmbientSound;
import com.thextrunner.praeteritum_futurum.api.module.IModuleIoHandler;
import com.thextrunner.praeteritum_futurum.api.module.IModuleTickHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Dispatches the client and server tick phases for a Machine Framework block entity. */
final class MachineFrameworkTicker {
    /** Prevents instances of this static tick dispatcher. */
    private MachineFrameworkTicker() {
    }

    /** Invokes ambient-sound callbacks for installed modules on the client. */
    static void clientTick(Level level, BlockPos blockPos, MachineFrameworkBlockEntity blockEntity) {
        if (!level.isClientSide()) return;

        for (int slot = 0; slot < blockEntity.getModuleHandler().getSlots(); slot++) {
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleAmbientSound ambientSound) {
                ambientSound.tickAmbientSound(level, blockPos, blockEntity, slot, moduleStack);
            }
        }
    }

    /** Runs lifecycle, input, module, circuit, and scheduled output phases on the server. */
    static void serverTick(Level level, BlockPos blockPos, MachineFrameworkBlockEntity blockEntity) {
        if (level.isClientSide()) return;

        int tickRate = Config.getIoTransferTickRate();
        boolean shouldTransfer = level.getGameTime() % tickRate == 0;
        blockEntity.tickModuleLifecycles((ServerLevel) level, blockPos);

        if (shouldTransfer) {
            blockEntity.tickInputIoModules(level, blockPos);
        }

        for (int slot = 0; slot < blockEntity.getModuleHandler().getSlots(); slot++) {
            ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot);
            if (moduleStack.getItem() instanceof IModuleTickHandler moduleTick
                    && moduleTick.shouldParticipateInModuleTick(level, blockPos, blockEntity, slot, moduleStack)) {
                moduleTick.tickModuleInput(level, blockPos, blockEntity, slot, moduleStack);
                if (!moduleTick.isRedstoneControlSatisfied(moduleStack, blockEntity, slot)) continue;
                moduleTick.tickModule(level, blockPos, blockEntity, slot, moduleStack);
                blockEntity.getModuleHandler().setStackInSlot(slot, moduleStack);
            }
        }

        blockEntity.tickModuleRedstoneCircuits(level, blockPos);

        if (shouldTransfer) {
            for (int slot = 0; slot < blockEntity.getModuleHandler().getSlots(); slot++) {
                ItemStack moduleStack = blockEntity.getModuleHandler().getStackInSlot(slot);
                if (moduleStack.getItem() instanceof IModuleIoHandler ioModule) {
                    ioModule.tickOutputs(level, blockPos, blockEntity, slot, moduleStack);
                }
            }
        }
    }
}