package ua.voxelpc;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** IPv4 LAN-only lease. Do not replace the guest's existing default route or DNS. */
final class Dhcp {
    static byte[] answer(byte[] f,int ip) {
        if(f.length<285 || f[42]!=1 || ByteBuffer.wrap(f).getInt(278)!=0x63825363) return null;
        int kind=0;
        for(int i=282;i<f.length;) {
            int key=f[i++]&255;
            if(key==255 || i==f.length) break;
            if(key==0) continue;
            int n=f[i++]&255;
            if(i+n>f.length) return null;
            if(key==53 && n==1) kind=f[i];
            i+=n;
        }
        if(kind!=1 && kind!=3) return null;
        int server=(ip&~255)|1;
        byte[] out=new byte[342];
        Arrays.fill(out,0,6,(byte)255);
        ByteBuffer b=ByteBuffer.wrap(out);
        b.position(6);
        b.put(new byte[]{2,86,80,0,(byte)(ip>>8),1,8,0,69,0}).putShort((short)328);
        b.position(22);
        b.put((byte)64).put((byte)17).putShort((short)0).putInt(server).putInt(-1);
        int sum=0;
        for(int i=14;i<34;i+=2) sum+=b.getShort(i)&65535;
        while(sum>65535) sum=(sum&65535)+(sum>>>16);
        b.putShort(24,(short)~sum);
        b.putShort((short)67).putShort((short)68).putShort((short)308).putShort((short)0);
        b.put(new byte[]{2,1,6,0}).put(f,46,4);
        b.putInt(58,ip).putInt(62,server);
        b.position(70); b.put(f,6,6);
        b.position(278);
        b.putInt(0x63825363).put(new byte[]{53,1,(byte)(kind==1?2:5),54,4}).putInt(server)
            .put(new byte[]{51,4}).putInt(3600).put(new byte[]{1,4,-1,-1,-1,0,-1});
        return out;
    }
}
