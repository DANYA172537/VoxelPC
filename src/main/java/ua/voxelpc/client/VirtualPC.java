package ua.voxelpc.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** A single user-started QEMU process. No command line or image ever comes from the server. */
public final class VirtualPC {
    static final String VOXELOS = "VoxelOS-0.4.img";
    public enum Boot { DISK, ISO, FLOPPY, RAW }
    static final int MAX_CPUS = 8;
    static final boolean WINDOWS = File.separatorChar == '\\';
    static boolean validResolution(int w,int h) {
        return w>=320 && h>=200 && w<=4096 && h<=4096 && w*h<=2560*1600;
    }
    public record Choice(Path source, Boot boot, int ram, int size, boolean efi, int cpus, boolean whpx, boolean network, int width, int height) {
        public Choice(Path source, Boot boot, int ram, int size, boolean efi, int cpus, boolean whpx, boolean network) {
            this(source,boot,ram,size,efi,cpus,whpx,network,1280,720);
        }
        public Choice(Path source, Boot boot, int ram, int size, boolean efi) {
            this(source,boot,ram,size,efi,2,false,false);
        }
        String nic() { return network ? "user,model=e1000" : "none"; }
        List<String> cpuArgs() {
            return List.of("-machine",whpx?"pc,accel=whpx":"pc,accel=tcg",
                    "-cpu",whpx?"host":"max","-smp",String.valueOf(cpus));
        }
    }
    public enum State { OFF, STARTING, RUNNING, STOPPING, ERROR }
    private final Path root;
    public final UUID id;
    public final Path home, media, disk, log;
    private volatile State state = State.OFF;
    private volatile String error = "";
    private volatile String accelerator = "TCG";
    private volatile Process process;
    private volatile Rfb remote;
    private volatile Path embedded;
    private volatile boolean stop;
    private final Object monitorLock = new Object();
    final DiskStore backups;
    boolean maintaining() { return backups.busy(); }

    public VirtualPC(Path game, UUID id) {
        this.id = id;
        root = game.toAbsolutePath().normalize().resolve("voxelpc");
        media = root.resolve("images");
        home = root.resolve("machines").resolve(id.toString());
        disk = home.resolve("system.qcow2");
        log = home.resolve("qemu.log");
        backups = new DiskStore(this);
    }

    public State state() { return state; }
    public boolean active() { return state == State.RUNNING || state == State.STARTING || state == State.STOPPING; }
    public String error() { return error; }
    public String accelerator() { return accelerator; }
    public Rfb display() { return remote; }

    public static Boot type(Path file) throws IOException {
        String s = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (s.endsWith(".iso")) return Boot.ISO;
        if (s.endsWith(".ima") || s.endsWith(".flp")) return Boot.FLOPPY;
        if (s.endsWith(".raw")) return Boot.RAW;
        if (s.endsWith(".img") || s.endsWith(".bin"))
            return Files.size(file) <= 2_949_120 ? Boot.FLOPPY : Boot.RAW;
        return null;
    }

    public List<Path> images() throws IOException {
        Files.createDirectories(media);
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(media)) {
            for (Path file : stream)
                if (Files.isRegularFile(file, NOFOLLOW_LINKS) && type(file) != null) files.add(file);
        }
        files.sort(Comparator.comparing(p -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
        return files;
    }

    public Path executable() {
        Path ready=embedded;
        if (ready!=null && Files.isRegularFile(ready,NOFOLLOW_LINKS)
                && Files.isRegularFile(ready.resolveSibling("qemu-img.exe"),NOFOLLOW_LINKS)) return ready;
        String exe = "qemu-system-x86_64" + (WINDOWS ? ".exe" : "");
        List<Path> paths = new ArrayList<>();
        String custom = System.getProperty("voxelpc.qemu", "");
        if (!custom.isBlank()) paths.add(Path.of(custom));
        paths.add(root.resolve("qemu").resolve(exe));
        if (WINDOWS) {
            paths.add(Path.of(System.getenv().getOrDefault("ProgramFiles","C:\\Program Files"),"qemu",exe));
            if (System.getenv("LOCALAPPDATA") != null)
                paths.add(Path.of(System.getenv("LOCALAPPDATA"),"VoxelPC","qemu",exe));
        } else {
            for (String path : List.of("/usr/bin", "/usr/local/bin", "/opt/homebrew/bin"))
                paths.add(Path.of(path,exe));
        }
        for (Path path : paths) if (Files.isRegularFile(path)
                && Files.isRegularFile(path.resolveSibling(WINDOWS ? "qemu-img.exe" : "qemu-img")))
            return path.toAbsolutePath();
        return null;
    }

    public CompletableFuture<Path> prepareRuntime() {
        Path existing=executable();
        if (existing!=null) return CompletableFuture.completedFuture(existing);
        return PackagedRuntime.prepare(root).thenApply(path -> { embedded=path; return path; });
    }

    public synchronized void start(Choice choice) {
        start(choice,0,null);
    }
    synchronized void start(Choice choice,long capacity,UsbBridge.Transfer usb) {
        start(choice,capacity,usb,null);
    }
    interface NetworkAdapter { Closeable connect(List<String> args) throws IOException; }
    synchronized void start(Choice choice,long capacity,UsbBridge.Transfer usb,NetworkAdapter adapter) {
        if (active() || maintaining()) return;
        accelerator = choice.whpx ? "WHPX" : "TCG";
        error = ""; stop = false; state = State.STARTING;
        Thread worker = new Thread(() -> run(choice,capacity,usb,adapter), "VoxelPC / QEMU");
        worker.setDaemon(true); worker.start();
    }

    private ProcessBuilder builder(List<String> args) {
        return new ProcessBuilder(args).directory(home.toFile()).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
    }

    private static String path(Path path) { return path.toString().replace(",", ",,"); }

    private void createDisk(Path bin, int size) throws IOException, InterruptedException {
        if (Files.isRegularFile(disk, NOFOLLOW_LINKS)) return;
        if (Files.exists(disk, NOFOLLOW_LINKS)) throw new IOException("Invalid system disk");
        Path tool = bin.resolveSibling(File.separatorChar == '\\' ? "qemu-img.exe" : "qemu-img");
        if (!Files.isRegularFile(tool)) throw new IOException("qemu-img missing");
        Path tmp = Files.createTempFile(home, "disk-", ".tmp");
        try {
            Process create = builder(List.of(tool.toString(),"create","-f","qcow2",tmp.toString(),size+"G")).start();
            try {
                if (!create.waitFor(20,TimeUnit.SECONDS) || create.exitValue()!=0)
                    throw new IOException("Disk creation failed");
            } finally { if (create.isAlive()) create.destroyForcibly(); }
            Files.move(tmp,disk);
        } finally { Files.deleteIfExists(tmp); }
    }

    private void firmware(List<String> args, Path bin) throws IOException {
        Path code = null, nv = home.resolve("uefi-vars.fd");
        for (Path p : List.of(bin.getParent().resolve("share/edk2-x86_64-code.fd"),
                bin.getParent().resolve("../share/qemu/edk2-x86_64-code.fd"),
                Path.of("/usr/share/OVMF/OVMF_CODE_4M.fd"), Path.of("/usr/share/OVMF/OVMF_CODE.fd")))
            if (Files.isRegularFile(p)) { code = p; break; }
        if (code == null) throw new IOException("UEFI firmware missing / use BIOS");
        if (!Files.exists(nv,NOFOLLOW_LINKS)) {
            Path template = code.resolveSibling(code.getFileName().toString().replace("CODE","VARS"));
            if (template.equals(code)) template = code.resolveSibling("edk2-i386-vars.fd");
            if (Files.isRegularFile(template)) Files.copy(template,nv);
            else {
                long len = 4*1024*1024 - Files.size(code);
                if (len != 540672) throw new IOException("UEFI VARS template missing");
                try (var src = VirtualPC.class.getResourceAsStream("/voxelpc/edk2-i386-vars.fd")) {
                    if (src == null) throw new IOException("UEFI VARS template missing");
                    byte[] flash = src.readAllBytes();
                    if (flash.length != len) throw new IOException("Wrong UEFI VARS size");
                    Files.write(nv,flash,StandardOpenOption.CREATE_NEW);
                }
            }
        }
        if (!Files.isRegularFile(nv, NOFOLLOW_LINKS)) throw new IOException("Invalid UEFI VARS");
        Collections.addAll(args, "-drive","if=pflash,format=raw,unit=0,readonly=on,file="+path(code),
                                "-drive","if=pflash,format=raw,unit=1,file="+path(nv));
    }

    private void run(Choice choice,long capacity,UsbBridge.Transfer usb,NetworkAdapter adapter) {
        UsbBridge bridge=null;
        Closeable lan=null;
        String failure = "";
        Process child = null;
        Rfb rfb = null;
        Closeable lease = null;
        try {
            Path bin = prepareRuntime().get();
            if (bin == null) throw new IOException("QEMU x86_64 missing");
            if (choice.size < 1 || choice.size > 128 || choice.ram < 64 || choice.ram > 8192
                || choice.cpus < 1 || choice.cpus > MAX_CPUS || (choice.whpx && !WINDOWS)
                || !validResolution(choice.width,choice.height))
                throw new IOException("Unsupported configuration");
            Path image = choice.source;
            if (choice.boot != Boot.DISK && (image == null || !image.getParent().equals(media)
                || !Files.isRegularFile(image,NOFOLLOW_LINKS) || type(image) == null))
                throw new IOException("Select an image in voxelpc/images");
            lease = backups.lock();
            if (backups.interrupted()) throw new IOException("Finish the interrupted restore in Disk tools");
            Files.writeString(log, "VoxelPC / "+choice.boot+" / "+choice.ram+" MiB / "+
                choice.cpus+" vCPU / "+accelerator+" / NIC: "+choice.nic()+"\n",StandardCharsets.UTF_8);
            createDisk(bin,choice.size);
            if (stop) return;
            int port;
            try (ServerSocket free = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
                port = free.getLocalPort();
            }
            if (port <= 5900) throw new IOException("Retry: no local display port");
            var args = new ArrayList<>(List.of(bin.toString(),"-name","VoxelPC"));
            args.addAll(choice.cpuArgs());
            Collections.addAll(args, "-m",String.valueOf(choice.ram),"-vga","std",
                "-global","VGA.xres="+choice.width,"-global","VGA.yres="+choice.height,"-display","none",
                "-vnc","127.0.0.1:"+(port-5900),"-nic",choice.nic(),"-serial","none","-parallel","none",
                "-monitor","stdio","-usb","-device","usb-tablet","-rtc","base=localtime");
            if (choice.efi) firmware(args,bin);
            // Never mount physical drives or infer a format from user data. Raw source writes are temporary.
            String order = "order=c,menu=on";
            switch (choice.boot) {
                case ISO -> {
                    Collections.addAll(args, "-drive","media=cdrom,if=ide,index=2,readonly=on,format=raw,file="+path(image));
                    order += ",once=d";
                }
                case FLOPPY -> {
                    if (image.getFileName().toString().equals(VOXELOS) && backups.isBundledOS(image)) {
                        Path personal = backups.personalDisk();
                        Collections.addAll(args,"-drive","if=ide,index=1,format=raw,file="+path(personal));
                    }
                    Path floppy = image;
                    if (Files.size(image) < 368640) {
                        floppy = home.resolve("boot-floppy.img");
                        byte[] padded = new byte[1474560], data = Files.readAllBytes(image);
                        System.arraycopy(data,0,padded,0,data.length);
                        Files.write(floppy,padded);
                    }
                    Collections.addAll(args,"-drive","if=floppy,index=0,format=raw,readonly=on,file="+path(floppy));
                    order += ",once=a";
                }
                case RAW -> Collections.addAll(args,"-drive","if=ide,index=0,format=raw,snapshot=on,file="+path(image));
                default -> {}
            }
            int index = choice.boot == Boot.RAW ? 1 : 0;
            Collections.addAll(args,"-drive","if=ide,index="+index+",format=qcow2,file="+path(disk),"-boot",order);
            if (stop) return;
            if (usb!=null) bridge=new UsbBridge(args,capacity,usb);
            if (adapter!=null) lan=adapter.connect(args);
            child = builder(args).start();
            process = child;
            for (int tries=0; tries<160 && !stop && child.isAlive(); ++tries) {
                rfb = new Rfb();
                try { rfb.connect(port); break; }
                catch (ConnectException waiting) { rfb.close(); rfb=null; Thread.sleep(75); }
            }
            if (stop) return;
            if (rfb == null || !child.isAlive()) throw new IOException("QEMU start failed / qemu.log");
            if (choice.boot==Boot.FLOPPY && (image.getFileName().toString().equalsIgnoreCase("VoxelOS-0.3.img")
                    || image.getFileName().toString().equals(VOXELOS)))
                rfb.voxelMouse();
            remote = rfb;
            state = State.RUNNING;
            while (!stop && child.isAlive()) rfb.pump();
        } catch (Exception e) {
            boolean ended = false;
            if (child != null) try { ended = child.waitFor(750,TimeUnit.MILLISECONDS) && child.exitValue() == 0; }
            catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            if (!ended && !stop) failure = Objects.toString(e.getMessage(),e.getClass().getSimpleName());
        } finally {
            if (rfb != null) rfb.close();
            remote = null;
            if (child != null) finish(child);
            if (bridge!=null) bridge.close();
            if (lan!=null) try { lan.close(); } catch (IOException ignored) {}
            process = null;
            if (lease != null) try { lease.close(); } catch (IOException ignored) {}
            error = failure;
            state = failure.isEmpty() ? State.OFF : State.ERROR;
        }
    }

    private void send(String cmd) {
        synchronized (monitorLock) {
            Process child = process;
            if (child != null && child.isAlive()) try {
                child.getOutputStream().write((cmd+"\n").getBytes(StandardCharsets.US_ASCII));
                child.getOutputStream().flush();
            } catch (IOException ignored) {}
        }
    }
    public void powerButton() { send("system_powerdown"); }
    public void reset() { send("system_reset"); }
    public void eject() { send("eject -f ide1-cd0"); }
    public synchronized void shutdown() {
        if (!active()) return;
        stop = true; state = State.STOPPING;
        send("quit");
        Rfb rfb = remote; if (rfb != null) rfb.close();
    }
    private void finish(Process child) {
        if (!child.isAlive()) return;
        send("quit");
        try { if (!child.waitFor(3,TimeUnit.SECONDS)) child.destroyForcibly(); }
        catch (InterruptedException e) { child.destroyForcibly(); Thread.currentThread().interrupt(); }
    }
    public void awaitExit() {
        shutdown();
        Process p = process; if (p != null) finish(p);
    }
}
