package ua.voxelpc;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Server integration tests, included only by builds with -PtestWorld. */
@GameTestHolder(VoxelPC.ID)
@PrefixGameTestTemplate(false)
public final class VoxelTests {
    // Test coordinates start at the structure block. The template starts one
    // block above it, so its stone floor is at y=1 and the work surface at y=2.
    private static final BlockPos PC = new BlockPos(1, 2, 2);
    private static final BlockPos SCREEN = new BlockPos(2, 2, 2);
    private static final BlockPos KEYS = new BlockPos(2, 2, 1);
    private static final BlockPos MOVED = new BlockPos(3, 2, 2);

    private static void place(GameTestHelper test, BlockPos local, ItemStack stack) {
        // Go through BlockItem so getStateForPlacement and BlockEntityTag both run.
        Player player = test.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos pos = test.absolutePos(local);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
        test.assertTrue(test.getLevel().isEmptyBlock(pos), "Work surface occupied at " + local);
        BlockHitResult hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
        test.assertTrue(pos.equals(context.getClickedPos()), "Placement target differs from " + local);
        BlockItem item = (BlockItem) stack.getItem();
        test.assertTrue(item.place(context).consumesAction(), "Could not place " + item + " at " + local);
        test.assertBlockPresent(item.getBlock(), local);
    }

    private static void assertDisplay(GameTestHelper test, boolean lit) {
        test.assertBlockProperty(SCREEN, Monitor.LIT, lit);
        BlockState screen = test.getLevel().getBlockState(test.absolutePos(SCREEN));
        test.assertTrue(screen.getLightEmission() == (lit ? 5 : 0), "Wrong monitor light emission");
    }

    @GameTest(template = "desk")
    public static void flashTransfer(GameTestHelper test) {
        place(test,PC,new ItemStack(VoxelPC.TOWER.get()));
        var level=test.getLevel();
        var pos=test.absolutePos(PC);
        var first=test.makeMockSurvivalPlayer();
        var second=test.makeMockSurvivalPlayer();
        var hand=InteractionHand.MAIN_HAND;
        var drive=new ItemStack(VoxelPC.USB.get());
        first.setItemInHand(hand,drive);
        first.setShiftKeyDown(true);
        for(int i=0;i<14;i++) drive.use(level,first,hand);
        test.assertTrue(FlashDrive.bytes(drive)==(64L<<30),"64 GiB capacity");
        first.setShiftKeyDown(false);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        level.getBlockState(pos).use(level,first,hand,hit);
        UUID id=FlashDrive.id(drive);
        test.assertTrue(id!=null,"USB identity not assigned");
        first.setItemInHand(hand,ItemStack.EMPTY);
        second.setItemInHand(hand,ItemStack.of(drive.save(new net.minecraft.nbt.CompoundTag())));
        level.getBlockState(pos).use(level,second,hand,hit);
        second.setShiftKeyDown(true);
        var received=second.getItemInHand(hand);
        received.use(level,second,hand);
        test.assertTrue(id.equals(FlashDrive.id(received)) && FlashDrive.bytes(received)==(64L<<30),"USB changed after trade");
        test.succeed();
    }

    @GameTest(template = "desk")
    public static void connectAndDisconnect(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos pc = test.absolutePos(PC);
        BlockPos keys = test.absolutePos(KEYS);
        BlockPos screen = test.absolutePos(SCREEN);
        place(test, SCREEN, new ItemStack(VoxelPC.MONITOR.get()));
        place(test, KEYS, new ItemStack(VoxelPC.KEYBOARD.get()));
        assertDisplay(test, false);
        test.assertTrue(Part.tower(level, keys) == null, "Keyboard linked without a tower");
        place(test, PC, new ItemStack(VoxelPC.TOWER.get()));
        assertDisplay(test, true);
        test.assertTrue(pc.equals(Part.tower(level, keys)), "Diagonal keyboard link failed");
        test.assertTrue(pc.equals(Part.tower(level, screen)), "Adjacent monitor link failed");
        test.assertTrue(screen.equals(Part.part(level, pc, VoxelPC.MONITOR.get())), "Tower missed monitor");
        test.assertTrue(keys.equals(Part.part(level, pc, VoxelPC.KEYBOARD.get())), "Tower missed keyboard");
        test.assertTrue(Part.tower(level, test.absolutePos(MOVED)) == null,
                "Tower linked outside its 3x3x3 range");
        level.removeBlock(pc, false);
        assertDisplay(test, false);
        test.assertTrue(Part.tower(level, keys) == null, "Keyboard still linked after tower removal");
        test.succeed();
    }

    @GameTest(template = "desk")
    public static void mineAndReplace(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos pc = test.absolutePos(PC);
        place(test, PC, new ItemStack(VoxelPC.TOWER.get()));
        place(test, SCREEN, new ItemStack(VoxelPC.MONITOR.get()));
        assertDisplay(test, true);
        // Forge calls Computer.onLoad on a subsequent block entity tick.
        test.runAfterDelay(3, () -> {
            Computer computer = (Computer) test.getBlockEntity(PC);
            UUID id = computer.id();
            test.assertTrue(id != null, "A new tower did not get an identity");
            test.assertTrue(id.equals(computer.getUpdateTag().getUUID("MachineId")), "Wrong synced identity");

            // Use the same removal and harvesting hooks as a server survival break.
            Player miner = test.makeMockSurvivalPlayer();
            ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
            miner.setItemInHand(InteractionHand.MAIN_HAND, pick);
            BlockState state = level.getBlockState(pc);
            test.assertTrue(state.canHarvestBlock(level, pc, miner), "Pickaxe could not harvest tower");
            test.assertTrue(state.onDestroyedByPlayer(level, pc, miner, true, state.getFluidState()),
                    "Tower removal failed");
            state.getBlock().destroy(level, pc, state);
            state.getBlock().playerDestroy(level, miner, pc, state, computer, pick);
            assertDisplay(test, false);
            var entities = level.getEntitiesOfClass(ItemEntity.class, new AABB(pc).inflate(0.5),
                    e -> e.getItem().is(VoxelPC.TOWER.get().asItem()));
            test.assertTrue(entities.size() == 1, "Expected one dropped tower, got " + entities.size());
            ItemStack stack = entities.get(0).getItem().copy();
            entities.get(0).discard();
            var data = BlockItem.getBlockEntityData(stack);
            test.assertTrue(data != null && data.hasUUID("MachineId") && id.equals(data.getUUID("MachineId")),
                    "Tower loot did not copy MachineId to BlockEntityTag");

            // Place the actual drop on the opposite side of the monitor.
            place(test, MOVED, stack);
            assertDisplay(test, true);
            test.runAfterDelay(3, () -> {
                Computer next = (Computer) test.getBlockEntity(MOVED);
                test.assertTrue(computer != next && id.equals(next.id()), "Moved tower lost its identity");
                test.succeed();
            });
        });
    }
}
