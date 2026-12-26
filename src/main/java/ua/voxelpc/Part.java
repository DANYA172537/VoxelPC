package ua.voxelpc;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import ua.voxelpc.client.Workstation;

public class Part extends HorizontalDirectionalBlock {
    static final VoxelShape KEYS = box(1,0,5,15,1.5,11);
    private final VoxelShape normal, sideways;
    Part(VoxelShape shape) { this(shape, 0); }
    Part(VoxelShape shape, int light) {
        super(BlockBehaviour.Properties.of().strength(1.5f, 4f).sound(SoundType.METAL)
              .noOcclusion().lightLevel(s -> light != 0 && s.getValue(Monitor.LIT) ? light : 0));
        normal = shape;
        VoxelShape swapped = Shapes.empty();
        for (var b : shape.toAabbs()) swapped = Shapes.or(swapped, Shapes.box(b.minZ,b.minY,b.minX,b.maxZ,b.maxY,b.maxX));
        sideways = swapped;
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? sideways : normal;
    }
    @Override public void appendHoverText(ItemStack item, BlockGetter level, List<Component> tip, TooltipFlag flags) {
        tip.add(Component.translatable("voxelpc.build").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    // Each peripheral binds to the nearest tower in its surrounding 3x3x3 volume.
    public static BlockPos tower(Level level, BlockPos origin) {
        BlockPos chosen = null;
        double best = 4;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-1,-1,-1), origin.offset(1,1,1))) {
            double d = p.distSqr(origin);
            if (d < best && level.hasChunkAt(p) && level.getBlockState(p).is(VoxelPC.TOWER.get())) {
                chosen = p.immutable();
                best = d;
            }
        }
        return chosen;
    }
    public static BlockPos part(Level level, BlockPos pc, Block block) {
        for (BlockPos p : BlockPos.betweenClosed(pc.offset(-1,-1,-1), pc.offset(1,1,1))) {
            if (level.hasChunkAt(p) && level.getBlockState(p).is(block) && pc.equals(tower(level,p))) return p.immutable();
        }
        return null;
    }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                           InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem && !player.isShiftKeyDown())
            return InteractionResult.PASS;
        ItemStack held=player.getItemInHand(hand);
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            BlockPos target=tower(level,pos);
            if(target!=null) Lan.target(sp,target);
        }
        if (!level.isClientSide && held.is(VoxelPC.USB.get()) && FlashDrive.id(held)==null
                && tower(level,pos)!=null) {
            held.getOrCreateTag().putUUID("FlashId",java.util.UUID.randomUUID());
        }
        if (level.isClientSide) {
            BlockPos pc = tower(level, pos);
            if (pc == null) warn(player,"tower");
            else if (part(level,pc,VoxelPC.MONITOR.get()) == null) warn(player,"monitor");
            else if (part(level,pc,VoxelPC.KEYBOARD.get()) == null) warn(player,"keyboard");
            else if (level.getBlockEntity(pc) instanceof Computer computer && computer.id() != null)
                Workstation.open(pc, computer.id(), held.is(VoxelPC.DISK.get()),held.is(VoxelPC.USB.get())?hand:null);
            else warn(player,"sync");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    private static void warn(Player player, String part) {
        player.displayClientMessage(Component.translatable("voxelpc.need." + part), true);
    }
}
