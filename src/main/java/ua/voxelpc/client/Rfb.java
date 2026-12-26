package ua.voxelpc.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A single local QEMU display. RFB 3.8 with raw true-colour rectangles and
 * DesktopSize (RFC 6143). The socket destination is always 127.0.0.1.
 * One daemon calls connect and pump. Rendering and input never wait for I/O.
 */
public final class Rfb implements AutoCloseable {
    private static final byte[] VERSION = "RFB 003.008\n".getBytes(StandardCharsets.US_ASCII);
    private static final int RAW = 0, DESKTOP_SIZE = -223, LAST_RECT = -224;
    private static final int MAX_EDGE = 4096, MAX_PIXELS = 2560 * 1600;
    private static final int MAX_RECTS = 8192, MAX_TEXT = 1 << 20;
    private final Socket socket = new Socket(Proxy.NO_PROXY);
    private final ArrayBlockingQueue<byte[]> outgoing = new ArrayBlockingQueue<>(512);
    private final byte[] row = new byte[MAX_EDGE * 4];
    private DataInputStream input;
    private volatile Thread sender;
    private volatile Frame latest;
    private volatile boolean ready;
    private boolean centerVoxelMouse;
    void voxelMouse() { centerVoxelMouse=true; }
    private int width, height;
    private int[] display;
    private long nextRequest;

    /** Opaque ARGB snapshot. Use pixel(index) for allocation-free iteration. */
    public record Frame(int width, int height, int[] pixels) {
        public Frame {
            if (width < 1 || height < 1 || (long) width * height != pixels.length)
                throw new IllegalArgumentException("Invalid framebuffer shape");
            pixels = pixels.clone();
        }

        @Override public int[] pixels() { return pixels.clone(); }
        public int pixel(int index) { return pixels[index]; }
    }

    public Rfb() {}

    public Frame frame() { return latest; }

    /** Performs the initial handshake on the calling thread. Use a new client for retries. */
    public void connect(int port) throws IOException {
        if (port < 1 || port > 65535) throw new IOException("Invalid local display port");
        if (socket.isConnected() || socket.isClosed()) throw new IOException("Display already used");
        try {
            InetAddress local = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
            socket.connect(new InetSocketAddress(local, port), 1500);
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(5000);
            input = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 65536));
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            if (!Arrays.equals(input.readNBytes(VERSION.length), VERSION))
                throw new IOException("Expected an RFB 3.8 display");
            output.write(VERSION);
            int count = input.readUnsignedByte();
            boolean localMode = false;
            for (int i = 0; i < count; i++) localMode |= input.readUnsignedByte() == 1;
            if (!localMode) throw new IOException("Local QEMU display mode unavailable");
            output.writeByte(1); // security type None
            if (input.readInt() != 0) throw new IOException("QEMU rejected display connection");
            output.writeByte(1); // shared
            resize(input.readUnsignedShort(), input.readUnsignedShort());
            input.skipNBytes(16); // the server's default pixel format
            discardText(); // desktop name

            // SetPixelFormat: 32 bpp, 24 meaningful bits, little endian, B G R x on wire.
            output.write(new byte[]{0,0,0,0, 32,24,0,1, 0,-1,0,-1,0,-1, 16,8,0, 0,0,0});
            output.writeInt(0x02000002); // SetEncodings, count 2
            output.writeInt(RAW);
            output.writeInt(DESKTOP_SIZE);
            output.write(request(false));
            output.flush();
            socket.setSoTimeout(0); // a static desktop might not update for hours
            Thread writer = new Thread(() -> sendLoop(output), "VoxelPC local display input");
            writer.setDaemon(true);
            sender = writer;
            ready = true;
            if (socket.isClosed()) throw new IOException("Display closed");
            writer.start();
        } catch (IOException failure) {
            close();
            throw failure;
        }
    }

    /** Read one complete message and request more pixels only after a framebuffer update. */
    public void pump() throws IOException {
        if (!ready) throw new IOException("Display disconnected");
        try {
            int message = input.readUnsignedByte();
            socket.setSoTimeout(15000);
            switch (message) {
                case 0 -> update();
                case 1 -> { // SetColourMapEntries: not needed in true-colour mode.
                    input.skipNBytes(3);
                    input.skipNBytes(6L * input.readUnsignedShort());
                }
                case 2 -> { } // Bell
                case 3 -> { input.skipNBytes(3); discardText(); } // no host clipboard access
                default -> throw new IOException("Unsupported RFB message " + message);
            }
            socket.setSoTimeout(0);
        } catch (IOException failure) {
            close();
            throw failure;
        }
    }

    private void discardText() throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT) throw new IOException("Invalid RFB text length");
        input.skipNBytes(length);
    }

    private void resize(int w, int h) throws IOException {
        if (w == 0 || h == 0 || w > MAX_EDGE || h > MAX_EDGE || w * h > MAX_PIXELS)
            throw new IOException("Unsupported QEMU resolution " + w + "x" + h);
        if (w == width && h == height) return;
        int[] resized = new int[w * h];
        Arrays.fill(resized, 0xff000000);
        for (int y = 0; y < Math.min(h, height); y++)
            System.arraycopy(display, y * width, resized, y * w, Math.min(width, w));
        display = resized;
        width = w;
        height = h;
    }

    private void update() throws IOException {
        input.readUnsignedByte(); // padding
        int count = input.readUnsignedShort();
        boolean changed = false, resized = false;
        int budget = MAX_PIXELS * 2;
        for (int i = 0; i < count; i++) {
            if (i >= MAX_RECTS) throw new IOException("Too many RFB rectangles");
            int x = input.readUnsignedShort(), y = input.readUnsignedShort();
            int w = input.readUnsignedShort(), h = input.readUnsignedShort();
            int encoding = input.readInt();
            if (encoding == LAST_RECT) break;
            if (encoding == DESKTOP_SIZE) {
                if (resized) throw new IOException("Repeated RFB resize");
                resize(w, h);
                resized = changed = true;
                continue;
            }
            if (encoding != RAW) throw new IOException("Unsupported RFB encoding " + encoding);
            if (x + w > width || y + h > height || w == 0 || h == 0 || (budget -= w * h) < 0)
                throw new IOException("Invalid RFB rectangle");
            for (int dy = 0; dy < h; dy++) {
                input.readFully(row, 0, w * 4);
                int at = (y + dy) * width + x;
                for (int iByte = 0; iByte < w * 4; iByte += 4) {
                    display[at++] = 0xff000000 | (row[iByte] & 255)
                            | ((row[iByte + 1] & 255) << 8) | ((row[iByte + 2] & 255) << 16);
                }
            }
            changed = true;
        }
        if (changed) latest = new Frame(width, height, display);
        // Limit request rate and snapshot allocation on high-resolution guests.
        long delay = nextRequest - System.nanoTime();
        if (delay > 0 && nextRequest != 0) {
            try {
                TimeUnit.NANOSECONDS.sleep(delay);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Display interrupted");
            }
        }
        nextRequest = System.nanoTime() + Math.max(33_333_333L, 30L * width * height);
        if (!ready || !outgoing.offer(request(!resized && latest != null)))
            throw new IOException("QEMU display stopped responding");
    }

    private byte[] request(boolean incremental) {
        return ByteBuffer.allocate(10).put((byte) 3).put((byte) (incremental ? 1 : 0))
                .putInt(0).putShort((short) width).putShort((short) height).array();
    }

    public void key(int keysym, boolean down) {
        if (ready) enqueue(ByteBuffer.allocate(8).put((byte) 4).put((byte) (down ? 1 : 0))
                .putShort((short) 0).putInt(keysym).array());
    }

    public void pointer(int x, int y, int mask) {
        Frame frame = latest;
        if (!ready || frame == null) return;
        // VNC treats the first pointer position as the origin for a relative PS/2 mouse.
        // Wait for the VoxelOS desktop; BIOS movements must not establish that origin.
        if (centerVoxelMouse) {
            if (frame.width()!=640 || frame.height()!=480 ||
                (frame.pixel(440*640)&0xffffff)!=0xe0edfc) return;
            centerVoxelMouse=false;
            sendPointer(320,240,0);
        }
        int px = Math.max(0, Math.min(x, frame.width() - 1));
        int py = Math.max(0, Math.min(y, frame.height() - 1));
        sendPointer(px,py,mask);
    }
    private void sendPointer(int px,int py,int mask) {
        enqueue(ByteBuffer.allocate(6).put((byte) 5).put((byte) mask)
                .putShort((short) px).putShort((short) py).array());
    }

    private void enqueue(byte[] event) {
        // A stuck VM must not freeze the render thread or silently drop key releases.
        if (!outgoing.offer(event)) close();
    }

    private void sendLoop(DataOutputStream output) {
        try {
            while (ready) output.write(outgoing.take());
        } catch (IOException disconnected) {
            close(); // also wakes a reader waiting for an update
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    @Override public void close() {
        ready = false;
        try { socket.close(); } catch (IOException ignored) {}
        Thread writer = sender;
        if (writer != null && writer != Thread.currentThread()) writer.interrupt();
    }
}
