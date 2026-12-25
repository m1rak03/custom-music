package ru.custommusic;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import ru.custommusic.console.*;

/** Exact, loaded device link. The gameplay lease is ephemeral and never rewrites existing media routes. */
public final class GameConsoleEntity extends BlockEntity {
 public static final double LINK_LIMIT=144;
 private UUID id=UUID.randomUUID(),owner,displayId;
 private BlockPos displayPos;
 private ConsoleRecords records=new ConsoleRecords();
 private GameConsoleMenu active,guestMenu;
 // Runtime generation changes whenever persistent data or placement lifecycle is reset.
 private Object menuEpoch=new Object();
 public Object menuEpoch(){return menuEpoch;}
 private UUID guestPlayer,guestPad;
 private ConsoleInput guestInput;
 private boolean clientGuest;
 private ConsoleInput input;
 private ConsoleGame game;
 private ConsoleFrame frame;
 private int gameId=-1;
 public GameConsoleEntity(BlockPos p,BlockState s){super(CustomMusic.GAME_CONSOLE_ENTITY.get(),p,s);}
 public UUID id(){return id;}
 public boolean owns(ServerPlayer p){return p!=null&&owner!=null&&owner.equals(p.getUUID())&&p.serverLevel()==level&&p.isAlive()&&!p.isSpectator()&&!p.hasDisconnected()&&level.mayInteract(p,worldPosition)&&!isRemoved();}
 public void placed(UUID player){release();menuEpoch=new Object();id=UUID.randomUUID();owner=player;displayId=null;displayPos=null;guestPlayer=null;guestPad=null;records=new ConsoleRecords();sync();}
 private ConsoleDisplayPort display(){
  return level!=null&&displayPos!=null&&level.hasChunkAt(displayPos)&&level.getBlockEntity(displayPos) instanceof ConsoleDisplayPort d&&displayId!=null&&displayId.equals(d.consoleDisplayId())&&!d.consoleBlock().isRemoved()?d:null;
 }
 private boolean ready(ServerPlayer p,ConsoleDisplayPort d){
  return owns(p)&&d!=null&&d.consoleBlock().getLevel()==level&&d.consoleReady(p)&&level.mayInteract(p,d.consoleBlock().getBlockPos())
   &&worldPosition.distSqr(d.consoleBlock().getBlockPos())<=LINK_LIMIT;
 }
 public boolean pairReady(ServerPlayer p){var d=display();return ready(p,d)&&d.canClaimConsole(this);}
 public boolean guestAuthorized(ServerPlayer p,UUID pad){
  return p!=null&&pad!=null&&guestPlayer!=null&&guestPlayer.equals(p.getUUID())&&pad.equals(guestPad)&&p.serverLevel()==level&&
   p.isAlive()&&!p.isSpectator()&&!p.hasDisconnected()&&p.distanceToSqr(worldPosition.getCenter())<=64&&level.mayInteract(p,worldPosition)&&!isRemoved();
 }
 public boolean grantGuest(ServerPlayer owner,ServerPlayer second,UUID pad){
  if(!owns(owner)||second==null||second==owner||pad==null||second.serverLevel()!=level||!second.isAlive()||second.isSpectator()||second.hasDisconnected()||
     owner.distanceToSqr(worldPosition.getCenter())>64||second.distanceToSqr(worldPosition.getCenter())>64||
     owner.distanceToSqr(second.position())>16||!level.mayInteract(second,worldPosition))return false;
  leaveGuest(guestMenu);guestPlayer=second.getUUID();guestPad=pad;sync();return true;
 }
 public boolean revokeGuest(ServerPlayer owner){
  if(!owns(owner)||owner.distanceToSqr(worldPosition.getCenter())>64)return false;
  leaveGuest(guestMenu);guestPlayer=null;guestPad=null;sync();return true;
 }
 public boolean guestCanJoin(ServerPlayer p,UUID pad){
  var d=display();
  return guestAuthorized(p,pad)&&active!=null&&active.actor()!=p&&active.actor().containerMenu==active&&active.stillValid(active.actor())&&
   game!=null&&game.supportsTwoPlayers()&&d!=null&&d.consoleView(p)&&d.claimedBy(this)&&level.mayInteract(p,d.consoleBlock().getBlockPos());
 }
 public boolean join(GameConsoleMenu menu,ServerPlayer p){
  if(menu==null||!menu.guest()||p.containerMenu!=menu||!menu.stillValid(p)||!guestCanJoin(p,menu.pad())||guestMenu!=null&&guestMenu!=menu)return false;
  if(guestMenu==menu)return true;
  guestMenu=menu;guestInput=new ConsoleInput(menu.pad(),menu.nonce());if(input!=null)input.clear();game.partner(true);sync();return true;
 }
 public void leaveGuest(GameConsoleMenu menu){
  if(menu==null||guestMenu!=menu)return;
  guestMenu=null;guestInput=null;if(input!=null)input.clear();if(game!=null)game.partner(false);sync();
 }
 public boolean guestConnected(){return level!=null&&level.isClientSide?clientGuest:guestMenu!=null;}
 public boolean bind(ServerPlayer p,ConsoleDisplayPort d){
  // An explicit attempt to switch to an occupied screen must not tear down the old lease.
  if(!ready(p,d)||p.distanceToSqr(d.consoleBlock().getBlockPos().getCenter())>64||!d.canClaimConsole(this))return false;
  if(d.consoleDisplayId().equals(displayId)&&d.consoleBlock().getBlockPos().equals(displayPos))return true;
  release();displayId=d.consoleDisplayId();displayPos=d.consoleBlock().getBlockPos().immutable();sync();return true;
 }
 public boolean start(GameConsoleMenu menu,ServerPlayer p){
  var d=display();
  if(menu.guest()||!menu.stillValid(p)||!ready(p,d)||active!=null&&active!=menu||!d.claimConsole(this))return false;
  if(active==menu)return true;
  active=menu;input=new ConsoleInput(menu.pad(),menu.nonce());game=null;gameId=-1;frame=new ConsoleFrame();signal();updateLamp();sync();return true;
 }
 public boolean input(GameConsoleMenu menu,UUID pad,UUID nonce,int seq,int mask,long tick){
  if(active==menu&&input!=null)return input.accept(pad,nonce,seq,tick,mask);
  return guestMenu==menu&&guestInput!=null&&guestInput.accept(pad,nonce,seq,tick,mask);
 }
 public boolean select(GameConsoleMenu menu,int selected){
  if(active!=menu)return false;
  var next=ConsoleGames.open(selected,records);if(next==null)return false;
  leaveGuest(guestMenu);if(input!=null)input.clear();game=next;gameId=selected;frame=game.frame();sync();return true;
 }
 public boolean restart(GameConsoleMenu menu,int stage){
  if(active!=menu||game==null||!game.stageAvailable(stage))return false;
  game.restart(stage);if(guestMenu!=null)game.partner(true);if(input!=null)input.clear();if(guestInput!=null)guestInput.clear();sync();return true;
 }
 public boolean resetRecords(GameConsoleMenu menu){
  if(active!=menu||game!=null&&!game.finished())return false;
  records.reset();setChanged();sync();return true;
 }
 public boolean launcher(GameConsoleMenu menu){if(active!=menu)return false;leaveGuest(guestMenu);game=null;gameId=-1;frame=new ConsoleFrame();signal();sync();return true;}
 private void signal(){
  frame.clear(0);for(int i=0;i<8;i++){frame.rect(i*8,6,8,24,24+i);frame.rect(i*8,0,8,6,i*3);}
 }
 private void updateLamp(){
  if(!(level instanceof ServerLevel)||isRemoved())return;
  var state=getBlockState();
  if(state.hasProperty(GameConsoleBlock.LIT)&&state.getValue(GameConsoleBlock.LIT)!=(active!=null)&&level.getBlockEntity(worldPosition)==this)
   level.setBlock(worldPosition,state.setValue(GameConsoleBlock.LIT,active!=null),3);
 }
 public void tick(){
  if(!(level instanceof ServerLevel server))return;
  if(active==null){if(getBlockState().getValue(GameConsoleBlock.LIT))updateLamp();return;}
  var p=active.actor();var d=display();
  if(p.containerMenu!=active||!active.stillValid(p)||!ready(p,d)||!d.claimedBy(this)){release();return;}
  if(guestMenu!=null){var g=guestMenu.actor();if(g.containerMenu!=guestMenu||!guestMenu.stillValid(g))leaveGuest(guestMenu);}
  if(game!=null){long now=server.getGameTime();if(guestInput!=null)game.tickTwo(input.mask(now),guestInput.mask(now));else game.tick(input.mask(now));frame=game.frame();}
  if(server.getGameTime()%4==0){setChanged();sync();}
 }
 public void release(GameConsoleMenu m){if(active==m)release();}
 public void release(){
  if(active==null)return;leaveGuest(guestMenu);var d=display();if(d!=null)d.releaseConsole(this);
  active=null;input=null;game=null;frame=null;gameId=-1;sync();
 }
 @Override public void setRemoved(){if(level instanceof ServerLevel){release();menuEpoch=new Object();}super.setRemoved();}
 public ConsoleFrame displayFrame(ConsoleDisplayPort display){
  return frame!=null&&display!=null&&displayId!=null&&displayId.equals(display.consoleDisplayId())&&display.consoleBlock().getBlockPos().equals(displayPos)?frame:null;
 }
 public ConsoleFrame menuFrame(){return frame;}
 public int gameId(){return gameId;}
 public int stage(){return game==null?clientStage:game.stage();}
 public int elapsed(){return game==null?clientElapsed:game.elapsed();}
 public int progress(){return game==null?clientProgress:game.progress();}
 public boolean finished(){return game==null?clientFinished:game.finished();}
 public int best(int slot){return records.best(slot);}
 private int clientStage,clientElapsed,clientProgress;private boolean clientFinished;
 private void sync(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){
  super.saveAdditional(t,p);t.putUUID("Id",id);if(owner!=null)t.putUUID("Owner",owner);
  if(displayId!=null&&displayPos!=null){t.putUUID("Display",displayId);t.putLong("DisplayPos",displayPos.asLong());}
  t.putIntArray("Records",records.save());if(guestPlayer!=null&&guestPad!=null){t.putUUID("GuestPlayer",guestPlayer);t.putUUID("GuestPad",guestPad);}
 }
 @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){
  if(level instanceof ServerLevel){release();menuEpoch=new Object();}
  super.loadAdditional(t,p);id=t.hasUUID("Id")?t.getUUID("Id"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;
  displayId=t.hasUUID("Display")?t.getUUID("Display"):null;displayPos=displayId!=null&&t.contains("DisplayPos",Tag.TAG_LONG)?BlockPos.of(t.getLong("DisplayPos")):null;
  records=ConsoleRecords.load(t.getIntArray("Records"));guestPlayer=t.hasUUID("GuestPlayer")?t.getUUID("GuestPlayer"):null;guestPad=t.hasUUID("GuestPad")?t.getUUID("GuestPad"):null;
  if(level==null||level.isClientSide){frame=ConsoleFrame.decode(t.getByteArray("Frame"));gameId=t.contains("Game",Tag.TAG_INT)?t.getInt("Game"):-1;clientStage=t.getInt("Stage");clientElapsed=t.getInt("Elapsed");clientProgress=t.getInt("Progress");clientFinished=t.getBoolean("Finished");clientGuest=t.getBoolean("GuestConnected");}
 }
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider p){
  var t=saveWithoutMetadata(p);t.remove("Owner");t.remove("GuestPlayer");t.remove("GuestPad");t.putBoolean("GuestConnected",guestMenu!=null);if(frame!=null)t.putByteArray("Frame",frame.bytes());
  t.putInt("Game",gameId);t.putInt("Stage",stage());t.putInt("Elapsed",elapsed());t.putInt("Progress",progress());t.putBoolean("Finished",finished());return t;
 }
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
