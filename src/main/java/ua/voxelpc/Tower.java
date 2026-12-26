package ua.voxelpc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class Tower extends Part implements EntityBlock {
    Tower() { super(box(4,0,1,12,15,15)); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Computer(pos, state); }
    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState prior, boolean moving) {
        super.onPlace(state,level,pos,prior,moving);
        if (!prior.is(state.getBlock())) refresh(level,pos);
    }
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state,level,pos,next,moving);
        if (!next.is(state.getBlock())) refresh(level,pos);
    }
    private static void refresh(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1,-1,-1), pos.offset(1,1,1))) {
            if (!level.hasChunkAt(p)) continue;
            var s = level.getBlockState(p);
            if (s.is(VoxelPC.MONITOR.get())) {
                boolean on = level.getBlockState(pos).is(VoxelPC.TOWER.get()) || tower(level,p) != null;
                if (s.getValue(Monitor.LIT) != on) level.setBlock(p.immutable(), s.setValue(Monitor.LIT,on), 3);
            }
        }
    }
}
