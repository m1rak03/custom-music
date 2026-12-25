package ru.custommusic;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import ru.custommusic.network.MediaNetworks;
public final class CinemaControllerEntity extends BlockEntity implements MenuProvider {
 public UUID id=UUID.randomUUID(),owner,targetId;public BlockPos target;public boolean running;public int idleLight=15,showLight=3;
 public boolean gradualLight; private CinemaFade fade=new CinemaFade(); private long lastFadeTick=Long.MIN_VALUE; private boolean clientFadeBusy;
 CinemaMirrors.Group mirrors;private int clientMirrors;
 public int mirrorCount(){return level!=null&&level.isClientSide?clientMirrors:mirrors==null?0:mirrors.links.size();}
 CinemaTickets tickets=new CinemaTickets();
 CinemaProgram program; long programRefresh=Long.MIN_VALUE;
 private int clientProgramPhase;private long clientProgramDue;
 public int programPhase(){return level!=null&&level.isClientSide?clientProgramPhase:program==null?0:program.ready?2:1;}
 public long programDue(){return level!=null&&level.isClientSide?clientProgramDue:program==null?0:program.due;}
 boolean programAction(ServerPlayer p,int action){
  if(action>=40&&action<=43){var next=CinemaProgram.arm(this,p,action-40);if(next==null)return false;program=next;programRefresh=level.getGameTime();sync();return true;}
  var current=program;if(current==null||!CinemaProgram.manage(this,p,current))return false;
  if(action==46)return current.refresh(this,p);
  if(action!=45&&(action!=44||!current.ready||!current.refresh(this,p)))return false;
  current.clearNotice(this);program=null;programRefresh=Long.MIN_VALUE;sync();return true;
 }
 CinemaSceneBank scenes=new CinemaSceneBank(); private net.minecraft.nbt.Tag unsupportedScenes;
 public CinemaControllerEntity(BlockPos p,BlockState s){super(CustomMusic.CINEMA_ENTITY.get(),p,s);}
 public boolean allowed(Player p){return p!=null;}
 public DisplayEntity target(){return level!=null&&target!=null&&level.hasChunkAt(target)&&level.getBlockEntity(target) instanceof DisplayEntity d&&d.id.equals(targetId)?d:null;}
 public void bindNext(Player p){if(!tickets.allows(this,p,0)||program!=null||!(level instanceof ServerLevel l)||!allowed(p))return;CinemaMirrors.disable(this);var choices=MediaNetworks.connected(l,worldPosition).stream().map(l::getBlockEntity).filter(DisplayEntity.class::isInstance).map(DisplayEntity.class::cast).filter(d->d.canView(p)).sorted(Comparator.comparing(d->d.id)).toList();int at=-1;for(int i=0;i<choices.size();i++)if(choices.get(i).id.equals(targetId))at=i;var d=choices.isEmpty()?null:choices.get((at+1)%choices.size());target=d==null?null:d.getBlockPos();targetId=d==null?null:d.id;running=false;applyLight();sync();}
 public boolean connected(){return level instanceof ServerLevel l&&target!=null&&MediaNetworks.connected(l,worldPosition).contains(target);}
 public boolean sourcePowered(DisplayEntity d){return d.computer!=null&&level.hasChunkAt(d.computer)&&level.getBlockEntity(d.computer) instanceof ComputerEntity c&&c.powered&&c.id.equals(d.computerId);}
 public boolean start(ServerPlayer p){if(program!=null||!tickets.allows(this,p,1))return false;var d=target();if(!allowed(p)||d==null||!(level instanceof ServerLevel l)||!MediaNetworks.connected(l,worldPosition).contains(target))return false;String error=SharedVideoNetwork.apply(p,d,new SharedVideoNetwork.Request(target,d.id,d.sharedVideo.session(),d.sharedVideo.revision(),SharedVideoNetwork.PLAY,"",0,0),SharedPlayback.now());if(!error.isEmpty())return false;running=true;for(var pos:MediaNetworks.connected(l,worldPosition))if(l.getBlockEntity(pos) instanceof SpeakerEntity s&&s.equipment().emits())MediaNetworks.configureSpeaker(s,d,p.getUUID(),false);MediaNetworks.flush(l);applyLight();sync();return true;}
 public void stop(ServerPlayer p){if(!allowed(p)||!tickets.allows(this,p,2))return;if(program!=null){programAction(p,45);return;}var d=target();if(d!=null)SharedVideoNetwork.apply(p,d,new SharedVideoNetwork.Request(target,d.id,d.sharedVideo.session(),d.sharedVideo.revision(),SharedVideoNetwork.STOP,"",0,0),SharedPlayback.now());running=false;applyLight();sync();}
 public boolean lightBusy(){return level!=null&&level.isClientSide?clientFadeBusy:!fade.idle();}
 public boolean toggleGradual(){if(running||lightBusy())return false;gradualLight=!gradualLight;fade=new CinemaFade();lastFadeTick=Long.MIN_VALUE;return true;}
 public void setIdleLevel(int value){idleLight=Math.clamp(value,0,15);if(gradualLight){fade.idleTarget(idleLight);if(!running&&fade.idle())writeOutput(idleLight);}}
 void resetLightTransition(){CinemaMirrors.disable(this);tickets=new CinemaTickets();program=null;programRefresh=Long.MIN_VALUE;running=false;fade=new CinemaFade();lastFadeTick=Long.MIN_VALUE;setIdleLevel(idleLight);applyLight();}
 private void writeOutput(int value){if(level==null||level.isClientSide||isRemoved())return;var state=level.getBlockState(worldPosition);if(state.getBlock() instanceof CinemaControllerBlock&&state.getValue(CinemaControllerBlock.POWER)!=value)level.setBlock(worldPosition,state.setValue(CinemaControllerBlock.POWER,value),3);}
 private void updateLight(boolean step){
  if(level==null||level.isClientSide||isRemoved())return;
  var state=level.getBlockState(worldPosition);if(!(state.getBlock() instanceof CinemaControllerBlock))return;
  if(!gradualLight){writeOutput(running?showLight:idleLight);return;}
  var before=fade.snapshot();boolean busy=lightBusy();
  int out=fade.update(running,state.getValue(CinemaControllerBlock.POWER),showLight,step);
  writeOutput(out);if(!before.equals(fade.snapshot()))setChanged();if(busy!=lightBusy())sync();
 }
 public void applyLight(){updateLight(false);}
 public static void tick(Level l,BlockPos p,BlockState state,CinemaControllerEntity c){if(l instanceof ServerLevel sl){CinemaProgram.tick(c,sl);if(c.mirrors!=null)CinemaMirrors.maintain(c,CinemaMirrors.catalog(sl));}if(c.running){var d=c.target();if(d==null||!c.connected()||!c.sourcePowered(d)||!d.enabled||d.sharedVideo.mode()==SharedPlayback.STOPPED||!d.route.equals("connected")){c.running=false;c.applyLight();c.sync();}}if(c.gradualLight&&(c.running||c.lightBusy())&&c.lastFadeTick!=l.getGameTime()){c.lastFadeTick=l.getGameTime();c.updateLight(true);}}
 @Override public void onChunkUnloaded(){if(program!=null)program.automatic=null;super.onChunkUnloaded();}
 public void setRemoved(){if(program!=null)program.automatic=null;super.setRemoved();if(level!=null&&!level.isClientSide)CinemaMirrors.disable(this);}
 public void onLoad(){super.onLoad();MediaNetworks.changed(level,worldPosition);if(level!=null&&!level.isClientSide)applyLight();}
 public void sync(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);writePublicFields(t);t.put(CinemaTickets.KEY,tickets.save());if(program!=null)t.put(CinemaProgram.KEY,program.save());if(gradualLight){var f=fade.snapshot();var state=new CompoundTag();state.putInt("Phase",f.phase());state.putInt("Before",f.before());state.putInt("Last",f.last());t.put("CinemaFade",state);}t.put(CinemaScenes.KEY,scenes==null?unsupportedScenes.copy():CinemaScenes.write(scenes));}
 private void writePublicFields(CompoundTag t){t.putUUID("Device",id);if(owner!=null)t.putUUID("Owner",owner);if(targetId!=null)t.putUUID("TargetId",targetId);if(target!=null)t.putLong("Target",target.asLong());t.putBoolean("Running",running);t.putInt("IdleLight",idleLight);t.putInt("ShowLight",showLight);t.putBoolean("GradualLight",gradualLight);t.putBoolean("FadeBusy",lightBusy());t.putInt("CinemaPhase",programPhase());if(programPhase()!=0)t.putLong("CinemaDue",programDue());}
 protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){super.loadAdditional(t,p);id=t.hasUUID("Device")?t.getUUID("Device"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;targetId=t.hasUUID("TargetId")?t.getUUID("TargetId"):null;target=t.contains("Target")?BlockPos.of(t.getLong("Target")):null;running=t.getBoolean("Running");idleLight=t.contains("IdleLight")?Math.clamp(t.getInt("IdleLight"),0,15):15;showLight=t.contains("ShowLight")?Math.clamp(t.getInt("ShowLight"),0,15):3;gradualLight=t.getBoolean("GradualLight");clientFadeBusy=t.getBoolean("FadeBusy");lastFadeTick=Long.MIN_VALUE;fade=new CinemaFade();clientProgramPhase=Math.clamp(t.getInt("CinemaPhase"),0,2);clientProgramDue=t.getLong("CinemaDue");clientMirrors=Math.clamp(t.getInt("CinemaMirrorCount"),0,CinemaMirrors.MAX);program=t.contains(CinemaProgram.KEY,10)?CinemaProgram.load(t.getCompound(CinemaProgram.KEY),this):null;programRefresh=Long.MIN_VALUE;tickets=CinemaTickets.read(t.get(CinemaTickets.KEY),this);
  if(gradualLight&&t.contains("CinemaFade",10)){var f=t.getCompound("CinemaFade");boolean valid=f.contains("Phase",3)&&f.contains("Before",3)&&f.contains("Last",3);fade=CinemaFade.from(new CinemaFade.State(valid?f.getInt("Phase"):-1,f.getInt("Before"),f.getInt("Last")));}var raw=t.get(CinemaScenes.KEY);scenes=CinemaScenes.read(raw);unsupportedScenes=scenes==null?raw.copy():null;}
 public void removeComponentsFromTag(CompoundTag t){super.removeComponentsFromTag(t);t.remove(CinemaScenes.KEY);t.remove(CinemaTickets.KEY);t.remove(CinemaProgram.KEY);t.remove("CinemaPhase");t.remove("CinemaDue");t.remove("Device");t.remove("CinemaFade");t.remove("FadeBusy");t.remove("Running");}
 public CompoundTag getUpdateTag(HolderLookup.Provider p){var t=new CompoundTag();writePublicFields(t);t.putInt("CinemaMirrorCount",mirrorCount());return t;}public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable("block.custommusic.cinema_controller");}public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new CinemaControllerMenu(id,inv,worldPosition);}
}
