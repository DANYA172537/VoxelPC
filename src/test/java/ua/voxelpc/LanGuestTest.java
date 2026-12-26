package ua.voxelpc;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.*;

/** Standalone QEMU test: two disposable Tiny Core Linux guests, no disks, no external network. */
public class LanGuestTest {
    private static final AtomicInteger leases=new AtomicInteger(), replies=new AtomicInteger();
    private static final Socket[] sockets=new Socket[2];
    private static void forward(int index) {
        try {
            var input=new DataInputStream(sockets[index].getInputStream());
            while(true) {
                int len=input.readInt();
                if(len<14 || len>65536) return;
                byte[] f=input.readNBytes(len);
                int target=1-index;
                var b=ByteBuffer.wrap(f);
                if(len>=42) System.out.println("Frame "+index+" type "+b.getShort(12)+" protocol "+f[23]+" dst "+b.getShort(36));
                if(len>=42 && b.getShort(12)==0x800 && f[23]==17 && b.getShort(36)==67) {
                    f=Dhcp.answer(f,0xc0a82a0a+index);
                    if(f==null) continue;
                    target=index;
                    System.out.println("Guest "+index+" DHCP "+f[284]);
                    if(f[284]==5) leases.getAndUpdate(mask->mask|(1<<index));
                } else if(len>=42 && b.getShort(12)==0x800 && f[23]==1 && f[34]==0) replies.incrementAndGet();
                synchronized(sockets[target]) {
                    var out=new DataOutputStream(sockets[target].getOutputStream());
                    out.writeInt(f.length); out.write(f);
                }
            }
        } catch(IOException ignored) {}
    }
    private static void key(Process p,String name) throws Exception {
        p.getOutputStream().write(("sendkey "+name+" 40\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        p.getOutputStream().flush();
    }
    public static void main(String[] args) throws Exception {
        var guests=new Process[2];
        boolean voxel=args[1].endsWith(".img");
        try(var server=new ServerSocket(0,2,InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(10000);
            for(int i=0;i<2;i++) {
                guests[i]=new ProcessBuilder(args[0],"-m",voxel?"128":"512","-smp","2","-cpu","max","-boot",voxel?"a":"d",
                    voxel?"-drive":"-cdrom",voxel?"if=floppy,format=raw,readonly=on,file="+args[1]:args[1],
                    "-display","none","-monitor","stdio","-nic","none","-netdev",
                    "stream,id=lan,server=off,addr.type=inet,addr.host=127.0.0.1,addr.port="+server.getLocalPort(),
                    "-device","e1000,netdev=lan,mac=02:56:50:00:2a:0"+(i==0?"a":"b")+",romfile=")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                sockets[i]=server.accept();
            }
            for(int i=0;i<2;i++) { int j=i; new Thread(()->forward(j)).start(); }
            Thread.sleep(voxel?3000:7000);
            for(var p:guests) key(p,voxel?"f3":"ret");
            for(int i=0;i<(voxel?10:300) && leases.get()!=3;i++) Thread.sleep(1000);
            if(leases.get()!=3) {
                for(int i=0;i<2;i++) {
                    var out=guests[i].getOutputStream();
                    out.write(("screendump build/lan"+i+".png -f png\n").getBytes());
                    out.flush();
                }
                Thread.sleep(1000);
                throw new AssertionError("Missing DHCP leases");
            }
            Thread.sleep(voxel?500:15000);
            for(char c:(voxel?"\n":"ping -c 3 192.168.42.11\n").toCharArray()) {
                key(guests[0],switch(c){case ' '->"spc";case '.'->"dot";case '-'->"minus";case '\n'->"ret";default->String.valueOf(c);});
                Thread.sleep(140);
            }
            Thread.sleep(voxel?1200:6500);
            if(voxel) {
                var out=guests[0].getOutputStream();
                out.write("screendump build/voxel-ping.png -f png\n".getBytes());
                out.flush();
                Thread.sleep(500);
            }
            if(replies.get()==0) throw new AssertionError("No ICMP replies");
            System.out.println("PASS two QEMU guests: "+replies+" echo replies");
        } finally {
            for(var s:sockets) if(s!=null) s.close();
            for(var p:guests) if(p!=null) p.destroyForcibly();
        }
    }
}
