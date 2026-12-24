package ru.custommusic.testing;

import ru.custommusic.*;

import com.mojang.authlib.GameProfile;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.network.MediaNetworks;

/** Synthetic metadata fixtures only: no file is opened and no HTTP/decoder is started. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class LibraryCollectionsGameTests {
 private static SharedVideoNetwork.Request request(DisplayEntity d,int action,String url,long position,long nonce){
  var s=d.sharedVideo;
  return new SharedVideoNetwork.Request(d.getBlockPos(),d.id,s.session(),s.revision(),action,url,position,nonce);
 }
 private static MediaCatalog.Entry entry(UUID id,String title,boolean publicAccess,Set<UUID> viewers,long duration){
  return new MediaCatalog.Entry(id,title,Path.of("synthetic-unopened.mp4"),publicAccess,viewers,duration);
 }
 @GameTest(template="test_empty",batch="personal_collections") public static void authorizedQueryAndAtomicExplicitResume(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
  for(int x=-1;x<=1;x++)l.setBlockAndUpdate(p.east(x),x==0?CustomMusic.COMPUTER.get().defaultBlockState():CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.west(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());
  var d=(DisplayEntity)l.getBlockEntity(p.west(2));var other=(DisplayEntity)l.getBlockEntity(p.east(2));var c=(ComputerEntity)l.getBlockEntity(p);
  var actor=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"collectActor"));var guest=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"collectGuest"));
  actor.setPos(p.getCenter());guest.setPos(p.getCenter());
  c.owner=d.owner=actor.getUUID();c.powered=true;MediaNetworks.flush(l);
  h.assertTrue(!actor.hasPermissions(2)&&!guest.hasPermissions(2),"Fresh test players have no operator override");
  UUID restricted=UUID.randomUUID(),permitted=UUID.randomUUID(),unknown=UUID.randomUUID(),deleted=UUID.randomUUID();
  Map<UUID,MediaCatalog.Entry> catalog=Map.of(
   restricted,entry(restricted,"Restricted item",false,Set.of(guest.getUUID()),10000),
   permitted,entry(permitted,"Permitted item",false,Set.of(actor.getUUID()),20000),
   unknown,entry(unknown,"Public metadata only",true,Set.of(),0));
  actor.containerMenu=new DisplayMenu(1,actor.getInventory(),d.getBlockPos());
  long nonce=913_445_912L;
  var query=request(d,SharedVideoNetwork.LIBRARY,LibraryBrowseQuery.encode("item",List.of(restricted,permitted,deleted,unknown)),0,nonce);
  var page=SharedVideoNetwork.catalogPage(actor,d,query,catalog);
  h.assertTrue(page!=null&&page.nonce()==nonce&&page.total()==1&&page.entries().equals(List.of(new MediaCatalogPayload.Entry(permitted,"Permitted item"))),"Filtered result includes only current authorized metadata and exact nonce");
  var empty=SharedVideoNetwork.catalogPage(actor,d,request(d,SharedVideoNetwork.LIBRARY,LibraryBrowseQuery.encode("",List.of()),0,nonce+1),catalog);
  h.assertTrue(empty!=null&&empty.nonce()==nonce+1&&empty.total()==0&&empty.entries().isEmpty(),"Empty collection cannot broaden into an all-assets query");
  var invalid=SharedVideoNetwork.catalogPage(actor,d,request(d,SharedVideoNetwork.LIBRARY,"cmq1:invalid:",0,nonce+2),catalog);
  h.assertTrue(invalid!=null&&invalid.error().equals("command")&&invalid.nonce()==nonce+2&&invalid.entries().isEmpty(),"Malformed query cannot expose metadata");
  var unavailable=SharedVideoNetwork.catalogPage(actor,d,query,null);
  h.assertTrue(unavailable!=null&&unavailable.error().equals("library")&&unavailable.nonce()==nonce,"Disabled-service reply still correlates to request");
  guest.containerMenu=new ProjectorMenu(2,guest.getInventory(),other.getBlockPos());
  h.assertTrue(SharedVideoNetwork.catalogPage(guest,d,query,catalog)==null,"Wrong menu cannot obtain catalog metadata");
  var s=d.sharedVideo;long now=SharedPlayback.now();
  try{
   // The old source is not authorized to the actor; only the replacement must be.
   s.source("library:"+restricted,now);s.enqueue("library:"+unknown);s.setLoop(true);s.setMuted(true);d.sync();
   other.sharedVideo.source("library:"+UUID.randomUUID(),now);other.sharedVideo.command(SharedPlayback.PLAYING,0,now);other.sync();
   var before=s.save(now);var otherBefore=other.sharedVideo.save(now);
   var selected=request(d,SharedVideoNetwork.RESUME_LIBRARY,"library:"+permitted,7000,nonce);
   h.assertTrue(SharedVideoNetwork.resumeLibrary(guest,d,selected,now,catalog,Integer.MAX_VALUE).equals("menu"),"Wrong current menu cannot resume");
   var stale=new SharedVideoNetwork.Request(d.getBlockPos(),d.id,s.session(),s.revision()-1,SharedVideoNetwork.RESUME_LIBRARY,"library:"+permitted,7000,nonce);
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,stale,now,catalog,Integer.MAX_VALUE).equals("stale"),"Old revision rejected");
   var wrongSession=new SharedVideoNetwork.Request(d.getBlockPos(),d.id,UUID.randomUUID(),s.revision(),SharedVideoNetwork.RESUME_LIBRARY,"library:"+permitted,7000,nonce);
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,wrongSession,now,catalog,Integer.MAX_VALUE).equals("stale"),"Old session rejected");
   for(UUID id:List.of(restricted,deleted)){
    var denied=request(d,SharedVideoNetwork.RESUME_LIBRARY,"library:"+id,7000,nonce);
    h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,denied,now,catalog,Integer.MAX_VALUE).equals("library"),"Forbidden/deleted asset cannot resume");
   }
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,request(d,SharedVideoNetwork.RESUME_LIBRARY,"https://example.invalid/nonlibrary",0,nonce),now,catalog,Integer.MAX_VALUE).equals("library"),"Resume accepts only library IDs");
   for(long seek:new long[]{-1,20000,SharedPlayback.MAX_POSITION+1}){
    var tooFar=request(d,SharedVideoNetwork.RESUME_LIBRARY,"library:"+permitted,seek,nonce);
    h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,tooFar,now,catalog,Integer.MAX_VALUE).equals("command"),"Invalid or ended saved position rejected");
   }
   c.powered=false;
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,selected,now,catalog,Integer.MAX_VALUE).equals("signal"),"Powered route required");
   c.powered=true;d.enabled=false;
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,selected,now,catalog,Integer.MAX_VALUE).equals("signal"),"Enabled and viewable device required");
   d.enabled=true;
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,selected,now,catalog,1).equals("limit"),"Active-session capacity enforced before source replacement");
   h.assertTrue(before.equals(s.save(now))&&otherBefore.equals(other.sharedVideo.save(now)),"Every rejected command leaves playback, revision, URL, queue and other screen unchanged");
   UUID oldSession=s.session();
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,selected,now,catalog,Integer.MAX_VALUE).isEmpty(),"Explicit authorized resume can replace old inaccessible source");
   h.assertTrue(!oldSession.equals(s.session())&&s.url().equals("library:"+permitted)&&s.mode()==SharedPlayback.PLAYING&&s.duration()==20000&&s.position(now)==7000&&s.position(now+500)==7500,"One command configures selected source and starts at the saved position");
   h.assertTrue(s.queue().equals(List.of("library:"+unknown))&&s.loop()&&s.muted(),"Personal resume preserves shared queue and settings like normal SOURCE");
   h.assertTrue(otherBefore.equals(other.sharedVideo.save(now)),"Only selected screen changes; no implicit seek of another session");
   var after=s.save(now);
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,selected,now,catalog,Integer.MAX_VALUE).equals("stale")&&after.equals(s.save(now)),"Replay of explicit resume cannot restart it");
   var publicResume=request(d,SharedVideoNetwork.RESUME_LIBRARY,"library:"+unknown,9876,nonce+5);
   h.assertTrue(SharedVideoNetwork.resumeLibrary(actor,d,publicResume,now,catalog,0).isEmpty()&&s.duration()==0&&s.position(now)==9876,"Unknown duration uses bounded explicit position, and replacing already active playback needs no extra slot");
  }finally{
   c.powered=true;d.enabled=true;s.clear(now);other.sharedVideo.clear(now);d.sharedActive=other.sharedActive=false;d.sync();other.sync();
  }
  h.succeed();
 }
}
