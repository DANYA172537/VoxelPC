package ua.voxelpc;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

public final class FlashNetwork {
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(
        new ResourceLocation(VoxelPC.ID,"usb"),()->"1","1"::equals,"1"::equals);
    private static final FlashStore STORE=new FlashStore();
    private static final Set<UUID> BUSY=ConcurrentHashMap.newKeySet();
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"VoxelPC USB storage"); t.setDaemon(true); return t;
    });
    private static final Map<UUID,CompletableFuture<Reply>> pending=new ConcurrentHashMap<>();
    private record Request(UUID token,UUID disk,long offset,int size,byte[] data) {}
    private record Reply(UUID token,boolean ok,byte[] data) {}

    static void register() {
        CHANNEL.messageBuilder(Request.class,0,NetworkDirection.PLAY_TO_SERVER)
            .encoder((m,b)->b.writeUUID(m.token).writeUUID(m.disk).writeLong(m.offset).writeInt(m.size).writeBytes(m.data))
            .decoder(b->new Request(b.readUUID(),b.readUUID(),b.readLong(),b.readInt(),payload(b,28672)))
            .consumerNetworkThread((m,c)->{
                var ctx=c.get();
                ctx.setPacketHandled(true);
                ServerPlayer p=ctx.getSender();
                if (p==null || !BUSY.add(p.getUUID())) return;
                if (BUSY.size()>32) { finish(p,m,null); return; }
                ctx.enqueueWork(()->serve(p,m));
            }).add();
        CHANNEL.messageBuilder(Reply.class,1,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((m,b)->b.writeUUID(m.token).writeBoolean(m.ok).writeBytes(m.data))
            .decoder(b->new Reply(b.readUUID(),b.readBoolean(),payload(b,131072)))
            .consumerNetworkThread((m,c)->{
                c.get().setPacketHandled(true);
                var f=pending.get(m.token);
                if (f!=null) f.complete(m);
            }).add();
    }
    private static byte[] payload(FriendlyByteBuf b,int max) {
        if (b.readableBytes()>max) throw new IllegalArgumentException("USB packet too large");
        byte[] data=new byte[b.readableBytes()];
        b.readBytes(data);
        return data;
    }
    private static void serve(ServerPlayer p,Request m) {
        var inv=p.getInventory();
        for (int i=0;p.isAlive() && !p.hasDisconnected() && i<inv.getContainerSize();i++) {
            var item=inv.getItem(i);
            if (!item.is(VoxelPC.USB.get()) || !m.disk.equals(FlashDrive.id(item))) continue;
            long capacity=FlashDrive.bytes(item);
            var path=p.serverLevel().getServer().getWorldPath(LevelResource.ROOT).resolve("voxelpc-usb");
            IO.execute(()->{
                byte[] result=null;
                try { result=STORE.transfer(path,m.disk,capacity,m.offset,m.size,m.data); }
                catch (IOException ignored) {}
                finally { finish(p,m,result); }
            });
            return;
        }
        finish(p,m,null);
    }
    private static void finish(ServerPlayer p,Request m,byte[] data) {
        BUSY.remove(p.getUUID());
        CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Reply(m.token,data!=null,data==null?new byte[0]:data));
    }
    public static byte[] exchange(UUID disk,long offset,int size,byte[] data) throws IOException {
        UUID token=UUID.randomUUID();
        var f=new CompletableFuture<Reply>();
        pending.put(token,f);
        try {
            CHANNEL.sendToServer(new Request(token,disk,offset,size,data));
            Reply reply=f.get(20,TimeUnit.SECONDS);
            if (!reply.ok || reply.data.length!=(data.length==0?size:0)) throw new IOException("USB I/O denied");
            return reply.data;
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            throw new IOException(e);
        } finally { pending.remove(token); }
    }
}
