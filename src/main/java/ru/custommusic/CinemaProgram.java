package ru.custommusic;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** One locally armed, one-shot meeting cue. No source URL, browser, decoder or playback command. */
final class CinemaProgram {
 static final String KEY="CinemaProgram";
 final UUID operator,token,controller,displayId,sourceId;
 final BlockPos origin,display,source;
 final String dimension;
 final long due;
 boolean ready; CinemaScheduledStart automatic; // ephemeral; never included in save/load

 private CinemaProgram(UUID operator,UUID token,UUID controller,String dimension,BlockPos origin,BlockPos display,UUID displayId,
                      BlockPos source,UUID sourceId,long due,boolean ready){
  this.operator=operator;this.token=token;this.controller=controller;this.dimension=dimension;
  this.origin=origin;this.display=display;this.displayId=displayId;this.source=source;this.sourceId=sourceId;this.due=due;this.ready=ready;
 }
 static CinemaProgram arm(CinemaControllerEntity c,ServerPlayer p,int slot){
  var l=p.serverLevel();if(c.program!=null||c.mirrorCount()!=0||c.running||c.lightBusy()||!manage(c,p,null))return null;
  var s=CinemaScenes.capture(p,c,CinemaScenes.connected(p,c));var due=CinemaShowClock.next(l.getDayTime(),slot);
  if(s==null||due<0)return null;
  var result=new CinemaProgram(p.getUUID(),UUID.randomUUID(),c.id,s.dimension(),c.getBlockPos(),BlockPos.of(s.screen()),s.screenId(),BlockPos.of(s.source()),s.sourceId(),due,false);
  var screen=result.target(c);
  return screen!=null&&screen.enabled&&screen.presentedApp<0&&screen.cinemaNotice.offer(screen,result.token,1,due)?result:null;
 }
 static boolean manage(CinemaControllerEntity c,ServerPlayer p,CinemaProgram existing){
  if(p==null||p.isSpectator()||!p.isAlive()||p.serverLevel()!=c.getLevel()||p.distanceToSqr(c.getBlockPos().getCenter())>64||!p.serverLevel().mayInteract(p,c.getBlockPos()))return false;
  return p.getUUID().equals(c.owner)||(c.owner==null&&(existing==null||p.getUUID().equals(existing.operator)));
 }
 CompoundTag save(){
  var t=new CompoundTag();t.putInt("Schema",1);t.putUUID("Operator",operator);t.putUUID("Token",token);t.putUUID("Controller",controller);
  t.putString("Dimension",dimension);t.putLong("Origin",origin.asLong());t.putLong("Display",display.asLong());t.putUUID("DisplayId",displayId);t.putLong("Source",source.asLong());
  t.putUUID("SourceId",sourceId);t.putLong("Due",due);t.putBoolean("Ready",ready);return t;
 }
 static CinemaProgram load(CompoundTag t,CinemaControllerEntity c){
  if(t.getInt("Schema")!=1||!t.hasUUID("Operator")||!t.hasUUID("Token")||!t.hasUUID("Controller")||!t.getUUID("Controller").equals(c.id)
      ||!t.contains("Origin",4)||t.getLong("Origin")!=c.getBlockPos().asLong()||!t.contains("Dimension",8)||!t.contains("Display",4)||!t.hasUUID("DisplayId")||!t.contains("Source",4)||!t.hasUUID("SourceId")
      ||!t.contains("Due",4)||t.getLong("Due")<0||!t.contains("Ready",1))return null;
  var dim=t.getString("Dimension");if(dim.length()>256||net.minecraft.resources.ResourceLocation.tryParse(dim)==null)return null;
  var d=BlockPos.of(t.getLong("Display"));var pc=BlockPos.of(t.getLong("Source"));var origin=c.getBlockPos();
  if(d.equals(pc)||!near(origin,d)||!near(origin,pc))return null;
  return new CinemaProgram(t.getUUID("Operator"),t.getUUID("Token"),c.id,dim,origin,d,t.getUUID("DisplayId"),pc,t.getUUID("SourceId"),t.getLong("Due"),t.getBoolean("Ready"));
 }
 private static boolean near(BlockPos a,BlockPos b){return Math.abs((long)a.getX()-b.getX())<=16&&Math.abs((long)a.getY()-b.getY())<=16&&Math.abs((long)a.getZ()-b.getZ())<=16;}
 private DisplayEntity target(CinemaControllerEntity c){
  if(!(c.getLevel() instanceof ServerLevel l)||!c.id.equals(controller)||!l.dimension().location().toString().equals(dimension)
      ||!l.hasChunkAt(display)||!(l.getBlockEntity(display) instanceof DisplayEntity d)||d.isRemoved()||!d.id.equals(displayId))return null;
  return d;
 }
 void clearNotice(CinemaControllerEntity c){var d=target(c);if(d!=null)d.cinemaNotice.release(d,token);}
 boolean refresh(CinemaControllerEntity c,ServerPlayer p){
  var d=target(c);if(d==null)return false;
  if(!manage(c,p,this)||!display.equals(c.target)||!displayId.equals(c.targetId)||!d.enabled||d.presentedApp>=0||!source.equals(d.computer)
     ||!sourceId.equals(d.computerId)||!"connected".equals(d.route)
     ||CinemaScenes.binding(p,CinemaScenes.connected(p,c),display,displayId,source,sourceId)==null){d.cinemaNotice.release(d,token);return false;}
  return d.cinemaNotice.offer(d,token,ready?2:1,due);
 }
 /** Invoked by the world tick with its current owner, clock and live metadata. Test fixtures can use inert file markers. */
 static boolean deliverDue(CinemaControllerEntity c,ServerPlayer owner,long day,long now,
                           java.util.Map<UUID,ru.custommusic.media.MediaCatalog.Entry> entries,java.nio.file.Path dir){
  var prog=c.program;if(prog==null||prog.ready||day<prog.due)return false;
  var receipt=prog.automatic;prog.automatic=null;
  if(receipt!=null&&owner!=null&&receipt.fire(c,owner,entries,dir,now))return true;
  prog.ready=true;c.sync();return false;
 }
 static void tick(CinemaControllerEntity c,ServerLevel level){
  var prog=c.program;if(prog==null)return;
  if(!c.id.equals(prog.controller)||!c.getBlockPos().equals(prog.origin)||!level.dimension().location().toString().equals(prog.dimension)){c.program=null;c.sync();return;}
  boolean changed=!prog.ready&&level.getDayTime()>=prog.due;
  if(changed){
   var owner=prog.automatic==null?null:level.getServer().getPlayerList().getPlayer(prog.operator);
   if(deliverDue(c,owner,level.getDayTime(),SharedPlayback.now(),owner==null?java.util.Map.of():CinemaScheduledStart.catalog(owner),owner==null?null:CinemaScheduledStart.folder(owner)))return;
  }
  long game=level.getGameTime();
  if(changed||c.programRefresh==Long.MIN_VALUE||game-c.programRefresh>=60||game<c.programRefresh){
   c.programRefresh=game;prog.refresh(c,level.getServer().getPlayerList().getPlayer(prog.operator));
  }
 }
}
