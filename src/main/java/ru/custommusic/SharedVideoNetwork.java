package ru.custommusic;

import java.util.*;
import java.util.function.Consumer;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.media.ServerMediaLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Only bounded control/state payloads cross Minecraft networking; clients fetch the URL themselves. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class SharedVideoNetwork {
 public static final int WATCH=0,SOURCE=1,PLAY=2,PAUSE=3,STOP=4,SEEK=5,CLEAR=6,LEAVE=7,LIBRARY=8,DURATION=9,TRACK=10,ENQUEUE=11,REMOVE_QUEUE=12,CLEAR_QUEUE=13,NEXT=14,QUEUE=15,SET_LOOP=16,SET_MUTED=17,CHANNEL=18,RESUME_LIBRARY=19;
 public static Consumer<State> client=p->{};
 public record Request(BlockPos pos,UUID device,UUID session,long revision,int action,String url,long position,long nonce) implements CustomPacketPayload {
  public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"video_control"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.pos);b.writeUUID(p.device);b.writeUUID(p.session);b.writeLong(p.revision);b.writeVarInt(p.action);b.writeUtf(p.url,2048);b.writeLong(p.position);b.writeLong(p.nonce);},b->new Request(b.readBlockPos(),b.readUUID(),b.readUUID(),b.readLong(),b.readVarInt(),b.readUtf(2048),b.readLong(),b.readLong()));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record State(String dimension,BlockPos pos,UUID device,UUID session,long revision,String url,String source,int mode,int track,long position,long nonce,boolean loop,boolean muted,String error) implements CustomPacketPayload {
  public static final Type<State> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"video_state"));
  public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.of((b,p)->{b.writeUtf(p.dimension,256);b.writeBlockPos(p.pos);b.writeUUID(p.device);b.writeUUID(p.session);b.writeLong(p.revision);b.writeUtf(p.url,2048);b.writeUtf(p.source,2048);b.writeVarInt(p.mode);b.writeVarInt(p.track);b.writeLong(p.position);b.writeLong(p.nonce);b.writeBoolean(p.loop);b.writeBoolean(p.muted);b.writeUtf(p.error,64);},b->new State(b.readUtf(256),b.readBlockPos(),b.readUUID(),b.readUUID(),b.readLong(),b.readUtf(2048),b.readUtf(2048),b.readVarInt(),b.readVarInt(),b.readLong(),b.readLong(),b.readBoolean(),b.readBoolean(),b.readUtf(64)));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 private static final VideoWatchRegistry<ServerLevel,BlockPos> WATCHERS=new VideoWatchRegistry<>((level,device,viewer)->{
  var service=ru.custommusic.media.ServerMediaLibrary.service(level.getServer());if(service!=null)service.revoke(device,viewer);
 });
 private static final Map<ServerLevel,Map<BlockPos,UUID>> CHECKPOINTS=new IdentityHashMap<>();
 private static final Map<UUID,long[]> RATE=new HashMap<>();
 private static final Map<ServerLevel,Map<UUID,Long>> LAST_VIEWER=new IdentityHashMap<>();
 public static void register(RegisterPayloadHandlersEvent e){var r=e.registrar("6");r.playToServer(Request.TYPE,Request.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)handle(sp,p);}));r.playToClient(State.TYPE,State.CODEC,(p,c)->c.enqueueWork(()->client.accept(p)));r.playToClient(VideoQueuePayload.TYPE,VideoQueuePayload.CODEC,(p,c)->c.enqueueWork(()->VideoQueuePayload.client.accept(p)));r.playToClient(MediaCatalogPayload.TYPE,MediaCatalogPayload.CODEC,(p,c)->c.enqueueWork(()->MediaCatalogPayload.client.accept(p)));}
 public static void send(Request p){PacketDistributor.sendToServer(p);}
 public static DisplayEntity device(ServerPlayer p,BlockPos pos,UUID id){var l=p.serverLevel();return l.hasChunkAt(pos)&&l.getBlockEntity(pos) instanceof DisplayEntity d&&id.equals(d.id)?d:null;}
 private static boolean viewable(ServerPlayer p,DisplayEntity d){
  return p.isAlive()&&p.level()==d.getLevel()&&d.enabled&&d.canView(p)&&p.distanceToSqr(d.getBlockPos().getCenter())<=128*128;
 }
 private static boolean poweredRoute(ServerPlayer p,DisplayEntity d){
  var l=p.serverLevel();return d.computer!=null&&d.computerId!=null&&d.route.equals("connected")&&l.hasChunkAt(d.computer)&&l.getBlockEntity(d.computer) instanceof ComputerEntity c&&c.id.equals(d.computerId)&&c.powered;
 }
 public static boolean canWatch(ServerPlayer p,DisplayEntity d){
  if(!viewable(p,d))return false;
  if(CinemaMirrors.active(d))return CinemaMirrors.sample(d,p,CinemaMirrors.catalog(p.serverLevel()),SharedPlayback.now())!=null;
  if(DisplayType.of(d.getBlockState())==DisplayType.CHANNELS&&TvCountryGuide.isKnownStream(d.sharedVideo.url()))return true;
  var asset=MediaCatalog.asset(d.sharedVideo.url());return poweredRoute(p,d)&&(asset==null||ru.custommusic.media.ServerMediaLibrary.allowed(p,asset));
 }
 private static boolean currentMenu(ServerPlayer p,DisplayEntity d,int action){return p.containerMenu instanceof DisplayMenu m&&m.stillValid(p)&&m.display()==d||p.containerMenu instanceof ProjectorMenu projectorMenu&&projectorMenu.stillValid(p)&&projectorMenu.projector()==d||p.containerMenu instanceof CinemaControllerMenu cinema&&cinema.authorizesPlaybackButton(p,action)&&cinema.controller().target()==d&&cinema.controller().connected();}
 /** Public pure-policy entry point also exercised by server tests without a network connection. */
 public static String apply(ServerPlayer p,DisplayEntity d,Request r,long now){
  if(CinemaMirrors.active(d))return "permission";
  if(r.action==RESUME_LIBRARY){
   var service=ru.custommusic.media.ServerMediaLibrary.service(p.server);
   return resumeLibrary(p,d,r,now,service==null?Map.of():service.catalog(),ru.custommusic.network.AudioNetworkConfig.VIDEO_SESSIONS.get());
  }
  if(!r.device.equals(d.id)||!currentMenu(p,d,r.action))return "menu";
  if((r.action==SOURCE||r.action==CLEAR||r.action==ENQUEUE||r.action==REMOVE_QUEUE||r.action==CLEAR_QUEUE)?!d.canSettings(p):!d.allowed(p))return "permission";
  var s=d.sharedVideo;
  // Channel selection is validated against the server's own curated catalogue, not a client URL.
  // No watch/revision lease is required when the player is already editing this TV's menu.
  if(r.action==CHANNEL){
   if(!d.canSettings(p)||DisplayType.of(d.getBlockState())!=DisplayType.CHANNELS)return "permission";
   if(r.position<0||r.position>Integer.MAX_VALUE)return "channel";
   var picked=TvCountryGuide.find(r.url,(int)r.position);
   if(picked==null||!picked.playable())return "channel";
   if(s.mode()!=SharedPlayback.PLAYING&&playing(p.serverLevel())>=ru.custommusic.network.AudioNetworkConfig.VIDEO_SESSIONS.get())return "limit";
   d.selectOfficialChannel(r.url,(int)r.position);
   if(!s.source(picked.directStream(),now)||!s.command(SharedPlayback.PLAYING,0,now))return "url";
   ru.custommusic.media.ServerMediaLibrary.revokeDevice(d);
   ru.custommusic.network.MediaNetworks.changed(d.getLevel(),d.getBlockPos());
   d.sharedActive=true;d.sync();return "";
  }
  if(!s.session().equals(r.session)||s.revision()!=r.revision)return "stale";
  if(r.action==SOURCE){var asset=ru.custommusic.media.MediaCatalog.asset(r.url);if(asset!=null&&!ru.custommusic.media.ServerMediaLibrary.allowed(p,asset))return "library";if(!s.source(ru.custommusic.media.MediaLink.unwrap(r.url),now))return "url";long metadata=ru.custommusic.media.ServerMediaLibrary.duration(p.server,r.url);if(metadata>0)s.duration(metadata);}
  else if(r.action==CLEAR)s.clear(now);
  else if(r.action==ENQUEUE){var asset=ru.custommusic.media.MediaCatalog.asset(r.url);if(asset!=null&&!ru.custommusic.media.ServerMediaLibrary.allowed(p,asset))return "library";if(!s.enqueue(ru.custommusic.media.MediaLink.unwrap(r.url)))return "queue_limit";}
  else if(r.action==REMOVE_QUEUE){if(r.position<0||r.position>31||!s.removeQueued((int)r.position))return "command";}
  else if(r.action==CLEAR_QUEUE)s.clearQueue();
  else {if(!canWatch(p,d))return "signal";if((r.action==PLAY||r.action==NEXT)&&s.mode()!=SharedPlayback.PLAYING&&d.getLevel() instanceof ServerLevel l&&playing(l)>=ru.custommusic.network.AudioNetworkConfig.VIDEO_SESSIONS.get())return "limit";if(r.action==NEXT&&!s.queue().isEmpty()){var asset=ru.custommusic.media.MediaCatalog.asset(s.queue().getFirst());if(asset!=null&&!ru.custommusic.media.ServerMediaLibrary.allowed(p,asset))return "library";}boolean ok=switch(r.action){case NEXT->s.next(now);case PLAY->s.command(SharedPlayback.PLAYING,s.position(now),now);case PAUSE->s.command(SharedPlayback.PAUSED,s.position(now),now);case STOP->s.command(SharedPlayback.STOPPED,0,now);case SEEK->s.command(s.mode(),r.position,now);case TRACK->r.position>=0&&r.position<32&&s.track((int)r.position);case SET_LOOP->(r.position==0||r.position==1)&&s.setLoop(r.position==1);case SET_MUTED->(r.position==0||r.position==1)&&s.setMuted(r.position==1);default->false;};if(!ok)return "command";}
  if(r.action==SOURCE||r.action==CLEAR||r.action==NEXT){ru.custommusic.media.ServerMediaLibrary.revokeDevice(d);ru.custommusic.network.MediaNetworks.changed(d.getLevel(),d.getBlockPos());}d.sharedActive=s.configured();d.sync();return "";
 }
 /** The saved position is advisory; only an explicit, authorized menu command may seek a shared screen.
  * Trusted in-process policy entry point accepts synthetic catalogue snapshots/session caps for game tests.
  * Network callers always go through apply(), which supplies the actual service catalogue and configuration.
  * No source, queue, revision or grant is touched on rejection.
  */
 public static String resumeLibrary(ServerPlayer p,DisplayEntity d,Request r,long now,Map<UUID,MediaCatalog.Entry> catalog,int sessionLimit){
  if(r.action!=RESUME_LIBRARY)return "command";if(CinemaMirrors.active(d))return "permission";
  if(!r.device.equals(d.id)||!r.pos.equals(d.getBlockPos())||!currentMenu(p,d,r.action))return "menu";
  if(!d.canSettings(p)||!d.allowed(p))return "permission";
  var s=d.sharedVideo;
  if(!s.session().equals(r.session)||s.revision()!=r.revision)return "stale";
  var asset=MediaCatalog.asset(r.url);var entry=asset==null?null:catalog.get(asset);
  if(entry==null||!entry.allowed(p.getUUID(),p.hasPermissions(2)))return "library";
  long duration=entry.durationMs();
  if(duration<0||duration>SharedPlayback.MAX_POSITION||r.position<0||r.position>SharedPlayback.MAX_POSITION||(duration>0&&r.position>=duration))return "command";
  // Check the target, not the previous source's ACL or the TV channel route shortcut.
  if(!viewable(p,d)||!poweredRoute(p,d))return "signal";
  if(s.mode()!=SharedPlayback.PLAYING&&playing(p.serverLevel())>=sessionLimit)return "limit";
  // Every condition needed by source(), duration() and command() is now verified.
  // This runs on the server thread, with no publication or callback between mutations.
  if(!s.source(r.url,now))return "url";
  if(duration>0)s.duration(duration);
  s.command(SharedPlayback.PLAYING,r.position,now);
  ru.custommusic.media.ServerMediaLibrary.revokeDevice(d);
  ru.custommusic.network.MediaNetworks.changed(d.getLevel(),d.getBlockPos());
  d.sharedActive=true;d.sync();return "";
 }

 /** Trusted in-process policy entry point. A non-current menu receives no catalogue,
  * even if its requested device still exists. Network callers use the actual service catalogue. */
 public static MediaCatalogPayload catalogPage(ServerPlayer p,DisplayEntity d,Request r,Map<UUID,MediaCatalog.Entry> catalog){
  if(r.action!=LIBRARY||!r.device.equals(d.id)||!r.pos.equals(d.getBlockPos())||!currentMenu(p,d,r.action))return null;
  if(catalog==null)return new MediaCatalogPayload(d.id,0,0,List.of(),"library",r.nonce);
  LibraryBrowseQuery.Page page;
  try{page=LibraryBrowseQuery.decode(r.url).page(catalog.values(),p.getUUID(),p.hasPermissions(2),r.position);}
  catch(IllegalArgumentException invalid){return new MediaCatalogPayload(d.id,0,0,List.of(),"command",r.nonce);}
  var entries=page.entries().stream().map(entry->new MediaCatalogPayload.Entry(entry.id(),entry.title())).toList();
  return new MediaCatalogPayload(d.id,page.offset(),page.total(),entries,"",r.nonce);
 }
 public static State snapshot(ServerPlayer p,DisplayEntity d,long nonce,String error,long now){
  if(CinemaMirrors.active(d)){var sample=CinemaMirrors.sample(d,p,CinemaMirrors.catalog(p.serverLevel()),now);
   if(sample==null){ServerMediaLibrary.revoke(p,d.id);return denied(p,d,nonce,error.isEmpty()?"signal":error);}
   String resolved=ServerMediaLibrary.resolve(p,d,sample.source());if(resolved.isEmpty()){ServerMediaLibrary.revoke(p,d.id);return denied(p,d,nonce,error.isEmpty()?"library":error);}
   return new State(p.serverLevel().dimension().location().toString(),d.getBlockPos(),d.id,sample.session(),sample.revision(),resolved,sample.source(),sample.mode(),sample.track(),sample.position(),nonce,sample.loop(),true,error);
  }
  var s=d.sharedVideo;boolean view=canWatch(p,d);String resolved=view?ru.custommusic.media.ServerMediaLibrary.resolve(p,d,s.url()):"";if(!view)ru.custommusic.media.ServerMediaLibrary.revoke(p,d.id);if(view&&s.configured()&&resolved.isEmpty()&&error.isEmpty())error="library";if(!view&&s.configured()&&error.isEmpty())error="signal";return new State(p.serverLevel().dimension().location().toString(),d.getBlockPos(),d.id,s.session(),s.revision(),resolved,view&&!resolved.isEmpty()?s.url():"",s.mode(),s.track(),view?s.position(now):0,nonce,view&&s.loop(),view&&s.muted(),error);}

 private static void queueReply(ServerPlayer p,DisplayEntity d){var service=ru.custommusic.media.ServerMediaLibrary.service(p.server);var entries=new ArrayList<VideoQueuePayload.Entry>();for(String value:d.sharedVideo.queue()){var asset=ru.custommusic.media.MediaCatalog.asset(value);var entry=service==null||asset==null?null:service.catalog().get(asset);boolean allowed=asset==null||ru.custommusic.media.ServerMediaLibrary.allowed(p,asset);entries.add(new VideoQueuePayload.Entry("",allowed?(entry==null?value.substring(0,Math.min(128,value.length())):entry.title()):""));}PacketDistributor.sendToPlayer(p,new VideoQueuePayload(d.id,entries));}
 private static void reply(ServerPlayer p,State s){PacketDistributor.sendToPlayer(p,s);}
 /** State-bearing WATCH; the only path which admits or renews viewing. Server tests can supply fixed limits. */
 public static State watchState(ServerPlayer p,DisplayEntity d,long nonce,long now,int watchLimit,int sessionLimit){
  var l=p.serverLevel();
  if(!canWatch(p,d)){WATCHERS.remove(l,d.id,p.getUUID());return denied(p,d,nonce,"signal");}
  if(!WATCHERS.admit(l,d.id,p.getUUID(),d.getBlockPos(),now,watchLimit))return denied(p,d,nonce,"limit");
  var canonical=CinemaMirrors.leader(d);if(canonical==null)canonical=d;
  LAST_VIEWER.computeIfAbsent(l,k->new HashMap<>()).put(canonical.id,now);
  // A distance-paused session is not counted as playing. It must reserve capacity again.
  if(canonical.sharedVideo.autoPaused()&&playing(l)<sessionLimit&&canonical.sharedVideo.resumeForViewer(now))canonical.sync();
  return snapshot(p,d,nonce,"",now);
 }
 private static boolean currentWatch(ServerPlayer p,DisplayEntity d,long now){
  var l=p.serverLevel();
  if(!WATCHERS.authorized(l,d.id,p.getUUID(),d.getBlockPos(),now))return false;
  if(canWatch(p,d))return true;
  WATCHERS.remove(l,d.id,p.getUUID());return false;
 }
 /** Menu commands remain possible when a screen has no signal, but cannot mint a viewing lease. */
 public static State controlSnapshot(ServerPlayer p,DisplayEntity d,long nonce,String error,long now){
  return currentWatch(p,d,now)?snapshot(p,d,nonce,error,now):denied(p,d,nonce,error.isEmpty()?"signal":error);
 }
 public static boolean leaveWatch(ServerPlayer p,BlockPos pos,UUID device){return WATCHERS.leave(p.serverLevel(),device,p.getUUID(),pos);}
 public static void handle(ServerPlayer p,Request r){
  // LEAVE refers to the admitted watch, even if its device has unloaded or been removed.
  if(r.action==LEAVE){leaveWatch(p,r.pos,r.device);return;}
  // The cinema uses vanilla button packets and calls apply() in-process. Never let a
  // crafted media payload skip its ticket, scheduling, light and speaker state machine.
  if(p.containerMenu instanceof CinemaControllerMenu&&r.action!=WATCH)return;
  long now=SharedPlayback.now();long[] rate=RATE.computeIfAbsent(p.getUUID(),k->new long[]{now,0});if(now-rate[0]>1000){rate[0]=now;rate[1]=0;}if(++rate[1]>20)return;
  if(r.action<WATCH||r.action>RESUME_LIBRARY)return;var d=device(p,r.pos,r.device);if(d==null)return;
  if(r.action==DURATION){if(!CinemaMirrors.active(d)&&currentWatch(p,d,now)&&!TvCountryGuide.isKnownStream(d.sharedVideo.url())&&d.allowed(p)&&d.sharedVideo.session().equals(r.session)&&r.position>0&&r.position<=SharedPlayback.MAX_POSITION){long metadata=ru.custommusic.media.ServerMediaLibrary.duration(p.server,d.sharedVideo.url());d.sharedVideo.duration(metadata>0?metadata:r.position);try{d.sharedVideo.trackCount(Integer.parseInt(r.url));}catch(NumberFormatException ignored){}d.setChanged();}return;}
  if(r.action==QUEUE){if(currentMenu(p,d,r.action)&&canWatch(p,d))queueReply(p,d);return;}
  if(r.action==LIBRARY){if(!currentMenu(p,d,r.action))return;var service=ru.custommusic.media.ServerMediaLibrary.service(p.server);var page=catalogPage(p,d,r,service==null?null:service.catalog());if(page!=null)PacketDistributor.sendToPlayer(p,page);return;}
  if(r.action==WATCH){var canonical=CinemaMirrors.leader(d);if(canonical==null)canonical=d;long before=canonical.sharedVideo.revision();var state=watchState(p,d,r.nonce,now,ru.custommusic.network.AudioNetworkConfig.VIDEO_WATCHES.get(),ru.custommusic.network.AudioNetworkConfig.VIDEO_SESSIONS.get());if(before!=canonical.sharedVideo.revision())broadcast(p.serverLevel(),canonical,now);reply(p,state);return;}
  String error=apply(p,d,r,now);if(!error.isEmpty()){reply(p,controlSnapshot(p,d,r.nonce,error,now));return;}
  if(r.action>=ENQUEUE&&r.action<=NEXT)queueReply(p,d);reply(p,controlSnapshot(p,d,r.nonce,"",now));broadcast(p.serverLevel(),d,now);
 }
 private static State denied(ServerPlayer p,DisplayEntity d,long nonce,String error){return new State(p.serverLevel().dimension().location().toString(),d.getBlockPos(),d.id,d.sharedVideo.session(),d.sharedVideo.revision(),"","",SharedPlayback.STOPPED,0,0,nonce,false,false,error);}
 public static void refreshViewers(DisplayEntity d){if(d.getLevel() instanceof ServerLevel l)broadcast(l,d,SharedPlayback.now());}
 private static void broadcast(ServerLevel l,DisplayEntity d,long now){
  broadcastOne(l,d,now);for(var follower:CinemaMirrors.followers(d))broadcastOne(l,follower,now);
 }
 private static void broadcastOne(ServerLevel l,DisplayEntity d,long now){
  for(var entry:WATCHERS.viewers(l,d.id).entrySet()){
   var id=entry.getKey();var w=entry.getValue();var player=l.getServer().getPlayerList().getPlayer(id);
   if(player==null||now-w.seen()>VideoWatchRegistry.TTL_MS||!w.pos().equals(d.getBlockPos())||!canWatch(player,d)){
    WATCHERS.remove(l,d.id,id);
    if(player!=null&&player.level()==l)reply(player,denied(player,d,0,"signal"));
   }else reply(player,snapshot(player,d,0,"",now));
  }
 }
 public static boolean canStart(ServerLevel level,DisplayEntity display){
  return display.sharedVideo.mode()==SharedPlayback.PLAYING
   ||playing(level)<ru.custommusic.network.AudioNetworkConfig.VIDEO_SESSIONS.get();
 }
 private static long playing(ServerLevel l){long count=0;for(var row:CHECKPOINTS.entrySet())if(row.getKey().getServer()==l.getServer()){var level=row.getKey();count+=row.getValue().keySet().stream().filter(level::hasChunkAt).map(level::getBlockEntity).filter(DisplayEntity.class::isInstance).map(DisplayEntity.class::cast).filter(d->d.sharedVideo.mode()==SharedPlayback.PLAYING).count();}return count;}
 /** Remove a revoked published video from loaded active displays and notify current viewers. */
 public static void removedPublished(net.minecraft.server.MinecraftServer server,UUID asset){
  String logical="library:"+asset;long now=SharedPlayback.now();
  for(var level:server.getAllLevels()){
   var tracked=CHECKPOINTS.get(level);if(tracked==null)continue;
   for(var pos:List.copyOf(tracked.keySet())){
    if(!level.hasChunkAt(pos)||!(level.getBlockEntity(pos) instanceof DisplayEntity d))continue;
    if(!logical.equals(d.sharedVideo.url()))continue;
    d.sharedVideo.clear(now);d.sharedActive=false;
    ru.custommusic.media.ServerMediaLibrary.revokeDevice(d);d.sync();broadcast(level,d,now);
   }
  }
 }
 public static void track(DisplayEntity d){if(d.getLevel() instanceof ServerLevel l){var active=CHECKPOINTS.computeIfAbsent(l,k->new HashMap<>());if(d.sharedVideo.configured()&&(d.sharedVideo.mode()==SharedPlayback.PLAYING||d.sharedVideo.autoPaused()))active.put(d.getBlockPos(),d.id);else {active.remove(d.getBlockPos());var timestamps=LAST_VIEWER.get(l);if(timestamps!=null)timestamps.remove(d.id);}}}
 /** Mark active chunks dirty every five seconds without sending block updates or frame data. */
 public static void checkpoint(ServerLevel l){var active=CHECKPOINTS.get(l);if(active==null)return;for(var pos:List.copyOf(active.keySet())){if(!l.hasChunkAt(pos)||!(l.getBlockEntity(pos) instanceof DisplayEntity d)||!d.id.equals(active.get(pos))||!d.sharedVideo.configured()){active.remove(pos);continue;}if(d.sharedVideo.mode()==SharedPlayback.PLAYING)d.setChanged();}}
 public static void finishEnded(ServerLevel l){var active=CHECKPOINTS.get(l);if(active==null)return;long now=SharedPlayback.now();for(var pos:List.copyOf(active.keySet()))if(l.hasChunkAt(pos)&&l.getBlockEntity(pos) instanceof DisplayEntity d&&d.id.equals(active.get(pos))&&d.sharedVideo.mode()==SharedPlayback.PLAYING){long metadata=ru.custommusic.media.ServerMediaLibrary.duration(l.getServer(),d.sharedVideo.url());if(metadata>0&&d.sharedVideo.duration(metadata))d.setChanged();if(d.sharedVideo.duration()>0&&d.sharedVideo.position(now)>=d.sharedVideo.duration()){UUID before=d.sharedVideo.session();if(d.sharedVideo.finish(now)){long nextDuration=ru.custommusic.media.ServerMediaLibrary.duration(l.getServer(),d.sharedVideo.url());if(nextDuration>0)d.sharedVideo.duration(nextDuration);if(!before.equals(d.sharedVideo.session())||d.sharedVideo.mode()==SharedPlayback.STOPPED){ru.custommusic.media.ServerMediaLibrary.revokeDevice(d);ru.custommusic.network.MediaNetworks.changed(l,d.getBlockPos());}d.sync();}}}}
 @SubscribeEvent public static void tick(LevelTickEvent.Post e){if(!(e.getLevel() instanceof ServerLevel l))return;if(l.getGameTime()%10==0)finishEnded(l);if(l.getGameTime()%100==0)checkpoint(l);if(l.getGameTime()%40!=0)return;long now=SharedPlayback.now();
  // No viewers for eight seconds: freeze the timeline, not the movie session.
  // The source remains configured and resumes on the next authorized WATCH.
  var active=CHECKPOINTS.get(l);if(active!=null)for(var pos:List.copyOf(active.keySet())){
   if(!l.hasChunkAt(pos)||!(l.getBlockEntity(pos) instanceof DisplayEntity d)||!d.id.equals(active.get(pos)))continue;
   if(d.sharedVideo.mode()!=SharedPlayback.PLAYING)continue;
   var viewers=WATCHERS.viewers(l,d.id);
   boolean anyone=false;
   for(var entry:viewers.entrySet()){
    var player=l.getServer().getPlayerList().getPlayer(entry.getKey());
    if(player!=null&&now-entry.getValue().seen()<=6000&&entry.getValue().pos().equals(d.getBlockPos())&&canWatch(player,d)){anyone=true;break;}
   }
   if(!anyone)for(var mirror:CinemaMirrors.followers(d)){
    for(var entry:WATCHERS.viewers(l,mirror.id).entrySet()){
     var player=l.getServer().getPlayerList().getPlayer(entry.getKey());
     if(player!=null&&now-entry.getValue().seen()<=6000&&entry.getValue().pos().equals(mirror.getBlockPos())&&canWatch(player,mirror)){anyone=true;break;}
    }if(anyone)break;
   }
   var last=LAST_VIEWER.computeIfAbsent(l,k->new HashMap<>());
   if(anyone)last.put(d.id,now);
   else if(now-last.computeIfAbsent(d.id,k->now)>=8000&&d.sharedVideo.pauseForDistance(now)){d.sync();broadcast(l,d,now);}
  }
  for(var id:WATCHERS.devices(l)){var viewers=WATCHERS.viewers(l,id);if(viewers.isEmpty())continue;var w=viewers.values().iterator().next();if(l.hasChunkAt(w.pos())&&l.getBlockEntity(w.pos()) instanceof DisplayEntity d&&d.id.equals(id))broadcastOne(l,d,now);else WATCHERS.removeDevice(l,id);}}
 @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){RATE.remove(p.getUUID());WATCHERS.removeUser(p.getUUID());}}
 @SubscribeEvent public static void changedDimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)WATCHERS.removeUser(p.getUUID());}
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel l){WATCHERS.removeLevel(l);CHECKPOINTS.remove(l);LAST_VIEWER.remove(l);}}
 @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){WATCHERS.clear();CHECKPOINTS.clear();LAST_VIEWER.clear();RATE.clear();}
}
