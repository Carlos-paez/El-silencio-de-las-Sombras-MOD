package com.elsilente.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Linterna de Sombras colocada en el suelo: emite una luz debil (nivel 5)
 * capaz de disipar Sombras Debiles que se acerquen (si hay 2 o menos), y
 * conserva las cargas en su BlockEntity para recogerla con el mismo estado.
 */
public class LinternaSombrasBlock extends Block implements EntityBlock {

    public static final BooleanProperty ENCENDIDA = BooleanProperty.create("encendida");

    public LinternaSombrasBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(ENCENDIDA, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ENCENDIDA);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LinternaSombrasBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, blockEntity) -> {
            if (blockEntity instanceof LinternaSombrasBlockEntity linterna) {
                LinternaSombrasBlockEntity.serverTick(lvl, pos, st, linterna);
            }
        };
    }
}
