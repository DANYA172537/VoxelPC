package ua.voxelpc;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

// The server stores only the hardware identity. Media and disk contents stay on the client.
public final class Computer extends BlockEntity {
    private UUID identity;
    public Computer(BlockPos pos, BlockState state) {
        super(VoxelPC.PC.get(), pos, state);
    }
    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && identity == null) {
            identity = UUID.randomUUID();
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }
    public UUID id() { return identity; }
    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (identity != null) tag.putUUID("MachineId", identity);
    }
    @Override public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.hasUUID("MachineId")) identity = tag.getUUID("MachineId");
    }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
