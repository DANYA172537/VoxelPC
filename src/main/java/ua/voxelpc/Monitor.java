package ua.voxelpc;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.Shapes;

final class Monitor extends Part {
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    Monitor() {
        super(Shapes.or(box(1,3,2,15,14,14),box(6,1,6,10,3,10),box(3,0,3,13,1,13)), 5);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b); b.add(LIT);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return super.getStateForPlacement(ctx).setValue(LIT, tower(ctx.getLevel(),ctx.getClickedPos()) != null);
    }
}
