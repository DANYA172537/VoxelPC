package ua.voxelpc.client;

import java.nio.file.*;
import java.io.*;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ua.voxelpc.*;

@Mod.EventBusSubscriber(modid=VoxelPC.ID, value=Dist.CLIENT)
public final class Workstation {
    static final String VOXELOS = VirtualPC.VOXELOS;
    static volatile VirtualPC vm;
    static BlockPos location;
    private static boolean hooked;
    private Workstation() {}
    @SubscribeEvent public static void login(ClientPlayerNetworkEvent.LoggingIn event) {
        Lan.open=panel->Minecraft.getInstance().setScreen(new RouterScreen(panel));
    }

    public static void open(BlockPos pos, UUID id, boolean settings) {
        open(pos,id,settings,null);
    }
    public static void open(BlockPos pos, UUID id, boolean settings, net.minecraft.world.InteractionHand usb) {
        Minecraft mc = Minecraft.getInstance();
        if (!hooked) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                VirtualPC machine = vm;
                if (machine != null) machine.awaitExit();
            },"VoxelPC / exit"));
            hooked = true;
        }
        if (vm != null && vm.active() && !vm.id.equals(id)) {
            if (mc.player != null) mc.player.displayClientMessage(Component.translatable("voxelpc.busy"),true);
            // Retain access to the power controls even if the original tower was removed.
            mc.setScreen(new PowerScreen(vm,true));
            return;
        }
        if (vm == null || !vm.id.equals(id)) {
            vm = new VirtualPC(mc.gameDirectory.toPath(),id);
        }
        location = pos.immutable();
        if (!vm.active()) mc.setScreen(new SetupScreen(vm,usb));
        else if (settings) mc.setScreen(new PowerScreen(vm,false));
        else mc.setScreen(new DisplayScreen(vm));
    }

    static boolean nearby(VirtualPC machine) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || location == null || !mc.player.isAlive()
            || !location.closerToCenterThan(mc.player.position(),8)) return false;
        return mc.level.getBlockEntity(location) instanceof Computer pc && machine.id.equals(pc.id())
            && Part.part(mc.level,location,VoxelPC.MONITOR.get()) != null
            && Part.part(mc.level,location,VoxelPC.KEYBOARD.get()) != null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (vm != null) vm.awaitExit();
        vm = null; location = null;
        Lan.local=null;
        Video.clear();
    }
    static void installExample(VirtualPC vm) throws IOException {
        Files.createDirectories(vm.media);
        Path os=vm.media.resolve(VOXELOS);
        if(Files.notExists(os,LinkOption.NOFOLLOW_LINKS)) {
            try(var in=Workstation.class.getResourceAsStream("/voxelpc/voxelos.img")) {
                if(in!=null) Files.copy(in,os);
            }
        }
        Path image = vm.media.resolve("BootLab.img");
        if (Files.notExists(image,LinkOption.NOFOLLOW_LINKS)) {
            try (var in = Workstation.class.getResourceAsStream("/voxelpc/bootlab.img")) {
                if (in != null) Files.copy(in,image);
            }
        }
    }
}
