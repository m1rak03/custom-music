package ru.custommusic.client;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import ru.custommusic.CustomMusic;
import ru.custommusic.SharedPlayback;

/** Client-local collection/resume scope; never uses a world dimension alone as an identity. Main-thread only. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class MediaCollectionProfile {
 private static MediaCollectionScope stores;
 private static Path directory;
 private static ClientPacketListener connection;
 private static WeakReference<ClientPacketListener> retired=new WeakReference<>(null);
 private static UUID player;
 private static Object integrated;
 private static String address;
 private MediaCollectionProfile(){}

 /** Returns null while there is no verified player and actual server/world identity. */
 public static PersonalMediaCollections current(){
  var mc=Minecraft.getInstance();
  var nextConnection=mc.getConnection();
  if(nextConnection==null){leave();return null;}
  if(nextConnection==retired.get())return null;
  // A dimension transfer can briefly have no level/player. Keep the known same-connection
  // store in memory, but do not expose it until the identity is valid again.
  if(mc.player==null||mc.level==null){if(connection!=nextConnection)leave();return null;}
  var nextPlayer=mc.player.getUUID();
  var nextIntegrated=mc.getSingleplayerServer();
  var server=mc.getCurrentServer();
  String nextAddress=nextIntegrated==null&&server!=null?server.ip:null;
  Path nextDirectory=mc.gameDirectory.toPath().toAbsolutePath().normalize().resolve("config/custommusic/media-collections");
  if(stores==null||!nextDirectory.equals(directory)){
   leave();stores=new MediaCollectionScope(nextDirectory);directory=nextDirectory;
  }
  if(nextConnection==connection&&Objects.equals(player,nextPlayer)&&integrated==nextIntegrated&&Objects.equals(address,nextAddress))
   return stores.active();
  connection=nextConnection;player=nextPlayer;integrated=nextIntegrated;address=nextAddress;retired.clear();
  String key=null;
  try{
   if(nextIntegrated!=null)key=MediaCollectionIdentity.local(nextIntegrated.getWorldPath(LevelResource.ROOT).toRealPath(),nextPlayer);
   else key=MediaCollectionIdentity.remote(nextAddress,nextPlayer);
  }catch(java.io.IOException|RuntimeException ignored){// No durable identity: fail closed, never guess a shared scope.
  }
  return stores.select(key,SharedPlayback.now());
 }

 static String localScopeKey(){return current()==null?null:stores.activeKey();}
 static void flushKnown(PersonalMediaCollections known){MediaCollectionScope.flush(known);}
 static void observationEnded(PersonalMediaCollections known){
  if(stores!=null)stores.observationEnded(known,SharedPlayback.now());
  else flushKnown(known);
 }
 private static void leave(){
  if(stores!=null)stores.select(null,SharedPlayback.now());
  connection=null;player=null;integrated=null;address=null;
 }
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){
  if(current()!=null)stores.tick(SharedPlayback.now());
 }
 @SubscribeEvent public static void unload(LevelEvent.Unload event){
  if(event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel&&stores!=null)stores.flushActive();
 }
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){
  var old=connection!=null?connection:Minecraft.getInstance().getConnection();
  retired=new WeakReference<>(old);leave();
 }
}
