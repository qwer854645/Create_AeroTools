package com.createaerotools.block;

import com.createaerotools.index.CATBlockEntities;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class StructureStabilizerBlock extends DirectionalKineticBlock implements IBE<StructureStabilizerBlockEntity> {
    public StructureStabilizerBlock(Properties properties) { super(properties); }
    @Override public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(FACING).getAxis();
    }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
    @Override public Class<StructureStabilizerBlockEntity> getBlockEntityClass() { return StructureStabilizerBlockEntity.class; }
    @Override public BlockEntityType<? extends StructureStabilizerBlockEntity> getBlockEntityType() {
        return CATBlockEntities.STRUCTURE_STABILIZER.get();
    }
}
