package ua.voxelpc.client;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;

public final class DiskStoreTest {
    private static void check(boolean b) { if(!b) throw new AssertionError(); }
    private static void failure(CompletableFuture<Void> job) throws Exception {
        try { job.get(10,TimeUnit.SECONDS); throw new AssertionError("Expected failure"); }
        catch(ExecutionException e) { if(!(e.getCause() instanceof IOException)) throw e; }
    }
    public static void main(String[] args) throws Exception {
        Path tmp=Files.createTempDirectory("VoxelPC-DiskTest-");
        try {
            VirtualPC vm=new VirtualPC(tmp,UUID.randomUUID());
            DiskStore store=vm.backups;
            check(store.list().isEmpty());
            Files.createDirectories(vm.home);
            Files.writeString(vm.disk,"System one");
            Path data=store.personalDisk();
            check(Files.size(data)==1048576);
            Files.createDirectories(vm.media);
            Path image=vm.media.resolve(VirtualPC.VOXELOS);
            try(var in=DiskStore.class.getResourceAsStream("/voxelpc/voxelos.img")) { Files.copy(in,image); }
            check(store.isBundledOS(image));
            Files.writeString(image,"not the original");
            check(!store.isBundledOS(image));
            try(var lease=store.lock()) { failure(store.create()); }
            store.create().get();
            var first=store.list().get(0);
            Files.writeString(vm.disk,"System two");
            try(var f=new RandomAccessFile(data.toFile(),"rw")) { f.seek(2048); f.write(77); }
            store.restore(first).get();
            check(Files.readString(vm.disk).equals("System one"));
            check(Files.readAllBytes(data)[2048]==0);
            var auto=store.list().stream().filter(DiskStore.Entry::auto).findFirst().orElseThrow();
            store.restore(auto).get();
            check(Files.readString(vm.disk).equals("System two"));
            check(Files.readAllBytes(data)[2048]==77);
            Path saved=vm.home.resolve("backups").resolve(first.id()).resolve("system.qcow2");
            Files.writeString(saved,"Corruption");
            failure(store.restore(first));
            check(Files.readString(vm.disk).equals("System two"));
            check(!store.interrupted());
            Files.createFile(vm.home.resolve(".restore-incomplete"));
            failure(store.create());
            store.restore(auto).get();
            check(!store.interrupted());
            Files.writeString(data,"invalid");
            try { store.personalDisk(); throw new AssertionError("Invalid disk"); }
            catch(IOException ok) { check(Files.readString(data).equals("invalid")); }
            System.out.println("PASS private storage, media identity, exclusive lease, backup, rollback, corruption and interruption recovery");
        } finally {
            try(var files=Files.walk(tmp)) {
                for(var f:files.sorted(Comparator.reverseOrder()).toList()) Files.delete(f);
            }
        }
    }
}
