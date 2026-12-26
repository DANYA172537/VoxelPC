package ua.voxelpc.client;

import java.nio.file.*;
import java.util.*;

public class UsbTest {
    public static void main(String[] args) throws Exception {
        var vm=new VirtualPC(Files.createTempDirectory("usb-qemu"),UUID.randomUUID());
        var reads=new java.util.concurrent.atomic.AtomicInteger();
        try {
            vm.start(new VirtualPC.Choice(null,VirtualPC.Boot.DISK,256,1,false),64L<<30,(off,n,data)->{
                reads.incrementAndGet();
                return new byte[n];
            });
            for (int i=0;i<200 && vm.active() && reads.get()==0;i++) Thread.sleep(100);
            if (reads.get()==0) throw new AssertionError(vm.error()+Files.readString(vm.log));
            System.out.println("PASS QEMU USB BIOS reads: "+reads);
        } finally { vm.awaitExit(); }
    }
}
