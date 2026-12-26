package ua.voxelpc.client;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import ua.voxelpc.Lan;

final class LanBridge implements Closeable {
    private final ServerSocket server;
    private volatile Socket socket;
    private final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(128);
    private final Thread writer;

    LanBridge(List<String> args,Lan.Link link) throws IOException {
        server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));
        Collections.addAll(args,"-netdev","stream,id=lan,server=off,addr.type=inet,addr.host=127.0.0.1,addr.port="+server.getLocalPort(),
            "-device","e1000,netdev=lan,mac="+Lan.mac(link.mac())+",romfile=");
        writer=new Thread(()->{
            try {
                var out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
                while(true) {
                    byte[] frame=queue.take();
                    out.writeInt(frame.length); out.write(frame); out.flush();
                }
            } catch(IOException | InterruptedException ignored) {}
        },"VoxelPC LAN receive");
        writer.setDaemon(true);
        Thread reader=new Thread(()->{
            try(Socket peer=server.accept()) {
                socket=peer;
                if(server.isClosed()) return;
                server.close(); peer.setTcpNoDelay(true);
                writer.start();
                var in=new DataInputStream(new BufferedInputStream(peer.getInputStream()));
                while(Lan.local==link) {
                    int n=in.readInt();
                    if(n<14 || n>65536) break;
                    if(n>1518) { in.skipNBytes(n); continue; }
                    byte[] bytes=new byte[n]; in.readFully(bytes);
                    Lan.send(link,bytes);
                }
            } catch(IOException ignored) {}
            finally { writer.interrupt(); }
        },"VoxelPC LAN send");
        Lan.receiver=queue::offer;
        reader.setDaemon(true); reader.start();
    }
    public void close() {
        Lan.receiver=null;
        writer.interrupt();
        try { server.close(); if(socket!=null) socket.close(); } catch(IOException ignored) {}
    }
}
