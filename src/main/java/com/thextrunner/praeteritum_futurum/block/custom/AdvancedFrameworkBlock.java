package com.thextrunner.praeteritum_futurum.block.custom;

import com.mojang.serialization.MapCodec;
import com.thextrunner.praeteritum_futurum.block.MachineGridLayout;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jetbrains.annotations.NotNull;

/** Advanced Framework block variant using the shared machine behavior and expanded grid layout. */
public class AdvancedFrameworkBlock extends MachineFrameworkBlock {
    /** Codec used to serialize and deserialize this block variant. */
    public static final MapCodec<AdvancedFrameworkBlock> CODEC = simpleCodec(AdvancedFrameworkBlock::new);

    /** Creates the Advanced Framework with its expanded module-grid layout.
     *
     * @param properties block properties supplied during registration
     */
    public AdvancedFrameworkBlock(BlockBehaviour.Properties properties) {
        super(properties, MachineGridLayout.ADVANCED_FRAMEWORK);
    }

    /** Returns the codec registered for the Advanced Framework block variant.
     *
     * @return Advanced Framework block codec
     */
    @Override
    @NotNull
    public MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
}