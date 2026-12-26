package ua.voxelpc;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;

public final class Router extends Block implements EntityBlock {
    Router() { super(BlockBehaviour.Properties.of().strength(1).noOcclusion()); }
    @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s,net.minecraft.world.level.BlockGetter l,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext c) {
        return box(1,0,3,15,4,13);
    }
    @Override public Device newBlockEntity(BlockPos pos,BlockState s) { return new Device(pos,s); }
    @Override public void setPlacedBy(Level l,BlockPos pos,BlockState s,LivingEntity e,ItemStack stack) {
        if(e instanceof ServerPlayer p && l.getBlockEntity(pos) instanceof Device d) {
            d.owner=p.getUUID(); d.setChanged();
        }
    }
    @Override public InteractionResult use(BlockState s,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit) {
        if(p instanceof ServerPlayer sp && l.getBlockEntity(pos) instanceof Device d) Lan.show(sp,d);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    public static final class Device extends BlockEntity {
        UUID owner;
        String name="VoxelNet",pin=UUID.randomUUID().toString().substring(0,8);
        int subnet=42;
        public Device(BlockPos pos,BlockState s) { super(VoxelPC.ROUTER_ENTITY.get(),pos,s); }
        @Override public void setRemoved() {
            if(level!=null && !level.isClientSide) Lan.clear(this);
            super.setRemoved();
        }
        @Override protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if(owner!=null) tag.putUUID("Owner",owner);
            tag.putString("SSID",name); tag.putString("Code",pin); tag.putInt("Subnet",subnet);
        }
        @Override public void load(CompoundTag tag) {
            super.load(tag);
            if(tag.hasUUID("Owner")) owner=tag.getUUID("Owner");
            name=tag.getString("SSID"); pin=tag.getString("Code"); subnet=tag.getInt("Subnet");
        }
    }
}
