package ua.voxelpc.client;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;
import javax.imageio.ImageIO;

/** Opt-in Windows integration test. Run with the built release JAR and a scratch directory. */
public final class DesktopTest {
    final VirtualPC vm;
    final Path game, data, image;
    DesktopTest(Path root) throws Exception {
        Files.createDirectories(root);
        game=Files.createTempDirectory(root.toRealPath(),"Чистий ПК ");
        vm=new VirtualPC(game,UUID.randomUUID());
        data=vm.home.resolve("voxelos-data.raw");
        Files.createDirectories(vm.media);
        image=vm.media.resolve(VirtualPC.VOXELOS);
        try(var in=DesktopTest.class.getResourceAsStream("/voxelpc/voxelos.img")) {
            Files.copy(in,image);
        }
        System.out.println(game);
        Path exe=vm.prepareRuntime().get(3,TimeUnit.MINUTES);
        check(exe!=null && exe.startsWith(game.resolve("voxelpc/runtime")),"Bundled QEMU");
    }
    static void check(boolean ok,String why) { if(!ok) throw new AssertionError(why); }
    Rfb.Frame waitFor(Predicate<Rfb.Frame> yes,String what) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(65);
        while(vm.active() && System.nanoTime()<end) {
            var r=vm.display();
            var f=r==null?null:r.frame();
            if(f!=null && f.width()==640 && f.height()==480 && yes.test(f)) return f;
            Thread.sleep(60);
        }
        throw new AssertionError(what+" "+vm.state()+" "+vm.error());
    }
    void snap(String name) throws Exception {
        var f=vm.display().frame();
        var rgb=new BufferedImage(640,480,BufferedImage.TYPE_INT_RGB);
        rgb.setRGB(0,0,640,480,f.pixels(),0,640);
        ImageIO.write(rgb,"png",game.resolve(name+".png").toFile());
    }
    void key(int sym) throws Exception {
        vm.display().key(sym,true);
        Thread.sleep(80);
        vm.display().key(sym,false);
        Thread.sleep(110);
    }
    void boot() throws Exception {
        vm.start(new VirtualPC.Choice(image,VirtualPC.Boot.FLOPPY,128,1,false,1,false,false,640,480));
        waitFor(f->(f.pixel(440*640)&0xffffff)==0xe0edfc,"VoxelOS taskbar");
        Thread.sleep(1200);
        check(Files.size(data)==1048576,"No personal disk");
        System.out.println("PASS VoxelOS 0.4 BIOS desktop and 1 MiB storage");
    }
    void stop() throws Exception {
        vm.awaitExit();
        for(int i=0;i<150 && vm.active();i++) Thread.sleep(100);
        check(vm.state()==VirtualPC.State.OFF,"Guest failed to stop");
    }
    private static int[] noteArea(Rfb.Frame f) {
        // Ignore both caret positions (after the text while editing, before it on reopen).
        int[] dst=new int[50*14];
        for(int y=0;y<14;y++) for(int x=0;x<50;x++) dst[y*50+x]=f.pixel((y+130)*640+143+x);
        return dst;
    }
    void test() throws Exception {
        boot();
        snap("desktop");
        try { vm.backups.create().get(); throw new AssertionError("Live backup"); }
        catch(ExecutionException ok) { check(ok.getCause() instanceof java.io.IOException,"Busy guard"); }
        key(0xffc1); // F4
        Thread.sleep(1100);
        int[] blank=noteArea(vm.display().frame());
        for(char ch:"voxelpc".toCharArray()) key(ch);
        Thread.sleep(4000);
        snap("notes");
        int[] edited=noteArea(vm.display().frame());
        check(!Arrays.equals(blank,edited),"Text did not appear");
        byte[] content=Files.readAllBytes(data);
        check(new String(content,java.nio.charset.StandardCharsets.ISO_8859_1).contains("voxelpc"),"Note did not autosave");
        check(content[512]==0x56 || content[65*512]==0x56,"No committed note");
        key(0xffc3); // F6
        Thread.sleep(1100);
        var r=vm.display();
        r.pointer(210,220,0); Thread.sleep(350);
        r.pointer(210,220,1); Thread.sleep(300);
        r.pointer(290,180,1); Thread.sleep(300);
        r.pointer(370,285,1); Thread.sleep(300);
        r.pointer(460,200,1); Thread.sleep(300);
        r.pointer(460,200,0); Thread.sleep(4500);
        snap("paint");
        stop();
        vm.backups.create().get();
        var backup=vm.backups.list().get(0);
        // Simulate a disk change only in the scratch machine and verify recovery.
        byte[] orig=Files.readAllBytes(data);
        byte[] changed=orig.clone(); Arrays.fill(changed,512,changed.length,(byte)0);
        Files.write(data,changed);
        vm.backups.restore(backup).get();
        check(Arrays.equals(orig,Files.readAllBytes(data)),"Disk mismatch");
        boot();
        key(0xffc1);
        waitFor(f->Arrays.equals(edited,noteArea(f)),"Notes after reboot");
        Thread.sleep(900);
        snap("notes-reboot");
        key(0xffc3);
        waitFor(f->(f.pixel(180*640+290)&0xffffff)==0x2560d9,"Ink after reboot");
        Thread.sleep(900);
        snap("paint-reboot");
        stop();
        System.out.println("PASS keyboard and pointer, notes, paint, autosave, backup and restore, cold boot from the same tower");
    }
    public static void main(String[] args) throws Exception {
        DesktopTest check=new DesktopTest(Path.of(args[0]).toAbsolutePath());
        try { check.test(); } finally { check.vm.awaitExit(); }
    }
}
