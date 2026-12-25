package ru.custommusic;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.media.ServerMediaLibrary;

/** Transient opt-in mirrors of one already authorized local library session. No media bytes or independent play commands. */
public final class CinemaMirrors {
 public record Sample(UUID session,long revision,long position,int mode,int track,boolean loop,boolean muted,String source){}
 static final int MAX=3;
 static final class Group {
  final CinemaControllerEntity controller;final DisplayEntity leader;final UUID controllerId,leaderId,owner,asset,session,sourceId;final BlockPos source;
  final List<Link> links=new ArrayList<>();
  Group(CinemaControllerEntity c,DisplayEntity d,UUID asset){
   controller=c;leader=d;controllerId=c.id;leaderId=d.id;owner=c.owner;this.asset=asset;session=d.sharedVideo.session();source=d.computer;sourceId=d.computerId;
  }
 }
 static final class Link {
  final Group group;final DisplayEntity follower;final UUID followerId;long lastLeader=-1;
  Link(Group g,DisplayEntity d){group=g;follower=d;followerId=d.id;}
  boolean advance(){
   long rev=group.leader.sharedVideo.revision(),next=CinemaMirrorClock.next(lastLeader,rev,follower.sharedVideo.revision());
   if(next<0)return false;
   if(next!=follower.sharedVideo.revision()){follower.sharedVideo.advanceMirrorRevision(next);follower.setChanged();}
   lastLeader=rev;return true;
  }
 }
 private CinemaMirrors(){}
 static Map<UUID,MediaCatalog.Entry> catalog(ServerLevel l){var s=ServerMediaLibrary.service(l.getServer());return s==null?Map.of():s.catalog();}
 private static boolean placed(net.minecraft.world.level.block.entity.BlockEntity d,ServerLevel l){return d.getLevel()==l&&!d.isRemoved()&&l.hasChunkAt(d.getBlockPos())&&l.getBlockEntity(d.getBlockPos())==d;}
 private static boolean actor(CinemaControllerEntity c,ServerPlayer p){
  return c.getLevel() instanceof ServerLevel l&&placed(c,l)&&p!=null&&p.serverLevel()==l&&p.isAlive()&&!p.isSpectator()&&p.getUUID().equals(c.owner)&&p.distanceToSqr(c.getBlockPos().getCenter())<=64&&l.mayInteract(p,c.getBlockPos())&&p.containerMenu instanceof CinemaControllerMenu menu&&menu.controller()==c&&menu.stillValid(p);
 }
 private static boolean screen(DisplayEntity d,Group g,ServerLevel l,Set<BlockPos> seen){
  return placed(d,l)&&seen.contains(d.getBlockPos())&&g.owner.equals(d.owner)&&d.enabled&&d.brightness>0&&d.presentedApp<0
      &&d.cinemaNotice.phase(d)==0&&g.source.equals(d.computer)&&g.sourceId.equals(d.computerId)&&"connected".equals(d.route);
 }
 private static boolean valid(Group g,Map<UUID,MediaCatalog.Entry> catalog,Set<BlockPos> seen){
  var c=g.controller;if(!(c.getLevel() instanceof ServerLevel l)||!placed(c,l)||c.mirrors!=g||!g.controllerId.equals(c.id)||!g.owner.equals(c.owner)||c.target()!=g.leader
      ||!g.leaderId.equals(g.leader.id)||g.leader.mirrorOutput!=g||g.leader.mirrorInput!=null||!screen(g.leader,g,l,seen)||!g.session.equals(g.leader.sharedVideo.session())||!g.asset.equals(MediaCatalog.asset(g.leader.sharedVideo.url())))return false;
  var entry=catalog.get(g.asset);if(entry==null||!entry.allowed(g.owner,false)||!seen.contains(g.source)||!l.hasChunkAt(g.source))return false;
  return l.getBlockEntity(g.source) instanceof ComputerEntity pc&&!pc.isRemoved()&&pc.powered&&g.sourceId.equals(pc.id)&&g.owner.equals(pc.owner);
 }
 private static boolean valid(Link link,Map<UUID,MediaCatalog.Entry> catalog,Set<BlockPos> seen){
  var g=link.group;var d=link.follower;return valid(g,catalog,seen)&&g.links.contains(link)&&d.mirrorInput==link&&link.followerId.equals(d.id)&&d.mirrorOutput==null&&!d.sharedVideo.configured()&&screen(d,g,(ServerLevel)g.controller.getLevel(),seen)&&link.lastLeader<=g.leader.sharedVideo.revision();
 }
 /** Production calls supply the live server catalogue; tests can pass a metadata-only authorized snapshot. */
 public static boolean enable(CinemaControllerEntity c,ServerPlayer p,Map<UUID,MediaCatalog.Entry> catalog){
  if(!actor(c,p)||c.mirrors!=null||c.programPhase()!=0)return false;
  var l=p.serverLevel();var d=c.target();if(d==null||d.computer==null||d.computerId==null||d.mirrorInput!=null||d.mirrorOutput!=null||d.sharedVideo.revision()<0)return false;
  var asset=MediaCatalog.asset(d.sharedVideo.url());var e=asset==null?null:catalog.get(asset);
  // Explicit, ordinary owner ACL only: being an operator does not cause a private library item to be mirrored.
  if(e==null||!e.allowed(p.getUUID(),false)||!d.canView(p)||!d.canSettings(p)||!d.allowed(p)||!l.mayInteract(p,d.getBlockPos())||p.distanceToSqr(d.getBlockPos().getCenter())>64)return false;
  var seen=CinemaScenes.connected(p,c);var g=new Group(c,d,asset);
  if(!screen(d,g,l,seen)||!seen.contains(g.source)||!l.hasChunkAt(g.source)||!(l.getBlockEntity(g.source) instanceof ComputerEntity pc)||!g.sourceId.equals(pc.id)||!g.owner.equals(pc.owner)||!pc.powered||!pc.canView(p))return false;
  var candidates=seen.stream().filter(pos->!pos.equals(d.getBlockPos())&&l.hasChunkAt(pos)).map(l::getBlockEntity)
   .filter(DisplayEntity.class::isInstance).map(DisplayEntity.class::cast)
   .filter(x->x.mirrorInput==null&&x.mirrorOutput==null&&!x.hasSharedVideo()&&!x.sharedVideo.configured()
      &&x.sharedVideo.revision()>=0&&x.sharedVideo.revision()<Long.MAX_VALUE
      &&screen(x,g,l,seen)&&x.canView(p)&&x.canSettings(p)&&l.mayInteract(p,x.getBlockPos())&&p.distanceToSqr(x.getBlockPos().getCenter())<=64)
   .sorted(Comparator.comparingLong(x->x.getBlockPos().asLong())).limit(MAX).toList();
  if(candidates.isEmpty())return false;
  c.mirrors=g;d.mirrorOutput=g;
  for(var x:candidates){var link=new Link(g,x);if(!link.advance())continue;g.links.add(link);x.mirrorInput=link;x.sync();}
  if(g.links.isEmpty()){c.mirrors=null;d.mirrorOutput=null;return false;}
  c.sync();return true;
 }
 static boolean command(CinemaControllerEntity c,ServerPlayer p,int action){
  if(!actor(c,p))return false;
  if(action==60)return enable(c,p,catalog(p.serverLevel()));
  if(action==61){disable(c);return true;}return false;
 }
 public static boolean active(DisplayEntity d){return d.mirrorInput!=null;}
 static DisplayEntity leader(DisplayEntity d){return d.mirrorInput==null?null:d.mirrorInput.group.leader;}
 static List<DisplayEntity> followers(DisplayEntity d){return d.mirrorOutput==null?List.of():d.mirrorOutput.links.stream().map(x->x.follower).toList();}
 public static Sample sample(DisplayEntity follower,ServerPlayer p,Map<UUID,MediaCatalog.Entry> catalog,long now){
  var link=follower.mirrorInput;if(link==null||p==null||!p.isAlive()||p.isSpectator()||p.level()!=follower.getLevel())return null;
  var g=link.group;var e=catalog.get(g.asset);if(e==null||!e.allowed(p.getUUID(),p.hasPermissions(2))||!follower.canView(p)||!g.leader.canView(p)||p.distanceToSqr(follower.getBlockPos().getCenter())>128*128||p.distanceToSqr(g.leader.getBlockPos().getCenter())>128*128)return null;
  var seen=CinemaScenes.connected(p,g.controller);if(!valid(link,catalog,seen)||!link.advance())return null;
  var s=g.leader.sharedVideo;return new Sample(s.session(),follower.sharedVideo.revision(),s.position(now),s.mode(),s.track(),s.loop(),true,s.url());
 }
 private static void detach(Link link){
  var g=link.group;var d=link.follower;g.links.remove(link);
  if(d.mirrorInput!=link)return;d.mirrorInput=null;
  if(d.sharedVideo.revision()<Long.MAX_VALUE)d.sharedVideo.advanceMirrorRevision(d.sharedVideo.revision()+1);
  ServerMediaLibrary.revokeDevice(d);
  if(d.getLevel() instanceof ServerLevel l&&placed(d,l)){d.sync();SharedVideoNetwork.refreshViewers(d);}
 }
 static void disable(CinemaControllerEntity c){
  var g=c.mirrors;if(g==null)return;c.mirrors=null;if(g.leader.mirrorOutput==g)g.leader.mirrorOutput=null;
  for(var link:List.copyOf(g.links))detach(link);
  if(c.getLevel() instanceof ServerLevel l&&placed(c,l))c.sync();
 }
 static void removed(DisplayEntity d){
  if(d.mirrorOutput!=null)disable(d.mirrorOutput.controller);
  if(d.mirrorInput!=null){var c=d.mirrorInput.group.controller;detach(d.mirrorInput);if(c.mirrors!=null&&c.mirrors.links.isEmpty())disable(c);else if(c.getLevel() instanceof ServerLevel l&&placed(c,l))c.sync();}
 }
 public static void maintain(CinemaControllerEntity c,Map<UUID,MediaCatalog.Entry> catalog){
  var g=c.mirrors;if(g==null)return;
  var seen=CinemaScenes.physicalConnected(c);
  if(!valid(g,catalog,seen)){disable(c);return;}
  int before=g.links.size();for(var link:List.copyOf(g.links))if(!valid(link,catalog,seen)||!link.advance())detach(link);
  if(g.links.isEmpty())disable(c);else if(g.links.size()!=before)c.sync();
 }
}
