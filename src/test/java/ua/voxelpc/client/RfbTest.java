package ua.voxelpc.client;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Pure Java loopback integration tests. No Minecraft, VM or VNC service required. */
public final class RfbTest {
    private static final byte[] VERSION = "RFB 003.008\n".getBytes(StandardCharsets.US_ASCII);

    @FunctionalInterface private interface Server {
        void serve(DataInputStream in, DataOutputStream out) throws Exception;
    }
    @FunctionalInterface private interface Client {
        void run(Rfb client, int port) throws Exception;
    }
    @FunctionalInterface private interface Operation {
        void run() throws IOException;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void fails(Operation op) {
        try { op.run(); } catch (IOException expected) { return; }
        throw new AssertionError("Expected IOException");
    }

    private static void session(Server server, Client client) throws Exception {
        try (ServerSocket listener = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
             Rfb rfb = new Rfb()) {
            listener.setSoTimeout(3000);
            FutureTask<Void> test = new FutureTask<>(() -> {
                try (Socket socket = listener.accept()) {
                    socket.setSoTimeout(4000);
                    socket.setTcpNoDelay(true);
                    check(socket.getInetAddress().isLoopbackAddress(), "nonlocal client");
                    server.serve(new DataInputStream(socket.getInputStream()),
                            new DataOutputStream(socket.getOutputStream()));
                }
                return null;
            });
            Thread peer = new Thread(test, "RfbTest peer");
            peer.setDaemon(true);
            peer.start();
            try {
                client.run(rfb, listener.getLocalPort());
            } catch (Exception e) {
                if (test.isDone()) test.get();
                throw e;
            }
            test.get(5, TimeUnit.SECONDS);
        }
    }

    private static void greet(DataInputStream in, DataOutputStream out) throws IOException {
        out.write(VERSION);
        check(Arrays.equals(in.readNBytes(12), VERSION), "version");
        out.write(new byte[]{2,2,1});
        check(in.readUnsignedByte() == 1, "security");
        out.writeInt(0);
        check(in.readUnsignedByte() == 1, "shared mode");
    }

    private static void request(DataInputStream in, int w, int h, boolean incremental) throws IOException {
        check(in.readUnsignedByte() == 3 && in.readBoolean() == incremental, "request kind");
        check(in.readInt() == 0 && in.readUnsignedShort() == w && in.readUnsignedShort() == h,
                "request dimensions");
    }

    private static void init(DataInputStream in, DataOutputStream out) throws IOException {
        greet(in, out);
        out.writeShort(3);
        out.writeShort(2);
        out.write(new byte[16]);
        out.writeInt(4);
        out.writeBytes("test");
        check(in.readInt() == 0, "SetPixelFormat");
        check(in.readInt() == 0x20180001, "little-endian true color");
        for (int i = 0; i < 3; i++) check(in.readUnsignedShort() == 255, "channel maximum");
        check(in.readInt() == 0x10080000 && in.readShort() == 0, "shifts");
        check(in.readInt() == 0x02000002 && in.readInt() == 0 && in.readInt() == -223, "encodings");
        request(in, 3, 2, false);
    }

    private static void rect(DataOutputStream out, int x, int y, int w, int h, int encoding) throws IOException {
        out.writeShort(x);
        out.writeShort(y);
        out.writeShort(w);
        out.writeShort(h);
        out.writeInt(encoding);
    }

    private static void normalPeer(DataInputStream in, DataOutputStream out) throws IOException {
        init(in, out);
        out.writeByte(2); // bell
        out.writeInt(0x03000000);
        out.writeInt(4);
        out.writeBytes("text");
        out.writeInt(0x01000000);
        out.writeShort(1);
        out.write(new byte[6]); // one colour table entry
        out.writeInt(1); // update, one rectangle
        rect(out, 0, 0, 3, 2, 0);
        for (int n = 1; n <= 6; n++) out.writeInt(0x56341200 + 256 * n + 0xaa);
        request(in, 3, 2, true);
        check(in.readInt() == 0x04010000 && in.readInt() == 0xff0d, "Enter press");
        check(in.readInt() == 0x04000000 && in.readInt() == 0xff0d, "Enter release");
        check(in.readUnsignedShort() == 0x0501 && in.readInt() == 0x00020000, "pointer clamp");
        check(in.readUnsignedShort() == 0x0500 && in.readInt() == 0x00010001, "pointer release");
        out.writeInt(65535);
        rect(out, 1, 0, 1, 2, 0);
        out.writeInt(0x33221100);
        out.writeInt(0x66554400);
        rect(out, 2, 1, 1, 1, 0);
        out.writeInt(0x99887700);
        rect(out, 0, 0, 0, 0, -224); // LastRect
        request(in, 3, 2, true);
        out.writeInt(1);
        rect(out, 0, 0, 4, 1, -223);
        request(in, 4, 1, false);
        out.writeInt(1);
        rect(out, 0, 0, 4, 1, 0);
        for (int i = 0; i < 4; i++) out.writeInt(0x01020304);
        request(in, 4, 1, true);
    }

    private static void normalClient(Rfb rfb, int port) throws Exception {
        rfb.key(123, true); // ignored before connection
        rfb.pointer(0, 0, 0);
        rfb.connect(port);
        for (int i = 0; i < 3; i++) rfb.pump();
        check(rfb.frame() == null, "no frame until first update");
        rfb.pump();
        Rfb.Frame a = rfb.frame();
        check(a.width() == 3 && a.height() == 2, "first size");
        for (int i = 0; i < 6; i++) check(a.pixel(i) == 0xff133456 + (i << 16), "BGR to ARGB");
        int[] copy = a.pixels();
        copy[0] = 123;
        check(a.pixel(0) == 0xff133456, "defensive copy");
        rfb.key(0xff0d, true);
        rfb.key(0xff0d, false);
        rfb.pointer(999, -999, 1);
        rfb.pointer(1, 1, 0);
        rfb.pump();
        Rfb.Frame b = rfb.frame();
        check(Arrays.equals(b.pixels(), new int[]{0xff133456,0xff112233,0xff153456,
                0xff163456,0xff445566,0xff778899}), "incremental rectangles");
        check(a.pixel(1) == 0xff143456, "previous snapshot still immutable");
        rfb.pump();
        Rfb.Frame c = rfb.frame();
        check(c.width() == 4 && c.height() == 1, "resize");
        check(Arrays.equals(c.pixels(), new int[]{0xff133456,0xff112233,0xff153456,0xff000000}),
                "preserve top-left");
        rfb.pump();
        for (int i : rfb.frame().pixels()) check(i == 0xff030201, "full refresh");
        fails(rfb::pump); // remote closed without a new message
        rfb.key(0, true);
        rfb.pointer(0, 0, 0);
    }

    private static void malformed(Server data) throws Exception {
        session((in, out) -> { init(in, out); data.serve(in, out); }, (rfb, port) -> {
            rfb.connect(port);
            fails(rfb::pump);
            check(rfb.frame() == null, "no incomplete frames");
        });
    }

    public static void main(String[] args) throws Exception {
        session(RfbTest::normalPeer, RfbTest::normalClient);
        session((in, out) -> { out.write(VERSION); in.readNBytes(12); out.write(new byte[]{1,2}); },
                (rfb, port) -> fails(() -> rfb.connect(port)));
        session((in, out) -> { greet(in, out); out.writeInt(-1); },
                (rfb, port) -> fails(() -> rfb.connect(port)));
        malformed((in, out) -> { out.writeInt(1); rect(out, 2, 0, 2, 1, 0); });
        malformed((in, out) -> { out.writeInt(1); rect(out, 0, 0, 65535, 65535, -223); });
        malformed((in, out) -> { out.writeInt(1); rect(out, 0, 0, 1, 1, 0); out.writeShort(0); });
        malformed((in, out) -> { out.writeInt(1); rect(out, 0, 0, 1, 1, 999); });
        malformed((in, out) -> { out.writeInt(0x03000000); out.writeInt(Integer.MAX_VALUE); });
        session((in, out) -> { init(in, out); check(in.read() == -1, "socket close"); }, (rfb, port) -> {
            rfb.connect(port);
            FutureTask<Void> read = new FutureTask<>(() -> { fails(rfb::pump); return null; });
            Thread worker = new Thread(read, "RfbTest blocked reader");
            worker.setDaemon(true);
            worker.start();
            Thread.sleep(50);
            rfb.close();
            rfb.close();
            read.get(2, TimeUnit.SECONDS);
        });
        System.out.println("RfbTest OK: loopback handshake, ARGB, resize, incremental frames, input, limits and close");
    }
}
