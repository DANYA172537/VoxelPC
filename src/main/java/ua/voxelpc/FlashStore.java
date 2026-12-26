package ua.voxelpc;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Single worker only. Charge one MiB per touched segment, even for partial writes. */
final class FlashStore {
    private static final int SEGMENT=1<<20;
    private Path root;
    private long allocated;

    byte[] transfer(Path folder, UUID id, long capacity, long offset, int length, byte[] data) throws IOException {
        if (offset<0 || length<=0 || length>131072 || offset>capacity-length ||
                (data.length!=0 && data.length!=length)) throw new IOException("Invalid USB range");
        if (!folder.equals(root)) {
            Files.createDirectories(folder);
            try (var files=Files.walk(folder,2)) {
                allocated=files.filter(p->p.toString().endsWith(".blk")).count();
            }
            root=folder;
        }
        boolean write=data.length!=0;
        byte[] buffer=write?data:new byte[length];
        Path dir=root.resolve(id.toString());
        if (write) {
            // Check the whole request before modifying either side of a segment boundary.
            int missing=0;
            for (long i=offset/SEGMENT;i<=(offset+length-1)/SEGMENT;i++)
                if (Files.notExists(dir.resolve(i+".blk"))) missing++;
            if (missing>0 && (allocated+missing>Long.getLong("voxelpc.usbQuotaMiB",65536L) ||
                    Files.getFileStore(root).getUsableSpace()<(2L<<30)+(long)missing*SEGMENT))
                throw new IOException("USB quota");
        }
        for (int done=0;done<length;) {
            long at=offset+done;
            int pos=(int)(at%SEGMENT), count=Math.min(length-done,SEGMENT-pos);
            Path file=dir.resolve((at/SEGMENT)+".blk");
            if (write || Files.exists(file)) {
                if (write && !Files.exists(file)) {
                    Files.createDirectories(dir);
                    Files.createFile(file);
                    allocated++;
                }
                try (RandomAccessFile io=new RandomAccessFile(file.toFile(),write?"rwd":"r")) {
                    io.seek(pos);
                    if (write) io.write(buffer,done,count);
                    else if (io.length()>pos) io.readFully(buffer,done,(int)Math.min(count,io.length()-pos));
                }
            }
            done+=count;
        }
        return write?new byte[0]:buffer;
    }
}
