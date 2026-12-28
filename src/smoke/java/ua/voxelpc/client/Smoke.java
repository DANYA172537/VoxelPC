package ua.voxelpc.client;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ua.voxelpc.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F8;

@Mod.EventBusSubscriber(modid="voxelpc",value=Dist.CLIENT)
public final class Smoke {
  static int stage,ticks,readyTicks;
  static final String IMAGE=VirtualPC.VOXELOS;
  static Button button(Panel screen,String name) {
    for(var child:screen.children())
      if(child instanceof Button b && b.visible && name.equals(b.getMessage().getString())) return b;
    return null;
  }
  static void click(Panel screen,String name) {
    Button b=button(screen,name);
    if(b==null || !b.active) throw new AssertionError("Missing button "+name);
    b.onPress();
  }
  static boolean desktop() {
    var vm=Workstation.vm;
    var f=vm==null?null:Video.frame(vm);
    // VoxelOS draws its taskbar last. QEMU also uses 640x480 before the BIOS loads.
    return f!=null && f.width()==640 && f.height()==480 &&
        (f.pixel(440*640)&0xffffff)==0xe0edfc;
  }
  static void fail(Minecraft mc,String reason) {
    var vm=Workstation.vm;
    System.err.println("VPC SMOKE FAILED stage "+stage+" "+reason+" "+mc.screen+
        (vm==null?"":" "+vm.state()+" "+vm.error()+" "+vm.log));
    snap(mc,"blocked");
    if(vm!=null) vm.awaitExit();
    next(9);mc.stop();
  }
  static final BlockPos PC=new BlockPos(0,65,3),MON=PC.west(),KEYS=MON.north();
  static void snap(Minecraft mc,String s) {
    System.out.println("VPC screenshot "+s);
    Screenshot.grab(mc.gameDirectory,s+".png",mc.getMainRenderTarget(),c->{});
  }
  static void next(int n) { stage=n;ticks=0;System.out.println("VPC smoke stage "+n); }
  @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
    if(event.phase!=TickEvent.Phase.END) return;
    var mc=Minecraft.getInstance(); ticks++;
    if(stage==8 || stage==9) return;
    if(ticks>switch(stage){case 0,1->3600;case 3->1800;case 4->1000;default->450;}) {
      fail(mc,"timeout");return;
    }
    if(stage==0 && mc.screen instanceof TitleScreen && mc.getOverlay()==null) {
      mc.options.pauseOnLostFocus=false;
      next(1);
      var settings=new LevelSettings("VoxelPC",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(), WorldDataConfiguration.DEFAULT);
      mc.createWorldOpenFlows().createFreshLevel("Lab"+System.currentTimeMillis(),settings,new WorldOptions(4,false,false),
         reg->reg.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
    } else if (stage==1 && mc.level!=null && mc.player!=null && mc.screen==null && mc.getSingleplayerServer()!=null) {
      next(2);
      mc.options.hideGui=true;
      var server=mc.getSingleplayerServer(); var uid=mc.player.getUUID();
      server.execute(()->{
        var l=server.overworld();
        l.setDayTime(1500);
        for(int i=-8;i<=8;i++)for(int k=-4;k<=8;k++)l.setBlockAndUpdate(new BlockPos(i,64,k),Blocks.SPRUCE_PLANKS.defaultBlockState());
        for(int i=-8;i<=8;i++)for(int k=65;k<=70;k++)l.setBlockAndUpdate(new BlockPos(i,k,5), (k==65?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.CYAN_TERRACOTTA).defaultBlockState());
        for(int i=-4;i<=4;i++)for(int k=2;k<=4;k++) l.setBlockAndUpdate(new BlockPos(i,64,k),Blocks.OAK_PLANKS.defaultBlockState());
        l.setBlockAndUpdate(PC,VoxelPC.TOWER.get().defaultBlockState());
        l.setBlockAndUpdate(MON,VoxelPC.MONITOR.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT,true));
        l.setBlockAndUpdate(KEYS,VoxelPC.KEYBOARD.get().defaultBlockState());
        l.setBlockAndUpdate(new BlockPos(-3,65,3),Blocks.POTTED_FERN.defaultBlockState());
        l.setBlockAndUpdate(new BlockPos(2,65,4),Blocks.LANTERN.defaultBlockState());
        server.getPlayerList().getPlayer(uid).teleportTo(l,-.18,65,.62,-3f,27f);
      });
    } else if(stage==2 && ticks>90 && mc.level!=null && mc.level.getBlockEntity(PC) instanceof Computer pc && pc.id()!=null) {
      snap(mc,"desk");
      mc.level.getBlockState(MON).use(mc.level,mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(MON),Direction.NORTH,MON,false));
      next(3);
    } else if(stage==3 && ticks>15 && mc.screen instanceof SetupScreen s) {
      Button start=button(s,Panel.t("start").getString());
      if(start==null || !start.active) { readyTicks=0; return; }
      if(++readyTicks<8) return; // capture the ready screen, not the preceding unpack progress frame
      if(button(s,IMAGE)==null) { fail(mc,"Expected default "+IMAGE); return; }
      System.out.println("VPC default "+IMAGE+" runtime "+s.vm.executable());
      snap(mc,"setup");
      click(s,Panel.t("browse").getString());next(10);
    } else if(stage==10 && ticks>12 && mc.screen instanceof MediaScreen s) {
      snap(mc,"media");s.onClose();next(11);
    } else if(stage==11 && ticks>8 && mc.screen instanceof SetupScreen s) {
      click(s,Panel.t("profiles").getString());next(12);
    } else if(stage==12 && ticks>12 && mc.screen instanceof PresetsScreen s) {
      snap(mc,"profiles");click(s,"VoxelOS "+BootMenu.PROFILES.get(0).specs());next(13);
    } else if(stage==13 && ticks>12 && mc.screen instanceof SetupScreen s) {
      if(button(s,"128 MiB")==null || button(s,IMAGE)==null) { fail(mc,"Preset");return; }
      click(s,Panel.t("start").getString());next(4);
    } else if(stage==4) {
      if(ticks>15 && (Workstation.vm==null || !Workstation.vm.active())) {
        fail(mc,"Guest did not start");return;
      }
      if(mc.screen instanceof DisplayScreen && desktop()) {
        System.out.println("VPC VoxelOS 640x480 desktop detected");next(5);
      }
    } else if(stage==5 && ticks>25 && mc.screen instanceof DisplayScreen s && desktop()) {
      snap(mc,"guest");click(s,Panel.t("view.keys").getString());next(14);
    } else if(stage==14 && ticks>12 && mc.screen instanceof DisplayScreen s) {
      snap(mc,"tray");click(s,"F5");next(15);
    } else if(stage==15 && ticks>22 && mc.screen instanceof DisplayScreen s) {
      snap(mc,"calc");click(s,Panel.t("view.fit").getString());next(16);
    } else if(stage==16 && ticks>12 && mc.screen instanceof DisplayScreen s) {
      snap(mc,"pixel");s.keyPressed(GLFW_KEY_F8,0,0);next(6);
    } else if(stage==6 && ticks>30 && mc.screen==null) {
      snap(mc,"live");Workstation.vm.shutdown();next(7);
    } else if(stage==7 && ticks>40 && !Workstation.vm.active()) {
      if(Workstation.vm.state()!=VirtualPC.State.OFF) { fail(mc,"Guest shutdown failed");return; }
      mc.setScreen(new SetupScreen(Workstation.vm));next(17);
    } else if(stage==17 && ticks>10 && mc.screen instanceof SetupScreen s) {
      click(s,Panel.t("drives").getString());next(18);
    } else if(stage==18 && ticks>12 && mc.screen instanceof DiskScreen s) {
      click(s,Panel.t("copy.save").getString());next(19);
    } else if(stage==19 && ticks>16 && mc.screen instanceof DiskScreen s && !s.vm.maintaining()) {
      if(!s.vm.backups.status().equals("saved")) { fail(mc,"Backup failed");return; }
      snap(mc,"disks");click(s,Panel.t("copy.restore").getString());
      click(s,Panel.t("copy.confirm").getString());next(20);
    } else if(stage==20 && ticks>15 && mc.screen instanceof DiskScreen s && !s.vm.maintaining()) {
      if(!s.vm.backups.status().equals("restored")) { fail(mc,"Restore failed");return; }
      System.out.println("VPC SMOKE COMPLETE");next(8);mc.stop();
    }
  }
}
