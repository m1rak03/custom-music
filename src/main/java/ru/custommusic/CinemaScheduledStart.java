package ru.custommusic;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import ru.custommusic.media.*;

/** Non-persistent one-shot receipt. Neither grants a stream nor modifies links, permissions or queues. */
record CinemaScheduledStart(CinemaProgram program,DisplayEntity display,ComputerEntity computer,
                            UUID session,long revision,MediaCatalog.Entry entry,CinemaAssetPin file) {
 static Map<UUID,MediaCatalog.Entry> catalog(ServerPlayer p){return CinemaMirrors.catalog(p.serverLevel());}
 static Path folder(ServerPlayer p){return ServerMediaLibrary.folder(p.server).resolve("videos");}
 static CinemaScheduledStart inspect(CinemaControllerEntity c,ServerPlayer p,Map<UUID,MediaCatalog.Entry> entries,Path folder){
  var g=c.program;
  if(g==null||g.ready||p==null||p.isFakePlayer()||!p.getUUID().equals(c.owner)||!p.getUUID().equals(g.operator)
      ||!CinemaProgram.manage(c,p,g)||!c.tickets.allows(c,p,47)||c.running||c.lightBusy()||c.mirrorCount()!=0)return null;
  var level=p.serverLevel();if(c.isRemoved()||!level.hasChunkAt(g.origin)||level.getBlockEntity(g.origin)!=c
      ||!g.controller.equals(c.id)||!g.dimension.equals(level.dimension().location().toString())
      ||!g.display.equals(c.target)||!g.displayId.equals(c.targetId))return null;
  var binding=CinemaScenes.binding(p,CinemaScenes.connected(p,c),g.display,g.displayId,g.source,g.sourceId);if(binding==null)return null;
  var d=binding.screen();var pc=binding.source();var s=d.sharedVideo;
  if(!g.source.equals(d.computer)||!g.sourceId.equals(d.computerId)||!"connected".equals(d.route)||!d.enabled||d.brightness<=0||d.presentedApp>=0
      ||!p.getUUID().equals(d.owner)||!p.getUUID().equals(pc.owner)||!d.allowed(p)||!level.mayInteract(p,g.source)
      ||!pc.access.permits(p,pc.owner,DeviceAccess.Right.CONTROL)||d.mirrorInput!=null||d.mirrorOutput!=null
      ||!s.queue().isEmpty()||s.loop()||s.autoPaused()||s.revision()<0||s.revision()==Long.MAX_VALUE)return null;
  var asset=MediaCatalog.asset(s.url());var entry=asset==null?null:entries.get(asset);
  if(entry==null||!asset.equals(entry.id())||!entry.allowed(p.getUUID(),false))return null;
  var pin=CinemaAssetPin.capture(folder,entry.file());
  return pin==null?null:new CinemaScheduledStart(g,d,pc,s.session(),s.revision(),entry,pin);
 }
 boolean sameNow(CinemaControllerEntity c,ServerPlayer p,Map<UUID,MediaCatalog.Entry> catalog,Path folder){
  return equals(inspect(c,p,catalog,folder));
 }
 boolean fire(CinemaControllerEntity c,ServerPlayer p,Map<UUID,MediaCatalog.Entry> catalog,Path folder,long now){
  if(program.automatic!=null||c.program!=program||program.ready||p==null
      ||!sameNow(c,p,catalog,folder)||!program.refresh(c,p)||!SharedVideoNetwork.canStart(p.serverLevel(),display))return false;
  // No bypass of recipient ACL: viewers still use their ordinary per-user WATCH checks and grants.
  if(!display.sharedVideo.scheduledPlay(now))return false;
  program.clearNotice(c);c.program=null;c.running=true;c.programRefresh=Long.MIN_VALUE;c.applyLight();display.sharedActive=true;display.sync();c.sync();return true;
 }
}
