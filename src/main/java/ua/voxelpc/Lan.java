package ua.voxelpc;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.nio.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=VoxelPC.ID)
public final class Lan {
    private static final SimpleChannel NET=NetworkRegistry.newSimpleChannel(
        new ResourceLocation(VoxelPC.ID,"lan"),()->"1","1"::equals,"1"::equals);
    public record Panel(BlockPos pos,String name,String pin,int subnet,boolean owner,String clients) {}
    public record Action(BlockPos pos,int action,String name,String pin,int subnet) {}
    public record Link(UUID pc,long mac,int ip) {}
    private record Data(long mac,byte[] bytes) {}
    public static volatile Link local;
    public static volatile Consumer<byte[]> receiver;
    public static Consumer<Panel> open;
    private static final Map<UUID,Port> ports=new HashMap<>();
    private static final Map<Router.Device,Map<Long,Port>> networks=new IdentityHashMap<>();
    private static final Map<UUID,BlockPos> targets=new HashMap<>();
    private static final Map<UUID,Limiter> limits=new ConcurrentHashMap<>();
    static final class Limiter {
        long window;
        int count;
        synchronized boolean allow() {
            long now=System.nanoTime()/100000000L;
            if (now!=window) { window=now; count=0; }
            return ++count<=48;
        }
    }
    private record Port(ServerPlayer player,Router.Device router,BlockPos tower,Link link,boolean wired) {}
    public static String mac(long n) { return String.format(Locale.ROOT,"02:56:50:%02x:%02x:%02x",(n>>16)&255,(n>>8)&255,n&255); }
    public static String ip(int n) { return "192.168."+((n>>8)&255)+"."+(n&255); }
    static void register() {
        NET.messageBuilder(Panel.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((m,b)->{ b.writeBlockPos(m.pos).writeUtf(m.name).writeUtf(m.pin).writeInt(m.subnet).writeBoolean(m.owner); b.writeUtf(m.clients); })
            .decoder(b->new Panel(b.readBlockPos(),b.readUtf(24),b.readUtf(24),b.readInt(),b.readBoolean(),b.readUtf(2048)))
            .consumerMainThread((m,c)->{ if(open!=null) open.accept(m); }).add();
        NET.messageBuilder(Action.class,1,NetworkDirection.PLAY_TO_SERVER)
            .encoder((m,b)->{ b.writeBlockPos(m.pos).writeInt(m.action); b.writeUtf(m.name).writeUtf(m.pin).writeInt(m.subnet); })
            .decoder(b->new Action(b.readBlockPos(),b.readInt(),b.readUtf(24),b.readUtf(24),b.readInt()))
            .consumerMainThread((m,c)->act(c.get().getSender(),m)).add();
        NET.messageBuilder(Link.class,2,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((m,b)->b.writeUUID(m.pc).writeLong(m.mac).writeInt(m.ip))
            .decoder(b->new Link(b.readUUID(),b.readLong(),b.readInt()))
            .consumerMainThread((m,c)->local=m.mac==0?null:m).add();
        NET.messageBuilder(Data.class,3,NetworkDirection.PLAY_TO_SERVER)
            .encoder((m,b)->{ b.writeLong(m.mac); b.writeByteArray(m.bytes); })
            .decoder(b->new Data(b.readLong(),b.readByteArray(1518)))
            .consumerNetworkThread((m,c)->{
                var ctx=c.get(); ctx.setPacketHandled(true);
                var p=ctx.getSender();
                if(p!=null && limits.computeIfAbsent(p.getUUID(),k->new Limiter()).allow())
                    ctx.enqueueWork(()->route(p,m));
            }).add();
        NET.messageBuilder(Frame.class,4,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((m,b)->{ b.writeLong(m.mac); b.writeByteArray(m.bytes); })
            .decoder(b->new Frame(b.readLong(),b.readByteArray(1518)))
            .consumerNetworkThread((m,c)->{
                c.get().setPacketHandled(true);
                var sink=receiver; var link=local;
                if(sink!=null && link!=null && link.mac==m.mac) sink.accept(m.bytes);
            }).add();
    }
    private record Frame(long mac,byte[] bytes) {}
    public static void action(Action a) { NET.sendToServer(a); }
    public static void send(Link link,byte[] bytes) { if(local==link) NET.sendToServer(new Data(link.mac,bytes)); }
    static void target(ServerPlayer p,BlockPos pos) { targets.put(p.getUUID(),pos.immutable()); }
    static void reply(ServerPlayer p,Object m) { NET.send(PacketDistributor.PLAYER.with(()->p),m); }
    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) {
            removePort(p); targets.remove(p.getUUID()); limits.remove(p.getUUID());
        }
    }
    private static void removePort(ServerPlayer p) {
        Port old=ports.remove(p.getUUID());
        if(old==null) return;
        var segment=networks.get(old.router);
        segment.remove(old.link.mac);
        if(segment.isEmpty()) networks.remove(old.router);
    }
    static void disconnect(ServerPlayer p) {
        removePort(p);
        reply(p,new Link(new UUID(0,0),0,0));
    }
    static void clear(Router.Device d) {
        for(var port:List.copyOf(networks.getOrDefault(d,Map.of()).values())) disconnect(port.player);
    }
    static void show(ServerPlayer p,Router.Device d) {
        boolean owner=p.getUUID().equals(d.owner);
        StringJoiner list=new StringJoiner("\n");
        for(var port:networks.getOrDefault(d,Map.of()).values())
            list.add((port.wired?"LAN ":"WiFi ")+port.player.getGameProfile().getName()+" "+ip(port.link.ip)+" "+mac(port.link.mac));
        reply(p,new Panel(d.getBlockPos(),d.name,owner?d.pin:"",d.subnet,owner,list.toString()));
    }
    private static void act(ServerPlayer p,Action a) {
        if(p==null || !a.pos.closerToCenterThan(p.position(),8) ||
             !(p.level().getBlockEntity(a.pos) instanceof Router.Device d)) return;
        boolean owner=p.getUUID().equals(d.owner);
        if(a.action==0 && owner && !a.name.isBlank() && a.pin.matches("[a-zA-Z0-9]{4,24}") &&
            a.subnet>0 && a.subnet<255 && a.name.chars().noneMatch(Character::isISOControl)) {
            clear(d); d.name=a.name; d.pin=a.pin; d.subnet=a.subnet; d.setChanged(); show(p,d); return;
        }
        if(a.action==3) { disconnect(p); return; }
        boolean wired=a.action==2;
        var cable=p.getMainHandItem();
        if((a.action!=1 && !wired) || (!owner && !a.pin.equals(d.pin)) ||
                (wired && !cable.is(VoxelPC.CABLE.get()))) { warn(p,"denied"); return; }
        var pos=targets.get(p.getUUID());
        if(pos==null || !a.pos.closerThan(pos,wired?64:32) || !p.level().hasChunkAt(pos) ||
            !(p.level().getBlockEntity(pos) instanceof Computer pc) || pc.id()==null) { warn(p,"target"); return; }
        var used=new BitSet();
        for(var port:networks.getOrDefault(d,Map.of()).values()) if(port.player!=p) {
            if(port.link.pc.equals(pc.id())) { warn(p,"occupied"); return; }
            used.set(port.link.ip&255);
        }
        int host=used.nextClearBit(10);
        if(host>=26) { warn(p,"occupied"); return; }
        long mac=0x025650000000L | (long)d.subnet<<8 | host;
        Link link=new Link(pc.id(),mac,0xc0a80000 | d.subnet<<8 | host);
        removePort(p);
        Port port=new Port(p,d,pos,link,wired);
        ports.put(p.getUUID(),port);
        networks.computeIfAbsent(d,key->new HashMap<>()).put(mac,port);
        if(wired && !p.isCreative()) cable.shrink(1);
        reply(p,link);
        p.sendSystemMessage(Component.literal(d.name+" | "+ip(link.ip)+" | "+mac(mac)));
    }
    private static void warn(ServerPlayer p,String key) { p.sendSystemMessage(Component.translatable("voxelpc.lan."+key)); }
    private static boolean valid(Port port) {
        Level level=port.player.level();
        return !port.router.isRemoved() && port.router.getLevel()==level && level.hasChunkAt(port.tower)
            && level.getBlockEntity(port.tower) instanceof Computer pc && port.link.pc.equals(pc.id());
    }
    private static void route(ServerPlayer p,Data m) {
        Port src=ports.get(p.getUUID());
        byte[] f=m.bytes;
        if(src==null || src.player!=p || src.link.mac!=m.mac || f.length<14 || !valid(src)) return;
        ByteBuffer b=ByteBuffer.wrap(f);
        if((b.getLong(4)&0xffffffffffffL)!=m.mac) return;
        long dest=b.getLong(0)>>>16;
        if(f.length>=42 && b.getShort(12)==0x0800 && f[23]==17 && f[14]==0x45) {
            if(b.getShort(34)==67) return;
            if(b.getShort(36)==67) {
                byte[] response=Dhcp.answer(f,src.link.ip);
                if(response!=null) reply(p,new Frame(m.mac,response));
                return;
            }
        }
        var segment=networks.get(src.router);
        if ((f[0]&1)==0) {
            Port dst=segment.get(dest);
            if(dst!=null && dst!=src && valid(dst)) reply(dst.player,new Frame(dst.link.mac,f));
        } else {
            for(var dst:segment.values()) if(dst!=src && valid(dst)) reply(dst.player,new Frame(dst.link.mac,f));
        }
    }
}
