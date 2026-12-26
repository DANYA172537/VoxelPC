package ua.voxelpc.client;

import java.nio.file.*;
import java.util.UUID;

public final class PointerTest {
    public static void main(String[] args) throws Exception {
        var vm=new VirtualPC(Files.createTempDirectory("pointer"),UUID.randomUUID());
        Files.createDirectories(vm.media);
        var image=Files.copy(Path.of("src/main/resources/voxelpc/voxelos.img"),vm.media.resolve("VoxelOS-0.3.img"));
        try {
            vm.start(new VirtualPC.Choice(image,VirtualPC.Boot.FLOPPY,128,1,false,1,args.length>0,false));
            for(int i=0;i<200 && vm.active();i++) {
                var r=vm.display();
                var f=r==null?null:r.frame();
                if(f!=null && f.width()==640 && f.height()==480 && (f.pixel(440*640)&0xffffff)==0xe0edfc)break;
                Thread.sleep(100);
            }
            var r=vm.display();
            if(r==null) throw new AssertionError(vm.error());
            for(int[] xy:new int[][]{{245,454},{411,296},{52,48},{610,418},{40,26}}){
                int x=xy[0],y=xy[1];
                r.pointer(x,y,0);
                Thread.sleep(700);
                var f=r.frame();
                if((f.pixel(y*640+x)&0xffffff)!=0 || (f.pixel((y+6)*640+x+1)&0xffffff)!=0xffffff)
                    throw new AssertionError("Cursor missing at "+x+","+y+"; center="+Integer.toHexString(f.pixel(240*640+320)));
                System.out.println("PASS cursor "+x+","+y);
                if(x==245 || x==411) {
                    r.pointer(x,y,1); Thread.sleep(120); r.pointer(x,y,0); Thread.sleep(450);
                    int color=x==245?0xf4f8ff:0xf8fbff;
                    if((r.frame().pixel(260*640+290)&0xffffff)!=color)
                        throw new AssertionError("Click missed at "+x+","+y);
                    System.out.println("PASS click "+x+","+y);
                }
            }
        } finally { vm.awaitExit(); }
    }
}
