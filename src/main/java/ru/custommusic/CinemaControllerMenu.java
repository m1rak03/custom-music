package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class CinemaControllerMenu extends AbstractContainerMenu {
 private final Player player;private final CinemaAutoMenu automatic=new CinemaAutoMenu();
 public int autoState(){return automatic.data.get(0);}
 public String autoLabel(){return automatic.label();}
 private final CinemaTicketSession admission=new CinemaTicketSession();private CinemaTickets seenAdmission;private CinemaTicketBook.Entry seenEntry;private int seenRole=-1;
 public int ticketData(int i){return admission.data.get(i);}
 private void refreshAdmission(CinemaControllerEntity c){
  admission.refresh(c,player);automatic.refresh(c,player);
  var a=c==null?null:c.tickets;var e=a==null?null:a.book.find(player.getUUID());int role=admission.data.get(0);
  if(seenAdmission!=a||seenEntry!=e||seenRole!=role||role==0)scenes.clear();
  seenAdmission=a;seenEntry=e;seenRole=role;
 }
 @Override public void broadcastChanges(){if(!player.level().isClientSide)refreshAdmission(controller());super.broadcastChanges();}
 public final BlockPos pos;private UUID expected;private long lastSchedule=Long.MIN_VALUE,creditAt=Long.MIN_VALUE;private int cueCredit=8;
 private final net.minecraft.world.inventory.SimpleContainerData cueStatus=new net.minecraft.world.inventory.SimpleContainerData(1);
 public boolean scheduleDenied(){return cueStatus.get(0)==2;}
 private boolean cueBudget(long now){if(creditAt==Long.MIN_VALUE||creditAt>now){cueCredit=8;}else{cueCredit=(int)Math.min(8,cueCredit+Math.min(8,now-creditAt));}creditAt=now;if(cueCredit<=0)return false;cueCredit--;return true;} private final CinemaSceneSession scenes=new CinemaSceneSession();
 public int sceneData(int index){return scenes.data.get(index);}
 public CinemaControllerMenu(int id,Inventory inv,BlockPos p){super(CustomMusic.CINEMA_MENU.get(),id);player=inv.player;pos=p.immutable();addDataSlots(scenes.data);addDataSlots(cueStatus);addDataSlots(automatic.data);addDataSlots(admission.data);if(player.level().getBlockEntity(pos) instanceof CinemaControllerEntity c){expected=c.id;if(!player.level().isClientSide)refreshAdmission(c);}}
 public CinemaControllerEntity controller(){return player.level().hasChunkAt(pos)&&player.level().getBlockEntity(pos) instanceof CinemaControllerEntity c&&(expected==null||expected.equals(c.id))?c:null;}
 /** Only trusted in-process cinema buttons may reach SharedVideoNetwork through this menu. */
 public boolean authorizesPlaybackButton(net.minecraft.server.level.ServerPlayer p,int action){
  var c=controller();return (action==SharedVideoNetwork.PLAY||action==SharedVideoNetwork.STOP)&&expected!=null&&c!=null&&p.containerMenu==this&&stillValid(p)&&!p.isSpectator()&&p.level().mayInteract(p,pos)&&c.programPhase()==0&&c.tickets.allows(c,p,action==SharedVideoNetwork.PLAY?1:2);
 }
 public boolean stillValid(Player p){var c=controller();return p==player&&c!=null&&c.allowed(p)&&p.isAlive()&&p.distanceToSqr(pos.getCenter())<=64;}
 public boolean clickMenuButton(Player p,int action){if(p.level().isClientSide||!stillValid(p)||!(p instanceof net.minecraft.server.level.ServerPlayer sp))return false;var c=controller();if(expected==null||p.containerMenu!=this||p.isSpectator()||!p.level().mayInteract(p,pos))return false;
 if(action==60||action==61){if(!cueBudget(p.level().getGameTime()))return false;boolean result=CinemaMirrors.command(c,sp,action);cueStatus.set(0,result?1:2);return result;}
 if(action>=50&&action<=56){boolean result=admission.action(c,sp,action);broadcastChanges();return result;}
 refreshAdmission(c);if(!c.tickets.allows(c,p,action)){if(action>=30&&action<=37)scenes.clear();return false;}
 if(action>=47&&action<=49)return autoAction(sp,action,CinemaScheduledStart.catalog(sp),CinemaScheduledStart.folder(sp));
 if(action>=30&&action<=37)return expected!=null&&scenes.action(this,sp,c,action);if(action>=40&&action<=46){if(expected==null||p.containerMenu!=this||p.isSpectator()||!p.level().mayInteract(p,pos))return false;long now=p.level().getGameTime();
 if(!cueBudget(now))return false;if(action==46&&lastSchedule!=Long.MIN_VALUE&&now>=lastSchedule&&now-lastSchedule<10)return false;if(action==46)lastSchedule=now;
 boolean result=c.programAction(sp,action);cueStatus.set(0,result?1:2);return result;}
 if(c.programPhase()!=0){if(action==0||action==1)return false;if(action==2)return expected!=null&&p.containerMenu==this&&c.programAction(sp,45);}
 switch(action){case 0->c.bindNext(p);case 1->{return c.start(sp);}case 2->c.stop(sp);case 3->c.showLight=Math.max(0,c.showLight-1);case 4->c.showLight=Math.min(15,c.showLight+1);case 5->c.setIdleLevel(c.idleLight-1);case 6->c.setIdleLevel(c.idleLight+1);case 38->{if(p.containerMenu!=this||expected==null||p.isSpectator()||!p.level().mayInteract(p,pos)||!c.toggleGradual())return false;}default->{return false;}}c.applyLight();c.sync();return true;}
 boolean autoAction(net.minecraft.server.level.ServerPlayer p,int action,java.util.Map<UUID,ru.custommusic.media.MediaCatalog.Entry> catalog,java.nio.file.Path dir){
  var c=controller();if(c==null||expected==null||action<47||action>49||!cueBudget(p.level().getGameTime())||!c.tickets.allows(c,p,action))return false;
  boolean ok=automatic.action(this,c,p,action,catalog,dir);cueStatus.set(0,ok?1:2);return ok;
 }
 public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
