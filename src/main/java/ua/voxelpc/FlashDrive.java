package ua.voxelpc;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class FlashDrive extends Item {
    FlashDrive() { super(new Properties().stacksTo(1)); }
    public static UUID id(ItemStack stack) {
        var tag=stack.getTag();
        return tag!=null && tag.hasUUID("FlashId")?tag.getUUID("FlashId"):null;
    }
    private static int tier(ItemStack stack) {
        return stack.hasTag()?Math.max(0,Math.min(14,stack.getTag().getInt("Tier"))):0;
    }
    public static long bytes(ItemStack stack) { return (4L<<20)<<tier(stack); }
    public static String size(ItemStack stack) {
        long mb=bytes(stack)>>20;
        return mb<1024?mb+" MiB":(mb>>10)+" GiB";
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        ItemStack stack=player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || id(stack)!=null) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            stack.getOrCreateTag().putInt("Tier",(tier(stack)+1)%15);
            player.displayClientMessage(Component.literal("USB: "+size(stack)),true);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> tip,TooltipFlag flags) {
        UUID id=id(stack);
        tip.add(Component.literal(size(stack)+(id==null?"":" #"+id.toString().substring(0,8))));
        tip.add(Component.translatable(id==null?"voxelpc.usb.size":"voxelpc.usb.use"));
    }
}
