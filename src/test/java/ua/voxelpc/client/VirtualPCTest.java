package ua.voxelpc.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import static ua.voxelpc.client.VirtualPC.Boot;
import static ua.voxelpc.client.VirtualPC.Choice;

/**
 * Standalone opt-in integration run. Set -Dvoxelpc.integration=true, -Dvoxelpc.qemu=
 * (QEMU executable), -Dvoxelpc.test.bootlab= (directory of the three trusted Boot Lab
 * images), and -Dvoxelpc.test.root= (scratch directory). Use absolute paths.
 * All VM files and screenshots go in a fresh scratch subdirectory for inspection.
 * Optionally pass -Dvoxelpc.test.vars= with an OVMF VARS template, or
 * -Dvoxelpc.test.efiOnly=true to repeat just the UEFI check.
 */
public final class VirtualPCTest {
    private final Path game, bootlab, qemu, qemuImg;

    private static Path configured(String name) {
        String value = System.getProperty(name);
        if (value == null || !Path.of(value).isAbsolute())
            throw new IllegalArgumentException("Pass -D" + name + "=<absolute path>");
        return Path.of(value).normalize();
    }

    private VirtualPCTest() throws IOException {
        qemu = configured("voxelpc.qemu");
        qemuImg = qemu.resolveSibling(qemu.toString().endsWith(".exe") ? "qemu-img.exe" : "qemu-img");
        check(Files.isRegularFile(qemu) && Files.isRegularFile(qemuImg), "Missing QEMU or qemu-img");
        bootlab = configured("voxelpc.test.bootlab");
        Path root = configured("voxelpc.test.root");
        Files.createDirectories(root);
        game = Files.createTempDirectory(root, "voxelpc-");
        System.out.println("Isolated VM directory: " + game);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private VirtualPC machine() throws IOException {
        VirtualPC vm = new VirtualPC(game, UUID.randomUUID());
        check(qemu.equals(vm.executable()) && vm.home.startsWith(game) && !Files.exists(vm.home),
                "Expected a fresh VM and the specified QEMU");
        Files.createDirectories(vm.media);
        return vm;
    }

    private void capture(Rfb.Frame frame, String name) throws IOException {
        BufferedImage img = new BufferedImage(frame.width(), frame.height(), BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, frame.width(), frame.height(), frame.pixels(), 0, frame.width());
        ImageIO.write(img, "png", game.resolve(name + ".png").toFile());
    }

    private static int cell(Rfb.Frame f, int row, int column) {
        return f.pixel((f.height() * (row * 2 + 1) / 50) * f.width() + f.width() * (column * 2 + 1) / 160);
    }

    private static boolean cursor(Rfb.Frame f, int column) {
        int color = cell(f, 11, column);
        return (color & 255) > 180 && ((color >> 8) & 255) > 180;
    }

    private static String failure(VirtualPC vm) throws IOException {
        return vm.state() + " " + vm.error() + (Files.exists(vm.log) ? "\n" + Files.readString(vm.log) : "");
    }

    private Rfb.Frame waitFrame(VirtualPC vm, String name, Predicate<Rfb.Frame> expected) throws Exception {
        Rfb.Frame last = null;
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(70);
        while (System.nanoTime() < end) {
            if (!vm.active()) throw new AssertionError(failure(vm));
            Rfb display = vm.display();
            Rfb.Frame frame = display == null ? null : display.frame();
            if (frame != null && frame != last) {
                last = frame;
                if (expected.test(frame)) {
                    capture(frame, name);
                    return frame;
                }
            }
            Thread.sleep(50);
        }
        if (last != null) capture(last, name + "-timeout");
        throw new AssertionError(name + " timed out. " + failure(vm));
    }

    private static void stop(VirtualPC vm) throws Exception {
        vm.awaitExit();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (vm.active() && System.nanoTime() < end) Thread.sleep(25);
        if (vm.state() != VirtualPC.State.OFF || vm.display() != null)
            throw new AssertionError("VM did not stop cleanly. " + failure(vm));
        check(ProcessHandle.current().children().noneMatch(ProcessHandle::isAlive), "Child left running");
    }

    private void mediaTests() throws Exception {
        VirtualPC vm = machine();
        for (String ext : new String[]{"img", "iso", "bin", "raw"}) {
            Path original = bootlab.resolve("bootlab." + (ext.equals("raw") ? "img" : ext));
            Path image = Files.copy(original, vm.media.resolve("Boot Lab, demo." + ext));
            Boot type = switch (ext) {
                case "iso" -> Boot.ISO;
                case "raw" -> Boot.RAW;
                default -> Boot.FLOPPY;
            };
            check(vm.images().contains(image) && VirtualPC.type(image) == type, "Image detection: " + ext);
            try {
                vm.start(new Choice(image, type, 128, 1, false));
                waitFrame(vm, ext, f -> cursor(f, 10) && (f.pixel(0) & 255) > 100
                        && ((f.pixel(0) >> 8) & 255) < 80);
                vm.display().key('x', true);
                vm.display().key('x', false);
                waitFrame(vm, ext + "-input", f -> cursor(f, 11) && !cursor(f, 10));
            } finally {
                stop(vm);
            }
            check(Files.mismatch(image, original) == -1L, "Source changed: " + ext);
            check(Files.isRegularFile(vm.disk), "No qcow2 disk");
            System.out.println("PASS ." + ext + " Boot Lab, key input, source unchanged, stopped");
        }
    }

    private void imageTool(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add(qemuImg.toString());
        command.addAll(Arrays.asList(args));
        Process p = new ProcessBuilder(command).directory(game.toFile()).inheritIO().start();
        try {
            check(p.waitFor(20, TimeUnit.SECONDS) && p.exitValue() == 0, "qemu-img failed");
        } finally {
            if (p.isAlive()) p.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
        }
    }

    private void persistenceTest() throws Exception {
        VirtualPC vm = machine();
        // Temporary BIOS probe, only attached to this newly created empty guest disk.
        // Set stack and ES, then INT 13h AH=03h writes our sector at guest LBA 1 on DL=80h.
        // Fill the VGA console green on success or red on failure, then halt.
        byte[] sector = Arrays.copyOf(HexFormat.of().parseHex(
                "fa31c08ed0bc007c8ec0fbfcbb007cb80103b90200ba8000cd13" +
                "bb20207303bb2040b800b88ec031ff89d8b9d007f3abfaf4"), 512);
        sector[510] = 0x55;
        sector[511] = (byte) 0xaa;
        Path probe = Files.write(vm.media.resolve("temporary-probe.ima"), Arrays.copyOf(sector, 1474560));
        try {
            vm.start(new Choice(probe, Boot.FLOPPY, 128, 1, false));
            waitFrame(vm, "write", f -> (f.pixel(0) & 0xff00) > 0x8000
                    && (f.pixel(0) & 0xff00ff) == 0 && cell(f, 16, 40) == f.pixel(0));
        } finally {
            stop(vm);
            Files.deleteIfExists(probe);
        }
        imageTool("check", "-f", "qcow2", vm.disk.toString());
        Path output = game.resolve("first-two-sectors.bin");
        imageTool("dd", "-f", "qcow2", "-O", "raw", "if=" + vm.disk, "of=" + output, "bs=512", "count=2");
        byte[] stored = Files.readAllBytes(output);
        check(stored.length == 1024 && Arrays.equals(sector, Arrays.copyOfRange(stored, 512, 1024)),
                "The guest sector did not persist after exit");
        System.out.println("PASS BIOS guest write and exact 512-byte post-shutdown qcow2 readback");
    }

    private void efiTest() throws Exception {
        VirtualPC vm = machine();
        String varsTemplate = System.getProperty("voxelpc.test.vars");
        if (varsTemplate != null) {
            Files.createDirectories(vm.home);
            Files.copy(configured("voxelpc.test.vars"), vm.home.resolve("uefi-vars.fd"));
        }
        try {
            boolean whpx = Boolean.getBoolean("voxelpc.test.whpx");
            check(new Choice(null, Boot.DISK, 256, 1, true).nic().equals("none"), "Network must default to off");
            Choice choice = new Choice(null, Boot.DISK, 256, 1, true, 4, whpx, true);
            check(choice.nic().equals("user,model=e1000"), "Expected user-mode NAT without port forwards");
            String args = String.join(" ", choice.cpuArgs());
            check(args.equals(whpx ? "-machine pc,accel=whpx -cpu host -smp 4"
                    : "-machine pc,accel=tcg -cpu max -smp 4"), args);
            vm.start(choice);
            waitFrame(vm, "uefi-start", f -> {
                // Exclude QEMU's initial placeholder text on a black 640 x 480 display.
                int changed = 0;
                for (int i = 0; i < f.width() * f.height(); i += 3)
                    if ((f.pixel(i) & 0xffffff) != 0 && ++changed > 500) return true;
                return false;
            });
            Thread.sleep(10000);
            if (vm.state() != VirtualPC.State.RUNNING) throw new AssertionError(failure(vm));
            check(vm.accelerator().equals(whpx ? "WHPX" : "TCG"), "Incorrect accelerator label");
            System.out.println("PASS " + vm.accelerator() + " / 4 vCPU");
            capture(vm.display().frame(), "uefi");
        } finally {
            stop(vm);
        }
        Path vars = vm.home.resolve("uefi-vars.fd");
        check(Files.isRegularFile(vars) && Files.size(vars) > 0, "Missing UEFI variable store");
        boolean initialized = false;
        byte[] data = Files.readAllBytes(vars);
        for (int i = 0; i + 1 < data.length; i++) {
            // EDK2 variable headers begin with the little-endian VARIABLE_DATA marker.
            if (data[i] == (byte) 0xaa && data[i + 1] == 0x55) { initialized = true; break; }
        }
        check(initialized, "UEFI firmware did not populate its variable store");
        System.out.println("PASS UEFI display active and variables saved. Inspect uefi.png.");
    }

    private void earlyStopTest() throws Exception {
        VirtualPC vm = machine();
        vm.start(new Choice(null, Boot.DISK, 128, 1, false));
        stop(vm);
        System.out.println("PASS shutdown during startup");
    }

    public static void main(String[] args) throws Exception {
        if (!Boolean.getBoolean("voxelpc.integration")) {
            System.out.println("Skipped: set -Dvoxelpc.integration=true and test paths to run real QEMU");
            return;
        }
        VirtualPCTest test = new VirtualPCTest();
        if (!Boolean.getBoolean("voxelpc.test.efiOnly")) {
            test.mediaTests();
            test.persistenceTest();
            test.earlyStopTest();
        }
        test.efiTest();
    }
}
