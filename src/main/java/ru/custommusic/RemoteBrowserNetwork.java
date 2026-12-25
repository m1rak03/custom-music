package ru.custommusic;
import java.util.*;
import java.util.function.Consumer;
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
import ru.custommusic.browser.RemoteBrowserHub;

/** Only short-lived viewer credentials travel here, never the worker master secret or pixels. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class RemoteBrowserNetwork {
 public static final UUID ZERO=new UUID(0,0);public static Consumer<State> client=p->{};
 public record Watch(BlockPos computer,UUID id,BlockPos display,UUID displayId,boolean leave) implements CustomPacketPayload {
  public static final Type<Watch> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"browser_watch"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Watch> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.computer);b.writeUUID(p.id);b.writeBlockPos(p.display);b.writeUUID(p.displayId);b.writeBoolean(p.leave);},b->new Watch(b.readBlockPos(),b.readUUID(),b.readBlockPos(),b.readUUID(),b.readBoolean()));public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record State(String dimension,BlockPos pos,UUID id,String url,boolean control,String error) implements CustomPacketPayload {
  public static final Type<State> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"browser_lease"));
  public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.of((b,p)->{b.writeUtf(p.dimension,256);b.writeBlockPos(p.pos);b.writeUUID(p.id);b.writeUtf(p.url,2048);b.writeBoolean(p.control);b.writeUtf(p.error,32);},b->new State(b.readUtf(256),b.readBlockPos(),b.readUUID(),b.readUtf(2048),b.readBoolean(),b.readUtf(32)));public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 private record Seen(ServerLevel level,Watch watch,long time){}
 private static RemoteBrowserHub hub;private static final Map<UUID,Map<UUID,Seen>> WATCHES=new HashMap<>();private static final Map<UUID,long[]> RATE=new HashMap<>();
 public static void register(RegisterPayloadHandlersEvent e){var r=e.registrar("1");r.playToServer(Watch.TYPE,Watch.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)watch(sp,p);}));r.playToClient(State.TYPE,State.CODEC,(p,c)->c.enqueueWork(()->client.accept(p)));}
 public static boolean mayView(ServerPlayer p,Watch w){var l=p.serverLevel();if(!p.isAlive()||!l.hasChunkAt(w.computer)||!(l.getBlockEntity(w.computer) instanceof ComputerEntity c)||!c.id.equals(w.id)||!c.powered||!c.sharedBrowser)return false;if(w.displayId.equals(ZERO))return c.canView(p)&&p.containerMenu instanceof ComputerMenu m&&m.computer()==c&&m.stillValid(p);return l.hasChunkAt(w.display)&&l.getBlockEntity(w.display) instanceof DisplayEntity d&&d.id.equals(w.displayId)&&d.enabled&&d.canView(p)&&p.distanceToSqr(w.display.getCenter())<=128*128&&w.computer.equals(d.computer)&&w.id.equals(d.computerId)&&d.route.equals("connected")&&!d.hasSharedVideo();}
 public static boolean mayControl(ServerPlayer p,Watch w){return mayView(p,w)&&p.containerMenu instanceof ComputerMenu m&&m.stillValid(p)&&m.computer()!=null&&m.computer().id.equals(w.id)&&m.computer().allowed(p);}
 /** Admission policy shared with server regression tests; an unconfigured hub never retains watches. */
 public static String rememberWatch(ServerPlayer p,Watch w,long now,RemoteBrowserHub configuredHub){
  boolean configured=configuredHub!=null&&configuredHub.configured(w.id);
  var user=p.getUUID();var own=WATCHES.get(user);
  boolean visible=!w.leave&&mayView(p,w);
  if(!visible||!configured){
   if(own!=null){var old=own.get(w.id);if(old!=null&&old.level==p.serverLevel()&&old.watch.computer.equals(w.computer))own.remove(w.id);if(own.isEmpty())WATCHES.remove(user);}
   return visible?"unconfigured":"permission";
  }
  own=WATCHES.computeIfAbsent(user,k->new HashMap<>());
  // Clear a moved or expired user's leases before enforcing the per-player limit.
  own.values().removeIf(seen->p.level()!=seen.level||now-seen.time>8000||!mayView(p,seen.watch));
  if(!own.containsKey(w.id)&&own.size()>=4)return "limit";
  var old=own.get(w.id);
  if(old==null||!mayControl(p,old.watch)||w.displayId.equals(ZERO))own.put(w.id,new Seen(p.serverLevel(),w,now));
  else own.put(w.id,new Seen(old.level,old.watch,now));
  return "";
 }
 private static void watch(ServerPlayer p,Watch w){
  long now=SharedPlayback.now();var rate=RATE.computeIfAbsent(p.getUUID(),k->new long[]{now,0});
  if(now-rate[0]>=1000){rate[0]=now;rate[1]=0;}if(++rate[1]>12)return;
  String error=rememberWatch(p,w,now,hub);
  if(!error.isEmpty())reply(p,w,new RemoteBrowserHub.Lease("",false,error));
 }
 private static void reply(ServerPlayer p,Watch w,RemoteBrowserHub.Lease lease){PacketDistributor.sendToPlayer(p,new State(p.serverLevel().dimension().location().toString(),w.computer,w.id,lease.url(),lease.control(),lease.error()));}
 public static void pulse(net.minecraft.server.MinecraftServer server){if(hub==null){WATCHES.clear();return;}long now=SharedPlayback.now();Map<UUID,Map<UUID,Boolean>> desired=new HashMap<>();for(var user:List.copyOf(WATCHES.keySet())){var p=server.getPlayerList().getPlayer(user);var own=WATCHES.get(user);for(var id:List.copyOf(own.keySet())){var seen=own.get(id);if(p==null||p.level()!=seen.level||now-seen.time>8000||!mayView(p,seen.watch)){own.remove(id);if(p!=null&&p.level()==seen.level)reply(p,seen.watch,new RemoteBrowserHub.Lease("",false,"permission"));continue;}desired.computeIfAbsent(id,k->new HashMap<>()).put(user,mayControl(p,seen.watch));}if(own.isEmpty())WATCHES.remove(user);}hub.sync(desired,now);for(var e:WATCHES.entrySet()){var p=server.getPlayerList().getPlayer(e.getKey());if(p!=null)for(var s:e.getValue().values())reply(p,s.watch,hub.lease(s.watch.id,e.getKey(),now));}}
 @SubscribeEvent public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e){try{hub=RemoteBrowserHub.load(e.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("custommusic-browser.json"));}catch(Exception ex){com.mojang.logging.LogUtils.getLogger().error("Shared browser disabled: invalid configuration ({})",ex.getClass().getSimpleName());}}
 @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){if(e.getServer().getTickCount()%20==0)pulse(e.getServer());}
 @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){var id=p.getUUID();WATCHES.remove(id);RATE.remove(id);pulse(p.server);}}
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(!(e.getLevel() instanceof ServerLevel))return;WATCHES.values().forEach(m->m.values().removeIf(v->v.level==e.getLevel()));WATCHES.values().removeIf(Map::isEmpty);}
 @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){if(hub!=null)hub.close();hub=null;WATCHES.clear();RATE.clear();}
}
