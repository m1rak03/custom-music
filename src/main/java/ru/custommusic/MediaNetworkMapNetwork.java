package ru.custommusic;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import ru.custommusic.network.AudioNetworkConfig;
import ru.custommusic.network.CableGraph;
import ru.custommusic.network.MediaNetworks;
import ru.custommusic.network.MediaTopologyQuery;

/** Current-menu, read-only projection of the loaded, indexed WIRED media network. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class MediaNetworkMapNetwork {
    public static final int MAX_NODES=MediaTopologyQuery.MAX_NODES,MAX_EDGES=MediaTopologyQuery.MAX_EDGES,MAX_RADIUS=64;
    public static final long MIN_REQUEST_MS=1000;
    public enum Kind { COMPUTER,CABLE,DISPLAY,PROJECTOR,SPEAKER,CINEMA,STORAGE,WEB_DISPLAY }
    public enum Status { READY,OFF,CONNECTED,NO_SOURCE,SELECT_SOURCE,PERMISSION,TOO_LARGE,PENDING }
    public record Node(int x,int y,int z,Kind kind,Status status) {
        public Node {
            if(x< -MAX_RADIUS||x>MAX_RADIUS||y< -MAX_RADIUS||y>MAX_RADIUS||z< -MAX_RADIUS||z>MAX_RADIUS)throw new IllegalArgumentException("Map node outside radius");
            Objects.requireNonNull(kind);Objects.requireNonNull(status);
        }
    }
    /** Undirected physical edge between snapshot-local node indexes. */
    public record Edge(int from,int to) {}
    public static Consumer<Snapshot> client=p->{};
    public record Request(BlockPos pos,UUID device,int menuId,long nonce) implements CustomPacketPayload {
        public Request {
            pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(device);
            if(menuId<0)throw new IllegalArgumentException("Invalid map menu");
        }
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"media_map_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of(
            (b,p)->{b.writeBlockPos(p.pos);b.writeUUID(p.device);b.writeVarInt(p.menuId);b.writeLong(p.nonce);},
            b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Snapshot(BlockPos pos,UUID device,int menuId,long nonce,boolean truncated,List<Node> nodes,List<Edge> edges) implements CustomPacketPayload {
        public Snapshot {
            pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(device);
            nodes=List.copyOf(nodes);edges=List.copyOf(edges);
            if(menuId<0||nodes.isEmpty()||nodes.size()>MAX_NODES||edges.size()>MAX_EDGES)throw new IllegalArgumentException("Invalid map bounds");
            Node anchor=nodes.getFirst();
            if(anchor.kind!=Kind.COMPUTER||anchor.x!=0||anchor.y!=0||anchor.z!=0)throw new IllegalArgumentException("Invalid map anchor");
            var positions=new HashSet<BlockPos>();
            for(var node:nodes)if(!positions.add(new BlockPos(node.x,node.y,node.z)))throw new IllegalArgumentException("Duplicate map position");
            var pairs=new HashSet<Edge>();var neighbours=new ArrayList<List<Integer>>(nodes.size());
            for(int i=0;i<nodes.size();i++)neighbours.add(new ArrayList<>());
            for(var edge:edges){
                if(edge.from<0||edge.to>=nodes.size()||edge.from>=edge.to||!pairs.add(edge))throw new IllegalArgumentException("Invalid map edge");
                var a=nodes.get(edge.from);var b=nodes.get(edge.to);
                if(Math.abs(a.x-b.x)+Math.abs(a.y-b.y)+Math.abs(a.z-b.z)!=1||a.kind!=Kind.CABLE&&b.kind!=Kind.CABLE)throw new IllegalArgumentException("Non-wired map edge");
                neighbours.get(edge.from).add(edge.to);neighbours.get(edge.to).add(edge.from);
            }
            var seen=new BitSet(nodes.size());var queue=new ArrayDeque<Integer>();seen.set(0);queue.add(0);
            while(!queue.isEmpty())for(int next:neighbours.get(queue.remove()))if(!seen.get(next)){seen.set(next);queue.add(next);}
            if(seen.cardinality()!=nodes.size())throw new IllegalArgumentException("Disconnected map snapshot");
        }
        public static final Type<Snapshot> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"media_map_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,p)->{
            b.writeBlockPos(p.pos);b.writeUUID(p.device);b.writeVarInt(p.menuId);b.writeLong(p.nonce);b.writeBoolean(p.truncated);
            b.writeVarInt(p.nodes.size());
            for(var n:p.nodes){b.writeByte(n.x);b.writeByte(n.y);b.writeByte(n.z);b.writeByte(n.kind.ordinal());b.writeByte(n.status.ordinal());}
            b.writeVarInt(p.edges.size());for(var e:p.edges){b.writeByte(e.from);b.writeByte(e.to);}
        },b->{
            BlockPos pos=b.readBlockPos();UUID device=b.readUUID();int menuId=b.readVarInt();long nonce=b.readLong();boolean truncated=b.readBoolean();
            int count=b.readVarInt();if(count<1||count>MAX_NODES)throw new IllegalArgumentException("Invalid map node count");
            var nodes=new ArrayList<Node>(count);
            for(int i=0;i<count;i++)nodes.add(new Node(b.readByte(),b.readByte(),b.readByte(),readEnum(Kind.values(),b.readUnsignedByte()),readEnum(Status.values(),b.readUnsignedByte())));
            int links=b.readVarInt();if(links<0||links>MAX_EDGES)throw new IllegalArgumentException("Invalid map edge count");
            var edges=new ArrayList<Edge>(links);for(int i=0;i<links;i++)edges.add(new Edge(b.readUnsignedByte(),b.readUnsignedByte()));
            return new Snapshot(pos,device,menuId,nonce,truncated,nodes,edges);
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    private static <E> E readEnum(E[] values,int ordinal){
        if(ordinal>=values.length)throw new IllegalArgumentException("Invalid map enum");return values[ordinal];
    }

    // Only the logical server thread mutates this weak, connection-scoped throttle.
    private static final Map<Object,Long> LAST_REQUEST=new WeakHashMap<>();
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(r,c)->{
            if(!(c.player() instanceof ServerPlayer p))return;
            var connection=p.connection;var level=p.serverLevel();var menu=p.containerMenu;
            c.enqueueWork(()->{
                // Reject a request queued in a world/menu/connection that has already ended.
                if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.containerMenu!=menu||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
                long now=SharedPlayback.now();Long previous=LAST_REQUEST.get(connection);
                if(previous!=null&&now-previous<MIN_REQUEST_MS)return;
                LAST_REQUEST.put(connection,now);
                var snapshot=snapshot(p,r);
                if(snapshot!=null&&p.connection==connection&&p.serverLevel()==level&&p.containerMenu==menu)PacketDistributor.sendToPlayer(p,snapshot);
            });
        });
        registrar.playToClient(Snapshot.TYPE,Snapshot.CODEC,(r,c)->c.enqueueWork(()->client.accept(r)));
    }
    public static void send(Request request){PacketDistributor.sendToServer(request);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer player)LAST_REQUEST.remove(player.connection);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){LAST_REQUEST.clear();}

    private static boolean within(BlockPos anchor,BlockPos p){
        return Math.abs((long)p.getX()-anchor.getX())<=MAX_RADIUS&&Math.abs((long)p.getY()-anchor.getY())<=MAX_RADIUS&&Math.abs((long)p.getZ()-anchor.getZ())<=MAX_RADIUS;
    }
    private record Visible(Kind kind,CableGraph.Kind graph,BlockEntity entity){}
    private static Visible visible(ServerPlayer player,BlockPos anchor,BlockPos p){
        if(!within(anchor,p))return null;
        var level=player.serverLevel();var graph=MediaNetworks.diagnosticKind(level,p);if(graph==null)return null;
        if(graph==CableGraph.Kind.CABLE)return new Visible(Kind.CABLE,graph,null);
        var be=level.getBlockEntity(p);
        if(be==null||be.isRemoved()||be.getLevel()!=level||!be.getBlockPos().equals(p))return null;
        if(be instanceof ComputerEntity c&&c.canView(player))return new Visible(Kind.COMPUTER,graph,c);
        if(be instanceof DisplayEntity d&&d.canView(player))return new Visible(d instanceof ProjectorEntity?Kind.PROJECTOR:Kind.DISPLAY,graph,d);
        if(be instanceof SpeakerEntity)return new Visible(Kind.SPEAKER,graph,be);
        if(be instanceof CinemaControllerEntity c&&c.allowed(player))return new Visible(Kind.CINEMA,graph,c);
        // Storage port topology is public under the existing storage-menu policy. No file/owner data is returned.
        if(be instanceof ServerStorageEntity)return new Visible(Kind.STORAGE,graph,be);
        if(be instanceof WebDisplayEntity w&&w.access.permits(player,w.owner,DeviceAccess.Right.VIEW))return new Visible(Kind.WEB_DISPLAY,graph,w);
        return null;
    }
    private static List<BlockPos> neighbours(BlockPos pos){
        var result=new ArrayList<BlockPos>(6);for(var direction:Direction.values())result.add(pos.relative(direction));return result;
    }
    private static final Comparator<BlockPos> ORDER=Comparator.comparingInt((BlockPos p)->p.getX()).thenComparingInt(p->p.getY()).thenComparingInt(p->p.getZ());

    /** Public policy entry point used by native tests without a network connection. Null is a silent rejection.
     * Does not flush topology, refresh devices, load chunks, change routes or access any media contents. */
    public static Snapshot snapshot(ServerPlayer player,Request request){
        var level=player.serverLevel();var pos=request.pos;
        if(!player.isAlive()||!(player.containerMenu instanceof ComputerMenu menu)||menu.containerId!=request.menuId||!menu.pos.equals(pos)||!level.hasChunkAt(pos))return null;
        if(!(level.getBlockEntity(pos) instanceof ComputerEntity anchor)||anchor.isRemoved()||anchor.getLevel()!=level||!anchor.id.equals(request.device)||!anchor.canView(player)||menu.computer()!=anchor||!menu.stillValid(player))return null;
        var visible=new HashMap<BlockPos,Visible>();
        var result=MediaTopologyQuery.collect(pos,p->{
            var node=visible(player,pos,p);if(node==null)return null;visible.put(p,node);return node.graph;
        },MediaNetworkMapNetwork::neighbours,ORDER,MAX_NODES,MAX_EDGES);
        // The menu still addresses a valid computer, but its index is dirty or not yet populated.
        if(result.nodes().isEmpty())return new Snapshot(pos,request.device,request.menuId,request.nonce,false,List.of(new Node(0,0,0,Kind.COMPUTER,Status.PENDING)),List.of());
        Map<BlockPos,Visible> selected=new HashMap<>();for(var p:result.nodes())selected.put(p,visible.get(p));
        long cables=selected.values().stream().filter(node->node.kind==Kind.CABLE).count();
        long computers=selected.values().stream().filter(node->node.kind==Kind.COMPUTER).count();
        boolean visibleOverflow=cables>AudioNetworkConfig.CABLES.get()||selected.size()-cables>AudioNetworkConfig.DEVICES.get();
        var nodes=new ArrayList<Node>();
        for(var p:result.nodes()){
            var node=selected.get(p);
            nodes.add(new Node(p.getX()-pos.getX(),p.getY()-pos.getY(),p.getZ()-pos.getZ(),node.kind,status(node,selected,computers,visibleOverflow)));
        }
        var edges=result.edges().stream().map(e->new Edge(e.from(),e.to())).toList();
        return new Snapshot(pos,request.device,request.menuId,request.nonce,result.truncated(),nodes,edges);
    }

    /** Listener-side read-only visible topology, without pretending a recipient has the host's menu.
     * Same bounded projection/ACL as the current map. No positions from it are sent to the listener.
     */
    static Set<BlockPos> announcementVisible(ServerPlayer player,ComputerEntity anchor){
        if(player==null||anchor==null||player.isFakePlayer()||player.isSpectator()||!player.isAlive()||player.serverLevel()!=anchor.getLevel()||anchor.isRemoved()||!anchor.powered||!anchor.canView(player))return Set.of();
        var level=player.serverLevel();var pos=anchor.getBlockPos();
        if(!level.hasChunkAt(pos)||level.getBlockEntity(pos)!=anchor||!level.mayInteract(player,pos)||
          ru.custommusic.compat.MovingAudio.worldPosition(level,player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,pos))>64)return Set.of();
        var seen=new HashMap<BlockPos,Visible>();
        var graph=MediaTopologyQuery.collect(pos,p->{var v=visible(player,pos,p);if(v==null)return null;seen.put(p,v);return v.graph;},MediaNetworkMapNetwork::neighbours,ORDER,MAX_NODES,MAX_EDGES);
        long cables=graph.nodes().stream().filter(p->seen.get(p).kind==Kind.CABLE).count();
        if(graph.truncated()||cables>AudioNetworkConfig.CABLES.get()||graph.nodes().size()-cables>AudioNetworkConfig.DEVICES.get())return Set.of();
        return Set.copyOf(graph.nodes());
    }

    /** Local power and a confirmed, visible destination are affirmative diagnostics. All other
     * statuses are derived solely from the visible projection, never a cached absent/omitted route.
     * A hidden, unloaded or out-of-scope destination is indistinguishable from an absent one.
     */
    private static Status status(Visible node,Map<BlockPos,Visible> selected,long computers,boolean visibleOverflow){
        var be=node.entity;
        if(be instanceof ComputerEntity c)return c.powered?Status.READY:Status.OFF;
        if(be instanceof DisplayEntity d){
            if(!d.enabled)return Status.OFF;
            if(visibleOverflow)return Status.TOO_LARGE;
            if(d.route.equals("connected")){
                var source=source(selected,d.computer,d.computerId);
                if(source instanceof ComputerEntity c)return c.powered?Status.CONNECTED:Status.OFF;
            }
            long permitted=selected.values().stream().filter(v->v.entity instanceof ComputerEntity c&&c.access.permits(d.owner,c.owner,DeviceAccess.Right.VIEW)).count();
            return unresolved(permitted,computers>0&&permitted==0);
        }
        if(be instanceof SpeakerEntity s){
            if(!s.enabled)return Status.OFF;
            if(visibleOverflow)return Status.TOO_LARGE;
            if(s.mediaState.equals("connected")){
                var source=source(selected,s.mediaComputer,s.mediaComputerId);
                if(source!=null)return source.isPowered()?Status.CONNECTED:Status.OFF;
            }
            // Other media source types may also be available; this is a conservative
            // diagnostic of visible computer candidates, not a count of hidden sources.
            return unresolved(computers,false);
        }
        if(be instanceof CinemaControllerEntity c){
            if(visibleOverflow)return Status.TOO_LARGE;
            var target=source(selected,c.target,c.targetId);
            if(target instanceof DisplayEntity d)return d.enabled?Status.CONNECTED:Status.OFF;
            // Do not disclose whether an unshown target was selected.
            return selected.values().stream().anyMatch(v->v.entity instanceof DisplayEntity)?Status.PENDING:Status.NO_SOURCE;
        }
        if(be instanceof WebDisplayEntity w)return w.valid?Status.READY:Status.PENDING;
        return Status.READY; // cable or storage port, not a claim of active playback
    }
    private static Status unresolved(long candidates,boolean visibleDenied){
        if(visibleDenied)return Status.PERMISSION;
        if(candidates==0)return Status.NO_SOURCE;
        if(candidates>=2)return Status.SELECT_SOURCE;
        return Status.PENDING;
    }
    private static MultimediaEndpoint source(Map<BlockPos,Visible> selected,BlockPos pos,UUID id){
        if(pos==null||id==null)return null;
        var found=selected.get(pos);
        if(found!=null&&found.entity instanceof MultimediaEndpoint endpoint&&id.equals(endpoint.deviceId())&&pos.equals(endpoint.devicePosition()))return endpoint;
        // A web wall may expose a visible port rather than its non-port anchor.
        for(var node:selected.values())if(node.entity instanceof WebDisplayEntity wall&&wall.valid&&id.equals(wall.surface)&&pos.equals(wall.anchor))return wall;
        return null;
    }
}
