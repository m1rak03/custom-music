package ru.custommusic.media;
import ru.custommusic.*;
import com.google.gson.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import javax.net.ssl.*;
import java.security.KeyStore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.Commands;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
/** Server lifecycle / game ACL bridge; HTTP workers never inspect Minecraft levels. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class ServerMediaLibrary {
 private static final Map<MinecraftServer,MediaStreamServer> SERVERS=new IdentityHashMap<>();
 private static final Set<MinecraftServer> RELOADING=Collections.newSetFromMap(new IdentityHashMap<>());
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 public static Path folder(MinecraftServer s){return s.getWorldPath(LevelResource.ROOT).resolve("custommusic-media");}
 public static MediaStreamServer service(MinecraftServer s){return SERVERS.get(s);}
 public static boolean allowed(ServerPlayer p,UUID id){var server=service(p.server);var entry=server==null?null:server.catalog().get(id);return entry!=null&&entry.allowed(p.getUUID(),p.hasPermissions(2));}
 public static long duration(MinecraftServer minecraft,String source){var id=MediaCatalog.asset(source);var service=service(minecraft);var entry=service==null||id==null?null:service.catalog().get(id);return entry==null?0:entry.durationMs();}
 public static String resolve(ServerPlayer p,DisplayEntity d,String logical){UUID id=MediaCatalog.asset(logical);if(id==null)return logical;var service=service(p.server);return service==null?"":service.grant(id,p.getUUID(),d.id,p.hasPermissions(2));}
 public static void revoke(ServerPlayer p,UUID device){var service=service(p.server);if(service!=null)service.revoke(device,p.getUUID());}
 public static void revokeDevice(DisplayEntity d){if(d.getLevel() instanceof net.minecraft.server.level.ServerLevel l){var service=service(l.getServer());if(service!=null)service.revoke(d.id,null);}}
 private static SSLContext tls(Path root,JsonObject config)throws Exception{if(!config.has("keyStore")||config.get("keyStore").getAsString().isBlank())return null;String filename=config.get("keyStore").getAsString();if(!filename.matches("[a-zA-Z0-9_.-]{1,128}")||filename.contains(".."))throw new IOException("TLS keyStore must be a local filename");String password=System.getenv("CUSTOMMUSIC_MEDIA_KEYSTORE_PASSWORD");if(password==null)throw new IOException("Set CUSTOMMUSIC_MEDIA_KEYSTORE_PASSWORD");var store=KeyStore.getInstance("PKCS12");char[] secret=password.toCharArray();try(var in=Files.newInputStream(root.resolve(filename))){store.load(in,secret);}var keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());keys.init(store,secret);Arrays.fill(secret,'\0');SSLContext context=SSLContext.getInstance("TLS");context.init(keys.getKeyManagers(),null,null);return context;}
 public static void start(MinecraftServer minecraft)throws Exception{
  if(SERVERS.containsKey(minecraft))throw new IOException("Media library is already running");Path root=folder(minecraft);Files.createDirectories(root.resolve("videos"));Path configFile=root.resolve("media-server.json"),catalog=root.resolve("catalog.json");if(!Files.exists(configFile))Files.writeString(configFile,"""
   {"enabled":false,"bind":"127.0.0.1","port":8123,"publicBaseUrl":"http://127.0.0.1:8123","reverseProxy":false,"keyStore":"","maxStreams":8,"maxPerViewer":4,"bytesPerSecond":8388608}
   """);if(!Files.exists(catalog))Files.writeString(catalog,"[]\n");if(Files.size(configFile)>65536)throw new IOException("Oversized media config");var config=JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();if(!config.get("enabled").getAsBoolean())return;
  var settings=new MediaStreamServer.Settings(config.get("bind").getAsString(),config.get("port").getAsInt(),config.get("publicBaseUrl").getAsString(),config.get("maxStreams").getAsInt(),config.get("maxPerViewer").getAsInt(),config.get("bytesPerSecond").getAsLong(),config.get("reverseProxy").getAsBoolean());
  var entries=MediaCatalog.load(root.resolve("videos"),catalog);var service=new MediaStreamServer(settings,entries,tls(root,config),SharedPlayback::now,new PublishedMediaStore(root.resolve("published")));SERVERS.put(minecraft,service);LOG.info("Media library started: {} catalog entries, {} concurrent transfers",entries.size(),settings.maxStreams());
 }
 @SubscribeEvent public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e){try{start(e.getServer());}catch(Exception ex){LOG.error("Media library disabled: {}",ex.getMessage());}}
 @SubscribeEvent public static void commands(net.neoforged.neoforge.event.RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("custommusicmedia").requires(s->s.hasPermission(2)).then(Commands.literal("reload").executes(c->{var server=c.getSource().getServer();var service=service(server);if(service==null){c.getSource().sendFailure(Component.translatable("library.custommusic.disabled"));return 0;}if(!RELOADING.add(server)){c.getSource().sendFailure(Component.translatable("library.custommusic.busy"));return 0;}Path root=folder(server);c.getSource().sendSuccess(()->Component.translatable("library.custommusic.reloading"),false);java.util.concurrent.CompletableFuture.supplyAsync(()->{try{return MediaCatalog.load(root.resolve("videos"),root.resolve("catalog.json"));}catch(IOException ex){throw new java.util.concurrent.CompletionException(ex);}}).whenComplete((entries,error)->{if(!server.isRunning())return;server.execute(()->{RELOADING.remove(server);if(service(server)!=service)return;if(error!=null)c.getSource().sendFailure(Component.translatable("library.custommusic.invalid"));else{service.reload(entries);c.getSource().sendSuccess(()->Component.translatable("library.custommusic.reloaded"),true);}});});return 1;})));}

 @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){var service=service(p.server);if(service!=null){service.revokeUploads(p.getUUID());service.revokeViewer(p.getUUID());}}}
 @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){RELOADING.remove(e.getServer());var service=SERVERS.remove(e.getServer());if(service!=null)service.close();}
}
