package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;
import java.util.function.Consumer;
import ru.custommusic.media.*;

/** Only upload authorization is sent over the Minecraft connection; video bytes use HTTP. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID)
public final class MediaPublicationNetwork {
 private static final Map<UUID,Long> RATE=new HashMap<>();
 public static Consumer<Lease> client=ignored->{};
 public record Request(UUID computer,BlockPos pos,String name,long bytes,long nonce) implements CustomPacketPayload {
  public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"media_publish_request"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.computer);b.writeBlockPos(p.pos);b.writeUtf(p.name,80);b.writeLong(p.bytes);b.writeLong(p.nonce);},b->new Request(b.readUUID(),b.readBlockPos(),b.readUtf(80),b.readLong(),b.readLong()));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record Lease(UUID computer,long nonce,String uploadUrl,String error) implements CustomPacketPayload {
  public static final Type<Lease> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"media_publish_lease"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Lease> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.computer);b.writeLong(p.nonce);b.writeUtf(p.uploadUrl,2048);b.writeUtf(p.error,64);},b->new Lease(b.readUUID(),b.readLong(),b.readUtf(2048),b.readUtf(64)));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public static void register(RegisterPayloadHandlersEvent e){var r=e.registrar("1");r.playToServer(Request.TYPE,Request.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)handle(sp,p);}));r.playToClient(Lease.TYPE,Lease.CODEC,(p,c)->c.enqueueWork(()->client.accept(p)));}
 public static void send(Request p){PacketDistributor.sendToServer(p);}
 private static void handle(ServerPlayer player,Request req){
  long now=System.currentTimeMillis();Long last=RATE.put(player.getUUID(),now);
  if(last!=null&&now-last<750){PacketDistributor.sendToPlayer(player,new Lease(req.computer(),req.nonce(),"","rate"));return;}
  String error="",url="";
  var service=ServerMediaLibrary.service(player.server);
  if(service==null)error="disabled";
  else if(!player.isAlive()||!(player.containerMenu instanceof ComputerMenu menu)||!menu.stillValid(player)||!menu.pos.equals(req.pos())||menu.computer()==null||!menu.computer().id.equals(req.computer())||!menu.computer().powered||!menu.computer().allowed(player))error="permission";
  else if(!PublishedMediaStore.validTitle(req.name())||PublishedMediaStore.extension(req.name()).isEmpty()||req.bytes()<1||req.bytes()>(PublishedMediaStore.extension(req.name()).equals(".mp3")?PublishedMediaStore.MAX_MP3_FILE:PublishedMediaStore.MAX_FILE))error="unsupported";
  else {url=service.uploadLease(player.getUUID(),req.name(),req.bytes());if(url.isEmpty())error="limit";}
  PacketDistributor.sendToPlayer(player,new Lease(req.computer(),req.nonce(),url,error));
 }
 @net.neoforged.bus.api.SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){RATE.remove(e.getEntity().getUUID());}
 @net.neoforged.bus.api.SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){RATE.clear();}
}
