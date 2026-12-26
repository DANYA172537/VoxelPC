package ua.voxelpc;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

final class BootDisk extends Item {
    BootDisk() { super(new Properties().stacksTo(1)); }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tip, TooltipFlag flags) {
        tip.add(Component.translatable("voxelpc.disk.hint").withStyle(net.minecraft.ChatFormatting.AQUA));
    }
}
