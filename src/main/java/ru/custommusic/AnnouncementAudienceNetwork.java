package ru.custommusic;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Dedicated-server audience leases for the already active host presentation. Consent changes only
 * a recipient's numerical mix; never asks any source to play, transfer or fetch. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class AnnouncementAudienceNetwork {
 private AnnouncementAudienceNetwork(){}
 public static final int QUERY=0,JOIN=1,LEAVE=2,LIST=0,LISTENING=1,DENIED=2,LEFT=3;
 public static final int MAX_EVENTS=AnnouncementConsentBook.MAX_EVENTS,MAX_LISTENERS=AnnouncementConsentBook.MAX_LISTENERS;
 private static final UUID NONE=new UUID(0,0);
 public record Request(long nonce,int action,UUID token) implements CustomPacketPayload{
  public Request{Objects.requireNonNull(token);if(nonce<=0||action<QUERY||action>LEAVE||(action==JOIN)==NONE.equals(token))throw new IllegalArgumentException("Invalid audience intent");}
  public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"announcement_audience_request"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,s)->{b.writeLong(s.nonce);b.writeByte(s.action);b.writeUUID(s.token);},b->new Request(b.readLong(),b.readUnsignedByte(),b.readUUID()));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
  public static Request query(long nonce){return new Request(nonce,QUERY,NONE);}
  public static Request join(long nonce,UUID token){return new Request(nonce,JOIN,token);}
  public static Request leave(long nonce){return new Request(nonce,LEAVE,NONE);}
 }
 public record Invitation(UUID token,String host,int speakers,int remaining){
  public Invitation{Objects.requireNonNull(token);Objects.requireNonNull(host);if(NONE.equals(token)||!host.matches("[A-Za-z0-9_]{1,16}")||speakers<1||speakers>AnnouncementDuckingNetwork.MAX_OUTPUTS||remaining<1||remaining>AnnouncementDuckingNetwork.MAX_TICKS)throw new IllegalArgumentException("Invalid audience invitation");}
 }
 public record Reply(long nonce,int state,List<Invitation> offers) implements CustomPacketPayload{
  public Reply{offers=List.copyOf(offers);if(nonce<=0||state<LIST||state>LEFT||offers.size()>MAX_EVENTS||state!=LIST&&!offers.isEmpty()||offers.stream().map(Invitation::token).distinct().count()!=offers.size())throw new IllegalArgumentException("Invalid audience reply");}
  public static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"announcement_audience_reply"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,r)->{b.writeLong(r.nonce);b.writeByte(r.state);b.writeVarInt(r.offers.size());for(var v:r.offers){b.writeUUID(v.token);b.writeUtf(v.host,16);b.writeByte(v.speakers);b.writeVarInt(v.remaining);}},
   b->{long nonce=b.readLong();int state=b.readUnsignedByte(),n=b.readVarInt();if(n<0||n>MAX_EVENTS)throw new IllegalArgumentException("Too many offers");var out=new ArrayList<Invitation>(n);for(int i=0;i<n;i++)out.add(new Invitation(b.readUUID(),b.readUtf(16),b.readUnsignedByte(),b.readVarInt()));return new Reply(nonce,state,out);});
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 /** Only selected visible output identities. No source path, title, private group labels or route graph. */
 public record Mix(long nonce,String dimension,UUID lease,UUID source,List<AnnouncementDuckingNetwork.Output> outputs,int remaining) implements CustomPacketPayload{
  public Mix{Objects.requireNonNull(dimension);Objects.requireNonNull(lease);outputs=List.copyOf(outputs);
   if(dimension.length()>128||ResourceLocation.tryParse(dimension)==null||remaining<0||remaining>AnnouncementDuckingNetwork.MAX_TICKS||
     (remaining==0)!=(source==null)||(remaining==0)!=outputs.isEmpty()||(remaining==0)!=(nonce==0)||nonce<0||
     outputs.size()>AnnouncementDuckingNetwork.MAX_OUTPUTS||outputs.stream().map(AnnouncementDuckingNetwork.Output::pos).distinct().count()!=outputs.size())throw new IllegalArgumentException("Invalid audience mix");
  }
  public static final Type<Mix> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"announcement_audience_mix"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Mix> CODEC=StreamCodec.of((b,m)->{b.writeLong(m.nonce);b.writeUtf(m.dimension,128);b.writeUUID(m.lease);b.writeVarInt(m.remaining);
   if(m.remaining>0){b.writeUUID(m.source);b.writeVarInt(m.outputs.size());for(var o:m.outputs){b.writeBlockPos(o.pos());b.writeUUID(o.generation());}}},
   b->{long nonce=b.readLong();String dim=b.readUtf(128);UUID lease=b.readUUID();int remaining=b.readVarInt();if(remaining==0)return new Mix(nonce,dim,lease,null,List.of(),0);
    if(remaining<0||remaining>AnnouncementDuckingNetwork.MAX_TICKS)throw new IllegalArgumentException("Invalid expiry");UUID source=b.readUUID();int n=b.readVarInt();if(n<1||n>AnnouncementDuckingNetwork.MAX_OUTPUTS)throw new IllegalArgumentException("Invalid output count");var out=new ArrayList<AnnouncementDuckingNetwork.Output>(n);for(int i=0;i<n;i++)out.add(new AnnouncementDuckingNetwork.Output(b.readBlockPos(),b.readUUID()));return new Mix(nonce,dim,lease,source,out,remaining);});
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public static BiConsumer<Player,Reply> clientReply=(p,r)->{};
 public static BiConsumer<Player,Mix> clientMix=(p,r)->{};
 public static void register(RegisterPayloadHandlersEvent event){
  var net=event.registrar("1");net.playToClient(Reply.TYPE,Reply.CODEC,(r,c)->c.enqueueWork(()->clientReply.accept(c.player(),r)));
  net.playToClient(Mix.TYPE,Mix.CODEC,(r,c)->c.enqueueWork(()->clientMix.accept(c.player(),r)));
  net.playToServer(Request.TYPE,Request.CODEC,(r,c)->{if(!(c.player() instanceof ServerPlayer p))return;var connection=p.connection;var level=p.serverLevel();
   c.enqueueWork(()->{if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
    long now=clock(p);var b=BOOKS.computeIfAbsent(p.server,k->new Book());var last=b.rate.get(p);
    if(r.action!=LEAVE&&(last!=null&&now>=last&&now-last<6||!b.spend(now))){
     PacketDistributor.sendToPlayer(p,new Reply(r.nonce,DENIED,List.of()));return;
    }b.rate.put(p,now);
    var result=apply(p,r,b,now);if(p.connection==connection&&p.serverLevel()==level)PacketDistributor.sendToPlayer(p,result);
   });});
 }
 public static void send(Request r){PacketDistributor.sendToServer(r);}
 private record Projection(String dimension,UUID source,List<AnnouncementDuckingNetwork.Output> outputs){
  Projection{outputs=List.copyOf(outputs);}
 }
 private static final class Book{
  final AnnouncementConsentBook<ServerPlayer,AnnouncementDuckingNetwork.AudienceScope,Projection> rows=new AnnouncementConsentBook<>();
  final Map<ServerPlayer,Long> rate=new IdentityHashMap<>();
  private long budgetAt=Long.MIN_VALUE;private int used;
  // Global expensive-list bound as well as the per-connection cooldown. Leave/revoke never wait.
  boolean spend(long now){if(now!=budgetAt){budgetAt=now;used=0;}return used++<8;}
 }
 private static final Map<MinecraftServer,Book> BOOKS=new IdentityHashMap<>();
 private static long clock(ServerPlayer p){return p.server.getTickCount();}
 private static boolean actor(ServerPlayer p){return p!=null&&!p.isFakePlayer()&&!p.isSpectator()&&p.isAlive()&&!p.hasDisconnected();}
 private static boolean near(ServerPlayer p,BlockPos pos){var level=p.serverLevel();return level.hasChunkAt(pos)&&level.mayInteract(p,pos)&&ru.custommusic.compat.MovingAudio.worldPosition(level,p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,pos))<=64;}
 static boolean open(ServerPlayer host,ComputerMenu menu){
  if(!actor(host))return false;
  var view=AnnouncementDuckingNetwork.audienceView(host,menu);if(view==null)return false;
  var b=BOOKS.computeIfAbsent(host.server,k->new Book());return b.rows.open(host,view.scope(),clock(host),view.remaining())!=null;
 }
 static int listeners(ServerPlayer host){var b=BOOKS.get(host.server);if(b==null)return -1;var event=b.rows.event(host);return event!=null&&event.live(clock(host))?b.rows.count(event):-1;}
 private static AnnouncementDuckingNetwork.AudienceScope current(AnnouncementConsentBook.Event<ServerPlayer,AnnouncementDuckingNetwork.AudienceScope> event,long now){
  if(!event.live(now)||!actor(event.host()))return null;var old=event.scope();var live=AnnouncementDuckingNetwork.audienceView(event.host(),old.menu());
  return live!=null&&old.equals(live.scope())?old:null;
 }
 private static Projection project(ServerPlayer p,AnnouncementDuckingNetwork.AudienceScope scope){
  if(scope==null||!actor(p)||p.serverLevel()!=scope.level()||AnnouncementDuckingNetwork.personalActive(p))return null;
  var level=p.serverLevel();var endpoint=scope.endpoint();var binding=scope.source();
  if(!near(p,scope.anchor().getBlockPos())||!near(p,binding.pos())||!MediaRouteBinding.permits(endpoint,p.getUUID())||!endpoint.isPowered())return null;
  if(endpoint instanceof DisplayEntity d&&(!SharedVideoNetwork.canWatch(p,d)||d.sharedVideo.mode()!=SharedPlayback.PLAYING||d.sharedVideo.muted()))return null;
  if(endpoint instanceof ComputerEntity c&&(!c.presenting||!c.canView(p)))return null;
  var visible=MediaNetworkMapNetwork.announcementVisible(p,scope.anchor());
  if(!visible.contains(binding.pos()))return null;
  var outputs=new ArrayList<AnnouncementDuckingNetwork.Output>();boolean carries=false;
  for(var o:scope.outputs()){
   var speaker=o.entity();var pos=speaker.getBlockPos();
   if(!visible.contains(pos)||!near(p,pos)||speaker.isRemoved()||speaker.getLevel()!=level||level.getBlockEntity(pos)!=speaker||!speaker.enabled||!speaker.equipment().emits()||
     speaker.volumePercent<=0||!speaker.placedOutputId().equals(o.member().id())||!speaker.voiceGeneration().equals(o.generation()))continue;
   outputs.add(new AnnouncementDuckingNetwork.Output(pos,o.generation()));carries|=o.routed();
  }
  if(!carries||outputs.isEmpty())return null;
  return new Projection(level.dimension().location().toString(),binding.id(),outputs);
 }
 private static void sendMix(ServerPlayer p,Mix state){if(p.connection!=null&&p.server.getPlayerList().getPlayer(p.getUUID())==p)PacketDistributor.sendToPlayer(p,state);}
 private static void stop(AnnouncementConsentBook.Listener<ServerPlayer,AnnouncementDuckingNetwork.AudienceScope,Projection> row){
  if(row!=null)sendMix(row.actor(),new Mix(0,row.projection().dimension(),row.lease(),null,List.of(),0));
 }
 static void leave(ServerPlayer p){var b=BOOKS.get(p.server);if(b!=null)stop(b.rows.leave(p));}
 static void hostEnded(ServerPlayer p){var b=BOOKS.get(p.server);if(b!=null)for(var guest:b.rows.close(p))stop(guest);}
 /** Real packet-policy entry point exercised by server tests with inert metadata and no clients. */
 static Reply apply(ServerPlayer p,Request r){
  return apply(p,r,BOOKS.computeIfAbsent(p.server,k->new Book()),clock(p));
 }
 private static Reply apply(ServerPlayer p,Request r,Book b,long now){
  if(r.action==LEAVE){stop(b.rows.leave(p));return new Reply(r.nonce,LEFT,List.of());}
  if(!actor(p)||AnnouncementDuckingNetwork.personalActive(p))return new Reply(r.nonce,DENIED,List.of());
  // Any prior grant must still be eligible at query time; a new request never refreshes TTL.
  var existing=b.rows.listener(p);
  if(existing!=null){
   if(!existing.projection().equals(project(p,current(existing.event(),now)))){stop(b.rows.leave(p));}
   else return new Reply(r.nonce,r.action==QUERY?LISTENING:DENIED,List.of());
  }
  if(r.action==QUERY){
   var offers=b.rows.offer(p,now,e->project(p,current(e,now)));var reply=new ArrayList<Invitation>();
   for(var o:offers){var name=o.event().host().getGameProfile().getName();if(name==null||!name.matches("[A-Za-z0-9_]{1,16}"))continue;reply.add(new Invitation(o.token(),name,o.projection().outputs().size(),(int)(o.event().end()-now)));}
   return new Reply(r.nonce,LIST,reply);
  }
  var grant=b.rows.join(p,r.token,now,e->project(p,current(e,now)));if(grant==null)return new Reply(r.nonce,DENIED,List.of());
  var shape=grant.projection();sendMix(p,new Mix(r.nonce,shape.dimension(),grant.lease(),shape.source(),shape.outputs(),(int)(grant.event().end()-now)));
  return new Reply(r.nonce,LISTENING,List.of());
 }
 static boolean listening(ServerPlayer p){var b=BOOKS.get(p.server);return b!=null&&b.rows.listener(p)!=null;}
 static void advance(MinecraftServer server,long now){
  var b=BOOKS.get(server);if(b==null)return;b.rows.pruneOffers(now);
  // Immediate lifetime/identity check; full bounded topology validation once per five ticks.
  boolean topology=now%5==0;var views=new IdentityHashMap<AnnouncementConsentBook.Event<ServerPlayer,AnnouncementDuckingNetwork.AudienceScope>,AnnouncementDuckingNetwork.AudienceScope>();
  for(var event:b.rows.events()){
   boolean expire=!event.live(now)||!actor(event.host())||event.host().serverLevel()!=event.scope().level();
   if(!expire&&topology){var scope=current(event,now);if(scope==null)expire=true;else views.put(event,scope);}
   if(expire)for(var guest:b.rows.close(event.host()))stop(guest);
  }
  for(var member:b.rows.listeners()){
   var p=member.actor();if(!actor(p)||!member.event().live(now)||p.serverLevel()!=member.event().scope().level()||
       topology&&!member.projection().equals(project(p,views.get(member.event()))))stop(b.rows.leave(p));
  }
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){advance(e.getServer(),e.getServer().getTickCount());}
 private static void depart(ServerPlayer p){var b=BOOKS.get(p.server);if(b==null)return;leave(p);hostEnded(p);b.rate.remove(p);}
 @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)depart(p);}
 @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)depart(p);}
 @SubscribeEvent public static void unload(LevelEvent.Unload e){if(!(e.getLevel() instanceof ServerLevel l))return;var b=BOOKS.get(l.getServer());if(b==null)return;
  for(var event:b.rows.events())if(event.scope().level()==l)for(var guest:b.rows.close(event.host()))stop(guest);
  for(var guest:b.rows.listeners())if(guest.actor().serverLevel()==l)stop(b.rows.leave(guest.actor()));
 }
 @SubscribeEvent public static void stopped(ServerStoppedEvent e){BOOKS.remove(e.getServer());}
}
