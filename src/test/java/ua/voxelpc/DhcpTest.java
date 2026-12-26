package ua.voxelpc;

import java.nio.ByteBuffer;

public class DhcpTest {
    public static void main(String[] args) {
        byte[] request=new byte[300];
        var b=ByteBuffer.wrap(request);
        b.put(42,(byte)1).putInt(46,12345).putInt(278,0x63825363);
        request[282]=53; request[283]=1;
        for(int host=10;host<26;host++) for(int type:new int[]{1,3}) {
            request[284]=(byte)type;
            int ip=0xc0a82a00|host;
            var reply=ByteBuffer.wrap(Dhcp.answer(request,ip));
            if(reply.getInt(58)!=ip || reply.getInt(46)!=12345 || reply.get(284)!=type+1+(type==3?1:0))
                throw new AssertionError("Invalid DHCP reply");
            int sum=0;
            for(int i=14;i<34;i+=2) sum+=reply.getShort(i)&65535;
            if(sum%65535!=0) throw new AssertionError("IPv4 checksum");
        }
        request[283]=-1;
        if(Dhcp.answer(request,0)!=null) throw new AssertionError("Malformed options");
        System.out.println("PASS DHCP offers and acknowledgements for 16 addresses");
    }
}
