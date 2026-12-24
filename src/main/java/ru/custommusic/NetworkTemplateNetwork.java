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
import ru.custommusic.NamedOutputGroups.Kind;
import ru.custommusic.NamedOutputGroups.Member;
import ru.custommusic.NetworkTemplates.*;

/** Server-owned preview/confirm for exact currently authorized wired placements. Saved positions never drive lookups. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class NetworkTemplateNetwork {
    public static final long TOKEN_TTL_MS=60_000,MIN_REQUEST_MS=500;
    public static final int MAX_OUTPUTS=MediaNetworkMapNetwork.MAX_NODES;
    public enum Action {CAPTURE,RESTORE,UNDO,DELETE,CONFIRM}
    public enum Result {READY,PREVIEW,OK,NO_CHANGE,STALE,UNAVAILABLE,INVALID,LIMIT,ROLLED_BACK,PARTIAL}
    private NetworkTemplateNetwork(){}
    public static Consumer<Snapshot> client=p->{};

    public record Request(BlockPos pos,UUID device,int menuId,long nonce) implements CustomPacketPayload {
        public Request{pos=anchor(pos,device,menuId);}
        public static final Type<Request> TYPE=new Type<>(id("network_template_query"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of(
            (b,p)->writeAnchor(b,p.pos,p.device,p.menuId,p.nonce),b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Intent(BlockPos pos,UUID device,int menuId,long nonce,long token,long revision,Action action,
                         UUID template,String name,List<Integer> handles) implements CustomPacketPayload{
        public Intent{
            pos=anchor(pos,device,menuId);Objects.requireNonNull(action);Objects.requireNonNull(name);handles=List.copyOf(handles);
            if(token==0||revision<0||name.length()>NetworkTemplates.MAX_NAME||handles.size()>NetworkTemplates.MAX_MEMBERS
                    ||new HashSet<>(handles).size()!=handles.size()||handles.stream().anyMatch(h->h<1||h>MAX_OUTPUTS))throw new IllegalArgumentException("Invalid template intent");
        }
        public static final Type<Intent> TYPE=new Type<>(id("network_template_intent"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Intent> CODEC=StreamCodec.of((b,p)->{
            writeAnchor(b,p.pos,p.device,p.menuId,p.nonce);b.writeLong(p.token);b.writeLong(p.revision);b.writeByte(p.action.ordinal());
            b.writeBoolean(p.template!=null);if(p.template!=null)b.writeUUID(p.template);b.writeUtf(p.name,NetworkTemplates.MAX_NAME);
            b.writeVarInt(p.handles.size());for(int h:p.handles)b.writeVarInt(h);
        },b->{
            var pos=b.readBlockPos();var dev=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong(),token=b.readLong(),rev=b.readLong();
            var action=enumAt(Action.values(),b.readUnsignedByte());var template=b.readBoolean()?b.readUUID():null;var name=b.readUtf(NetworkTemplates.MAX_NAME);
            int count=count(b,NetworkTemplates.MAX_MEMBERS);var handles=new ArrayList<Integer>(count);for(int i=0;i<count;i++)handles.add(b.readVarInt());
            return new Intent(pos,dev,menu,nonce,token,rev,action,template,name,handles);
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Output(int handle,int x,int y,int z,Values settings){
        public Output{
            Objects.requireNonNull(settings);int r=MediaNetworkMapNetwork.MAX_RADIUS;
            if(handle<1||handle>MAX_OUTPUTS||x< -r||x>r||y< -r||y>r||z< -r||z>r)throw new IllegalArgumentException("Invalid visible output");
        }
    }
    public record Summary(UUID id,String name,int total,int matched,boolean sameAnchor){
        public Summary{
            Objects.requireNonNull(id);name=NamedOutputGroups.name(name);
            if(total<1||total>NetworkTemplates.MAX_MEMBERS||matched<0||matched>total||!sameAnchor&&matched!=0)throw new IllegalArgumentException("Invalid template summary");
        }
    }
    public record Row(Output current,Values target){
        public Row{Objects.requireNonNull(current);Objects.requireNonNull(target);if(current.settings.kind()!=target.kind())throw new IllegalArgumentException("Invalid comparison");}
    }
    public record Preview(Action action,String name,int total,List<Row> rows){
        public Preview{
            Objects.requireNonNull(action);name=NamedOutputGroups.name(name);rows=List.copyOf(rows);
            if(action==Action.CONFIRM||total<1||total>NetworkTemplates.MAX_MEMBERS||rows.size()>total
                    ||rows.stream().map(r->r.current.handle).distinct().count()!=rows.size())throw new IllegalArgumentException("Invalid preview");
        }
        public int missing(){return total-rows.size();}
        public boolean confirmable(){return action==Action.DELETE||missing()==0;}
    }
    public record Snapshot(BlockPos pos,UUID device,int menuId,long nonce,long token,long revision,Result result,boolean truncated,
                           int remaining,int previousCount,List<Output> outputs,List<Summary> templates,Preview preview) implements CustomPacketPayload{
        public Snapshot{
            pos=anchor(pos,device,menuId);Objects.requireNonNull(result);outputs=List.copyOf(outputs);templates=List.copyOf(templates);
            if(revision<0||remaining<0||remaining>NetworkTemplates.MAX_TEMPLATES||previousCount<0||previousCount>NetworkTemplates.MAX_MEMBERS
                    ||outputs.size()>MAX_OUTPUTS||templates.size()>NetworkTemplates.MAX_TEMPLATES||remaining+templates.size()>NetworkTemplates.MAX_TEMPLATES
                    ||token==0&&(result!=Result.UNAVAILABLE||!outputs.isEmpty()||!templates.isEmpty()||preview!=null||previousCount!=0)
                    ||(result==Result.PREVIEW)!=(preview!=null))throw new IllegalArgumentException("Invalid template snapshot");
            var handles=new HashMap<Integer,Output>();var points=new HashSet<BlockPos>();var ids=new HashSet<UUID>();
            for(var o:outputs)if(handles.put(o.handle,o)!=null||!points.add(new BlockPos(o.x,o.y,o.z)))throw new IllegalArgumentException("Duplicate output");
            for(var t:templates)if(!ids.add(t.id))throw new IllegalArgumentException("Duplicate template");
            if(preview!=null)for(var row:preview.rows)if(!row.current.equals(handles.get(row.current.handle)))throw new IllegalArgumentException("Preview outside visible outputs");
        }
        public static final Type<Snapshot> TYPE=new Type<>(id("network_template_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,p)->{
            writeAnchor(b,p.pos,p.device,p.menuId,p.nonce);b.writeLong(p.token);b.writeLong(p.revision);b.writeByte(p.result.ordinal());b.writeBoolean(p.truncated);
            b.writeByte(p.remaining);b.writeByte(p.previousCount);b.writeVarInt(p.outputs.size());
            for(var o:p.outputs)writeOutput(b,o);
            b.writeVarInt(p.templates.size());for(var t:p.templates){b.writeUUID(t.id);b.writeUtf(t.name,NetworkTemplates.MAX_NAME);b.writeByte(t.total);b.writeByte(t.matched);b.writeBoolean(t.sameAnchor);}
            b.writeBoolean(p.preview!=null);if(p.preview!=null){var v=p.preview;b.writeByte(v.action.ordinal());b.writeUtf(v.name,NetworkTemplates.MAX_NAME);b.writeByte(v.total);
                b.writeVarInt(v.rows.size());for(var r:v.rows){b.writeVarInt(r.current.handle);writeValues(b,r.target);}}
        },b->{
            var pos=b.readBlockPos();var dev=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong(),token=b.readLong(),revision=b.readLong();
            var result=enumAt(Result.values(),b.readUnsignedByte());boolean truncated=b.readBoolean();int remaining=b.readUnsignedByte(),previous=b.readUnsignedByte();
            int n=count(b,MAX_OUTPUTS);var outputs=new ArrayList<Output>(n);var byHandle=new HashMap<Integer,Output>();
            for(int i=0;i<n;i++){var o=readOutput(b);outputs.add(o);byHandle.put(o.handle,o);}
            int t=count(b,NetworkTemplates.MAX_TEMPLATES);var summaries=new ArrayList<Summary>(t);
            for(int i=0;i<t;i++)summaries.add(new Summary(b.readUUID(),b.readUtf(NetworkTemplates.MAX_NAME),b.readUnsignedByte(),b.readUnsignedByte(),b.readBoolean()));
            Preview preview=null;
            if(b.readBoolean()){
                var action=enumAt(Action.values(),b.readUnsignedByte());String name=b.readUtf(NetworkTemplates.MAX_NAME);int total=b.readUnsignedByte(),m=count(b,NetworkTemplates.MAX_MEMBERS);
                var rows=new ArrayList<Row>(m);for(int i=0;i<m;i++){int h=b.readVarInt();var o=byHandle.get(h);if(o==null)throw new IllegalArgumentException("Missing comparison handle");rows.add(new Row(o,readValues(b)));}
                preview=new Preview(action,name,total,rows);
            }
            return new Snapshot(pos,dev,menu,nonce,token,revision,result,truncated,remaining,previous,outputs,summaries,preview);
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,p);}
    private static BlockPos anchor(BlockPos p,UUID d,int menu){Objects.requireNonNull(d);if(menu<0)throw new IllegalArgumentException("Invalid menu");return Objects.requireNonNull(p).immutable();}
    private static void writeAnchor(RegistryFriendlyByteBuf b,BlockPos p,UUID d,int m,long n){b.writeBlockPos(p);b.writeUUID(d);b.writeVarInt(m);b.writeLong(n);}
    private static int count(RegistryFriendlyByteBuf b,int limit){int n=b.readVarInt();if(n<0||n>limit)throw new IllegalArgumentException("Invalid count");return n;}
    private static <E>E enumAt(E[] values,int n){if(n<0||n>=values.length)throw new IllegalArgumentException("Invalid enum");return values[n];}
    private static void writeValues(RegistryFriendlyByteBuf b,Values v){b.writeByte(v.kind().ordinal());for(int n:v.values())b.writeShort(n);}
    private static Values readValues(RegistryFriendlyByteBuf b){
        var k=enumAt(Kind.values(),b.readUnsignedByte());int n=k==Kind.SPEAKER?6:2;var v=new ArrayList<Integer>(n);for(int i=0;i<n;i++)v.add((int)b.readShort());return new Values(k,v);
    }
    private static void writeOutput(RegistryFriendlyByteBuf b,Output o){b.writeVarInt(o.handle);b.writeByte(o.x);b.writeByte(o.y);b.writeByte(o.z);writeValues(b,o.settings);}
    private static Output readOutput(RegistryFriendlyByteBuf b){return new Output(b.readVarInt(),b.readByte(),b.readByte(),b.readByte(),readValues(b));}

    record Offer(Member identity,Values values){}
    record Plan(Action action,Template target,Map<Member,Values> before){Plan{before=Map.copyOf(before);}}
    record Session(ServerLevel level,UUID player,ComputerEntity pc,Object epoch,long token,long revision,long created,
                   Map<Integer,Offer> offered,Plan plan){
        Session{offered=Map.copyOf(offered);}
        boolean current(ServerPlayer p,Context c,long expectedToken,long expectedRevision){
            long time=now()-created;
            return level==p.serverLevel()&&player.equals(p.getUUID())&&pc==c.pc&&epoch==pc.groupPowerEpoch()
                &&pc.powered&&token==expectedToken&&revision==expectedRevision&&time>=0&&time<=TOKEN_TTL_MS;
        }
    }
    private static final Map<Object,Long> LAST=new WeakHashMap<>();
    private static long now(){return System.nanoTime()/1_000_000L;}
    public static void register(RegisterPayloadHandlersEvent e){
        var registrar=e.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(r,c)->dispatch(c,p->query(p,r)));
        registrar.playToServer(Intent.TYPE,Intent.CODEC,(r,c)->dispatch(c,p->apply(p,r)));
        registrar.playToClient(Snapshot.TYPE,Snapshot.CODEC,(r,c)->c.enqueueWork(()->client.accept(r)));
    }
    private static void dispatch(IPayloadContext c,java.util.function.Function<ServerPlayer,Snapshot> operation){
        if(!(c.player() instanceof ServerPlayer p))return;
        var connection=p.connection;var level=p.serverLevel();var menu=p.containerMenu;
        c.enqueueWork(()->{
            if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.containerMenu!=menu||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
            long time=now();Long old=LAST.get(connection);if(old!=null&&time-old<MIN_REQUEST_MS)return;LAST.put(connection,time);
            var value=operation.apply(p);
            if(value!=null&&p.connection==connection&&p.serverLevel()==level&&p.containerMenu==menu)PacketDistributor.sendToPlayer(p,value);
        });
    }
    public static void send(Request r){PacketDistributor.sendToServer(r);}
    public static void send(Intent i){PacketDistributor.sendToServer(i);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){LAST.remove(p.connection);if(p.containerMenu instanceof ComputerMenu m)m.templateSession=null;}}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){LAST.clear();}

    private record Live(Member identity,BlockEntity entity,Output output){}
    private record Context(ComputerMenu menu,ComputerEntity pc,Anchor anchor,boolean truncated,Map<Member,Live> visible){}
    private static Values read(BlockEntity be,Kind kind){
        if(kind==Kind.SPEAKER&&be instanceof SpeakerEntity s)return new Values(kind,List.of(s.volumePercent,s.bassDb,s.midDb,s.trebleDb,s.cutoff,s.mediaRole.ordinal()));
        if(kind!=Kind.SPEAKER&&be instanceof DisplayEntity d)return new Values(kind,List.of(d.brightness,d.aspect));
        throw new IllegalArgumentException("Wrong device");
    }
    private static void set(BlockEntity be,Values v){
        var n=v.values();
        if(be instanceof SpeakerEntity s&&v.kind()==Kind.SPEAKER){s.volumePercent=n.get(0);s.bassDb=n.get(1);s.midDb=n.get(2);s.trebleDb=n.get(3);s.cutoff=n.get(4);s.mediaRole=AudioChannelRole.values()[n.get(5)];}
        else if(be instanceof DisplayEntity d&&v.kind()!=Kind.SPEAKER){d.brightness=n.get(0);d.aspect=n.get(1);}
        else throw new IllegalArgumentException("Wrong device");
    }
    private static void sync(BlockEntity be){if(be instanceof SpeakerEntity s)s.sync();else if(be instanceof DisplayEntity d)d.sync();}
    private static Context context(ServerPlayer p,Request r){
        var level=p.serverLevel();
        if(!p.isAlive()||p.isSpectator()||p.isFakePlayer()||!(p.containerMenu instanceof ComputerMenu menu)||menu.containerId!=r.menuId
                ||!menu.pos.equals(r.pos)||!level.hasChunkAt(r.pos)||!level.mayInteract(p,r.pos))return null;
        var pc=menu.computer();
        if(pc==null||pc.isRemoved()||pc.getLevel()!=level||!pc.id.equals(r.device)||!menu.canControl(p)||!menu.canSettings(p))return null;
        if(!pc.powered){menu.templateSession=null;return null;}
        var map=MediaNetworkMapNetwork.snapshot(p,new MediaNetworkMapNetwork.Request(r.pos,r.device,r.menuId,r.nonce));
        if(map==null)return null;
        String dimension=level.dimension().location().toString();if(dimension.length()>128)return null;
        var anchor=new Anchor(dimension,r.pos.asLong(),r.device);
        var live=new LinkedHashMap<Member,Live>();
        for(var node:map.nodes()){
            Kind kind=switch(node.kind()){case SPEAKER->Kind.SPEAKER;case DISPLAY->Kind.DISPLAY;case PROJECTOR->Kind.PROJECTOR;default->null;};
            if(kind==null)continue;
            BlockPos pos=r.pos.offset(node.x(),node.y(),node.z());
            if(!level.hasChunkAt(pos)||!level.mayInteract(p,pos))continue;
            var be=level.getBlockEntity(pos);
            if(be==null||be.isRemoved()||be.getLevel()!=level||!be.getBlockPos().equals(pos))continue;
            UUID identity;
            if(kind==Kind.SPEAKER&&be instanceof SpeakerEntity s&&s.equipment().emits()
                    &&ru.custommusic.compat.MovingAudio.worldPosition(level,p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,pos))<=64)identity=s.placedOutputId();
            else if(kind!=Kind.SPEAKER&&be instanceof DisplayEntity d&&(d instanceof ProjectorEntity)==(kind==Kind.PROJECTOR)
                    &&d.canView(p)&&d.allowed(p)&&d.canSettings(p)&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64)identity=d.id;
            else continue;
            try{
                var member=new Member(dimension,pos.asLong(),identity,kind);Values values=read(be,kind);
                live.put(member,new Live(member,be,new Output(live.size()+1,node.x(),node.y(),node.z(),values)));
            }catch(IllegalArgumentException invalid){/* Existing malformed settings are not offered. */}
        }
        return new Context(menu,pc,anchor,map.truncated(),Collections.unmodifiableMap(live));
    }
    private static Snapshot respond(ServerPlayer p,Request r,Context c,Result result,Ledger ledger,Plan plan){
        long last=c.menu.templateSession==null?0:c.menu.templateSession.token;c.menu.templateSession=null;
        if(ledger==null)return new Snapshot(r.pos,r.device,r.menuId,r.nonce,0,0,Result.UNAVAILABLE,false,0,0,List.of(),List.of(),null);
        var offers=new LinkedHashMap<Integer,Offer>();var outputs=new ArrayList<Output>();
        for(var live:c.visible.values()){outputs.add(live.output);offers.put(live.output.handle,new Offer(live.identity,live.output.settings));}
        var summaries=new ArrayList<Summary>();
        for(var t:ledger.templates()){
            boolean same=t.anchor().equals(c.anchor);
            summaries.add(new Summary(t.id(),t.name(),t.entries().size(),same?(int)t.entries().stream().filter(e->c.visible.containsKey(e.identity())).count():0,same));
        }
        var previous=ledger.previous(c.anchor);
        Preview preview=null;
        if(plan!=null){
            var rows=new ArrayList<Row>();
            if(plan.target.anchor().equals(c.anchor))for(var e:plan.target.entries()){
                var value=c.visible.get(e.identity());if(value!=null)rows.add(new Row(value.output,e.values()));
            }
            preview=new Preview(plan.action,plan.target.name(),plan.target.entries().size(),rows);
        }
        long token;do{token=ThreadLocalRandom.current().nextLong();}while(token==0||token==last);
        c.menu.templateSession=new Session(p.serverLevel(),p.getUUID(),c.pc,c.pc.groupPowerEpoch(),token,ledger.revision(),now(),offers,plan);
        return new Snapshot(r.pos,r.device,r.menuId,r.nonce,token,ledger.revision(),result,c.truncated,
            NetworkTemplates.MAX_TEMPLATES-ledger.templates().size(),previous==null?0:previous.entries().size(),outputs,summaries,preview);
    }
    public static Snapshot query(ServerPlayer p,Request r){
        var c=context(p,r);return c==null?null:respond(p,r,c,Result.READY,NetworkTemplateStore.read(p),null);
    }
    private static Plan plan(Action action,Template t,Context c){
        var before=new LinkedHashMap<Member,Values>();
        if(t.anchor().equals(c.anchor))for(var e:t.entries()){var live=c.visible.get(e.identity());if(live!=null)before.put(e.identity(),live.output.settings);}
        return new Plan(action,t,before);
    }
    public static Snapshot apply(ServerPlayer p,Intent i){
        var r=new Request(i.pos,i.device,i.menuId,i.nonce);var c=context(p,r);if(c==null)return null;
        Ledger ledger=NetworkTemplateStore.read(p);if(ledger==null)return respond(p,r,c,Result.UNAVAILABLE,null,null);
        var session=c.menu.templateSession;
        if(session==null||!session.current(p,c,i.token,i.revision)||ledger.revision()!=i.revision)return respond(p,r,c,Result.STALE,ledger,null);
        c.menu.templateSession=null;
        boolean capture=i.action==Action.CAPTURE,named=i.action==Action.RESTORE||i.action==Action.DELETE;
        if(named!=(i.template!=null)||!capture&&(!i.name.isEmpty()||!i.handles.isEmpty())||capture&&i.handles.isEmpty())
            return respond(p,r,c,Result.INVALID,ledger,null);
        try{
            if(i.action==Action.CONFIRM){
                var plan=session.plan;
                if(plan==null)return respond(p,r,c,Result.STALE,ledger,null);
                Result result=confirm(p,c,ledger,plan);
                var latest=context(p,r);
                return latest==null?null:respond(p,r,latest,result,NetworkTemplateStore.read(p),null);
            }
            // Previewing a different operation consumes any previous preview token.
            Template target;
            if(capture){
                if(ledger.templates().size()>=NetworkTemplates.MAX_TEMPLATES)return respond(p,r,c,Result.LIMIT,ledger,null);
                String name=NamedOutputGroups.name(i.name);
                if(ledger.templates(c.anchor).stream().anyMatch(t->t.name().equalsIgnoreCase(name)))return respond(p,r,c,Result.INVALID,ledger,null);
                var entries=new ArrayList<Entry>();
                for(int handle:i.handles){
                    var offered=session.offered.get(handle);if(offered==null)return respond(p,r,c,Result.INVALID,ledger,null);
                    var live=c.visible.get(offered.identity);if(live==null)return respond(p,r,c,Result.UNAVAILABLE,ledger,null);
                    if(!live.output.settings.equals(offered.values))return respond(p,r,c,Result.STALE,ledger,null);
                    entries.add(new Entry(offered.identity,offered.values));
                }
                target=new Template(UUID.randomUUID(),c.anchor,name,entries);
            }else target=i.action==Action.UNDO?ledger.previous(c.anchor):i.action==Action.DELETE?ledger.ownedTemplate(i.template):ledger.template(c.anchor,i.template);
            if(target==null)return respond(p,r,c,Result.UNAVAILABLE,ledger,null);
            return respond(p,r,c,Result.PREVIEW,ledger,plan(i.action,target,c));
        }catch(IllegalArgumentException|ArithmeticException invalid){return respond(p,r,c,Result.INVALID,ledger,null);}
    }
    private static Result confirm(ServerPlayer p,Context c,Ledger ledger,Plan plan){
        var target=plan.target;
        if(plan.action==Action.DELETE){
            // An owner can forget obsolete foreign-anchor templates without reading their positions or applying values.
            if(!target.equals(ledger.ownedTemplate(target.id())))return Result.STALE;
            NetworkTemplateStore.write(p,ledger.delete(target.id()));return Result.OK;
        }
        if(!c.anchor.equals(target.anchor()))return Result.STALE;
        if(plan.before.size()!=target.entries().size())return Result.UNAVAILABLE; // never silently do a partial apply
        var old=new ArrayList<Entry>();
        var changed=new ArrayList<Entry>();
        for(var e:target.entries()){
            var live=c.visible.get(e.identity());if(live==null)return Result.UNAVAILABLE;
            Values current=live.output.settings;
            if(!current.equals(plan.before.get(e.identity())))return Result.STALE;
            if(!current.equals(e.values())){old.add(new Entry(e.identity(),current));changed.add(e);}
        }
        if(plan.action==Action.CAPTURE){
            if(ledger.templates().size()>=NetworkTemplates.MAX_TEMPLATES)return Result.LIMIT;
            NetworkTemplateStore.write(p,ledger.create(target));return Result.OK;
        }
        if(plan.action==Action.RESTORE&&!target.equals(ledger.template(c.anchor,target.id()))||plan.action==Action.UNDO&&!target.equals(ledger.previous(c.anchor)))return Result.STALE;
        if(changed.isEmpty())return Result.NO_CHANGE;
        // Undo addresses only changed original placements; preserve prior settings before any mutation.
        NetworkTemplateStore.write(p,ledger.withPrevious(new Template(UUID.randomUUID(),c.anchor,"previous",old)));
        try{
            for(var e:changed)set(c.visible.get(e.identity()).entity,e.values());
            for(var e:changed)sync(c.visible.get(e.identity()).entity);
            return Result.OK;
        }catch(RuntimeException failure){
            boolean restored=true;
            for(var e:old)try{
                var be=c.visible.get(e.identity()).entity;
                if(be.isRemoved()||be.getLevel()!=p.serverLevel()||!p.serverLevel().hasChunkAt(be.getBlockPos())||p.serverLevel().getBlockEntity(be.getBlockPos())!=be){restored=false;continue;}
                set(be,e.values());sync(be);
            }catch(RuntimeException rollback){restored=false;}
            if(restored){NetworkTemplateStore.write(p,ledger);return Result.ROLLED_BACK;}
            return Result.PARTIAL;
        }
    }
}
