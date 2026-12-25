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

/** Personal named controls for physically reachable, loaded outputs in the current wired map.
 * Saved coordinates never drive a lookup. Only the live visible projection supplies entities.
 */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class NamedOutputGroupNetwork {
    public static final int MAX_GROUPS=NamedOutputGroups.MAX_GROUPS,MAX_MEMBERS=NamedOutputGroups.MAX_MEMBERS,MAX_NAME=NamedOutputGroups.MAX_NAME;
    public static final int MAX_OUTPUTS=MediaNetworkMapNetwork.MAX_NODES,MAX_HANDLES=MAX_OUTPUTS+MAX_GROUPS*MAX_MEMBERS;
    public static final long TOKEN_TTL_MS=60_000, MIN_REQUEST_MS=500;
    public enum Kind { SPEAKER, DISPLAY, PROJECTOR }
    public enum Operation { CREATE, RENAME, ADD, REMOVE, DELETE, ENABLE, DISABLE }
    public enum Result { READY, OK, STALE, INVALID, LIMIT, UNAVAILABLE, PARTIAL }
    private NamedOutputGroupNetwork(){}
    public static Consumer<Snapshot> client=p->{};

    public record Request(BlockPos pos,UUID device,int menuId,long nonce) implements CustomPacketPayload {
        public Request {pos=anchor(pos,device,menuId);}
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"output_group_query"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of(
            (b,p)->writeAnchor(b,p.pos,p.device,p.menuId,p.nonce),
            b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Intent(BlockPos pos,UUID device,int menuId,long nonce,long token,long revision,Operation operation,UUID groupId,String name,List<Integer> handles) implements CustomPacketPayload {
        public Intent{
            pos=anchor(pos,device,menuId);Objects.requireNonNull(operation);Objects.requireNonNull(name);
            handles=List.copyOf(handles);
            if(token==0||revision<0||name.length()>MAX_NAME||handles.size()>MAX_MEMBERS||new HashSet<>(handles).size()!=handles.size())
                throw new IllegalArgumentException("Invalid group intent");
            for(int handle:handles)checkHandle(handle);
        }
        public static final Type<Intent> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"output_group_intent"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Intent> CODEC=StreamCodec.of((b,p)->{
            writeAnchor(b,p.pos,p.device,p.menuId,p.nonce);b.writeLong(p.token);b.writeLong(p.revision);b.writeByte(p.operation.ordinal());
            b.writeBoolean(p.groupId!=null);if(p.groupId!=null)b.writeUUID(p.groupId);b.writeUtf(p.name,MAX_NAME);b.writeVarInt(p.handles.size());
            for(int handle:p.handles)b.writeVarInt(handle);
        },b->{
            var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong(),token=b.readLong(),revision=b.readLong();
            var op=readEnum(Operation.values(),b.readUnsignedByte());var id=b.readBoolean()?b.readUUID():null;var name=b.readUtf(MAX_NAME);
            int n=count(b,MAX_MEMBERS);var handles=new ArrayList<Integer>(n);for(int i=0;i<n;i++)handles.add(b.readVarInt());
            return new Intent(pos,device,menu,nonce,token,revision,op,id,name,handles);
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Output(int handle,int x,int y,int z,Kind kind,boolean enabled){
        public Output{
            checkHandle(handle);Objects.requireNonNull(kind);
            int r=MediaNetworkMapNetwork.MAX_RADIUS;
            if(x< -r||x>r||y< -r||y>r||z< -r||z>r)throw new IllegalArgumentException("Output outside visible map");
        }
    }
    public record Member(int handle,Kind kind){
        public Member{checkHandle(handle);Objects.requireNonNull(kind);}
    }
    public record Group(UUID id,String name,List<Member> members){
        public Group{
            Objects.requireNonNull(id);name=NamedOutputGroups.name(name);members=List.copyOf(members);
            if(members.size()>MAX_MEMBERS||members.stream().map(Member::handle).distinct().count()!=members.size())throw new IllegalArgumentException("Invalid group members");
        }
    }
    public record Snapshot(BlockPos pos,UUID device,int menuId,long nonce,long token,long revision,Result result,List<Output> outputs,List<Group> groups) implements CustomPacketPayload{
        public Snapshot{
            pos=anchor(pos,device,menuId);Objects.requireNonNull(result);outputs=List.copyOf(outputs);groups=List.copyOf(groups);
            if(revision<0||outputs.size()>MAX_OUTPUTS||groups.size()>MAX_GROUPS||token==0&&(result!=Result.UNAVAILABLE||!outputs.isEmpty()||!groups.isEmpty()))
                throw new IllegalArgumentException("Invalid group snapshot");
            var kinds=new HashMap<Integer,Kind>();var positions=new HashSet<BlockPos>();
            for(var o:outputs)if(kinds.put(o.handle,o.kind)!=null||!positions.add(new BlockPos(o.x,o.y,o.z)))throw new IllegalArgumentException("Duplicate output");
            var ids=new HashSet<UUID>();var names=new HashSet<String>();
            for(var g:groups){
                if(!ids.add(g.id)||!names.add(g.name.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Duplicate group");
                for(var m:g.members){var prior=kinds.putIfAbsent(m.handle,m.kind);if(prior!=null&&prior!=m.kind)throw new IllegalArgumentException("Conflicting member kind");}
            }
        }
        public static final Type<Snapshot> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"output_group_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,p)->{
            writeAnchor(b,p.pos,p.device,p.menuId,p.nonce);b.writeLong(p.token);b.writeLong(p.revision);b.writeByte(p.result.ordinal());
            b.writeVarInt(p.outputs.size());
            for(var o:p.outputs){b.writeVarInt(o.handle);b.writeByte(o.x);b.writeByte(o.y);b.writeByte(o.z);b.writeByte(o.kind.ordinal());b.writeBoolean(o.enabled);}
            b.writeVarInt(p.groups.size());
            for(var g:p.groups){
                b.writeUUID(g.id);b.writeUtf(g.name,MAX_NAME);b.writeVarInt(g.members.size());
                for(var m:g.members){b.writeVarInt(m.handle);b.writeByte(m.kind.ordinal());}
            }
        },b->{
            var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong(),token=b.readLong(),revision=b.readLong();
            var result=readEnum(Result.values(),b.readUnsignedByte());int n=count(b,MAX_OUTPUTS);var outputs=new ArrayList<Output>(n);
            for(int i=0;i<n;i++)outputs.add(new Output(b.readVarInt(),b.readByte(),b.readByte(),b.readByte(),readEnum(Kind.values(),b.readUnsignedByte()),b.readBoolean()));
            n=count(b,MAX_GROUPS);var groups=new ArrayList<Group>(n);
            for(int i=0;i<n;i++){
                var id=b.readUUID();var name=b.readUtf(MAX_NAME);int m=count(b,MAX_MEMBERS);var members=new ArrayList<Member>(m);
                for(int j=0;j<m;j++)members.add(new Member(b.readVarInt(),readEnum(Kind.values(),b.readUnsignedByte())));
                groups.add(new Group(id,name,members));
            }
            return new Snapshot(pos,device,menu,nonce,token,revision,result,outputs,groups);
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    private static BlockPos anchor(BlockPos p,UUID id,int menu){Objects.requireNonNull(id);if(menu<0)throw new IllegalArgumentException("Invalid group menu");return Objects.requireNonNull(p).immutable();}
    private static void writeAnchor(RegistryFriendlyByteBuf b,BlockPos p,UUID id,int menu,long nonce){b.writeBlockPos(p);b.writeUUID(id);b.writeVarInt(menu);b.writeLong(nonce);}
    private static void checkHandle(int handle){if(handle<1||handle>MAX_HANDLES)throw new IllegalArgumentException("Invalid group handle");}
    private static int count(RegistryFriendlyByteBuf b,int max){int n=b.readVarInt();if(n<0||n>max)throw new IllegalArgumentException("Invalid group count");return n;}
    private static <E>E readEnum(E[] values,int n){if(n>=values.length)throw new IllegalArgumentException("Invalid group enum");return values[n];}

    // A session lives on the actual ComputerMenu, not in a global map of players.
    record Session(ServerLevel level,UUID player,UUID device,ComputerEntity computer,Object powerEpoch,long token,long revision,long created,
                   Map<Integer,NamedOutputGroups.Member> members,Set<Integer> visible){
        Session {members=Map.copyOf(members);visible=Set.copyOf(visible);}
        boolean current(ServerPlayer p,Request r,ComputerEntity anchor,long expectedToken,long expectedRevision,long now){
            return level==p.serverLevel()&&player.equals(p.getUUID())&&device.equals(r.device)&&computer==anchor&&powerEpoch==anchor.groupPowerEpoch()&&anchor.powered&&token==expectedToken&&revision==expectedRevision&&now-created>=0&&now-created<=TOKEN_TTL_MS;
        }
    }
    // Weak, connection-scoped rate limit on the logical server thread only.
    private static final Map<Object,Long> LAST_REQUEST=new WeakHashMap<>();
    private static long millis(){return System.nanoTime()/1_000_000L;}
    public static void register(RegisterPayloadHandlersEvent event){
        AnnouncementSelectionNetwork.register(event);
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(r,c)->dispatch(c,p->query(p,r)));
        registrar.playToServer(Intent.TYPE,Intent.CODEC,(r,c)->dispatch(c,p->apply(p,r)));
        registrar.playToClient(Snapshot.TYPE,Snapshot.CODEC,(r,c)->c.enqueueWork(()->client.accept(r)));
    }
    private static void dispatch(IPayloadContext context,java.util.function.Function<ServerPlayer,Snapshot> action){
        if(!(context.player() instanceof ServerPlayer p))return;
        var connection=p.connection;var level=p.serverLevel();var menu=p.containerMenu;
        context.enqueueWork(()->{
            if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.containerMenu!=menu||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
            long now=millis();Long previous=LAST_REQUEST.get(connection);
            if(previous!=null&&now-previous<MIN_REQUEST_MS)return;
            LAST_REQUEST.put(connection,now);
            var snapshot=action.apply(p);
            if(snapshot!=null&&p.connection==connection&&p.serverLevel()==level&&p.containerMenu==menu)PacketDistributor.sendToPlayer(p,snapshot);
        });
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p){LAST_REQUEST.remove(p.connection);if(p.containerMenu instanceof ComputerMenu m)m.outputGroupSession=null;}
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){LAST_REQUEST.clear();}
    public static void send(Request request){PacketDistributor.sendToServer(request);}
    public static void send(Intent intent){PacketDistributor.sendToServer(intent);}

    record VisibleOutput(NamedOutputGroups.Member identity,BlockEntity entity,BlockPos relative,boolean enabled){}
    /** Resolve the authorized, present map and *only then* inspect its selected output entities. */
    static List<VisibleOutput> visible(ServerPlayer p,Request r,MediaNetworkMapNetwork.Snapshot map){
        var level=p.serverLevel();var result=new ArrayList<VisibleOutput>();String dimension=level.dimension().location().toString();
        if(dimension.length()>128)return List.of();
        for(var node:map.nodes()){
            if(node.kind()!=MediaNetworkMapNetwork.Kind.SPEAKER&&node.kind()!=MediaNetworkMapNetwork.Kind.DISPLAY&&node.kind()!=MediaNetworkMapNetwork.Kind.PROJECTOR)continue;
            BlockPos relative=new BlockPos(node.x(),node.y(),node.z()), pos=r.pos.offset(relative);
            if(!level.hasChunkAt(pos)||!level.mayInteract(p,pos))continue;
            var be=level.getBlockEntity(pos);
            if(be==null||be.isRemoved()||be.getLevel()!=level||!be.getBlockPos().equals(pos))continue;
            NamedOutputGroups.Kind kind;UUID id;boolean enabled;
            if(node.kind()==MediaNetworkMapNetwork.Kind.SPEAKER&&be instanceof SpeakerEntity s&&s.equipment().emits()
                    &&ru.custommusic.compat.MovingAudio.worldPosition(level,p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,pos))<=64){
                kind=NamedOutputGroups.Kind.SPEAKER;id=s.placedOutputId();enabled=s.enabled;
            }else if(be instanceof DisplayEntity d&&d.canView(p)&&d.allowed(p)&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64){
                kind=d instanceof ProjectorEntity?NamedOutputGroups.Kind.PROJECTOR:NamedOutputGroups.Kind.DISPLAY;
                if(!kind.name().equals(node.kind().name()))continue;
                id=d.id;enabled=d.enabled;
            }else continue;
            result.add(new VisibleOutput(new NamedOutputGroups.Member(dimension,pos.asLong(),id,kind),be,relative,enabled));
        }
        return result;
    }
    private record Context(ComputerMenu menu,ComputerEntity computer,MediaNetworkMapNetwork.Snapshot map){}
    private static Context context(ServerPlayer p,Request r){
        if(!p.isAlive()||p.isSpectator()||p.isFakePlayer()||!(p.containerMenu instanceof ComputerMenu menu)
            ||!p.serverLevel().hasChunkAt(r.pos)||!p.serverLevel().mayInteract(p,r.pos))return null;
        if(menu.containerId!=r.menuId||!menu.pos.equals(r.pos))return null;
        var anchor=menu.computer();
        if(anchor==null||!anchor.id.equals(r.device)||anchor.isRemoved()||anchor.getLevel()!=p.serverLevel()||!menu.canControl(p))return null;
        if(!anchor.powered){menu.outputGroupSession=null;return null;}
        var map=MediaNetworkMapNetwork.snapshot(p,new MediaNetworkMapNetwork.Request(r.pos,r.device,r.menuId,r.nonce));
        return map==null?null:new Context(menu,anchor,map);
    }
    private static long nextToken(long previous){long token;do{token=ThreadLocalRandom.current().nextLong();}while(token==0||token==previous);return token;}
    private static Snapshot makeSnapshot(ServerPlayer p,Request r,Context c,Result result,NamedOutputGroups.Ledger ledger){
        long previous=c.menu.outputGroupSession==null?0:c.menu.outputGroupSession.token;
        c.menu.outputGroupSession=null;
        if(ledger==null)return new Snapshot(r.pos,r.device,r.menuId,r.nonce,0,0,Result.UNAVAILABLE,List.of(),List.of());
        var ids=new LinkedHashMap<NamedOutputGroups.Member,Integer>();var outputs=new ArrayList<Output>();
        var visible=visible(p,r,c.map);var active=new HashSet<Integer>();
        for(var o:visible){
            int handle=ids.computeIfAbsent(o.identity,k->ids.size()+1);active.add(handle);
            outputs.add(new Output(handle,o.relative.getX(),o.relative.getY(),o.relative.getZ(),Kind.valueOf(o.identity.kind().name()),o.entity instanceof SpeakerEntity s?s.enabled:((DisplayEntity)o.entity).enabled));
        }
        var groups=new ArrayList<Group>();
        for(var g:ledger.groups()){
            var members=new ArrayList<Member>();
            for(var m:g.members()){int handle=ids.computeIfAbsent(m,k->ids.size()+1);members.add(new Member(handle,Kind.valueOf(m.kind().name())));}
            groups.add(new Group(g.id(),g.name(),members));
        }
        var byHandle=new HashMap<Integer,NamedOutputGroups.Member>();ids.forEach((member,handle)->byHandle.put(handle,member));
        long token=nextToken(previous);
        c.menu.outputGroupSession=new Session(p.serverLevel(),p.getUUID(),r.device,c.computer,c.computer.groupPowerEpoch(),token,ledger.revision(),millis(),byHandle,active);
        return new Snapshot(r.pos,r.device,r.menuId,r.nonce,token,ledger.revision(),result,outputs,groups);
    }
    public static Snapshot query(ServerPlayer p,Request r){
        var c=context(p,r);return c==null?null:makeSnapshot(p,r,c,Result.READY,NamedOutputGroupStore.read(p));
    }
    public static Snapshot apply(ServerPlayer p,Intent intent){
        var r=new Request(intent.pos,intent.device,intent.menuId,intent.nonce);var c=context(p,r);if(c==null)return null;
        var ledger=NamedOutputGroupStore.read(p);if(ledger==null)return makeSnapshot(p,r,c,Result.UNAVAILABLE,null);
        var session=c.menu.outputGroupSession;
        if(session==null||!session.current(p,r,c.computer,intent.token,intent.revision,millis())||ledger.revision()!=intent.revision)
            return makeSnapshot(p,r,c,Result.STALE,ledger);
        // Consume the one-time token before any action. New snapshot replaces it.
        c.menu.outputGroupSession=null;
        var current=new HashMap<NamedOutputGroups.Member,VisibleOutput>();
        for(var o:visible(p,r,c.map))current.put(o.identity,o);
        Result result;
        try{
            // Never treat unused fields as additional action parameters.
            boolean creating=intent.operation==Operation.CREATE,renaming=intent.operation==Operation.RENAME;
            boolean selecting=creating||intent.operation==Operation.ADD||intent.operation==Operation.REMOVE;
            if(creating!=(intent.groupId==null)||!creating&&!renaming&&!intent.name.isEmpty()||!selecting&&!intent.handles.isEmpty())
                return makeSnapshot(p,r,c,Result.INVALID,ledger);
            var group=creating?null:ledger.group(intent.groupId);
            if(!creating&&group==null)return makeSnapshot(p,r,c,Result.INVALID,ledger);
            var selected=new ArrayList<NamedOutputGroups.Member>();
            for(int handle:intent.handles){
                var m=session.members.get(handle);
                if(m==null||intent.operation==Operation.REMOVE&&!group.members().contains(m))
                    return makeSnapshot(p,r,c,Result.INVALID,ledger);
                if(intent.operation!=Operation.REMOVE&&(!session.visible.contains(handle)||!current.containsKey(m)))
                    return makeSnapshot(p,r,c,Result.UNAVAILABLE,ledger);
                selected.add(m);
            }
            var after=ledger;
            result=Result.OK;
            switch(intent.operation){
                case CREATE->{
                    if(ledger.groups().size()>=MAX_GROUPS)return makeSnapshot(p,r,c,Result.LIMIT,ledger);
                    after=ledger.replace(null,new NamedOutputGroups.Group(UUID.randomUUID(),intent.name,selected));
                }
                case RENAME->after=ledger.replace(group,new NamedOutputGroups.Group(group.id(),intent.name,group.members()));
                case ADD,REMOVE->{
                    if(selected.isEmpty())return makeSnapshot(p,r,c,Result.INVALID,ledger);
                    var members=new LinkedHashSet<>(group.members());
                    if(intent.operation==Operation.ADD)members.addAll(selected);else members.removeAll(selected);
                    if(members.size()>MAX_MEMBERS)return makeSnapshot(p,r,c,Result.LIMIT,ledger);
                    after=ledger.replace(group,new NamedOutputGroups.Group(group.id(),group.name(),List.copyOf(members)));
                }
                case DELETE->after=ledger.replace(group,null);
                case ENABLE,DISABLE->{
                    int eligible=0;boolean enabled=intent.operation==Operation.ENABLE;
                    var priorVisible=new HashSet<NamedOutputGroups.Member>();
                    for(int handle:session.visible)priorVisible.add(session.members.get(handle));
                    for(var m:group.members()){
                        // Revalidate every target, and never operate a previously hidden member just because it became visible.
                        if(!priorVisible.contains(m))continue;
                        var output=current.get(m);if(output==null)continue;
                        eligible++;
                        if(output.entity instanceof SpeakerEntity s){if(s.enabled!=enabled){s.enabled=enabled;s.sync();}}
                        else if(output.entity instanceof DisplayEntity d){if(d.enabled!=enabled){d.enabled=enabled;d.sync();}}
                    }
                    result=eligible==0?Result.UNAVAILABLE:eligible<group.members().size()?Result.PARTIAL:Result.OK;
                }
            }
            if(after!=ledger){NamedOutputGroupStore.write(p,after);ledger=after;}
        }catch(IllegalArgumentException invalid){result=Result.INVALID;}
        // A new visible map may have been marked dirty by sync (notably projector routing).
        var latest=context(p,r);
        return latest==null?null:makeSnapshot(p,r,latest,result,ledger);
    }
}
