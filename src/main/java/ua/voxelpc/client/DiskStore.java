package ua.voxelpc.client;

import java.io.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.*;

/** Offline copies only. One lease for QEMU and disk operations, including other game clients. */
final class DiskStore {
    private static final String SYSTEM="system.qcow2", DATA="voxelos-data.raw", INDEX="files.properties";
    private static final List<String> PARTS=List.of(SYSTEM,DATA,"uefi-vars.fd");
    private static final byte[] MAGIC="VOXELDATA04".getBytes(StandardCharsets.US_ASCII);
    private final VirtualPC vm;
    private final Path home, copies, pending;
    private final AtomicBoolean running=new AtomicBoolean();
    private volatile long total, done;
    private volatile String status="";
    record Entry(String id, long time, long bytes, boolean auto) {}

    DiskStore(VirtualPC vm) {
        this.vm=vm;
        home=vm.home;
        copies=home.resolve("backups");
        pending=home.resolve(".restore-incomplete");
    }

    Closeable lock() throws IOException {
        Files.createDirectories(home);
        if(!Files.isDirectory(home,NOFOLLOW_LINKS)) throw new IOException("Invalid machine folder");
        FileChannel ch=FileChannel.open(home.resolve("machine.lock"),CREATE,WRITE,NOFOLLOW_LINKS);
        try {
            if(ch.tryLock()!=null) return ch;
        } catch(OverlappingFileLockException ignored) {
        } catch(IOException e) { ch.close(); throw e; }
        ch.close();
        throw new IOException("PC is in use");
    }

    boolean isBundledOS(Path file) throws IOException {
        if(Files.size(file)>2949120) return false;
        try(var src=DiskStore.class.getResourceAsStream("/voxelpc/voxelos.img");
            var local=Files.newInputStream(file,NOFOLLOW_LINKS)) {
            return src!=null && Arrays.equals(src.readAllBytes(),local.readNBytes(2949121));
        }
    }

    Path personalDisk() throws IOException {
        Path file=home.resolve(DATA);
        if(Files.notExists(file,NOFOLLOW_LINKS)) {
            Path tmp=Files.createTempFile(home,"data-",".tmp");
            try {
                byte[] data=new byte[1024*1024];
                System.arraycopy(MAGIC,0,data,0,MAGIC.length);
                Files.write(tmp,data);
                Files.move(tmp,file);
            } finally { Files.deleteIfExists(tmp); }
        }
        if(!Files.isRegularFile(file,NOFOLLOW_LINKS) || Files.size(file)!=1024*1024)
            throw new IOException("Invalid VoxelOS data disk");
        try(var in=Files.newInputStream(file,NOFOLLOW_LINKS)) {
            if(!Arrays.equals(MAGIC,in.readNBytes(MAGIC.length)))
                throw new IOException("Unknown VoxelOS data disk");
        }
        return file;
    }

    boolean interrupted() { return Files.exists(pending,NOFOLLOW_LINKS); }
    boolean busy() { return running.get(); }
    String status() { return status; }
    int progress() { return (int)Math.min(100,100.0*done/Math.max(1,total)); }

    private static void directory(Path path) throws IOException {
        if(!Files.isDirectory(path,NOFOLLOW_LINKS)) throw new IOException("Invalid backup folder");
    }
    private static long bytes(Path dir) throws IOException {
        long size=0;
        for(String part: PARTS) {
            Path file=dir.resolve(part);
            if(Files.notExists(file,NOFOLLOW_LINKS)) continue;
            if(!Files.isRegularFile(file,NOFOLLOW_LINKS)) throw new IOException("Invalid "+part);
            size=Math.addExact(size,Files.size(file));
        }
        return size;
    }
    long size() throws IOException { return bytes(home); }

    List<Entry> list() throws IOException {
        if(Files.notExists(copies,NOFOLLOW_LINKS)) return List.of();
        directory(copies);
        var entries=new ArrayList<Entry>();
        try(var stream=Files.newDirectoryStream(copies)) {
            for(Path dir:stream) {
                String id=dir.getFileName().toString();
                if(!id.matches("[0-9]{13}-[ma]-[0-9a-f]{8}") || !Files.isDirectory(dir,NOFOLLOW_LINKS)
                    || !Files.isRegularFile(dir.resolve(INDEX),NOFOLLOW_LINKS)) continue;
                entries.add(new Entry(id,Long.parseLong(id.substring(0,13)),bytes(dir),id.charAt(14)=='a'));
            }
        }
        entries.sort(Comparator.comparingLong(Entry::time).reversed());
        return entries;
    }

    CompletableFuture<Void> create() { return run(null); }
    CompletableFuture<Void> restore(Entry entry) { return run(Objects.requireNonNull(entry)); }

    private CompletableFuture<Void> run(Entry selected) {
        synchronized(vm) {
            if(vm.active() || !running.compareAndSet(false,true))
                return CompletableFuture.failedFuture(new IOException("PC is in use"));
        }
        status="working";
        total=done=0;
        return CompletableFuture.runAsync(()->{
            try(var ignored=lock()) {
                Files.createDirectories(copies);
                directory(copies);
                if(selected==null) {
                    if(interrupted()) throw new IOException("Finish restore first");
                    total=size();
                    ensureSpace();
                    save(false);
                } else {
                    if(!list().contains(selected)) throw new IOException("Backup changed");
                    total=Math.addExact(size(),selected.bytes);
                    ensureSpace();
                    apply(copies.resolve(selected.id));
                }
                status=selected==null?"saved":"restored";
            } catch(IOException|RuntimeException e) {
                status="failed";
                throw new java.util.concurrent.CompletionException(e);
            } finally { running.set(false); }
        });
    }

    private void ensureSpace() throws IOException {
        if(Files.getFileStore(home).getUsableSpace()-total < 8L*1024*1024)
            throw new IOException("Not enough free space");
    }

    private String copy(Path source,Path dest) throws IOException {
        MessageDigest sha;
        try { sha=MessageDigest.getInstance("SHA-256"); }
        catch(NoSuchAlgorithmException e) { throw new AssertionError(e); }
        long size=Files.size(source);
        try(var in=Files.newInputStream(source,NOFOLLOW_LINKS);
            var out=Files.newOutputStream(dest,CREATE_NEW,WRITE)) {
            byte[] buf=new byte[256*1024];
            for(int n;(n=in.read(buf))!=-1;) {
                out.write(buf,0,n);
                sha.update(buf,0,n);
                done+=n;
            }
        }
        if(Files.size(dest)!=size) throw new IOException("Disk changed during copy");
        return HexFormat.of().formatHex(sha.digest());
    }

    private void save(boolean auto) throws IOException {
        if(!Files.isRegularFile(vm.disk,NOFOLLOW_LINKS)) throw new IOException("No system disk");
        Path tmp=Files.createTempDirectory(copies,"copy-");
        try {
            var index=new Properties();
            for(String part:PARTS) {
                Path source=home.resolve(part);
                if(Files.notExists(source,NOFOLLOW_LINKS)) continue;
                index.setProperty(part,copy(source,tmp.resolve(part)));
            }
            try(var out=Files.newOutputStream(tmp.resolve(INDEX),CREATE_NEW)) {
                index.store(out,"VoxelPC offline backup / SHA-256");
            }
            String id=System.currentTimeMillis()+(auto?"-a-":"-m-")+UUID.randomUUID().toString().substring(0,8);
            Files.move(tmp,copies.resolve(id),StandardCopyOption.ATOMIC_MOVE);
        } finally { cleanup(tmp); }
    }

    private void apply(Path source) throws IOException {
        var index=new Properties();
        try(var in=Files.newInputStream(source.resolve(INDEX),NOFOLLOW_LINKS)) { index.load(in); }
        if(!index.containsKey(SYSTEM)) throw new IOException("Incomplete backup");
        Path stage=Files.createTempDirectory(home,"restore-");
        try {
            // Validate all incoming bytes before touching live files.
            for(String part:PARTS) {
                Path file=source.resolve(part);
                if(!index.containsKey(part) && Files.notExists(file,NOFOLLOW_LINKS)) continue;
                if(!Files.isRegularFile(file,NOFOLLOW_LINKS)
                    || !copy(file,stage.resolve(part)).equals(index.getProperty(part)))
                    throw new IOException("Damaged backup: "+part);
            }
            boolean retry=interrupted();
            if(Files.exists(vm.disk,NOFOLLOW_LINKS)) save(true);
            if(!retry) Files.writeString(pending,source.getFileName().toString(),CREATE_NEW);
            // The marker blocks boot if an OS-level failure interrupts this sequence.
            // Optional volumes absent from an older backup remain as they are.
            for(String part:PARTS) if(index.containsKey(part))
                Files.move(stage.resolve(part),home.resolve(part),
                    StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            Files.delete(pending);
        } finally { cleanup(stage); }
    }

    private static void cleanup(Path dir) throws IOException {
        if(!Files.isDirectory(dir,NOFOLLOW_LINKS)) return;
        for(String name:PARTS) Files.deleteIfExists(dir.resolve(name));
        Files.deleteIfExists(dir.resolve(INDEX));
        Files.deleteIfExists(dir);
    }
}
