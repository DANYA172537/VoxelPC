package ua.voxelpc.client;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Local Windows runtime. Only called from a client opening a PC or starting a VM. */
final class PackagedRuntime {
    private static final String BASE = "/voxelpc/runtime/";
    private static final String EXE = "qemu-system-x86_64.exe";
    private static final Map<Path, CompletableFuture<Path>> pending = new HashMap<>();
    private record Entry(String name, long size, String sha) {}

    static boolean supported() {
        String arch = System.getProperty("os.arch","").toLowerCase(Locale.ROOT);
        return File.separatorChar == '\\' && (arch.equals("amd64") || arch.equals("x86_64"));
    }

    static synchronized CompletableFuture<Path> prepare(Path root) {
        if (!supported()) return CompletableFuture.completedFuture(null);
        var existing = pending.get(root);
        if (existing != null && !existing.isCompletedExceptionally()) {
            Path exe = existing.getNow(null);
            if (exe == null || (Files.isRegularFile(exe, NOFOLLOW_LINKS)
                    && Files.isRegularFile(exe.resolveSibling("qemu-img.exe"), NOFOLLOW_LINKS))) return existing;
        }
        var future = new CompletableFuture<Path>();
        pending.put(root, future);
        Thread worker = new Thread(() -> {
            try { future.complete(install(root)); }
            catch (Exception ex) {
                System.getLogger("VoxelPC").log(System.Logger.Level.WARNING, "Could not prepare bundled QEMU", ex);
                future.completeExceptionally(ex);
            }
        }, "VoxelPC / prepare QEMU");
        worker.setDaemon(true);
        worker.start();
        return future;
    }

    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static InputStream resource(String name) throws IOException {
        InputStream stream = PackagedRuntime.class.getResourceAsStream(BASE+name);
        if (stream == null) throw new IOException("Missing JAR resource: "+name);
        return stream;
    }
    private static String hex(byte[] bytes) { return HexFormat.of().formatHex(bytes); }

    private static List<Entry> readIndex(byte[] data) throws IOException {
        var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        var files = new ArrayList<Entry>();
        long sum=0;
        for (String line : new String(data,StandardCharsets.US_ASCII).lines().toList()) {
            String[] pieces=line.split(" ",3);
            if (pieces.length!=3 || !pieces[0].matches("[0-9a-f]{64}") || !pieces[1].matches("[0-9]{1,9}"))
                throw new IOException("Invalid runtime manifest");
            String name=pieces[2];
            long size=Long.parseLong(pieces[1]);
            if (!name.matches("(?:share/(?:keymaps/)?)?[A-Za-z0-9_+.-]+") || name.contains("..")
                    || name.endsWith(".") || !names.add(name) || names.size()>512 || (sum+=size)>350_000_000L)
                throw new IOException("Invalid runtime member "+name);
            files.add(new Entry(name,size,pieces[0]));
        }
        if(!names.containsAll(List.of(EXE,"qemu-img.exe","share/bios-256k.bin","share/vgabios-stdvga.bin")))
            throw new IOException("Incomplete QEMU bundle");
        return files;
    }

    // Verify both cached and freshly unpacked files. The manifest comes only from this JAR.
    private static boolean verify(InputStream src, OutputStream out, Entry file, byte[] buffer) throws IOException {
        MessageDigest md=digest();
        long count=0;
        for(int n; (n=src.read(buffer))!=-1;) {
            if ((count+=n)>file.size) return false;
            md.update(buffer,0,n);
            out.write(buffer,0,n);
        }
        return count==file.size && hex(md.digest()).equals(file.sha);
    }

    private static boolean intact(Path dir, List<Entry> files, byte[] buf) throws IOException {
        if (!Files.isDirectory(dir,NOFOLLOW_LINKS)) return false;
        try (var walk=Files.walk(dir)) {
            var paths=walk.limit(files.size()+4L).toList();
            if (paths.size()!=files.size()+3 || paths.stream().anyMatch(Files::isSymbolicLink)) return false;
        }
        for (Entry f:files) {
            Path p=dir.resolve(f.name);
            if (!Files.isRegularFile(p,NOFOLLOW_LINKS) || Files.size(p)!=f.size) return false;
            try (InputStream in=Files.newInputStream(p,NOFOLLOW_LINKS)) {
                if (!verify(in,OutputStream.nullOutputStream(),f,buf)) return false;
            }
        }
        return true;
    }

    private static Path install(Path root) throws IOException {
        byte[] index;
        try (InputStream in = resource("win64.index")) { index=in.readNBytes(100_001); }
        if (index.length>100_000) throw new IOException("Oversized runtime manifest");
        var files=readIndex(index);
        String version="qemu-11.2.0-"+hex(digest().digest(index)).substring(0,16);
        Files.createDirectories(root);
        Path dir=root.resolve("runtime");
        Files.createDirectories(dir);
        if (!Files.isDirectory(dir,NOFOLLOW_LINKS)) throw new IOException("Invalid runtime directory");
        byte[] buf=new byte[131072];
        Path dest=dir.resolve(version);
        // Never overwrite an old, incomplete or user-modified directory.
        for (int i=1; Files.exists(dest,NOFOLLOW_LINKS); ++i) {
            if (intact(dest,files,buf)) return dest.resolve(EXE);
            if (i>32) throw new IOException("Too many damaged runtime copies");
            dest=dir.resolve(version+"-"+i);
        }
        Path staging=Files.createTempDirectory(dir,"unpack-");
        try {
            for (Entry f:files) {
                Path p=staging.resolve(f.name).normalize();
                if (!p.startsWith(staging)) throw new IOException("Invalid runtime path");
                Files.createDirectories(p.getParent());
                try (InputStream in=resource("win64/"+f.name);
                     OutputStream out=Files.newOutputStream(p,StandardOpenOption.CREATE_NEW)) {
                    if (!verify(in,out,f,buf)) throw new IOException("Corrupt QEMU file: "+f.name);
                }
            }
            try { Files.move(staging,dest); }
            catch (FileAlreadyExistsException race) {
                if (!intact(dest,files,buf)) throw race;
            }
            return dest.resolve(EXE);
        } finally {
            if (Files.isDirectory(staging,NOFOLLOW_LINKS)) {
                try (var walk=Files.walk(staging)) {
                    for (var p:walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
                } catch (IOException ignored) { /* A locked staging file is never used. */ }
            }
        }
    }
}
