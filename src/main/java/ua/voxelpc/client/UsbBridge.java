package ua.voxelpc.client;

import java.io.*;
import java.net.*;
import java.util.*;

/** One local QEMU connection, fixed-size oldstyle NBD export. Writes are acknowledged after storage. */
final class UsbBridge implements AutoCloseable {
    interface Transfer { byte[] exchange(long offset,int size,byte[] data) throws IOException; }
    private final ServerSocket listener;
    private final Thread worker;
    private volatile Socket connection;
    UsbBridge(List<String> args,long capacity,Transfer transfer) throws IOException {
        listener=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));
        Collections.addAll(args,"-device","qemu-xhci,id=flashbus","-drive",
            "if=none,id=flash,format=raw,file=nbd://127.0.0.1:"+listener.getLocalPort()+"/,cache=none",
            "-device","usb-storage,bus=flashbus.0,drive=flash,removable=on");
        worker=new Thread(()->{
            try (Socket peer=listener.accept()) {
                connection=peer;
                if (listener.isClosed()) return;
                listener.close();
                peer.setTcpNoDelay(true);
                serve(peer,capacity,transfer);
            } catch (IOException ignored) {}
        },"VoxelPC USB bridge");
        worker.setDaemon(true);
        worker.start();
    }
    private void serve(Socket peer,long capacity,Transfer transfer) throws IOException {
        var in=new DataInputStream(new BufferedInputStream(peer.getInputStream()));
        var out=new DataOutputStream(new BufferedOutputStream(peer.getOutputStream()));
        out.writeBytes("NBDMAGIC");
        out.writeLong(0x420281861253L);
        out.writeLong(capacity);
        out.writeInt(5); // HAS_FLAGS | SEND_FLUSH
        out.write(new byte[124]);
        out.flush();
        while (in.readInt()==0x25609513) {
            int op=in.readInt()&65535;
            long handle=in.readLong(), offset=in.readLong();
            int size=in.readInt();
            if (op==2) return;
            if (size<0 || size>32*1024*1024 || offset<0 || offset>capacity-size || op>3) return;
            boolean ok=true;
            byte[] read=op==0?new byte[size]:null;
            for (int done=0;op!=3 && done<size;) {
                int n=Math.min(size-done,op==1?28672:131072);
                byte[] data=new byte[op==1?n:0];
                if (op==1) in.readFully(data);
                if (ok) try {
                    byte[] result=transfer.exchange(offset+done,n,data);
                    if (op==0) System.arraycopy(result,0,read,done,n);
                } catch (IOException e) { ok=false; }
                done+=n;
            }
            out.writeInt(0x67446698);
            out.writeInt(ok?0:5);
            out.writeLong(handle);
            if (ok && read!=null) out.write(read);
            out.flush();
        }
    }
    @Override public void close() {
        worker.interrupt();
        try { listener.close(); } catch (IOException ignored) {}
        try { if (connection!=null) connection.close(); } catch (IOException ignored) {}
    }
}
