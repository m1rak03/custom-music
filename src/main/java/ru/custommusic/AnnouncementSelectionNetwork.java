package ru.custommusic;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Chooses existing routes for private or explicitly shared temporary listening mixes. No transfer or playback calls. */
public final class AnnouncementSelectionNetwork {
 private AnnouncementSelectionNetwork(){}
 public static final int QUERY=0,PREVIEW=1,CONFIRM=2,STOP=3,CONFIRM_SHARED=4;
 public static final int PICK=0,REVIEW=1,ACTIVE=2,DENIED=3,ENDED=4,SHARED=5;
 public static final int MAX_SOURCES=16;
 public static Consumer<Reply> client=r->{};
 public record Request(BlockPos pos,UUID device,int menuId,long nonce,long token,int op,int mask,int source) implements CustomPacketPayload {
  public Request{pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(device);
   if(menuId<0||op<0||op>CONFIRM_SHARED||mask<0||mask>65535||source< -1||source>=MAX_SOURCES
     ||op==QUERY&&token!=0||op!=QUERY&&token==0||op!=PREVIEW&&(mask!=0||source!=-1)||op==PREVIEW&&(mask==0||source<0))throw new IllegalArgumentException("Invalid selector request");}
  public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"announcement_select"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,s)->{
   anchor(b,s.pos,s.device,s.menuId,s.nonce,s.token);b.writeByte(s.op);b.writeVarInt(s.mask);b.writeByte(s.source);
  },b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong(),b.readLong(),b.readUnsignedByte(),b.readVarInt(),b.readByte()));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record Point(int x,int y,int z,int kind){
  public Point{if(Math.abs((long)x)>64||Math.abs((long)y)>64||Math.abs((long)z)>64||kind<0||kind>3)throw new IllegalArgumentException("Invalid relative point");}
 }
 public record Reply(BlockPos pos,UUID device,int menuId,long nonce,long token,int phase,int mask,int selected,int excluded,int listeners,List<String> groups,List<Point> sources,List<Point> speakers) implements CustomPacketPayload {
  public Reply{pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(device);groups=List.copyOf(groups);sources=List.copyOf(sources);speakers=List.copyOf(speakers);
   if(menuId<0||token==0||phase<0||phase>SHARED||mask<0||mask>65535||selected< -1||selected>=sources.size()||excluded<0||excluded>256||listeners<0||listeners>AnnouncementAudienceNetwork.MAX_LISTENERS||phase!=SHARED&&listeners!=0||groups.size()>16||sources.size()>MAX_SOURCES||speakers.size()>32||phase==REVIEW&&(selected<0||mask==0||speakers.isEmpty()))throw new IllegalArgumentException("Invalid selector result");
   for(String g:groups)NamedOutputGroups.name(g);
  }
  public static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"announcement_selection"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,s)->{
   anchor(b,s.pos,s.device,s.menuId,s.nonce,s.token);b.writeByte(s.phase);b.writeVarInt(s.mask);b.writeByte(s.selected);b.writeVarInt(s.excluded);b.writeVarInt(s.listeners);
   b.writeVarInt(s.groups.size());for(var g:s.groups)b.writeUtf(g,32);points(b,s.sources);points(b,s.speakers);
  },b->{var p=b.readBlockPos();var id=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong(),token=b.readLong();int phase=b.readUnsignedByte(),mask=b.readVarInt(),source=b.readByte(),excluded=b.readVarInt(),listeners=b.readVarInt();int n=count(b,16);var names=new ArrayList<String>(n);for(int i=0;i<n;i++)names.add(b.readUtf(32));return new Reply(p,id,menu,nonce,token,phase,mask,source,excluded,listeners,names,points(b,MAX_SOURCES),points(b,32));});
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 private static void anchor(RegistryFriendlyByteBuf b,BlockPos pos,UUID id,int m,long nonce,long token){b.writeBlockPos(pos);b.writeUUID(id);b.writeVarInt(m);b.writeLong(nonce);b.writeLong(token);}
 private static int count(RegistryFriendlyByteBuf b,int max){int n=b.readVarInt();if(n<0||n>max)throw new IllegalArgumentException("Invalid list");return n;}
 private static void points(RegistryFriendlyByteBuf b,List<Point> pts){b.writeVarInt(pts.size());for(var p:pts){b.writeByte(p.x);b.writeByte(p.y);b.writeByte(p.z);b.writeByte(p.kind);}}
 private static List<Point> points(RegistryFriendlyByteBuf b,int max){int n=count(b,max);var out=new ArrayList<Point>(n);for(int i=0;i<n;i++)out.add(new Point(b.readByte(),b.readByte(),b.readByte(),b.readUnsignedByte()));return out;}
 private record Source(MediaRouteBinding binding,BlockEntity endpoint,Object epoch,Point point){}
 private record Context(ComputerMenu menu,ComputerEntity anchor,Object power,NamedOutputGroups.Ledger ledger,Map<NamedOutputGroups.Member,SpeakerEntity> speakers,List<Source> sources){}
 private record Preview(int mask,int index,Source source,AnnouncementGroupSelection.Result selection,List<SpeakerEntity> instances){}
 static final class Session{
  final Context ctx;final long token,tick;final Preview preview;
  Session(Context ctx,long token,long tick,Preview preview){this.ctx=ctx;this.token=token;this.tick=tick;this.preview=preview;}
 }
 private static final Map<Object,Long> LAST=new WeakHashMap<>();
 public static void register(RegisterPayloadHandlersEvent event){
  var net=event.registrar("2");net.playToClient(Reply.TYPE,Reply.CODEC,(r,ctx)->ctx.enqueueWork(()->client.accept(r)));
  net.playToServer(Request.TYPE,Request.CODEC,(r,ctx)->{if(!(ctx.player() instanceof ServerPlayer p))return;var menu=p.containerMenu;var connection=p.connection;var level=p.serverLevel();
   ctx.enqueueWork(()->{if(connection==null||p.connection!=connection||p.containerMenu!=menu||p.serverLevel()!=level||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
    long now=SharedPlayback.now();Long prev=LAST.get(connection);if(prev!=null&&now>=prev&&now-prev<300)return;LAST.put(connection,now);
    var result=apply(p,r);if(result!=null)PacketDistributor.sendToPlayer(p,result);
   });});
 }
 public static void send(Request r){PacketDistributor.sendToServer(r);}
 private static Point relative(BlockPos origin,BlockPos pos,int kind){return new Point(pos.getX()-origin.getX(),pos.getY()-origin.getY(),pos.getZ()-origin.getZ(),kind);}
 private static Context capture(ServerPlayer p,Request r){
  if(!p.isAlive()||p.isFakePlayer()||p.isSpectator()||!(p.containerMenu instanceof ComputerMenu m)||m.containerId!=r.menuId||!m.pos.equals(r.pos))return null;
  var level=p.serverLevel();if(!level.hasChunkAt(m.pos)||!level.mayInteract(p,m.pos))return null;
  var a=m.computer();if(a==null||a.getLevel()!=level||a.isRemoved()||!a.id.equals(r.device)||!a.powered||!m.canSettings(p)||!m.canControl(p)||a.owner!=null&&!a.owner.equals(p.getUUID()))return null;
  var ledger=NamedOutputGroupStore.read(p);if(ledger==null)return null;
  var query=new NamedOutputGroupNetwork.Request(m.pos,a.id,m.containerId,r.nonce);
  var map=MediaNetworkMapNetwork.snapshot(p,new MediaNetworkMapNetwork.Request(m.pos,a.id,m.containerId,r.nonce));if(map==null||map.truncated())return null;
  var outputs=new LinkedHashMap<NamedOutputGroups.Member,SpeakerEntity>();
  for(var o:NamedOutputGroupNetwork.visible(p,query,map))if(o.entity() instanceof SpeakerEntity s&&s.enabled&&s.volumePercent>0)outputs.put(o.identity(),s);
  var visibleSources=new HashMap<BlockPos,Integer>();for(var n:map.nodes()){
   int kind=switch(n.kind()){case COMPUTER->0;case DISPLAY->1;case PROJECTOR->2;default->-1;};
   if(kind>=0)visibleSources.put(m.pos.offset(n.x(),n.y(),n.z()),kind);
  }
  var sources=new LinkedHashMap<MediaRouteBinding,Source>();int checked=0;
  for(var pair:outputs.entrySet()){
   var s=pair.getValue();var pos=s.mediaComputer;
   if(pos==null||s.mediaComputerId==null||!"connected".equals(s.mediaState)||!visibleSources.containsKey(pos)||!level.hasChunkAt(pos)||!level.mayInteract(p,pos))continue;
   if(!(level.getBlockEntity(pos) instanceof MultimediaEndpoint ep)||!ep.isPowered()||!ep.deviceId().equals(s.mediaComputerId)||!MediaRouteBinding.permits(ep,p.getUUID()))continue;
   if(ep instanceof DisplayEntity d&&!SharedVideoNetwork.canWatch(p,d))continue;
   var route=MediaRouteBinding.of(level,ep,p.getUUID(),true);
   if(sources.containsKey(route))continue;if(++checked>32)break;
   var epoch=AnnouncementDuckingNetwork.sourceEpoch(p,m,a,route);
   if(epoch!=null&&AnnouncementDuckingNetwork.acceptsSpeaker(p,m,a,route,pair.getKey()))
    sources.put(route,new Source(route,(BlockEntity)ep,epoch,relative(m.pos,pos,visibleSources.get(pos))));
   if(sources.size()>=MAX_SOURCES)break;
  }
  return new Context(m,a,a.groupPowerEpoch(),ledger,Map.copyOf(outputs),List.copyOf(sources.values()));
 }
 private static Preview project(ServerPlayer p,Context c,int mask,int index,Source original){
  if(original==null||index<0||!c.sources.contains(original))return null;
  var selected=AnnouncementGroupSelection.project(c.ledger,mask,c.speakers.keySet());
  if(selected==null||!AnnouncementDuckingNetwork.acceptsSelection(p,c.menu,c.anchor,original.binding,selected.speakers()))return null;
  return new Preview(mask,index,original,selected,selected.speakers().stream().map(c.speakers::get).toList());
 }
 private static Reply publish(ServerPlayer p,Request r,Context c,int phase,Preview preview){
  long token;do{token=ThreadLocalRandom.current().nextLong();}while(token==0||token==r.token);
  c.menu.announcementSelector=new Session(c,token,p.serverLevel().getGameTime(),preview);
  int index=preview==null?-1:c.sources.indexOf(preview.source);
  return new Reply(r.pos,r.device,r.menuId,r.nonce,token,phase,preview==null?0:preview.mask,index,preview==null?0:preview.selection.excluded(),phase==SHARED?Math.max(0,AnnouncementAudienceNetwork.listeners(p)):0,
   c.ledger.groups().stream().map(NamedOutputGroups.Group::name).toList(),c.sources.stream().map(Source::point).toList(),
   preview==null?List.of():preview.instances.stream().map(s->relative(r.pos,s.getBlockPos(),3)).toList());
 }
 public static Reply apply(ServerPlayer p,Request r){
  var c=capture(p,r);if(c==null)return null;var m=c.menu;var old=m.announcementSelector;m.announcementSelector=null;
  if(r.op==QUERY){boolean local=AnnouncementDuckingNetwork.activeScoped(p,m);return publish(p,r,c,local?(AnnouncementAudienceNetwork.listeners(p)>=0?SHARED:ACTIVE):PICK,null);}
  long tick=p.serverLevel().getGameTime();
  if(old==null||old.token!=r.token||old.ctx.menu!=m||old.ctx.anchor!=c.anchor||old.ctx.power!=c.power||tick<old.tick||tick-old.tick>600)return publish(p,r,c,DENIED,null);
  if(r.op==STOP){AnnouncementDuckingNetwork.stopScoped(p,m);return publish(p,r,c,ENDED,null);}
  if(!old.ctx.ledger.equals(c.ledger))return publish(p,r,c,DENIED,null);
  if(r.op==PREVIEW){
   if(r.source>=old.ctx.sources.size())return publish(p,r,c,DENIED,null);var source=old.ctx.sources.get(r.source);
   var prev=project(p,old.ctx,r.mask,r.source,source);var now=project(p,c,r.mask,r.source,source);if(prev==null||!prev.equals(now))return publish(p,r,c,DENIED,null);
   return publish(p,r,c,REVIEW,now);
  }
  var prev=old.preview;if(prev==null||!prev.equals(project(p,c,prev.mask,prev.index,prev.source)))return publish(p,r,c,DENIED,null);
  var ledger=c.ledger;
  boolean active=AnnouncementDuckingNetwork.startScoped(p,m,c.anchor,prev.source.binding,prev.selection.speakers(),()->ledger.equals(NamedOutputGroupStore.read(p)));
  if(r.op==CONFIRM_SHARED&&active){
   if(AnnouncementAudienceNetwork.open(p,m))return publish(p,r,c,SHARED,null);
   AnnouncementDuckingNetwork.stopScoped(p,m);return publish(p,r,c,DENIED,null);
  }
  return publish(p,r,c,active?ACTIVE:DENIED,null);
 }
}
