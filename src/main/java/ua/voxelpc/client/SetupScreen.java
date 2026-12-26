package ua.voxelpc.client;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import ua.voxelpc.*;

final class SetupScreen extends Panel {
    private static final int[] RAM = {128,256,512,1024,2048,3072,4096,6144,8192};
    private static final int[] DISK = {4,8,16,32,64,96,128};
    private int ram=3, size=3, cpus=2, index;
    int resX=1280, resY=720;
    private boolean uefi, whpx, network, initialized, hasDisk, available;
    private java.util.concurrent.CompletableFuture<Path> preparing;
    private boolean unpackFailed;
    private List<Path> images=List.of();
    private String error="";
    private Button start, media;
    private Button memory, capacity, cores;
    private final InteractionHand usb;
    SetupScreen(VirtualPC machine) { this(machine,null); }
    SetupScreen(VirtualPC machine,InteractionHand usb) { super(machine); this.usb=usb; }

    private void scan() {
        Path keep=chosen();
        try {
            Workstation.installExample(vm);
            images=vm.images();
            error="";
            available=false;
            unpackFailed=false;
            preparing=vm.prepareRuntime();
            updateRuntime();
            hasDisk=Files.isRegularFile(vm.disk);
            if (!initialized) {
                index=hasDisk||images.isEmpty()?0:1;
                if (!hasDisk) {
                    int preferred=images.indexOf(vm.media.resolve("VoxelOS-0.3.img"));
                    if (preferred>=0) index=preferred+1;
                }
                var config=vm.home.resolve("settings.properties");
                if (Files.isRegularFile(config)) {
                    var p=new Properties();
                    try (var stream=Files.newInputStream(config)) { p.load(stream); }
                    ram=read(p,"ram",RAM.length,ram);
                    size=read(p,"size",DISK.length,size);
                    cpus=Math.max(1,read(p,"cpus",VirtualPC.MAX_CPUS+1,cpus));
                    whpx=VirtualPC.WINDOWS && Boolean.parseBoolean(p.getProperty("whpx"));
                    network=Boolean.parseBoolean(p.getProperty("network"));
                    int w=read(p,"width",4097,0), h=read(p,"height",4097,0);
                    if (VirtualPC.validResolution(w,h)) { resX=w; resY=h; }
                    uefi=Boolean.parseBoolean(p.getProperty("uefi"));
                    String saved=p.getProperty("boot","");
                    for (int i=0;i<images.size();i++) {
                        if (images.get(i).getFileName().toString().equals(saved)) index=i+1;
                    }
                }
                initialized=true;
            } else index=keep==null?0:images.indexOf(keep)+1;
        } catch (Exception e) { error=e.toString(); }
    }
    private void updateRuntime() {
        if (preparing==null || !preparing.isDone()) return;
        try { available=preparing.join()!=null; }
        catch (java.util.concurrent.CompletionException failed) {
            available=false; unpackFailed=true;
        }
        preparing=null;
        if (start!=null) start.active=available;
    }
    private static int read(Properties p,String key,int length,int fallback) {
        try { int v=Integer.parseInt(p.getProperty(key)); return v>=0 && v<length?v:fallback; }
        catch (NumberFormatException e) { return fallback; }
    }
    private Path chosen() { return index>0 && index<=images.size()?images.get(index-1):null; }
    private Component medium() {
        return chosen()==null?t("system"):Component.literal(chosen().getFileName().toString());
    }
    private void rotate(int step) {
        index=Math.floorMod(index+step,images.size()+1); media.setMessage(medium());
    }
    private void boot() {
        if (!Workstation.nearby(vm)) { onClose(); return; }
        try {
            Files.createDirectories(vm.home);
            Properties p=new Properties();
            p.setProperty("ram",Integer.toString(ram)); p.setProperty("size",Integer.toString(size));
            p.setProperty("uefi",Boolean.toString(uefi));
            p.setProperty("cpus",Integer.toString(cpus));
            p.setProperty("whpx",Boolean.toString(whpx));
            p.setProperty("network",Boolean.toString(network));
            p.setProperty("width",Integer.toString(resX));
            p.setProperty("height",Integer.toString(resY));
            VirtualPC.Boot mode=chosen()==null?VirtualPC.Boot.DISK:VirtualPC.type(chosen());
            if (mode==VirtualPC.Boot.FLOPPY || mode==VirtualPC.Boot.RAW)
                p.setProperty("boot",chosen().getFileName().toString());
            try (var out=Files.newOutputStream(vm.home.resolve("settings.properties"))) { p.store(out,"VoxelPC"); }
            var choice=new VirtualPC.Choice(chosen(),mode,RAM[ram],DISK[size],uefi,cpus,whpx,network,resX,resY);
            var link=Lan.local;
            VirtualPC.NetworkAdapter adapter=link!=null && vm.id.equals(link.pc())?args->new LanBridge(args,link):null;
            if (usb==null) vm.start(choice,0,null,adapter);
            else {
                var held=minecraft.player.getItemInHand(usb);
                UUID id=FlashDrive.id(held);
                if (!held.is(VoxelPC.USB.get()) || id==null) { error=t("usb.wait").getString(); return; }
                vm.start(choice,FlashDrive.bytes(held),(off,len,data)->FlashNetwork.exchange(id,off,len,data),adapter);
            }
            minecraft.setScreen(new DisplayScreen(vm));
        } catch (Exception e) { error=e.toString(); }
    }
    @Override public boolean mouseClicked(double mx,double my,int btn) {
        if (btn!=1) return super.mouseClicked(mx,my,btn);
        if (media.isMouseOver(mx,my)) { rotate(-1); return true; }
        if (memory.isMouseOver(mx,my)) ram=Math.floorMod(ram-1,RAM.length);
        else if (capacity.active && capacity.isMouseOver(mx,my)) size=Math.floorMod(size-1,DISK.length);
        else if (cores.isMouseOver(mx,my)) cpus=cpus==1?VirtualPC.MAX_CPUS:cpus-1;
        else return super.mouseClicked(mx,my,btn);
        rebuildWidgets();
        return true;
    }
    @Override protected void init() {
        super.init(); scan();
        button(x+12,y+48,21,19,Component.literal("<"),BLUE,()->rotate(-1));
        media=button(x+36,y+48,230,19,medium(),TEAL,()->rotate(1));
        button(x+269,y+48,21,19,Component.literal(">"),BLUE,()->rotate(1));
        button(x+12,y+70,98,17,t("images"),BLUE,()->openFolder(vm.media));
        button(x+113,y+70,59,17,t("reload"),BLUE,()->{ scan(); media.setMessage(medium()); });
        button(x+175,y+70,115,17,t("screen_size",resX,resY),TEAL,()->minecraft.setScreen(new ResolutionScreen(this)));
        button(x+12,y+107,87,19,Component.literal(uefi?"UEFI x64":"BIOS"),BLUE,()->{ uefi=!uefi; rebuildWidgets(); });
        memory=button(x+103,y+107,90,19,Component.literal(RAM[ram]+" MiB"),BLUE,()->{ ram=(ram+1)%RAM.length; rebuildWidgets(); });
        capacity=button(x+197,y+107,93,19,Component.literal(DISK[size]+" GiB"),BLUE,()->{ size=(size+1)%DISK.length; rebuildWidgets(); });
        capacity.active=!hasDisk;
        cores=button(x+12,y+130,61,19,Component.literal(cpus+" vCPU"),BLUE,()->{
            cpus=cpus%VirtualPC.MAX_CPUS+1; rebuildWidgets();
        });
        button(x+77,y+130,116,19,t(whpx?"whpx":"tcg"),whpx?TEAL:BLUE,()->{
            whpx=!whpx; rebuildWidgets();
        }).active=VirtualPC.WINDOWS;
        button(x+197,y+130,93,19,t(network?"net_on":"net_off"),network?TEAL:BLUE,()->{
            network=!network; rebuildWidgets();
        });
        button(x+12,y+181,72,20,t("exit"),BLUE,this::onClose);
        button(x+88,y+181,95,20,t("folder"),BLUE,()->openFolder(vm.home));
        start=button(x+187,y+181,103,20,t("start"),ORANGE,this::boot);
        start.active=available;
    }
    @Override public void tick() {
        updateRuntime();
        if (!Workstation.nearby(vm)) onClose();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        var link=Lan.local;
        panel(g,link!=null && link.pc().equals(vm.id)?Component.literal("LAN "+Lan.ip(link.ip())):t("setup"),MINT);
        text(g,t("source"),12,35,220,MINT);
        String count=(index+1)+" / "+(images.size()+1);
        label(g,count,290-font.width(count),35,MUTED);
        text(g,t("firmware"),12,95,87,MUTED);
        label(g,"RAM",103,95,MUTED);
        text(g,t("disk"),197,95,93,MUTED);
        g.fill(x+12,y+153,x+290,y+177,0xff101e25);
        String issue=!error.isBlank()?error:vm.error();
        if (preparing!=null) {
            text(g,t("preparing"),18,156,267,MINT);
            text(g,t("wait_local"),18,167,267,LIGHT);
        } else if (unpackFailed) {
            text(g,t("unpack_failed"),18,156,267,ORANGE);
            text(g,t("unpack_retry"),18,167,267,LIGHT);
        } else if (!issue.isBlank() || !available) {
            boolean retry=available && error.isBlank() && whpx && vm.accelerator().equals("WHPX");
            text(g,t(!available?"missing":retry?"retry_tcg":"failed"),18,156,267,ORANGE);
            text(g,available?Component.literal(issue):t("runtime"),18,167,267,LIGHT);
        } else {
            String hint=index==0?(hasDisk?"diskhint":"blank"):uefi?"efihint":"hint";
            text(g,t(hint),18,156,266,MINT);
            text(g,usb==null?t(network?"net_hint":"formats"):t("usb.ready",FlashDrive.size(minecraft.player.getItemInHand(usb))),18,167,266,MUTED);
        }
        super.render(g,mx,my,pt);
    }
}
