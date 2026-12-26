package ua.voxelpc;

import java.nio.file.*;
import java.util.*;
import java.io.IOException;

public class FlashStoreTest {
    public static void main(String[] args) throws Exception {
        Path path=Files.createTempDirectory("usb-check");
        UUID id=UUID.randomUUID();
        var store=new FlashStore();
        byte[] data=new byte[8192],empty=new byte[0];
        new Random(12).nextBytes(data);
        long size=64L<<30,at=size-(1<<20)-512;
        System.setProperty("voxelpc.usbQuotaMiB","2");
        try {
            System.setProperty("voxelpc.usbQuotaMiB","1");
            try { store.transfer(path,id,size,at,data.length,data); throw new AssertionError("Quota ignored"); }
            catch (IOException expected) {}
            if (Files.exists(path.resolve(id.toString()))) throw new AssertionError("Partial write");
            System.setProperty("voxelpc.usbQuotaMiB","2");
            store.transfer(path,id,size,at,data.length,data);
            store=new FlashStore();
            if (!Arrays.equals(data,store.transfer(path,id,size,at,data.length,empty))) throw new AssertionError();
            if (!Arrays.equals(new byte[512],store.transfer(path,UUID.randomUUID(),size,at,512,empty))) throw new AssertionError();
            for (long offset:new long[]{-1,0,size,Long.MAX_VALUE}) {
                try { store.transfer(path,id,size,offset,data.length,data); throw new AssertionError(); }
                catch (IOException expected) {}
            }
            System.out.println("PASS USB cross-segment write, reopen, isolation, quota, bounds");
        } finally {
            try (var files=Files.walk(path)) {
                for (Path p:files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
