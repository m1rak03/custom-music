package ru.custommusic;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import ru.custommusic.network.MediaNetworks;
import ru.custommusic.network.WebDisplayNetworks;

/** Explicit media preference selection. No client coordinates or IDs except the open computer anchor.
 * Each step consumes the prior menu-local session; only a fresh, revalidated confirmation writes. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class VirtualSwitchNetwork {
    private VirtualSwitchNetwork(){}
    public static final int MAX_NODES=MediaNetworkMapNetwork.MAX_NODES;
    public static final long TTL_MS=45_000,MIN_REQUEST_MS=400;
    public enum Operation { QUERY, RECEIVER, PREVIEW, CONFIRM }
    public enum Stage { RECEIVER, SOURCE, PREVIEW, APPLIED, REJECTED }
    public enum Kind { COMPUTER, DISPLAY, PROJECTOR, SPEAKER, WEB_DISPLAY }
    public static Consumer<Reply> client=r->{};
    public record Request(BlockPos pos,UUID device,int menuId,long nonce,Operation operation,long token,int handle) implements CustomPacketPayload {
        public Request {
            pos=anchor(pos,device,menuId);Objects.requireNonNull(operation);
            if((operation==Operation.QUERY)!=(token==0)||handle<0||handle>MAX_NODES
                    ||((operation==Operation.RECEIVER||operation==Operation.PREVIEW)!=(handle>0)))
                throw new IllegalArgumentException("Invalid switch request");
        }
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"virtual_switch_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{
            writeAnchor(b,p.pos,p.device,p.menuId,p.nonce);b.writeByte(p.operation.ordinal());b.writeLong(p.token);b.writeVarInt(p.handle);
        },b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong(),readEnum(Operation.values(),b.readUnsignedByte()),b.readLong(),b.readVarInt()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Node(int handle,Kind kind,int x,int y,int z,boolean powered) {
        public Node{
            Objects.requireNonNull(kind);int radius=MediaNetworkMapNetwork.MAX_RADIUS;
            if(handle<1||handle>MAX_NODES||Math.abs((long)x)>radius||Math.abs((long)y)>radius||Math.abs((long)z)>radius)
                throw new IllegalArgumentException("Invalid switch node");
        }
    }
    public record Reply(BlockPos pos,UUID device,int menuId,long nonce,Stage stage,long token,List<Node> nodes,int receiver,int selected,int previous) implements CustomPacketPayload {
        public Reply{
            pos=anchor(pos,device,menuId);Objects.requireNonNull(stage);nodes=List.copyOf(nodes);
            boolean finished=stage==Stage.APPLIED||stage==Stage.REJECTED;
            if(nodes.size()>MAX_NODES||finished!=(token==0)||finished&&(!nodes.isEmpty()||receiver!=0||selected!=0||previous!=0))
                throw new IllegalArgumentException("Invalid switch reply");
            Map<Integer,Node> byHandle=new HashMap<>();Set<BlockPos> positions=new HashSet<>();
            for(var n:nodes)if(byHandle.put(n.handle,n)!=null||!positions.add(new BlockPos(n.x,n.y,n.z)))throw new IllegalArgumentException("Duplicate switch node");
            if(stage==Stage.RECEIVER){
                if(receiver!=0||selected!=0||previous!=0||nodes.stream().anyMatch(n->!receives(n.kind)))throw new IllegalArgumentException("Invalid receiver list");
            }else if(!finished){
                var target=byHandle.get(receiver);if(target==null||!receives(target.kind))throw new IllegalArgumentException("Invalid receiver");
                for(var n:nodes)if(n.handle!=receiver&&(!n.powered||!compatible(target.kind,n.kind)))throw new IllegalArgumentException("Invalid source");
                if(previous!=0&&(previous==receiver||!byHandle.containsKey(previous)))throw new IllegalArgumentException("Invalid previous source");
                if(stage==Stage.SOURCE&&selected!=0||stage==Stage.PREVIEW&&(selected==0||selected==receiver||!byHandle.containsKey(selected)||
                        nodes.size()!=(previous==0||previous==selected?2:3)))throw new IllegalArgumentException("Invalid selection");
            }
        }
        public static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"virtual_switch_reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,p)->{
            writeAnchor(b,p.pos,p.device,p.menuId,p.nonce);b.writeByte(p.stage.ordinal());b.writeLong(p.token);
            b.writeVarInt(p.nodes.size());for(var n:p.nodes){b.writeVarInt(n.handle);b.writeByte(n.kind.ordinal());b.writeByte(n.x);b.writeByte(n.y);b.writeByte(n.z);b.writeBoolean(n.powered);}
            b.writeVarInt(p.receiver);b.writeVarInt(p.selected);b.writeVarInt(p.previous);
        },b->{
            var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong();var stage=readEnum(Stage.values(),b.readUnsignedByte());long token=b.readLong();
            int count=b.readVarInt();if(count<0||count>MAX_NODES)throw new IllegalArgumentException("Invalid switch node count");
            var nodes=new ArrayList<Node>(count);for(int i=0;i<count;i++)nodes.add(new Node(b.readVarInt(),readEnum(Kind.values(),b.readUnsignedByte()),b.readByte(),b.readByte(),b.readByte(),b.readBoolean()));
            return new Reply(pos,device,menu,nonce,stage,token,nodes,b.readVarInt(),b.readVarInt(),b.readVarInt());
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    private static boolean receives(Kind kind){return kind==Kind.SPEAKER||kind==Kind.DISPLAY||kind==Kind.PROJECTOR;}
    private static boolean compatible(Kind receiver,Kind source){
        return receives(receiver)&&(source==Kind.COMPUTER||receiver==Kind.SPEAKER&&(source==Kind.DISPLAY||source==Kind.PROJECTOR||source==Kind.WEB_DISPLAY));
    }
    private static BlockPos anchor(BlockPos p,UUID id,int menu){Objects.requireNonNull(id);if(menu<0)throw new IllegalArgumentException("Invalid switch menu");return Objects.requireNonNull(p).immutable();}
    private static void writeAnchor(RegistryFriendlyByteBuf b,BlockPos p,UUID id,int menu,long nonce){b.writeBlockPos(p);b.writeUUID(id);b.writeVarInt(menu);b.writeLong(nonce);}
    private static <E>E readEnum(E[] values,int index){if(index>=values.length)throw new IllegalArgumentException("Invalid switch enum");return values[index];}
    private static long now(){return System.nanoTime()/1_000_000L;}
    private static final Map<Object,Long> LAST_REQUEST=new WeakHashMap<>();
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,VirtualSwitchNetwork::dispatch);
        registrar.playToClient(Reply.TYPE,Reply.CODEC,(r,c)->c.enqueueWork(()->client.accept(r)));
    }
    private static void dispatch(Request request,IPayloadContext context){
        if(!(context.player() instanceof ServerPlayer p))return;
        var connection=p.connection;var level=p.serverLevel();var menu=p.containerMenu;
        context.enqueueWork(()->{
            if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.containerMenu!=menu||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
            long at=now();Long prior=LAST_REQUEST.get(connection);if(prior!=null&&at-prior<MIN_REQUEST_MS)return;LAST_REQUEST.put(connection,at);
            var reply=execute(p,request);
            if(reply!=null&&p.connection==connection&&p.serverLevel()==level&&p.containerMenu==menu)PacketDistributor.sendToPlayer(p,reply);
        });
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p){LAST_REQUEST.remove(p.connection);if(p.containerMenu instanceof ComputerMenu m)m.virtualSwitchSession=null;}
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){LAST_REQUEST.clear();}
    public static void send(Request request){PacketDistributor.sendToServer(request);}
    private record Prior(UUID preferred,UUID routed,BlockPos routedPos,String status,boolean preferredMode){
        static Prior of(BlockEntity e){
            if(e instanceof DisplayEntity d)return new Prior(d.preferredComputer,d.computerId,d.computer,d.route,false);
            if(e instanceof SpeakerEntity s)return new Prior(s.preferredMedia,s.mediaComputerId,s.mediaComputer,s.mediaState,s.mediaPreferred);
            return null;
        }
    }
    private record Candidate(BlockEntity entity,UUID id,Kind kind,BlockPos relative,boolean powered,Object powerEpoch,Prior prior){
        Node node(int handle){return new Node(handle,kind,relative.getX(),relative.getY(),relative.getZ(),powered);}
    }
    record Session(ServerLevel level,UUID player,ComputerEntity anchor,Object epoch,long token,long created,Stage stage,
                   Map<Integer,Candidate> offered,Candidate receiver,Candidate selected){
        Session{offered=Map.copyOf(offered);}
        boolean valid(ServerPlayer p,Context c,Request request,long time){
            return level==p.serverLevel()&&player.equals(p.getUUID())&&anchor==c.computer&&epoch==c.computer.groupPowerEpoch()
                &&token==request.token&&time-created>=0&&time-created<=TTL_MS;
        }
    }
    private record Context(ComputerMenu menu,ComputerEntity computer,List<Candidate> receivers,List<Candidate> sources){}
    private static boolean directReach(ServerPlayer p,BlockEntity e){
        if(e instanceof SpeakerEntity)return ru.custommusic.compat.MovingAudio.worldPosition(p.level(),p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(p.level(),e.getBlockPos()))<=64;
        var at=e.getBlockPos().getCenter();return p.distanceToSqr(at.x,at.y,at.z)<=64;
    }
    private static BlockEntity present(ServerLevel l,BlockPos p){
        if(!l.hasChunkAt(p))return null;var be=l.getBlockEntity(p);
        return be!=null&&!be.isRemoved()&&be.getLevel()==l&&be.getBlockPos().equals(p)?be:null;
    }
    private static Context context(ServerPlayer p,Request r){
        if(!p.isAlive()||p.isSpectator()||p.isFakePlayer()||!(p.containerMenu instanceof ComputerMenu menu)||menu.containerId!=r.menuId||!menu.pos.equals(r.pos)
            ||!p.serverLevel().hasChunkAt(r.pos)||!p.serverLevel().mayInteract(p,r.pos))return null;
        var l=p.serverLevel();var c=menu.computer();
        if(c==null||c!=present(l,r.pos)||!c.id.equals(r.device)||!menu.canControl(p)||!menu.canSettings(p)||!c.powered){menu.virtualSwitchSession=null;return null;}
        var map=MediaNetworkMapNetwork.snapshot(p,new MediaNetworkMapNetwork.Request(r.pos,r.device,r.menuId,r.nonce));
        var domain=MediaNetworks.switchingDomain(l,r.pos);
        if(map==null||domain.isEmpty()||map.truncated())return new Context(menu,c,List.of(),List.of());
        // Unfiltered internal component is used only to prove unique source identity and
        // capacity. Never disclose hidden coordinates or counts.
        Map<UUID,BlockPos> identities=new HashMap<>();Set<UUID> ambiguous=new HashSet<>();
        for(var pos:domain){
            if(!(present(l,pos) instanceof MultimediaEndpoint source))continue;
            var prior=identities.putIfAbsent(source.deviceId(),source.devicePosition());
            if(prior!=null&&!prior.equals(source.devicePosition()))ambiguous.add(source.deviceId());
        }
        var targets=new ArrayList<Candidate>();var sources=new ArrayList<Candidate>();
        for(var n:map.nodes()){
            var rel=new BlockPos(n.x(),n.y(),n.z());var pos=r.pos.offset(rel);
            if(!domain.contains(pos)||!l.mayInteract(p,pos))continue;
            var entity=present(l,pos);if(entity instanceof ComputerEntity pc&&pc.powered&&pc.canView(p)&&!ambiguous.contains(pc.id)){
                sources.add(new Candidate(pc,pc.id,Kind.COMPUTER,rel,true,pc.groupPowerEpoch(),null));
            }else if(entity instanceof DisplayEntity d&&d.canView(p)){
                var kind=d instanceof ProjectorEntity?Kind.PROJECTOR:Kind.DISPLAY;
                var node=new Candidate(d,d.id,kind,rel,d.enabled,null,Prior.of(d));
                if(d.canSettings(p)&&directReach(p,d)&&!ambiguous.contains(d.id))targets.add(node);
                if(d.enabled&&d.hasSharedVideo()&&!ambiguous.contains(d.id))sources.add(node);
            }else if(entity instanceof SpeakerEntity s&&s.equipment().emits()&&directReach(p,s)){
                targets.add(new Candidate(s,s.placedOutputId(),Kind.SPEAKER,rel,s.enabled,null,Prior.of(s)));
            }else if(entity instanceof WebDisplayEntity w&&w.access.permits(p,w.owner,DeviceAccess.Right.VIEW)&&!ambiguous.contains(w.surface)
                    &&WebDisplayNetworks.stableSwitchController(l,w)){
                sources.add(new Candidate(w,w.surface,Kind.WEB_DISPLAY,rel,true,null,null));
            }
        }
        return new Context(menu,c,List.copyOf(targets),List.copyOf(sources));
    }
    private static List<Candidate> eligible(Context c,Candidate receiver){
        return c.sources.stream().filter(s->s.entity!=receiver.entity&&compatible(receiver.kind,s.kind)
            &&(!(receiver.entity instanceof DisplayEntity d)||s.entity instanceof ComputerEntity pc&&pc.access.permits(d.owner,pc.owner,DeviceAccess.Right.VIEW))).toList();
    }
    private static Reply end(Request r,Stage stage){return new Reply(r.pos,r.device,r.menuId,r.nonce,stage,0,List.of(),0,0,0);}
    private static long token(long old){long n;do{n=ThreadLocalRandom.current().nextLong();}while(n==0||n==old);return n;}
    private static int existing(Candidate target,List<Candidate> options){
        for(int i=0;i<options.size();i++){
            Candidate s=options.get(i);
            if(Objects.equals(target.prior.routed,s.id)&&s.entity.getBlockPos().equals(target.prior.routedPos))return i+2;
        }
        return 0;
    }
    private static Reply offer(ServerPlayer p,Request r,Context c,Stage stage,Candidate receiver,Candidate selected,List<Candidate> options){
        var nodes=new ArrayList<Node>();var handles=new HashMap<Integer,Candidate>();
        if(receiver!=null)nodes.add(receiver.node(1));
        int prev=receiver==null?0:existing(receiver,options), chosen=0;
        for(int i=0;i<options.size();i++){
            Candidate option=options.get(i);int handle=i+(receiver==null?1:2);
            nodes.add(option.node(handle));handles.put(handle,option);if(option.equals(selected))chosen=handle;
        }
        long next=token(r.token);
        c.menu.virtualSwitchSession=new Session(p.serverLevel(),p.getUUID(),c.computer,c.computer.groupPowerEpoch(),next,now(),stage,handles,receiver,selected);
        return new Reply(r.pos,r.device,r.menuId,r.nonce,stage,next,nodes,receiver==null?0:1,chosen,prev);
    }
    /** Public server-thread entry point shared by actual packets and native world tests. */
    public static Reply execute(ServerPlayer p,Request request){
        var c=context(p,request);if(c==null)return null;
        var session=c.menu.virtualSwitchSession;c.menu.virtualSwitchSession=null;
        if(request.operation==Operation.QUERY){
            var options=c.receivers.stream().filter(receiver->!eligible(c,receiver).isEmpty()).toList();
            return offer(p,request,c,Stage.RECEIVER,null,null,options);
        }
        if(session==null||!session.valid(p,c,request,now()))return end(request,Stage.REJECTED);
        if(request.operation==Operation.RECEIVER&&session.stage==Stage.RECEIVER){
            var receiver=session.offered.get(request.handle);
            if(receiver==null||!c.receivers.contains(receiver))return end(request,Stage.REJECTED);
            var options=eligible(c,receiver);if(options.isEmpty())return end(request,Stage.REJECTED);
            return offer(p,request,c,Stage.SOURCE,receiver,null,options);
        }
        var receiver=session.receiver;
        if(receiver==null||!c.receivers.contains(receiver))return end(request,Stage.REJECTED);
        var options=eligible(c,receiver);
        if(request.operation==Operation.PREVIEW&&session.stage==Stage.SOURCE){
            var selected=session.offered.get(request.handle);
            if(selected==null||!options.contains(selected))return end(request,Stage.REJECTED);
            var subset=new ArrayList<Candidate>();subset.add(selected);
            int prior=existing(receiver,options);
            if(prior!=0&&!selected.equals(options.get(prior-2)))subset.add(options.get(prior-2));
            return offer(p,request,c,Stage.PREVIEW,receiver,selected,subset);
        }
        if(request.operation!=Operation.CONFIRM||session.stage!=Stage.PREVIEW||session.selected==null||!options.contains(session.selected))return end(request,Stage.REJECTED);
        var target=receiver.entity;var source=session.selected; // exact live objects, IDs, range, prior route/preferences and compatibility revalidated above.
        if(target instanceof DisplayEntity d){
            if(!source.id.equals(d.preferredComputer)||!source.id.equals(d.computerId)||!source.entity.getBlockPos().equals(d.computer)){
                d.preferredComputer=source.id;MediaNetworks.changed(p.serverLevel(),d.getBlockPos());MediaNetworks.flush(p.serverLevel());d.sync();
            }
        }else if(target instanceof SpeakerEntity s){
            if(!source.id.equals(s.preferredMedia)||!s.mediaPreferred||!source.id.equals(s.mediaComputerId)||!source.entity.getBlockPos().equals(s.mediaComputer)){
                s.preferredMedia=source.id;s.mediaPreferred=true;MediaNetworks.changed(p.serverLevel(),s.getBlockPos());MediaNetworks.flush(p.serverLevel());s.sync();
            }
        }else return end(request,Stage.REJECTED);
        return end(request,Stage.APPLIED);
    }
}
